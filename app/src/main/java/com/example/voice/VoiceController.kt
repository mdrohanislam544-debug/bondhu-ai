package com.example.voice

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

private const val TAG = "VoiceController"
private const val BONDHU_FEMALE_VOICE_PITCH = 1.00f
private const val BONDHU_MALE_NATIVE_PITCH = 0.94f
private const val BONDHU_MALE_SYNTH_PITCH = 0.88f
private const val BONDHU_DEFAULT_SPEECH_RATE = 0.90f
private const val SENTENCE_PAUSE_MS = 120L
private const val MAX_TTS_CHUNK_CHARS = 280
private const val MAX_INLINE_ENGLISH_CHARS_FOR_MERGE = 24
private val BENGALI_CHAR_REGEX = Regex("[\\u0980-\\u09FF]")
private val LATIN_CHAR_REGEX = Regex("[A-Za-z]")

// Strict sanitizers to strip code blocks, URLs, emojis, markdown (*, #, `, ~, -), and noise before TTS
private val FENCED_CODE_BLOCK_REGEX = Regex("```[\\s\\S]*?```")
private val INLINE_CODE_REGEX = Regex("`([^`]+)`")
private val MARKDOWN_LINK_REGEX = Regex("\\[([^\\]]+)]\\([^)]+\\)")
private val URL_REGEX = Regex("https?://\\S+")
private val EMOJI_AND_PICTOGRAPH_REGEX = Regex(
    "[\\p{So}\\p{Cs}\\u2600-\\u27BF\\u2B00-\\u2BFF\\u2300-\\u23FF\\uFE00-\\uFE0F\\u200D\\u20E3]+"
)
private val MARKDOWN_SYMBOLS_REGEX = Regex("[*#_~`>|\\\\\\[\\]{}]+")
private val BULLET_OR_STANDALONE_HYPHEN_REGEX = Regex("(^|\\s)-+(\\s|$)|-{2,}")
private val WHITESPACE_COLLAPSE_REGEX = Regex("[ \\t]+")
private val PUNCTUATED_NEWLINE_REGEX = Regex("([।.!?])\\s*\\n+")
private val MULTI_NEWLINE_REGEX = Regex("\\n+")
private val SENTENCE_SPLIT_REGEX = Regex("(?<=[।.!?])\\s+")

internal enum class TtsLanguage {
    BENGALI,
    ENGLISH
}

internal data class TtsSegment(
    val text: String,
    val language: TtsLanguage,
    val pauseAfterMs: Long = 0L
)

internal fun sanitizeForTts(rawText: String): String {
    if (rawText.isBlank()) return ""
    return rawText
        .let { FENCED_CODE_BLOCK_REGEX.replace(it, " ") }
        .let { MARKDOWN_LINK_REGEX.replace(it, "$1") }
        .let { INLINE_CODE_REGEX.replace(it, "$1") }
        .let { URL_REGEX.replace(it, "") }
        .let { EMOJI_AND_PICTOGRAPH_REGEX.replace(it, "") }
        .let { MARKDOWN_SYMBOLS_REGEX.replace(it, " ") }
        .let { BULLET_OR_STANDALONE_HYPHEN_REGEX.replace(it, " ") }
        .replace("—", ", ")
        .replace("–", ", ")
        .let { PUNCTUATED_NEWLINE_REGEX.replace(it, "$1 ") }
        .let { MULTI_NEWLINE_REGEX.replace(it, ". ") }
        .let { WHITESPACE_COLLAPSE_REGEX.replace(it, " ") }
        .trim()
}

internal fun splitIntoTtsChunks(cleanText: String): List<String> {
    if (cleanText.isBlank()) return emptyList()
    if (cleanText.length <= MAX_TTS_CHUNK_CHARS) return listOf(cleanText)

    val sentences = SENTENCE_SPLIT_REGEX.split(cleanText).map { it.trim() }.filter { it.isNotEmpty() }
    val chunks = mutableListOf<String>()
    val current = StringBuilder()

    for (sentence in sentences) {
        if (sentence.length > MAX_TTS_CHUNK_CHARS) {
            if (current.isNotEmpty()) {
                chunks.add(current.toString().trim())
                current.clear()
            }
            var start = 0
            while (start < sentence.length) {
                val end = (start + MAX_TTS_CHUNK_CHARS).coerceAtMost(sentence.length)
                val sliceEnd = if (end < sentence.length) {
                    val lastSpace = sentence.lastIndexOf(' ', end)
                    if (lastSpace > start + 40) lastSpace else end
                } else {
                    end
                }
                chunks.add(sentence.substring(start, sliceEnd).trim())
                start = sliceEnd
            }
        } else if (current.length + sentence.length + 1 <= MAX_TTS_CHUNK_CHARS) {
            if (current.isNotEmpty()) current.append(' ')
            current.append(sentence)
        } else {
            if (current.isNotEmpty()) chunks.add(current.toString().trim())
            current.clear()
            current.append(sentence)
        }
    }
    if (current.isNotEmpty()) {
        chunks.add(current.toString().trim())
    }
    return chunks.filter { it.isNotBlank() }
}

internal fun splitSentenceByLanguage(
    sentence: String,
    pauseAfterSentenceMs: Long
): List<TtsSegment> {
    val trimmed = sentence.trim()
    if (trimmed.isEmpty()) return emptyList()

    val hasBengali = BENGALI_CHAR_REGEX.containsMatchIn(trimmed)
    val hasEnglish = LATIN_CHAR_REGEX.containsMatchIn(trimmed)

    if (!hasBengali && !hasEnglish) {
        return listOf(TtsSegment(trimmed, TtsLanguage.ENGLISH, pauseAfterSentenceMs))
    }
    if (hasBengali && !hasEnglish) {
        return listOf(TtsSegment(trimmed, TtsLanguage.BENGALI, pauseAfterSentenceMs))
    }
    if (hasEnglish && !hasBengali) {
        return listOf(TtsSegment(trimmed, TtsLanguage.ENGLISH, pauseAfterSentenceMs))
    }

    // Mixed Bengali + English: group contiguous whitespace-separated words by script
    val words = trimmed.split(Regex("\\s+")).filter { it.isNotEmpty() }
    val segments = mutableListOf<TtsSegment>()
    var currentLang: TtsLanguage? = null
    val currentBuffer = StringBuilder()

    for (word in words) {
        val wordLang = when {
            BENGALI_CHAR_REGEX.containsMatchIn(word) -> TtsLanguage.BENGALI
            LATIN_CHAR_REGEX.containsMatchIn(word) -> TtsLanguage.ENGLISH
            else -> currentLang
        }

        if (wordLang == null) {
            if (currentBuffer.isNotEmpty()) currentBuffer.append(' ')
            currentBuffer.append(word)
            continue
        }

        if (currentLang == null || currentLang == wordLang) {
            currentLang = wordLang
            if (currentBuffer.isNotEmpty()) currentBuffer.append(' ')
            currentBuffer.append(word)
        } else {
            segments.add(TtsSegment(currentBuffer.toString().trim(), currentLang, 0L))
            currentBuffer.clear()
            currentLang = wordLang
            currentBuffer.append(word)
        }
    }

    if (currentBuffer.isNotEmpty()) {
        segments.add(
            TtsSegment(
                text = currentBuffer.toString().trim(),
                language = currentLang ?: TtsLanguage.BENGALI,
                pauseAfterMs = 0L
            )
        )
    }

    if (segments.isNotEmpty() && pauseAfterSentenceMs > 0L) {
        val lastIdx = segments.lastIndex
        segments[lastIdx] = segments[lastIdx].copy(pauseAfterMs = pauseAfterSentenceMs)
    }

    return segments
}

internal fun buildTtsSegments(rawText: String): List<TtsSegment> {
    val cleanText = sanitizeForTts(rawText)
    if (cleanText.isEmpty()) return emptyList()

    // Split along sentence boundaries (।, ?, !, .) so each sentence gets a clean pause
    val rawSentences = SENTENCE_SPLIT_REGEX.split(cleanText)
        .map { it.trim() }
        .filter { it.isNotEmpty() }

    val boundedSentences = rawSentences.flatMap { splitIntoTtsChunks(it) }
    val allSegments = mutableListOf<TtsSegment>()

    boundedSentences.forEachIndexed { index, sentence ->
        val pauseAfter = if (index < boundedSentences.lastIndex) SENTENCE_PAUSE_MS else 0L
        allSegments.addAll(splitSentenceByLanguage(sentence, pauseAfter))
    }
    return allSegments
}

/**
 * Coalesces short inline Latin/English brand or app tokens (e.g. "YouTube", "Live Camera")
 * inside Bengali sentences so Android TTS does not thrash or stall swapping voices mid-sentence.
 */
internal fun coalesceSegmentsForSmoothPlayback(
    segments: List<TtsSegment>,
    bengaliVoiceSupported: Boolean,
    englishVoiceSupported: Boolean
): List<TtsSegment> {
    if (segments.isEmpty()) return emptyList()
    if (!bengaliVoiceSupported && englishVoiceSupported) {
        // Bengali TTS pack unavailable on this device: avoid switching to missing Bengali data
        return segments.map { it.copy(language = TtsLanguage.ENGLISH) }
    }
    if (segments.size == 1) return segments

    val merged = mutableListOf<TtsSegment>()
    var i = 0
    while (i < segments.size) {
        val current = segments[i]
        val prev = merged.lastOrNull()
        val next = segments.getOrNull(i + 1)

        if (prev != null &&
            next != null &&
            current.language == TtsLanguage.ENGLISH &&
            current.text.length <= MAX_INLINE_ENGLISH_CHARS_FOR_MERGE &&
            current.text.count { it == ' ' } <= 1 &&
            current.pauseAfterMs == 0L &&
            prev.language == TtsLanguage.BENGALI &&
            prev.pauseAfterMs == 0L &&
            next.language == TtsLanguage.BENGALI
        ) {
            val combinedText = buildString {
                append(prev.text)
                append(' ')
                append(current.text)
                append(' ')
                append(next.text)
            }.trim()
            if (combinedText.length <= MAX_TTS_CHUNK_CHARS) {
                merged[merged.lastIndex] = prev.copy(
                    text = combinedText,
                    pauseAfterMs = next.pauseAfterMs
                )
                i += 2
                continue
            }
        }

        if (prev != null &&
            prev.language == current.language &&
            prev.pauseAfterMs == 0L &&
            prev.text.length + 1 + current.text.length <= MAX_TTS_CHUNK_CHARS
        ) {
            merged[merged.lastIndex] = prev.copy(
                text = "${prev.text} ${current.text}".trim(),
                pauseAfterMs = current.pauseAfterMs
            )
        } else {
            merged.add(current)
        }
        i++
    }
    return merged
}

class VoiceController(
    context: Context,
    cartesiaApiKeyProvider: (() -> String)? = null,
    geminiApiKeyProvider: (() -> String)? = null
) {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val ttsExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "BondhuTtsWorker").apply { isDaemon = true }
    }
    private val ttsDispatcher: CoroutineDispatcher = ttsExecutor.asCoroutineDispatcher()
    private val ttsScope = CoroutineScope(SupervisorJob() + ttsDispatcher)
    private val cartesiaScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cartesiaClient = CartesiaTtsClient(
        apiKeyProvider = cartesiaApiKeyProvider ?: { resolveEffectiveCartesiaApiKey() }
    )
    private val freeNeuralClient = FreeNeuralTtsClient(
        geminiApiKeyProvider = geminiApiKeyProvider ?: { "" }
    )
    private val mediaPlayerLock = Any()
    private val speechGenerationId = AtomicLong(0L)
    private val isReleased = AtomicBoolean(false)

    private var speechRecognizer: SpeechRecognizer? = null
    private var listeningAudioFocusRequest: AudioFocusRequest? = null
    private var playbackAudioFocusRequest: AudioFocusRequest? = null
    private var activeCartesiaJob: Job? = null
    private var playbackWatchdogJob: Job? = null
    @Volatile
    private var mediaPlayer: MediaPlayer? = null
    @Volatile
    private var currentCartesiaAudioFile: File? = null
    @Volatile
    private var isListeningSessionActive = false
    @Volatile
    private var textToSpeech: TextToSpeech? = null
    @Volatile
    private var isTtsReady = false
    @Volatile
    private var isTtsInitializing = false
    @Volatile
    private var isBengaliSupported = false
    @Volatile
    private var isEnglishSupported = false
    @Volatile
    private var bengaliFemaleVoice: Voice? = null
    @Volatile
    private var englishFemaleVoice: Voice? = null
    @Volatile
    private var bengaliMaleVoice: Voice? = null
    @Volatile
    private var englishMaleVoice: Voice? = null
    @Volatile
    private var hasDistinctBengaliMaleVoice = false
    @Volatile
    private var hasDistinctEnglishMaleVoice = false
    @Volatile
    private var activeBatchId: String? = null
    @Volatile
    private var pendingSpeech: Triple<String, Float, Boolean>? = null
    @Volatile
    private var lastVoiceSelectionWasOnline: Boolean = false
    private var engineRecoveryCount = 0

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _audioLevel = MutableStateFlow(0f)
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

    private val _speechBatchCompleted = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
    val speechBatchCompleted: SharedFlow<Unit> = _speechBatchCompleted.asSharedFlow()

    val cartesiaStatus: StateFlow<CartesiaTtsStatus> = cartesiaClient.status

    private val _cartesiaFailureNotice = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val cartesiaFailureNotice: SharedFlow<String> = _cartesiaFailureNotice.asSharedFlow()

    fun refreshCartesiaStatus() {
        cartesiaClient.refreshKeyStatus()
    }

    private var onPartialResultCallback: ((String) -> Unit)? = null
    private var onFinalResultCallback: ((String) -> Unit)? = null
    private var onSpeechErrorCallback: ((Int, String) -> Unit)? = null
    private var onFallbackToSystemDialogCallback: (() -> Unit)? = null

    init {
        initializeTtsEngine()
    }

    private fun initializeTtsEngine() {
        if (isReleased.get() || isTtsInitializing) return
        isTtsInitializing = true
        mainHandler.post {
            if (isReleased.get()) {
                isTtsInitializing = false
                return@post
            }
            runCatching {
                var createdInstance: TextToSpeech? = null
                createdInstance = TextToSpeech(appContext) { status ->
                    isTtsInitializing = false
                    if (isReleased.get()) return@TextToSpeech
                    val engine = createdInstance ?: textToSpeech
                    if (status == TextToSpeech.SUCCESS && engine != null) {
                        ttsScope.launch {
                            configureNaturalVoices(engine)
                            val queued = pendingSpeech
                            pendingSpeech = null
                            if (queued != null && isTtsReady) {
                                speakInternal(queued.first, queued.second, queued.third)
                            } else if (!isTtsReady) {
                                _isSpeaking.value = false
                                abandonPlaybackAudioFocus()
                            }
                        }
                    } else {
                        isTtsReady = false
                        pendingSpeech = null
                        _isSpeaking.value = false
                        abandonPlaybackAudioFocus()
                        Log.w(TAG, "TextToSpeech initialization failed with status=$status")
                    }
                }
                textToSpeech = createdInstance
            }.onFailure { throwable ->
                isTtsInitializing = false
                isTtsReady = false
                pendingSpeech = null
                _isSpeaking.value = false
                Log.e(TAG, "Failed to construct TextToSpeech on main thread", throwable)
            }
        }
    }

    private fun resetAndReinitializeTtsEngine() {
        isTtsReady = false
        val stale = textToSpeech
        textToSpeech = null
        runCatching {
            stale?.stop()
            stale?.shutdown()
        }
        initializeTtsEngine()
    }

    private fun configureNaturalVoices(engine: TextToSpeech) {
        runCatching {
            engine.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )

            val availableVoices = runCatching { engine.voices }.getOrNull().orEmpty()
            val onlineNow = hasActiveInternet()
            lastVoiceSelectionWasOnline = onlineNow

            bengaliFemaleVoice = selectBestVoice(
                availableVoices,
                preferredLanguage = "bn",
                preferredCountries = listOf("BD", "IN"),
                preferFemale = true,
                preferNetworkVoices = onlineNow
            )
            englishFemaleVoice = selectBestVoice(
                availableVoices,
                preferredLanguage = "en",
                preferredCountries = listOf("IN", "US", "GB"),
                preferFemale = true,
                preferNetworkVoices = onlineNow
            )
            bengaliMaleVoice = selectBestVoice(
                availableVoices,
                preferredLanguage = "bn",
                preferredCountries = listOf("BD", "IN"),
                preferFemale = false,
                excludeVoiceName = bengaliFemaleVoice?.name,
                preferNetworkVoices = onlineNow
            )
            englishMaleVoice = selectBestVoice(
                availableVoices,
                preferredLanguage = "en",
                preferredCountries = listOf("IN", "US", "GB"),
                preferFemale = false,
                excludeVoiceName = englishFemaleVoice?.name,
                preferNetworkVoices = onlineNow
            )

            hasDistinctBengaliMaleVoice = bengaliMaleVoice != null &&
                bengaliMaleVoice?.name != bengaliFemaleVoice?.name &&
                isLikelyMaleVoice(bengaliMaleVoice!!)
            hasDistinctEnglishMaleVoice = englishMaleVoice != null &&
                englishMaleVoice?.name != englishFemaleVoice?.name &&
                isLikelyMaleVoice(englishMaleVoice!!)

            isBengaliSupported = bengaliFemaleVoice != null ||
                !isLanguageMissing(engine.isLanguageAvailable(Locale.forLanguageTag("bn-BD"))) ||
                !isLanguageMissing(engine.isLanguageAvailable(Locale.forLanguageTag("bn-IN"))) ||
                !isLanguageMissing(engine.isLanguageAvailable(Locale.forLanguageTag("bn")))

            isEnglishSupported = englishFemaleVoice != null ||
                !isLanguageMissing(engine.isLanguageAvailable(Locale.forLanguageTag("en-IN"))) ||
                !isLanguageMissing(engine.isLanguageAvailable(Locale.US)) ||
                !isLanguageMissing(engine.isLanguageAvailable(Locale.UK))

            val initialApplied = applyLanguageVoice(
                tts = engine,
                language = if (isBengaliSupported) TtsLanguage.BENGALI else TtsLanguage.ENGLISH,
                preferMaleVoice = false
            )
            if (!initialApplied.applied) {
                val defaultFallback = runCatching {
                    val def = engine.defaultVoice
                    if (def != null && def.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) != true) {
                        engine.setVoice(def) == TextToSpeech.SUCCESS
                    } else {
                        !isLanguageMissing(engine.setLanguage(Locale.getDefault()))
                    }
                }.getOrDefault(false)
                isTtsReady = defaultFallback
            } else {
                isTtsReady = true
            }

            engine.setPitch(BONDHU_FEMALE_VOICE_PITCH)
            engine.setSpeechRate(BONDHU_DEFAULT_SPEECH_RATE)
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    val batch = activeBatchId
                    if (batch != null && utteranceId?.startsWith(batch) == true) {
                        _isSpeaking.value = true
                    }
                }

                override fun onDone(utteranceId: String?) {
                    val batch = activeBatchId
                    if (batch != null && utteranceId == "${batch}_last") {
                        playbackWatchdogJob?.cancel()
                        activeBatchId = null
                        _isSpeaking.value = false
                        abandonPlaybackAudioFocus()
                        _speechBatchCompleted.tryEmit(Unit)
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    handleUtteranceFailure(utteranceId)
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    Log.w(TAG, "TTS utterance error code=$errorCode id=$utteranceId")
                    handleUtteranceFailure(utteranceId)
                }

                override fun onStop(utteranceId: String?, interrupted: Boolean) {
                    val batch = activeBatchId
                    if (batch != null && (utteranceId == null || utteranceId.startsWith(batch))) {
                        playbackWatchdogJob?.cancel()
                        activeBatchId = null
                        _isSpeaking.value = false
                        abandonPlaybackAudioFocus()
                    }
                }
            })

            Log.d(
                TAG,
                "TTS ready=$isTtsReady bnSupported=$isBengaliSupported enSupported=$isEnglishSupported " +
                    "bnF=${bengaliFemaleVoice?.name} bnM=${bengaliMaleVoice?.name} " +
                    "enF=${englishFemaleVoice?.name} enM=${englishMaleVoice?.name}"
            )
        }.onFailure { throwable ->
            isTtsReady = false
            Log.e(TAG, "Failed to configure TTS voices", throwable)
        }
    }

    private fun handleUtteranceFailure(utteranceId: String?) {
        val batch = activeBatchId
        if (batch != null && (utteranceId == null || utteranceId.startsWith(batch))) {
            playbackWatchdogJob?.cancel()
            activeBatchId = null
            _isSpeaking.value = false
            abandonPlaybackAudioFocus()
            _speechBatchCompleted.tryEmit(Unit)
        }
    }

    private fun scheduleSpeakingWatchdog(generation: Long, timeoutMs: Long) {
        playbackWatchdogJob?.cancel()
        playbackWatchdogJob = cartesiaScope.launch {
            delay(timeoutMs)
            if (!isReleased.get() && generation == speechGenerationId.get() && _isSpeaking.value) {
                Log.w(TAG, "TTS playback watchdog expired after ${timeoutMs}ms; resetting speaking state")
                activeBatchId = null
                _isSpeaking.value = false
                releaseMediaPlayerOnly()
                abandonPlaybackAudioFocus()
                _speechBatchCompleted.tryEmit(Unit)
            }
        }
    }

    private fun isLanguageMissing(result: Int): Boolean =
        result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED

    private fun isLikelyMaleVoice(voice: Voice): Boolean {
        val combined = "${voice.name.lowercase(Locale.US)} ${
            voice.features?.joinToString(" ")?.lowercase(Locale.US).orEmpty()
        }"
        val maleHints = listOf(
            "gender=male", "male", "man", "guy",
            "bdb", "bdc", "bnc", "bnm", "bne", "tpd", "iom", "rjs", "gbb", "gbd",
            "david", "mark", "daniel", "alex", "rishi", "aaron"
        )
        return maleHints.any { hint ->
            if (hint == "male") Regex("\\bmale\\b").containsMatchIn(combined) else combined.contains(hint)
        }
    }

    private fun hasActiveInternet(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val network = cm.activeNetwork ?: return@runCatching false
                val caps = cm.getNetworkCapabilities(network) ?: return@runCatching false
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            } else {
                @Suppress("DEPRECATION")
                cm.activeNetworkInfo?.isConnected == true
            }
        }.getOrDefault(false)
    }

    private fun selectBestVoice(
        voices: Set<Voice>,
        preferredLanguage: String,
        preferredCountries: List<String>,
        preferFemale: Boolean,
        excludeVoiceName: String? = null,
        preferNetworkVoices: Boolean = hasActiveInternet()
    ): Voice? {
        val installedVoices = voices.filter { voice ->
            voice.locale.language.equals(preferredLanguage, ignoreCase = true) &&
                voice.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) != true
        }
        if (installedVoices.isEmpty()) return null

        val candidates = if (excludeVoiceName != null && installedVoices.size > 1) {
            installedVoices.filter { it.name != excludeVoiceName }.ifEmpty { installedVoices }
        } else {
            installedVoices
        }

        val femaleHints = listOf(
            "female", "gender=female", "woman", "girl",
            "ban", "bna", "bnf", "bnd", "sfg", "tpf", "iog", "sfb", "gba", "gbc", "tpc", "iol",
            "wavenet", "neural", "natural",
            "samantha", "jenny", "aria", "ava", "allison", "victoria", "karen", "zira"
        )
        val maleHints = listOf(
            "male", "gender=male", "man", "guy",
            "bdb", "bdc", "bnc", "bnm", "bne", "tpd", "iom", "rjs", "gbb", "gbd",
            "david", "mark", "daniel", "alex", "rishi", "aaron"
        )

        return candidates.maxByOrNull { voice ->
            val nameLower = voice.name.lowercase(Locale.US)
            val featuresLower = voice.features?.joinToString(" ")?.lowercase(Locale.US).orEmpty()
            val combined = "$nameLower $featuresLower"

            var score = voice.quality * 10
            val countryIndex = preferredCountries.indexOfFirst {
                voice.locale.country.equals(it, ignoreCase = true)
            }
            if (countryIndex == 0) {
                score += 800
            } else if (countryIndex > 0) {
                score += 450
            }

            val isExplicitFemale = femaleHints.any { hint -> combined.contains(hint) }
            val isExplicitMale = maleHints.any { hint ->
                if (hint == "male") {
                    Regex("\\bmale\\b").containsMatchIn(combined)
                } else {
                    combined.contains(hint)
                }
            }

            if (preferFemale) {
                if (isExplicitFemale) score += 2000
                if (isExplicitMale && !isExplicitFemale) score -= 2500
            } else {
                if (isExplicitMale) score += 2000
                if (isExplicitFemale && !isExplicitMale) score -= 2500
            }

            val isNeuralTag = "network" in combined || "wavenet" in combined || "neural" in combined || "natural" in combined
            if (isNeuralTag) {
                score += 600
            }
            if (voice.quality >= Voice.QUALITY_HIGH) {
                score += 300
            }
            if (preferNetworkVoices) {
                if (voice.isNetworkConnectionRequired) {
                    score += if (isNeuralTag || voice.quality >= Voice.QUALITY_HIGH) 1200 else 600
                } else {
                    score += 200
                }
            } else {
                if (!voice.isNetworkConnectionRequired) {
                    score += 1500
                } else {
                    score -= 800
                }
            }
            score
        }
    }

    private data class AppliedVoiceResult(
        val pitch: Float,
        val applied: Boolean
    )

    private fun trySetVoiceOrLocales(
        tts: TextToSpeech,
        preferredVoice: Voice?,
        fallbackLocales: List<Locale>
    ): Boolean {
        if (preferredVoice != null) {
            val voiceStatus = runCatching { tts.setVoice(preferredVoice) }.getOrDefault(TextToSpeech.ERROR)
            if (voiceStatus == TextToSpeech.SUCCESS) {
                return true
            }
        }
        for (locale in fallbackLocales) {
            val langResult = runCatching { tts.setLanguage(locale) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
            if (!isLanguageMissing(langResult)) {
                return true
            }
        }
        return false
    }

    private fun applyLanguageVoice(
        tts: TextToSpeech,
        language: TtsLanguage,
        preferMaleVoice: Boolean
    ): AppliedVoiceResult {
        val bnLocales = listOf(
            Locale.forLanguageTag("bn-BD"),
            Locale.forLanguageTag("bn-IN"),
            Locale.forLanguageTag("bn")
        )
        val enLocales = listOf(
            Locale.forLanguageTag("en-IN"),
            Locale.US,
            Locale.UK,
            Locale.ENGLISH
        )

        return when (language) {
            TtsLanguage.BENGALI -> {
                val bnVoice = if (preferMaleVoice) {
                    bengaliMaleVoice ?: bengaliFemaleVoice
                } else {
                    bengaliFemaleVoice
                }
                val appliedBn = trySetVoiceOrLocales(tts, bnVoice, bnLocales)
                if (appliedBn) {
                    val pitch = when {
                        preferMaleVoice && hasDistinctBengaliMaleVoice -> BONDHU_MALE_NATIVE_PITCH
                        preferMaleVoice -> BONDHU_MALE_SYNTH_PITCH
                        else -> BONDHU_FEMALE_VOICE_PITCH
                    }
                    AppliedVoiceResult(pitch = pitch, applied = true)
                } else {
                    val enVoice = if (preferMaleVoice) {
                        englishMaleVoice ?: englishFemaleVoice
                    } else {
                        englishFemaleVoice
                    }
                    val appliedEn = trySetVoiceOrLocales(tts, enVoice, enLocales)
                    val pitch = when {
                        preferMaleVoice && hasDistinctEnglishMaleVoice -> BONDHU_MALE_NATIVE_PITCH
                        preferMaleVoice -> BONDHU_MALE_SYNTH_PITCH
                        else -> BONDHU_FEMALE_VOICE_PITCH
                    }
                    AppliedVoiceResult(pitch = pitch, applied = appliedEn)
                }
            }
            TtsLanguage.ENGLISH -> {
                val enVoice = if (preferMaleVoice) {
                    englishMaleVoice ?: englishFemaleVoice
                } else {
                    englishFemaleVoice
                }
                val appliedEn = trySetVoiceOrLocales(tts, enVoice, enLocales)
                if (appliedEn) {
                    val pitch = when {
                        preferMaleVoice && hasDistinctEnglishMaleVoice -> BONDHU_MALE_NATIVE_PITCH
                        preferMaleVoice -> BONDHU_MALE_SYNTH_PITCH
                        else -> BONDHU_FEMALE_VOICE_PITCH
                    }
                    AppliedVoiceResult(pitch = pitch, applied = true)
                } else {
                    val bnVoice = if (preferMaleVoice) {
                        bengaliMaleVoice ?: bengaliFemaleVoice
                    } else {
                        bengaliFemaleVoice
                    }
                    val appliedBn = trySetVoiceOrLocales(tts, bnVoice, bnLocales)
                    val pitch = when {
                        preferMaleVoice && hasDistinctBengaliMaleVoice -> BONDHU_MALE_NATIVE_PITCH
                        preferMaleVoice -> BONDHU_MALE_SYNTH_PITCH
                        else -> BONDHU_FEMALE_VOICE_PITCH
                    }
                    AppliedVoiceResult(pitch = pitch, applied = appliedBn)
                }
            }
        }
    }

    fun isSpeechRecognitionAvailable(): Boolean =
        SpeechRecognizer.isRecognitionAvailable(appContext)

    fun createSpeechDialogIntent(languageTag: String? = null): Intent {
        val effectiveLang = languageTag?.takeIf { it.isNotBlank() } ?: "bn-BD"
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, effectiveLang)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, effectiveLang)
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Bondhu AI শুনছে — বাংলা বা ইংরেজিতে বলো")
        }
    }

    private fun requestListeningAudioFocus() {
        abandonPlaybackAudioFocus()
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .build()
                listeningAudioFocusRequest = req
                am.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(
                    null,
                    AudioManager.STREAM_VOICE_CALL,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE
                )
            }
        }
    }

    private fun abandonListeningAudioFocus() {
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                listeningAudioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
                listeningAudioFocusRequest = null
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(null)
            }
        }
    }

    private fun requestPlaybackAudioFocus() {
        abandonListeningAudioFocus()
        val am = audioManager ?: return
        runCatching {
            if (am.mode != AudioManager.MODE_NORMAL) {
                am.mode = AudioManager.MODE_NORMAL
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (playbackAudioFocusRequest == null) {
                    playbackAudioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                .build()
                        )
                        .setAcceptsDelayedFocusGain(true)
                        .build()
                }
                playbackAudioFocusRequest?.let { am.requestAudioFocus(it) }
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(
                    null,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                )
            }
        }
    }

    private fun abandonPlaybackAudioFocus() {
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                playbackAudioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(null)
            }
        }
    }

    private fun nextFallbackLanguageTag(currentTag: String?): String? = when (currentTag) {
        "bn-BD" -> "bn-IN"
        "bn-IN" -> "en-US"
        "en-US" -> null
        else -> null
    }

    private fun selectBestRecognitionCandidate(results: Bundle?): String {
        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
        if (matches.isEmpty()) return ""
        val confidences = results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)
        var bestIdx = 0
        var bestScore = Float.NEGATIVE_INFINITY
        matches.forEachIndexed { idx, candidate ->
            val clean = candidate.trim()
            if (clean.isEmpty()) return@forEachIndexed
            val confidence = confidences?.getOrNull(idx)?.takeIf { it >= 0f } ?: (1f - idx * 0.08f)
            val wordBonus = if (clean.contains(' ')) 0.05f else 0f
            val total = confidence + wordBonus
            if (total > bestScore) {
                bestScore = total
                bestIdx = idx
            }
        }
        return matches.getOrNull(bestIdx)?.trim().orEmpty()
    }

    fun startListening(
        languageTag: String? = null,
        continuousMode: Boolean = false,
        onPartialResult: (String) -> Unit,
        onFinalResult: (String) -> Unit,
        onError: (Int, String) -> Unit,
        onFallbackToSystemDialog: () -> Unit = {}
    ) {
        val effectiveLanguageTag = languageTag?.takeIf { it.isNotBlank() } ?: "bn-BD"
        startListeningInternal(
            languageTag = effectiveLanguageTag,
            allowLanguageFallback = true,
            continuousMode = continuousMode,
            onPartialResult = onPartialResult,
            onFinalResult = onFinalResult,
            onError = onError,
            onFallbackToSystemDialog = onFallbackToSystemDialog
        )
    }

    private fun startListeningInternal(
        languageTag: String?,
        allowLanguageFallback: Boolean,
        continuousMode: Boolean,
        onPartialResult: (String) -> Unit,
        onFinalResult: (String) -> Unit,
        onError: (Int, String) -> Unit,
        onFallbackToSystemDialog: () -> Unit
    ) {
        stopSpeaking()
        mainHandler.post {
            clearSpeechCallbacks()
            isListeningSessionActive = true
            onPartialResultCallback = onPartialResult
            onFinalResultCallback = onFinalResult
            onSpeechErrorCallback = onError
            onFallbackToSystemDialogCallback = onFallbackToSystemDialog

            if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
                isListeningSessionActive = false
                _isListening.value = false
                val fallback = onFallbackToSystemDialogCallback
                clearSpeechCallbacks()
                if (continuousMode) {
                    onError(SpeechRecognizer.ERROR_CLIENT, "Voice recognition is not available on this device.")
                } else {
                    fallback?.invoke()
                }
                return@post
            }

            requestListeningAudioFocus()

            runCatching {
                speechRecognizer?.cancel()
                speechRecognizer?.destroy()
                val recognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        if (isListeningSessionActive) {
                            _isListening.value = true
                        }
                    }

                    override fun onBeginningOfSpeech() {}

                    override fun onRmsChanged(rmsdB: Float) {
                        if (isListeningSessionActive) {
                            val normalized = ((rmsdB + 2f) / 11f).coerceIn(0f, 1f)
                            _audioLevel.value = normalized
                        }
                    }

                    override fun onBufferReceived(buffer: ByteArray?) {}

                    override fun onEndOfSpeech() {
                        _audioLevel.value = 0f
                    }

                    override fun onError(error: Int) {
                        if (!isListeningSessionActive) {
                            return
                        }
                        isListeningSessionActive = false
                        _isListening.value = false
                        _audioLevel.value = 0f
                        abandonListeningAudioFocus()
                        Log.w(TAG, "SpeechRecognizer onError code=$error (lang=$languageTag)")

                        val fallback = onFallbackToSystemDialogCallback
                        val partialCb = onPartialResultCallback
                        val finalCb = onFinalResultCallback
                        val errorCb = onSpeechErrorCallback
                        clearSpeechCallbacks()

                        if ((error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                                error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE) &&
                            allowLanguageFallback &&
                            languageTag != null &&
                            partialCb != null &&
                            finalCb != null &&
                            errorCb != null
                        ) {
                            val nextLang = nextFallbackLanguageTag(languageTag)
                            startListeningInternal(
                                languageTag = nextLang,
                                allowLanguageFallback = nextLang != null,
                                continuousMode = continuousMode,
                                onPartialResult = partialCb,
                                onFinalResult = finalCb,
                                onError = errorCb,
                                onFallbackToSystemDialog = fallback ?: {}
                            )
                            return
                        }

                        if (!continuousMode && (
                                error == SpeechRecognizer.ERROR_CLIENT ||
                                    error == SpeechRecognizer.ERROR_SERVER ||
                                    error == SpeechRecognizer.ERROR_SERVER_DISCONNECTED ||
                                    error == SpeechRecognizer.ERROR_CANNOT_CHECK_SUPPORT
                                )
                        ) {
                            fallback?.invoke()
                            return
                        }

                        val message = when (error) {
                            SpeechRecognizer.ERROR_AUDIO -> "মাইক্রোফোন অডিও সমস্যা হয়েছে। আবার চেষ্টা করুন।"
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "মাইক্রোফোন পারমিশন প্রয়োজন।"
                            SpeechRecognizer.ERROR_NETWORK,
                            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "ভয়েস চিনতে ইন্টারনেট সংযোগ প্রয়োজন।"
                            SpeechRecognizer.ERROR_NO_MATCH -> "স্পষ্টভাবে শোনা যায়নি। আবার বলুন।"
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "কোনো কথা শোনা যায়নি। মাইকে চাপ দিয়ে বলুন।"
                            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "ভয়েস ইঞ্জিন ব্যস্ত আছে। আবার চেষ্টা করুন।"
                            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> "নির্বাচিত ভাষাটি ফোনে সাপোর্ট করছে না।"
                            else -> "ভয়েস রিকগনিশন এই মুহূর্তে পাওয়া যাচ্ছে না। নিচে লিখে পাঠান।"
                        }
                        errorCb?.invoke(error, message)
                    }

                    override fun onResults(results: Bundle?) {
                        if (!isListeningSessionActive) {
                            return
                        }
                        isListeningSessionActive = false
                        _isListening.value = false
                        _audioLevel.value = 0f
                        abandonListeningAudioFocus()

                        val finalCb = onFinalResultCallback
                        val errorCb = onSpeechErrorCallback
                        clearSpeechCallbacks()

                        val transcript = selectBestRecognitionCandidate(results)
                        if (transcript.isNotEmpty()) {
                            finalCb?.invoke(transcript)
                        } else {
                            errorCb?.invoke(SpeechRecognizer.ERROR_NO_MATCH, "স্পষ্টভাবে শোনা যায়নি। আবার বলুন।")
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        if (!isListeningSessionActive) return
                        val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val partial = matches?.firstOrNull()?.trim().orEmpty()
                        if (partial.isNotEmpty()) {
                            onPartialResultCallback?.invoke(partial)
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
                speechRecognizer = recognizer

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(
                        RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                        RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                    )
                    if (!languageTag.isNullOrBlank()) {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
                    }
                    putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
                    putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1500L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2400L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
                }
                _isListening.value = true
                recognizer.startListening(intent)
            }.onFailure { throwable ->
                Log.e(TAG, "Failed to start SpeechRecognizer", throwable)
                isListeningSessionActive = false
                _isListening.value = false
                _audioLevel.value = 0f
                abandonListeningAudioFocus()
                val fallback = onFallbackToSystemDialogCallback
                val errorCb = onSpeechErrorCallback
                clearSpeechCallbacks()
                if (continuousMode) {
                    errorCb?.invoke(SpeechRecognizer.ERROR_CLIENT, "ভয়েস রিকগনিশন চালু করা যায়নি।")
                } else {
                    fallback?.invoke()
                }
            }
        }
    }

    private fun clearSpeechCallbacks() {
        onPartialResultCallback = null
        onFinalResultCallback = null
        onSpeechErrorCallback = null
        onFallbackToSystemDialogCallback = null
    }

    fun stopListening() {
        isListeningSessionActive = false
        _isListening.value = false
        _audioLevel.value = 0f
        abandonListeningAudioFocus()
        clearSpeechCallbacks()
        mainHandler.post {
            runCatching {
                speechRecognizer?.cancel()
                speechRecognizer?.destroy()
                speechRecognizer = null
            }
        }
    }

    fun speak(
        text: String,
        speechRate: Float = BONDHU_DEFAULT_SPEECH_RATE,
        preferMaleVoice: Boolean = false
    ) {
        engineRecoveryCount = 0
        speakInternal(text, speechRate, preferMaleVoice)
    }

    private fun speakInternal(
        text: String,
        speechRate: Float,
        preferMaleVoice: Boolean
    ) {
        if (isReleased.get() || text.isBlank()) return
        val cleanText = sanitizeForTts(text)
        if (cleanText.isEmpty()) {
            activeBatchId = null
            _isSpeaking.value = false
            return
        }

        val generation = speechGenerationId.incrementAndGet()
        activeBatchId = null
        activeCartesiaJob?.cancel()
        playbackWatchdogJob?.cancel()
        releaseMediaPlayerOnly()

        pendingSpeech = null
        _isSpeaking.value = true
        scheduleSpeakingWatchdog(generation, timeoutMs = 40_000L)
        ttsScope.launch {
            runCatching { textToSpeech?.stop() }
        }
        activeCartesiaJob = cartesiaScope.launch {
            val isStillActive = { !isReleased.get() && generation == speechGenerationId.get() }

            // 1. Try Cartesia Sonic if key is configured and has not hit HTTP 402/401/403
            var cartesiaHttpErrorNotice: String? = null
            if (cartesiaClient.isAvailableForSynthesis()) {
                val synthesisResult = cartesiaClient.synthesizeToAudioFile(
                    cacheRootDir = appContext.cacheDir,
                    transcript = cleanText,
                    preferMaleVoice = preferMaleVoice,
                    isStillActive = isStillActive
                )
                if (!isStillActive()) {
                    synthesisResult.file?.delete()
                    return@launch
                }
                val audioFile = synthesisResult.file
                if (audioFile != null) {
                    val started = playCartesiaAudioFile(
                        audioFile = audioFile,
                        speechRate = speechRate,
                        generation = generation
                    )
                    if (started) return@launch
                    audioFile.delete()
                } else if (synthesisResult.httpCode != 402) {
                    cartesiaHttpErrorNotice = synthesisResult.errorNotice
                }
            }

            if (!isStillActive()) return@launch

            // 2. Seamless Free HD Neural Bengali Voice (Edge Nabanita/Pradeep -> Gemini Audio -> Google Natural বাংলা)
            val allowGoogleTranslate = !preferMaleVoice || !hasDistinctBengaliMaleVoice || !isBengaliSupported || !isTtsReady
            val neuralResult = freeNeuralClient.synthesizeToAudioFile(
                cacheRootDir = appContext.cacheDir,
                transcript = cleanText,
                preferMaleVoice = preferMaleVoice,
                speechRate = speechRate,
                isStillActive = isStillActive,
                allowGoogleTranslateFallback = allowGoogleTranslate
            )
            if (!isStillActive()) {
                neuralResult.file?.delete()
                return@launch
            }
            val neuralFile = neuralResult.file
            if (neuralFile != null) {
                val effectiveRate = if (neuralResult.appliesOwnSpeechRate) 1.0f else speechRate
                val started = playCartesiaAudioFile(
                    audioFile = neuralFile,
                    speechRate = effectiveRate,
                    generation = generation
                )
                if (started) {
                    cartesiaClient.markFreeNeuralActive(neuralResult.engineLabel)
                    return@launch
                }
                neuralFile.delete()
            }

            if (!cartesiaHttpErrorNotice.isNullOrBlank()) {
                _cartesiaFailureNotice.tryEmit(cartesiaHttpErrorNotice)
            }

            if (isStillActive()) {
                Log.w(TAG, "Online neural TTS unavailable, falling back to Android TextToSpeech")
                speakWithLocalTts(
                    rawText = cleanText,
                    speechRate = speechRate,
                    preferMaleVoice = preferMaleVoice,
                    generation = generation
                )
            }
        }
    }

    private suspend fun playCartesiaAudioFile(
        audioFile: File,
        speechRate: Float,
        generation: Long
    ): Boolean {
        if (isReleased.get() || generation != speechGenerationId.get()) return false
        val startedDeferred = CompletableDeferred<Boolean>()
        mainHandler.post {
            if (isReleased.get() || generation != speechGenerationId.get()) {
                startedDeferred.complete(false)
                return@post
            }
            runCatching {
                val player = MediaPlayer()
                synchronized(mediaPlayerLock) {
                    if (isReleased.get() || generation != speechGenerationId.get()) {
                        runCatching { player.release() }
                        startedDeferred.complete(false)
                        return@post
                    }
                    releaseMediaPlayerInternal()
                    currentCartesiaAudioFile = audioFile
                    mediaPlayer = player
                }

                requestPlaybackAudioFocus()
                player.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                player.setDataSource(audioFile.absolutePath)
                player.setOnCompletionListener {
                    if (generation == speechGenerationId.get()) {
                        playbackWatchdogJob?.cancel()
                        activeBatchId = null
                        _isSpeaking.value = false
                        abandonPlaybackAudioFocus()
                        _speechBatchCompleted.tryEmit(Unit)
                    }
                    releaseMediaPlayerOnly()
                }
                player.setOnErrorListener { _, what, extra ->
                    Log.w(TAG, "Cartesia MediaPlayer error what=$what extra=$extra")
                    val wasAlreadyStarted = startedDeferred.isCompleted
                    if (!wasAlreadyStarted) {
                        _cartesiaFailureNotice.tryEmit(
                            "Cartesia অডিও প্লেব্যাক এরর (code=$what/$extra) — ফোনের ডিফল্ট ভয়েস চলছে।"
                        )
                        startedDeferred.complete(false)
                    } else if (generation == speechGenerationId.get()) {
                        playbackWatchdogJob?.cancel()
                        activeBatchId = null
                        _isSpeaking.value = false
                        abandonPlaybackAudioFocus()
                        _speechBatchCompleted.tryEmit(Unit)
                    }
                    releaseMediaPlayerOnly()
                    true
                }
                player.setOnPreparedListener { preparedPlayer ->
                    if (isReleased.get() || generation != speechGenerationId.get()) {
                        if (!startedDeferred.isCompleted) {
                            startedDeferred.complete(false)
                        }
                        releaseMediaPlayerOnly()
                        return@setOnPreparedListener
                    }
                    runCatching {
                        val durationMs = runCatching { preparedPlayer.duration.toLong() }.getOrDefault(0L)
                        scheduleSpeakingWatchdog(
                            generation = generation,
                            timeoutMs = (if (durationMs > 0L) durationMs else 24_000L) + 6_000L
                        )
                        _isSpeaking.value = true
                        preparedPlayer.setVolume(1.0f, 1.0f)
                        preparedPlayer.start()
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && abs(speechRate - 1.0f) > 0.14f) {
                            runCatching {
                                val boundedRate = speechRate.coerceIn(0.80f, 1.30f)
                                preparedPlayer.playbackParams = PlaybackParams().setSpeed(boundedRate)
                            }
                        }
                        if (!startedDeferred.isCompleted) {
                            startedDeferred.complete(true)
                        }
                    }.onFailure { startErr ->
                        Log.e(TAG, "Failed starting prepared Cartesia MediaPlayer", startErr)
                        _cartesiaFailureNotice.tryEmit(
                            "অডিও চালু করতে সমস্যা হয়েছে: ${startErr.message ?: "MediaPlayer"}"
                        )
                        if (!startedDeferred.isCompleted) {
                            startedDeferred.complete(false)
                        }
                        releaseMediaPlayerOnly()
                    }
                }
                player.prepareAsync()
            }.onFailure { throwable ->
                Log.e(TAG, "Failed setting up Cartesia MP3 MediaPlayer", throwable)
                _cartesiaFailureNotice.tryEmit(
                    "অডিও সেটআপে সমস্যা হয়েছে: ${throwable.message ?: "MediaPlayer"}"
                )
                if (!startedDeferred.isCompleted) {
                    startedDeferred.complete(false)
                }
                releaseMediaPlayerOnly()
            }
        }
        return withTimeoutOrNull(8_000L) { startedDeferred.await() } ?: false
    }

    private fun releaseMediaPlayerOnly() {
        synchronized(mediaPlayerLock) {
            releaseMediaPlayerInternal()
        }
    }

    private fun releaseMediaPlayerInternal() {
        val player = mediaPlayer
        mediaPlayer = null
        val file = currentCartesiaAudioFile
        currentCartesiaAudioFile = null
        runCatching {
            if (player != null) {
                if (player.isPlaying) {
                    player.stop()
                }
                player.reset()
                player.release()
            }
        }
        runCatching { file?.delete() }
    }

    private fun speakWithLocalTts(
        rawText: String,
        speechRate: Float,
        preferMaleVoice: Boolean,
        generation: Long
    ) {
        if (isReleased.get() || rawText.isBlank()) {
            _isSpeaking.value = false
            return
        }

        if (!isTtsReady) {
            playbackWatchdogJob?.cancel()
            activeBatchId = null
            _isSpeaking.value = false
            pendingSpeech = Triple(rawText, speechRate, preferMaleVoice)
            if (!isTtsInitializing && textToSpeech == null) {
                initializeTtsEngine()
            }
            return
        }

        val rawSegments = buildTtsSegments(rawText)
        if (rawSegments.isEmpty()) {
            playbackWatchdogJob?.cancel()
            activeBatchId = null
            _isSpeaking.value = false
            return
        }

        val playbackSegments = coalesceSegmentsForSmoothPlayback(
            segments = rawSegments,
            bengaliVoiceSupported = isBengaliSupported,
            englishVoiceSupported = isEnglishSupported
        )
        if (playbackSegments.isEmpty()) {
            playbackWatchdogJob?.cancel()
            activeBatchId = null
            _isSpeaking.value = false
            return
        }

        pendingSpeech = null
        _isSpeaking.value = true
        val estimatedTimeoutMs = (playbackSegments.sumOf { it.text.length } * 150L + 10_000L)
            .coerceIn(12_000L, 120_000L)
        scheduleSpeakingWatchdog(generation, timeoutMs = estimatedTimeoutMs)

        ttsScope.launch {
            if (isReleased.get() || generation != speechGenerationId.get()) return@launch
            val tts = textToSpeech
            if (tts == null) {
                playbackWatchdogJob?.cancel()
                pendingSpeech = Triple(rawText, speechRate, preferMaleVoice)
                _isSpeaking.value = false
                initializeTtsEngine()
                return@launch
            }

            var needsEngineRecovery = false
            runCatching {
                val onlineNow = hasActiveInternet()
                if (onlineNow != lastVoiceSelectionWasOnline || bengaliFemaleVoice == null) {
                    configureNaturalVoices(tts)
                }
                requestPlaybackAudioFocus()

                val batchId = UUID.randomUUID().toString()
                activeBatchId = batchId
                val baseRate = speechRate.coerceIn(0.70f, 1.4f)
                val effectiveRate = if (preferMaleVoice) (baseRate * 0.96f).coerceIn(0.70f, 1.35f) else baseRate

                var lastAppliedLanguage: TtsLanguage? = null
                var lastAppliedPitch: Float? = null
                var rateApplied = false

                for ((index, segment) in playbackSegments.withIndex()) {
                    if (isReleased.get() || generation != speechGenerationId.get()) return@launch

                    if (lastAppliedLanguage != segment.language) {
                        val applied = applyLanguageVoice(tts, segment.language, preferMaleVoice)
                        lastAppliedLanguage = segment.language
                        if (lastAppliedPitch != applied.pitch) {
                            tts.setPitch(applied.pitch)
                            lastAppliedPitch = applied.pitch
                        }
                    }
                    if (!rateApplied) {
                        tts.setSpeechRate(effectiveRate)
                        rateApplied = true
                    }

                    val queueMode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
                    val isLast = index == playbackSegments.lastIndex
                    val utteranceId = if (isLast) "${batchId}_last" else "${batchId}_$index"
                    val speechParams = Bundle().apply {
                        putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
                        putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, utteranceId)
                    }

                    val result = tts.speak(segment.text, queueMode, speechParams, utteranceId)
                    if (result == TextToSpeech.ERROR) {
                        needsEngineRecovery = true
                        break
                    } else {
                        engineRecoveryCount = 0
                    }
                    if (!isLast && segment.pauseAfterMs > 0L) {
                        tts.playSilentUtterance(
                            segment.pauseAfterMs,
                            TextToSpeech.QUEUE_ADD,
                            "${batchId}_pause_$index"
                        )
                    }
                }
            }.onFailure { throwable ->
                Log.e(TAG, "TextToSpeech speak() failed", throwable)
                needsEngineRecovery = true
            }

            if (needsEngineRecovery && !isReleased.get() && generation == speechGenerationId.get()) {
                playbackWatchdogJob?.cancel()
                activeBatchId = null
                _isSpeaking.value = false
                abandonPlaybackAudioFocus()
                if (engineRecoveryCount < 1) {
                    engineRecoveryCount++
                    pendingSpeech = Triple(rawText, speechRate, preferMaleVoice)
                    resetAndReinitializeTtsEngine()
                }
            }
        }
    }

    fun stopSpeaking() {
        val generation = speechGenerationId.incrementAndGet()
        activeCartesiaJob?.cancel()
        activeCartesiaJob = null
        playbackWatchdogJob?.cancel()
        playbackWatchdogJob = null
        pendingSpeech = null
        activeBatchId = null
        _isSpeaking.value = false
        releaseMediaPlayerOnly()
        abandonPlaybackAudioFocus()
        if (isReleased.get()) return
        ttsScope.launch {
            if (isReleased.get() || generation != speechGenerationId.get()) return@launch
            runCatching { textToSpeech?.stop() }
        }
    }

    fun release() {
        if (!isReleased.compareAndSet(false, true)) return
        speechGenerationId.incrementAndGet()
        activeCartesiaJob?.cancel()
        activeCartesiaJob = null
        playbackWatchdogJob?.cancel()
        playbackWatchdogJob = null
        cartesiaScope.cancel()
        isListeningSessionActive = false
        _isListening.value = false
        _isSpeaking.value = false
        pendingSpeech = null
        activeBatchId = null
        releaseMediaPlayerOnly()
        clearSpeechCallbacks()
        abandonListeningAudioFocus()
        abandonPlaybackAudioFocus()
        mainHandler.post {
            runCatching {
                speechRecognizer?.cancel()
                speechRecognizer?.destroy()
            }
            speechRecognizer = null
        }
        val engine = textToSpeech
        textToSpeech = null
        ttsScope.launch {
            runCatching {
                engine?.stop()
                engine?.shutdown()
            }
            ttsScope.cancel()
            runCatching { ttsExecutor.shutdown() }
        }
    }
}
