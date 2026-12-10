package com.example.vision

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.UUID

private const val TAG = "LiveVisionHub"
private const val MAX_VISION_DIMENSION = 1280
private const val MAX_STORED_VISION_FRAMES = 14

enum class VisualInputSource {
    ATTACHMENT,
    LIVE_CAMERA,
    SHARE_SCREEN
}

object LiveVisionHub {
    private val _isScreenShareActive = MutableStateFlow(false)
    val isScreenShareActive: StateFlow<Boolean> = _isScreenShareActive.asStateFlow()

    private val _latestScreenFramePath = MutableStateFlow<String?>(null)
    val latestScreenFramePath: StateFlow<String?> = _latestScreenFramePath.asStateFlow()

    private val _latestCameraFramePath = MutableStateFlow<String?>(null)
    val latestCameraFramePath: StateFlow<String?> = _latestCameraFramePath.asStateFlow()

    @Volatile
    var cameraSnapshotRequester: (suspend () -> String?)? = null

    fun setScreenShareActive(active: Boolean) {
        _isScreenShareActive.value = active
        if (!active) {
            _latestScreenFramePath.value = null
        }
    }

    fun updateScreenFrame(path: String?) {
        _latestScreenFramePath.value = path
    }

    fun updateCameraFrame(path: String?) {
        _latestCameraFramePath.value = path
    }

    suspend fun captureFreshCameraFrameOrLatest(): String? {
        val requester = cameraSnapshotRequester
        if (requester != null) {
            val fresh = runCatching { requester() }.getOrNull()
            if (!fresh.isNullOrBlank()) {
                _latestCameraFramePath.value = fresh
                return fresh
            }
        }
        return _latestCameraFramePath.value?.takeIf { File(it).exists() }
    }

    fun saveBitmapFrame(
        context: Context,
        sourceBitmap: Bitmap,
        prefix: String,
        rotationDegrees: Int = 0
    ): String? {
        return runCatching {
            val oriented = if (rotationDegrees != 0) {
                val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
                Bitmap.createBitmap(
                    sourceBitmap,
                    0,
                    0,
                    sourceBitmap.width,
                    sourceBitmap.height,
                    matrix,
                    true
                )
            } else {
                sourceBitmap
            }

            val maxSide = maxOf(oriented.width, oriented.height)
            val scaled = if (maxSide > MAX_VISION_DIMENSION) {
                val ratio = MAX_VISION_DIMENSION.toFloat() / maxSide.toFloat()
                val w = (oriented.width * ratio).toInt().coerceAtLeast(1)
                val h = (oriented.height * ratio).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(oriented, w, h, true)
            } else {
                oriented
            }

            val dir = File(context.filesDir, "bondhu_vision").apply { mkdirs() }
            val outFile = File(dir, "${prefix}_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.jpg")
            outFile.outputStream().use { stream ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 86, stream)
            }

            if (scaled !== oriented && scaled !== sourceBitmap) {
                scaled.recycle()
            }
            if (oriented !== sourceBitmap) {
                oriented.recycle()
            }

            pruneOldFrames(dir)
            outFile.absolutePath
        }.onFailure {
            Log.w(TAG, "Failed saving vision frame ($prefix)", it)
        }.getOrNull()
    }

    private fun pruneOldFrames(dir: File) {
        val files = dir.listFiles()?.sortedByDescending { it.lastModified() }.orEmpty()
        if (files.size > MAX_STORED_VISION_FRAMES) {
            files.drop(MAX_STORED_VISION_FRAMES).forEach { old ->
                runCatching { old.delete() }
            }
        }
    }
}
