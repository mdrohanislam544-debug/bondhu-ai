package com.example.control

import com.example.data.AutoReplyCustomRule
import com.example.data.AutoReplyMode
import java.util.concurrent.ConcurrentHashMap

internal const val AUTO_REPLY_COOLDOWN_MS = 10_000L

internal sealed interface AutoReplyDecision {
    data class CustomRule(
        val replyText: String,
        val isPriority: Boolean = false
    ) : AutoReplyDecision
    data object GenerateAiOrDefault : AutoReplyDecision
    data object SkipNoMatchingRule : AutoReplyDecision
    data object SkipQuietHours : AutoReplyDecision
}

internal fun isWithinQuietHours(
    startMinutes: Int,
    endMinutes: Int,
    nowMinutes: Int
): Boolean {
    if (startMinutes == endMinutes) return false
    return if (startMinutes < endMinutes) {
        nowMinutes in startMinutes until endMinutes
    } else {
        nowMinutes >= startMinutes || nowMinutes < endMinutes
    }
}

internal fun resolveAutoReplyDecision(
    senderName: String,
    mode: AutoReplyMode,
    rules: List<AutoReplyCustomRule>,
    isQuietHoursActive: Boolean = false
): AutoReplyDecision {
    val bestRule = rules
        .mapNotNull { rule ->
            val score = FriendNameMatcher.scoreMatch(senderName, rule.contactName)
            if (score >= 62) rule to score else null
        }
        .maxWithOrNull(compareBy<Pair<AutoReplyCustomRule, Int>> { it.first.isPriority }.thenBy { it.second })
        ?.first

    if (bestRule != null) {
        if (isQuietHoursActive && !bestRule.isPriority) {
            return AutoReplyDecision.SkipQuietHours
        }
        return if (bestRule.customReply.isNotBlank()) {
            AutoReplyDecision.CustomRule(
                replyText = bestRule.customReply.trim(),
                isPriority = bestRule.isPriority
            )
        } else {
            AutoReplyDecision.GenerateAiOrDefault
        }
    }

    if (isQuietHoursActive) {
        return AutoReplyDecision.SkipQuietHours
    }

    return when (mode) {
        AutoReplyMode.ALL_MESSAGES -> AutoReplyDecision.GenerateAiOrDefault
        AutoReplyMode.SPECIFIC_CONTACTS -> AutoReplyDecision.SkipNoMatchingRule
    }
}

internal class AntiLoopGuard(
    private val cooldownMs: Long = AUTO_REPLY_COOLDOWN_MS
) {
    private val lastReplyTimeBySender = ConcurrentHashMap<String, Long>()
    private val lastSentReplyTextBySender = ConcurrentHashMap<String, String>()

    fun shouldAllowReply(
        senderKey: String,
        incomingText: String,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        val lastSent = lastSentReplyTextBySender[senderKey]
        if (!lastSent.isNullOrBlank() && incomingText.trim().equals(lastSent, ignoreCase = true)) {
            return false
        }
        val lastTime = lastReplyTimeBySender[senderKey] ?: return true
        return (nowMs - lastTime) >= cooldownMs
    }

    fun markReplied(
        senderKey: String,
        replyText: String,
        nowMs: Long = System.currentTimeMillis()
    ) {
        lastReplyTimeBySender[senderKey] = nowMs
        lastSentReplyTextBySender[senderKey] = replyText.trim()
    }
}
