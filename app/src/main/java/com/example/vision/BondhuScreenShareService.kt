package com.example.vision

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.example.MainActivity
import com.example.R

private const val TAG = "BondhuScreenShare"
private const val SCREEN_CHANNEL_ID = "bondhu_screen_share_channel"
private const val SCREEN_NOTIFICATION_ID = 9302
private const val MAX_CAPTURE_DIMENSION = 960
private const val FRAME_SAVE_INTERVAL_MS = 1_600L

class BondhuScreenShareService : Service() {

    private var captureThread: HandlerThread? = null
    private var captureHandler: Handler? = null
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var densityDpi: Int = DisplayMetrics.DENSITY_DEFAULT
    private var lastSavedAtMs: Long = 0L

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            Log.i(TAG, "MediaProjection stopped by system or user")
            cleanupProjection()
            stopSelf()
        }

        override fun onCapturedContentResize(width: Int, height: Int) {
            if (width > 0 && height > 0) {
                resizeCaptureSurface(width, height)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        captureThread = HandlerThread("BondhuScreenCaptureThread").apply { start() }
        captureHandler = Handler(captureThread!!.looper)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                cleanupProjection()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_CAPTURE_NOW -> {
                lastSavedAtMs = 0L
                return START_NOT_STICKY
            }
        }

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
            ?: Activity.RESULT_CANCELED
        val projectionData = intent?.let {
            IntentCompat.getParcelableExtra(it, EXTRA_PROJECTION_DATA, Intent::class.java)
        }

        if (resultCode != Activity.RESULT_OK || projectionData == null) {
            Log.w(TAG, "Invalid MediaProjection permission result; stopping service")
            LiveVisionHub.setScreenShareActive(false)
            stopSelf()
            return START_NOT_STICKY
        }

        val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        } else {
            0
        }
        ServiceCompat.startForeground(
            this,
            SCREEN_NOTIFICATION_ID,
            buildNotification(),
            fgType
        )

        startProjectionSession(resultCode, projectionData)
        return START_NOT_STICKY
    }

    private fun startProjectionSession(resultCode: Int, data: Intent) {
        cleanupProjection()
        val manager = getSystemService(MediaProjectionManager::class.java)
        val projection = runCatching {
            manager.getMediaProjection(resultCode, data)
        }.onFailure {
            Log.e(TAG, "getMediaProjection failed", it)
        }.getOrNull()

        if (projection == null) {
            LiveVisionHub.setScreenShareActive(false)
            stopSelf()
            return
        }

        mediaProjection = projection
        projection.registerCallback(projectionCallback, Handler(Looper.getMainLooper()))

        val (rawWidth, rawHeight, dpi) = resolveDisplayDimensions()
        densityDpi = dpi
        val (targetW, targetH) = scaleCaptureBounds(rawWidth, rawHeight)

        val reader = createConfiguredImageReader(targetW, targetH)
        imageReader = reader
        virtualDisplay = runCatching {
            projection.createVirtualDisplay(
                "BondhuScreenVision",
                targetW,
                targetH,
                densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                captureHandler
            )
        }.onFailure {
            Log.e(TAG, "createVirtualDisplay failed", it)
        }.getOrNull()

        if (virtualDisplay == null) {
            cleanupProjection()
            stopSelf()
            return
        }

        LiveVisionHub.setScreenShareActive(true)
    }

    private fun createConfiguredImageReader(width: Int, height: Int): ImageReader {
        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        reader.setOnImageAvailableListener({ r ->
            val image = runCatching { r.acquireLatestImage() }.getOrNull() ?: return@setOnImageAvailableListener
            try {
                val now = System.currentTimeMillis()
                if (now - lastSavedAtMs < FRAME_SAVE_INTERVAL_MS && LiveVisionHub.latestScreenFramePath.value != null) {
                    return@setOnImageAvailableListener
                }
                val plane = image.planes.firstOrNull() ?: return@setOnImageAvailableListener
                val buffer = plane.buffer
                val pixelStride = plane.pixelStride
                val rowStride = plane.rowStride
                val rowPadding = rowStride - pixelStride * image.width
                val bitmapWidth = image.width + rowPadding / pixelStride.coerceAtLeast(1)

                val fullBitmap = Bitmap.createBitmap(bitmapWidth, image.height, Bitmap.Config.ARGB_8888)
                fullBitmap.copyPixelsFromBuffer(buffer)
                val cropped = if (bitmapWidth != image.width) {
                    Bitmap.createBitmap(fullBitmap, 0, 0, image.width, image.height)
                } else {
                    fullBitmap
                }
                if (cropped !== fullBitmap) {
                    fullBitmap.recycle()
                }

                val savedPath = LiveVisionHub.saveBitmapFrame(
                    context = applicationContext,
                    sourceBitmap = cropped,
                    prefix = "screen"
                )
                cropped.recycle()
                if (savedPath != null) {
                    lastSavedAtMs = now
                    LiveVisionHub.updateScreenFrame(savedPath)
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Error capturing screen frame", t)
            } finally {
                runCatching { image.close() }
            }
        }, captureHandler)
        return reader
    }

    private fun resizeCaptureSurface(rawWidth: Int, rawHeight: Int) {
        val projection = mediaProjection ?: return
        val display = virtualDisplay ?: return
        val (targetW, targetH) = scaleCaptureBounds(rawWidth, rawHeight)
        runCatching {
            val oldReader = imageReader
            val newReader = createConfiguredImageReader(targetW, targetH)
            imageReader = newReader
            display.resize(targetW, targetH, densityDpi)
            display.surface = newReader.surface
            oldReader?.close()
        }.onFailure {
            Log.w(TAG, "Failed resizing virtual display; keeping existing surface", it)
            if (mediaProjection !== projection) return
        }
    }

    private fun resolveDisplayDimensions(): Triple<Int, Int, Int> {
        val wm = getSystemService(WindowManager::class.java)
        val dpi = resources.configuration.densityDpi.takeIf { it > 0 }
            ?: resources.displayMetrics.densityDpi
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.maximumWindowMetrics.bounds
            Triple(bounds.width().coerceAtLeast(360), bounds.height().coerceAtLeast(640), dpi)
        } else {
            val dm = resources.displayMetrics
            Triple(dm.widthPixels.coerceAtLeast(360), dm.heightPixels.coerceAtLeast(640), dpi)
        }
    }

    private fun scaleCaptureBounds(width: Int, height: Int): Pair<Int, Int> {
        val maxSide = maxOf(width, height)
        if (maxSide <= MAX_CAPTURE_DIMENSION) return width to height
        val ratio = MAX_CAPTURE_DIMENSION.toFloat() / maxSide.toFloat()
        val w = (width * ratio).toInt().coerceAtLeast(240)
        val h = (height * ratio).toInt().coerceAtLeast(240)
        return w to h
    }

    private fun cleanupProjection() {
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { imageReader?.close() }
        imageReader = null
        runCatching { mediaProjection?.unregisterCallback(projectionCallback) }
        runCatching { mediaProjection?.stop() }
        mediaProjection = null
        LiveVisionHub.setScreenShareActive(false)
    }

    override fun onDestroy() {
        cleanupProjection()
        runCatching { captureThread?.quitSafely() }
        captureThread = null
        captureHandler = null
        super.onDestroy()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            if (manager?.getNotificationChannel(SCREEN_CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    SCREEN_CHANNEL_ID,
                    "Bondhu Screen Share Vision",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Allows Bondhu AI to see your screen and help in Bangla/Banglish"
                }
                manager?.createNotificationChannel(channel)
            }
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, BondhuScreenShareService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, SCREEN_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Bondhu Screen Share Active")
            .setContentText("Bondhu AI আপনার স্ক্রিন দেখে সাহায্য করতে প্রস্তুত।")
            .setOngoing(true)
            .setContentIntent(openPending)
            .addAction(0, getString(R.string.screen_share_stop), stopPending)
            .build()
    }

    companion object {
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_PROJECTION_DATA = "extra_projection_data"
        const val ACTION_STOP = "com.example.vision.STOP_SCREEN_SHARE"
        const val ACTION_CAPTURE_NOW = "com.example.vision.CAPTURE_NOW"

        fun start(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, BondhuScreenShareService::class.java).apply {
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_PROJECTION_DATA, data)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, BondhuScreenShareService::class.java))
            }
            LiveVisionHub.setScreenShareActive(false)
        }
    }
}
