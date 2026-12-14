package com.example.ui.components

import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.ui.theme.LocalBondhuColors
import com.example.vision.LiveVisionHub
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.Executors
import kotlin.coroutines.resume

private const val TAG = "LiveCameraVisionPanel"
private const val ANALYSIS_FRAME_INTERVAL_MS = 2_200L

@Composable
fun LiveCameraVisionPanel(
    useBackCamera: Boolean,
    isBusy: Boolean,
    onFlipCamera: () -> Unit,
    onCaptureAndAsk: () -> Unit,
    onFallbackSnapPhoto: () -> Unit,
    onFallbackPickPhoto: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val bondhuColors = LocalBondhuColors.current
    val panelShape = rememberHudChamferShape(14.dp)

    var cameraBindError by remember { mutableStateOf<String?>(null) }
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    var activeImageCapture by remember { mutableStateOf<ImageCapture?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            LiveVisionHub.cameraSnapshotRequester = null
            LiveVisionHub.updateCameraFrame(null)
            runCatching { cameraExecutor.shutdown() }
        }
    }

    LaunchedEffect(useBackCamera, lifecycleOwner) {
        cameraBindError = null
        val future = runCatching { ProcessCameraProvider.getInstance(context) }.getOrNull()
        if (future == null) {
            cameraBindError = "ক্যামেরা প্রিভিউ পাওয়া যায়নি।"
            return@LaunchedEffect
        }

        future.addListener(
            {
                runCatching {
                    val provider = future.get()
                    val selector = if (useBackCamera) {
                        CameraSelector.DEFAULT_BACK_CAMERA
                    } else {
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    }

                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    val imageCapture = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .build()

                    var lastAnalyzedMs = 0L
                    val imageAnalysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                        .apply {
                            setAnalyzer(cameraExecutor) { proxy ->
                                val now = System.currentTimeMillis()
                                if (now - lastAnalyzedMs >= ANALYSIS_FRAME_INTERVAL_MS) {
                                    lastAnalyzedMs = now
                                    saveImageProxyFrame(context, proxy, "cam")?.let { path ->
                                        LiveVisionHub.updateCameraFrame(path)
                                    }
                                }
                                proxy.close()
                            }
                        }

                    provider.unbindAll()
                    provider.bindToLifecycle(
                        lifecycleOwner,
                        selector,
                        preview,
                        imageCapture,
                        imageAnalysis
                    )
                    activeImageCapture = imageCapture
                    LiveVisionHub.cameraSnapshotRequester = {
                        captureSingleCameraFrame(context, imageCapture, cameraExecutor)
                    }
                    cameraBindError = null
                }.onFailure { throwable ->
                    Log.w(TAG, "CameraX bind failed", throwable)
                    activeImageCapture = null
                    LiveVisionHub.cameraSnapshotRequester = null
                    cameraBindError = "লাইভ ক্যামেরা প্রিভিউ চালু করা যায়নি।"
                }
            },
            ContextCompat.getMainExecutor(context)
        )
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(panelShape)
            .background(bondhuColors.hudPanelBg)
            .border(1.3.dp, bondhuColors.hudCyan.copy(alpha = 0.85f), panelShape)
            .padding(10.dp)
            .testTag("live_camera_panel")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(bondhuColors.hudGreen)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.live_camera_badge),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = bondhuColors.hudCyan,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onFlipCamera,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("flip_live_camera_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Cameraswitch,
                    contentDescription = stringResource(R.string.cd_flip_camera),
                    tint = bondhuColors.hudCyan,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("close_live_camera_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.cd_close_live_camera),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(196.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color.Black.copy(alpha = 0.85f))
                .border(1.dp, bondhuColors.hudCyan.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
        ) {
            if (cameraBindError == null) {
                AndroidView(
                    factory = { previewView },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        text = cameraBindError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onFallbackSnapPhoto,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PhotoCamera,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.live_camera_snap_fallback))
                        }
                        OutlinedButton(
                            onClick = onFallbackPickPhoto,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PhotoLibrary,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.live_camera_pick_fallback))
                        }
                    }
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Button(
                onClick = onCaptureAndAsk,
                enabled = !isBusy && activeImageCapture != null,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = bondhuColors.hudCyan,
                    contentColor = Color.Black
                ),
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("live_camera_capture_ask_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.live_camera_capture_ask),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                )
            }
            OutlinedButton(
                onClick = onFallbackSnapPhoto,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = Icons.Rounded.PhotoCamera,
                    contentDescription = stringResource(R.string.live_camera_snap_fallback),
                    tint = bondhuColors.hudCyan,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

private fun saveImageProxyFrame(
    context: android.content.Context,
    proxy: ImageProxy,
    prefix: String
): String? = runCatching {
    val bmp = proxy.toBitmap()
    val saved = LiveVisionHub.saveBitmapFrame(
        context = context,
        sourceBitmap = bmp,
        prefix = prefix,
        rotationDegrees = proxy.imageInfo.rotationDegrees
    )
    bmp.recycle()
    saved
}.getOrNull()

private suspend fun captureSingleCameraFrame(
    context: android.content.Context,
    imageCapture: ImageCapture,
    executor: java.util.concurrent.Executor
): String? = suspendCancellableCoroutine { cont ->
    imageCapture.takePicture(
        executor,
        object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                val path = saveImageProxyFrame(context, image, "cam_snap")
                image.close()
                if (cont.isActive) cont.resume(path)
            }

            override fun onError(exception: ImageCaptureException) {
                Log.w(TAG, "ImageCapture failed; falling back to latest frame", exception)
                if (cont.isActive) cont.resume(null)
            }
        }
    )
}
