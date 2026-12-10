package com.example.voice

import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.BufferedOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

private const val TAG = "CartesiaTtsClient"
internal const val CARTESIA_TTS_ENDPOINT = "https://api.cartesia.ai/tts/bytes"
internal const val CARTESIA_MODEL_ID = "sonic-3.6"
internal const val CARTESIA_LANGUAGE_BN = "bn"
internal const val CARTESIA_MALE_VOICE_ID = "e48cbe21-51b4-42cd-8f2f-4bc58bf80fb8"
internal const val CARTESIA_FEMALE_VOICE_ID = "5f21130c-c643-4e44-8d24-e0a63f32e4e2"
internal const val PLACEHOLDER_CARTESIA_KEY = "MY_CARTESIA_API_KEY"
internal const val CARTESIA_API_VERSION_CURRENT = "2026-08-14"
internal const val CARTESIA_API_VERSION_LEGACY = "2025-04-16"
private const val MAX_CARTESIA_TRANSCRIPT_CHARS = 1200

internal data class CartesiaModelAttempt(
    val modelId: String,
    val apiVersion: String
)

// Ordered from active production Sonic 3.x models (Bengali supported) down to legacy fallbacks
// in case an older account/workspace pins a legacy model snapshot.
internal val CARTESIA_MODEL_ATTEMPTS = listOf(
    CartesiaModelAttempt(modelId = "sonic-3.6", apiVersion = CARTESIA_API_VERSION_CURRENT),
    CartesiaModelAttempt(modelId = "sonic-3.5", apiVersion = CARTESIA_API_VERSION_CURRENT),
    CartesiaModelAttempt(modelId = "sonic-3-2026-01-12", apiVersion = CARTESIA_API_VERSION_CURRENT),
    CartesiaModelAttempt(modelId = "sonic-3", apiVersion = CARTESIA_API_VERSION_LEGACY),
    CartesiaModelAttempt(modelId = "sonic-multilingual", apiVersion = CARTESIA_API_VERSION_LEGACY)
)

internal fun shouldRetryCartesiaWithNextModel(httpCode: Int): Boolean =
    httpCode in setOf(400, 404, 410, 422)

sealed interface CartesiaTtsStatus {
    data object MissingKey : CartesiaTtsStatus
    data object Ready : CartesiaTtsStatus
    data class Active(val modelId: String) : CartesiaTtsStatus
    data class FreeNeuralActive(val engineName: String) : CartesiaTtsStatus
    data class Error(val httpCode: Int, val message: String) : CartesiaTtsStatus
}

data class CartesiaSynthesisResult(
    val file: File?,
    val modelUsed: String? = null,
    val errorNotice: String? = null,
    val httpCode: Int = -1
)

internal fun selectCartesiaVoiceId(preferMaleVoice: Boolean): String =
    if (preferMaleVoice) CARTESIA_MALE_VOICE_ID else CARTESIA_FEMALE_VOICE_ID

internal fun resolveEffectiveCartesiaApiKey(
    buildConfigKey: String = BuildConfig.CARTESIA_API_KEY
): String {
    val clean = buildConfigKey.trim()
    return if (clean.isNotEmpty() && clean != PLACEHOLDER_CARTESIA_KEY) clean else ""
}

private fun escapeJsonString(value: String): String {
    val sb = StringBuilder(value.length + 16)
    for (ch in value) {
        when (ch) {
            '\\' -> sb.append("\\\\")
            '"' -> sb.append("\\\"")
            '\n' -> sb.append("\\n")
            '\r' -> sb.append("\\r")
            '\t' -> sb.append("\\t")
            '\b' -> sb.append("\\b")
            '\u000C' -> sb.append("\\f")
            else -> {
                if (ch.code < 0x20) {
                    sb.append("\\u%04x".format(ch.code))
                } else {
                    sb.append(ch)
                }
            }
        }
    }
    return sb.toString()
}

internal fun buildCartesiaTtsPayloadJson(
    transcript: String,
    preferMaleVoice: Boolean,
    modelId: String = CARTESIA_MODEL_ID,
    language: String = CARTESIA_LANGUAGE_BN
): String {
    val boundedTranscript = transcript.trim().take(MAX_CARTESIA_TRANSCRIPT_CHARS)
    val voiceId = selectCartesiaVoiceId(preferMaleVoice)
    return buildString {
        append('{')
        append("\"model_id\":\"").append(escapeJsonString(modelId)).append("\",")
        append("\"transcript\":\"").append(escapeJsonString(boundedTranscript)).append("\",")
        append("\"voice\":{\"mode\":\"id\",\"id\":\"").append(escapeJsonString(voiceId)).append("\"},")
        append("\"language\":\"").append(escapeJsonString(language)).append("\",")
        append("\"output_format\":{\"container\":\"mp3\",\"sample_rate\":44100,\"bit_rate\":128000}")
        append('}')
    }
}

class CartesiaTtsClient(
    private val apiKeyProvider: () -> String = { resolveEffectiveCartesiaApiKey() }
) {
    private val _status = MutableStateFlow<CartesiaTtsStatus>(
        if (apiKeyProvider().isNotBlank()) CartesiaTtsStatus.Ready else CartesiaTtsStatus.FreeNeuralActive("Edge Neural বাংলা")
    )
    val status: StateFlow<CartesiaTtsStatus> = _status.asStateFlow()

    @Volatile
    private var exhaustedCreditsApiKey: String? = null

    fun hasConfiguredApiKey(): Boolean = apiKeyProvider().trim().isNotBlank()

    fun isAvailableForSynthesis(): Boolean {
        val current = apiKeyProvider().trim().removeSurrounding("\"").removeSurrounding("'").trim()
        return current.isNotEmpty() && current != exhaustedCreditsApiKey
    }

    fun markFreeNeuralActive(engineName: String) {
        _status.value = CartesiaTtsStatus.FreeNeuralActive(engineName)
    }

    fun refreshKeyStatus() {
        val current = apiKeyProvider().trim().removeSurrounding("\"").removeSurrounding("'").trim()
        if (current.isEmpty()) {
            exhaustedCreditsApiKey = null
            _status.value = CartesiaTtsStatus.FreeNeuralActive("Edge Neural বাংলা")
        } else {
            if (current != exhaustedCreditsApiKey) {
                exhaustedCreditsApiKey = null
            }
            if (exhaustedCreditsApiKey == null &&
                (_status.value is CartesiaTtsStatus.MissingKey || _status.value is CartesiaTtsStatus.Error || _status.value is CartesiaTtsStatus.FreeNeuralActive)
            ) {
                _status.value = CartesiaTtsStatus.Ready
            }
        }
    }

    fun synthesizeToAudioFile(
        cacheRootDir: File,
        transcript: String,
        preferMaleVoice: Boolean,
        isStillActive: () -> Boolean
    ): CartesiaSynthesisResult {
        val apiKey = apiKeyProvider().trim().removeSurrounding("\"").removeSurrounding("'").trim()
        val cleanText = transcript.trim()
        if (apiKey.isEmpty()) {
            _status.value = CartesiaTtsStatus.MissingKey
            return CartesiaSynthesisResult(
                file = null,
                errorNotice = "Cartesia API Key পাওয়া যায়নি। Settings-এ গিয়ে CARTESIA_API_KEY চেক করুন।"
            )
        }
        if (cleanText.isEmpty() || !isStillActive()) {
            return CartesiaSynthesisResult(file = null)
        }

        val ttsCacheDir = File(cacheRootDir, "cartesia_tts").apply { mkdirs() }
        pruneOldCacheFiles(ttsCacheDir)

        var lastHttpCode = -1
        var lastErrorBody = ""

        for (attempt in CARTESIA_MODEL_ATTEMPTS) {
            if (!isStillActive()) {
                return CartesiaSynthesisResult(file = null)
            }
            val result = requestCartesiaAudio(
                apiKey = apiKey,
                payloadJson = buildCartesiaTtsPayloadJson(
                    transcript = cleanText,
                    preferMaleVoice = preferMaleVoice,
                    modelId = attempt.modelId,
                    language = CARTESIA_LANGUAGE_BN
                ),
                apiVersion = attempt.apiVersion,
                ttsCacheDir = ttsCacheDir,
                isStillActive = isStillActive
            )
            if (result.file != null) {
                _status.value = CartesiaTtsStatus.Active(attempt.modelId)
                return CartesiaSynthesisResult(
                    file = result.file,
                    modelUsed = attempt.modelId,
                    httpCode = result.httpCode
                )
            }
            lastHttpCode = result.httpCode
            lastErrorBody = result.errorBody

            // Auth, billing, or rate limit errors apply across all models — stop retrying immediately.
            if (result.httpCode in setOf(401, 402, 403, 429) || !isStillActive()) {
                break
            }
            if (!shouldRetryCartesiaWithNextModel(result.httpCode)) {
                break
            }
            Log.w(
                TAG,
                "Cartesia model ${attempt.modelId} (version ${attempt.apiVersion}) rejected HTTP ${result.httpCode}; trying next model"
            )
        }

        val friendlyNotice = buildFriendlyCartesiaErrorMessage(lastHttpCode, lastErrorBody)
        if (lastHttpCode == 402 || lastHttpCode == 401 || lastHttpCode == 403) {
            exhaustedCreditsApiKey = apiKey
        }
        if (isStillActive()) {
            _status.value = if (lastHttpCode == 402) {
                CartesiaTtsStatus.FreeNeuralActive("Edge Neural বাংলা")
            } else {
                CartesiaTtsStatus.Error(lastHttpCode, friendlyNotice)
            }
        }
        return CartesiaSynthesisResult(
            file = null,
            errorNotice = friendlyNotice,
            httpCode = lastHttpCode
        )
    }

    private fun buildFriendlyCartesiaErrorMessage(httpCode: Int, errorBody: String): String {
        val compactBody = errorBody.replace(Regex("\\s+"), " ").trim().take(120)
        return when (httpCode) {
            401, 403 ->
                "Cartesia API Key সঠিক নয় বা অনুমতি নেই (HTTP $httpCode)। Settings-এ সঠিক Key দিন।"
            402 ->
                "Cartesia অ্যাকাউন্টের ক্রেডিট/ব্যালেন্স শেষ হয়েছে (HTTP 402)। Cartesia বিলিং চেক করুন।"
            429 ->
                "Cartesia ভয়েস সীমা সাময়িকভাবে পূর্ণ (HTTP 429)। কিছুক্ষণ পর আবার চেষ্টা করুন।"
            -1 ->
                "Cartesia সার্ভারে কানেক্ট করা যায়নি (নেটওয়ার্ক বা টাইমআউট)। ইন্টারনেট চেক করুন।"
            else ->
                if (compactBody.isNotEmpty()) {
                    "Cartesia ভয়েস এরর (HTTP $httpCode): $compactBody"
                } else {
                    "Cartesia ভয়েস চালু করা যায়নি (HTTP $httpCode)।"
                }
        }
    }

    private data class RequestAttemptResult(
        val file: File?,
        val httpCode: Int,
        val errorBody: String = ""
    )

    private fun requestCartesiaAudio(
        apiKey: String,
        payloadJson: String,
        apiVersion: String,
        ttsCacheDir: File,
        isStillActive: () -> Boolean
    ): RequestAttemptResult {
        var connection: HttpURLConnection? = null
        var tempFile: File? = null
        return try {
            val payloadBytes = payloadJson.toByteArray(Charsets.UTF_8)
            val url = URL(CARTESIA_TTS_ENDPOINT)
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 12_000
                readTimeout = 24_000
                doOutput = true
                doInput = true
                setFixedLengthStreamingMode(payloadBytes.size)
                setRequestProperty("X-API-Key", apiKey)
                setRequestProperty("Cartesia-Version", apiVersion)
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Accept", "audio/mpeg")
            }

            BufferedOutputStream(connection.outputStream).use { output ->
                output.write(payloadBytes)
                output.flush()
            }

            if (!isStillActive()) {
                return RequestAttemptResult(null, -1)
            }

            val code = connection.responseCode
            if (code !in 200..299) {
                val errBody = runCatching {
                    connection.errorStream?.bufferedReader()?.use { it.readText() }
                }.getOrNull().orEmpty().take(240)
                Log.w(TAG, "Cartesia TTS HTTP $code: $errBody")
                return RequestAttemptResult(null, code, errBody)
            }

            tempFile = File(ttsCacheDir, "cartesia_tts_${System.nanoTime()}.mp3")
            connection.inputStream.use { input ->
                tempFile.outputStream().use { output ->
                    val buffer = ByteArray(8192)
                    while (isStillActive()) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                }
            }

            if (!isStillActive() || !tempFile.exists() || tempFile.length() == 0L) {
                tempFile.delete()
                RequestAttemptResult(null, code)
            } else {
                RequestAttemptResult(tempFile, code)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Cartesia TTS request failed: ${t.message}")
            tempFile?.delete()
            RequestAttemptResult(null, -1, t.message.orEmpty())
        } finally {
            runCatching { connection?.disconnect() }
        }
    }

    private fun pruneOldCacheFiles(dir: File) {
        runCatching {
            val files = dir.listFiles()?.sortedByDescending { it.lastModified() }.orEmpty()
            if (files.size > 6) {
                files.drop(6).forEach { it.delete() }
            }
        }
    }
}
