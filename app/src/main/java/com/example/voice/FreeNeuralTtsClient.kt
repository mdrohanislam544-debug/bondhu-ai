package com.example.voice

import android.util.Base64
import android.util.Log
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToInt

private const val TAG = "FreeNeuralTtsClient"
private const val EDGE_TRUSTED_CLIENT_TOKEN = "6A5AA1D4EAFF4E9FB37E23D68491D6F4"
private const val EDGE_CHROMIUM_FULL_VERSION = "143.0.3650.75"
private const val EDGE_CHROMIUM_ALT_VERSION = "130.0.2849.68"
private const val EDGE_WINDOWS_EPOCH_OFFSET_SECONDS = 11644473600L
private const val EDGE_TTS_BASE_WSS =
    "wss://speech.platform.bing.com/consumer/speech/synthesize/readaloud/edge/v1"
private const val EDGE_USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36 Edg/143.0.0.0"
private const val EDGE_USER_AGENT_ALT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36 Edg/130.0.0.0"
private const val EDGE_ORIGIN = "chrome-extension://jdiccldimpdaibmpdkjnbmckianbfold"
private const val GEMINI_TTS_COOLDOWN_MS = 120_000L

internal const val EDGE_BN_FEMALE_VOICE = "bn-BD-NabanitaNeural"
internal const val EDGE_BN_MALE_VOICE = "bn-BD-PradeepNeural"
internal const val GEMINI_TTS_MODEL = "gemini-2.5-flash-preview-tts"
internal const val GEMINI_FEMALE_VOICE = "Kore"
internal const val GEMINI_MALE_VOICE = "Charon"

internal fun generateEdgeSecMsGec(unixSeconds: Long = System.currentTimeMillis() / 1000L): String {
    val windowsSeconds = unixSeconds + EDGE_WINDOWS_EPOCH_OFFSET_SECONDS
    val roundedSeconds = windowsSeconds - (windowsSeconds % 300L)
    val ticks100Ns = roundedSeconds * 10_000_000L
    val payload = "$ticks100Ns$EDGE_TRUSTED_CLIENT_TOKEN"
    val digest = MessageDigest.getInstance("SHA-256").digest(payload.toByteArray(Charsets.US_ASCII))
    return digest.joinToString("") { "%02X".format(it) }
}

internal fun generateEdgeMuidCookieValue(): String =
    UUID.randomUUID().toString().replace("-", "").uppercase(Locale.US)

internal fun parseHttpDateToEpochSeconds(dateHeader: String?): Long? {
    val raw = dateHeader?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val patterns = listOf(
        "EEE, dd MMM yyyy HH:mm:ss z",
        "EEE, dd-MMM-yyyy HH:mm:ss z",
        "EEE MMM d HH:mm:ss yyyy"
    )
    for (pattern in patterns) {
        val parsed = runCatching {
            SimpleDateFormat(pattern, Locale.US).apply {
                timeZone = TimeZone.getTimeZone("GMT")
                isLenient = true
            }.parse(raw)
        }.getOrNull()
        if (parsed != null) {
            return parsed.time / 1000L
        }
    }
    return null
}

internal fun splitTextForShortTtsUrl(text: String, maxChars: Int = 160): List<String> {
    val clean = text.replace(Regex("\\s+"), " ").trim()
    if (clean.isEmpty()) return emptyList()
    if (clean.length <= maxChars) return listOf(clean)

    val sentences = Regex("(?<=[।.!?])\\s+").split(clean).map { it.trim() }.filter { it.isNotEmpty() }
    val chunks = mutableListOf<String>()
    val current = StringBuilder()

    fun flushCurrent() {
        if (current.isNotEmpty()) {
            chunks.add(current.toString().trim())
            current.clear()
        }
    }

    for (sentence in sentences) {
        if (sentence.length > maxChars) {
            flushCurrent()
            var start = 0
            while (start < sentence.length) {
                val end = (start + maxChars).coerceAtMost(sentence.length)
                val splitAt = if (end < sentence.length) {
                    val lastSpace = sentence.lastIndexOf(' ', end)
                    if (lastSpace > start + 20) lastSpace else end
                } else {
                    end
                }
                val slice = sentence.substring(start, splitAt).trim()
                if (slice.isNotEmpty()) chunks.add(slice)
                start = splitAt
                while (start < sentence.length && sentence[start].isWhitespace()) start++
            }
        } else if (current.length + sentence.length + 1 <= maxChars) {
            if (current.isNotEmpty()) current.append(' ')
            current.append(sentence)
        } else {
            flushCurrent()
            current.append(sentence)
        }
    }
    flushCurrent()
    return chunks.filter { it.isNotBlank() }
}

private fun escapeXml(text: String): String = buildString(text.length + 16) {
    for (ch in text) {
        when (ch) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '"' -> append("&quot;")
            '\'' -> append("&apos;")
            else -> append(ch)
        }
    }
}

internal fun selectEdgeBengaliVoice(preferMaleVoice: Boolean): String =
    if (preferMaleVoice) EDGE_BN_MALE_VOICE else EDGE_BN_FEMALE_VOICE

internal fun formatEdgeProsodyRate(speechRate: Float): String {
    val pct = ((speechRate.coerceIn(0.65f, 1.45f) - 1.0f) * 100f).roundToInt().coerceIn(-35, 45)
    return if (pct >= 0) "+$pct%" else "$pct%"
}

internal fun buildEdgeTtsSsml(
    transcript: String,
    preferMaleVoice: Boolean,
    speechRate: Float = 1.0f
): String {
    val voice = selectEdgeBengaliVoice(preferMaleVoice)
    val rateStr = formatEdgeProsodyRate(speechRate)
    val safeText = escapeXml(transcript.trim().take(1200))
    return "<speak version='1.0' xmlns='http://www.w3.org/2001/10/synthesis' xml:lang='bn-BD'>" +
        "<voice name='$voice'>" +
        "<prosody pitch='+0Hz' rate='$rateStr' volume='+0%'>$safeText</prosody>" +
        "</voice>" +
        "</speak>"
}

private fun escapeJson(value: String): String = buildString(value.length + 16) {
    for (ch in value) {
        when (ch) {
            '\\' -> append("\\\\")
            '"' -> append("\\\"")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> if (ch.code < 0x20) append("\\u%04x".format(ch.code)) else append(ch)
        }
    }
}

internal fun buildGeminiTtsPayloadJson(
    transcript: String,
    preferMaleVoice: Boolean
): String {
    val voiceName = if (preferMaleVoice) GEMINI_MALE_VOICE else GEMINI_FEMALE_VOICE
    val cleanTranscript = transcript.trim().take(1000)
    val prompt = "Read this naturally and warmly in a human conversational voice with clear pronunciation:\n$cleanTranscript"
    return buildString {
        append("{")
        append("\"contents\":[{\"parts\":[{\"text\":\"${escapeJson(prompt)}\"}]}],")
        append("\"generationConfig\":{")
        append("\"responseModalities\":[\"AUDIO\"],")
        append("\"speechConfig\":{\"voiceConfig\":{\"prebuiltVoiceConfig\":{\"voiceName\":\"$voiceName\"}}}")
        append("}")
        append("}")
    }
}

internal fun wrapPcm16MonoToWav(pcmBytes: ByteArray, sampleRate: Int = 24000): ByteArray {
    val channels = 1
    val bitsPerSample = 16
    val byteRate = sampleRate * channels * bitsPerSample / 8
    val blockAlign = channels * bitsPerSample / 8
    val totalDataLen = pcmBytes.size
    val chunkSize = 36 + totalDataLen

    val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
        put("RIFF".toByteArray(Charsets.US_ASCII))
        putInt(chunkSize)
        put("WAVE".toByteArray(Charsets.US_ASCII))
        put("fmt ".toByteArray(Charsets.US_ASCII))
        putInt(16)
        putShort(1.toShort())
        putShort(channels.toShort())
        putInt(sampleRate)
        putInt(byteRate)
        putShort(blockAlign.toShort())
        putShort(bitsPerSample.toShort())
        put("data".toByteArray(Charsets.US_ASCII))
        putInt(totalDataLen)
    }.array()

    return ByteArray(44 + totalDataLen).apply {
        System.arraycopy(header, 0, this, 0, 44)
        System.arraycopy(pcmBytes, 0, this, 44, totalDataLen)
    }
}

data class NeuralTtsResult(
    val file: File?,
    val engineLabel: String = "",
    val appliesOwnSpeechRate: Boolean = false
)

private data class EdgeAttemptOutcome(
    val ok: Boolean,
    val httpCode: Int? = null,
    val serverDateHeader: String? = null
)

class FreeNeuralTtsClient(
    private val geminiApiKeyProvider: () -> String = { "" }
) {
    @Volatile
    private var edgeClockSkewSeconds: Long = 0L

    @Volatile
    private var geminiTtsCooldownUntilMs: Long = 0L

    private val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(7, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .writeTimeout(7, TimeUnit.SECONDS)
            .build()
    }

    fun synthesizeToAudioFile(
        cacheRootDir: File,
        transcript: String,
        preferMaleVoice: Boolean,
        speechRate: Float,
        isStillActive: () -> Boolean,
        allowGoogleTranslateFallback: Boolean = true
    ): NeuralTtsResult {
        val cleanText = transcript.trim()
        if (cleanText.isEmpty() || !isStillActive()) return NeuralTtsResult(null)

        val ttsCacheDir = File(cacheRootDir, "neural_tts").apply { mkdirs() }
        pruneOldCacheFiles(ttsCacheDir)

        // 1. Primary Free Engine: Microsoft Edge ReadAloud Neural Bengali (Nabanita / Pradeep)
        val edgeFile = runCatching {
            synthesizeViaEdgeNeural(
                ttsCacheDir = ttsCacheDir,
                transcript = cleanText,
                preferMaleVoice = preferMaleVoice,
                speechRate = speechRate,
                isStillActive = isStillActive
            )
        }.onFailure {
            Log.w(TAG, "Edge Neural TTS failed: ${it.message}")
        }.getOrNull()

        if (edgeFile != null && edgeFile.exists() && edgeFile.length() > 128L) {
            return NeuralTtsResult(
                file = edgeFile,
                engineLabel = if (preferMaleVoice) "Edge Neural Male" else "Edge Neural Female",
                appliesOwnSpeechRate = true
            )
        }

        if (!isStillActive()) return NeuralTtsResult(null)

        // 2. Secondary Free Engine: Gemini 2.5 Flash Preview TTS (with fast cooldown when quota/retired)
        val geminiKey = geminiApiKeyProvider().trim()
        if (geminiKey.isNotEmpty() && System.currentTimeMillis() >= geminiTtsCooldownUntilMs) {
            val geminiFile = runCatching {
                synthesizeViaGeminiTts(
                    ttsCacheDir = ttsCacheDir,
                    apiKey = geminiKey,
                    transcript = cleanText,
                    preferMaleVoice = preferMaleVoice,
                    isStillActive = isStillActive
                )
            }.onFailure {
                Log.w(TAG, "Gemini Native TTS failed: ${it.message}")
            }.getOrNull()

            if (geminiFile != null && geminiFile.exists() && geminiFile.length() > 128L) {
                return NeuralTtsResult(
                    file = geminiFile,
                    engineLabel = "Gemini Neural Audio",
                    appliesOwnSpeechRate = false
                )
            }
        }

        if (!isStillActive() || !allowGoogleTranslateFallback) return NeuralTtsResult(null)

        // 3. Always-Available Zero-Key Human Bengali Voice: Google Natural Bengali Audio MP3
        val googleFile = runCatching {
            synthesizeViaGoogleTranslateTts(
                ttsCacheDir = ttsCacheDir,
                transcript = cleanText,
                isStillActive = isStillActive
            )
        }.onFailure {
            Log.w(TAG, "Google Natural বাংলা MP3 failed: ${it.message}")
        }.getOrNull()

        if (googleFile != null && googleFile.exists() && googleFile.length() > 128L) {
            return NeuralTtsResult(
                file = googleFile,
                engineLabel = "Google Natural বাংলা",
                appliesOwnSpeechRate = false
            )
        }

        return NeuralTtsResult(null)
    }

    private fun edgeTimestampString(epochMillis: Long): String {
        val formatter = SimpleDateFormat(
            "EEE MMM dd yyyy HH:mm:ss 'GMT+0000 (Coordinated Universal Time)'",
            Locale.US
        ).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return formatter.format(Date(epochMillis))
    }

    private fun synthesizeViaEdgeNeural(
        ttsCacheDir: File,
        transcript: String,
        preferMaleVoice: Boolean,
        speechRate: Float,
        isStillActive: () -> Boolean
    ): File? {
        val (firstFile, firstOutcome) = attemptEdgeWebSocket(
            ttsCacheDir = ttsCacheDir,
            transcript = transcript,
            preferMaleVoice = preferMaleVoice,
            speechRate = speechRate,
            chromiumVersion = EDGE_CHROMIUM_FULL_VERSION,
            userAgent = EDGE_USER_AGENT,
            isStillActive = isStillActive
        )
        if (firstFile != null) return firstFile
        if (!isStillActive()) return null

        val shouldRetryWithClockSync = firstOutcome.httpCode == 403 ||
            firstOutcome.httpCode == 401 ||
            !firstOutcome.serverDateHeader.isNullOrBlank()
        if (!shouldRetryWithClockSync) return null

        val serverEpoch = parseHttpDateToEpochSeconds(firstOutcome.serverDateHeader)
        if (serverEpoch != null) {
            val localEpoch = System.currentTimeMillis() / 1000L
            val newSkew = serverEpoch - localEpoch
            if (abs(newSkew - edgeClockSkewSeconds) > 30L) {
                edgeClockSkewSeconds = newSkew
                Log.d(TAG, "Adjusted Edge clock skew to ${edgeClockSkewSeconds}s from server Date header")
            }
        }

        val (retryFile, _) = attemptEdgeWebSocket(
            ttsCacheDir = ttsCacheDir,
            transcript = transcript,
            preferMaleVoice = preferMaleVoice,
            speechRate = speechRate,
            chromiumVersion = EDGE_CHROMIUM_ALT_VERSION,
            userAgent = EDGE_USER_AGENT_ALT,
            isStillActive = isStillActive
        )
        return retryFile
    }

    private fun attemptEdgeWebSocket(
        ttsCacheDir: File,
        transcript: String,
        preferMaleVoice: Boolean,
        speechRate: Float,
        chromiumVersion: String,
        userAgent: String,
        isStillActive: () -> Boolean
    ): Pair<File?, EdgeAttemptOutcome> {
        val connectionId = UUID.randomUUID().toString().replace("-", "")
        val adjustedUnixSeconds = (System.currentTimeMillis() / 1000L) + edgeClockSkewSeconds
        val secMsGec = generateEdgeSecMsGec(adjustedUnixSeconds)
        val secMsGecVersion = "1-$chromiumVersion"
        val url = "$EDGE_TTS_BASE_WSS?TrustedClientToken=$EDGE_TRUSTED_CLIENT_TOKEN" +
            "&Sec-MS-GEC=$secMsGec" +
            "&Sec-MS-GEC-Version=$secMsGecVersion" +
            "&ConnectionId=$connectionId"

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .header("Origin", EDGE_ORIGIN)
            .header("Cookie", "muid=${generateEdgeMuidCookieValue()};")
            .header("Pragma", "no-cache")
            .header("Cache-Control", "no-cache")
            .header("Accept-Encoding", "gzip, deflate, br")
            .header("Accept-Language", "en-US,en;q=0.9,bn;q=0.8")
            .build()

        val audioStream = ByteArrayOutputStream()
        val outcomeFuture = CompletableFuture<EdgeAttemptOutcome>()
        val requestId = UUID.randomUUID().toString().replace("-", "")
        val timestamp = edgeTimestampString(adjustedUnixSeconds * 1000L)
        val ssml = buildEdgeTtsSsml(
            transcript = transcript,
            preferMaleVoice = preferMaleVoice,
            speechRate = speechRate
        )

        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (!isStillActive()) {
                    webSocket.close(1000, "cancelled")
                    outcomeFuture.complete(EdgeAttemptOutcome(ok = false))
                    return
                }
                val configFrame = "X-Timestamp:$timestamp\r\n" +
                    "Content-Type:application/json; charset=utf-8\r\n" +
                    "Path:speech.config\r\n\r\n" +
                    """{"context":{"synthesis":{"audio":{"metadataoptions":{"sentenceBoundaryEnabled":"false","wordBoundaryEnabled":"false"},"outputFormat":"audio-24khz-48kbitrate-mono-mp3"}}}}"""
                val ssmlFrame = "X-RequestId:$requestId\r\n" +
                    "Content-Type:application/ssml+xml\r\n" +
                    "X-Timestamp:$timestamp\r\n" +
                    "Path:ssml\r\n\r\n" +
                    ssml
                webSocket.send(configFrame)
                webSocket.send(ssmlFrame)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (!isStillActive()) {
                    webSocket.close(1000, "cancelled")
                    outcomeFuture.complete(EdgeAttemptOutcome(ok = false))
                    return
                }
                if (text.contains("Path:turn.end", ignoreCase = true)) {
                    webSocket.close(1000, "complete")
                    outcomeFuture.complete(EdgeAttemptOutcome(ok = true))
                }
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                if (!isStillActive()) {
                    webSocket.close(1000, "cancelled")
                    outcomeFuture.complete(EdgeAttemptOutcome(ok = false))
                    return
                }
                val data = bytes.toByteArray()
                if (data.size < 2) return
                val headerLen = ((data[0].toInt() and 0xFF) shl 8) or (data[1].toInt() and 0xFF)
                if (data.size < 2 + headerLen) return
                val headerText = String(data, 2, headerLen, Charsets.UTF_8)
                if (headerText.contains("Path:audio", ignoreCase = true)) {
                    val audioStart = 2 + headerLen
                    if (data.size > audioStart) {
                        synchronized(audioStream) {
                            audioStream.write(data, audioStart, data.size - audioStart)
                        }
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val code = response?.code
                val serverDate = response?.header("Date")
                Log.w(TAG, "Edge WebSocket failure (code=$code date=$serverDate): ${t.message}")
                if (!outcomeFuture.isDone) {
                    outcomeFuture.complete(
                        EdgeAttemptOutcome(
                            ok = false,
                            httpCode = code,
                            serverDateHeader = serverDate
                        )
                    )
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (!outcomeFuture.isDone) {
                    outcomeFuture.complete(EdgeAttemptOutcome(ok = audioStream.size() > 128))
                }
            }
        }

        val socket = okHttpClient.newWebSocket(request, listener)
        val outcome = runCatching {
            outcomeFuture.get(10, TimeUnit.SECONDS)
        }.getOrDefault(EdgeAttemptOutcome(ok = false))
        runCatching { socket.cancel() }

        if (!outcome.ok || !isStillActive()) return null to outcome
        val bytes = synchronized(audioStream) { audioStream.toByteArray() }
        if (bytes.size <= 128) return null to outcome

        val outFile = File(ttsCacheDir, "edge_tts_${System.nanoTime()}.mp3")
        outFile.writeBytes(bytes)
        return outFile to outcome
    }

    private fun synthesizeViaGeminiTts(
        ttsCacheDir: File,
        apiKey: String,
        transcript: String,
        preferMaleVoice: Boolean,
        isStillActive: () -> Boolean
    ): File? {
        val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$GEMINI_TTS_MODEL:generateContent"
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 6_000
            readTimeout = 12_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("x-goog-api-key", apiKey)
        }
        return try {
            val payload = buildGeminiTtsPayloadJson(transcript = transcript, preferMaleVoice = preferMaleVoice)
            conn.outputStream.bufferedWriter(Charsets.UTF_8).use { it.write(payload) }
            if (!isStillActive()) return null

            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() }
                .orEmpty()
            if (code !in 200..299) {
                Log.w(TAG, "Gemini TTS HTTP $code: ${body.take(180)}")
                if (code == 404 || code == 429 || code == 401 || code == 403) {
                    geminiTtsCooldownUntilMs = System.currentTimeMillis() + GEMINI_TTS_COOLDOWN_MS
                }
                return null
            }

            val parts = JSONObject(body)
                .optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?: return null

            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                val inlineData = part.optJSONObject("inlineData") ?: part.optJSONObject("inline_data") ?: continue
                val b64 = inlineData.optString("data").orEmpty()
                if (b64.isBlank()) continue
                val mime = inlineData.optString("mimeType").orEmpty().lowercase(Locale.US)
                val decoded = Base64.decode(b64, Base64.DEFAULT)
                if (decoded.isEmpty()) continue

                val isRawPcm = "pcm" in mime || "l16" in mime || (!("wav" in mime) && !("mpeg" in mime) && !("mp3" in mime) && !("ogg" in mime))
                val outExt = when {
                    isRawPcm || "wav" in mime -> "wav"
                    "mp3" in mime || "mpeg" in mime -> "mp3"
                    else -> "wav"
                }
                val finalBytes = if (isRawPcm) {
                    val parsedRate = Regex("rate=(\\d+)").find(mime)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 24000
                    wrapPcm16MonoToWav(decoded, sampleRate = parsedRate)
                } else {
                    decoded
                }
                if (finalBytes.size <= 128) continue
                val outFile = File(ttsCacheDir, "gemini_tts_${System.nanoTime()}.$outExt")
                outFile.writeBytes(finalBytes)
                return outFile
            }
            null
        } finally {
            conn.disconnect()
        }
    }

    private fun synthesizeViaGoogleTranslateTts(
        ttsCacheDir: File,
        transcript: String,
        isStillActive: () -> Boolean
    ): File? {
        val chunks = splitTextForShortTtsUrl(transcript, maxChars = 160).take(12)
        if (chunks.isEmpty()) return null

        val combinedMp3 = ByteArrayOutputStream()
        for (chunk in chunks) {
            if (!isStillActive()) return null
            val hasBengali = Regex("[\\u0980-\\u09FF]").containsMatchIn(chunk)
            val lang = if (hasBengali) "bn" else "en"
            val encodedQ = URLEncoder.encode(chunk, "UTF-8")
            val endpoint = "https://translate.google.com/translate_tts?ie=UTF-8&tl=$lang&client=tw-ob&q=$encodedQ"

            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5_000
                readTimeout = 7_500
                instanceFollowRedirects = true
                setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36"
                )
                setRequestProperty("Accept", "audio/mpeg, audio/*;q=0.9")
                setRequestProperty("Referer", "https://translate.google.com/")
            }
            val chunkBytes = try {
                val code = conn.responseCode
                val contentType = conn.contentType.orEmpty().lowercase(Locale.US)
                if (code !in 200..299 || "html" in contentType || "text/" in contentType) {
                    Log.w(TAG, "Google Translate TTS HTTP $code ($contentType)")
                    null
                } else {
                    conn.inputStream.use { it.readBytes() }.takeIf { it.size > 128 }
                }
            } finally {
                conn.disconnect()
            }

            if (chunkBytes == null) {
                return null
            }
            combinedMp3.write(chunkBytes)
        }

        val finalBytes = combinedMp3.toByteArray()
        if (finalBytes.size <= 128 || !isStillActive()) return null
        val outFile = File(ttsCacheDir, "google_tts_${System.nanoTime()}.mp3")
        outFile.writeBytes(finalBytes)
        return outFile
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
