package com.example.ui

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.ai.BondhuAiRepository
import com.example.ai.ChatTurn
import com.example.ai.FiverrAutoFillSessionStore
import com.example.ai.FiverrWorkflowMode
import com.example.ai.OfflineBrainEngine
import com.example.ai.OfflineBrainResult
import com.example.ai.buildFiverrSpokenSummaryBn
import com.example.ai.detectFiverrScreenFillRequest
import com.example.ai.detectFiverrWorkflowMode
import com.example.ai.extractFiverrAutoFillPack
import com.example.ai.isFiverrContentTurn
import com.example.ai.isImageEditOrCombineRequest
import com.example.ai.isImageGenerationRequest
import com.example.control.AccessibilityAutomationBridge
import com.example.control.ActionExecutionStatus
import com.example.control.AutoReplyStatus
import com.example.control.AutoReplySummary
import com.example.control.IncomingMessageHub
import com.example.control.MessagingAppTarget
import com.example.control.MfsPaymentHelper
import com.example.control.MfsProvider
import com.example.control.PendingMfsPayment
import com.example.control.PhoneActionHandler
import com.example.control.PhoneActionResult
import com.example.control.TalkToContactsCommand
import com.example.data.AppThemeMode
import com.example.data.AssistantTone
import com.example.data.AutoReplyMode
import com.example.data.AvatarPersonaMode
import com.example.data.BondhuSettings
import com.example.data.ChatRepository
import com.example.data.FileVoiceCommandResult
import com.example.data.GalleryPhotoItem
import com.example.data.ManagedFileItem
import com.example.data.OfflineRepository
import com.example.data.OrbPulseSpeed
import com.example.data.PersonalFileManager
import com.example.data.SettingsRepository
import com.example.data.TransactionTypes
import com.example.data.VoiceInputLanguage
import com.example.data.local.OfflineKnowledgeEntity
import com.example.data.local.OfflineNoteEntity
import com.example.data.local.OfflineTransactionEntity
import com.example.util.NetworkChecker
import com.example.vision.BondhuScreenShareService
import com.example.vision.LiveVisionHub
import com.example.vision.VisualInputSource
import com.example.voice.CartesiaTtsStatus
import com.example.voice.VoiceController
import com.example.voice.VoiceServiceBridge
import com.example.voice.sanitizeForTts
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

private const val TAG = "BondhuViewModel"
private const val OFFLINE_BENGALI_SPEECH = "আপনার ইন্টারনেট সংযোগটি চালু করুন"
private const val OFFLINE_BANNER_MESSAGE =
    "আপনার ইন্টারনেট সংযোগটি চালু করুন।\nPlease turn on your internet connection and try again."
private const val MISSING_API_KEY_MESSAGE =
    "Please paste your free Gemini API Key in Settings to start chatting"
private const val WELCOME_BENGALI_GREETING =
    "স্বাগতম! আমি বন্ধু এআই। বলো, কী সাহায্য করবো?"
private const val WELCOME_ENGLISH_GREETING =
    "Welcome! I am Bondhu AI. How can I help?"

private const val CREATOR_BENGALI_REPLY = "আমাকে রোহান তৈরি করেছে।"
private const val CREATOR_ENGLISH_REPLY = "Rohan created me."
private const val DEFAULT_PHOTO_ANALYSIS_PROMPT =
    "ছবিটি দেখে মূল সমস্যা ও সমাধান ১-২ বাক্যে বলো।"

private val SIMPLE_WELCOME_REGEX = Regex(
    "^(?:welcome(?:\\s+everyone)?|greet(?:\\s+everyone)?|say\\s+welcome|" +
        "স্বাগতম|স্বাগতম\\s+জানাও|সবাইকে\\s+স্বাগতম|সবাইকে\\s+স্বাগতম\\s+জানাও|ওয়েলকাম|ওয়েলকাম|ওয়েলকাম\\s+জানাও)$",
    RegexOption.IGNORE_CASE
)

private val CREATOR_QUESTION_REGEX = Regex(
    "\\bwho\\s+(?:created|made|built|developed|invented|designed)\\s+(?:you|bondhu(?:\\s+ai)?|this\\s+app|her|it)\\b|" +
        "\\bwho\\s+is\\s+(?:your|bondhu(?:'s)?)\\s+(?:creator|maker|developer|author|founder)\\b|" +
        "(?:তোমাকে|তোমায়|তোমায়|তাকে|বন্ধুকে|এই\\s+অ্যাপ(?:টি)?)\\s*কে\\s*(?:তৈরি|বানিয়েছে|বানিয়েছে|বানালো|বানালে|করেছে)|" +
        "কে\\s+(?:তৈরি\\s+করেছে|বানিয়েছে|বানিয়েছে|বানালো)\\s*(?:তোমাকে|তোমায়|তোমায়|তাকে|বন্ধুকে|এই\\s+অ্যাপ(?:টি)?)?|" +
        "(?:তোমার|বন্ধুর)\\s*(?:নির্মাতা|তৈরিকারক|ক্রিয়েটর|ডেভেলপার)\\s*কে",
    RegexOption.IGNORE_CASE
)

private val STOP_ALWAYS_LISTEN_REGEX = Regex(
    "^(?:stop\\s+(?:always\\s+)?listening|turn\\s+off\\s+(?:the\\s+)?mic(?:rophone)?|mic\\s+off|" +
        "শোনা\\s+বন্ধ\\s+করো|মাইক্রোফোন\\s+(?:বন্ধ|অফ)\\s+করো|মাইক\\s+(?:বন্ধ|অফ)\\s+করো|সবসময়\\s+শোনা\\s+বন্ধ\\s+করো)$",
    RegexOption.IGNORE_CASE
)

private val FEMALE_VOICE_CMD_REGEX = Regex(
    "(?:female\\s+voice|switch\\s+to\\s+female|girl\\s+voice|woman\\s+voice|" +
        "মেয়ের\\s+(?:কণ্ঠে|ভয়েসে|গলায়)|মেয়ে\\s+(?:কণ্ঠে|ভয়েসে|গলায়)|ফিমেল\\s+ভয়েস)",
    RegexOption.IGNORE_CASE
)

private val MALE_VOICE_CMD_REGEX = Regex(
    "(?:male\\s+voice|switch\\s+to\\s+male|boy\\s+voice|man\\s+voice|" +
        "ছেলের\\s+(?:কণ্ঠে|ভয়েসে|গলায়)|ছেলে\\s+(?:কণ্ঠে|ভয়েসে|গলায়)|মেল\\s+ভয়েস)",
    RegexOption.IGNORE_CASE
)

private val AUTO_REPLY_ON_CMD_REGEX = Regex(
    "\\b(?:enable|turn on|start)\\s+auto\\s*-?\\s*reply\\b|" +
        "(?:অটো\\s*রিপ্লাই|সব\\s*মেসেজের\\s*রিপ্লাই|অটোমেটিক\\s*রিপ্লাই)\\s*(?:অন|চালু|দাও|করো)",
    RegexOption.IGNORE_CASE
)

private val AUTO_REPLY_OFF_CMD_REGEX = Regex(
    "\\b(?:disable|turn off|stop)\\s+auto\\s*-?\\s*reply\\b|" +
        "(?:অটো\\s*রিপ্লাই|অটোমেটিক\\s*রিপ্লাই)\\s*(?:অফ|বন্ধ)\\s*(?:করো)?",
    RegexOption.IGNORE_CASE
)

private val LIVE_CAMERA_START_CMD_REGEX = Regex(
    "\\b(?:open|start|turn\\s+on|enable)\\s+(?:the\\s+)?live\\s+camera\\b|" +
        "(?:লাইভ\\s+ক্যামেরা|ক্যামেরা\\s+ভিশন)\\s*(?:চালু|অন|খোলো|ওপেন)\\s*(?:করো|দাও)?",
    RegexOption.IGNORE_CASE
)

private val SHARE_SCREEN_START_CMD_REGEX = Regex(
    "\\b(?:start\\s+screen\\s*share|share\\s+(?:my\\s+)?screen)\\b|" +
        "(?:স্ক্রিন\\s*শেয়ার|স্ক্রিন\\s*শেয়ার)\\s*(?:চালু|অন|করো|দাও)?",
    RegexOption.IGNORE_CASE
)

private val VISUAL_CAMERA_LOOK_REGEX = Regex(
    "(?:ক্যামেরা(?:য়|য়|তে|দিয়ে|দিয়ে)?\\s*(?:কী|কি)\\s*(?:দেখছো|দেখতে\\s+পাচ্ছো|দেখা\\s+যায়|আছে)|" +
        "আমার\\s+(?:হাতে|সামনে)\\s*(?:কী|কি)\\s*আছে|" +
        "তুমি\\s+কি\\s+(?:আমাকে\\s+|এটা\\s+)?দেখতে\\s+(?:পাচ্ছো|পাও)|" +
        "camera\\s*(?:e|te|diye)?\\s*(?:ki|kya)\\s*(?:dekho|dekhcho|dekha\\s*jacche|ache)|" +
        "what\\s+(?:do|can)\\s+you\\s+see\\s+(?:through|in|on)\\s+(?:my\\s+)?(?:camera|front)|" +
        "can\\s+you\\s+see\\s+(?:me|this|through\\s+my\\s+camera))",
    RegexOption.IGNORE_CASE
)

private val VISUAL_SCREEN_LOOK_REGEX = Regex(
    "(?:(?:আমার\\s+)?স্ক্রিনে\\s*(?:কী|কি)\\s*(?:দেখছো|দেখাচ্ছে|আছে)|" +
        "screen\\s*(?:e|er|te)?\\s*(?:ki|kya)\\s*(?:dekhcho|dekhacche|ache)|" +
        "what\\s+(?:is|do\\s+you\\s+see)\\s+on\\s+my\\s+screen)",
    RegexOption.IGNORE_CASE
)

private val ACTION_TAG_REGEX = Regex("\\[\\[ACTION:([A-Z0-9_]+)(?::([^\\]]+))?\\]\\]")
private val PARTIAL_ACTION_TAIL_REGEX = Regex("\\[\\[ACTION:[^\\]]*$")

internal data class ParsedAiReply(
    val cleanText: String,
    val actions: List<Pair<String, String?>>
)

internal fun parseAiActionTags(rawText: String): ParsedAiReply {
    val actions = mutableListOf<Pair<String, String?>>()
    ACTION_TAG_REGEX.findAll(rawText).forEach { match ->
        val tagName = match.groupValues[1].trim()
        val arg = match.groupValues.getOrNull(2)?.trim()?.takeIf { it.isNotEmpty() }
        if (tagName.isNotEmpty()) {
            actions.add(tagName to arg)
        }
    }
    val cleaned = ACTION_TAG_REGEX.replace(rawText, "")
        .replace(Regex("[ \\t]+\\n"), "\n")
        .trim()
    return ParsedAiReply(cleanText = cleaned, actions = actions)
}

internal fun stripStreamingActionMarkers(rawText: String): String {
    val withoutCompleted = ACTION_TAG_REGEX.replace(rawText, "")
    return PARTIAL_ACTION_TAIL_REGEX.replace(withoutCompleted, "").trimEnd()
}

internal fun normalizeAiActions(actions: List<Pair<String, String?>>): List<Pair<String, String?>> {
    if (actions.isEmpty()) return actions
    val hasOpenYouTube = actions.any { (tag, arg) ->
        tag.equals("OPEN_APP", ignoreCase = true) &&
            arg?.trim()?.lowercase()?.contains("youtube") == true
    }
    if (!hasOpenYouTube) return actions

    val typedQuery = actions.firstOrNull { (tag, arg) ->
        (tag.equals("TYPE_AND_SEND", ignoreCase = true) || tag.equals("TYPE_TEXT", ignoreCase = true)) &&
            !arg.isNullOrBlank()
    }?.second?.trim()

    val clickedQuery = actions.lastOrNull { (tag, arg) ->
        tag.equals("CLICK_TEXT", ignoreCase = true) &&
            !arg.isNullOrBlank() &&
            !arg.trim().equals("search", ignoreCase = true) &&
            !arg.trim().equals("সার্চ", ignoreCase = true)
    }?.second?.trim()

    val resolvedQuery = typedQuery ?: clickedQuery
    if (resolvedQuery.isNullOrBlank()) return actions

    val cleaned = actions.filterNot { (tag, arg) ->
        (tag.equals("OPEN_APP", ignoreCase = true) && arg?.trim()?.lowercase()?.contains("youtube") == true) ||
            tag.equals("CLICK_TEXT", ignoreCase = true) ||
            tag.equals("TYPE_TEXT", ignoreCase = true) ||
            tag.equals("TYPE_AND_SEND", ignoreCase = true)
    }
    return listOf("SEARCH_YOUTUBE" to resolvedQuery) + cleaned
}

internal fun isCreatorQuestion(rawPrompt: String): Boolean {
    val normalized = rawPrompt.trim().replace(Regex("[.!?।]+$"), "").trim()
    if (normalized.isEmpty()) return false
    return CREATOR_QUESTION_REGEX.containsMatchIn(normalized)
}

enum class OrbMode {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    ERROR
}

sealed interface AiRequestState {
    data object Idle : AiRequestState
    data object Loading : AiRequestState
    data class Streaming(val text: String) : AiRequestState
    data class Success(val text: String) : AiRequestState
    data class Error(val message: String) : AiRequestState
}

enum class ActionBannerType {
    STARTING,
    STARTED,
    NOT_FOUND
}

data class ActionBannerState(
    val id: String = UUID.randomUUID().toString(),
    val type: ActionBannerType,
    val title: String,
    val message: String
)

data class BondhuUiState(
    val inputText: String = "",
    val turns: List<ChatTurn> = emptyList(),
    val aiState: AiRequestState = AiRequestState.Idle,
    val orbMode: OrbMode = OrbMode.IDLE,
    val liveTranscript: String = "",
    val audioLevel: Float = 0f,
    val settings: BondhuSettings = BondhuSettings(),
    val transientNotice: String? = null,
    val lastFailedPrompt: String? = null,
    val showSettingsDialog: Boolean = false,
    val settingsPromptMessage: String? = null,
    val activeSpeakingTurnId: String? = null,
    val isGeneratingImage: Boolean = false,
    val pendingAttachmentPath: String? = null,
    val pendingAttachmentPaths: List<String> = emptyList(),
    val isAccessibilityEnabled: Boolean = false,
    val isNotificationAccessEnabled: Boolean = false,
    val isFullChatVisible: Boolean = false,
    val actionBanner: ActionBannerState? = null,
    val isLiveCameraActive: Boolean = false,
    val liveCameraFacingBack: Boolean = true,
    val isScreenShareActive: Boolean = false,
    val latestScreenFramePath: String? = null,
    val cartesiaStatus: CartesiaTtsStatus = CartesiaTtsStatus.Ready
)

class BondhuViewModel(
    private val appContext: Context,
    private val aiRepository: BondhuAiRepository,
    private val chatRepository: ChatRepository,
    private val offlineRepository: OfflineRepository,
    private val offlineBrainEngine: OfflineBrainEngine,
    private val personalFileManager: PersonalFileManager,
    private val settingsRepository: SettingsRepository,
    private val voiceController: VoiceController,
    private val phoneActionHandler: PhoneActionHandler,
    private val networkChecker: NetworkChecker
) : ViewModel() {

    private val _inputText = MutableStateFlow("")
    private val _pendingUserTurn = MutableStateFlow<ChatTurn?>(null)
    private val _streamingAssistantTurn = MutableStateFlow<ChatTurn?>(null)
    private val _aiState = MutableStateFlow<AiRequestState>(AiRequestState.Idle)
    private val _liveTranscript = MutableStateFlow("")
    private val _transientNotice = MutableStateFlow<String?>(null)
    private val _lastFailedPrompt = MutableStateFlow<String?>(null)
    private val _activeSpeakingTurnId = MutableStateFlow<String?>(null)
    private val _isGeneratingImage = MutableStateFlow(false)
    private val _pendingAttachmentPaths = MutableStateFlow<List<String>>(emptyList())
    private val _isAccessibilityEnabled = MutableStateFlow(phoneActionHandler.isAccessibilityEnabled())
    private val _isNotificationAccessEnabled = MutableStateFlow(phoneActionHandler.isNotificationAccessEnabled())
    private val _isFullChatVisible = MutableStateFlow(false)
    private val _actionBanner = MutableStateFlow<ActionBannerState?>(null)
    private val _isLiveCameraActive = MutableStateFlow(false)
    private val _liveCameraFacingBack = MutableStateFlow(true)

    val autoReplyLogs: StateFlow<List<AutoReplySummary>> = IncomingMessageHub.autoReplyLogs

    val offlineNotes: StateFlow<List<OfflineNoteEntity>> = offlineRepository.notesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val offlineTransactions: StateFlow<List<OfflineTransactionEntity>> = offlineRepository.transactionsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val offlineKnowledge: StateFlow<List<OfflineKnowledgeEntity>> = offlineRepository.knowledgeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    private val _pendingMfsPayment = MutableStateFlow<PendingMfsPayment?>(null)
    val pendingMfsPayment: StateFlow<PendingMfsPayment?> = _pendingMfsPayment.asStateFlow()

    private val _managedFiles = MutableStateFlow<List<ManagedFileItem>>(emptyList())
    val managedFiles: StateFlow<List<ManagedFileItem>> = _managedFiles.asStateFlow()

    private val _galleryPhotos = MutableStateFlow<List<GalleryPhotoItem>>(emptyList())
    val galleryPhotos: StateFlow<List<GalleryPhotoItem>> = _galleryPhotos.asStateFlow()

    private val _linkedFolderName = MutableStateFlow<String?>(null)
    val linkedFolderName: StateFlow<String?> = _linkedFolderName.asStateFlow()

    private val _activeVaultTab = MutableStateFlow<Int?>(null)
    val activeVaultTab: StateFlow<Int?> = _activeVaultTab.asStateFlow()

    private val _requestLocationPermissionEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 2)
    val requestLocationPermissionEvent: SharedFlow<Unit> = _requestLocationPermissionEvent.asSharedFlow()

    private val _requestContactsPermissionEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 2)
    val requestContactsPermissionEvent: SharedFlow<Unit> = _requestContactsPermissionEvent.asSharedFlow()

    private val _galleryDeleteIntentEvent = MutableSharedFlow<PendingIntent>(extraBufferCapacity = 2)
    val galleryDeleteIntentEvent: SharedFlow<PendingIntent> = _galleryDeleteIntentEvent.asSharedFlow()

    private val _requestLiveCameraEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 2)
    val requestLiveCameraEvent: SharedFlow<Unit> = _requestLiveCameraEvent.asSharedFlow()

    private val _requestScreenShareEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 2)
    val requestScreenShareEvent: SharedFlow<Unit> = _requestScreenShareEvent.asSharedFlow()

    private val initialMissingKey = settingsRepository.getGeminiApiKey().isBlank()
    private val _showSettingsDialog = MutableStateFlow(false)
    private val _settingsPromptMessage = MutableStateFlow(
        if (initialMissingKey) MISSING_API_KEY_MESSAGE else null
    )

    private var activeGenerationJob: Job? = null
    private var autoRestartListeningJob: Job? = null
    private var actionBannerDismissJob: Job? = null
    private var consecutiveVoiceErrors = 0
    private var hasRecordPermissionFlag = false
    private var deferredLocationQueryPrompt: String? = null
    private var deferredContactsCommandPrompt: String? = null
    private var lastCartesiaNoticeText: String? = null
    private var lastCartesiaNoticeTimeMs: Long = 0L
    private var lastFailedWasImageRequest: Boolean = false
    private var lastFailedReferencePaths: List<String> = emptyList()

    private val persistedAndLiveTurnsFlow = combine(
        chatRepository.messagesFlow,
        _pendingUserTurn,
        _streamingAssistantTurn
    ) { persisted, pendingUser, streamingAssistant ->
        buildList {
            addAll(persisted)
            if (pendingUser != null && persisted.none { it.id == pendingUser.id }) {
                add(pendingUser)
            }
            if (streamingAssistant != null && persisted.none { it.id == streamingAssistant.id }) {
                add(streamingAssistant)
            }
        }
    }

    private val voiceStateFlow = combine(
        voiceController.isListening,
        voiceController.isSpeaking,
        voiceController.audioLevel,
        _activeSpeakingTurnId,
        voiceController.cartesiaStatus
    ) { isListening, isSpeaking, audioLevel, activeTurnId, cartesiaStatus ->
        VoiceUiState(
            isListening = isListening,
            isSpeaking = isSpeaking,
            audioLevel = audioLevel,
            activeSpeakingTurnId = if (isSpeaking) activeTurnId else null,
            cartesiaStatus = cartesiaStatus
        )
    }

    private val textAndHistoryFlow = combine(
        _inputText,
        persistedAndLiveTurnsFlow,
        _aiState,
        _liveTranscript
    ) { inputText, turns, aiState, liveTranscript ->
        Quad(inputText, turns, aiState, liveTranscript)
    }

    private val dialogAndNoticeFlow = combine(
        _transientNotice,
        _lastFailedPrompt,
        _showSettingsDialog,
        _settingsPromptMessage,
        _isGeneratingImage
    ) { notice, failedPrompt, showSettings, settingsMsg, isGenImage ->
        DialogNoticeState(notice, failedPrompt, showSettings, settingsMsg, isGenImage)
    }

    private val accessibilityStatusFlow = combine(
        _isAccessibilityEnabled,
        AccessibilityAutomationBridge.isServiceConnected
    ) { cached, live -> cached || live }

    private val notificationAccessStatusFlow = combine(
        _isNotificationAccessEnabled,
        IncomingMessageHub.isListenerConnected
    ) { cached, live -> cached || live }

    private val visionStatusFlow = combine(
        _isLiveCameraActive,
        _liveCameraFacingBack,
        LiveVisionHub.isScreenShareActive,
        LiveVisionHub.latestScreenFramePath
    ) { liveCam, backCam, screenActive, screenFrame ->
        VisionUiFlags(liveCam, backCam, screenActive, screenFrame)
    }

    private val attachmentAndAccessibilityFlow = combine(
        _pendingAttachmentPaths,
        accessibilityStatusFlow,
        notificationAccessStatusFlow,
        _isFullChatVisible,
        _actionBanner
    ) { attachmentPaths, accEnabled, notifEnabled, isFullChat, actionBanner ->
        AttachmentAndUiFlags(attachmentPaths, accEnabled, notifEnabled, isFullChat, actionBanner)
    }

    private val combinedUiFlagsFlow = combine(
        attachmentAndAccessibilityFlow,
        visionStatusFlow
    ) { attachState, visionState ->
        attachState to visionState
    }

    val uiState: StateFlow<BondhuUiState> = combine(
        textAndHistoryFlow,
        voiceStateFlow,
        settingsRepository.settingsFlow,
        dialogAndNoticeFlow,
        combinedUiFlagsFlow
    ) { textQuad, voiceState, settings, dialogState, (attachState, visionState) ->
        val (inputText, turns, aiState, liveTranscript) = textQuad
        val (notice, failedPrompt, showSettings, settingsMsg, isGeneratingImage) = dialogState

        val orbMode = when {
            voiceState.isListening -> OrbMode.LISTENING
            aiState is AiRequestState.Loading || aiState is AiRequestState.Streaming -> OrbMode.THINKING
            voiceState.isSpeaking -> OrbMode.SPEAKING
            else -> OrbMode.IDLE
        }

        BondhuUiState(
            inputText = inputText,
            turns = turns,
            aiState = aiState,
            orbMode = orbMode,
            liveTranscript = liveTranscript,
            audioLevel = voiceState.audioLevel,
            settings = settings,
            transientNotice = notice,
            lastFailedPrompt = failedPrompt,
            showSettingsDialog = showSettings,
            settingsPromptMessage = settingsMsg,
            activeSpeakingTurnId = voiceState.activeSpeakingTurnId,
            isGeneratingImage = isGeneratingImage,
            pendingAttachmentPath = attachState.pendingAttachmentPaths.firstOrNull(),
            pendingAttachmentPaths = attachState.pendingAttachmentPaths,
            isAccessibilityEnabled = attachState.isAccessibilityEnabled,
            isNotificationAccessEnabled = attachState.isNotificationAccessEnabled,
            isFullChatVisible = attachState.isFullChatVisible,
            actionBanner = attachState.actionBanner,
            isLiveCameraActive = visionState.isLiveCameraActive,
            liveCameraFacingBack = visionState.liveCameraFacingBack,
            isScreenShareActive = visionState.isScreenShareActive,
            latestScreenFramePath = visionState.latestScreenFramePath,
            cartesiaStatus = voiceState.cartesiaStatus
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = BondhuUiState(
            showSettingsDialog = false,
            settingsPromptMessage = if (initialMissingKey) MISSING_API_KEY_MESSAGE else null,
            isAccessibilityEnabled = runCatching { phoneActionHandler.isAccessibilityEnabled() }.getOrDefault(false),
            isNotificationAccessEnabled = runCatching { phoneActionHandler.isNotificationAccessEnabled() }.getOrDefault(false)
        )
    )

    private val startupExceptionHandler = kotlinx.coroutines.CoroutineExceptionHandler { _, throwable ->
        Log.e(TAG, "Recoverable coroutine error in BondhuViewModel", throwable)
    }

    init {
        viewModelScope.launch(Dispatchers.IO + startupExceptionHandler) {
            runCatching { offlineRepository.ensureSeeded() }
                .onFailure { Log.w(TAG, "Offline DB seed skipped on startup", it) }
            runCatching { refreshManagedFiles(null) }
                .onFailure { Log.w(TAG, "Vault file refresh skipped on startup", it) }
        }
        viewModelScope.launch(startupExceptionHandler) {
            settingsRepository.settingsFlow
                .map { it.linkedFolderUri }
                .distinctUntilChanged()
                .collect { linkedFolderUri ->
                    val uri = linkedFolderUri?.let { runCatching { Uri.parse(it) }.getOrNull() }
                    withContext(Dispatchers.IO) {
                        runCatching {
                            _linkedFolderName.value = personalFileManager.getSafFolderDisplayName(uri)
                            _managedFiles.value = personalFileManager.listFiles(uri)
                        }.onFailure {
                            Log.w(TAG, "Failed refreshing SAF folder on settings update", it)
                        }
                    }
                }
        }
        viewModelScope.launch {
            voiceController.speechBatchCompleted.collect {
                _activeSpeakingTurnId.value = null
                if (uiState.value.settings.alwaysListeningEnabled) {
                    scheduleAutoListenRestart(450L)
                }
            }
        }
        viewModelScope.launch {
            VoiceServiceBridge.stopRequested.collect {
                setAlwaysListeningEnabled(enabled = false, hasRecordPermission = hasRecordPermissionFlag)
            }
        }
        viewModelScope.launch {
            AccessibilityAutomationBridge.returnedFromTask.collect { notice ->
                _isFullChatVisible.value = false
                _aiState.value = AiRequestState.Success(notice)
                val settings = uiState.value.settings
                if (settings.voiceRepliesEnabled) {
                    voiceController.speak(
                        text = notice,
                        speechRate = settings.speechRate,
                        preferMaleVoice = settings.preferMaleVoice
                    )
                } else if (settings.alwaysListeningEnabled) {
                    scheduleAutoListenRestart(450L)
                }
            }
        }
        viewModelScope.launch {
            IncomingMessageHub.autoReplyEvents.collect { summary ->
                val now = System.currentTimeMillis()
                val logText = when (summary.status) {
                    AutoReplyStatus.SENT ->
                        "${summary.appLabel}-এ ${summary.senderName}-কে অটো রিপ্লাই: \"${summary.replyText}\""
                    AutoReplyStatus.FAILED ->
                        "${summary.appLabel}-এ ${summary.senderName}-কে অটো রিপ্লাই পাঠানো যায়নি (${summary.note})"
                    else -> return@collect
                }
                if (summary.status == AutoReplyStatus.SENT) {
                    val turn = ChatTurn(
                        id = UUID.randomUUID().toString(),
                        isUser = false,
                        text = logText,
                        createdAt = now
                    )
                    chatRepository.saveTurn(turn, createdAt = now)
                }
                _aiState.value = AiRequestState.Success(logText)
            }
        }
        viewModelScope.launch {
            voiceController.cartesiaFailureNotice.collect { notice ->
                val now = System.currentTimeMillis()
                if (notice != lastCartesiaNoticeText || now - lastCartesiaNoticeTimeMs > 45_000L) {
                    lastCartesiaNoticeText = notice
                    lastCartesiaNoticeTimeMs = now
                    _transientNotice.value = notice
                }
            }
        }
    }

    fun syncMicPermission(granted: Boolean) {
        hasRecordPermissionFlag = granted
        if (granted &&
            uiState.value.settings.alwaysListeningEnabled &&
            !voiceController.isListening.value &&
            !voiceController.isSpeaking.value &&
            uiState.value.orbMode != OrbMode.THINKING
        ) {
            scheduleAutoListenRestart(300L)
        }
    }

    fun refreshAccessibilityStatus() {
        _isAccessibilityEnabled.value = phoneActionHandler.isAccessibilityEnabled()
        _isNotificationAccessEnabled.value = phoneActionHandler.isNotificationAccessEnabled()
    }

    fun openAccessibilitySettings() {
        phoneActionHandler.openAccessibilitySettings()
    }

    fun openNotificationListenerSettings() {
        phoneActionHandler.openNotificationListenerSettings()
    }

    fun setAutoReplyMessagesEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setAutoReplyMessagesEnabled(enabled)
        }
        if (enabled && !phoneActionHandler.isNotificationAccessEnabled()) {
            _transientNotice.value = "অটো রিপ্লাইয়ের জন্য একবার Notification Access দিন।"
            phoneActionHandler.openNotificationListenerSettings()
        }
    }

    fun setAutoReplyMode(mode: AutoReplyMode) {
        viewModelScope.launch {
            settingsRepository.setAutoReplyMode(mode)
        }
    }

    fun setAutoReplyDefaultText(text: String) {
        viewModelScope.launch {
            settingsRepository.setAutoReplyDefaultText(text)
        }
    }

    fun addAutoReplyRule(contactName: String, customReply: String, isPriority: Boolean = false) {
        viewModelScope.launch {
            settingsRepository.addAutoReplyRule(contactName, customReply, isPriority)
        }
    }

    private fun applyTalkToContactsConfig(prepared: PhoneActionResult.TalkToContactsPrepared) {
        viewModelScope.launch {
            prepared.resolvedContactNames.forEach { contactName ->
                settingsRepository.addAutoReplyRule(
                    contactName = contactName,
                    customReply = "",
                    isPriority = true
                )
            }
            settingsRepository.setAutoReplyMode(AutoReplyMode.SPECIFIC_CONTACTS)
            settingsRepository.setAutoReplyMessagesEnabled(true)
        }
    }

    fun toggleAutoReplyRulePriority(ruleId: String) {
        viewModelScope.launch {
            settingsRepository.toggleAutoReplyRulePriority(ruleId)
        }
    }

    fun setQuietHoursEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setQuietHoursEnabled(enabled)
        }
    }

    fun setQuietHoursWindow(startMinutes: Int, endMinutes: Int) {
        viewModelScope.launch {
            settingsRepository.setQuietHoursWindow(startMinutes, endMinutes)
        }
    }

    fun removeAutoReplyRule(ruleId: String) {
        viewModelScope.launch {
            settingsRepository.removeAutoReplyRule(ruleId)
        }
    }

    fun clearAutoReplyLogs() {
        IncomingMessageHub.clearLogs()
    }

    fun onContactsPermissionResult(granted: Boolean) {
        val retryPrompt = deferredContactsCommandPrompt
        deferredContactsCommandPrompt = null
        if (granted && !retryPrompt.isNullOrBlank()) {
            sendMessage(retryPrompt)
        }
    }

    fun attachImageUri(uri: Uri) {
        attachImageUris(listOf(uri))
    }

    fun attachImageUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val existing = _pendingAttachmentPaths.value
            val remainingSlots = (3 - existing.size).coerceAtLeast(0)
            val savedPaths = if (remainingSlots > 0) {
                aiRepository.saveAttachmentsFromUris(uris, maxCount = remainingSlots)
            } else {
                // Replace all with new batch up to 3 if user picks fresh after full
                aiRepository.saveAttachmentsFromUris(uris, maxCount = 3)
            }
            if (savedPaths.isNotEmpty()) {
                val updated = if (remainingSlots > 0) {
                    (existing + savedPaths).distinct().take(3)
                } else {
                    savedPaths
                }
                _pendingAttachmentPaths.value = updated
                _transientNotice.value = null
            } else {
                _transientNotice.value = "ছবিটি লোড করা যায়নি। অন্য একটি ছবি বেছে নিন।"
            }
        }
    }

    fun removePendingAttachment(path: String) {
        _pendingAttachmentPaths.value = _pendingAttachmentPaths.value.filterNot { it == path }
    }

    fun clearPendingAttachment() {
        _pendingAttachmentPaths.value = emptyList()
    }

    suspend fun savePickedStudioImages(uris: List<Uri>, maxCount: Int = 3): List<String> =
        aiRepository.saveAttachmentsFromUris(uris, maxCount = maxCount)

    fun setLiveCameraActive(active: Boolean) {
        _isLiveCameraActive.value = active
        if (!active) {
            LiveVisionHub.cameraSnapshotRequester = null
            LiveVisionHub.updateCameraFrame(null)
        } else {
            showActionBanner(
                type = ActionBannerType.STARTED,
                title = "LIVE CAMERA",
                message = "লাইভ ক্যামেরা চালু হয়েছে — এখন যেকোনো প্রশ্ন করলে দেখে উত্তর দেবো।"
            )
        }
    }

    fun flipLiveCamera() {
        _liveCameraFacingBack.value = !_liveCameraFacingBack.value
    }

    fun captureAndAnalyzeLiveCameraFrame(customPrompt: String? = null) {
        val prompt = customPrompt?.trim()?.takeIf { it.isNotEmpty() }
            ?: _inputText.value.trim().takeIf { it.isNotEmpty() }
            ?: "ক্যামেরার সামনে কী দেখছো? বাংলায় সহজ করে বলো।"
        _inputText.value = ""

        val apiKey = settingsRepository.getGeminiApiKey()
        val isConnected = networkChecker.isConnected()
        val activeSettings = uiState.value.settings
        if (apiKey.isBlank()) {
            _transientNotice.value = MISSING_API_KEY_MESSAGE
            _settingsPromptMessage.value = MISSING_API_KEY_MESSAGE
            _showSettingsDialog.value = true
            return
        }
        if (!isConnected) {
            _transientNotice.value = OFFLINE_BANNER_MESSAGE
            if (activeSettings.voiceRepliesEnabled) {
                voiceController.speak(
                    text = OFFLINE_BENGALI_SPEECH,
                    speechRate = activeSettings.speechRate,
                    preferMaleVoice = activeSettings.preferMaleVoice
                )
            }
            return
        }

        viewModelScope.launch {
            showActionBanner(
                type = ActionBannerType.STARTING,
                title = "LIVE CAMERA",
                message = "ক্যামেরার ফ্রেম বিশ্লেষণ করছি…"
            )
            val framePath = LiveVisionHub.captureFreshCameraFrameOrLatest()
            if (framePath == null) {
                showActionBanner(
                    type = ActionBannerType.NOT_FOUND,
                    title = "Camera Frame",
                    message = "ক্যামেরা ফ্রেম এখনো প্রস্তুত নয় — একটু অপেক্ষা করে আবার চেষ্টা করো।"
                )
                return@launch
            }
            showActionBanner(
                type = ActionBannerType.STARTED,
                title = "LIVE CAMERA",
                message = "ফ্রেম বিশ্লেষণের জন্য পাঠানো হয়েছে।"
            )
            continueWithGeminiRequest(
                cleanPrompt = prompt,
                attachedPath = framePath,
                apiKey = apiKey,
                activeSettings = activeSettings,
                visualSource = VisualInputSource.LIVE_CAMERA
            )
        }
    }

    fun onScreenSharePermissionResult(resultCode: Int, data: Intent?) {
        if (resultCode == android.app.Activity.RESULT_OK && data != null) {
            BondhuScreenShareService.start(appContext, resultCode, data)
            showActionBanner(
                type = ActionBannerType.STARTED,
                title = "SHARE SCREEN",
                message = "স্ক্রিন শেয়ার চালু হয়েছে — এখন যেকোনো প্রশ্ন করলে স্ক্রিন দেখে উত্তর দেবো।"
            )
        } else {
            LiveVisionHub.setScreenShareActive(false)
            showActionBanner(
                type = ActionBannerType.NOT_FOUND,
                title = "Share Screen",
                message = "স্ক্রিন শেয়ার অনুমতি দেওয়া হয়নি।"
            )
        }
    }

    fun stopScreenShare() {
        BondhuScreenShareService.stop(appContext)
        showActionBanner(
            type = ActionBannerType.STARTED,
            title = "SHARE SCREEN",
            message = "স্ক্রিন শেয়ার বন্ধ করা হয়েছে।"
        )
    }

    fun analyzeCurrentScreenFrame(customPrompt: String? = null) {
        val prompt = customPrompt?.trim()?.takeIf { it.isNotEmpty() }
            ?: _inputText.value.trim().takeIf { it.isNotEmpty() }
            ?: "আমার স্ক্রিনে কী দেখা যাচ্ছে? মূল বিষয় বা সমস্যা বাংলায় বলো।"
        _inputText.value = ""

        val apiKey = settingsRepository.getGeminiApiKey()
        val isConnected = networkChecker.isConnected()
        val activeSettings = uiState.value.settings
        if (apiKey.isBlank()) {
            _transientNotice.value = MISSING_API_KEY_MESSAGE
            _settingsPromptMessage.value = MISSING_API_KEY_MESSAGE
            _showSettingsDialog.value = true
            return
        }
        if (!isConnected) {
            _transientNotice.value = OFFLINE_BANNER_MESSAGE
            if (activeSettings.voiceRepliesEnabled) {
                voiceController.speak(
                    text = OFFLINE_BENGALI_SPEECH,
                    speechRate = activeSettings.speechRate,
                    preferMaleVoice = activeSettings.preferMaleVoice
                )
            }
            return
        }

        val framePath = LiveVisionHub.latestScreenFramePath.value
        if (framePath.isNullOrBlank()) {
            showActionBanner(
                type = ActionBannerType.NOT_FOUND,
                title = "Share Screen",
                message = "স্ক্রিন ফ্রেম এখনো ক্যাপচার হয়নি — একটু পর আবার চাপ দিন।"
            )
            return
        }
        showActionBanner(
            type = ActionBannerType.STARTED,
            title = "SHARE SCREEN",
            message = "স্ক্রিন বিশ্লেষণ করছি…"
        )
        continueWithGeminiRequest(
            cleanPrompt = prompt,
            attachedPath = framePath,
            apiKey = apiKey,
            activeSettings = activeSettings,
            visualSource = VisualInputSource.SHARE_SCREEN
        )
    }

    fun onLocationPermissionResult(granted: Boolean) {
        val retryPrompt = deferredLocationQueryPrompt
        deferredLocationQueryPrompt = null
        if (granted && !retryPrompt.isNullOrBlank()) {
            sendMessage(retryPrompt)
        } else if (!granted) {
            _transientNotice.value = "বর্তমান লোকেশন জানতে লোকেশন পারমিশন প্রয়োজন।"
        }
    }

    fun onInputChanged(newText: String) {
        autoRestartListeningJob?.cancel()
        if (voiceController.isListening.value) {
            voiceController.stopListening()
            _liveTranscript.value = ""
        }
        if (newText.isNotEmpty() && voiceController.isSpeaking.value) {
            voiceController.stopSpeaking()
        }
        _inputText.value = newText
        if (_transientNotice.value != null) {
            _transientNotice.value = null
            _lastFailedPrompt.value = null
            lastFailedWasImageRequest = false
            lastFailedReferencePaths = emptyList()
        }
    }

    fun dismissNotice() {
        _transientNotice.value = null
        _lastFailedPrompt.value = null
        lastFailedWasImageRequest = false
        lastFailedReferencePaths = emptyList()
    }

    fun showNotice(message: String) {
        _transientNotice.value = message
    }

    fun openSettings(promptMessage: String? = null) {
        refreshAccessibilityStatus()
        _settingsPromptMessage.value = promptMessage ?: if (settingsRepository.getGeminiApiKey().isBlank()) {
            MISSING_API_KEY_MESSAGE
        } else {
            null
        }
        _showSettingsDialog.value = true
    }

    fun dismissSettings() {
        _showSettingsDialog.value = false
        _settingsPromptMessage.value = null
    }

    fun saveGeminiApiKey(apiKey: String) {
        val cleaned = apiKey.trim()
        settingsRepository.saveGeminiApiKey(cleaned)
        if (cleaned.isNotEmpty()) {
            _settingsPromptMessage.value = null
            _showSettingsDialog.value = false
            _transientNotice.value = "API Key saved! You can now chat with Bondhu AI."
        } else {
            _settingsPromptMessage.value = MISSING_API_KEY_MESSAGE
        }
    }

    fun saveCartesiaApiKey(apiKey: String) {
        val cleaned = apiKey.trim()
        settingsRepository.saveCartesiaApiKey(cleaned)
        voiceController.refreshCartesiaStatus()
        lastCartesiaNoticeText = null
        lastCartesiaNoticeTimeMs = 0L
        if (cleaned.isNotEmpty()) {
            _transientNotice.value = "Cartesia Voice Key সেভ হয়েছে — বাংলা কণ্ঠ পরীক্ষা করা হচ্ছে!"
            testCartesiaVoice(uiState.value.settings.preferMaleVoice)
        } else {
            _transientNotice.value = "ম্যানুয়াল Cartesia Key মুছে ফেলা হয়েছে।"
        }
    }

    fun testCartesiaVoice(preferMaleVoice: Boolean) {
        lastCartesiaNoticeText = null
        lastCartesiaNoticeTimeMs = 0L
        setPreferMaleVoice(preferMaleVoice)
    }

    fun toggleAlwaysListening(
        hasRecordPermission: Boolean,
        onRequestPermission: () -> Unit
    ) {
        hasRecordPermissionFlag = hasRecordPermission
        val target = !uiState.value.settings.alwaysListeningEnabled
        if (target && !hasRecordPermission) {
            viewModelScope.launch {
                settingsRepository.setAlwaysListeningEnabled(true)
            }
            onRequestPermission()
            return
        }
        setAlwaysListeningEnabled(enabled = target, hasRecordPermission = hasRecordPermission)
    }

    fun setAlwaysListeningEnabled(
        enabled: Boolean,
        hasRecordPermission: Boolean = hasRecordPermissionFlag
    ) {
        hasRecordPermissionFlag = hasRecordPermission
        consecutiveVoiceErrors = 0
        autoRestartListeningJob?.cancel()
        viewModelScope.launch {
            settingsRepository.setAlwaysListeningEnabled(enabled)
        }
        if (enabled) {
            if (hasRecordPermission &&
                !voiceController.isSpeaking.value &&
                uiState.value.orbMode != OrbMode.THINKING
            ) {
                scheduleAutoListenRestart(250L)
            }
        } else {
            voiceController.stopListening()
            _liveTranscript.value = ""
        }
    }

    fun onMicClicked(
        hasRecordPermission: Boolean,
        onRequestPermission: () -> Unit,
        onFallbackToSystemDialog: () -> Unit = {}
    ) {
        hasRecordPermissionFlag = hasRecordPermission
        autoRestartListeningJob?.cancel()

        if (voiceController.isListening.value) {
            voiceController.stopListening()
            _liveTranscript.value = ""
            if (uiState.value.settings.alwaysListeningEnabled) {
                viewModelScope.launch {
                    settingsRepository.setAlwaysListeningEnabled(false)
                }
            }
            return
        }

        if (uiState.value.orbMode == OrbMode.THINKING) {
            activeGenerationJob?.cancel()
            _pendingUserTurn.value = null
            _streamingAssistantTurn.value = null
            _aiState.value = AiRequestState.Idle
        }

        if (voiceController.isSpeaking.value) {
            voiceController.stopSpeaking()
        }

        if (!hasRecordPermission) {
            onRequestPermission()
            return
        }

        startVoiceCapture(onFallbackToSystemDialog)
    }

    fun onSpeakerButtonClicked() {
        if (voiceController.isSpeaking.value) {
            stopSpeaking()
        } else {
            val currentlyEnabled = uiState.value.settings.voiceRepliesEnabled
            setVoiceRepliesEnabled(!currentlyEnabled)
        }
    }

    fun onOrbClicked(
        hasRecordPermission: Boolean,
        onRequestPermission: () -> Unit,
        onFallbackToSystemDialog: () -> Unit = {}
    ) {
        hasRecordPermissionFlag = hasRecordPermission
        when (uiState.value.orbMode) {
            OrbMode.SPEAKING -> stopSpeaking()
            OrbMode.LISTENING -> {
                autoRestartListeningJob?.cancel()
                voiceController.stopListening()
                _liveTranscript.value = ""
                if (uiState.value.settings.alwaysListeningEnabled) {
                    viewModelScope.launch {
                        settingsRepository.setAlwaysListeningEnabled(false)
                    }
                }
            }
            OrbMode.THINKING -> {
                activeGenerationJob?.cancel()
                _pendingUserTurn.value = null
                _streamingAssistantTurn.value = null
                _aiState.value = AiRequestState.Idle
            }
            OrbMode.IDLE, OrbMode.ERROR -> {
                if (_inputText.value.isNotBlank()) {
                    return
                }
                if (!hasRecordPermission) {
                    onRequestPermission()
                } else {
                    startVoiceCapture(onFallbackToSystemDialog)
                }
            }
        }
    }

    fun createSpeechDialogIntent(): Intent =
        voiceController.createSpeechDialogIntent(
            languageTag = uiState.value.settings.voiceInputLanguage.languageTag
        )

    fun startVoiceCapture(onFallbackToSystemDialog: () -> Unit = {}) {
        autoRestartListeningJob?.cancel()
        val isContinuous = uiState.value.settings.alwaysListeningEnabled
        if (!isContinuous) {
            _transientNotice.value = null
            _lastFailedPrompt.value = null
        }
        _liveTranscript.value = ""
        voiceController.startListening(
            languageTag = uiState.value.settings.voiceInputLanguage.languageTag,
            continuousMode = isContinuous,
            onPartialResult = { partial ->
                _liveTranscript.value = partial
            },
            onFinalResult = { transcript ->
                consecutiveVoiceErrors = 0
                _liveTranscript.value = ""
                sendMessage(transcript)
            },
            onError = { errorCode, errorMsg ->
                _liveTranscript.value = ""
                handleVoiceRecognitionError(errorCode, errorMsg)
            },
            onFallbackToSystemDialog = {
                _liveTranscript.value = ""
                onFallbackToSystemDialog()
            }
        )
    }

    private fun handleVoiceRecognitionError(errorCode: Int, errorMsg: String) {
        val alwaysOn = uiState.value.settings.alwaysListeningEnabled
        if (!alwaysOn) {
            _transientNotice.value = errorMsg
            return
        }

        when (errorCode) {
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                setAlwaysListeningEnabled(enabled = false, hasRecordPermission = false)
                _transientNotice.value = errorMsg
            }
            SpeechRecognizer.ERROR_NO_MATCH,
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
            SpeechRecognizer.ERROR_CLIENT -> {
                consecutiveVoiceErrors = 0
                scheduleAutoListenRestart(420L)
            }
            else -> {
                consecutiveVoiceErrors++
                if (consecutiveVoiceErrors <= 6) {
                    scheduleAutoListenRestart(1100L)
                } else {
                    setAlwaysListeningEnabled(enabled = false, hasRecordPermission = hasRecordPermissionFlag)
                    _transientNotice.value = "সবসময় ভয়েস চালু রাখতে সমস্যা হচ্ছে। আবার চেষ্টা করতে Live বাটনে চাপ দিন।"
                }
            }
        }
    }

    private fun scheduleAutoListenRestart(delayMs: Long) {
        autoRestartListeningJob?.cancel()
        autoRestartListeningJob = viewModelScope.launch {
            delay(delayMs)
            val state = uiState.value
            if (state.settings.alwaysListeningEnabled &&
                hasRecordPermissionFlag &&
                !voiceController.isListening.value &&
                !voiceController.isSpeaking.value &&
                state.orbMode != OrbMode.THINKING &&
                state.inputText.isBlank()
            ) {
                startVoiceCapture()
            }
        }
    }

    fun stopSpeaking() {
        _activeSpeakingTurnId.value = null
        voiceController.stopSpeaking()
        if (uiState.value.settings.alwaysListeningEnabled) {
            scheduleAutoListenRestart(400L)
        }
    }

    fun toggleSpeakMessage(turnId: String, text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        if (voiceController.isSpeaking.value && _activeSpeakingTurnId.value == turnId) {
            stopSpeaking()
            return
        }
        autoRestartListeningJob?.cancel()
        if (voiceController.isListening.value) {
            voiceController.stopListening()
            _liveTranscript.value = ""
        }
        _activeSpeakingTurnId.value = turnId
        val activeSettings = uiState.value.settings
        voiceController.speak(
            text = clean,
            speechRate = activeSettings.speechRate,
            preferMaleVoice = activeSettings.preferMaleVoice
        )
    }

    fun sendCurrentInput() {
        val text = _inputText.value.trim()
        val hasAttachment = _pendingAttachmentPaths.value.isNotEmpty()
        if (text.isEmpty() && !hasAttachment) return
        _inputText.value = ""
        sendMessage(text)
    }

    fun triggerWelcomeGreeting(isEnglish: Boolean = false) {
        autoRestartListeningJob?.cancel()
        voiceController.stopListening()
        voiceController.stopSpeaking()
        activeGenerationJob?.cancel()

        val greeting = if (isEnglish) WELCOME_ENGLISH_GREETING else WELCOME_BENGALI_GREETING
        val now = System.currentTimeMillis()
        val assistantTurn = ChatTurn(
            id = UUID.randomUUID().toString(),
            isUser = false,
            text = greeting,
            createdAt = now
        )
        viewModelScope.launch {
            chatRepository.saveTurn(assistantTurn, createdAt = now)
        }
        _aiState.value = AiRequestState.Success(greeting)
        val activeSettings = uiState.value.settings
        if (activeSettings.voiceRepliesEnabled) {
            _activeSpeakingTurnId.value = assistantTurn.id
            voiceController.speak(
                text = greeting,
                speechRate = activeSettings.speechRate,
                preferMaleVoice = activeSettings.preferMaleVoice
            )
        } else if (activeSettings.alwaysListeningEnabled) {
            scheduleAutoListenRestart(450L)
        }
    }

    fun onQuickActionChipClicked(chipAction: QuickActionType) {
        when (chipAction) {
            QuickActionType.WELCOME_GREETING -> triggerWelcomeGreeting(isEnglish = false)
            QuickActionType.OPEN_YOUTUBE -> sendMessage("Open YouTube")
            QuickActionType.OPEN_TIKTOK -> sendMessage("Open TikTok")
            QuickActionType.OPEN_FACEBOOK -> sendMessage("Open Facebook")
            QuickActionType.OPEN_INSTAGRAM -> sendMessage("Open Instagram")
            QuickActionType.GOOGLE_LOCATION -> sendMessage("আমার মোবাইলের গুগল লোকেশন চালু করো")
            QuickActionType.FIVERR_AUTO_GIG -> {
                _isFullChatVisible.value = true
                val topic = _inputText.value.trim()
                if (topic.isNotEmpty()) _inputText.value = ""
                val prompt = if (topic.isNotEmpty()) {
                    "Auto Gig for service: $topic"
                } else {
                    "Auto Gig: Complete Fiverr Gig pack for building Custom AI Web Apps & Modern Landing Pages using 100% Free Stack (HTML5/JS, Gemini Free Tier & Vercel/GitHub Pages)"
                }
                sendMessage(prompt)
            }
            QuickActionType.FIVERR_CLIENT_REPLY -> onFiverrClientReplyChipClicked(clipboardText = null)
            QuickActionType.FIVERR_FREE_APP_CODE,
            QuickActionType.WRITE_APP_WEB_CODE -> {
                _isFullChatVisible.value = true
                val topic = _inputText.value.trim()
                if (topic.isNotEmpty()) _inputText.value = ""
                val prompt = if (topic.isNotEmpty()) {
                    "Free App Code — Build 100% complete working single-file HTML5/CSS3/Vanilla JS app for: $topic"
                } else {
                    "Free App Code — Build a 100% complete, working single-file HTML5/CSS3/Vanilla JS Client Dashboard & AI Lead Generator Web App with 100% free hosting & Fiverr Delivery Message"
                }
                sendMessage(prompt)
            }
            QuickActionType.FIVERR_DELIVERY_PACK -> {
                _isFullChatVisible.value = true
                val topic = _inputText.value.trim()
                if (topic.isNotEmpty()) _inputText.value = ""
                val prompt = if (topic.isNotEmpty()) {
                    "Delivery Msg & 3-Step Free Hosting Guide for project: $topic"
                } else {
                    "Delivery Msg: Ready-to-send Fiverr Order Delivery Message and 3-step free deployment instructions (Vercel / GitHub Pages / Android APK)"
                }
                sendMessage(prompt)
            }
            QuickActionType.BUSINESS_ADVICE ->
                sendMessage("I want practical smart business advice for growing profits, calculating daily profit and loss, and getting more customers.")
            QuickActionType.CREATE_IMAGE,
            QuickActionType.ANALYZE_PHOTO,
            QuickActionType.ALWAYS_LISTEN -> Unit // Handled directly in BondhuScreen
        }
    }

    fun onFiverrClientReplyChipClicked(clipboardText: String?) {
        _isFullChatVisible.value = true
        val typed = _inputText.value.trim()
        if (typed.isNotEmpty()) {
            _inputText.value = ""
            sendMessage("Client Reply for this client message:\n$typed")
            return
        }
        val clipped = clipboardText?.trim().orEmpty()
        val isApiKeyNoise = clipped.startsWith("AIza") || clipped.startsWith("sk_") || clipped.length < 15
        if (clipped.isNotEmpty() && !isApiKeyNoise) {
            sendMessage("Client Reply for this client message:\n${clipped.take(1800)}")
        } else {
            sendMessage("Client Reply: Draft a psychology-backed, deal-closing Fiverr seller proposal & buyer reply for a custom website/AI web app project with 0 placeholders")
        }
    }

    fun autoFillFiverrFromTurn(turnText: String) {
        val clean = turnText.trim()
        if (clean.isEmpty()) return
        val activeSettings = uiState.value.settings
        val pack = extractFiverrAutoFillPack(clean)
        val isBengali = Regex("[\\u0980-\\u09FF]").containsMatchIn(clean) || true
        val res = phoneActionHandler.startFiverrAutoFill(pack, isBengali = isBengali)
        val bannerType = if (res.status == ActionExecutionStatus.STARTED) {
            ActionBannerType.STARTED
        } else {
            ActionBannerType.NOT_FOUND
        }
        showActionBanner(
            type = bannerType,
            title = res.actionTitle.ifBlank { "Fiverr Auto-Fill" },
            message = res.confirmationMessage
        )
        _transientNotice.value = res.confirmationMessage
        if (activeSettings.voiceRepliesEnabled) {
            voiceController.speak(
                text = res.confirmationMessage,
                speechRate = activeSettings.speechRate,
                preferMaleVoice = activeSettings.preferMaleVoice
            )
        }
    }

    fun generateImagePrompt(prompt: String, referenceImagePaths: List<String> = emptyList()) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty()) return
        sendImageGenerationRequest(
            cleanPrompt = cleanPrompt,
            referenceImagePaths = referenceImagePaths
        )
    }

    fun sendMessage(prompt: String) {
        val attachedPaths = _pendingAttachmentPaths.value
        val attachedPath = attachedPaths.firstOrNull()
        val trimmedInput = prompt.trim()
        val cleanPrompt = if (trimmedInput.isNotEmpty()) {
            trimmedInput
        } else if (attachedPaths.isNotEmpty()) {
            DEFAULT_PHOTO_ANALYSIS_PROMPT
        } else {
            return
        }

        _pendingAttachmentPaths.value = emptyList()
        autoRestartListeningJob?.cancel()
        voiceController.stopListening()
        voiceController.stopSpeaking()
        activeGenerationJob?.cancel()

        _transientNotice.value = null
        _lastFailedPrompt.value = null
        lastFailedWasImageRequest = false
        lastFailedReferencePaths = emptyList()
        _isGeneratingImage.value = false

        val activeSettings = uiState.value.settings

        // 0. Voice command to turn off Always-On listening
        val normalizedStop = cleanPrompt.replace(Regex("[.!?।]+$"), "").trim()
        if (attachedPath.isNullOrBlank() && STOP_ALWAYS_LISTEN_REGEX.matches(normalizedStop)) {
            setAlwaysListeningEnabled(enabled = false, hasRecordPermission = hasRecordPermissionFlag)
            val isBengali = Regex("[\\u0980-\\u09FF]").containsMatchIn(cleanPrompt)
            val reply = if (isBengali) {
                "ঠিক আছে, সবসময় মাইক্রোফোন শোনা বন্ধ করেছি। প্রয়োজনে আবার মাইক বাটনে চাপ দাও।"
            } else {
                "Okay, I turned off always-on listening. Tap the mic button whenever you need me."
            }
            saveAndSpeakSimpleReply(cleanPrompt, reply, activeSettings, restartAfter = false)
            return
        }

        // 0a. Instant warm Welcome greeting when explicitly requested
        if (attachedPath.isNullOrBlank() && SIMPLE_WELCOME_REGEX.matches(normalizedStop)) {
            val isBengali = Regex("[\\u0980-\\u09FF]").containsMatchIn(cleanPrompt)
            val greeting = if (isBengali) WELCOME_BENGALI_GREETING else WELCOME_ENGLISH_GREETING
            saveAndSpeakSimpleReply(cleanPrompt, greeting, activeSettings, restartAfter = true)
            return
        }

        // 0b. Instant creator attribution when asked who made Bondhu AI
        if (attachedPath.isNullOrBlank() && isCreatorQuestion(cleanPrompt)) {
            val isBengali = Regex("[\\u0980-\\u09FF]").containsMatchIn(cleanPrompt)
            val reply = if (isBengali) CREATOR_BENGALI_REPLY else CREATOR_ENGLISH_REPLY
            saveAndSpeakSimpleReply(cleanPrompt, reply, activeSettings, restartAfter = true)
            return
        }

        // 0c. Voice command to switch between Female and Male voice
        if (attachedPath.isNullOrBlank() && MALE_VOICE_CMD_REGEX.containsMatchIn(cleanPrompt)) {
            viewModelScope.launch {
                settingsRepository.setAvatarPersonaMode(AvatarPersonaMode.MALE)
                if (!activeSettings.voiceRepliesEnabled) {
                    settingsRepository.setVoiceRepliesEnabled(true)
                }
            }
            val updatedSettings = activeSettings.copy(
                avatarPersonaMode = AvatarPersonaMode.MALE,
                preferMaleVoice = true,
                voiceRepliesEnabled = true
            )
            saveAndSpeakSimpleReply(
                userText = cleanPrompt,
                assistantText = "ছেলের কণ্ঠ চালু।",
                activeSettings = updatedSettings,
                restartAfter = true
            )
            return
        }
        if (attachedPath.isNullOrBlank() && FEMALE_VOICE_CMD_REGEX.containsMatchIn(cleanPrompt)) {
            viewModelScope.launch {
                settingsRepository.setAvatarPersonaMode(AvatarPersonaMode.FEMALE)
                if (!activeSettings.voiceRepliesEnabled) {
                    settingsRepository.setVoiceRepliesEnabled(true)
                }
            }
            val updatedSettings = activeSettings.copy(
                avatarPersonaMode = AvatarPersonaMode.FEMALE,
                preferMaleVoice = false,
                voiceRepliesEnabled = true
            )
            saveAndSpeakSimpleReply(
                userText = cleanPrompt,
                assistantText = "মেয়ের কণ্ঠ চালু।",
                activeSettings = updatedSettings,
                restartAfter = true
            )
            return
        }

        // 0d. Voice commands to enable/disable Auto-Reply for incoming friend messages
        if (attachedPath.isNullOrBlank() && AUTO_REPLY_ON_CMD_REGEX.containsMatchIn(cleanPrompt)) {
            setAutoReplyMessagesEnabled(true)
            val reply = if (phoneActionHandler.isNotificationAccessEnabled()) {
                "বন্ধুদের মেসেজের অটো রিপ্লাই চালু করেছি।"
            } else {
                "অটো রিপ্লাই চালু করতে Notification Access দিন।"
            }
            saveAndSpeakSimpleReply(cleanPrompt, reply, activeSettings, restartAfter = true)
            return
        }
        if (attachedPath.isNullOrBlank() && AUTO_REPLY_OFF_CMD_REGEX.containsMatchIn(cleanPrompt)) {
            setAutoReplyMessagesEnabled(false)
            saveAndSpeakSimpleReply(cleanPrompt, "অটো রিপ্লাই বন্ধ করেছি।", activeSettings, restartAfter = true)
            return
        }

        // 0e. Voice/text commands to open Live Camera or Share Screen, or visual look queries when inactive
        if (attachedPath.isNullOrBlank() && LIVE_CAMERA_START_CMD_REGEX.containsMatchIn(cleanPrompt)) {
            _requestLiveCameraEvent.tryEmit(Unit)
            saveAndSpeakSimpleReply(
                userText = cleanPrompt,
                assistantText = "লাইভ ক্যামেরা চালু করছি — ক্যামেরার সামনে ধরলেই দেখে বাংলায় বলবো।",
                activeSettings = activeSettings,
                restartAfter = true
            )
            return
        }
        if (attachedPath.isNullOrBlank() && SHARE_SCREEN_START_CMD_REGEX.containsMatchIn(cleanPrompt)) {
            _requestScreenShareEvent.tryEmit(Unit)
            saveAndSpeakSimpleReply(
                userText = cleanPrompt,
                assistantText = "স্ক্রিন শেয়ার চালু করতে অনুমতি দাও, তারপর তোমার স্ক্রিন দেখে সাহায্য করবো।",
                activeSettings = activeSettings,
                restartAfter = true
            )
            return
        }
        if (attachedPath.isNullOrBlank() &&
            !_isLiveCameraActive.value &&
            VISUAL_CAMERA_LOOK_REGEX.containsMatchIn(cleanPrompt)
        ) {
            _requestLiveCameraEvent.tryEmit(Unit)
            saveAndSpeakSimpleReply(
                userText = cleanPrompt,
                assistantText = "লাইভ ক্যামেরা খুলছি, সামনে ধরো — দেখেই বাংলা বা বাংলিশে বলছি কী আছে!",
                activeSettings = activeSettings,
                restartAfter = true
            )
            return
        }
        if (attachedPath.isNullOrBlank() &&
            !LiveVisionHub.isScreenShareActive.value &&
            VISUAL_SCREEN_LOOK_REGEX.containsMatchIn(cleanPrompt)
        ) {
            _requestScreenShareEvent.tryEmit(Unit)
            saveAndSpeakSimpleReply(
                userText = cleanPrompt,
                assistantText = "স্ক্রিন শেয়ারের অনুমতি দাও — অনুমতি দিলেই তোমার স্ক্রিন দেখে বলে দেবো!",
                activeSettings = activeSettings,
                restartAfter = true
            )
            return
        }

        // 1. Check for Fiverr Screen Auto-Fill / "do it yourself on screen" requests
        if (attachedPath.isNullOrBlank() && detectFiverrScreenFillRequest(cleanPrompt)) {
            val existingFiverrTurn = uiState.value.turns.lastOrNull {
                !it.isUser && isFiverrContentTurn(it.text) && !it.text.contains("দুঃখিত")
            }
            val existingPack = existingFiverrTurn?.let { extractFiverrAutoFillPack(it.text) }
            val asksForNewAppGig = (cleanPrompt.contains("অ্যাপ") || cleanPrompt.contains("app", ignoreCase = true)) &&
                (existingPack == null || !existingPack.isGigPack)

            if (existingPack != null && !asksForNewAppGig) {
                FiverrAutoFillSessionStore.update(existingPack)
                val res = phoneActionHandler.startFiverrAutoFill(existingPack, isBengali = true)
                showActionBanner(
                    type = if (res.status == ActionExecutionStatus.STARTED) ActionBannerType.STARTED else ActionBannerType.NOT_FOUND,
                    title = res.actionTitle.ifBlank { "Fiverr Auto-Fill" },
                    message = res.confirmationMessage
                )
                saveAndSpeakSimpleReply(
                    userText = cleanPrompt,
                    assistantText = res.confirmationMessage,
                    activeSettings = activeSettings,
                    restartAfter = true
                )
                return
            } else if (networkChecker.isConnected()) {
                val autoGigPrompt = "Auto Gig: Complete Fiverr Gig pack for this app/service ($cleanPrompt) using 100% Free Stack"
                continueWithGeminiRequest(
                    cleanPrompt = autoGigPrompt,
                    attachedPath = null,
                    apiKey = settingsRepository.getGeminiApiKey(),
                    activeSettings = activeSettings,
                    visualSource = VisualInputSource.ATTACHMENT,
                    autoFillAfterGeneration = true
                )
                return
            }
        }

        if (attachedPath.isNullOrBlank()) {
            val isReturnCmd = com.example.control.isReturnToBondhuCommand(cleanPrompt)
            val isBengaliCmd = Regex("[\\u0980-\\u09FF]").containsMatchIn(cleanPrompt)
            showActionBanner(
                type = ActionBannerType.STARTING,
                title = if (isBengaliCmd) "কাজ শুরু হচ্ছে…" else "Starting action…",
                message = cleanPrompt
            )
            when (val phoneAction = phoneActionHandler.tryHandleCommand(cleanPrompt)) {
                is PhoneActionResult.Executed -> {
                    val bannerType = when (phoneAction.status) {
                        ActionExecutionStatus.NOT_FOUND,
                        ActionExecutionStatus.PERMISSION_NEEDED -> ActionBannerType.NOT_FOUND
                        ActionExecutionStatus.STARTED,
                        ActionExecutionStatus.INFO -> ActionBannerType.STARTED
                    }
                    val bannerTitle = phoneAction.actionTitle.ifBlank {
                        when (bannerType) {
                            ActionBannerType.NOT_FOUND -> if (isBengaliCmd) "পাওয়া যায়নি" else "Not Found"
                            ActionBannerType.STARTING -> if (isBengaliCmd) "কাজ শুরু হচ্ছে…" else "Starting…"
                            ActionBannerType.STARTED -> if (isBengaliCmd) "কাজ চালু হয়েছে" else "Action Started"
                        }
                    }
                    showActionBanner(
                        type = bannerType,
                        title = bannerTitle,
                        message = phoneAction.confirmationMessage
                    )
                    if (isReturnCmd) {
                        _isFullChatVisible.value = false
                    }
                    if (phoneAction.requiresLocationPermission) {
                        deferredLocationQueryPrompt = cleanPrompt
                        _requestLocationPermissionEvent.tryEmit(Unit)
                    }
                    if (phoneAction.requiresContactsPermission) {
                        deferredContactsCommandPrompt = cleanPrompt
                        _requestContactsPermissionEvent.tryEmit(Unit)
                    }
                    phoneAction.openVaultTab?.let { _activeVaultTab.value = it }
                    saveAndSpeakSimpleReply(
                        userText = cleanPrompt,
                        assistantText = phoneAction.confirmationMessage,
                        activeSettings = activeSettings,
                        restartAfter = true
                    )
                    return
                }
                is PhoneActionResult.MfsPaymentPrepared -> {
                    showActionBanner(
                        type = ActionBannerType.STARTED,
                        title = phoneAction.payment.provider.displayName,
                        message = phoneAction.confirmationMessage
                    )
                    if (phoneAction.requiresContactsPermission) {
                        deferredContactsCommandPrompt = cleanPrompt
                        _requestContactsPermissionEvent.tryEmit(Unit)
                    }
                    _pendingMfsPayment.value = phoneAction.payment
                    saveAndSpeakSimpleReply(
                        userText = cleanPrompt,
                        assistantText = phoneAction.confirmationMessage,
                        activeSettings = activeSettings,
                        restartAfter = true
                    )
                    return
                }
                is PhoneActionResult.TalkToContactsPrepared -> {
                    applyTalkToContactsConfig(phoneAction)
                    showActionBanner(
                        type = ActionBannerType.STARTED,
                        title = "${phoneAction.app.enName} Smart Chat",
                        message = phoneAction.confirmationMessage
                    )
                    if (phoneAction.requiresContactsPermission) {
                        deferredContactsCommandPrompt = cleanPrompt
                        _requestContactsPermissionEvent.tryEmit(Unit)
                    }
                    saveAndSpeakSimpleReply(
                        userText = cleanPrompt,
                        assistantText = phoneAction.confirmationMessage,
                        activeSettings = activeSettings,
                        restartAfter = true
                    )
                    return
                }
                PhoneActionResult.NotMatched -> {
                    if (_actionBanner.value?.type == ActionBannerType.STARTING) {
                        _actionBanner.value = null
                    }
                }
            }

            // 1b. Check Voice File / Gallery Manager commands (Works 100% offline & Play-compliant)
            val linkedUri = currentLinkedFolderUri()
            when (val fileCmd = personalFileManager.tryHandleVoiceFileCommand(cleanPrompt, linkedUri)) {
                is FileVoiceCommandResult.Executed -> {
                    refreshManagedFiles(linkedUri)
                    fileCmd.openVaultTab?.let { _activeVaultTab.value = it }
                    saveAndSpeakSimpleReply(
                        userText = cleanPrompt,
                        assistantText = fileCmd.replyText,
                        activeSettings = activeSettings,
                        restartAfter = true
                    )
                    return
                }
                FileVoiceCommandResult.NotMatched -> Unit
            }
        }

        val isConnected = networkChecker.isConnected()
        val apiKey = settingsRepository.getGeminiApiKey()
        val liveCamOn = _isLiveCameraActive.value
        val screenShareOn = LiveVisionHub.isScreenShareActive.value

        // 1c. If Live Camera or Share Screen is active, automatically grab visual frame and send to Gemini Multimodal
        if (attachedPath.isNullOrBlank() && (liveCamOn || screenShareOn)) {
            if (apiKey.isBlank()) {
                _aiState.value = AiRequestState.Idle
                _transientNotice.value = MISSING_API_KEY_MESSAGE
                _settingsPromptMessage.value = MISSING_API_KEY_MESSAGE
                _showSettingsDialog.value = true
                return
            }
            if (!isConnected) {
                _aiState.value = AiRequestState.Idle
                _transientNotice.value = OFFLINE_BANNER_MESSAGE
                _lastFailedPrompt.value = cleanPrompt
                if (activeSettings.voiceRepliesEnabled) {
                    voiceController.speak(
                        text = OFFLINE_BENGALI_SPEECH,
                        speechRate = activeSettings.speechRate,
                        preferMaleVoice = activeSettings.preferMaleVoice
                    )
                }
                return
            }
            viewModelScope.launch {
                val (framePath, visualSource) = if (liveCamOn) {
                    LiveVisionHub.captureFreshCameraFrameOrLatest() to VisualInputSource.LIVE_CAMERA
                } else {
                    LiveVisionHub.latestScreenFramePath.value to VisualInputSource.SHARE_SCREEN
                }
                if (framePath != null) {
                    showActionBanner(
                        type = ActionBannerType.STARTED,
                        title = if (visualSource == VisualInputSource.LIVE_CAMERA) "LIVE CAMERA" else "SHARE SCREEN",
                        message = if (visualSource == VisualInputSource.LIVE_CAMERA) {
                            "ক্যামেরা ফ্রেম দেখে উত্তর দিচ্ছি…"
                        } else {
                            "স্ক্রিন দেখে উত্তর দিচ্ছি…"
                        }
                    )
                }
                continueWithGeminiRequest(
                    cleanPrompt = cleanPrompt,
                    attachedPath = framePath,
                    apiKey = apiKey,
                    activeSettings = activeSettings,
                    visualSource = visualSource
                )
            }
            return
        }

        // 1b. Direct image generation requests (text-to-image OR photo edit/combine with uploaded photos)
        if (attachedPaths.isNotEmpty() && isImageEditOrCombineRequest(cleanPrompt, attachedPaths.size)) {
            sendImageGenerationRequest(cleanPrompt, referenceImagePaths = attachedPaths)
            return
        }
        if (attachedPaths.isEmpty() && isImageGenerationRequest(cleanPrompt)) {
            sendImageGenerationRequest(cleanPrompt)
            return
        }

        // 2. Local Offline Brain (Notes, Ledger, Math, Device Status, Teachable Knowledge, Offline Fallback)
        if (attachedPath.isNullOrBlank()) {
            val fiverrMode = detectFiverrWorkflowMode(cleanPrompt)
            viewModelScope.launch {
                val brainResult = if (fiverrMode == FiverrWorkflowMode.NONE) {
                    withContext(Dispatchers.IO) {
                        offlineBrainEngine.handleLocalQueryOrCommand(
                            rawPrompt = cleanPrompt,
                            isConnected = isConnected
                        )
                    }
                } else {
                    OfflineBrainResult.NotHandled
                }
                when (brainResult) {
                    is OfflineBrainResult.Answered -> {
                        brainResult.openVaultTab?.let { _activeVaultTab.value = it }
                        saveAndSpeakSimpleReply(
                            userText = cleanPrompt,
                            assistantText = brainResult.replyText,
                            activeSettings = activeSettings,
                            restartAfter = true
                        )
                    }
                    OfflineBrainResult.NotHandled -> {
                        if (!isConnected) {
                            _aiState.value = AiRequestState.Idle
                            _transientNotice.value = OFFLINE_BANNER_MESSAGE
                            _lastFailedPrompt.value = cleanPrompt
                            if (activeSettings.voiceRepliesEnabled) {
                                voiceController.speak(
                                    text = OFFLINE_BENGALI_SPEECH,
                                    speechRate = activeSettings.speechRate,
                                    preferMaleVoice = activeSettings.preferMaleVoice
                                )
                            }
                        } else {
                            continueWithGeminiRequest(
                                cleanPrompt = cleanPrompt,
                                attachedPath = attachedPath,
                                attachedPaths = attachedPaths,
                                apiKey = apiKey,
                                activeSettings = activeSettings,
                                visualSource = VisualInputSource.ATTACHMENT
                            )
                        }
                    }
                }
            }
            return
        }

        // 3. Attached image path requires API Key & Internet
        if (apiKey.isBlank()) {
            _aiState.value = AiRequestState.Idle
            _transientNotice.value = MISSING_API_KEY_MESSAGE
            _settingsPromptMessage.value = MISSING_API_KEY_MESSAGE
            _showSettingsDialog.value = true
            return
        }

        if (!isConnected) {
            _aiState.value = AiRequestState.Idle
            _transientNotice.value = OFFLINE_BANNER_MESSAGE
            _lastFailedPrompt.value = cleanPrompt
            if (activeSettings.voiceRepliesEnabled) {
                voiceController.speak(
                    text = OFFLINE_BENGALI_SPEECH,
                    speechRate = activeSettings.speechRate,
                    preferMaleVoice = activeSettings.preferMaleVoice
                )
            }
            return
        }

        continueWithGeminiRequest(
            cleanPrompt = cleanPrompt,
            attachedPath = attachedPath,
            attachedPaths = attachedPaths,
            apiKey = apiKey,
            activeSettings = activeSettings,
            visualSource = VisualInputSource.ATTACHMENT
        )
    }

    private fun continueWithGeminiRequest(
        cleanPrompt: String,
        attachedPath: String?,
        apiKey: String,
        activeSettings: BondhuSettings,
        visualSource: VisualInputSource = VisualInputSource.ATTACHMENT,
        attachedPaths: List<String> = emptyList(),
        autoFillAfterGeneration: Boolean = false
    ) {
        val effectiveAttachedPaths = buildList {
            if (!attachedPath.isNullOrBlank()) add(attachedPath)
            addAll(attachedPaths)
        }.distinct().take(3)

        // 4. Route image creation/editing requests
        if (effectiveAttachedPaths.isNotEmpty() && isImageEditOrCombineRequest(cleanPrompt, effectiveAttachedPaths.size)) {
            sendImageGenerationRequest(cleanPrompt, referenceImagePaths = effectiveAttachedPaths)
            return
        }
        if (effectiveAttachedPaths.isEmpty() && isImageGenerationRequest(cleanPrompt)) {
            sendImageGenerationRequest(cleanPrompt)
            return
        }

        val conversationHistory = uiState.value.turns.filter {
            !it.isStreaming && (it.text.isNotBlank() || !it.imagePath.isNullOrBlank())
        }
        val userTimestamp = System.currentTimeMillis()
        val userTurn = ChatTurn(
            id = UUID.randomUUID().toString(),
            isUser = true,
            text = cleanPrompt,
            createdAt = userTimestamp,
            imagePath = effectiveAttachedPaths.firstOrNull()
        )
        val assistantTurnId = UUID.randomUUID().toString()
        val placeholderTurn = ChatTurn(
            id = assistantTurnId,
            isUser = false,
            text = "",
            isStreaming = true,
            createdAt = userTimestamp + 1L
        )

        _pendingUserTurn.value = userTurn
        _streamingAssistantTurn.value = placeholderTurn
        _aiState.value = AiRequestState.Loading

        activeGenerationJob = viewModelScope.launch {
            try {
                val fullReply = withContext(Dispatchers.IO) {
                    aiRepository.streamReply(
                        apiKey = apiKey,
                        history = conversationHistory,
                        userPrompt = cleanPrompt,
                        tone = activeSettings.assistantTone,
                        attachedImagePath = effectiveAttachedPaths.firstOrNull(),
                        attachedImagePaths = effectiveAttachedPaths,
                        visualSource = visualSource,
                        onChunk = { accumulated ->
                            val visible = stripStreamingActionMarkers(accumulated)
                            _aiState.value = AiRequestState.Streaming(visible)
                            _streamingAssistantTurn.value = ChatTurn(
                                id = assistantTurnId,
                                isUser = false,
                                text = visible,
                                isStreaming = true,
                                createdAt = userTimestamp + 1L
                            )
                        }
                    )
                }

                val parsed = parseAiActionTags(fullReply)
                val effectiveActions = normalizeAiActions(parsed.actions)
                val showImageQuery = effectiveActions.firstOrNull { (tag, arg) ->
                    tag.equals("SHOW_IMAGE", ignoreCase = true) && !arg.isNullOrBlank()
                }?.second?.trim()
                val isBengali = Regex("[\\u0980-\\u09FF]").containsMatchIn(parsed.cleanText.ifBlank { cleanPrompt })
                val actionConfirmations = effectiveActions.mapNotNull { (tag, arg) ->
                    if (tag.equals("SHOW_IMAGE", ignoreCase = true)) {
                        return@mapNotNull null
                    }
                    if (tag.equals("RETURN_TO_BONDHU", ignoreCase = true)) {
                        _isFullChatVisible.value = false
                    }
                    if (tag.equals("TALK_TO_CONTACTS", ignoreCase = true) && !arg.isNullOrBlank()) {
                        val parts = arg.split("|", limit = 2).map { it.trim() }
                        val targetApp = MessagingAppTarget.fromAlias(parts.getOrNull(0)) ?: MessagingAppTarget.WHATSAPP
                        val names = parts.getOrNull(1)
                            .orEmpty()
                            .split(",")
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                        if (names.isNotEmpty()) {
                            val prepared = phoneActionHandler.prepareTalkToContacts(
                                TalkToContactsCommand(app = targetApp, contactNames = names),
                                isBengali = isBengali
                            )
                            applyTalkToContactsConfig(prepared)
                            showActionBanner(
                                type = ActionBannerType.STARTED,
                                title = "${prepared.app.enName} Smart Chat",
                                message = prepared.confirmationMessage
                            )
                            prepared.confirmationMessage
                        } else {
                            null
                        }
                    } else if (tag.equals("AUTO_FILL_FIVERR", ignoreCase = true)) {
                        val sourceText = if (isFiverrContentTurn(parsed.cleanText)) {
                            parsed.cleanText
                        } else {
                            uiState.value.turns.lastOrNull { !it.isUser && isFiverrContentTurn(it.text) }?.text
                                ?: parsed.cleanText
                        }
                        val pack = extractFiverrAutoFillPack(sourceText)
                        val res = phoneActionHandler.startFiverrAutoFill(pack, isBengali = isBengali)
                        showActionBanner(
                            type = if (res.status == ActionExecutionStatus.STARTED) ActionBannerType.STARTED else ActionBannerType.NOT_FOUND,
                            title = res.actionTitle.ifBlank { "Fiverr Auto-Fill" },
                            message = res.confirmationMessage
                        )
                        res.confirmationMessage
                    } else {
                        phoneActionHandler.executeAiActionTag(tag, arg, isBengali)?.also { msg ->
                            val isMissing = msg.contains("পাওয়া যায়নি") || msg.contains("not found", ignoreCase = true)
                            showActionBanner(
                                type = if (isMissing) ActionBannerType.NOT_FOUND else ActionBannerType.STARTED,
                                title = tag.replace('_', ' '),
                                message = msg
                            )
                        }
                    }
                }
                val alreadyTriggeredAutoFill = effectiveActions.any { it.first.equals("AUTO_FILL_FIVERR", ignoreCase = true) }
                val autoFillExtraNotice = if (autoFillAfterGeneration && !alreadyTriggeredAutoFill && parsed.cleanText.isNotBlank()) {
                    val generatedPack = extractFiverrAutoFillPack(parsed.cleanText)
                    FiverrAutoFillSessionStore.update(generatedPack)
                    val res = phoneActionHandler.startFiverrAutoFill(generatedPack, isBengali = isBengali)
                    showActionBanner(
                        type = if (res.status == ActionExecutionStatus.STARTED) ActionBannerType.STARTED else ActionBannerType.NOT_FOUND,
                        title = res.actionTitle.ifBlank { "Fiverr Auto-Fill" },
                        message = res.confirmationMessage
                    )
                    res.confirmationMessage
                } else {
                    if (isFiverrContentTurn(parsed.cleanText) || detectFiverrWorkflowMode(cleanPrompt) != FiverrWorkflowMode.NONE) {
                        FiverrAutoFillSessionStore.update(extractFiverrAutoFillPack(parsed.cleanText))
                    }
                    null
                }
                val finalBody = buildString {
                    append(parsed.cleanText)
                    if (actionConfirmations.isNotEmpty()) {
                        if (isNotEmpty()) append("\n\n")
                        append(actionConfirmations.joinToString("\n"))
                    }
                    if (!autoFillExtraNotice.isNullOrBlank()) {
                        if (isNotEmpty()) append("\n\n")
                        append(autoFillExtraNotice)
                    }
                }.trim()

                if (finalBody.isNotEmpty()) {
                    val finalAssistantTurn = ChatTurn(
                        id = assistantTurnId,
                        isUser = false,
                        text = finalBody,
                        isStreaming = false,
                        createdAt = userTimestamp + 1L
                    )
                    chatRepository.saveTurn(userTurn, createdAt = userTimestamp)
                    chatRepository.saveTurn(finalAssistantTurn, createdAt = userTimestamp + 1L)
                    _pendingUserTurn.value = null
                    _streamingAssistantTurn.value = null
                    _aiState.value = AiRequestState.Success(finalBody)

                    if (!showImageQuery.isNullOrBlank()) {
                        viewModelScope.launch(Dispatchers.IO) {
                            runCatching {
                                aiRepository.resolveKnowledgeOrGeneratedImage(
                                    apiKey = apiKey,
                                    query = showImageQuery,
                                    imageId = assistantTurnId
                                )
                            }.onSuccess { result ->
                                chatRepository.saveTurn(
                                    finalAssistantTurn.copy(imagePath = result.imagePath),
                                    createdAt = userTimestamp + 1L
                                )
                            }.onFailure { imgErr ->
                                Log.w(TAG, "Visual attachment failed for SHOW_IMAGE='$showImageQuery'", imgErr)
                            }
                        }
                    }

                    if (activeSettings.voiceRepliesEnabled) {
                        val detectedFiverrMode = detectFiverrWorkflowMode(cleanPrompt)
                        val spokenText = when {
                            detectedFiverrMode != FiverrWorkflowMode.NONE ->
                                buildFiverrSpokenSummaryBn(detectedFiverrMode)
                            finalBody.contains("```") ->
                                buildFiverrSpokenSummaryBn(FiverrWorkflowMode.NONE)
                            sanitizeForTts(finalBody).isBlank() ->
                                "তোমার জন্য কোডটি লিখে দিয়েছি।"
                            else -> finalBody
                        }
                        _activeSpeakingTurnId.value = assistantTurnId
                        voiceController.speak(
                            text = spokenText,
                            speechRate = activeSettings.speechRate,
                            preferMaleVoice = activeSettings.preferMaleVoice
                        )
                    } else if (activeSettings.alwaysListeningEnabled) {
                        scheduleAutoListenRestart(450L)
                    }
                } else {
                    resetToReadyWithFriendlyMessage(
                        failedPrompt = cleanPrompt,
                        message = "দুঃখিত বন্ধু, এই মুহূর্তে কোনো উত্তর পাওয়া যায়নি। আবার একটু জিজ্ঞেস করো তো!\nSorry, I couldn't get a reply just now. Please try asking again!"
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI generation hit timeout", e)
                resetToReadyWithFriendlyMessage(
                    failedPrompt = cleanPrompt,
                    message = "দুঃখিত বন্ধু, উত্তর আনতে একটু বেশি সময় লাগছে। দয়া করে আবার চেষ্টা করো!\nSorry, that took too long—please try again!"
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Log.e(TAG, "AI generation failed", e)
                resetToReadyWithFriendlyMessage(
                    failedPrompt = cleanPrompt,
                    message = buildFriendlyErrorMessage(e)
                )
            } finally {
                if (_aiState.value is AiRequestState.Loading || _aiState.value is AiRequestState.Streaming) {
                    _aiState.value = AiRequestState.Idle
                }
                _pendingUserTurn.value = null
                _streamingAssistantTurn.value = null
            }
        }
    }

    private fun saveAndSpeakSimpleReply(
        userText: String,
        assistantText: String,
        activeSettings: BondhuSettings,
        restartAfter: Boolean
    ) {
        val now = System.currentTimeMillis()
        val userTurn = ChatTurn(
            id = UUID.randomUUID().toString(),
            isUser = true,
            text = userText,
            createdAt = now
        )
        val assistantTurn = ChatTurn(
            id = UUID.randomUUID().toString(),
            isUser = false,
            text = assistantText,
            createdAt = now + 1L
        )
        viewModelScope.launch {
            chatRepository.saveTurn(userTurn, createdAt = now)
            chatRepository.saveTurn(assistantTurn, createdAt = now + 1L)
        }
        _aiState.value = AiRequestState.Success(assistantText)
        if (activeSettings.voiceRepliesEnabled) {
            _activeSpeakingTurnId.value = assistantTurn.id
            voiceController.speak(
                text = assistantText,
                speechRate = activeSettings.speechRate,
                preferMaleVoice = activeSettings.preferMaleVoice
            )
        } else if (restartAfter && activeSettings.alwaysListeningEnabled) {
            scheduleAutoListenRestart(450L)
        }
    }

    private fun sendImageGenerationRequest(
        cleanPrompt: String,
        referenceImagePaths: List<String> = emptyList()
    ) {
        val activeSettings = uiState.value.settings
        val apiKey = settingsRepository.getGeminiApiKey()
        if (!networkChecker.isConnected()) {
            _aiState.value = AiRequestState.Idle
            _transientNotice.value = OFFLINE_BANNER_MESSAGE
            _lastFailedPrompt.value = cleanPrompt
            if (activeSettings.voiceRepliesEnabled) {
                voiceController.speak(
                    text = OFFLINE_BENGALI_SPEECH,
                    speechRate = activeSettings.speechRate,
                    preferMaleVoice = activeSettings.preferMaleVoice
                )
            }
            return
        }

        val userTimestamp = System.currentTimeMillis()
        val userTurn = ChatTurn(
            id = UUID.randomUUID().toString(),
            isUser = true,
            text = cleanPrompt,
            createdAt = userTimestamp,
            imagePath = referenceImagePaths.firstOrNull()
        )
        val assistantTurnId = UUID.randomUUID().toString()
        val placeholderTurn = ChatTurn(
            id = assistantTurnId,
            isUser = false,
            text = "",
            isStreaming = true,
            createdAt = userTimestamp + 1L
        )

        _isFullChatVisible.value = true
        _pendingUserTurn.value = userTurn
        _transientNotice.value = null
        _lastFailedPrompt.value = null
        lastFailedWasImageRequest = false
        lastFailedReferencePaths = emptyList()
        _isGeneratingImage.value = true
        _aiState.value = AiRequestState.Loading

        activeGenerationJob = viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    aiRepository.generateImage(
                        apiKey = apiKey,
                        prompt = cleanPrompt,
                        imageId = assistantTurnId,
                        referenceImagePaths = referenceImagePaths
                    )
                }
                val finalTurn = ChatTurn(
                    id = assistantTurnId,
                    isUser = false,
                    text = result.caption,
                    isStreaming = false,
                    createdAt = userTimestamp + 1L,
                    imagePath = result.imagePath
                )
                chatRepository.saveTurn(userTurn, createdAt = userTimestamp)
                chatRepository.saveTurn(finalTurn, createdAt = userTimestamp + 1L)
                _pendingUserTurn.value = null
                _streamingAssistantTurn.value = null
                _aiState.value = AiRequestState.Success(result.caption)

                if (activeSettings.voiceRepliesEnabled) {
                    _activeSpeakingTurnId.value = assistantTurnId
                    voiceController.speak(
                        text = result.caption,
                        speechRate = activeSettings.speechRate,
                        preferMaleVoice = activeSettings.preferMaleVoice
                    )
                } else if (activeSettings.alwaysListeningEnabled) {
                    scheduleAutoListenRestart(450L)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Image generation timed out", e)
                resetToReadyWithFriendlyMessage(
                    failedPrompt = cleanPrompt,
                    message = "ফ্রি ইমেজ সার্ভারে একটু বেশি সময় লাগছে। দয়া করে আবার Retry চাপো!\nFree image server took a little longer—please tap Retry!",
                    isImageRequest = true,
                    referenceImagePaths = referenceImagePaths
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Log.e(TAG, "Image generation failed", e)
                resetToReadyWithFriendlyMessage(
                    failedPrompt = cleanPrompt,
                    message = buildImageErrorMessage(e),
                    isImageRequest = true,
                    referenceImagePaths = referenceImagePaths
                )
            } finally {
                _isGeneratingImage.value = false
                if (_aiState.value is AiRequestState.Loading || _aiState.value is AiRequestState.Streaming) {
                    _aiState.value = AiRequestState.Idle
                }
                _pendingUserTurn.value = null
                _streamingAssistantTurn.value = null
            }
        }
    }

    private fun buildImageErrorMessage(e: Throwable): String {
        val raw = e.message.orEmpty().lowercase()
        return when {
            raw.startsWith("gemini_auth_error") ->
                "ছবি তৈরি বা এডিট করার জন্য তোমার Gemini API Key চেক করো।\nPlease verify your Gemini API Key in Settings for image editing/generation."
            raw.startsWith("gemini_quota_error") ->
                "এই মুহূর্তে ফ্রি ইমেজ সার্ভার ব্যস্ত আছে। একটু পরে আবার Retry চাপো।\nFree image server is temporarily busy. Please tap Retry in a moment."
            raw.startsWith("image_edit_failed") ->
                "আপলোড করা ছবি এডিট বা যুক্ত করতে সার্ভার এখন ব্যস্ত আছে। কিছুক্ষণ পর Retry চাপো বা স্পষ্ট নির্দেশনা দাও।\nThe free photo-edit server is busy right now. Please tap Retry in a moment or use a clearer instruction."
            raw.startsWith("image_gen_failed") ->
                when {
                    "network" in raw || "unavailable" in raw || "connect" in raw || "host" in raw || "timeout" in raw || "exceeded" in raw ->
                        "নেটওয়ার্ক বা ফ্রি ইমেজ সার্ভারের ভিড়ের কারণে সময় বেশি লেগেছে। ইন্টারনেট চেক করে Retry চাপো।\nConnection or free image queue took too long. Please check internet and tap Retry."
                    else ->
                        "ফ্রি ইমেজ সার্ভার এখন কিছুটা ব্যস্ত আছে। কয়েক সেকেন্ড পরে আবার Retry চাপো।\nThe free image server is temporarily busy right now. Please tap Retry in a few seconds."
                }
            "401" in raw || "403" in raw || "api key" in raw || "api_key" in raw ->
                "ছবি তৈরির জন্য তোমার Gemini API Key চেক করো।\nPlease verify your Gemini API Key in Settings for image generation."
            "429" in raw || "quota" in raw || "billing" in raw ->
                "ফ্রি ইমেজ সার্ভার এই মুহূর্তে ব্যস্ত আছে, কিছুক্ষণ পর Retry চাপো।\nImage server is busy right now—please tap Retry shortly."
            else -> buildFriendlyErrorMessage(e)
        }
    }

    private fun resetToReadyWithFriendlyMessage(
        failedPrompt: String,
        message: String,
        isImageRequest: Boolean = false,
        referenceImagePaths: List<String> = emptyList()
    ) {
        _pendingUserTurn.value = null
        _streamingAssistantTurn.value = null
        _lastFailedPrompt.value = failedPrompt
        lastFailedWasImageRequest = isImageRequest
        lastFailedReferencePaths = if (isImageRequest) referenceImagePaths else emptyList()
        _transientNotice.value = message
        _aiState.value = AiRequestState.Idle
    }

    private fun buildFriendlyErrorMessage(e: Throwable): String {
        val raw = e.message.orEmpty().lowercase()
        return when {
            "api key" in raw || "api_key" in raw || "401" in raw || "403" in raw || ("400" in raw && "key" in raw) ->
                "তোমার Gemini API Key টি সঠিক নয় বা মেয়াদ শেষ হয়েছে। দয়া করে Settings থেকে সঠিক Key দাও!\nYour Gemini API Key looks invalid. Please update it in Settings."
            "404" in raw || "not_found" in raw || "no longer available" in raw ->
                "দুঃখিত বন্ধু, নির্বাচিত AI মডেলটি এখন পাওয়া যাচ্ছে না। আবার চেষ্টা করো বা Settings-এ API Key চেক করো।\nThe AI model returned a 404 error. Please try again or check your API Key in Settings."
            "429" in raw || "quota" in raw || "resource_exhausted" in raw ->
                "এই মুহূর্তে অনেক বেশি অনুরোধ এসেছে। কয়েক সেকেন্ড পরে আবার চেষ্টা করো!\nRate limit or quota reached. Please wait a few seconds and try again!"
            "network" in raw || "unavailable" in raw || "connect" in raw || "host" in raw ->
                "নেটওয়ার্কে একটু সমস্যা হচ্ছে মনে হয়। ইন্টারনেট চেক করে আবার চেষ্টা করো তো!\nHaving trouble connecting right now. Please check your internet and try again!"
            else ->
                "দুঃখিত বন্ধু, এই মুহূর্তে উত্তর দিতে পারলাম না। একটু পরে আবার চেষ্টা করো!\nSorry, something went wrong on my end. Please try again!"
        }
    }

    fun retryLastPrompt() {
        val prompt = _lastFailedPrompt.value ?: return
        if (lastFailedWasImageRequest) {
            val refs = lastFailedReferencePaths
            sendImageGenerationRequest(prompt, referenceImagePaths = refs)
        } else {
            sendMessage(prompt)
        }
    }

    fun clearConversation() {
        autoRestartListeningJob?.cancel()
        activeGenerationJob?.cancel()
        voiceController.stopListening()
        voiceController.stopSpeaking()
        _pendingUserTurn.value = null
        _streamingAssistantTurn.value = null
        _pendingAttachmentPaths.value = emptyList()
        _liveTranscript.value = ""
        _lastFailedPrompt.value = null
        _transientNotice.value = null
        _aiState.value = AiRequestState.Idle
        viewModelScope.launch {
            chatRepository.clearAll()
        }
    }

    fun setVoiceRepliesEnabled(enabled: Boolean) {
        if (!enabled) {
            voiceController.stopSpeaking()
        }
        viewModelScope.launch {
            settingsRepository.setVoiceRepliesEnabled(enabled)
        }
    }

    fun setSpeechRate(rate: Float) {
        viewModelScope.launch {
            settingsRepository.setSpeechRate(rate)
        }
    }

    fun setOrbPulseSpeed(speed: OrbPulseSpeed) {
        viewModelScope.launch {
            settingsRepository.setOrbPulseSpeed(speed)
        }
    }

    fun setAssistantTone(tone: AssistantTone) {
        viewModelScope.launch {
            settingsRepository.setAssistantTone(tone)
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch {
            settingsRepository.setThemeMode(mode)
        }
    }

    fun setVoiceInputLanguage(language: VoiceInputLanguage) {
        viewModelScope.launch {
            settingsRepository.setVoiceInputLanguage(language)
        }
    }

    fun setFullChatVisible(visible: Boolean) {
        _isFullChatVisible.value = visible
    }

    fun setAvatarPersonaMode(mode: AvatarPersonaMode) {
        autoRestartListeningJob?.cancel()
        voiceController.stopListening()
        voiceController.stopSpeaking()

        viewModelScope.launch {
            settingsRepository.setAvatarPersonaMode(mode)
            if (!uiState.value.settings.voiceRepliesEnabled) {
                settingsRepository.setVoiceRepliesEnabled(true)
            }
        }

        val currentPreferMale = when (mode) {
            AvatarPersonaMode.FEMALE -> false
            AvatarPersonaMode.MALE -> true
            AvatarPersonaMode.ORB -> uiState.value.settings.preferMaleVoice
        }
        val sampleSpeech = when (mode) {
            AvatarPersonaMode.FEMALE -> "মেয়ের কণ্ঠ চালু।"
            AvatarPersonaMode.MALE -> "ছেলের কণ্ঠ চালু।"
            AvatarPersonaMode.ORB -> "অরব মোড চালু।"
        }
        val speechRate = uiState.value.settings.speechRate
        voiceController.speak(
            text = sampleSpeech,
            speechRate = speechRate,
            preferMaleVoice = currentPreferMale
        )
    }

    fun setPreferMaleVoice(preferMale: Boolean) {
        autoRestartListeningJob?.cancel()
        voiceController.stopListening()
        voiceController.stopSpeaking()

        viewModelScope.launch {
            settingsRepository.setPreferMaleVoice(preferMale)
            if (!uiState.value.settings.voiceRepliesEnabled) {
                settingsRepository.setVoiceRepliesEnabled(true)
            }
        }

        val sampleSpeech = if (preferMale) "ছেলের কণ্ঠ চালু।" else "মেয়ের কণ্ঠ চালু।"
        voiceController.speak(
            text = sampleSpeech,
            speechRate = uiState.value.settings.speechRate,
            preferMaleVoice = preferMale
        )
    }

    fun openToolsVault(tabIndex: Int = 0) {
        _activeVaultTab.value = tabIndex.coerceIn(0, 2)
        refreshManagedFiles()
    }

    fun closeToolsVault() {
        _activeVaultTab.value = null
    }

    fun confirmAndLaunchMfsPayment(payment: PendingMfsPayment) {
        viewModelScope.launch {
            if (payment.amount > 0.0) {
                offlineRepository.recordTransaction(
                    type = TransactionTypes.MFS_SEND,
                    provider = payment.provider.displayName,
                    recipient = payment.recipientDisplay,
                    amount = payment.amount,
                    note = payment.phoneNumber.orEmpty()
                )
            }
            val opened = MfsPaymentHelper.copyRecipientAndOpenApp(appContext, payment)
            _pendingMfsPayment.value = null
            _transientNotice.value = if (opened) {
                "${payment.provider.bnName} খোলা হয়েছে${if (!payment.phoneNumber.isNullOrBlank()) " (নম্বর কপি হয়েছে)" else ""}। PIN দিয়ে সম্পন্ন করুন।"
            } else {
                "${payment.provider.bnName} অ্যাপ পাওয়া যায়নি। USSD কোড ${payment.provider.ussdCode} ডায়াল করুন।"
            }
        }
    }

    fun dialMfsUssd(payment: PendingMfsPayment) {
        viewModelScope.launch {
            if (payment.amount > 0.0) {
                offlineRepository.recordTransaction(
                    type = TransactionTypes.MFS_SEND,
                    provider = payment.provider.displayName,
                    recipient = payment.recipientDisplay,
                    amount = payment.amount,
                    note = "USSD ${payment.provider.ussdCode}"
                )
            }
            MfsPaymentHelper.dialUssd(appContext, payment.provider.ussdCode)
            _pendingMfsPayment.value = null
        }
    }

    fun dismissPendingMfsPayment() {
        _pendingMfsPayment.value = null
    }

    fun prepareQuickMfsPayment(provider: MfsProvider, recipient: String, phone: String?, amount: Double) {
        val payment = PendingMfsPayment(
            provider = provider,
            recipientDisplay = recipient.ifBlank { phone ?: provider.bnName },
            phoneNumber = phone?.takeIf { it.isNotBlank() },
            amount = amount
        )
        confirmAndLaunchMfsPayment(payment)
    }

    fun saveOfflineNote(title: String, content: String) {
        viewModelScope.launch {
            offlineRepository.saveNote(title, content)
        }
    }

    fun deleteOfflineNote(id: String) {
        viewModelScope.launch {
            offlineRepository.deleteNote(id)
        }
    }

    fun recordOfflineTransaction(type: String, provider: String, recipient: String, amount: Double, note: String = "") {
        viewModelScope.launch {
            offlineRepository.recordTransaction(type, provider, recipient, amount, note)
        }
    }

    fun deleteOfflineTransaction(id: String) {
        viewModelScope.launch {
            offlineRepository.deleteTransaction(id)
        }
    }

    fun teachOfflineKnowledge(question: String, answer: String) {
        viewModelScope.launch {
            offlineRepository.teachKnowledge(question, answer)
        }
    }

    fun deleteOfflineKnowledge(id: String) {
        viewModelScope.launch {
            offlineRepository.deleteKnowledge(id)
        }
    }

    private fun currentLinkedFolderUri(): Uri? =
        uiState.value.settings.linkedFolderUri?.let { runCatching { Uri.parse(it) }.getOrNull() }

    fun linkPersonalSafFolder(treeUri: Uri) {
        viewModelScope.launch {
            val persisted = withContext(Dispatchers.IO) {
                personalFileManager.persistSafFolderPermission(treeUri)
            }
            if (persisted) {
                settingsRepository.setLinkedFolderUri(treeUri.toString())
                refreshManagedFiles(treeUri)
                _transientNotice.value = "ব্যক্তিগত ফোল্ডার লিঙ্ক হয়েছে! এখন Bondhu ফাইল তৈরি, এডিট ও ডিলিট করতে পারবে।"
            } else {
                _transientNotice.value = "ফোল্ডার পারমিশন সেভ করা যায়নি।"
            }
        }
    }

    fun unlinkPersonalSafFolder() {
        viewModelScope.launch {
            val existing = currentLinkedFolderUri()
            if (existing != null) {
                withContext(Dispatchers.IO) {
                    personalFileManager.releaseSafFolderPermission(existing)
                }
            }
            settingsRepository.setLinkedFolderUri(null)
            _linkedFolderName.value = null
            refreshManagedFiles(null)
        }
    }

    fun refreshManagedFiles(overrideUri: Uri? = currentLinkedFolderUri()) {
        viewModelScope.launch(Dispatchers.IO) {
            _linkedFolderName.value = personalFileManager.getSafFolderDisplayName(overrideUri)
            _managedFiles.value = personalFileManager.listFiles(overrideUri)
        }
    }

    fun createOrUpdateManagedFile(fileName: String, content: String) {
        viewModelScope.launch {
            val uri = currentLinkedFolderUri()
            val saved = withContext(Dispatchers.IO) {
                personalFileManager.createOrUpdateTextFile(uri, fileName, content, preferSaf = true)
            }
            refreshManagedFiles(uri)
            _transientNotice.value = if (saved != null) {
                "${saved.name} সেভ হয়েছে।"
            } else {
                "ফাইল তৈরি করা যায়নি।"
            }
        }
    }

    suspend fun readManagedFileContent(item: ManagedFileItem): String? = withContext(Dispatchers.IO) {
        personalFileManager.readFileText(item)
    }

    fun updateManagedFileContent(item: ManagedFileItem, newContent: String) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                personalFileManager.writeFileText(item, newContent)
            }
            refreshManagedFiles()
            if (!ok) _transientNotice.value = "ফাইল আপডেট করা যায়নি।"
        }
    }

    fun renameManagedFile(item: ManagedFileItem, newName: String) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                personalFileManager.renameFile(item, newName)
            }
            refreshManagedFiles()
            if (!ok) _transientNotice.value = "ফাইলের নাম পরিবর্তন করা যায়নি।"
        }
    }

    fun deleteManagedFile(item: ManagedFileItem) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                personalFileManager.deleteFile(item)
            }
            refreshManagedFiles()
            _transientNotice.value = if (ok) "${item.name} ডিলিট হয়েছে।" else "ফাইল ডিলিট করা যায়নি।"
        }
    }

    fun addPickedGalleryPhotos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val inspected = withContext(Dispatchers.IO) {
                uris.map { personalFileManager.inspectGalleryPhoto(it) }
            }
            val merged = (inspected + _galleryPhotos.value).distinctBy { it.uri.toString() }
            _galleryPhotos.value = merged.take(40)
        }
    }

    fun copyGalleryPhotoToVaultOrFolder(photo: GalleryPhotoItem) {
        viewModelScope.launch {
            val treeUri = currentLinkedFolderUri()
            val copied = withContext(Dispatchers.IO) {
                personalFileManager.copyGalleryPhotoToVaultOrFolder(photo.uri, treeUri)
            }
            refreshManagedFiles(treeUri)
            _transientNotice.value = if (copied != null) {
                "${copied.name} সেভ হয়েছে।"
            } else {
                "ছবি কপি করা যায়নি।"
            }
        }
    }

    fun requestDeleteGalleryPhoto(photo: GalleryPhotoItem) {
        val pendingIntent = personalFileManager.buildGalleryDeleteRequest(listOf(photo.uri))
        if (pendingIntent != null) {
            _galleryDeleteIntentEvent.tryEmit(pendingIntent)
        } else {
            _transientNotice.value = "ডিভাইস গ্যালারি থেকে সরাসরি ডিলিট করতে Android 11 বা তার নতুন ভার্সন প্রয়োজন।"
        }
    }

    fun onGalleryDeleteCompleted(deletedUris: List<Uri>) {
        val deletedSet = deletedUris.map { it.toString() }.toSet()
        _galleryPhotos.value = _galleryPhotos.value.filterNot { it.uri.toString() in deletedSet }
        _transientNotice.value = "গ্যালারি থেকে ছবি ডিলিট হয়েছে।"
    }

    fun toggleTaskDone(taskId: String) {
        viewModelScope.launch {
            settingsRepository.toggleTaskDone(taskId)
        }
    }

    fun addTask(title: String) {
        viewModelScope.launch {
            settingsRepository.addTask(title)
        }
    }

    fun dismissActionBanner() {
        actionBannerDismissJob?.cancel()
        _actionBanner.value = null
    }

    private fun showActionBanner(
        type: ActionBannerType,
        title: String,
        message: String
    ) {
        actionBannerDismissJob?.cancel()
        _actionBanner.value = ActionBannerState(
            type = type,
            title = title,
            message = message
        )
        if (type != ActionBannerType.STARTING) {
            val durationMs = if (type == ActionBannerType.NOT_FOUND) 7_000L else 5_000L
            actionBannerDismissJob = viewModelScope.launch {
                delay(durationMs)
                _actionBanner.value = null
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        autoRestartListeningJob?.cancel()
        actionBannerDismissJob?.cancel()
        voiceController.release()
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    private data class VoiceUiState(
        val isListening: Boolean,
        val isSpeaking: Boolean,
        val audioLevel: Float,
        val activeSpeakingTurnId: String?,
        val cartesiaStatus: CartesiaTtsStatus
    )

    private data class AttachmentAndUiFlags(
        val pendingAttachmentPaths: List<String>,
        val isAccessibilityEnabled: Boolean,
        val isNotificationAccessEnabled: Boolean,
        val isFullChatVisible: Boolean,
        val actionBanner: ActionBannerState?
    )

    private data class VisionUiFlags(
        val isLiveCameraActive: Boolean,
        val liveCameraFacingBack: Boolean,
        val isScreenShareActive: Boolean,
        val latestScreenFramePath: String?
    )

    private data class DialogNoticeState(
        val notice: String?,
        val failedPrompt: String?,
        val showSettings: Boolean,
        val settingsMsg: String?,
        val isGeneratingImage: Boolean
    )

    class Factory(
        private val appContext: Context,
        private val aiRepository: BondhuAiRepository,
        private val chatRepository: ChatRepository,
        private val offlineRepository: OfflineRepository,
        private val offlineBrainEngine: OfflineBrainEngine,
        private val personalFileManager: PersonalFileManager,
        private val settingsRepository: SettingsRepository,
        private val voiceController: VoiceController,
        private val phoneActionHandler: PhoneActionHandler,
        private val networkChecker: NetworkChecker
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(BondhuViewModel::class.java)) {
                return BondhuViewModel(
                    appContext = appContext,
                    aiRepository = aiRepository,
                    chatRepository = chatRepository,
                    offlineRepository = offlineRepository,
                    offlineBrainEngine = offlineBrainEngine,
                    personalFileManager = personalFileManager,
                    settingsRepository = settingsRepository,
                    voiceController = voiceController,
                    phoneActionHandler = phoneActionHandler,
                    networkChecker = networkChecker
                ) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }

    companion object {
        fun appFactory(context: Context): ViewModelProvider.Factory {
            val appCtx = context.applicationContext
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    if (modelClass.isAssignableFrom(BondhuViewModel::class.java)) {
                        val database = com.example.data.local.BondhuDatabase.getInstance(appCtx)
                        val offlineRepository = OfflineRepository(
                            noteDao = database.offlineNoteDao(),
                            transactionDao = database.offlineTransactionDao(),
                            knowledgeDao = database.offlineKnowledgeDao()
                        )
                        val settingsRepository = SettingsRepository(appCtx)
                        val voiceController = VoiceController(
                            context = appCtx,
                            cartesiaApiKeyProvider = { settingsRepository.getCartesiaApiKey() },
                            geminiApiKeyProvider = { settingsRepository.getGeminiApiKey() }
                        )
                        return BondhuViewModel(
                            appContext = appCtx,
                            aiRepository = BondhuAiRepository(appCtx),
                            chatRepository = ChatRepository(database.chatMessageDao()),
                            offlineRepository = offlineRepository,
                            offlineBrainEngine = OfflineBrainEngine(appCtx, offlineRepository),
                            personalFileManager = PersonalFileManager(appCtx),
                            settingsRepository = settingsRepository,
                            voiceController = voiceController,
                            phoneActionHandler = PhoneActionHandler(appCtx),
                            networkChecker = NetworkChecker(appCtx)
                        ) as T
                    }
                    throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
                }
            }
        }
    }
}

enum class QuickActionType {
    WELCOME_GREETING,
    ANALYZE_PHOTO,
    ALWAYS_LISTEN,
    GOOGLE_LOCATION,
    CREATE_IMAGE,
    OPEN_YOUTUBE,
    OPEN_TIKTOK,
    OPEN_FACEBOOK,
    OPEN_INSTAGRAM,
    WRITE_APP_WEB_CODE,
    BUSINESS_ADVICE,
    FIVERR_AUTO_GIG,
    FIVERR_CLIENT_REPLY,
    FIVERR_FREE_APP_CODE,
    FIVERR_DELIVERY_PACK
}
