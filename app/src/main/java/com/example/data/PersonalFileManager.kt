package com.example.data

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import java.io.File
import java.util.Locale

private const val TAG = "PersonalFileManager"

data class ManagedFileItem(
    val id: String,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val isSafDocument: Boolean,
    val documentUri: Uri? = null,
    val localFile: File? = null
)

data class GalleryPhotoItem(
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long
)

sealed interface FileVoiceCommandResult {
    data object NotMatched : FileVoiceCommandResult
    data class Executed(
        val replyText: String,
        val openVaultTab: Int? = 2
    ) : FileVoiceCommandResult
}

class PersonalFileManager(private val context: Context) {

    private val appContext = context.applicationContext
    private val vaultDir: File
        get() = File(appContext.filesDir, "bondhu_vault").apply {
            if (!exists()) mkdirs()
        }

    fun persistSafFolderPermission(treeUri: Uri): Boolean {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        return runCatching {
            appContext.contentResolver.takePersistableUriPermission(treeUri, flags)
            true
        }.onFailure {
            Log.w(TAG, "Failed to persist SAF folder permission", it)
        }.getOrDefault(false)
    }

    fun releaseSafFolderPermission(treeUri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            appContext.contentResolver.releasePersistableUriPermission(treeUri, flags)
        }
    }

    fun getSafFolderDisplayName(treeUri: Uri?): String? {
        if (treeUri == null) return null
        return runCatching {
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            appContext.contentResolver.query(
                docUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            } ?: docId.substringAfterLast(':')
        }.getOrNull()
    }

    fun listFiles(linkedTreeUri: Uri?): List<ManagedFileItem> {
        val result = mutableListOf<ManagedFileItem>()
        if (linkedTreeUri != null) {
            result.addAll(listSafFiles(linkedTreeUri))
        }
        result.addAll(listVaultFiles())
        return result.sortedByDescending { it.lastModifiedMs }
    }

    private fun listSafFiles(treeUri: Uri): List<ManagedFileItem> {
        val items = mutableListOf<ManagedFileItem>()
        runCatching {
            val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED
            )
            appContext.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                while (cursor.moveToNext()) {
                    val docId = if (idIdx >= 0) cursor.getString(idIdx).orEmpty() else continue
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else "untitled"
                    val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else "application/octet-stream"
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                    val size = if (sizeIdx >= 0) cursor.getLong(sizeIdx) else 0L
                    val modified = if (modIdx >= 0) cursor.getLong(modIdx) else 0L
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    items.add(
                        ManagedFileItem(
                            id = "saf:$docId",
                            name = name,
                            mimeType = mime,
                            sizeBytes = size,
                            lastModifiedMs = modified,
                            isSafDocument = true,
                            documentUri = docUri
                        )
                    )
                }
            }
        }.onFailure {
            Log.w(TAG, "Failed listing SAF files", it)
        }
        return items
    }

    private fun listVaultFiles(): List<ManagedFileItem> {
        val files = vaultDir.listFiles()?.filter { it.isFile }.orEmpty()
        return files.map { file ->
            ManagedFileItem(
                id = "vault:${file.name}",
                name = file.name,
                mimeType = guessMimeType(file.name),
                sizeBytes = file.length(),
                lastModifiedMs = file.lastModified(),
                isSafDocument = false,
                localFile = file
            )
        }
    }

    fun createOrUpdateTextFile(
        linkedTreeUri: Uri?,
        fileName: String,
        content: String,
        preferSaf: Boolean = true
    ): ManagedFileItem? {
        val cleanName = sanitizeFileName(fileName).ifBlank { "note_${System.currentTimeMillis()}.txt" }
        val finalName = if (cleanName.contains('.')) cleanName else "$cleanName.txt"

        if (preferSaf && linkedTreeUri != null) {
            val safCreated = runCatching {
                val existing = listSafFiles(linkedTreeUri).firstOrNull {
                    it.name.equals(finalName, ignoreCase = true)
                }
                val targetUri = existing?.documentUri ?: run {
                    val treeDocId = DocumentsContract.getTreeDocumentId(linkedTreeUri)
                    val parentUri = DocumentsContract.buildDocumentUriUsingTree(linkedTreeUri, treeDocId)
                    DocumentsContract.createDocument(
                        appContext.contentResolver,
                        parentUri,
                        guessMimeType(finalName),
                        finalName
                    )
                }
                if (targetUri != null) {
                    appContext.contentResolver.openOutputStream(targetUri, "wt")?.use { out ->
                        out.write(content.toByteArray(Charsets.UTF_8))
                    }
                    ManagedFileItem(
                        id = "saf:$finalName",
                        name = finalName,
                        mimeType = guessMimeType(finalName),
                        sizeBytes = content.toByteArray(Charsets.UTF_8).size.toLong(),
                        lastModifiedMs = System.currentTimeMillis(),
                        isSafDocument = true,
                        documentUri = targetUri
                    )
                } else null
            }.getOrNull()
            if (safCreated != null) return safCreated
        }

        return runCatching {
            val outFile = File(vaultDir, finalName)
            outFile.writeText(content, Charsets.UTF_8)
            ManagedFileItem(
                id = "vault:${outFile.name}",
                name = outFile.name,
                mimeType = guessMimeType(outFile.name),
                sizeBytes = outFile.length(),
                lastModifiedMs = outFile.lastModified(),
                isSafDocument = false,
                localFile = outFile
            )
        }.getOrNull()
    }

    fun readFileText(item: ManagedFileItem): String? {
        return runCatching {
            if (item.isSafDocument && item.documentUri != null) {
                appContext.contentResolver.openInputStream(item.documentUri)?.use { input ->
                    input.readBytes().toString(Charsets.UTF_8)
                }
            } else {
                item.localFile?.readText(Charsets.UTF_8)
            }
        }.getOrNull()
    }

    fun writeFileText(item: ManagedFileItem, newContent: String): Boolean {
        return runCatching {
            if (item.isSafDocument && item.documentUri != null) {
                appContext.contentResolver.openOutputStream(item.documentUri, "wt")?.use { out ->
                    out.write(newContent.toByteArray(Charsets.UTF_8))
                }
                true
            } else {
                val f = item.localFile ?: return false
                f.writeText(newContent, Charsets.UTF_8)
                true
            }
        }.getOrDefault(false)
    }

    fun renameFile(item: ManagedFileItem, newName: String): Boolean {
        val clean = sanitizeFileName(newName)
        if (clean.isBlank()) return false
        return runCatching {
            if (item.isSafDocument && item.documentUri != null) {
                DocumentsContract.renameDocument(appContext.contentResolver, item.documentUri, clean) != null
            } else {
                val f = item.localFile ?: return false
                f.renameTo(File(f.parentFile, clean))
            }
        }.getOrDefault(false)
    }

    fun deleteFile(item: ManagedFileItem): Boolean {
        return runCatching {
            if (item.isSafDocument && item.documentUri != null) {
                DocumentsContract.deleteDocument(appContext.contentResolver, item.documentUri)
            } else {
                item.localFile?.delete() == true
            }
        }.getOrDefault(false)
    }

    fun inspectGalleryPhoto(uri: Uri): GalleryPhotoItem {
        var displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "photo.jpg"
        var size = 0L
        runCatching {
            appContext.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) displayName = cursor.getString(nameIdx)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
                }
            }
        }
        return GalleryPhotoItem(uri = uri, displayName = displayName, sizeBytes = size)
    }

    fun copyGalleryPhotoToVaultOrFolder(
        photoUri: Uri,
        linkedTreeUri: Uri?,
        targetFileName: String? = null
    ): ManagedFileItem? {
        val info = inspectGalleryPhoto(photoUri)
        val finalName = sanitizeFileName(targetFileName ?: info.displayName)
            .ifBlank { "photo_${System.currentTimeMillis()}.jpg" }
        val mime = appContext.contentResolver.getType(photoUri) ?: guessMimeType(finalName)

        if (linkedTreeUri != null) {
            val safCopy = runCatching {
                val treeDocId = DocumentsContract.getTreeDocumentId(linkedTreeUri)
                val parentUri = DocumentsContract.buildDocumentUriUsingTree(linkedTreeUri, treeDocId)
                val destUri = DocumentsContract.createDocument(appContext.contentResolver, parentUri, mime, finalName)
                    ?: return@runCatching null
                appContext.contentResolver.openInputStream(photoUri)?.use { input ->
                    appContext.contentResolver.openOutputStream(destUri)?.use { output ->
                        input.copyTo(output)
                    }
                }
                ManagedFileItem(
                    id = "saf:$finalName",
                    name = finalName,
                    mimeType = mime,
                    sizeBytes = info.sizeBytes,
                    lastModifiedMs = System.currentTimeMillis(),
                    isSafDocument = true,
                    documentUri = destUri
                )
            }.getOrNull()
            if (safCopy != null) return safCopy
        }

        return runCatching {
            val outFile = File(vaultDir, finalName)
            appContext.contentResolver.openInputStream(photoUri)?.use { input ->
                outFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            ManagedFileItem(
                id = "vault:${outFile.name}",
                name = outFile.name,
                mimeType = mime,
                sizeBytes = outFile.length(),
                lastModifiedMs = outFile.lastModified(),
                isSafDocument = false,
                localFile = outFile
            )
        }.getOrNull()
    }

    fun buildGalleryDeleteRequest(uris: List<Uri>): PendingIntent? {
        if (uris.isEmpty()) return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return runCatching {
                MediaStore.createDeleteRequest(appContext.contentResolver, uris)
            }.onFailure {
                Log.w(TAG, "createDeleteRequest failed", it)
            }.getOrNull()
        }
        return null
    }

    fun tryHandleVoiceFileCommand(
        rawInput: String,
        linkedTreeUri: Uri?
    ): FileVoiceCommandResult {
        val clean = rawInput.trim()
        if (clean.isEmpty()) return FileVoiceCommandResult.NotMatched
        val isBengali = Regex("[\\u0980-\\u09FF]").containsMatchIn(clean)
        val lower = clean.lowercase(Locale.getDefault())

        // 1. Open Vault / Gallery / Personal Folder
        if (SHOW_GALLERY_REGEX.containsMatchIn(lower)) {
            return FileVoiceCommandResult.Executed(
                replyText = if (isBengali) {
                    "গ্যালারি ও ব্যক্তিগত ফাইল ম্যানেজার খুলেছি।"
                } else {
                    "Opened the Gallery & Personal File Manager."
                },
                openVaultTab = 2
            )
        }

        if (LIST_FILES_REGEX.containsMatchIn(lower)) {
            val files = listFiles(linkedTreeUri)
            val reply = if (files.isEmpty()) {
                if (isBengali) "ফাইল ভল্ট বা লিঙ্ক করা ফোল্ডারে এখনো কোনো ফাইল নেই।"
                else "No files found in your Vault or linked folder yet."
            } else {
                val preview = files.take(5).joinToString(", ") { it.name }
                if (isBengali) "মোট ${files.size}টি ফাইল রয়েছে: $preview"
                else "Found ${files.size} files: $preview"
            }
            return FileVoiceCommandResult.Executed(reply, openVaultTab = 2)
        }

        // 2. Create / Edit file via voice: "<name> নামে ফাইল বানাও: <content>"
        CREATE_FILE_BN_REGEX.find(clean)?.let { m ->
            val fileName = m.groupValues[1].trim()
            val body = m.groupValues[2].trim().ifEmpty { "Created by Bondhu AI" }
            val saved = createOrUpdateTextFile(linkedTreeUri, fileName, body, preferSaf = true)
            if (saved != null) {
                val location = if (saved.isSafDocument) "লিঙ্ক করা ফোল্ডারে" else "Bondhu ভল্টে"
                return FileVoiceCommandResult.Executed(
                    replyText = if (isBengali) "${saved.name} ফাইলটি $location সেভ করেছি।"
                    else "Saved ${saved.name}.",
                    openVaultTab = 2
                )
            }
        }
        CREATE_FILE_EN_REGEX.find(clean)?.let { m ->
            val fileName = m.groupValues[1].trim()
            val body = m.groupValues[2].trim().ifEmpty { "Created by Bondhu AI" }
            val saved = createOrUpdateTextFile(linkedTreeUri, fileName, body, preferSaf = true)
            if (saved != null) {
                return FileVoiceCommandResult.Executed(
                    replyText = "Saved ${saved.name}.",
                    openVaultTab = 2
                )
            }
        }

        // 3. Delete file by name
        DELETE_FILE_REGEX.find(clean)?.let { m ->
            val targetName = (m.groupValues[1].ifBlank { m.groupValues[2] }).trim()
            if (targetName.isNotEmpty()) {
                val files = listFiles(linkedTreeUri)
                val match = files.firstOrNull {
                    it.name.equals(targetName, ignoreCase = true) ||
                        it.name.substringBeforeLast('.').equals(targetName, ignoreCase = true)
                }
                if (match != null && deleteFile(match)) {
                    return FileVoiceCommandResult.Executed(
                        replyText = if (isBengali) "${match.name} ফাইলটি ডিলিট করেছি।"
                        else "Deleted ${match.name}.",
                        openVaultTab = 2
                    )
                }
            }
        }

        return FileVoiceCommandResult.NotMatched
    }

    private fun sanitizeFileName(raw: String): String =
        raw.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_")

    private fun guessMimeType(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        return when (ext) {
            "txt", "log" -> "text/plain"
            "md" -> "text/markdown"
            "html", "htm" -> "text/html"
            "json" -> "application/json"
            "csv" -> "text/csv"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            else -> "text/plain"
        }
    }

    companion object {
        private val SHOW_GALLERY_REGEX = Regex(
            "(?:গ্যালারি\\s*(?:খোলো|দেখাও|ম্যানেজ)|ব্যক্তিগত\\s*ফাইল|ফাইল\\s*ম্যানেজার)|" +
                "\\b(?:open\\s+gallery|manage\\s+gallery|file\\s+manager|open\\s+vault)\\b",
            RegexOption.IGNORE_CASE
        )
        private val LIST_FILES_REGEX = Regex(
            "(?:ফাইলগুলো\\s+দেখাও|সব\\s+ফাইল|ফোল্ডারের\\s+ফাইল)|\\b(?:list\\s+(?:my\\s+)?files|show\\s+files)\\b",
            RegexOption.IGNORE_CASE
        )
        private val CREATE_FILE_BN_REGEX = Regex(
            "^(.+?)\\s+নামে\\s+ফাইল\\s+(?:বানাও|তৈরি\\s+করো|লেখো|সেভ\\s+করো)\\s*[,ঃ:\\-]?\\s*(.*)$",
            RegexOption.IGNORE_CASE
        )
        private val CREATE_FILE_EN_REGEX = Regex(
            "^(?:create|save|write)\\s+(?:a\\s+)?file\\s+(?:named\\s+)?([A-Za-z0-9._-]+)\\s*[,:\\-]?\\s*(.*)$",
            RegexOption.IGNORE_CASE
        )
        private val DELETE_FILE_REGEX = Regex(
            "^(?:ফাইল\\s+)?(.+?)\\s+ফাইল\\s+(?:ডিলিট|মুছে\\s+ফেলো|রিমুভ)\\s*(?:করো)?$|" +
                "^delete\\s+file\\s+(.+)$",
            RegexOption.IGNORE_CASE
        )
    }
}
