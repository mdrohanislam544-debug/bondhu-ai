package com.example.ui

import android.Manifest
import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.components.ActionStatusBanner
import com.example.ui.components.AutoReplyConfigSheet
import com.example.ui.components.AutoReplyHudCard
import com.example.ui.components.BottomHudCardsRow
import com.example.ui.components.BottomInputBar
import com.example.ui.components.ChatConversationFeed
import com.example.ui.components.CircuitHubSection
import com.example.ui.components.ConversationHistorySheet
import com.example.ui.components.CyberGridBackground
import com.example.ui.components.CyberHudTopBar
import com.example.ui.components.DualCameraScreenBar
import com.example.ui.components.LiveCameraVisionPanel
import com.example.ui.components.MfsPaymentConfirmCard
import com.example.ui.components.ScreenShareStatusCard
import com.example.ui.components.SettingsBottomSheet
import com.example.ui.components.SoulQuickSheet
import com.example.ui.components.ToolsVaultSheet
import com.example.ui.components.TranscriptHudPanel
import com.example.ui.components.VaultQuickLaunchStrip
import com.example.ui.components.VoiceGenderSwitchBar
import com.example.ui.theme.LocalBondhuColors
import com.example.util.ImageExportHelper
import com.example.voice.BondhuVoiceForegroundService
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun BondhuScreen(
    viewModel: BondhuViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val autoReplyLogs by viewModel.autoReplyLogs.collectAsStateWithLifecycle()
    val offlineNotes by viewModel.offlineNotes.collectAsStateWithLifecycle()
    val offlineTransactions by viewModel.offlineTransactions.collectAsStateWithLifecycle()
    val offlineKnowledge by viewModel.offlineKnowledge.collectAsStateWithLifecycle()
    val managedFiles by viewModel.managedFiles.collectAsStateWithLifecycle()
    val galleryPhotos by viewModel.galleryPhotos.collectAsStateWithLifecycle()
    val linkedFolderName by viewModel.linkedFolderName.collectAsStateWithLifecycle()
    val pendingMfsPayment by viewModel.pendingMfsPayment.collectAsStateWithLifecycle()
    val activeVaultTab by viewModel.activeVaultTab.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val bondhuColors = LocalBondhuColors.current
    val coroutineScope = rememberCoroutineScope()
    val imageSavedMessage = stringResource(R.string.image_saved_gallery)
    val imageSaveFailedMessage = stringResource(R.string.image_save_failed)

    var showHistorySheet by remember { mutableStateOf(false) }
    var showSoulSheet by remember { mutableStateOf(false) }
    var showAutoReplySheet by remember { mutableStateOf(false) }
    var showImagePromptDialog by remember { mutableStateOf(false) }
    var draftImagePrompt by remember { mutableStateOf("") }
    var draftReferenceImagePaths by remember { mutableStateOf<List<String>>(emptyList()) }
    var showAddTaskDialog by remember { mutableStateOf(false) }
    var draftTaskTitle by remember { mutableStateOf("") }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var pendingDeleteGalleryUris by remember { mutableStateOf<List<Uri>>(emptyList()) }

    BackHandler(enabled = uiState.isFullChatVisible) {
        viewModel.setFullChatVisible(false)
    }

    fun hasRecordPermission(): Boolean = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.RECORD_AUDIO
    ) == PackageManager.PERMISSION_GRANTED

    fun hasCameraPermission(): Boolean = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.CAMERA
    ) == PackageManager.PERMISSION_GRANTED

    val speechUnavailableMessage = stringResource(R.string.speech_unavailable)
    val systemSpeechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val transcript = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (transcript.isNotEmpty()) {
                viewModel.sendMessage(transcript)
            }
        }
    }

    val launchSystemSpeechDialog: () -> Unit = {
        val currentState = viewModel.uiState.value
        if (currentState.orbMode != OrbMode.THINKING && currentState.inputText.isBlank()) {
            runCatching {
                systemSpeechLauncher.launch(viewModel.createSpeechDialogIntent())
            }.onFailure {
                viewModel.showNotice(speechUnavailableMessage)
            }
        }
    }

    val rationaleMessage = stringResource(R.string.mic_permission_rationale)
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val micGranted = results[Manifest.permission.RECORD_AUDIO] ?: hasRecordPermission()
        viewModel.syncMicPermission(micGranted)
        if (micGranted) {
            if (viewModel.uiState.value.settings.alwaysListeningEnabled) {
                BondhuVoiceForegroundService.start(context)
            }
            viewModel.startVoiceCapture(onFallbackToSystemDialog = launchSystemSpeechDialog)
        } else {
            viewModel.setAlwaysListeningEnabled(enabled = false, hasRecordPermission = false)
            viewModel.showNotice(rationaleMessage)
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = (results[Manifest.permission.ACCESS_FINE_LOCATION] == true) ||
            (results[Manifest.permission.ACCESS_COARSE_LOCATION] == true)
        viewModel.onLocationPermissionResult(granted)
    }

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onContactsPermissionResult(granted)
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 3)
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.attachImageUris(uris)
        }
    }

    val studioPhotoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 3)
    ) { uris ->
        if (uris.isNotEmpty()) {
            coroutineScope.launch {
                val remaining = (3 - draftReferenceImagePaths.size).coerceAtLeast(0)
                val picked = viewModel.savePickedStudioImages(uris, maxCount = if (remaining > 0) remaining else 3)
                if (picked.isNotEmpty()) {
                    draftReferenceImagePaths = if (remaining > 0) {
                        (draftReferenceImagePaths + picked).distinct().take(3)
                    } else {
                        picked
                    }
                }
            }
        }
    }

    val vaultGalleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 15)
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.addPickedGalleryPhotos(uris)
        }
    }

    val safFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            viewModel.linkPersonalSafFolder(treeUri)
        }
    }

    val galleryDeleteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val deleted = pendingDeleteGalleryUris
        pendingDeleteGalleryUris = emptyList()
        if (result.resultCode == Activity.RESULT_OK && deleted.isNotEmpty()) {
            viewModel.onGalleryDeleteCompleted(deleted)
        }
    }

    val launchPhotoPicker: () -> Unit = {
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val captured = pendingCameraUri
        pendingCameraUri = null
        if (success && captured != null) {
            viewModel.attachImageUri(captured)
        }
    }

    val launchExternalCameraSnap: () -> Unit = {
        runCatching {
            val dir = File(context.cacheDir, "camera_captures").apply { mkdirs() }
            val photoFile = File(dir, "capture_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                photoFile
            )
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        }.onFailure {
            pendingCameraUri = null
            viewModel.showNotice("ক্যামেরা চালু করা যায়নি। চাইলে ছবি বাছুন।")
        }
    }

    val cameraRationaleMessage = stringResource(R.string.camera_permission_rationale)
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.setLiveCameraActive(true)
        } else {
            viewModel.setLiveCameraActive(false)
            viewModel.showNotice(cameraRationaleMessage)
        }
    }

    val startOrToggleLiveCamera: () -> Unit = {
        if (viewModel.uiState.value.isLiveCameraActive) {
            viewModel.setLiveCameraActive(false)
        } else if (hasCameraPermission()) {
            viewModel.setLiveCameraActive(true)
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val openLiveCameraIfNeeded: () -> Unit = {
        if (!viewModel.uiState.value.isLiveCameraActive) {
            if (hasCameraPermission()) {
                viewModel.setLiveCameraActive(true)
            } else {
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            }
        }
    }

    val screenShareLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        viewModel.onScreenSharePermissionResult(result.resultCode, result.data)
    }

    val requestScreenShareCapture: () -> Unit = {
        runCatching {
            val manager = context.getSystemService(MediaProjectionManager::class.java)
            if (manager != null) {
                screenShareLauncher.launch(manager.createScreenCaptureIntent())
            } else {
                viewModel.showNotice("এই ডিভাইসে স্ক্রিন শেয়ারিং সাপোর্টেড নয়।")
            }
        }.onFailure {
            viewModel.showNotice("স্ক্রিন শেয়ার চালু করা যায়নি।")
        }
    }

    val startOrToggleScreenShare: () -> Unit = {
        if (viewModel.uiState.value.isScreenShareActive) {
            viewModel.stopScreenShare()
        } else {
            requestScreenShareCapture()
        }
    }

    val requestMicPermission: () -> Unit = {
        val perms = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
        micPermissionLauncher.launch(perms)
    }

    LaunchedEffect(Unit) {
        viewModel.syncMicPermission(hasRecordPermission())
        viewModel.refreshAccessibilityStatus()
        viewModel.requestLocationPermissionEvent.collect {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    LaunchedEffect(Unit) {
        viewModel.requestContactsPermissionEvent.collect {
            contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.galleryDeleteIntentEvent.collect { pendingIntent ->
            runCatching {
                galleryDeleteLauncher.launch(
                    IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                )
            }.onFailure {
                pendingDeleteGalleryUris = emptyList()
                viewModel.showNotice("গ্যালারি থেকে ডিলিট ডায়ালগ খোলা যায়নি।")
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.requestLiveCameraEvent.collect {
            openLiveCameraIfNeeded()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.requestScreenShareEvent.collect {
            if (!viewModel.uiState.value.isScreenShareActive) {
                requestScreenShareCapture()
            }
        }
    }

    LaunchedEffect(uiState.settings.alwaysListeningEnabled) {
        val micOk = hasRecordPermission()
        viewModel.syncMicPermission(micOk)
        if (uiState.settings.alwaysListeningEnabled && micOk) {
            BondhuVoiceForegroundService.start(context)
        } else {
            BondhuVoiceForegroundService.stop(context)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.syncMicPermission(hasRecordPermission())
                viewModel.refreshAccessibilityStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val handleStopOrStartAi: () -> Unit = {
        val isActive = uiState.orbMode == OrbMode.LISTENING ||
            uiState.orbMode == OrbMode.SPEAKING ||
            uiState.orbMode == OrbMode.THINKING ||
            uiState.settings.alwaysListeningEnabled
        if (isActive) {
            when (uiState.orbMode) {
                OrbMode.SPEAKING -> viewModel.stopSpeaking()
                OrbMode.LISTENING, OrbMode.THINKING -> viewModel.onOrbClicked(
                    hasRecordPermission = hasRecordPermission(),
                    onRequestPermission = requestMicPermission,
                    onFallbackToSystemDialog = launchSystemSpeechDialog
                )
                else -> Unit
            }
            if (uiState.settings.alwaysListeningEnabled) {
                viewModel.setAlwaysListeningEnabled(
                    enabled = false,
                    hasRecordPermission = hasRecordPermission()
                )
            }
        } else {
            viewModel.onOrbClicked(
                hasRecordPermission = hasRecordPermission(),
                onRequestPermission = requestMicPermission,
                onFallbackToSystemDialog = launchSystemSpeechDialog
            )
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        CyberGridBackground()

        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            CyberHudTopBar(
                orbMode = uiState.orbMode,
                alwaysListeningEnabled = uiState.settings.alwaysListeningEnabled,
                messageCount = uiState.turns.size,
                isFullChatVisible = uiState.isFullChatVisible,
                onBackToHudClick = { viewModel.setFullChatVisible(false) },
                onToggleAlwaysListening = {
                    viewModel.toggleAlwaysListening(
                        hasRecordPermission = hasRecordPermission(),
                        onRequestPermission = requestMicPermission
                    )
                },
                onLogClick = { showHistorySheet = true }
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
            ) {
                if (uiState.isFullChatVisible) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        VoiceGenderSwitchBar(
                            isMaleVoice = uiState.settings.preferMaleVoice,
                            onToggleMaleVoice = viewModel::setPreferMaleVoice,
                            cartesiaStatus = uiState.cartesiaStatus,
                            onVoiceStatusClick = { viewModel.openSettings() },
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                        if (uiState.isLiveCameraActive) {
                            LiveCameraVisionPanel(
                                useBackCamera = uiState.liveCameraFacingBack,
                                isBusy = uiState.orbMode == OrbMode.THINKING,
                                onFlipCamera = viewModel::flipLiveCamera,
                                onCaptureAndAsk = { viewModel.captureAndAnalyzeLiveCameraFrame() },
                                onFallbackSnapPhoto = launchExternalCameraSnap,
                                onFallbackPickPhoto = launchPhotoPicker,
                                onClose = { viewModel.setLiveCameraActive(false) },
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }
                        if (uiState.isScreenShareActive) {
                            ScreenShareStatusCard(
                                latestFramePath = uiState.latestScreenFramePath,
                                isBusy = uiState.orbMode == OrbMode.THINKING,
                                onAnalyzeScreenNow = { viewModel.analyzeCurrentScreenFrame() },
                                onStopScreenShare = viewModel::stopScreenShare,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                            )
                        }
                        ChatConversationFeed(
                            turns = uiState.turns,
                            aiState = uiState.aiState,
                            orbMode = uiState.orbMode,
                            isGeneratingImage = uiState.isGeneratingImage,
                            activeSpeakingTurnId = uiState.activeSpeakingTurnId,
                            liveTranscript = uiState.liveTranscript,
                            transientNotice = uiState.transientNotice,
                            canRetry = uiState.lastFailedPrompt != null,
                            onToggleSpeakTurn = viewModel::toggleSpeakMessage,
                            onStopSpeaking = viewModel::stopSpeaking,
                            onRetry = viewModel::retryLastPrompt,
                            onDismissNotice = viewModel::dismissNotice,
                            onShowNotice = viewModel::showNotice,
                            actionBanner = uiState.actionBanner,
                            onDismissActionBanner = viewModel::dismissActionBanner,
                            onAutoFillFiverr = viewModel::autoFillFiverrFromTurn,
                            onOpenAccessibilitySettings = viewModel::openAccessibilitySettings,
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    val latestAssistantTurn = remember(uiState.turns) {
                        uiState.turns.lastOrNull { !it.isUser && it.text.isNotBlank() }
                    }
                    val latestAssistantText = remember(latestAssistantTurn, uiState.aiState) {
                        val streaming = (uiState.aiState as? AiRequestState.Streaming)?.text
                        streaming?.takeIf { it.isNotBlank() }
                            ?: latestAssistantTurn?.text.orEmpty()
                    }
                    val latestUserText = remember(uiState.turns, uiState.liveTranscript) {
                        uiState.liveTranscript.takeIf { it.isNotBlank() }
                            ?: uiState.turns.lastOrNull { it.isUser && it.text.isNotBlank() }?.text.orEmpty()
                    }

                    Column(modifier = Modifier.fillMaxSize()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DualCameraScreenBar(
                                isLiveCameraActive = uiState.isLiveCameraActive,
                                isScreenShareActive = uiState.isScreenShareActive,
                                onLiveCameraClick = startOrToggleLiveCamera,
                                onShareScreenClick = startOrToggleScreenShare
                            )

                            VoiceGenderSwitchBar(
                                isMaleVoice = uiState.settings.preferMaleVoice,
                                onToggleMaleVoice = viewModel::setPreferMaleVoice,
                                cartesiaStatus = uiState.cartesiaStatus,
                                onVoiceStatusClick = { viewModel.openSettings() }
                            )
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {

                        if (uiState.isLiveCameraActive) {
                            LiveCameraVisionPanel(
                                useBackCamera = uiState.liveCameraFacingBack,
                                isBusy = uiState.orbMode == OrbMode.THINKING,
                                onFlipCamera = viewModel::flipLiveCamera,
                                onCaptureAndAsk = { viewModel.captureAndAnalyzeLiveCameraFrame() },
                                onFallbackSnapPhoto = launchExternalCameraSnap,
                                onFallbackPickPhoto = launchPhotoPicker,
                                onClose = { viewModel.setLiveCameraActive(false) }
                            )
                        }

                        if (uiState.isScreenShareActive) {
                            ScreenShareStatusCard(
                                latestFramePath = uiState.latestScreenFramePath,
                                isBusy = uiState.orbMode == OrbMode.THINKING,
                                onAnalyzeScreenNow = { viewModel.analyzeCurrentScreenFrame() },
                                onStopScreenShare = viewModel::stopScreenShare
                            )
                        }

                        ActionStatusBanner(
                            banner = uiState.actionBanner,
                            onDismiss = viewModel::dismissActionBanner,
                            onOpenAccessibilitySettings = viewModel::openAccessibilitySettings
                        )

                        CircuitHubSection(
                            orbMode = uiState.orbMode,
                            pulseSpeed = uiState.settings.orbPulseSpeed,
                            audioLevel = uiState.audioLevel,
                            personaMode = uiState.settings.avatarPersonaMode,
                            alwaysListeningEnabled = uiState.settings.alwaysListeningEnabled,
                            onSelectPersona = viewModel::setAvatarPersonaMode,
                            onOrbClick = {
                                viewModel.onOrbClicked(
                                    hasRecordPermission = hasRecordPermission(),
                                    onRequestPermission = requestMicPermission,
                                    onFallbackToSystemDialog = launchSystemSpeechDialog
                                )
                            },
                            onStopStartAiClick = handleStopOrStartAi,
                            onQuickLiveClick = {
                                viewModel.toggleAlwaysListening(
                                    hasRecordPermission = hasRecordPermission(),
                                    onRequestPermission = requestMicPermission
                                )
                            },
                            onMemoryClick = { viewModel.openToolsVault(0) },
                            onChatClick = { viewModel.setFullChatVisible(true) },
                            onSoulClick = { showSoulSheet = true },
                            onSettingClick = { viewModel.openSettings() }
                        )

                        TranscriptHudPanel(
                            orbMode = uiState.orbMode,
                            assistantTone = uiState.settings.assistantTone,
                            assistantText = latestAssistantText,
                            userText = latestUserText,
                            isSpeaking = uiState.orbMode == OrbMode.SPEAKING,
                            isGeneratingImage = uiState.isGeneratingImage,
                            latestImagePath = latestAssistantTurn?.imagePath,
                            onTogglePlayMute = latestAssistantTurn?.let { turn ->
                                {
                                    if (uiState.orbMode == OrbMode.SPEAKING) {
                                        viewModel.stopSpeaking()
                                    } else {
                                        viewModel.toggleSpeakMessage(turn.id, turn.text)
                                    }
                                }
                            },
                            onSaveImageClick = { path ->
                                coroutineScope.launch {
                                    val saved = ImageExportHelper.saveImageToGallery(context, path)
                                    viewModel.showNotice(
                                        if (saved) imageSavedMessage else imageSaveFailedMessage
                                    )
                                }
                            },
                            onSelectTone = viewModel::setAssistantTone,
                            onClick = { viewModel.setFullChatVisible(true) }
                        )

                        if (!uiState.transientNotice.isNullOrBlank()) {
                            val noticeText = uiState.transientNotice.orEmpty()
                            val showVoiceKeyShortcut = (uiState.cartesiaStatus is com.example.voice.CartesiaTtsStatus.Error) &&
                                (noticeText.contains("Cartesia", ignoreCase = true) || noticeText.contains("Voice", ignoreCase = true))
                            HudNoticeBanner(
                                message = noticeText,
                                canRetry = uiState.lastFailedPrompt != null,
                                onRetry = viewModel::retryLastPrompt,
                                actionLabel = if (showVoiceKeyShortcut) stringResource(R.string.voice_status_setup_key) else null,
                                onActionClick = if (showVoiceKeyShortcut) {
                                    { viewModel.openSettings() }
                                } else null,
                                onDismiss = viewModel::dismissNotice
                            )
                        }

                        pendingMfsPayment?.let { payment ->
                            MfsPaymentConfirmCard(
                                payment = payment,
                                onConfirmOpenApp = { viewModel.confirmAndLaunchMfsPayment(payment) },
                                onDialUssd = { viewModel.dialMfsUssd(payment) },
                                onDismiss = viewModel::dismissPendingMfsPayment
                            )
                        }

                        VaultQuickLaunchStrip(
                            notesCount = offlineNotes.size,
                            txCount = offlineTransactions.size,
                            filesCount = managedFiles.size,
                            onOpenTab = viewModel::openToolsVault
                        )

                        AutoReplyHudCard(
                            settings = uiState.settings,
                            isNotificationAccessEnabled = uiState.isNotificationAccessEnabled,
                            logs = autoReplyLogs,
                            onToggleAutoReply = viewModel::setAutoReplyMessagesEnabled,
                            onOpenNotificationSettings = viewModel::openNotificationListenerSettings,
                            onOpenRulesAndLogsSheet = { showAutoReplySheet = true }
                        )

                        BottomHudCardsRow(
                            tasks = uiState.settings.todayTasks,
                            onHeadlinesBriefingClick = {
                                viewModel.sendMessage(
                                    "আজকের এআই ও টেকনোলজির গুরুত্বপূর্ণ খবর ও আপডেট সহজ বাংলায় সংক্ষেপে বলো।"
                                )
                            },
                            onQuickActionClick = { action ->
                                if (action == QuickActionType.FIVERR_CLIENT_REPLY) {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    val clip = cm?.primaryClip
                                    val clipText = if (clip != null && clip.itemCount > 0) {
                                        clip.getItemAt(0).coerceToText(context)?.toString()
                                    } else null
                                    viewModel.onFiverrClientReplyChipClicked(clipText)
                                } else {
                                    viewModel.onQuickActionChipClicked(action)
                                }
                            },
                            onToggleTask = viewModel::toggleTaskDone,
                            onAddTaskClick = {
                                draftTaskTitle = ""
                                showAddTaskDialog = true
                            }
                        )
                        }
                    }
                }
            }

            BottomInputBar(
                inputText = uiState.inputText,
                pendingAttachmentPath = uiState.pendingAttachmentPath,
                pendingAttachmentPaths = uiState.pendingAttachmentPaths,
                isListening = uiState.orbMode == OrbMode.LISTENING,
                alwaysListeningEnabled = uiState.settings.alwaysListeningEnabled,
                isThinking = uiState.orbMode == OrbMode.THINKING,
                isSpeaking = uiState.orbMode == OrbMode.SPEAKING,
                voiceRepliesEnabled = uiState.settings.voiceRepliesEnabled,
                onInputChanged = viewModel::onInputChanged,
                onSendClick = viewModel::sendCurrentInput,
                onAttachPhotoClick = launchPhotoPicker,
                onClearAttachmentClick = viewModel::clearPendingAttachment,
                onRemoveAttachmentPath = viewModel::removePendingAttachment,
                onMicClick = {
                    viewModel.onMicClicked(
                        hasRecordPermission = hasRecordPermission(),
                        onRequestPermission = requestMicPermission,
                        onFallbackToSystemDialog = launchSystemSpeechDialog
                    )
                },
                onSpeakerClick = viewModel::onSpeakerButtonClicked,
                onSettingsClick = { viewModel.openSettings() },
                onCreateImageClick = {
                    draftImagePrompt = ""
                    draftReferenceImagePaths = emptyList()
                    showImagePromptDialog = true
                },
                onToggleAlwaysListenClick = {
                    viewModel.toggleAlwaysListening(
                        hasRecordPermission = hasRecordPermission(),
                        onRequestPermission = requestMicPermission
                    )
                },
                onQuickActionClick = { action ->
                    if (action == QuickActionType.FIVERR_CLIENT_REPLY) {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        val clip = cm?.primaryClip
                        val clipText = if (clip != null && clip.itemCount > 0) {
                            clip.getItemAt(0).coerceToText(context)?.toString()
                        } else null
                        viewModel.onFiverrClientReplyChipClicked(clipText)
                    } else {
                        viewModel.onQuickActionChipClicked(action)
                    }
                },
                modifier = Modifier.widthIn(max = 680.dp)
            )
        }
    }

    if (showAddTaskDialog) {
        AlertDialog(
            onDismissRequest = { showAddTaskDialog = false },
            containerColor = bondhuColors.hudPanelBg,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    text = stringResource(R.string.hud_add_task_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                OutlinedTextField(
                    value = draftTaskTitle,
                    onValueChange = { draftTaskTitle = it },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.hud_add_task_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = bondhuColors.textMuted
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = bondhuColors.hudCyan,
                        unfocusedBorderColor = bondhuColors.cardBorder,
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                        cursorColor = bondhuColors.hudCyan
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_task_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val title = draftTaskTitle.trim()
                        if (title.isNotEmpty()) {
                            viewModel.addTask(title)
                            showAddTaskDialog = false
                        }
                    },
                    enabled = draftTaskTitle.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = bondhuColors.hudCyan,
                        contentColor = Color.Black
                    ),
                    modifier = Modifier.testTag("confirm_add_task_button")
                ) {
                    Text(stringResource(R.string.hud_add_task_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddTaskDialog = false }) {
                    Text(
                        text = stringResource(R.string.image_dialog_cancel),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        )
    }

    if (showImagePromptDialog) {
        AlertDialog(
            onDismissRequest = { showImagePromptDialog = false },
            containerColor = bondhuColors.hudPanelBg,
            shape = RoundedCornerShape(22.dp),
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.image_dialog_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.image_dialog_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = bondhuColors.textMuted
                    )
                }
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    // Reference photos preview + upload button (1–3 photos)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        draftReferenceImagePaths.forEachIndexed { idx, path ->
                            val badgeLabel = if (idx == 0) {
                                stringResource(R.string.image_dialog_main_badge)
                            } else {
                                stringResource(R.string.image_dialog_add_badge, idx + 1)
                            }
                            StudioReferencePhotoCard(
                                imagePath = path,
                                badgeLabel = badgeLabel,
                                onRemoveClick = {
                                    draftReferenceImagePaths = draftReferenceImagePaths.filterNot { it == path }
                                }
                            )
                        }

                        if (draftReferenceImagePaths.size < 3) {
                            OutlinedButton(
                                onClick = {
                                    studioPhotoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("dialog_upload_photo_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AddPhotoAlternate,
                                    contentDescription = stringResource(R.string.cd_attach_photo),
                                    tint = bondhuColors.hudCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(
                                        if (draftReferenceImagePaths.isEmpty()) {
                                            R.string.image_dialog_upload_photo
                                        } else {
                                            R.string.image_dialog_add_more_photo
                                        }
                                    ),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = bondhuColors.hudCyan
                                )
                            }
                        }
                    }

                    // Quick edit / combine presets
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        StudioPresetChip(
                            label = stringResource(R.string.image_dialog_preset_person),
                            onClick = {
                                draftImagePrompt = if (draftReferenceImagePaths.size >= 2) {
                                    "দুটি ছবির মানুষকে পাশাপাশি প্রাকৃতিক আলোতে একসাথে দাঁড় করিয়ে বাস্তবসম্মত ছবি তৈরি করো"
                                } else {
                                    "এই ছবির মানুষটির পাশে আরেকজন বন্ধুকে হাসিমুখে দাঁড় করিয়ে বাস্তবসম্মত ছবি তৈরি করো"
                                }
                            }
                        )
                        StudioPresetChip(
                            label = stringResource(R.string.image_dialog_preset_bg),
                            onClick = {
                                draftImagePrompt = "মূল বিষয়কে ঠিক রেখে পেছনের ব্যাকগ্রাউন্ড সুন্দর প্রকৃতি ও সোনালি রোদে বদলে দাও"
                            }
                        )
                        StudioPresetChip(
                            label = stringResource(R.string.image_dialog_preset_item),
                            onClick = {
                                draftImagePrompt = "এই ছবিতে সুন্দর সানগ্লাস ও স্টাইলিশ পোশাক যুক্ত করে বাস্তবসম্মত ছবি তৈরি করো"
                            }
                        )
                    }

                    OutlinedTextField(
                        value = draftImagePrompt,
                        onValueChange = { draftImagePrompt = it },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.image_dialog_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = bondhuColors.textMuted
                            )
                        },
                        maxLines = 4,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = bondhuColors.hudCyan,
                            unfocusedBorderColor = bondhuColors.cardBorder,
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                            cursorColor = bondhuColors.hudCyan
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("image_prompt_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val prompt = draftImagePrompt.trim().ifEmpty {
                            if (draftReferenceImagePaths.size >= 2) {
                                "দুটি ছবির মানুষ ও বিষয়গুলোকে পাশাপাশি প্রাকৃতিক আলোতে একসাথে যুক্ত করে বাস্তবসম্মত ছবি তৈরি করো"
                            } else {
                                ""
                            }
                        }
                        if (prompt.isNotEmpty()) {
                            val refs = draftReferenceImagePaths
                            showImagePromptDialog = false
                            draftReferenceImagePaths = emptyList()
                            viewModel.generateImagePrompt(prompt, refs)
                        }
                    },
                    enabled = draftImagePrompt.isNotBlank() || draftReferenceImagePaths.size >= 2,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = bondhuColors.hudCyan,
                        contentColor = Color.Black
                    ),
                    modifier = Modifier.testTag("confirm_generate_image_button")
                ) {
                    Text(
                        text = stringResource(
                            if (draftReferenceImagePaths.isNotEmpty()) {
                                R.string.image_dialog_edit_generate
                            } else {
                                R.string.image_dialog_generate
                            }
                        )
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showImagePromptDialog = false
                        draftReferenceImagePaths = emptyList()
                    }
                ) {
                    Text(
                        text = stringResource(R.string.image_dialog_cancel),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        )
    }

    if (showSoulSheet) {
        SoulQuickSheet(
            settings = uiState.settings,
            isAccessibilityEnabled = uiState.isAccessibilityEnabled,
            isNotificationAccessEnabled = uiState.isNotificationAccessEnabled,
            onSelectPersona = viewModel::setAvatarPersonaMode,
            onAssistantToneChange = viewModel::setAssistantTone,
            onAlwaysListeningToggle = { enabled ->
                if (enabled && !hasRecordPermission()) {
                    viewModel.setAlwaysListeningEnabled(enabled = true, hasRecordPermission = false)
                    requestMicPermission()
                } else {
                    viewModel.setAlwaysListeningEnabled(
                        enabled = enabled,
                        hasRecordPermission = hasRecordPermission()
                    )
                }
            },
            onVoiceRepliesToggle = viewModel::setVoiceRepliesEnabled,
            onAutoReplyToggle = viewModel::setAutoReplyMessagesEnabled,
            onOpenAccessibilitySettings = viewModel::openAccessibilitySettings,
            onOpenNotificationAccessSettings = viewModel::openNotificationListenerSettings,
            onDismiss = { showSoulSheet = false }
        )
    }

    if (uiState.showSettingsDialog) {
        SettingsBottomSheet(
            settings = uiState.settings,
            cartesiaStatus = uiState.cartesiaStatus,
            apiKeyPromptMessage = uiState.settingsPromptMessage,
            hasConversation = uiState.turns.isNotEmpty(),
            isAccessibilityEnabled = uiState.isAccessibilityEnabled,
            isNotificationAccessEnabled = uiState.isNotificationAccessEnabled,
            onSaveApiKey = viewModel::saveGeminiApiKey,
            onSaveCartesiaApiKey = viewModel::saveCartesiaApiKey,
            onTestCartesiaVoice = viewModel::testCartesiaVoice,
            onThemeModeChange = viewModel::setThemeMode,
            onVoiceRepliesToggle = viewModel::setVoiceRepliesEnabled,
            onAlwaysListeningToggle = { enabled ->
                if (enabled && !hasRecordPermission()) {
                    viewModel.setAlwaysListeningEnabled(enabled = true, hasRecordPermission = false)
                    requestMicPermission()
                } else {
                    viewModel.setAlwaysListeningEnabled(
                        enabled = enabled,
                        hasRecordPermission = hasRecordPermission()
                    )
                }
            },
            onAutoReplyToggle = viewModel::setAutoReplyMessagesEnabled,
            onOpenAccessibilitySettings = viewModel::openAccessibilitySettings,
            onOpenNotificationAccessSettings = viewModel::openNotificationListenerSettings,
            onManageAutoReplyRules = {
                viewModel.dismissSettings()
                showAutoReplySheet = true
            },
            onSpeechRateChange = viewModel::setSpeechRate,
            onVoiceInputLanguageChange = viewModel::setVoiceInputLanguage,
            onOrbPulseSpeedChange = viewModel::setOrbPulseSpeed,
            onAssistantToneChange = viewModel::setAssistantTone,
            onClearConversation = viewModel::clearConversation,
            onDismiss = viewModel::dismissSettings
        )
    }

    if (showAutoReplySheet) {
        AutoReplyConfigSheet(
            settings = uiState.settings,
            isNotificationAccessEnabled = uiState.isNotificationAccessEnabled,
            logs = autoReplyLogs,
            onToggleAutoReply = viewModel::setAutoReplyMessagesEnabled,
            onModeChange = viewModel::setAutoReplyMode,
            onSaveDefaultText = viewModel::setAutoReplyDefaultText,
            onAddRule = viewModel::addAutoReplyRule,
            onToggleRulePriority = viewModel::toggleAutoReplyRulePriority,
            onRemoveRule = viewModel::removeAutoReplyRule,
            onToggleQuietHours = viewModel::setQuietHoursEnabled,
            onQuietWindowChange = viewModel::setQuietHoursWindow,
            onClearLogs = viewModel::clearAutoReplyLogs,
            onOpenNotificationSettings = viewModel::openNotificationListenerSettings,
            onDismiss = { showAutoReplySheet = false }
        )
    }

    val vaultTab = activeVaultTab
    if (vaultTab != null) {
        ToolsVaultSheet(
            initialTab = vaultTab,
            notes = offlineNotes,
            transactions = offlineTransactions,
            knowledgeItems = offlineKnowledge,
            managedFiles = managedFiles,
            galleryPhotos = galleryPhotos,
            linkedFolderName = linkedFolderName,
            onSaveNote = viewModel::saveOfflineNote,
            onDeleteNote = viewModel::deleteOfflineNote,
            onTeachKnowledge = viewModel::teachOfflineKnowledge,
            onDeleteKnowledge = viewModel::deleteOfflineKnowledge,
            onQuickMfsPay = viewModel::prepareQuickMfsPayment,
            onDialUssd = { provider ->
                com.example.control.MfsPaymentHelper.dialUssd(context, provider.ussdCode)
            },
            onRecordTransaction = { type, provider, recipient, amount ->
                viewModel.recordOfflineTransaction(type, provider, recipient, amount)
            },
            onDeleteTransaction = viewModel::deleteOfflineTransaction,
            onLinkSafFolderClick = {
                safFolderLauncher.launch(null)
            },
            onUnlinkSafFolderClick = viewModel::unlinkPersonalSafFolder,
            onCreateFile = viewModel::createOrUpdateManagedFile,
            onReadFile = viewModel::readManagedFileContent,
            onUpdateFileContent = viewModel::updateManagedFileContent,
            onRenameFile = viewModel::renameManagedFile,
            onDeleteFile = viewModel::deleteManagedFile,
            onPickGalleryPhotosClick = {
                vaultGalleryPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onCopyGalleryPhoto = viewModel::copyGalleryPhotoToVaultOrFolder,
            onAnalyzeGalleryPhoto = { uri ->
                viewModel.attachImageUri(uri)
            },
            onDeleteGalleryPhoto = { photo ->
                pendingDeleteGalleryUris = listOf(photo.uri)
                viewModel.requestDeleteGalleryPhoto(photo)
            },
            onDismiss = viewModel::closeToolsVault
        )
    }

    if (showHistorySheet) {
        ConversationHistorySheet(
            turns = uiState.turns,
            onDismiss = { showHistorySheet = false },
            onClearHistory = {
                viewModel.clearConversation()
                showHistorySheet = false
            }
        )
    }
}

@Composable
private fun HudNoticeBanner(
    message: String,
    canRetry: Boolean,
    onRetry: () -> Unit,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val bondhuColors = LocalBondhuColors.current

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bondhuColors.hudDangerRed.copy(alpha = 0.16f))
            .border(1.dp, bondhuColors.hudDangerRed.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
            .testTag("hud_notice_banner")
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        if (!actionLabel.isNullOrBlank() && onActionClick != null) {
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelMedium,
                color = bondhuColors.hudCyan,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onActionClick)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
                    .testTag("hud_notice_action_button")
            )
        }
        if (canRetry) {
            Text(
                text = stringResource(R.string.retry_label),
                style = MaterialTheme.typography.labelMedium,
                color = bondhuColors.hudCyan,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onRetry)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            )
        }
        IconButton(
            onClick = onDismiss,
            modifier = Modifier.minimumInteractiveComponentSize()
        ) {
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = stringResource(R.string.cd_close_sheet),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun StudioReferencePhotoCard(
    imagePath: String,
    badgeLabel: String,
    onRemoveClick: () -> Unit
) {
    val bondhuColors = LocalBondhuColors.current
    val bitmap by produceState<Bitmap?>(initialValue = null, key1 = imagePath) {
        value = withContext(Dispatchers.IO) {
            val file = File(imagePath)
            if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
        }
    }

    Box(
        modifier = Modifier
            .size(width = 74.dp, height = 84.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bondhuColors.cardSurface)
            .border(1.dp, bondhuColors.hudCyan.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
    ) {
        val loaded = bitmap
        if (loaded != null) {
            Image(
                bitmap = loaded.asImageBitmap(),
                contentDescription = badgeLabel,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
                .size(22.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.72f))
                .clickable(onClick = onRemoveClick)
        ) {
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = stringResource(R.string.cd_remove_attachment),
                tint = Color.White,
                modifier = Modifier.size(14.dp)
            )
        }
        Text(
            text = badgeLabel,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.65f))
                .padding(horizontal = 4.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun StudioPresetChip(
    label: String,
    onClick: () -> Unit
) {
    val bondhuColors = LocalBondhuColors.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .background(bondhuColors.cardSurface)
            .border(1.dp, bondhuColors.hudCyan.copy(alpha = 0.45f), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = bondhuColors.hudCyan,
            maxLines = 1
        )
    }
}

