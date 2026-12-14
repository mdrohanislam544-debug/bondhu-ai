package com.example.control

import android.content.Context
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

private const val CACHE_TTL_MS = 2 * 60 * 60 * 1000L
private const val MAX_LOG_HISTORY = 25
private const val MAX_CONVERSATION_HISTORY = 8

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
    private val conversationHistoryBySender = ConcurrentHashMap<String, List<ConversationTurnRecord>>()
    private val historyLock = Any()

    private val _isListenerConnected = MutableStateFlow(false)
    val isListenerConnected: StateFlow<Boolean> = _isListenerConnected.asStateFlow()

    private val _autoReplyEvents = MutableSharedFlow<AutoReplySummary>(extraBufferCapacity = 16)
    val autoReplyEvents: SharedFlow<AutoReplySummary> = _autoReplyEvents.asSharedFlow()

    private val _autoReplyLogs = MutableStateFlow<List<AutoReplySummary>>(emptyList())
    val autoReplyLogs: StateFlow<List<AutoReplySummary>> = _autoReplyLogs.asStateFlow()

    @Suppress("UNUSED_PARAMETER")
    fun isNotificationAccessEnabled(context: Context): Boolean = false

    internal fun recordOutgoingContext(senderName: String, text: String) {
        val cleanSender = normalizeHistoryKey(senderName)
        val cleanText = text.trim()
        if (cleanSender.isEmpty() || cleanText.isEmpty()) return
        val now = System.currentTimeMillis()
        synchronized(historyLock) {
            val current = conversationHistoryBySender[cleanSender].orEmpty()
                .filter { now - it.timestampMs <= CACHE_TTL_MS }
            val last = current.lastOrNull()
            if (last != null && last.speaker == "Bondhu (Rohan)" && last.text == cleanText) {
                return
            }
            conversationHistoryBySender[cleanSender] = (current + ConversationTurnRecord("Bondhu (Rohan)", cleanText, now))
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

    internal fun recordAutoReplyEvent(summary: AutoReplySummary) {
        _autoReplyLogs.value = (listOf(summary) + _autoReplyLogs.value).take(MAX_LOG_HISTORY)
        if (summary.status == AutoReplyStatus.SENT || summary.status == AutoReplyStatus.FAILED) {
            _autoReplyEvents.tryEmit(summary)
        }
    }

    fun clearLogs() {
        _autoReplyLogs.value = emptyList()
    }
}
