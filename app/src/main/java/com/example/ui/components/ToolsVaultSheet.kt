package com.example.ui.components

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ai.OfflineMathParser
import com.example.control.MfsProvider
import com.example.control.PendingMfsPayment
import com.example.data.GalleryPhotoItem
import com.example.data.ManagedFileItem
import com.example.data.TransactionTypes
import com.example.data.local.OfflineKnowledgeEntity
import com.example.data.local.OfflineNoteEntity
import com.example.data.local.OfflineTransactionEntity
import com.example.ui.theme.LocalBondhuColors
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun VaultQuickLaunchStrip(
    notesCount: Int,
    txCount: Int,
    filesCount: Int,
    onOpenTab: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val bondhuColors = LocalBondhuColors.current

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        VaultStripChip(
            label = "OFFLINE DB",
            badge = if (notesCount > 0) "$notesCount" else null,
            icon = Icons.Rounded.Psychology,
            accent = bondhuColors.hudCyan,
            onClick = { onOpenTab(0) },
            modifier = Modifier
                .weight(1f)
                .testTag("vault_tab_offline_chip")
        )
        VaultStripChip(
            label = "MFS & PAY",
            badge = if (txCount > 0) "$txCount" else null,
            icon = Icons.Rounded.AccountBalanceWallet,
            accent = bondhuColors.hudGreen,
            onClick = { onOpenTab(1) },
            modifier = Modifier
                .weight(1f)
                .testTag("vault_tab_mfs_chip")
        )
        VaultStripChip(
            label = "FILES & GALLERY",
            badge = if (filesCount > 0) "$filesCount" else null,
            icon = Icons.Rounded.FolderOpen,
            accent = bondhuColors.hudAmber,
            onClick = { onOpenTab(2) },
            modifier = Modifier
                .weight(1f)
                .testTag("vault_tab_files_chip")
        )
    }
}

@Composable
private fun VaultStripChip(
    label: String,
    badge: String?,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bondhuColors = LocalBondhuColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .background(bondhuColors.hudPanelBg)
            .border(1.dp, accent.copy(alpha = 0.62f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = accent,
            modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.5.sp,
                fontSize = 10.sp
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (!badge.isNullOrBlank()) {
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = badge,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp
                ),
                color = Color.Black,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(accent)
                    .padding(horizontal = 5.dp, vertical = 1.dp)
            )
        }
    }
}

@Composable
fun MfsPaymentConfirmCard(
    payment: PendingMfsPayment,
    onConfirmOpenApp: () -> Unit,
    onDialUssd: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bondhuColors = LocalBondhuColors.current
    val amountText = if (payment.amount > 0.0) {
        "${OfflineMathParser.formatNumber(payment.amount)} টাকা"
    } else {
        "পরিমাণ অ্যাপে লিখুন"
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        bondhuColors.hudGreen.copy(alpha = 0.16f),
                        bondhuColors.hudPanelBg
                    )
                )
            )
            .border(1.3.dp, bondhuColors.hudGreen.copy(alpha = 0.85f), RoundedCornerShape(14.dp))
            .padding(12.dp)
            .testTag("mfs_payment_confirm_card"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AccountBalanceWallet,
                    contentDescription = null,
                    tint = bondhuColors.hudGreen,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "${payment.provider.bnName} পেমেন্ট প্রস্তুতি",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(R.string.image_dialog_cancel),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Text(
            text = "প্রাপক: ${payment.recipientDisplay}" +
                (if (!payment.phoneNumber.isNullOrBlank()) " (${payment.phoneNumber})" else "") +
                "\nপরিমাণ: $amountText",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )

        Text(
            text = "নিরাপত্তার জন্য নম্বর কপি করে ${payment.provider.bnName} অ্যাপ খোলা হবে এবং অফলাইন লেজারে সেভ থাকবে। অ্যাপের ভেতরে PIN দিয়ে নিশ্চিত করুন।",
            style = MaterialTheme.typography.labelSmall,
            color = bondhuColors.textMuted
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onConfirmOpenApp,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = bondhuColors.hudGreen,
                    contentColor = Color.Black
                ),
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("mfs_confirm_open_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "নম্বর কপি + ${payment.provider.bnName}",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            OutlinedButton(
                onClick = onDialUssd,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, bondhuColors.hudCyan),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = bondhuColors.hudCyan),
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = Icons.Rounded.Dialpad,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = payment.provider.ussdCode,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsVaultSheet(
    initialTab: Int,
    notes: List<OfflineNoteEntity>,
    transactions: List<OfflineTransactionEntity>,
    knowledgeItems: List<OfflineKnowledgeEntity>,
    managedFiles: List<ManagedFileItem>,
    galleryPhotos: List<GalleryPhotoItem>,
    linkedFolderName: String?,
    onSaveNote: (String, String) -> Unit,
    onDeleteNote: (String) -> Unit,
    onTeachKnowledge: (String, String) -> Unit,
    onDeleteKnowledge: (String) -> Unit,
    onQuickMfsPay: (MfsProvider, String, String?, Double) -> Unit,
    onDialUssd: (MfsProvider) -> Unit,
    onRecordTransaction: (String, String, String, Double) -> Unit,
    onDeleteTransaction: (String) -> Unit,
    onLinkSafFolderClick: () -> Unit,
    onUnlinkSafFolderClick: () -> Unit,
    onCreateFile: (String, String) -> Unit,
    onReadFile: suspend (ManagedFileItem) -> String?,
    onUpdateFileContent: (ManagedFileItem, String) -> Unit,
    onRenameFile: (ManagedFileItem, String) -> Unit,
    onDeleteFile: (ManagedFileItem) -> Unit,
    onPickGalleryPhotosClick: () -> Unit,
    onCopyGalleryPhoto: (GalleryPhotoItem) -> Unit,
    onAnalyzeGalleryPhoto: (Uri) -> Unit,
    onDeleteGalleryPhoto: (GalleryPhotoItem) -> Unit,
    onDismiss: () -> Unit
) {
    val bondhuColors = LocalBondhuColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val coroutineScope = rememberCoroutineScope()
    var activeTab by remember(initialTab) { mutableStateOf(initialTab.coerceIn(0, 2)) }

    // File editor dialog state
    var editingFile by remember { mutableStateOf<ManagedFileItem?>(null) }
    var editingFileName by remember { mutableStateOf("") }
    var editingFileContent by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = bondhuColors.canvasBackground,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Sheet Title + Tab Switcher
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = bondhuColors.hudCyan,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = "Bondhu Vault • Pay • Offline Brain",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(bondhuColors.hudPanelBg)
                    .border(1.dp, bondhuColors.cardBorder, RoundedCornerShape(12.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf("অফলাইন DB", "MFS ও হিসাব", "ফাইল ও গ্যালারি").forEachIndexed { idx, title ->
                    val selected = activeTab == idx
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (selected) bondhuColors.hudCyan else Color.Transparent)
                            .clickable { activeTab = idx }
                            .padding(horizontal = 6.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (selected) Color.Black else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            textAlign = TextAlign.Center,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            when (activeTab) {
                0 -> OfflineDbTabContent(
                    notes = notes,
                    knowledgeItems = knowledgeItems,
                    onSaveNote = onSaveNote,
                    onDeleteNote = onDeleteNote,
                    onTeachKnowledge = onTeachKnowledge,
                    onDeleteKnowledge = onDeleteKnowledge
                )
                1 -> MfsFinanceTabContent(
                    transactions = transactions,
                    onQuickMfsPay = onQuickMfsPay,
                    onDialUssd = onDialUssd,
                    onRecordTransaction = onRecordTransaction,
                    onDeleteTransaction = onDeleteTransaction
                )
                else -> FilesAndGalleryTabContent(
                    managedFiles = managedFiles,
                    galleryPhotos = galleryPhotos,
                    linkedFolderName = linkedFolderName,
                    onLinkSafFolderClick = onLinkSafFolderClick,
                    onUnlinkSafFolderClick = onUnlinkSafFolderClick,
                    onCreateFile = onCreateFile,
                    onOpenEditFile = { item ->
                        coroutineScope.launch {
                            val loaded = onReadFile(item).orEmpty()
                            editingFile = item
                            editingFileName = item.name
                            editingFileContent = loaded
                        }
                    },
                    onDeleteFile = onDeleteFile,
                    onPickGalleryPhotosClick = onPickGalleryPhotosClick,
                    onCopyGalleryPhoto = onCopyGalleryPhoto,
                    onAnalyzeGalleryPhoto = { uri ->
                        onAnalyzeGalleryPhoto(uri)
                        onDismiss()
                    },
                    onDeleteGalleryPhoto = onDeleteGalleryPhoto
                )
            }
        }
    }

    val currentEdit = editingFile
    if (currentEdit != null) {
        AlertDialog(
            onDismissRequest = { editingFile = null },
            containerColor = bondhuColors.hudPanelBg,
            shape = RoundedCornerShape(18.dp),
            title = {
                Text(
                    text = "ফাইল এডিট ও রিনেম",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editingFileName,
                        onValueChange = { editingFileName = it },
                        label = { Text("ফাইলের নাম") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = bondhuColors.hudCyan,
                            unfocusedBorderColor = bondhuColors.cardBorder
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editingFileContent,
                        onValueChange = { editingFileContent = it },
                        label = { Text("ফাইলের লেখা / ডেটা") },
                        minLines = 4,
                        maxLines = 8,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = bondhuColors.hudCyan,
                            unfocusedBorderColor = bondhuColors.cardBorder
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateFileContent(currentEdit, editingFileContent)
                        val cleanName = editingFileName.trim()
                        if (cleanName.isNotEmpty() && cleanName != currentEdit.name) {
                            onRenameFile(currentEdit, cleanName)
                        }
                        editingFile = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = bondhuColors.hudCyan,
                        contentColor = Color.Black
                    )
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("সেভ করুন")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingFile = null }) {
                    Text(stringResource(R.string.image_dialog_cancel))
                }
            }
        )
    }
}

@Composable
private fun OfflineDbTabContent(
    notes: List<OfflineNoteEntity>,
    knowledgeItems: List<OfflineKnowledgeEntity>,
    onSaveNote: (String, String) -> Unit,
    onDeleteNote: (String) -> Unit,
    onTeachKnowledge: (String, String) -> Unit,
    onDeleteKnowledge: (String) -> Unit
) {
    val bondhuColors = LocalBondhuColors.current
    var noteTitle by remember { mutableStateOf("") }
    var noteBody by remember { mutableStateOf("") }
    var teachQuestion by remember { mutableStateOf("") }
    var teachAnswer by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Offline Notes Section
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(bondhuColors.hudPanelBg)
                .border(1.dp, bondhuColors.hudCyan.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "অফলাইন পার্সোনাল নোট (${notes.size})",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = bondhuColors.hudCyan
            )
            OutlinedTextField(
                value = noteTitle,
                onValueChange = { noteTitle = it },
                placeholder = { Text("শিরোনাম (ঐচ্ছিক)", style = MaterialTheme.typography.bodySmall) },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = noteBody,
                onValueChange = { noteBody = it },
                placeholder = { Text("গুরুত্বপূর্ণ তথ্য, পাসওয়ার্ড ক্লু বা কাজ লিখুন…", style = MaterialTheme.typography.bodySmall) },
                maxLines = 3,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    if (noteBody.isNotBlank()) {
                        onSaveNote(noteTitle, noteBody)
                        noteTitle = ""
                        noteBody = ""
                    }
                },
                enabled = noteBody.isNotBlank(),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = bondhuColors.hudCyan,
                    contentColor = Color.Black
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.NoteAdd, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("অফলাইন নোটে সেভ করুন", fontWeight = FontWeight.Bold)
            }

            notes.take(8).forEach { note ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(bondhuColors.canvasBackground)
                        .border(1.dp, bondhuColors.cardBorder, RoundedCornerShape(10.dp))
                        .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = note.title,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = note.content,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = { onDeleteNote(note.id) }) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete note", tint = bondhuColors.hudDangerRed)
                    }
                }
            }
        }

        // Teachable Offline Knowledge Base
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(bondhuColors.hudPanelBg)
                .border(1.dp, bondhuColors.hudGreen.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "অফলাইন নলেজ ব্যাংক (${knowledgeItems.size}) — Bondhu-কে শেখান",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = bondhuColors.hudGreen
            )
            OutlinedTextField(
                value = teachQuestion,
                onValueChange = { teachQuestion = it },
                placeholder = { Text("প্রশ্ন বা কীওয়ার্ড (যেমন: আমার দোকানের ঠিকানা)", style = MaterialTheme.typography.bodySmall) },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = teachAnswer,
                onValueChange = { teachAnswer = it },
                placeholder = { Text("উত্তর (ইন্টারনেট ছাড়াই বলবে)…", style = MaterialTheme.typography.bodySmall) },
                maxLines = 2,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    if (teachQuestion.isNotBlank() && teachAnswer.isNotBlank()) {
                        onTeachKnowledge(teachQuestion, teachAnswer)
                        teachQuestion = ""
                        teachAnswer = ""
                    }
                },
                enabled = teachQuestion.isNotBlank() && teachAnswer.isNotBlank(),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = bondhuColors.hudGreen,
                    contentColor = Color.Black
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("অফলাইন মেমোরিতে শেখান", fontWeight = FontWeight.Bold)
            }

            knowledgeItems.take(8).forEach { item ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(bondhuColors.canvasBackground)
                        .border(1.dp, bondhuColors.cardBorder, RoundedCornerShape(10.dp))
                        .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${if (item.isUserTaught) "★ " else ""}${item.question}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (item.isUserTaught) bondhuColors.hudGreen else bondhuColors.hudCyan
                        )
                        Text(
                            text = item.answerBn,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (item.isUserTaught) {
                        IconButton(onClick = { onDeleteKnowledge(item.id) }) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete", tint = bondhuColors.hudDangerRed)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MfsFinanceTabContent(
    transactions: List<OfflineTransactionEntity>,
    onQuickMfsPay: (MfsProvider, String, String?, Double) -> Unit,
    onDialUssd: (MfsProvider) -> Unit,
    onRecordTransaction: (String, String, String, Double) -> Unit,
    onDeleteTransaction: (String) -> Unit
) {
    val bondhuColors = LocalBondhuColors.current
    var selectedProvider by remember { mutableStateOf(MfsProvider.BKASH) }
    var mfsPhone by remember { mutableStateOf("") }
    var mfsAmount by remember { mutableStateOf("") }
    var txLabel by remember { mutableStateOf("") }
    var txAmount by remember { mutableStateOf("") }

    val totalIncome = remember(transactions) {
        transactions.filter { it.type == TransactionTypes.INCOME }.sumOf { it.amount }
    }
    val totalOut = remember(transactions) {
        transactions.filter { it.type != TransactionTypes.INCOME }.sumOf { it.amount }
    }
    val dateFmt = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.US) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Quick MFS Send Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(bondhuColors.hudPanelBg)
                .border(1.dp, bondhuColors.hudGreen.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "দ্রুত MFS পেমেন্ট (bKash • Nagad • Rocket • Upay)",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = bondhuColors.hudGreen
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MfsProvider.entries.forEach { provider ->
                    val selected = selectedProvider == provider
                    Text(
                        text = provider.bnName,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (selected) Color.Black else bondhuColors.hudCyan,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (selected) bondhuColors.hudCyan else bondhuColors.canvasBackground)
                            .border(1.dp, bondhuColors.hudCyan, RoundedCornerShape(50))
                            .clickable { selectedProvider = provider }
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    )
                }
            }
            OutlinedTextField(
                value = mfsPhone,
                onValueChange = { mfsPhone = it },
                placeholder = { Text("প্রাপকের নম্বর বা নাম (যেমন: 017...)", style = MaterialTheme.typography.bodySmall) },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = mfsAmount,
                onValueChange = { mfsAmount = it },
                placeholder = { Text("টাকার পরিমাণ (যেমন: 500)", style = MaterialTheme.typography.bodySmall) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        val amt = mfsAmount.trim().toDoubleOrNull() ?: 0.0
                        val cleanPhone = mfsPhone.trim()
                        onQuickMfsPay(
                            selectedProvider,
                            cleanPhone.ifEmpty { selectedProvider.bnName },
                            cleanPhone.ifEmpty { null },
                            amt
                        )
                        mfsPhone = ""
                        mfsAmount = ""
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = bondhuColors.hudGreen,
                        contentColor = Color.Black
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("কপি ও ${selectedProvider.bnName} খুলুন", fontWeight = FontWeight.Bold, maxLines = 1)
                }
                OutlinedButton(
                    onClick = { onDialUssd(selectedProvider) },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, bondhuColors.hudCyan)
                ) {
                    Text(selectedProvider.ussdCode, color = bondhuColors.hudCyan, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Offline Financial Ledger & Expense Tracker
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(bondhuColors.hudPanelBg)
                .border(1.dp, bondhuColors.hudCyan.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "অফলাইন আর্থিক হিসাব ও লেনদেন লেজার",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = bondhuColors.hudCyan
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LedgerStatBox("আয়", "${OfflineMathParser.formatNumber(totalIncome)} ৳", bondhuColors.hudGreen, Modifier.weight(1f))
                LedgerStatBox("খরচ / সেন্ড", "${OfflineMathParser.formatNumber(totalOut)} ৳", bondhuColors.hudAmber, Modifier.weight(1f))
                LedgerStatBox("নেট", "${OfflineMathParser.formatNumber(totalIncome - totalOut)} ৳", bondhuColors.hudCyan, Modifier.weight(1f))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = txLabel,
                    onValueChange = { txLabel = it },
                    placeholder = { Text("বিবরণ (যেমন: বাজার)", style = MaterialTheme.typography.bodySmall) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1.3f)
                )
                OutlinedTextField(
                    value = txAmount,
                    onValueChange = { txAmount = it },
                    placeholder = { Text("টাকা", style = MaterialTheme.typography.bodySmall) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(0.9f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        val amt = txAmount.trim().toDoubleOrNull() ?: 0.0
                        if (amt > 0.0) {
                            onRecordTransaction(TransactionTypes.EXPENSE, "Cash", txLabel.ifBlank { "খরচ" }, amt)
                            txLabel = ""
                            txAmount = ""
                        }
                    },
                    enabled = (txAmount.trim().toDoubleOrNull() ?: 0.0) > 0.0,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = bondhuColors.hudAmber, contentColor = Color.Black),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("- খরচ যোগ", fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = {
                        val amt = txAmount.trim().toDoubleOrNull() ?: 0.0
                        if (amt > 0.0) {
                            onRecordTransaction(TransactionTypes.INCOME, "Cash", txLabel.ifBlank { "আয়" }, amt)
                            txLabel = ""
                            txAmount = ""
                        }
                    },
                    enabled = (txAmount.trim().toDoubleOrNull() ?: 0.0) > 0.0,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = bondhuColors.hudGreen, contentColor = Color.Black),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("+ আয় যোগ", fontWeight = FontWeight.Bold)
                }
            }

            transactions.take(10).forEach { tx ->
                val isIncome = tx.type == TransactionTypes.INCOME
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(bondhuColors.canvasBackground)
                        .border(1.dp, bondhuColors.cardBorder, RoundedCornerShape(10.dp))
                        .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${if (isIncome) "+" else "-"}${OfflineMathParser.formatNumber(tx.amount)} ৳ • ${tx.recipient}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (isIncome) bondhuColors.hudGreen else bondhuColors.hudAmber
                        )
                        Text(
                            text = "${tx.provider} • ${dateFmt.format(Date(tx.createdAt))}",
                            style = MaterialTheme.typography.labelSmall,
                            color = bondhuColors.textMuted
                        )
                    }
                    IconButton(onClick = { onDeleteTransaction(tx.id) }) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete transaction", tint = bondhuColors.hudDangerRed)
                    }
                }
            }
        }
    }
}

@Composable
private fun LedgerStatBox(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val bondhuColors = LocalBondhuColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bondhuColors.canvasBackground)
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            .padding(vertical = 8.dp, horizontal = 4.dp)
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = bondhuColors.textMuted)
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun FilesAndGalleryTabContent(
    managedFiles: List<ManagedFileItem>,
    galleryPhotos: List<GalleryPhotoItem>,
    linkedFolderName: String?,
    onLinkSafFolderClick: () -> Unit,
    onUnlinkSafFolderClick: () -> Unit,
    onCreateFile: (String, String) -> Unit,
    onOpenEditFile: (ManagedFileItem) -> Unit,
    onDeleteFile: (ManagedFileItem) -> Unit,
    onPickGalleryPhotosClick: () -> Unit,
    onCopyGalleryPhoto: (GalleryPhotoItem) -> Unit,
    onAnalyzeGalleryPhoto: (Uri) -> Unit,
    onDeleteGalleryPhoto: (GalleryPhotoItem) -> Unit
) {
    val bondhuColors = LocalBondhuColors.current
    var newFileName by remember { mutableStateOf("") }
    var newFileContent by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // SAF Personal Folder Link Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(bondhuColors.hudPanelBg)
                .border(1.dp, bondhuColors.hudAmber.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "ব্যক্তিগত ফোল্ডার ও ফাইল ম্যানেজার (SAF)",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = bondhuColors.hudAmber
            )
            Text(
                text = if (!linkedFolderName.isNullOrBlank()) {
                    "লিঙ্ক করা ফোল্ডার: $linkedFolderName — সরাসরি ফাইল তৈরি, এডিট ও ডিলিট সচল।"
                } else {
                    "আপনার ফোনের যেকোনো ফোল্ডার (যেমন Documents/Notes) একবার লিঙ্ক করলে Bondhu সেখানে ফাইল তৈরি, এডিট ও ডিলিট করতে পারবে।"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onLinkSafFolderClick,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = bondhuColors.hudAmber,
                        contentColor = Color.Black
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (linkedFolderName.isNullOrBlank()) "ফোল্ডার লিঙ্ক করুন" else "ফোল্ডার বদলান",
                        fontWeight = FontWeight.Bold
                    )
                }
                if (!linkedFolderName.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = onUnlinkSafFolderClick,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, bondhuColors.hudDangerRed)
                    ) {
                        Text("আনলিঙ্ক", color = bondhuColors.hudDangerRed)
                    }
                }
            }

            OutlinedTextField(
                value = newFileName,
                onValueChange = { newFileName = it },
                placeholder = { Text("নতুন ফাইলের নাম (যেমন: plan.txt)", style = MaterialTheme.typography.bodySmall) },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = newFileContent,
                onValueChange = { newFileContent = it },
                placeholder = { Text("ফাইলের লেখা লিখুন…", style = MaterialTheme.typography.bodySmall) },
                maxLines = 3,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    val name = newFileName.trim().ifBlank { "note_${System.currentTimeMillis()}.txt" }
                    onCreateFile(name, newFileContent)
                    newFileName = ""
                    newFileContent = ""
                },
                enabled = newFileName.isNotBlank() || newFileContent.isNotBlank(),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = bondhuColors.hudCyan,
                    contentColor = Color.Black
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (linkedFolderName != null) "$linkedFolderName ফোল্ডারে তৈরি করুন" else "Bondhu ভল্টে ফাইল তৈরি করুন",
                    fontWeight = FontWeight.Bold
                )
            }

            if (managedFiles.isEmpty()) {
                Text(
                    text = "এখনো কোনো ফাইল নেই।",
                    style = MaterialTheme.typography.bodySmall,
                    color = bondhuColors.textMuted
                )
            } else {
                managedFiles.take(15).forEach { file ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(bondhuColors.canvasBackground)
                            .border(1.dp, bondhuColors.cardBorder, RoundedCornerShape(10.dp))
                            .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = file.name,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${if (file.isSafDocument) "SAF ফোল্ডার" else "Vault"} • ${file.sizeBytes} bytes",
                                style = MaterialTheme.typography.labelSmall,
                                color = bondhuColors.textMuted
                            )
                        }
                        IconButton(onClick = { onOpenEditFile(file) }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit file", tint = bondhuColors.hudCyan)
                        }
                        IconButton(onClick = { onDeleteFile(file) }) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete file", tint = bondhuColors.hudDangerRed)
                        }
                    }
                }
            }
        }

        // Gallery Manager (Photo Picker + MediaStore.createDeleteRequest)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(bondhuColors.hudPanelBg)
                .border(1.dp, bondhuColors.hudCyan.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "গ্যালারি ম্যানেজার (দেখুন • কপি • বিশ্লেষণ • ডিলিট)",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = bondhuColors.hudCyan
            )
            Button(
                onClick = onPickGalleryPhotosClick,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = bondhuColors.hudCyan,
                    contentColor = Color.Black
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("গ্যালারি থেকে ছবি বাছুন", fontWeight = FontWeight.Bold)
            }

            if (galleryPhotos.isEmpty()) {
                Text(
                    text = "উপরের বাটনে ক্লিক করে গ্যালারির ছবি বাছলে সেগুলো ভল্টে কপি, বিশ্লেষণ বা ডিভাইস গ্যালারি থেকে ডিলিট করতে পারবেন।",
                    style = MaterialTheme.typography.bodySmall,
                    color = bondhuColors.textMuted
                )
            } else {
                galleryPhotos.forEach { photo ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(bondhuColors.canvasBackground)
                            .border(1.dp, bondhuColors.cardBorder, RoundedCornerShape(10.dp))
                            .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = photo.displayName,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${photo.sizeBytes / 1024} KB",
                                style = MaterialTheme.typography.labelSmall,
                                color = bondhuColors.textMuted
                            )
                        }
                        IconButton(onClick = { onAnalyzeGalleryPhoto(photo.uri) }) {
                            Icon(Icons.Rounded.Visibility, contentDescription = "Analyze photo", tint = bondhuColors.hudGreen)
                        }
                        IconButton(onClick = { onCopyGalleryPhoto(photo) }) {
                            Icon(Icons.Rounded.Save, contentDescription = "Copy to vault", tint = bondhuColors.hudCyan)
                        }
                        IconButton(onClick = { onDeleteGalleryPhoto(photo) }) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete from gallery", tint = bondhuColors.hudDangerRed)
                        }
                    }
                }
            }
        }
    }
}
