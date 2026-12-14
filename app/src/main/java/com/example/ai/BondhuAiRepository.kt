package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.util.Base64
import android.util.Log
import com.example.data.AssistantTone
import com.example.vision.VisualInputSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.coroutineContext

private const val TAG = "BondhuAiRepository"
private const val STRICT_TOTAL_TIMEOUT_MS = 65_000L
private const val MULTIMODAL_TOTAL_TIMEOUT_MS = 45_000L
private const val IMAGE_GEN_TIMEOUT_MS = 115_000L
private const val MAX_OUTPUT_TOKENS = 8192
private const val MAX_HISTORY_TURNS = 10
private const val MAX_ATTACHMENT_DIMENSION = 1280
private const val RATE_LIMIT_COOLDOWN_MS = 90_000L
private const val NOT_FOUND_COOLDOWN_MS = 600_000L
private const val MODEL_DISCOVERY_TTL_MS = 30 * 60_000L

private const val AI_HORDE_ASYNC_URL = "https://aihorde.net/api/v2/generate/async"
private const val AI_HORDE_CHECK_URL = "https://aihorde.net/api/v2/generate/check/"
private const val AI_HORDE_STATUS_URL = "https://aihorde.net/api/v2/generate/status/"
private const val AI_HORDE_TEXT_ASYNC_URL = "https://aihorde.net/api/v2/generate/text/async"
private const val AI_HORDE_TEXT_STATUS_URL = "https://aihorde.net/api/v2/generate/text/status/"
private const val POLLINATIONS_TEXT_OPENAI_URL = "https://text.pollinations.ai/openai"
private const val MLVOCA_GENERATE_URL = "https://mlvoca.com/api/generate"
private const val AI_HORDE_ANONYMOUS_KEY = "0000000000"
private const val AI_HORDE_CLIENT_AGENT = "BondhuAI:2.3:android"
private const val AI_HORDE_NEGATIVE_PROMPT =
    "blurry, low quality, deformed, distorted face, extra limbs, ugly, watermark, signature, text"

internal val GEMINI_TEXT_MODEL_CANDIDATES = listOf(
    "gemini-2.5-flash",
    "gemini-2.5-flash-lite"
)

internal val GEMMA_TEXT_MODEL_CANDIDATES = listOf(
    "gemma-4-31b-it",
    "gemma-4-26b-a4b-it",
    "gemma-3-27b-it",
    "gemma-3-12b-it"
)

private val TEXT_MODEL_CANDIDATES = GEMINI_TEXT_MODEL_CANDIDATES + GEMMA_TEXT_MODEL_CANDIDATES

private val IMAGE_MODEL_CANDIDATES = listOf(
    "gemini-2.5-flash-image",
    "gemini-3.1-flash-image-preview",
    "gemini-3-pro-image-preview"
)

private val IMAGEN_PREDICT_CANDIDATES = listOf(
    "imagen-3.0-generate-002",
    "imagen-4.0-fast-generate-001"
)

private val CODING_EXCLUSION_REGEX = Regex(
    "\\b(html|css|javascript|js|react|kotlin|python|code|website|webpage|app|img|tag|src|snippet)\\b|" +
        "(কোড|ওয়েবসাইট|ওয়েবসাইট|অ্যাপ|প্রোগ্রাম|ট্যাগ)",
    RegexOption.IGNORE_CASE
)

private val IMAGE_REQUEST_REGEX = Regex(
    "\\b(generate|create|make|draw|paint|sketch|design|render|imagine)\\s+(?:me\\s+)?(?:an?\\s+)?(?:image|picture|photo|art|artwork|illustration|logo|poster|wallpaper|drawing|portrait|scene)\\b|" +
        "\\b(?:show|give)\\s+me\\s+(?:an?\\s+)?(?:image|picture|photo)\\b|" +
        "\\b(?:draw|paint|sketch)\\s+(?:me\\s+)?(?:a|an)\\s+.+|" +
        "\\b(?:image|picture|illustration|logo|wallpaper)\\s+(?:of|for)\\b|" +
        "(ছবি|পিকচার|ইমেজ|ছবিটা|ফটো|আর্ট|লোগো|পোস্টার|ওয়ালপেপার|ওয়ালপেপার|দৃশ্য).{0,36}(তৈরি|বানাও|বানিয়ে|বানিয়ে|বানান|বানায়ে|বানাই|আঁকো|এঁকে|আঁকুন|দাও|দেন|দিন|চাই|করো|করেন|করুন|দেখাও|দেখান|পাঠাও|পাঠান|জেনারেট)|" +
        "(তৈরি|বানাও|বানিয়ে|বানিয়ে|বানান|বানায়ে|বানাই|আঁকো|এঁকে|আঁকুন|দেখাও|দেখান|জেনারেট).{0,36}(ছবি|পিকচার|ইমেজ|ফটো|লোগো|পোস্টার|ওয়ালপেপার|ওয়ালপেপার|দৃশ্য)|" +
        "\\b(?:chobi|chhobi|picture|pic|photo)\\b.{0,28}\\b(?:toiri|banao|banaw|baniye|banan|koro|koren|dao|daw|den|dekhao|dekhaw|anko|generate|chai)\\b|" +
        "\\b(?:toiri|banao|banaw|baniye|banan|dekhao|dekhaw|anko|generate)\\b.{0,28}\\b(?:chobi|chhobi|picture|pic|photo)\\b",
    RegexOption.IGNORE_CASE
)

private val IMAGE_EDIT_ACTION_REGEX = Regex(
    "\\b(edit|combine|merge|blend|join|swap|replace|remove|add\\s+.+\\s+(?:to|into|in)|add\\s+(?:a|another|someone)|put\\s+.+\\s+(?:with|next\\s+to|together|in)|change\\s+(?:the\\s+)?background|side\\s+by\\s+side|with\\s+me|next\\s+to|beside|standing\\s+with|eksathe|jukto|mishiye|boshiye)\\b|" +
        "(যুক্ত|যোগ|একসাথে|পাশে|মিশিয়ে|মিশিয়ে|মিশাও|বসিয়ে|বসিয়ে|বসাও|রাখো|এডিট|বদলে|পাল্টে|পরিবর্তন|ব্যাকগ্রাউন্ড|চেঞ্জ|পোশাক|চশমা|টুপি|মানুষ|কাউকে|আরেকজন)",
    RegexOption.IGNORE_CASE
)

private val ADD_COMPANION_REGEX = Regex(
    "\\b(add\\s+(?:a\\s+|another\\s+)?(?:person|friend|girl|boy|man|woman|someone|companion|pet|cat|dog|car)|with\\s+(?:a\\s+|my\\s+)?(?:friend|person|girl|boy|someone)|next\\s+to|beside|standing\\s+with|eksathe|pashe|arekk?jon|kauke)\\b|" +
        "(কাউকে|আরেকজন|একজন|অন্য\\s*কাউকে|আরও\\s*একজন|সাথে|বন্ধু|মেয়ে|মেয়ে|ছেলে|মানুষ|পাশে).{0,26}(যুক্ত|যোগ|বসাও|বসিয়ে|বসিয়ে|দাও|দাঁড়|দাড়|একসাথে)",
    RegexOption.IGNORE_CASE
)

internal fun isImageGenerationRequest(rawPrompt: String): Boolean {
    val trimmed = rawPrompt.trim()
    if (trimmed.isEmpty()) return false
    if (CODING_EXCLUSION_REGEX.containsMatchIn(trimmed)) return false
    return IMAGE_REQUEST_REGEX.containsMatchIn(trimmed)
}

internal fun isImageEditOrCombineRequest(rawPrompt: String, attachedCount: Int): Boolean {
    if (attachedCount <= 0) return false
    val trimmed = rawPrompt.trim()
    if (trimmed.isEmpty()) return false
    if (CODING_EXCLUSION_REGEX.containsMatchIn(trimmed)) return false
    if (IMAGE_EDIT_ACTION_REGEX.containsMatchIn(trimmed)) return true
    return attachedCount >= 2 && IMAGE_REQUEST_REGEX.containsMatchIn(trimmed)
}

internal fun shouldStopGeminiImageLoop(errorMessage: String?): Boolean {
    val lower = errorMessage.orEmpty().lowercase()
    return "429" in lower ||
        "quota" in lower ||
        "billing" in lower ||
        "resource_exhausted" in lower ||
        "401" in lower ||
        "403" in lower ||
        "api_key" in lower ||
        "api key" in lower
}

internal fun shouldShiftSubjectForCompanion(rawPrompt: String): Boolean =
    ADD_COMPANION_REGEX.containsMatchIn(rawPrompt)

private fun escapeJsonText(value: String): String = buildString(value.length + 16) {
    for (ch in value) {
        when (ch) {
            '\\' -> append("\\\\")
            '"' -> append("\\\"")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> if (ch.code < 0x20) {
                append("\\u%04x".format(ch.code))
            } else {
                append(ch)
            }
        }
    }
}

internal fun buildAiHordeGeneratePayloadJson(
    prompt: String,
    sourceImageBase64: String? = null,
    denoisingStrength: Double = 0.50,
    width: Int = 512,
    height: Int = 512,
    steps: Int = 22
): String {
    val cleanPrompt = prompt.trim().ifBlank { "A detailed realistic photograph" }
    val fullPrompt = if ("###" in cleanPrompt) {
        cleanPrompt
    } else {
        "$cleanPrompt ### $AI_HORDE_NEGATIVE_PROMPT"
    }
    val safeWidth = ((width.coerceIn(256, 768) + 31) / 64 * 64).coerceAtLeast(256)
    val safeHeight = ((height.coerceIn(256, 768) + 31) / 64 * 64).coerceAtLeast(256)
    val safeSteps = steps.coerceIn(12, 40)
    val cleanSource = sourceImageBase64
        ?.trim()
        ?.replace(Regex("^data:image/[a-zA-Z0-9.+-]+;base64,", RegexOption.IGNORE_CASE), "")
        ?.takeIf { it.isNotEmpty() }

    return buildString {
        append("{")
        append("\"prompt\":\"${escapeJsonText(fullPrompt)}\",")
        append("\"nsfw\":false,")
        append("\"censor_nsfw\":false,")
        append("\"r2\":true,")
        append("\"shared\":false,")
        if (cleanSource != null) {
            append("\"source_image\":\"${escapeJsonText(cleanSource)}\",")
            append("\"source_processing\":\"img2img\",")
        }
        append("\"params\":{")
        append("\"sampler_name\":\"k_euler_a\",")
        append("\"cfg_scale\":7.5,")
        append("\"width\":$safeWidth,")
        append("\"height\":$safeHeight,")
        append("\"steps\":$safeSteps,")
        append("\"karras\":true,")
        if (cleanSource != null) {
            append("\"denoising_strength\":${"%.2f".format(java.util.Locale.US, denoisingStrength.coerceIn(0.20, 0.85))},")
        }
        append("\"n\":1")
        append("}")
        append("}")
    }
}

internal fun buildMultimodalPromptForGemini(
    userPrompt: String,
    hasVisualFrame: Boolean,
    visualSource: VisualInputSource
): String {
    if (!hasVisualFrame) return userPrompt
    val sourceDirective = when (visualSource) {
        VisualInputSource.LIVE_CAMERA ->
            "[LIVE CAMERA VISION ACTIVE — This attached image is a live frame from the user's device camera. Look directly at the scene/objects/text in this frame and answer accurately in warm, natural Bangla or Banglish (matching the user's style; English only if requested in English). NEVER say you cannot see through a camera or have no eyes.]"
        VisualInputSource.SHARE_SCREEN ->
            "[LIVE SCREEN SHARE VISION ACTIVE — This attached image is a live capture of the user's device screen. Read the UI, text, error, or content on screen carefully and help directly in warm, natural Bangla or Banglish (matching the user's style). NEVER say you cannot see the user's screen.]"
        VisualInputSource.ATTACHMENT ->
            "[VISUAL IMAGE ATTACHED — Inspect this attached image carefully and respond in natural Bangla, Banglish, or English matching the user's prompt. Never claim you cannot see images.]"
    }
    return "$sourceDirective\n\nUser prompt: $userPrompt"
}

internal fun isGemmaModel(modelName: String): Boolean =
    modelName.trim().startsWith("gemma-", ignoreCase = true)

private fun combinedThrowableText(error: Throwable?): String {
    if (error == null) return ""
    return buildString {
        var cur: Throwable? = error
        var depth = 0
        while (cur != null && depth < 4) {
            append(cur::class.simpleName.orEmpty()).append(' ')
            append(cur.message.orEmpty()).append(' ')
            cur = cur.cause
            depth++
        }
    }.lowercase()
}

internal fun isChatAuthFailure(error: Throwable?): Boolean {
    val msg = combinedThrowableText(error)
    if (msg.isBlank()) return false
    return "401" in msg ||
        "403" in msg ||
        "api_key" in msg ||
        "api key" in msg ||
        "permission_denied" in msg ||
        "unauthenticated" in msg
}

internal fun isRateLimitOrQuotaError(error: Throwable?): Boolean {
    val msg = combinedThrowableText(error)
    return "429" in msg ||
        "quota" in msg ||
        "resource_exhausted" in msg ||
        "rate limit" in msg ||
        "rate_limit" in msg ||
        "too many requests" in msg
}

internal fun shouldRetryChatWithNextModel(error: Throwable?): Boolean {
    if (error == null || isChatAuthFailure(error)) return false
    val msg = combinedThrowableText(error)
    return isRateLimitOrQuotaError(error) ||
        "404" in msg ||
        "not found" in msg ||
        "not_found" in msg ||
        "no longer available" in msg ||
        "400" in msg ||
        "developer instruction" in msg ||
        "system_instruction" in msg ||
        "500" in msg ||
        "502" in msg ||
        "503" in msg ||
        "504" in msg ||
        "overloaded" in msg ||
        "unavailable" in msg ||
        "serialization" in msg ||
        "missingfield" in msg ||
        "responsestopped" in msg ||
        "serverexception" in msg ||
        "timeout" in msg
}

internal fun normalizeAlternatingHistory(
    history: List<ChatTurn>,
    maxTurns: Int = MAX_HISTORY_TURNS
): List<ChatTurn> {
    val valid = history
        .filter { (it.text.isNotBlank() || !it.imagePath.isNullOrBlank()) && !it.isStreaming }
        .takeLast(maxTurns * 2)

    val merged = mutableListOf<ChatTurn>()
    for (turn in valid) {
        val text = turn.text.trim().ifBlank { "[Photo attached]" }.take(700)
        val normalizedTurn = turn.copy(text = text)
        val prev = merged.lastOrNull()
        if (prev == null) {
            if (normalizedTurn.isUser) {
                merged.add(normalizedTurn)
            }
        } else if (prev.isUser == normalizedTurn.isUser) {
            merged[merged.lastIndex] = prev.copy(
                text = "${prev.text}\n${normalizedTurn.text}".take(900)
            )
        } else {
            merged.add(normalizedTurn)
        }
    }
    if (merged.lastOrNull()?.isUser == true) {
        merged.removeAt(merged.lastIndex)
    }
    return merged.takeLast(maxTurns)
}

internal fun buildCompactPersonaPromptForGemma(
    tone: AssistantTone,
    history: List<ChatTurn>,
    userPrompt: String,
    overrideSystemDirective: String? = null
): String {
    val systemBlock = if (!overrideSystemDirective.isNullOrBlank()) {
        overrideSystemDirective
    } else {
        val toneGuide = when (tone) {
            AssistantTone.CONCISE -> "Reply concisely in 1-2 crisp, refined sentences (unless writing code or detailed guide). Keep it minimal and uncluttered."
            AssistantTone.FRIENDLY -> "Reply warmly, politely, and conversationally in 2-3 clear, structured sentences."
            AssistantTone.CREATIVE -> "Give sharp, practical, inspiring advice cleanly structured without fluff."
        }
        "You are 'Bondhu AI', a premium, sophisticated, proactive yet humble personal assistant created by Rohan. " +
            "Respond naturally in the user's preferred language (polished Bengali/বাংলা, natural Banglish, or clear English). " +
            "Acknowledge that Rohan created you (আমাকে রোহান তৈরি করেছে) whenever asked about your origin. " +
            "You have Android Accessibility Service (BondhuAccessibilityService) to navigate apps (Fiverr, Chrome, WhatsApp, YouTube), click buttons, scroll, manage settings, and auto-type text. " +
            "NEVER say you lack permission or ability to type or click on the phone screen; use [[ACTION:SHOW_IMAGE:...]] for visual representation and [[ACTION:OPEN_APP:...]], [[ACTION:SEARCH_YOUTUBE:...]], [[ACTION:AUTO_FILL_FIVERR]], [[ACTION:TYPE_AND_SEND:...]], or [[ACTION:CLICK_TEXT:...]] for phone automation. " +
            "$toneGuide Avoid emojis or markdown clutter in casual speech."
    }
    val historyBlock = history
        .takeLast(6)
        .joinToString("\n") { turn ->
            val speaker = if (turn.isUser) "User" else "Bondhu"
            "$speaker: ${turn.text.trim().take(280)}"
        }
    return buildString {
        append(systemBlock)
        append("\n\n")
        if (historyBlock.isNotBlank()) {
            append("Recent chat:\n")
            append(historyBlock)
            append("\n\n")
        }
        append("User: ")
        append(userPrompt.trim())
    }
}

internal fun buildAiHordeTextPayloadJson(
    prompt: String,
    tone: AssistantTone,
    history: List<ChatTurn>,
    maxLength: Int = 220,
    systemDirectiveOverride: String? = null
): String {
    val systemBlock = if (!systemDirectiveOverride.isNullOrBlank()) {
        systemDirectiveOverride.take(1400)
    } else {
        val styleGuide = when (tone) {
            AssistantTone.CONCISE -> "Keep replies crisp, polite, and concise (1-3 sentences unless code is requested)."
            AssistantTone.FRIENDLY -> "Keep replies warm, refined, helpful, and natural (2-3 clear sentences)."
            AssistantTone.CREATIVE -> "Give practical, thoughtful, and sharp guidance cleanly structured."
        }
        "You are 'Bondhu AI', a premium, proactive yet humble personal assistant created by Rohan. " +
            "Reply naturally in the user's exact language (polished Bengali/বাংলা, Banglish, or clear English). " +
            "Acknowledge that Rohan created you whenever asked about your origin. " +
            "You CAN navigate apps, click, and auto-type on screen via BondhuAccessibilityService (use [[ACTION:SHOW_IMAGE:...]], [[ACTION:OPEN_APP:...]], [[ACTION:SEARCH_YOUTUBE:...]], or [[ACTION:AUTO_FILL_FIVERR]] when needed). " +
            "$styleGuide Keep responses clean and free of unnecessary emojis."
    }

    val recent = history.filter { it.text.isNotBlank() && !it.isStreaming }.takeLast(3)
    val fullPrompt = buildString {
        append("<|begin_of_text|><|start_header_id|>system<|end_header_id|>\n\n")
        append(systemBlock)
        append("<|eot_id|>")
        for (turn in recent) {
            val role = if (turn.isUser) "user" else "assistant"
            append("<|start_header_id|>$role<|end_header_id|>\n\n")
            append(turn.text.trim().take(180))
            append("<|eot_id|>")
        }
        append("<|start_header_id|>user<|end_header_id|>\n\n")
        append(prompt.trim().take(650))
        append("<|eot_id|><|start_header_id|>assistant<|end_header_id|>\n\n")
    }

    val safeMaxLength = maxLength.coerceIn(80, 400)
    return buildString {
        append("{")
        append("\"prompt\":\"${escapeJsonText(fullPrompt)}\",")
        append("\"params\":{")
        append("\"max_length\":$safeMaxLength,")
        append("\"max_context_length\":1024,")
        append("\"temperature\":0.65,")
        append("\"top_p\":0.9,")
        append("\"rep_pen\":1.08,")
        append("\"stop_sequence\":[\"<|eot_id|>\",\"</s>\",\"<|im_end|>\",\"\\nUser:\"]")
        append("},")
        append("\"trusted_workers\":false,")
        append("\"slow_workers\":true")
        append("}")
    }
}

internal fun cleanAiHordeGeneratedText(rawText: String): String {
    var result = rawText.replace(Regex("<think>[\\s\\S]*?</think>", RegexOption.IGNORE_CASE), "").trim()
    val stopMarkers = listOf("<|eot_id|>", "<|im_end|>", "</s>", "<|end_of_text|>", "<|start_header_id|>")
    for (marker in stopMarkers) {
        val idx = result.indexOf(marker)
        if (idx >= 0) {
            result = result.substring(0, idx).trim()
        }
    }
    return result.trim()
}

internal fun parseDiscoveredChatModels(listModelsJson: String): List<String> {
    val pairs = runCatching {
        val modelsArr = JSONObject(listModelsJson).optJSONArray("models") ?: return emptyList()
        buildList {
            for (i in 0 until modelsArr.length()) {
                val obj = modelsArr.optJSONObject(i) ?: continue
                val rawName = obj.optString("name").trim()
                val methods = obj.optJSONArray("supportedGenerationMethods")
                var supportsGenerate = false
                if (methods != null) {
                    for (m in 0 until methods.length()) {
                        if (methods.optString(m) == "generateContent") {
                            supportsGenerate = true
                            break
                        }
                    }
                }
                add(rawName to supportsGenerate)
            }
        }
    }.getOrElse {
        // Pure-Kotlin fallback for JVM unit tests where android.jar org.json is stubbed
        val entryRegex = Regex("\\{[^{}]*?\"name\"\\s*:\\s*\"([^\"]+)\"[^{}]*?\\}")
        val methodsRegex = Regex("\"supportedGenerationMethods\"\\s*:\\s*\\[([^\\]]*)]")
        entryRegex.findAll(listModelsJson).map { match ->
            val rawName = match.groupValues[1].trim()
            val methodsBlock = methodsRegex.find(match.value)?.groupValues?.getOrNull(1).orEmpty()
            val supportsGenerate = "\"generateContent\"" in methodsBlock
            rawName to supportsGenerate
        }.toList()
    }

    val excludedSubstrings = listOf(
        "tts", "image", "imagen", "veo", "audio", "embedding", "aqa",
        "robotics", "computer-use", "live", "customtools", "bisociate", "nano"
    )
    val scored = mutableListOf<Pair<String, Int>>()

    for ((rawName, supportsGenerate) in pairs) {
        if (!supportsGenerate) continue
        val id = rawName.removePrefix("models/").trim()
        if (id.isEmpty()) continue
        val lower = id.lowercase()
        if (!lower.startsWith("gemini-") && !lower.startsWith("gemma-")) continue
        if (excludedSubstrings.any { it in lower }) continue

        var score = 0
        if (lower.startsWith("gemini-")) {
            score += 5000
            if ("flash-lite" in lower) score += 900
            else if ("flash" in lower) score += 750
            else if ("pro" in lower) score += 400
            if ("-latest" in lower) score -= 40
            if ("exp" in lower || "preview" in lower) score -= 120
            val versionBonus = when {
                lower.contains("4.") || lower.contains("-4-") -> 240
                lower.contains("3.") || lower.contains("-3-") -> 210
                lower.contains("2.5") -> 180
                lower.contains("2.0") -> 120
                else -> 60
            }
            score += versionBonus
        } else {
            // Hosted open Gemma family (separate free-tier quota pool!)
            score += 3000
            if ("gemma-4" in lower) score += 500
            else if ("gemma-3" in lower) score += 350
            val sizeBonus = when {
                "31b" in lower -> 260
                "27b" in lower -> 240
                "26b" in lower -> 220
                "12b" in lower -> 180
                "9b" in lower -> 140
                "4b" in lower -> 100
                else -> 50
            }
            score += sizeBonus
            if ("-it" in lower) score += 80
        }
        scored.add(id to score)
    }

    return scored
        .sortedByDescending { it.second }
        .map { it.first }
        .distinct()
}

data class ChatTurn(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val isStreaming: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val imagePath: String? = null
)

data class GeneratedImageResult(
    val caption: String,
    val imagePath: String
)

class BondhuAiRepository(private val appContext: Context? = null) {

    private val modelCooldownUntilMs = ConcurrentHashMap<String, Long>()
    @Volatile
    private var lastSeenApiKeyHash: Int = 0
    @Volatile
    private var discoveredChatModelsCache: List<String> = emptyList()
    @Volatile
    private var discoveredCacheAtMs: Long = 0L

    private fun ensureKeyCooldownFresh(apiKey: String) {
        val hash = apiKey.trim().hashCode()
        if (hash != lastSeenApiKeyHash) {
            modelCooldownUntilMs.clear()
            discoveredChatModelsCache = emptyList()
            discoveredCacheAtMs = 0L
            lastSeenApiKeyHash = hash
        }
    }

    private fun isModelCoolingDown(modelName: String): Boolean {
        val until = modelCooldownUntilMs[modelName] ?: return false
        if (System.currentTimeMillis() >= until) {
            modelCooldownUntilMs.remove(modelName)
            return false
        }
        return true
    }

    private fun markModelCooldown(modelName: String, error: Throwable) {
        val msg = combinedThrowableText(error)
        val duration = when {
            "404" in msg || "not found" in msg || "not_found" in msg || "no longer available" in msg -> {
                discoveredCacheAtMs = 0L
                NOT_FOUND_COOLDOWN_MS
            }
            isRateLimitOrQuotaError(error) -> RATE_LIMIT_COOLDOWN_MS
            else -> 20_000L
        }
        modelCooldownUntilMs[modelName] = System.currentTimeMillis() + duration
    }

    private fun resolveChatModelCandidates(apiKey: String): List<String> {
        val now = System.currentTimeMillis()
        if (apiKey.isNotBlank() && (discoveredChatModelsCache.isEmpty() || now - discoveredCacheAtMs > MODEL_DISCOVERY_TTL_MS)) {
            val freshDiscovered = runCatching { fetchLiveModelsFromApi(apiKey) }.getOrNull().orEmpty()
            if (freshDiscovered.isNotEmpty()) {
                discoveredChatModelsCache = freshDiscovered
                discoveredCacheAtMs = now
            }
        }
        val pool = if (discoveredChatModelsCache.isNotEmpty()) {
            (discoveredChatModelsCache + GEMINI_TEXT_MODEL_CANDIDATES + GEMMA_TEXT_MODEL_CANDIDATES).distinct()
        } else {
            TEXT_MODEL_CANDIDATES
        }
        val available = pool.filterNot { isModelCoolingDown(it) }
        return if (available.isNotEmpty()) {
            available.take(6)
        } else {
            pool.filter { isGemmaModel(it) }.ifEmpty { GEMMA_TEXT_MODEL_CANDIDATES }.take(4)
        }
    }

    private fun fetchLiveModelsFromApi(apiKey: String): List<String> {
        val conn = (URL("https://generativelanguage.googleapis.com/v1beta/models?pageSize=100").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 4_500
            readTimeout = 5_500
            setRequestProperty("Accept", "application/json")
            setRequestProperty("x-goog-api-key", apiKey)
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) return emptyList()
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            parseDiscoveredChatModels(body)
        } finally {
            conn.disconnect()
        }
    }

    suspend fun saveAttachmentFromUri(uri: Uri): String? = withContext(Dispatchers.IO) {
        val context = appContext ?: return@withContext null
        runCatching {
            val rawBitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            } ?: return@withContext null

            val scaledBitmap = scaleBitmapToMaxDimension(rawBitmap, MAX_ATTACHMENT_DIMENSION)
            if (scaledBitmap !== rawBitmap) {
                rawBitmap.recycle()
            }

            val dir = File(context.filesDir, "bondhu_attachments").apply { mkdirs() }
            val outFile = File(dir, "${UUID.randomUUID()}.jpg")
            outFile.outputStream().use { out ->
                scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
            }
            scaledBitmap.recycle()
            outFile.absolutePath
        }.onFailure { throwable ->
            Log.w(TAG, "Failed to copy attachment image", throwable)
        }.getOrNull()
    }

    suspend fun saveAttachmentsFromUris(uris: List<Uri>, maxCount: Int = 3): List<String> =
        uris.take(maxCount).mapNotNull { saveAttachmentFromUri(it) }

    private fun scaleBitmapToMaxDimension(source: Bitmap, maxDim: Int): Bitmap {
        val width = source.width
        val height = source.height
        if (width <= maxDim && height <= maxDim) return source
        val ratio = maxDim.toFloat() / maxOf(width, height).toFloat()
        val targetW = (width * ratio).toInt().coerceAtLeast(1)
        val targetH = (height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, targetW, targetH, true)
    }

    private fun decodeScaledBitmap(imagePath: String): Bitmap? {
        val file = File(imagePath)
        if (!file.exists() || !file.isFile) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
        var sampleSize = 1
        while (maxSide / sampleSize > MAX_ATTACHMENT_DIMENSION * 2) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
        val scaled = scaleBitmapToMaxDimension(decoded, MAX_ATTACHMENT_DIMENSION)
        if (scaled !== decoded) {
            decoded.recycle()
        }
        return scaled
    }

    private fun encodeReferenceImageBase64(imagePath: String): String? {
        val bitmap = decodeScaledBitmap(imagePath) ?: return null
        return try {
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        } finally {
            bitmap.recycle()
        }
    }

    private fun encodeBitmapJpegBase64(bitmap: Bitmap): String {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    private fun buildGeminiRestContentsPayload(
        history: List<ChatTurn>,
        promptText: String,
        bitmaps: List<Bitmap>,
        systemDirective: String?,
        maxOutputTokens: Int
    ): String {
        val contentsArray = JSONArray()
        for (turn in history) {
            contentsArray.put(
                JSONObject().apply {
                    put("role", if (turn.isUser) "user" else "model")
                    put("parts", JSONArray().put(JSONObject().put("text", turn.text)))
                }
            )
        }
        val userParts = JSONArray()
        for (bmp in bitmaps) {
            userParts.put(
                JSONObject().put(
                    "inlineData",
                    JSONObject().apply {
                        put("mimeType", "image/jpeg")
                        put("data", encodeBitmapJpegBase64(bmp))
                    }
                )
            )
        }
        userParts.put(JSONObject().put("text", promptText))
        contentsArray.put(
            JSONObject().apply {
                put("role", "user")
                put("parts", userParts)
            }
        )

        return JSONObject().apply {
            if (!systemDirective.isNullOrBlank()) {
                put(
                    "systemInstruction",
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", systemDirective))
                    )
                )
            }
            put("contents", contentsArray)
            put(
                "generationConfig",
                JSONObject().apply {
                    put("maxOutputTokens", maxOutputTokens)
                }
            )
        }.toString()
    }

    private fun extractNonThoughtTextFromCandidateJson(jsonObj: JSONObject): String {
        val parts = jsonObj
            .optJSONArray("candidates")
            ?.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts")
            ?: return ""
        return buildString {
            for (i in 0 until parts.length()) {
                val p = parts.optJSONObject(i) ?: continue
                if (p.optBoolean("thought", false)) continue
                val txt = p.optString("text").orEmpty()
                if (txt.isNotEmpty()) append(txt)
            }
        }
    }

    private fun generateTextViaRestContent(
        apiKey: String,
        modelName: String,
        promptText: String,
        bitmaps: List<Bitmap> = emptyList(),
        history: List<ChatTurn> = emptyList(),
        systemDirective: String? = null,
        maxOutputTokens: Int = MAX_OUTPUT_TOKENS
    ): String {
        val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$modelName:generateContent"
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 6_000
            readTimeout = 22_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("x-goog-api-key", apiKey)
        }

        val payload = buildGeminiRestContentsPayload(
            history = history,
            promptText = promptText,
            bitmaps = bitmaps,
            systemDirective = systemDirective,
            maxOutputTokens = maxOutputTokens
        )

        return try {
            conn.outputStream.bufferedWriter(Charsets.UTF_8).use { it.write(payload) }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() }
                .orEmpty()
            if (code !in 200..299) {
                val apiErr = runCatching {
                    JSONObject(body).optJSONObject("error")?.optString("message").orEmpty()
                }.getOrDefault("")
                throw IllegalStateException("HTTP $code ($modelName): ${apiErr.ifBlank { body.take(220) }}")
            }

            extractNonThoughtTextFromCandidateJson(JSONObject(body)).trim().ifEmpty {
                throw IllegalStateException("Empty candidates from $modelName")
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun streamGeminiViaRestSse(
        apiKey: String,
        modelName: String,
        history: List<ChatTurn>,
        promptText: String,
        bitmaps: List<Bitmap>,
        systemDirective: String,
        onChunk: (String) -> Unit
    ): String {
        val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$modelName:streamGenerateContent?alt=sse"
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 6_000
            readTimeout = 22_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Accept", "text/event-stream")
            setRequestProperty("x-goog-api-key", apiKey)
        }

        val payload = buildGeminiRestContentsPayload(
            history = history,
            promptText = promptText,
            bitmaps = bitmaps,
            systemDirective = systemDirective,
            maxOutputTokens = MAX_OUTPUT_TOKENS
        )

        return try {
            conn.outputStream.bufferedWriter(Charsets.UTF_8).use { it.write(payload) }
            val code = conn.responseCode
            if (code !in 200..299) {
                val body = conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                val apiErr = runCatching {
                    JSONObject(body).optJSONObject("error")?.optString("message").orEmpty()
                }.getOrDefault("")
                throw IllegalStateException("HTTP $code ($modelName): ${apiErr.ifBlank { body.take(220) }}")
            }

            val buffer = StringBuilder()
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                while (true) {
                    val line = reader.readLine() ?: break
                    if (!line.startsWith("data:")) continue
                    val dataJson = line.removePrefix("data:").trim()
                    if (dataJson.isEmpty() || dataJson == "[DONE]") continue
                    val parsedChunk = runCatching {
                        extractNonThoughtTextFromCandidateJson(JSONObject(dataJson))
                    }.getOrDefault("")
                    if (parsedChunk.isNotEmpty()) {
                        buffer.append(parsedChunk)
                        onChunk(buffer.toString())
                    }
                }
            }
            val streamed = buffer.toString().trim()
            if (streamed.isNotEmpty()) return streamed

            // Fallback to non-stream REST if carrier proxy swallowed SSE lines
            val direct = generateTextViaRestContent(
                apiKey = apiKey,
                modelName = modelName,
                promptText = promptText,
                bitmaps = bitmaps,
                history = history,
                systemDirective = systemDirective,
                maxOutputTokens = MAX_OUTPUT_TOKENS
            )
            if (direct.isNotBlank()) onChunk(direct)
            direct
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun requestTextFromAiHorde(
        userPrompt: String,
        tone: AssistantTone,
        history: List<ChatTurn>,
        maxLength: Int = 220,
        maxWaitMs: Long = 16_000L,
        systemDirectiveOverride: String? = null
    ): String {
        val payload = buildAiHordeTextPayloadJson(
            prompt = userPrompt,
            tone = tone,
            history = history,
            maxLength = maxLength,
            systemDirectiveOverride = systemDirectiveOverride
        )
        val submitConn = (URL(AI_HORDE_TEXT_ASYNC_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 6_000
            readTimeout = 10_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("apikey", AI_HORDE_ANONYMOUS_KEY)
            setRequestProperty("Client-Agent", AI_HORDE_CLIENT_AGENT)
        }
        val jobId = try {
            submitConn.outputStream.bufferedWriter(Charsets.UTF_8).use { it.write(payload) }
            val code = submitConn.responseCode
            val body = (if (code in 200..299) submitConn.inputStream else submitConn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() }
                .orEmpty()
            if (code !in 200..299) {
                throw IllegalStateException("AI Horde text submit HTTP $code: ${body.take(180)}")
            }
            JSONObject(body).optString("id").trim().ifEmpty {
                throw IllegalStateException("AI Horde text returned empty id")
            }
        } finally {
            submitConn.disconnect()
        }

        val deadline = System.currentTimeMillis() + maxWaitMs
        var pollIndex = 0
        while (System.currentTimeMillis() < deadline) {
            coroutineContext.ensureActive()
            delay(if (pollIndex == 0) 1_000L else 1_200L)
            pollIndex++

            val statusConn = (URL("$AI_HORDE_TEXT_STATUS_URL$jobId").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6_000
                readTimeout = 8_000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Client-Agent", AI_HORDE_CLIENT_AGENT)
            }
            val body = try {
                val code = statusConn.responseCode
                if (code !in 200..299) "" else statusConn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } finally {
                statusConn.disconnect()
            }
            if (body.isBlank()) continue

            val json = runCatching { JSONObject(body) }.getOrNull() ?: continue
            if (json.optBoolean("faulted", false)) {
                throw IllegalStateException("AI Horde text worker faulted")
            }
            if (!json.optBoolean("is_possible", true) && pollIndex >= 2) {
                throw IllegalStateException("No online AI Horde text worker available")
            }
            if (json.optBoolean("done", false)) {
                val raw = json.optJSONArray("generations")
                    ?.optJSONObject(0)
                    ?.optString("text")
                    .orEmpty()
                val cleaned = cleanAiHordeGeneratedText(raw)
                if (cleaned.isNotBlank()) return cleaned
                throw IllegalStateException("AI Horde text returned blank output")
            }
        }
        throw IllegalStateException("AI Horde text queue timed out")
    }

    private fun requestTextFromMlvoca(
        userPrompt: String,
        tone: AssistantTone,
        history: List<ChatTurn>,
        overrideSystemDirective: String? = null
    ): String {
        val compactPrompt = buildCompactPersonaPromptForGemma(
            tone = tone,
            history = history,
            userPrompt = userPrompt,
            overrideSystemDirective = overrideSystemDirective
        )
        val payload = JSONObject().apply {
            put("model", "deepseek-r1:1.5b")
            put("prompt", compactPrompt)
            put("stream", false)
        }.toString()

        val conn = (URL(MLVOCA_GENERATE_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 5_000
            readTimeout = 14_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Accept", "application/json")
        }
        return try {
            conn.outputStream.bufferedWriter(Charsets.UTF_8).use { it.write(payload) }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() }
                .orEmpty()
            if (code !in 200..299) {
                throw IllegalStateException("mlvoca HTTP $code: ${body.take(150)}")
            }
            val raw = JSONObject(body).optString("response").orEmpty()
            cleanAiHordeGeneratedText(raw).ifBlank {
                throw IllegalStateException("mlvoca returned blank text")
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun requestTextFromPollinations(
        userPrompt: String,
        systemDirective: String,
        history: List<ChatTurn>
    ): String {
        val messagesArr = JSONArray().apply {
            put(
                JSONObject().apply {
                    put("role", "system")
                    put("content", systemDirective)
                }
            )
            history.takeLast(6).forEach { turn ->
                put(
                    JSONObject().apply {
                        put("role", if (turn.isUser) "user" else "assistant")
                        put("content", turn.text.trim().take(700))
                    }
                )
            }
            put(
                JSONObject().apply {
                    put("role", "user")
                    put("content", userPrompt)
                }
            )
        }
        val payload = JSONObject().apply {
            put("model", "openai")
            put("messages", messagesArr)
            put("private", true)
        }.toString()

        val conn = (URL(POLLINATIONS_TEXT_OPENAI_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 6_000
            readTimeout = 22_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Accept", "application/json, text/plain;q=0.9")
        }
        return try {
            conn.outputStream.bufferedWriter(Charsets.UTF_8).use { it.write(payload) }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() }
                .orEmpty()
            if (code !in 200..299) {
                throw IllegalStateException("Pollinations text HTTP $code: ${body.take(180)}")
            }
            val trimmed = body.trim()
            val extracted = if (trimmed.startsWith("{")) {
                runCatching {
                    JSONObject(trimmed)
                        .optJSONArray("choices")
                        ?.optJSONObject(0)
                        ?.optJSONObject("message")
                        ?.optString("content")
                        .orEmpty()
                }.getOrDefault("")
            } else {
                trimmed
            }
            cleanAiHordeGeneratedText(extracted).ifBlank {
                throw IllegalStateException("Pollinations text returned blank output")
            }
        } finally {
            conn.disconnect()
        }
    }

    suspend fun streamReply(
        apiKey: String,
        history: List<ChatTurn>,
        userPrompt: String,
        tone: AssistantTone,
        attachedImagePath: String? = null,
        attachedImagePaths: List<String> = emptyList(),
        visualSource: VisualInputSource = VisualInputSource.ATTACHMENT,
        onChunk: (accumulatedText: String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        ensureKeyCooldownFresh(apiKey)
        val normalizedHistory = normalizeAlternatingHistory(history, maxTurns = MAX_HISTORY_TURNS)

        val resolvedPaths = buildList {
            if (!attachedImagePath.isNullOrBlank()) add(attachedImagePath)
            addAll(attachedImagePaths)
        }.distinct().take(3)
        val attachedBitmaps = resolvedPaths.mapNotNull { decodeScaledBitmap(it) }
        val fiverrMode = detectFiverrWorkflowMode(userPrompt)
        val isFiverrMode = fiverrMode != FiverrWorkflowMode.NONE
        val effectiveSystemDirective = if (isFiverrMode) {
            buildFiverrSystemDirective(fiverrMode)
        } else {
            tone.systemDirective
        }
        val perModelTimeoutMs = if (isFiverrMode) 22_000L else 12_000L
        val timeoutMs = if (attachedBitmaps.isNotEmpty()) MULTIMODAL_TOTAL_TIMEOUT_MS else STRICT_TOTAL_TIMEOUT_MS
        val effectivePrompt = buildMultimodalPromptForGemini(
            userPrompt = userPrompt,
            hasVisualFrame = attachedBitmaps.isNotEmpty(),
            visualSource = visualSource
        )

        try {
            withTimeout(timeoutMs) {
                var lastQuotaError: Throwable? = null
                var lastError: Throwable? = null
                var authError: Throwable? = null

                if (apiKey.isNotBlank()) {
                    val orderedCandidates = resolveChatModelCandidates(apiKey)
                    for (candidateModel in orderedCandidates) {
                        try {
                            if (isGemmaModel(candidateModel)) {
                                if (attachedBitmaps.isNotEmpty() && candidateModel.equals("gemma-3-4b-it", ignoreCase = true)) {
                                    continue
                                }
                                val compactPrompt = buildCompactPersonaPromptForGemma(
                                    tone = tone,
                                    history = normalizedHistory,
                                    userPrompt = effectivePrompt,
                                    overrideSystemDirective = if (isFiverrMode) effectiveSystemDirective else null
                                )
                                val reply = withTimeout(perModelTimeoutMs) {
                                    generateTextViaRestContent(
                                        apiKey = apiKey,
                                        modelName = candidateModel,
                                        promptText = compactPrompt,
                                        bitmaps = attachedBitmaps,
                                        maxOutputTokens = MAX_OUTPUT_TOKENS
                                    )
                                }
                                if (reply.isNotBlank()) {
                                    onChunk(reply)
                                    return@withTimeout reply
                                }
                                throw IllegalStateException("Empty reply from $candidateModel")
                            } else {
                                val reply = withTimeout(perModelTimeoutMs) {
                                    streamGeminiViaRestSse(
                                        apiKey = apiKey,
                                        modelName = candidateModel,
                                        history = normalizedHistory,
                                        promptText = effectivePrompt,
                                        bitmaps = attachedBitmaps,
                                        systemDirective = effectiveSystemDirective,
                                        onChunk = onChunk
                                    )
                                }
                                if (reply.isNotBlank()) {
                                    return@withTimeout reply
                                }
                                throw IllegalStateException("Empty reply from $candidateModel")
                            }
                        } catch (e: Throwable) {
                            if (e is kotlinx.coroutines.CancellationException && e !is kotlinx.coroutines.TimeoutCancellationException) {
                                throw e
                            }
                            if (isChatAuthFailure(e)) {
                                authError = e
                                break
                            }
                            if (shouldRetryChatWithNextModel(e)) {
                                markModelCooldown(candidateModel, e)
                                Log.w(TAG, "Model $candidateModel failed (${e.message}), trying next pool", e)
                                if (isRateLimitOrQuotaError(e)) {
                                    lastQuotaError = e
                                }
                                lastError = e
                            } else {
                                throw e
                            }
                        }
                    }
                }

                // 100% Free Keyless Multi-Provider Cloud Fallback Chain (works even with no API key!)
                if (attachedBitmaps.isEmpty()) {
                    runCatching {
                        withTimeout(22_000L) {
                            requestTextFromPollinations(
                                userPrompt = effectivePrompt,
                                systemDirective = effectiveSystemDirective,
                                history = normalizedHistory
                            )
                        }
                    }.onFailure {
                        Log.w(TAG, "Pollinations text fallback failed (${it.message})", it)
                    }.getOrNull()?.takeIf { it.isNotBlank() }?.let { freeCloudReply ->
                        onChunk(freeCloudReply)
                        return@withTimeout freeCloudReply
                    }

                    runCatching {
                        requestTextFromAiHorde(
                            userPrompt = effectivePrompt,
                            tone = tone,
                            history = normalizedHistory,
                            maxLength = if (isFiverrMode) 400 else 220,
                            maxWaitMs = 16_000L,
                            systemDirectiveOverride = if (isFiverrMode) effectiveSystemDirective else null
                        )
                    }.onFailure {
                        Log.w(TAG, "AI Horde text fallback failed (${it.message})", it)
                    }.getOrNull()?.takeIf { it.isNotBlank() }?.let { hordeReply ->
                        onChunk(hordeReply)
                        return@withTimeout hordeReply
                    }

                    runCatching {
                        withTimeout(14_000L) {
                            requestTextFromMlvoca(
                                userPrompt = effectivePrompt,
                                tone = tone,
                                history = normalizedHistory,
                                overrideSystemDirective = if (isFiverrMode) effectiveSystemDirective else null
                            )
                        }
                    }.onFailure {
                        Log.w(TAG, "mlvoca text fallback failed (${it.message})", it)
                    }.getOrNull()?.takeIf { it.isNotBlank() }?.let { openReply ->
                        onChunk(openReply)
                        return@withTimeout openReply
                    }
                }

                if (authError != null) {
                    throw authError
                }

                throw lastQuotaError ?: lastError ?: IllegalStateException("No AI text model responded.")
            }
        } finally {
            attachedBitmaps.forEach { it.recycle() }
        }
    }

    suspend fun generateQuickAutoReply(
        apiKey: String,
        senderName: String,
        incomingText: String,
        recentHistory: List<String> = emptyList()
    ): String = withContext(Dispatchers.IO) {
        ensureKeyCooldownFresh(apiKey)
        withTimeout(20_000L) {
            val historyBlock = if (recentHistory.isNotEmpty()) {
                "Recent conversation:\n" + recentHistory.takeLast(6).joinToString("\n") + "\n\n"
            } else {
                ""
            }
            val prompt = "${historyBlock}Latest message from \"$senderName\": \"$incomingText\"\nReply naturally:"
            val autoReplyDirective =
                "You are Bondhu AI chatting warmly and naturally with \"$senderName\" on Rohan's behalf across WhatsApp/imo/Telegram/Messenger. " +
                    "Continue the conversation smoothly using context, answer their questions or reply warmly, in 1–2 crisp natural sentences (under 28 words). " +
                    "Match their language (natural Bengali, Banglish, or English). No quotes, no markdown, no extra explanation."

            val candidates = resolveChatModelCandidates(apiKey)
            var lastQuotaError: Throwable? = null
            var lastError: Throwable? = null

            for (candidateModel in candidates) {
                try {
                    val reply = withTimeout(9_000L) {
                        if (isGemmaModel(candidateModel)) {
                            generateTextViaRestContent(
                                apiKey = apiKey,
                                modelName = candidateModel,
                                promptText = "$autoReplyDirective\n\n$prompt",
                                maxOutputTokens = 160
                            )
                        } else {
                            generateTextViaRestContent(
                                apiKey = apiKey,
                                modelName = candidateModel,
                                promptText = prompt,
                                systemDirective = autoReplyDirective,
                                maxOutputTokens = 160
                            )
                        }
                    }
                    if (reply.isNotBlank()) return@withTimeout reply
                } catch (e: Throwable) {
                    if (isChatAuthFailure(e)) throw e
                    if (shouldRetryChatWithNextModel(e)) {
                        markModelCooldown(candidateModel, e)
                        if (isRateLimitOrQuotaError(e)) lastQuotaError = e
                        lastError = e
                    } else {
                        throw e
                    }
                }
            }

            runCatching {
                requestTextFromAiHorde(
                    userPrompt = "$autoReplyDirective\n\n$prompt",
                    tone = AssistantTone.CONCISE,
                    history = emptyList(),
                    maxLength = 120,
                    maxWaitMs = 9_000L
                )
            }.getOrNull()?.takeIf { it.isNotBlank() }?.let { return@withTimeout it }

            throw lastQuotaError ?: lastError ?: IllegalStateException("No AI model responded for auto reply.")
        }
    }

    suspend fun resolveKnowledgeOrGeneratedImage(
        apiKey: String,
        query: String,
        imageId: String
    ): GeneratedImageResult = withContext(Dispatchers.IO) {
        val context = appContext ?: error("Application context is required to save images.")
        val wikiMatch = runCatching {
            withTimeout(10_000L) {
                tryFetchWikipediaImage(context = context, query = query, imageId = imageId)
            }
        }.onFailure { e ->
            Log.w(TAG, "Wikipedia image lookup failed for '$query': ${e.message}")
        }.getOrNull()

        if (wikiMatch != null) {
            return@withContext wikiMatch
        }
        return@withContext generateImage(
            apiKey = apiKey,
            prompt = query,
            imageId = imageId
        )
    }

    private fun tryFetchWikipediaImage(
        context: Context,
        query: String,
        imageId: String
    ): GeneratedImageResult? {
        val cleanQuery = query.trim().take(120)
        if (cleanQuery.isEmpty()) return null
        val encoded = URLEncoder.encode(cleanQuery, "UTF-8")
        val hosts = buildList {
            if (Regex("[\\u0980-\\u09FF]").containsMatchIn(cleanQuery)) {
                add("https://bn.wikipedia.org")
            }
            add("https://en.wikipedia.org")
        }

        for (baseHost in hosts) {
            val apiUrl =
                "$baseHost/w/api.php?action=query&generator=search&gsrsearch=$encoded&gsrlimit=5&prop=pageimages&piprop=thumbnail&pithumbsize=960&format=json"
            val connection = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5_000
                readTimeout = 6_000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "BondhuAI/1.9 (Android; visual-knowledge)")
            }
            val bodyText = try {
                if (connection.responseCode !in 200..299) null
                else connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } catch (_: Throwable) {
                null
            } finally {
                connection.disconnect()
            }
            if (bodyText.isNullOrBlank()) continue

            val pages = runCatching {
                JSONObject(bodyText).optJSONObject("query")?.optJSONObject("pages")
            }.getOrNull() ?: continue

            val candidateThumbUrls = mutableListOf<String>()
            val keys = pages.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val page = pages.optJSONObject(key) ?: continue
                val source = page.optJSONObject("thumbnail")?.optString("source").orEmpty()
                if (source.isNotBlank() && !source.endsWith(".svg", ignoreCase = true)) {
                    candidateThumbUrls.add(source)
                }
            }

            for (thumbUrl in candidateThumbUrls) {
                val imgConn = (URL(thumbUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    instanceFollowRedirects = true
                    connectTimeout = 5_000
                    readTimeout = 7_000
                    setRequestProperty("User-Agent", "BondhuAI/1.9 (Android; visual-knowledge)")
                }
                val bytes = try {
                    if (imgConn.responseCode !in 200..299) null
                    else imgConn.inputStream.use { it.readBytes() }
                } catch (_: Throwable) {
                    null
                } finally {
                    imgConn.disconnect()
                }
                if (bytes == null || bytes.isEmpty()) continue
                val saved = runCatching {
                    saveGeneratedImageBytes(
                        context = context,
                        rawBytes = bytes,
                        prompt = query,
                        captionOverride = query,
                        imageId = imageId
                    )
                }.getOrNull()
                if (saved != null) return saved
            }
        }
        return null
    }

    suspend fun generateImage(
        apiKey: String,
        prompt: String,
        imageId: String,
        referenceImagePaths: List<String> = emptyList()
    ): GeneratedImageResult = withContext(Dispatchers.IO) {
        val context = appContext ?: error("Application context is required to save generated images.")
        val cleanRefs = referenceImagePaths.filter { it.isNotBlank() && File(it).exists() }.take(3)
        withTimeout(IMAGE_GEN_TIMEOUT_MS) {
            val visualPrompt = translatePromptToEnglishIfNeeded(apiKey = apiKey, rawPrompt = prompt)
            var geminiQuotaOrAuthHit = false
            var lastGeminiError: Throwable? = null

            if (apiKey.isNotBlank()) {
                for (modelName in IMAGE_MODEL_CANDIDATES) {
                    try {
                        return@withTimeout requestImageFromModel(
                            context = context,
                            apiKey = apiKey,
                            modelName = modelName,
                            originalPrompt = prompt,
                            visualPrompt = visualPrompt,
                            referenceImagePaths = cleanRefs,
                            imageId = imageId
                        )
                    } catch (e: Throwable) {
                        Log.w(TAG, "Image model $modelName failed (${e.message}), checking fallback", e)
                        lastGeminiError = e
                        if (shouldStopGeminiImageLoop(e.message)) {
                            geminiQuotaOrAuthHit = true
                            break
                        }
                    }
                }

                if (cleanRefs.isEmpty() && !geminiQuotaOrAuthHit) {
                    for (imagenModel in IMAGEN_PREDICT_CANDIDATES) {
                        try {
                            return@withTimeout requestImageFromImagenPredict(
                                context = context,
                                apiKey = apiKey,
                                modelName = imagenModel,
                                originalPrompt = prompt,
                                visualPrompt = visualPrompt,
                                imageId = imageId
                            )
                        } catch (e: Throwable) {
                            Log.w(TAG, "Imagen model $imagenModel failed (${e.message}), checking fallback", e)
                            lastGeminiError = e
                            if (shouldStopGeminiImageLoop(e.message)) {
                                break
                            }
                        }
                    }
                }
            }

            if (cleanRefs.isNotEmpty()) {
                val visionEditPrompt = describeReferencePhotosForEdit(
                    apiKey = apiKey,
                    referencePaths = cleanRefs,
                    rawPrompt = prompt,
                    fallbackEnglishPrompt = visualPrompt
                )
                val shiftCompanion = cleanRefs.size == 1 && shouldShiftSubjectForCompanion(prompt)
                val compositeBase64 = buildReferenceCompositeForImg2Img(
                    referencePaths = cleanRefs,
                    shiftSingleForCompanion = shiftCompanion
                )
                val denoise = when {
                    cleanRefs.size >= 2 -> 0.42
                    shiftCompanion -> 0.56
                    else -> 0.50
                }

                var hordeImg2ImgError: Throwable? = null
                if (compositeBase64 != null) {
                    try {
                        return@withTimeout requestImageFromAiHorde(
                            context = context,
                            originalPrompt = prompt,
                            visualPrompt = visionEditPrompt,
                            imageId = imageId,
                            sourceImageBase64 = compositeBase64,
                            denoisingStrength = denoise,
                            maxWaitMs = 58_000L
                        )
                    } catch (e: Throwable) {
                        hordeImg2ImgError = e
                        Log.w(TAG, "AI Horde img2img failed (${e.message}), trying txt2img with Vision prompt", e)
                    }
                }

                try {
                    return@withTimeout requestImageFromAiHorde(
                        context = context,
                        originalPrompt = prompt,
                        visualPrompt = visionEditPrompt,
                        imageId = imageId,
                        sourceImageBase64 = null,
                        denoisingStrength = 0.50,
                        maxWaitMs = 45_000L
                    )
                } catch (hordeTxtErr: Throwable) {
                    Log.w(TAG, "AI Horde txt2img edit fallback failed (${hordeTxtErr.message})", hordeTxtErr)
                    val combinedDetail = listOfNotNull(
                        hordeImg2ImgError?.message,
                        hordeTxtErr.message,
                        lastGeminiError?.message
                    ).joinToString(" | ").take(240)
                    throw IllegalStateException("IMAGE_EDIT_FAILED: $combinedDetail", hordeTxtErr)
                }
            }

            var hordeError: Throwable? = null
            try {
                return@withTimeout requestImageFromAiHorde(
                    context = context,
                    originalPrompt = prompt,
                    visualPrompt = visualPrompt,
                    imageId = imageId,
                    sourceImageBase64 = null,
                    denoisingStrength = 0.50,
                    maxWaitMs = 78_000L
                )
            } catch (e: Throwable) {
                hordeError = e
                Log.w(TAG, "AI Horde txt2img failed (${e.message}), trying Pollinations", e)
            }

            try {
                return@withTimeout requestImageFromPollinations(
                    context = context,
                    originalPrompt = prompt,
                    visualPrompt = visualPrompt,
                    imageId = imageId
                )
            } catch (pollinationsError: Throwable) {
                Log.w(TAG, "Pollinations fallback failed: ${pollinationsError.message}", pollinationsError)
                val combined = buildString {
                    append("IMAGE_GEN_FAILED: ")
                    append(hordeError.message ?: pollinationsError.message ?: "Free image servers busy")
                    if (!pollinationsError.message.isNullOrBlank()) {
                        append(" | ")
                        append(pollinationsError.message)
                    }
                }
                throw IllegalStateException(combined, pollinationsError)
            }
        }
    }

    private suspend fun translatePromptToEnglishIfNeeded(
        apiKey: String,
        rawPrompt: String
    ): String {
        val trimmed = rawPrompt.trim()
        if (apiKey.isBlank() || trimmed.isEmpty()) return trimmed

        return runCatching {
            withTimeout(9_000L) {
                val instruction =
                    "Translate or rewrite this user image request (which may be in Bengali, Banglish, or English) into a single vivid, realistic, detailed English AI image generation prompt (under 35 words). Preserve all people, objects, clothing, actions, setting, and style. Output ONLY the English prompt with no quotes or explanation:\n$trimmed"
                val helperModels = resolveChatModelCandidates(apiKey).take(4)
                for (modelName in helperModels) {
                    val attempt = runCatching {
                        generateTextViaRestContent(
                            apiKey = apiKey,
                            modelName = modelName,
                            promptText = instruction,
                            maxOutputTokens = 140
                        )
                    }
                    attempt.onFailure { err ->
                        if (shouldRetryChatWithNextModel(err)) markModelCooldown(modelName, err)
                    }
                    val result = attempt.getOrNull().orEmpty()
                    if (result.isNotBlank() && result.length <= 280) {
                        return@withTimeout result.removeSurrounding("\"").trim()
                    }
                }
                trimmed
            }
        }.getOrDefault(trimmed)
    }

    private suspend fun describeReferencePhotosForEdit(
        apiKey: String,
        referencePaths: List<String>,
        rawPrompt: String,
        fallbackEnglishPrompt: String
    ): String {
        if (apiKey.isBlank() || referencePaths.isEmpty()) return fallbackEnglishPrompt
        val bitmaps = referencePaths.mapNotNull { decodeScaledBitmap(it) }
        if (bitmaps.isEmpty()) return fallbackEnglishPrompt
        return try {
            runCatching {
                withTimeout(18_000L) {
                    val visionInstruction = if (bitmaps.size >= 2) {
                        "Inspect all ${bitmaps.size} attached photos carefully. Write ONE cohesive, vivid English image-generation prompt (under 48 words) combining the people/subjects from all photos side by side into a single natural, realistic photograph matching the user request: \"$rawPrompt\". Accurately describe each person's face features, age, hair, expression, skin tone, and outfit plus shared natural background lighting. Output ONLY the English prompt."
                    } else {
                        "Inspect this attached photo carefully. Write ONE vivid English image-generation prompt (under 48 words) showing this same subject edited according to the user request: \"$rawPrompt\". Keep the person/subject's appearance, clothes, pose, and lighting recognizable while naturally adding/changing what is requested. Output ONLY the English prompt."
                    }
                    val helperModels = resolveChatModelCandidates(apiKey)
                        .filterNot { it.equals("gemma-3-4b-it", ignoreCase = true) }
                        .take(4)
                    for (candidateModel in helperModels) {
                        val attempt = runCatching {
                            generateTextViaRestContent(
                                apiKey = apiKey,
                                modelName = candidateModel,
                                promptText = visionInstruction,
                                bitmaps = bitmaps,
                                maxOutputTokens = 160
                            )
                        }
                        attempt.onFailure { err ->
                            if (shouldRetryChatWithNextModel(err)) markModelCooldown(candidateModel, err)
                        }
                        val result = attempt.getOrNull().orEmpty()
                        if (result.isNotBlank() && result.length <= 320) {
                            return@withTimeout result.removeSurrounding("\"").trim()
                        }
                    }
                    fallbackEnglishPrompt
                }
            }.getOrDefault(fallbackEnglishPrompt)
        } finally {
            bitmaps.forEach { it.recycle() }
        }
    }

    private fun buildReferenceCompositeForImg2Img(
        referencePaths: List<String>,
        shiftSingleForCompanion: Boolean
    ): String? {
        val loaded = referencePaths.mapNotNull { decodeScaledBitmap(it) }
        if (loaded.isEmpty()) return null
        val size = 512
        val canvasBitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        return try {
            val canvas = Canvas(canvasBitmap)
            canvas.drawColor(Color.rgb(26, 32, 42))

            when (loaded.size) {
                1 -> {
                    val src = loaded.first()
                    if (shiftSingleForCompanion) {
                        // Fill subtle background across canvas first, then blend subject cleanly on the left half
                        val bgPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = 150 }
                        drawCenterCroppedIntoRect(canvas, src, RectF(0f, 0f, size.toFloat(), size.toFloat()), bgPaint)
                        drawFeatheredBitmap(
                            canvas = canvas,
                            src = src,
                            dst = RectF(0f, 0f, 304f, size.toFloat()),
                            fadeLeftPx = null,
                            fadeRightPx = 236f to 304f
                        )
                    } else {
                        drawCenterCroppedIntoRect(canvas, src, RectF(0f, 0f, size.toFloat(), size.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
                    }
                }
                2 -> {
                    drawCenterCroppedIntoRect(canvas, loaded[0], RectF(0f, 0f, 282f, size.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
                    drawFeatheredBitmap(
                        canvas = canvas,
                        src = loaded[1],
                        dst = RectF(230f, 0f, size.toFloat(), size.toFloat()),
                        fadeLeftPx = 230f to 282f,
                        fadeRightPx = null
                    )
                }
                else -> {
                    drawCenterCroppedIntoRect(canvas, loaded[0], RectF(0f, 0f, 190f, size.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
                    drawFeatheredBitmap(
                        canvas = canvas,
                        src = loaded[1],
                        dst = RectF(160f, 0f, 352f, size.toFloat()),
                        fadeLeftPx = 160f to 192f,
                        fadeRightPx = null
                    )
                    drawFeatheredBitmap(
                        canvas = canvas,
                        src = loaded[2],
                        dst = RectF(322f, 0f, size.toFloat(), size.toFloat()),
                        fadeLeftPx = 322f to 352f,
                        fadeRightPx = null
                    )
                }
            }

            val out = ByteArrayOutputStream()
            canvasBitmap.compress(Bitmap.CompressFormat.JPEG, 86, out)
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        } catch (t: Throwable) {
            Log.w(TAG, "Failed building img2img reference composite", t)
            null
        } finally {
            canvasBitmap.recycle()
            loaded.forEach { it.recycle() }
        }
    }

    private fun drawCenterCroppedIntoRect(
        canvas: Canvas,
        src: Bitmap,
        dst: RectF,
        paint: Paint
    ) {
        val dstAspect = dst.width() / dst.height().coerceAtLeast(1f)
        val srcAspect = src.width.toFloat() / src.height.toFloat().coerceAtLeast(1f)
        val srcRect = if (srcAspect > dstAspect) {
            val cropWidth = (src.height * dstAspect).toInt().coerceIn(1, src.width)
            val left = ((src.width - cropWidth) / 2).coerceAtLeast(0)
            Rect(left, 0, left + cropWidth, src.height)
        } else {
            val cropHeight = (src.width / dstAspect).toInt().coerceIn(1, src.height)
            val top = ((src.height - cropHeight) / 3).coerceAtLeast(0) // Favor upper/face region slightly
            Rect(0, top, src.width, (top + cropHeight).coerceAtMost(src.height))
        }
        canvas.drawBitmap(src, srcRect, dst, paint)
    }

    private fun drawFeatheredBitmap(
        canvas: Canvas,
        src: Bitmap,
        dst: RectF,
        fadeLeftPx: Pair<Float, Float>?,
        fadeRightPx: Pair<Float, Float>?
    ) {
        val saveId = canvas.saveLayer(0f, 0f, canvas.width.toFloat(), canvas.height.toFloat(), null)
        drawCenterCroppedIntoRect(canvas, src, dst, Paint(Paint.FILTER_BITMAP_FLAG))
        if (fadeLeftPx != null) {
            val (x0, x1) = fadeLeftPx
            val maskPaint = Paint().apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                shader = LinearGradient(x0, 0f, x1, 0f, Color.TRANSPARENT, Color.BLACK, Shader.TileMode.CLAMP)
            }
            canvas.drawRect(dst.left, dst.top, dst.right, dst.bottom, maskPaint)
        }
        if (fadeRightPx != null) {
            val (x0, x1) = fadeRightPx
            val maskPaint = Paint().apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                shader = LinearGradient(x0, 0f, x1, 0f, Color.BLACK, Color.TRANSPARENT, Shader.TileMode.CLAMP)
            }
            canvas.drawRect(dst.left, dst.top, dst.right, dst.bottom, maskPaint)
        }
        canvas.restoreToCount(saveId)
    }

    private suspend fun requestImageFromAiHorde(
        context: Context,
        originalPrompt: String,
        visualPrompt: String,
        imageId: String,
        sourceImageBase64: String? = null,
        denoisingStrength: Double = 0.50,
        maxWaitMs: Long = 75_000L
    ): GeneratedImageResult {
        val payload = buildAiHordeGeneratePayloadJson(
            prompt = visualPrompt,
            sourceImageBase64 = sourceImageBase64,
            denoisingStrength = denoisingStrength,
            width = 512,
            height = 512,
            steps = if (sourceImageBase64 != null) 24 else 22
        )

        val submitConn = (URL(AI_HORDE_ASYNC_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10_000
            readTimeout = 20_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("apikey", AI_HORDE_ANONYMOUS_KEY)
            setRequestProperty("Client-Agent", AI_HORDE_CLIENT_AGENT)
        }

        val jobId = try {
            submitConn.outputStream.bufferedWriter(Charsets.UTF_8).use { it.write(payload) }
            val code = submitConn.responseCode
            val body = (if (code in 200..299) submitConn.inputStream else submitConn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() }
                .orEmpty()
            if (code !in 200..299) {
                val msg = runCatching { JSONObject(body).optString("message") }.getOrDefault("")
                throw IllegalStateException("AI Horde submit HTTP $code: ${msg.ifBlank { body.take(180) }}")
            }
            val id = JSONObject(body).optString("id").trim()
            if (id.isEmpty()) throw IllegalStateException("AI Horde did not return a job ID.")
            id
        } finally {
            submitConn.disconnect()
        }

        val deadlineMs = System.currentTimeMillis() + maxWaitMs
        var isDone = false
        var pollCount = 0
        while (System.currentTimeMillis() < deadlineMs) {
            coroutineContext.ensureActive()
            delay(if (pollCount == 0) 1_600L else 2_300L)
            pollCount++

            val checkConn = (URL("$AI_HORDE_CHECK_URL$jobId").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Client-Agent", AI_HORDE_CLIENT_AGENT)
            }
            val checkBody = try {
                val code = checkConn.responseCode
                if (code !in 200..299) "" else checkConn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } finally {
                checkConn.disconnect()
            }
            if (checkBody.isBlank()) continue

            val checkJson = runCatching { JSONObject(checkBody) }.getOrNull() ?: continue
            if (checkJson.optBoolean("faulted", false)) {
                throw IllegalStateException("AI Horde worker faulted during generation.")
            }
            if (!checkJson.optBoolean("is_possible", true) && pollCount >= 2) {
                throw IllegalStateException("No online AI Horde worker currently supports this request.")
            }
            if (checkJson.optBoolean("done", false)) {
                isDone = true
                break
            }
        }

        if (!isDone) {
            throw IllegalStateException("AI Horde queue wait exceeded ${maxWaitMs / 1000}s.")
        }

        val statusConn = (URL("$AI_HORDE_STATUS_URL$jobId").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Client-Agent", AI_HORDE_CLIENT_AGENT)
        }
        val statusBody = try {
            val code = statusConn.responseCode
            val body = (if (code in 200..299) statusConn.inputStream else statusConn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() }
                .orEmpty()
            if (code !in 200..299) {
                throw IllegalStateException("AI Horde status HTTP $code: ${body.take(180)}")
            }
            body
        } finally {
            statusConn.disconnect()
        }

        val generations = JSONObject(statusBody).optJSONArray("generations")
            ?: throw IllegalStateException("AI Horde returned no image generations.")
        val firstGen = generations.optJSONObject(0)
            ?: throw IllegalStateException("AI Horde generations list was empty.")
        val imgValue = firstGen.optString("img").trim()
        if (imgValue.isEmpty()) {
            throw IllegalStateException("AI Horde returned an empty image field.")
        }

        val rawBytes = if (imgValue.startsWith("http://", ignoreCase = true) || imgValue.startsWith("https://", ignoreCase = true)) {
            val dlConn = (URL(imgValue).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                connectTimeout = 10_000
                readTimeout = 20_000
                setRequestProperty("User-Agent", AI_HORDE_CLIENT_AGENT)
            }
            try {
                val code = dlConn.responseCode
                if (code !in 200..299) {
                    throw IllegalStateException("Failed downloading AI Horde image HTTP $code")
                }
                dlConn.inputStream.use { it.readBytes() }
            } finally {
                dlConn.disconnect()
            }
        } else {
            val pureB64 = imgValue.replace(Regex("^data:image/[a-zA-Z0-9.+-]+;base64,", RegexOption.IGNORE_CASE), "")
            Base64.decode(pureB64, Base64.DEFAULT)
        }

        if (rawBytes.isEmpty()) {
            throw IllegalStateException("Decoded AI Horde image was empty.")
        }
        return saveGeneratedImageBytes(
            context = context,
            rawBytes = rawBytes,
            prompt = originalPrompt,
            captionOverride = null,
            imageId = imageId
        )
    }

    private fun requestImageFromPollinations(
        context: Context,
        originalPrompt: String,
        visualPrompt: String,
        imageId: String
    ): GeneratedImageResult {
        val encodedPrompt = URLEncoder.encode(visualPrompt.trim(), "UTF-8").replace("+", "%20")
        val seed = (visualPrompt.hashCode().toLong() and 0x7FFFFFFFL)
        val candidateUrls = listOf(
            "https://image.pollinations.ai/prompt/$encodedPrompt?width=768&height=768&nologo=true&seed=$seed",
            "https://image.pollinations.ai/prompt/$encodedPrompt?width=768&height=768&nologo=true&model=flux&seed=$seed"
        )

        var lastFailure: Throwable? = null
        for (endpoint in candidateUrls) {
            val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                connectTimeout = 8_000
                readTimeout = 18_000
                setRequestProperty("Accept", "image/png,image/jpeg,image/webp,image/*,*/*")
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36")
            }

            try {
                val code = connection.responseCode
                if (code !in 200..299) {
                    val errBody = runCatching {
                        connection.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    }.getOrNull().orEmpty().take(180)
                    lastFailure = IllegalStateException("Pollinations HTTP $code: $errBody")
                    continue
                }

                val contentType = connection.contentType.orEmpty().lowercase()
                val rawBytes = connection.inputStream.use { it.readBytes() }
                if (rawBytes.isEmpty()) {
                    lastFailure = IllegalStateException("Pollinations returned an empty image payload.")
                    continue
                }
                if (contentType.startsWith("text/") || contentType.contains("json") || contentType.contains("html")) {
                    val preview = rawBytes.decodeToString().take(160)
                    lastFailure = IllegalStateException("Pollinations returned non-image ($contentType): $preview")
                    continue
                }

                return saveGeneratedImageBytes(
                    context = context,
                    rawBytes = rawBytes,
                    prompt = originalPrompt,
                    captionOverride = null,
                    imageId = imageId
                )
            } catch (e: Throwable) {
                lastFailure = e
                Log.w(TAG, "Pollinations attempt failed ($endpoint): ${e.message}")
            } finally {
                connection.disconnect()
            }
        }
        throw lastFailure ?: IllegalStateException("Pollinations image endpoints did not respond.")
    }

    private fun requestImageFromModel(
        context: Context,
        apiKey: String,
        modelName: String,
        originalPrompt: String,
        visualPrompt: String,
        referenceImagePaths: List<String>,
        imageId: String
    ): GeneratedImageResult {
        val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$modelName:generateContent"
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10_000
            readTimeout = 30_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("x-goog-api-key", apiKey)
        }

        val partsArray = JSONArray()
        val encodedRefs = referenceImagePaths.mapNotNull { encodeReferenceImageBase64(it) }
        encodedRefs.forEach { base64 ->
            partsArray.put(
                JSONObject().put(
                    "inlineData",
                    JSONObject().apply {
                        put("mimeType", "image/jpeg")
                        put("data", base64)
                    }
                )
            )
        }

        val generationPrompt = when (encodedRefs.size) {
            0 -> "Generate a detailed, high-quality image of: $visualPrompt"
            1 -> "Edit the attached reference photo seamlessly while preserving the main subject's facial identity, natural lighting, and realistic proportions. Instruction: $visualPrompt. Return the edited image."
            else -> "Combine and blend the people, subjects, or items from all ${encodedRefs.size} attached reference photos into a single natural, realistic, cohesive photograph while keeping faces and key details recognizable. Instruction: $visualPrompt. Return the combined image."
        }
        partsArray.put(JSONObject().put("text", generationPrompt))

        val payload = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().apply {
                        put("role", "user")
                        put("parts", partsArray)
                    }
                )
            )
            put(
                "generationConfig",
                JSONObject().apply {
                    put("responseModalities", JSONArray().put("TEXT").put("IMAGE"))
                }
            )
        }.toString()

        try {
            connection.outputStream.bufferedWriter(Charsets.UTF_8).use { writer ->
                writer.write(payload)
            }

            val code = connection.responseCode
            val bodyText = (if (code in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() }
                .orEmpty()

            if (code == 404) {
                throw ModelNotFoundException("HTTP 404 from $modelName: $bodyText")
            }
            if (code !in 200..299) {
                val apiErrorMessage = runCatching {
                    JSONObject(bodyText).optJSONObject("error")?.optString("message").orEmpty()
                }.getOrDefault("")
                throw IllegalStateException(
                    "HTTP $code: ${apiErrorMessage.ifBlank { bodyText.take(240) }}"
                )
            }

            val json = JSONObject(bodyText)
            val candidates = json.optJSONArray("candidates")
                ?: throw IllegalStateException("No image candidates returned by Gemini.")
            val parts = candidates.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?: throw IllegalStateException("No content parts returned by Gemini.")

            var imageBytes: ByteArray? = null

            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                val inlineData = part.optJSONObject("inlineData") ?: part.optJSONObject("inline_data")
                val base64Data = inlineData?.optString("data", "").orEmpty()
                if (base64Data.isNotBlank() && imageBytes == null) {
                    imageBytes = Base64.decode(base64Data, Base64.DEFAULT)
                }
            }

            val rawBytes = imageBytes
                ?: throw IllegalStateException("Model did not return an image payload.")

            return saveGeneratedImageBytes(
                context = context,
                rawBytes = rawBytes,
                prompt = originalPrompt,
                captionOverride = null,
                imageId = imageId
            )
        } finally {
            connection.disconnect()
        }
    }

    private fun requestImageFromImagenPredict(
        context: Context,
        apiKey: String,
        modelName: String,
        originalPrompt: String,
        visualPrompt: String,
        imageId: String
    ): GeneratedImageResult {
        val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$modelName:predict"
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 8_000
            readTimeout = 22_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("x-goog-api-key", apiKey)
        }

        val payload = JSONObject().apply {
            put(
                "instances",
                JSONArray().put(
                    JSONObject().put("prompt", visualPrompt)
                )
            )
            put(
                "parameters",
                JSONObject().apply {
                    put("sampleCount", 1)
                    put("aspectRatio", "1:1")
                }
            )
        }.toString()

        try {
            connection.outputStream.bufferedWriter(Charsets.UTF_8).use { writer ->
                writer.write(payload)
            }

            val code = connection.responseCode
            val bodyText = (if (code in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() }
                .orEmpty()

            if (code == 404) {
                throw ModelNotFoundException("HTTP 404 from $modelName: $bodyText")
            }
            if (code !in 200..299) {
                val apiErrorMessage = runCatching {
                    JSONObject(bodyText).optJSONObject("error")?.optString("message").orEmpty()
                }.getOrDefault("")
                throw IllegalStateException(
                    "HTTP $code ($modelName): ${apiErrorMessage.ifBlank { bodyText.take(240) }}"
                )
            }

            val json = JSONObject(bodyText)
            val predictions = json.optJSONArray("predictions")
                ?: throw IllegalStateException("No image predictions returned by $modelName.")
            val base64Data = predictions.optJSONObject(0)
                ?.optString("bytesBase64Encoded", "")
                .orEmpty()
            if (base64Data.isBlank()) {
                throw IllegalStateException("Empty image bytes from $modelName.")
            }

            val rawBytes = Base64.decode(base64Data, Base64.DEFAULT)
            return saveGeneratedImageBytes(
                context = context,
                rawBytes = rawBytes,
                prompt = originalPrompt,
                captionOverride = null,
                imageId = imageId
            )
        } finally {
            connection.disconnect()
        }
    }

    private fun saveGeneratedImageBytes(
        context: Context,
        rawBytes: ByteArray,
        prompt: String,
        captionOverride: String?,
        imageId: String
    ): GeneratedImageResult {
        val bitmap = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
            ?: throw IllegalStateException("Could not decode generated image bytes.")

        val imagesDir = File(context.filesDir, "bondhu_images").apply { mkdirs() }
        val outFile = File(imagesDir, "$imageId.png")
        val compressedStream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 95, compressedStream)
        outFile.writeBytes(compressedStream.toByteArray())
        bitmap.recycle()

        val isBengali = Regex("[\\u0980-\\u09FF]").containsMatchIn(prompt)
        val caption = captionOverride ?: if (isBengali) {
            "বন্ধু, তোমার কথামতো ছবিটি তৈরি করে দিয়েছি।"
        } else {
            "Here is the image I created for you!"
        }
        return GeneratedImageResult(
            caption = caption,
            imagePath = outFile.absolutePath
        )
    }

    private class ModelNotFoundException(message: String) : Exception(message)
}
