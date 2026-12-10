package com.example.control

import android.app.Notification
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

private const val TAG = "IncomingMessageHub"
private const val CACHE_TTL_MS = 2 * 60 * 60 * 1000L
private const val MAX_LOG_HISTORY = 25
private const val MAX_CONVERSATION_HISTORY = 8

data class IncomingChatMessage(
    val key: String,
    val packageName: String,
    val appLabel: String,
    val senderName: String,
    val messageText: String,
    val timestampMs: Long,
    val replyAction: Notification.Action,
    val remoteInputs: Array<RemoteInput>
)

enum class AutoReplyStatus {
    SENT,
    FAILED,
    SKIPPED_NO_RULE,
    SKIPPED_COOLDOWN,
    SKIPPED_QUIET_HOURS
}

data class AutoReplySummary(
    val appLabel: String,
    val senderName: String,
    val incomingText: String,
    val replyText: String,
    val status: AutoReplyStatus = AutoReplyStatus.SENT,
    val timestampMs: Long = System.currentTimeMillis(),
    val note: String = "",
    val isPriority: Boolean = false
)

internal data class ConversationTurnRecord(
    val speaker: String,
    val text: String,
    val timestampMs: Long = System.currentTimeMillis()
)

object IncomingMessageHub {
    private val recentMessages = ConcurrentHashMap<String, IncomingChatMessage>()
    private val conversationHistoryBySender = ConcurrentHashMap<String, List<ConversationTurnRecord>>()
    private val historyLock = Any()

    private val _isListenerConnected = MutableStateFlow(false)
    val isListenerConnected: StateFlow<Boolean> = _isListenerConnected.asStateFlow()

    private val _autoReplyEvents = MutableSharedFlow<AutoReplySummary>(extraBufferCapacity = 16)
    val autoReplyEvents: SharedFlow<AutoReplySummary> = _autoReplyEvents.asSharedFlow()

    private val _autoReplyLogs = MutableStateFlow<List<AutoReplySummary>>(emptyList())
    val autoReplyLogs: StateFlow<List<AutoReplySummary>> = _autoReplyLogs.asStateFlow()

    fun setListenerConnected(connected: Boolean) {
        _isListenerConnected.value = connected
    }

    fun isNotificationAccessEnabled(context: Context): Boolean {
        if (_isListenerConnected.value) return true
        return runCatching {
            context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)
        }.getOrDefault(false)
    }

    internal fun recordIncoming(msg: IncomingChatMessage) {
        pruneExpired()
        recentMessages[msg.key] = msg
        recordConversationLine(
            senderName = msg.senderName,
            speaker = msg.senderName,
            text = msg.messageText
        )
    }

    internal fun recordOutgoingContext(senderName: String, text: String) {
        recordConversationLine(
            senderName = senderName,
            speaker = "Bondhu (Rohan)",
            text = text
        )
    }

    private fun recordConversationLine(
        senderName: String,
        speaker: String,
        text: String
    ) {
        val cleanSender = normalizeHistoryKey(senderName)
        val cleanText = text.trim()
        if (cleanSender.isEmpty() || cleanText.isEmpty()) return
        val now = System.currentTimeMillis()
        synchronized(historyLock) {
            val current = conversationHistoryBySender[cleanSender].orEmpty()
                .filter { now - it.timestampMs <= CACHE_TTL_MS }
            val last = current.lastOrNull()
            if (last != null && last.speaker == speaker && last.text == cleanText) {
                return
            }
            conversationHistoryBySender[cleanSender] = (current + ConversationTurnRecord(speaker, cleanText, now))
                .takeLast(MAX_CONVERSATION_HISTORY)
        }
    }

    internal fun getConversationHistory(senderName: String): List<String> {
        val cleanSender = normalizeHistoryKey(senderName)
        if (cleanSender.isEmpty()) return emptyList()
        val now = System.currentTimeMillis()
        synchronized(historyLock) {
            val exact = conversationHistoryBySender[cleanSender].orEmpty()
                .filter { now - it.timestampMs <= CACHE_TTL_MS }
            if (exact.isNotEmpty()) {
                return exact.map { "${it.speaker}: ${it.text}" }
            }
            // Fallback fuzzy match when phone contact display name differs from chat profile name
            val fuzzyKey = conversationHistoryBySender.keys.firstOrNull { key ->
                FriendNameMatcher.scoreMatch(senderName, key) >= 62
            } ?: return emptyList()
            return conversationHistoryBySender[fuzzyKey].orEmpty()
                .filter { now - it.timestampMs <= CACHE_TTL_MS }
                .map { "${it.speaker}: ${it.text}" }
        }
    }

    private fun normalizeHistoryKey(senderName: String): String =
        senderName.trim().lowercase(Locale.getDefault())

    internal fun findRecentFriend(
        friendQuery: String,
        preferredPackages: Set<String>? = null
    ): IncomingChatMessage? {
        pruneExpired()
        val now = System.currentTimeMillis()
        val candidates = recentMessages.values
            .filter { now - it.timestampMs <= CACHE_TTL_MS }
            .filter { preferredPackages.isNullOrEmpty() || it.packageName in preferredPackages }
            .mapNotNull { msg ->
                val score = FriendNameMatcher.scoreMatch(msg.senderName, friendQuery)
                if (score >= 60) msg to score else null
            }
        return candidates
            .sortedWith(compareByDescending<Pair<IncomingChatMessage, Int>> { it.second }.thenByDescending { it.first.timestampMs })
            .firstOrNull()
            ?.first
    }

    internal fun sendReply(
        context: Context,
        message: IncomingChatMessage,
        replyText: String
    ): Boolean {
        val cleanReply = replyText.trim()
        if (cleanReply.isEmpty() || message.remoteInputs.isEmpty()) return false
        return runCatching {
            val fillInIntent = Intent().apply {
                addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
            }
            val results = Bundle()
            for (input in message.remoteInputs) {
                results.putCharSequence(input.resultKey, cleanReply)
            }
            RemoteInput.addResultsToIntent(message.remoteInputs, fillInIntent, results)
            message.replyAction.actionIntent.send(context, 0, fillInIntent)
            recordOutgoingContext(message.senderName, cleanReply)
            true
        }.onFailure { e ->
            Log.w(TAG, "Failed to send RemoteInput reply to ${message.senderName}", e)
        }.getOrDefault(false)
    }

    internal fun recordAutoReplyEvent(summary: AutoReplySummary) {
        _autoReplyLogs.value = (listOf(summary) + _autoReplyLogs.value).take(MAX_LOG_HISTORY)
        if (summary.status == AutoReplyStatus.SENT || summary.status == AutoReplyStatus.FAILED) {
            _autoReplyEvents.tryEmit(summary)
        }
    }

    fun clearLogs() {
        _autoReplyLogs.value = emptyList()
    }

    private fun pruneExpired() {
        val cutoff = System.currentTimeMillis() - CACHE_TTL_MS
        recentMessages.entries.removeIf { it.value.timestampMs < cutoff }
    }
}
