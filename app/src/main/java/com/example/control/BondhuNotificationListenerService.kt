package com.example.control

import android.app.Notification
import android.app.RemoteInput
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.example.ai.BondhuAiRepository
import com.example.data.AutoReplyCustomRule
import com.example.data.AutoReplyMode
import com.example.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

private const val TAG = "BondhuNotifListener"
internal const val AUTO_REPLY_COOLDOWN_MS = 10_000L

private val SUPPORTED_CHAT_PACKAGES = mapOf(
    "com.whatsapp" to "WhatsApp",
    "com.whatsapp.w4b" to "WhatsApp",
    "com.imo.android.imoim" to "imo",
    "com.imo.android.imoimlite" to "imo",
    "com.imo.android.imoimbeta" to "imo",
    "com.facebook.orca" to "Messenger",
    "org.telegram.messenger" to "Telegram",
    "com.instagram.android" to "Instagram",
    "com.instagram.lite" to "Instagram",
    "com.zhiliaoapp.musically" to "TikTok",
    "com.ss.android.ugc.trill" to "TikTok",
    "com.google.android.apps.messaging" to "Messages"
)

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

class BondhuNotificationListenerService : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val antiLoopGuard = AntiLoopGuard(AUTO_REPLY_COOLDOWN_MS)
    private val lastProcessedFingerprintByKey = ConcurrentHashMap<String, String>()

    private val settingsRepo by lazy { SettingsRepository(applicationContext) }
    private val aiRepository by lazy { BondhuAiRepository(applicationContext) }

    override fun onListenerConnected() {
        super.onListenerConnected()
        IncomingMessageHub.setListenerConnected(true)
        Log.d(TAG, "NotificationListener connected")
    }

    override fun onListenerDisconnected() {
        IncomingMessageHub.setListenerConnected(false)
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        IncomingMessageHub.setListenerConnected(false)
        scope.cancel()
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val posted = sbn ?: return
        val pkg = posted.packageName ?: return
        val appLabel = SUPPORTED_CHAT_PACKAGES[pkg] ?: return
        val notification = posted.notification ?: return

        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        val replyPair = extractReplyAction(notification) ?: return
        val (senderName, incomingText) = extractSenderAndText(notification) ?: return
        if (senderName.isBlank() || incomingText.isBlank()) return
        if (isSelfSender(senderName, notification)) return

        val fingerprint = "$senderName|$incomingText"
        if (lastProcessedFingerprintByKey[posted.key] == fingerprint) return
        lastProcessedFingerprintByKey[posted.key] = fingerprint

        val chatMessage = IncomingChatMessage(
            key = posted.key,
            packageName = pkg,
            appLabel = appLabel,
            senderName = senderName,
            messageText = incomingText,
            timestampMs = System.currentTimeMillis(),
            replyAction = replyPair.first,
            remoteInputs = replyPair.second
        )
        IncomingMessageHub.recordIncoming(chatMessage)

        if (!settingsRepo.isAutoReplyEnabledSync()) return

        val mode = settingsRepo.getAutoReplyModeSync()
        val rules = settingsRepo.getAutoReplyCustomRulesSync()
        val quietActive = if (settingsRepo.isQuietHoursEnabledSync()) {
            val cal = java.util.Calendar.getInstance()
            val nowMinutes = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)
            isWithinQuietHours(
                startMinutes = settingsRepo.getQuietStartMinutesSync(),
                endMinutes = settingsRepo.getQuietEndMinutesSync(),
                nowMinutes = nowMinutes
            )
        } else {
            false
        }
        val decision = resolveAutoReplyDecision(senderName, mode, rules, quietActive)

        if (decision is AutoReplyDecision.SkipQuietHours) {
            IncomingMessageHub.recordAutoReplyEvent(
                AutoReplySummary(
                    appLabel = appLabel,
                    senderName = senderName,
                    incomingText = incomingText,
                    replyText = "",
                    status = AutoReplyStatus.SKIPPED_QUIET_HOURS,
                    note = "Quiet Hours চলছে — অটো-রিপ্লাই বিরতিতে আছে"
                )
            )
            return
        }

        if (decision is AutoReplyDecision.SkipNoMatchingRule) {
            IncomingMessageHub.recordAutoReplyEvent(
                AutoReplySummary(
                    appLabel = appLabel,
                    senderName = senderName,
                    incomingText = incomingText,
                    replyText = "",
                    status = AutoReplyStatus.SKIPPED_NO_RULE,
                    note = "তালিকায় নেই বলে স্কিপ করা হয়েছে"
                )
            )
            return
        }

        val senderKey = "${pkg}|${senderName.trim().lowercase(Locale.getDefault())}"
        val now = System.currentTimeMillis()
        if (!antiLoopGuard.shouldAllowReply(senderKey, incomingText, now)) {
            IncomingMessageHub.recordAutoReplyEvent(
                AutoReplySummary(
                    appLabel = appLabel,
                    senderName = senderName,
                    incomingText = incomingText,
                    replyText = "",
                    status = AutoReplyStatus.SKIPPED_COOLDOWN,
                    note = "১০ সেকেন্ড Anti-Loop বিরতি চলছে"
                )
            )
            return
        }

        val customDecision = decision as? AutoReplyDecision.CustomRule
        val preChosenReply = customDecision?.replyText
        val matchedRulePriority = rules.any {
            it.isPriority && FriendNameMatcher.scoreMatch(senderName, it.contactName) >= 62
        }
        val isPriorityContact = customDecision?.isPriority == true || matchedRulePriority
        antiLoopGuard.markReplied(senderKey, preChosenReply.orEmpty(), now)

        scope.launch {
            val replyText = preChosenReply ?: generateAutoReplyText(senderName, incomingText)
            if (replyText.isNotBlank()) {
                val sent = IncomingMessageHub.sendReply(applicationContext, chatMessage, replyText)
                if (sent) {
                    antiLoopGuard.markReplied(senderKey, replyText, System.currentTimeMillis())
                    IncomingMessageHub.recordAutoReplyEvent(
                        AutoReplySummary(
                            appLabel = appLabel,
                            senderName = senderName,
                            incomingText = incomingText,
                            replyText = replyText,
                            status = AutoReplyStatus.SENT,
                            note = if (isPriorityContact) "Priority ★ Direct Reply সফল" else "Direct Reply সফল",
                            isPriority = isPriorityContact
                        )
                    )
                } else {
                    IncomingMessageHub.recordAutoReplyEvent(
                        AutoReplySummary(
                            appLabel = appLabel,
                            senderName = senderName,
                            incomingText = incomingText,
                            replyText = replyText,
                            status = AutoReplyStatus.FAILED,
                            note = "নোটিফিকেশন রিপ্লাই ব্যর্থ",
                            isPriority = isPriorityContact
                        )
                    )
                }
            }
        }
    }

    private suspend fun generateAutoReplyText(senderName: String, incomingText: String): String {
        val customDefault = settingsRepo.getAutoReplyDefaultTextSync()
        val apiKey = settingsRepo.getGeminiApiKey()
        val recentHistory = IncomingMessageHub.getConversationHistory(senderName)
        if (apiKey.isNotBlank()) {
            val aiReply = runCatching {
                aiRepository.generateQuickAutoReply(
                    apiKey = apiKey,
                    senderName = senderName,
                    incomingText = incomingText,
                    recentHistory = recentHistory
                )
            }.getOrNull()?.trim().orEmpty()
            if (aiReply.isNotEmpty()) return aiReply
        }

        if (customDefault.isNotEmpty()) return customDefault

        val isBengali = Regex("[\\u0980-\\u09FF]").containsMatchIn(incomingText)
        return if (isBengali) {
            "হ্যালো! বলো, কেমন আছো? আমি শুনছি।"
        } else {
            "Hey, got your message! How is everything going?"
        }
    }

    private fun extractReplyAction(
        notification: Notification
    ): Pair<Notification.Action, Array<RemoteInput>>? {
        val directActions = notification.actions.orEmpty().toList()
        val wearableActions = Notification.WearableExtender(notification).actions
        val allActions = directActions + wearableActions
        for (action in allActions) {
            val inputs = action.remoteInputs
            if (!inputs.isNullOrEmpty() && action.actionIntent != null) {
                val freeForm = inputs.filter { it.allowFreeFormInput }.toTypedArray()
                val usable = if (freeForm.isNotEmpty()) freeForm else inputs
                return action to usable
            }
        }
        return null
    }

    private fun isSelfSender(senderName: String, notification: Notification): Boolean {
        val cleanSender = senderName.trim()
        if (cleanSender.equals("You", ignoreCase = true) ||
            cleanSender.equals("Me", ignoreCase = true) ||
            cleanSender == "আপনি" ||
            cleanSender == "আমি"
        ) {
            return true
        }
        val selfName = notification.extras
            ?.getCharSequence(Notification.EXTRA_SELF_DISPLAY_NAME)
            ?.toString()
            ?.trim()
        return !selfName.isNullOrEmpty() && cleanSender.equals(selfName, ignoreCase = true)
    }

    @Suppress("DEPRECATION")
    private fun extractSenderAndText(notification: Notification): Pair<String, String>? {
        val extras = notification.extras ?: return null
        val messages = extras.getParcelableArray(Notification.EXTRA_MESSAGES)
        if (!messages.isNullOrEmpty()) {
            val lastBundle = messages.lastOrNull() as? android.os.Bundle
            val sender = lastBundle?.getCharSequence("sender")?.toString()?.trim().orEmpty()
            val text = lastBundle?.getCharSequence("text")?.toString()?.trim().orEmpty()
            if (sender.isNotEmpty() && text.isNotEmpty()) {
                return sender to text
            }
        }
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))
            ?.toString()
            ?.trim()
            .orEmpty()
        if (title.isEmpty() || text.isEmpty()) return null
        return title to text
    }
}
