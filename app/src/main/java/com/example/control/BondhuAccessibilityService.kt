package com.example.control

import android.content.Context
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Play-Protect Safe Edition: System-wide screen automation is disabled.
 * Bondhu uses safe Android intents (App launch, Chrome, Photo Picker, Clipboard, Maps, Dialer).
 */
enum class ChatAutomationStage {
    OPEN_CHAT_OR_SEARCH,
    SEARCH_FRIEND,
    PICK_SEARCH_RESULT,
    WAIT_FOR_CHAT_OPEN,
    TYPE_AND_SEND,
    CLICK_SEND
}

sealed interface AutomationTask {
    val durationMs: Long
    val createdAtMs: Long
    var activatedAtMs: Long
    val beforeActivateAction: (() -> Unit)?
}

object AccessibilityAutomationBridge {
    private val _isServiceConnected = MutableStateFlow(false)
    val isServiceConnected: StateFlow<Boolean> = _isServiceConnected.asStateFlow()

    private val _returnedFromTask = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val returnedFromTask: SharedFlow<String> = _returnedFromTask.asSharedFlow()

    @Suppress("UNUSED_PARAMETER")
    fun isEnabled(context: Context): Boolean = false

    @Suppress("UNUSED_PARAMETER")
    fun enqueue(task: AutomationTask): Boolean = false

    @Suppress("UNUSED_PARAMETER")
    fun enqueueBatch(tasks: List<AutomationTask>, clearExisting: Boolean = true): Boolean = false
}
