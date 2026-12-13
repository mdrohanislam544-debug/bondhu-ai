package com.example.control

import android.accessibilityservice.AccessibilityButtonController
import android.accessibilityservice.AccessibilityService
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.ai.FiverrAutoFillSessionStore
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

private const val TAG = "BondhuAccessibility"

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

    fun effectiveExpiresAtMs(): Long {
        val anchor = if (activatedAtMs > 0L) activatedAtMs else createdAtMs
        return anchor + durationMs
    }

    data class ToggleSwitchSetting(
        val keywords: List<String>,
        val desiredOn: Boolean?,
        val returnBackAfter: Boolean = true,
        override val durationMs: Long = 6_500L,
        override val createdAtMs: Long = System.currentTimeMillis(),
        override var activatedAtMs: Long = 0L,
        override val beforeActivateAction: (() -> Unit)? = null
    ) : AutomationTask

    data class ClickText(
        val query: String,
        val returnBackAfter: Boolean = false,
        override val durationMs: Long = 4_500L,
        override val createdAtMs: Long = System.currentTimeMillis(),
        override var activatedAtMs: Long = 0L,
        override val beforeActivateAction: (() -> Unit)? = null
    ) : AutomationTask

    data class PlayFirstYouTubeVideo(
        val query: String,
        var readyToSearchAtMs: Long = System.currentTimeMillis() + 950L,
        var scrollAttempts: Int = 0,
        override val durationMs: Long = 14_000L,
        override val createdAtMs: Long = System.currentTimeMillis(),
        override var activatedAtMs: Long = 0L,
        override val beforeActivateAction: (() -> Unit)? = null
    ) : AutomationTask

    data class PerformGlobal(
        val globalAction: Int,
        override val durationMs: Long = 2_000L,
        override val createdAtMs: Long = System.currentTimeMillis(),
        override var activatedAtMs: Long = 0L,
        override val beforeActivateAction: (() -> Unit)? = null
    ) : AutomationTask

    data class ScrollScreen(
        val forward: Boolean,
        override val durationMs: Long = 2_500L,
        override val createdAtMs: Long = System.currentTimeMillis(),
        override var activatedAtMs: Long = 0L,
        override val beforeActivateAction: (() -> Unit)? = null
    ) : AutomationTask

    data class TypeText(
        val text: String,
        val sendAfter: Boolean = false,
        val returnBackAfter: Boolean = sendAfter,
        var didType: Boolean = false,
        override val durationMs: Long = 5_500L,
        override val createdAtMs: Long = System.currentTimeMillis(),
        override var activatedAtMs: Long = 0L,
        override val beforeActivateAction: (() -> Unit)? = null
    ) : AutomationTask

    data class SendChatMessage(
        val targetPackages: Set<String>,
        val friendName: String,
        val messageText: String,
        val returnBackAfter: Boolean = true,
        var stage: ChatAutomationStage = ChatAutomationStage.OPEN_CHAT_OR_SEARCH,
        var searchScrollAttempts: Int = 0,
        var wrongChatBackAttempts: Int = 0,
        override val durationMs: Long = 24_000L,
        override val createdAtMs: Long = System.currentTimeMillis(),
        override var activatedAtMs: Long = 0L,
        override val beforeActivateAction: (() -> Unit)? = null
    ) : AutomationTask

    data class SendFromDeepLink(
        val targetPackages: Set<String>,
        val friendName: String,
        val messageText: String,
        val returnBackAfter: Boolean = true,
        var confirmedTyped: Boolean = false,
        override val durationMs: Long = 14_000L,
        override val createdAtMs: Long = System.currentTimeMillis(),
        override var activatedAtMs: Long = 0L,
        override val beforeActivateAction: (() -> Unit)? = null
    ) : AutomationTask

    data class ReturnToBondhuApp(
        override val durationMs: Long = 2_500L,
        override val createdAtMs: Long = System.currentTimeMillis(),
        override var activatedAtMs: Long = 0L,
        override val beforeActivateAction: (() -> Unit)? = null
    ) : AutomationTask

    data class AutoFillFiverr(
        val title: String?,
        val titleWithoutIWill: String? = null,
        val tags: List<String>,
        val description: String?,
        val fallbackMessage: String,
        val isGigPack: Boolean = !title.isNullOrBlank() || tags.isNotEmpty() || !description.isNullOrBlank(),
        val filledFieldKeys: MutableSet<String> = mutableSetOf(),
        var nextTagIndex: Int = 0,
        var navAttemptCount: Int = 0,
        override val durationMs: Long = 90_000L,
        override val createdAtMs: Long = System.currentTimeMillis(),
        override var activatedAtMs: Long = 0L,
        override val beforeActivateAction: (() -> Unit)? = null
    ) : AutomationTask
}

object AccessibilityAutomationBridge {
    private val _isServiceConnected = MutableStateFlow(false)
    val isServiceConnected: StateFlow<Boolean> = _isServiceConnected.asStateFlow()

    private val _returnedFromTask = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val returnedFromTask: SharedFlow<String> = _returnedFromTask.asSharedFlow()

    private val lock = Any()
    private val taskQueue = ArrayDeque<AutomationTask>()

    @Volatile
    private var activeService: BondhuAccessibilityService? = null

    fun attachService(service: BondhuAccessibilityService) {
        activeService = service
        _isServiceConnected.value = true
    }

    fun detachService(service: BondhuAccessibilityService) {
        if (activeService === service) {
            activeService = null
        }
        _isServiceConnected.value = false
    }

    fun isEnabled(context: Context): Boolean {
        if (_isServiceConnected.value && activeService != null) return true
        return runCatching {
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ).orEmpty()
            val expected = "${context.packageName}/${BondhuAccessibilityService::class.java.name}"
            val shortExpected = "${context.packageName}/.control.BondhuAccessibilityService"
            enabledServices.contains(expected, ignoreCase = true) ||
                enabledServices.contains(shortExpected, ignoreCase = true)
        }.getOrDefault(false)
    }

    fun enqueue(task: AutomationTask): Boolean {
        return enqueueBatch(listOf(task), clearExisting = true)
    }

    fun enqueueBatch(tasks: List<AutomationTask>, clearExisting: Boolean = true): Boolean {
        val service = activeService ?: return false
        if (tasks.isEmpty()) return false
        val firstTaskToActivate: AutomationTask
        synchronized(lock) {
            if (clearExisting) {
                taskQueue.clear()
            }
            tasks.forEach { taskQueue.addLast(it) }
            val head = taskQueue.first()
            if (head.activatedAtMs == 0L) {
                head.activatedAtMs = System.currentTimeMillis()
            }
            firstTaskToActivate = head
        }
        if (firstTaskToActivate is AutomationTask.PlayFirstYouTubeVideo) {
            firstTaskToActivate.readyToSearchAtMs = System.currentTimeMillis() + 950L
        }
        firstTaskToActivate.beforeActivateAction?.let { action ->
            runCatching { action.invoke() }
        }
        service.scheduleTaskEvaluation(delayMs = 250L)
        return true
    }

    internal fun consumePendingTask(): AutomationTask? {
        val nextPreLaunch: AutomationTask?
        val current: AutomationTask?
        synchronized(lock) {
            val now = System.currentTimeMillis()
            while (taskQueue.isNotEmpty() && now > taskQueue.first().effectiveExpiresAtMs()) {
                val expired = taskQueue.removeFirst()
                Log.w(TAG, "Expired queued accessibility task: ${expired::class.simpleName}")
            }
            val head = taskQueue.firstOrNull()
            if (head != null && head.activatedAtMs == 0L) {
                head.activatedAtMs = now
                if (head is AutomationTask.PlayFirstYouTubeVideo) {
                    head.readyToSearchAtMs = now + 950L
                }
                nextPreLaunch = head
            } else {
                nextPreLaunch = null
            }
            current = head
        }
        nextPreLaunch?.beforeActivateAction?.let { action ->
            runCatching { action.invoke() }
        }
        return current
    }

    internal fun hasQueuedFollowUp(): Boolean = synchronized(lock) {
        taskQueue.size > 1
    }

    internal fun markTaskDone(completedNotice: String? = null) {
        val nextTaskToActivate: AutomationTask?
        synchronized(lock) {
            if (taskQueue.isNotEmpty()) {
                taskQueue.removeFirst()
            }
            val next = taskQueue.firstOrNull()
            if (next != null && next.activatedAtMs == 0L) {
                next.activatedAtMs = System.currentTimeMillis()
                nextTaskToActivate = next
            } else {
                nextTaskToActivate = null
            }
        }
        if (!completedNotice.isNullOrBlank()) {
            _returnedFromTask.tryEmit(completedNotice)
        }
        if (nextTaskToActivate != null) {
            val service = activeService
            service?.scheduleFollowUpActivation(nextTaskToActivate)
        }
    }
}

class BondhuAccessibilityService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private val evaluateRunnable = Runnable { processPendingTask() }
    private var accessibilityBtnCallback: Any? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        AccessibilityAutomationBridge.attachService(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val cb = object : AccessibilityButtonController.AccessibilityButtonCallback() {
                    override fun onClicked(controller: AccessibilityButtonController?) {
                        triggerQuickFiverrAutoFillFromOverlay()
                    }
                }
                accessibilityBtnCallback = cb
                accessibilityButtonController.registerAccessibilityButtonCallback(cb, handler)
            }
        }
        Log.d(TAG, "BondhuAccessibilityService connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (AccessibilityAutomationBridge.consumePendingTask() != null) {
            scheduleTaskEvaluation(delayMs = 220L)
        }
    }

    override fun onInterrupt() {
        handler.removeCallbacks(evaluateRunnable)
    }

    override fun onDestroy() {
        handler.removeCallbacks(evaluateRunnable)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            (accessibilityBtnCallback as? AccessibilityButtonController.AccessibilityButtonCallback)?.let { cb ->
                runCatching { accessibilityButtonController.unregisterAccessibilityButtonCallback(cb) }
            }
        }
        accessibilityBtnCallback = null
        AccessibilityAutomationBridge.detachService(this)
        super.onDestroy()
    }

    private fun triggerQuickFiverrAutoFillFromOverlay() {
        val sessionPack = FiverrAutoFillSessionStore.latestPack
        if (sessionPack != null) {
            AccessibilityAutomationBridge.enqueue(
                AutomationTask.AutoFillFiverr(
                    title = sessionPack.title,
                    titleWithoutIWill = sessionPack.titleWithoutIWill,
                    tags = sessionPack.tags,
                    description = sessionPack.description,
                    fallbackMessage = sessionPack.primaryPasteText,
                    isGigPack = sessionPack.isGigPack
                )
            )
            return
        }
        val clipText = runCatching {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()?.trim()
        }.getOrNull().orEmpty()
        if (clipText.isNotBlank()) {
            AccessibilityAutomationBridge.enqueue(
                AutomationTask.AutoFillFiverr(
                    title = null,
                    titleWithoutIWill = null,
                    tags = emptyList(),
                    description = null,
                    fallbackMessage = clipText,
                    isGigPack = false
                )
            )
        }
    }

    internal fun scheduleTaskEvaluation(delayMs: Long) {
        handler.removeCallbacks(evaluateRunnable)
        handler.postDelayed(evaluateRunnable, delayMs)
    }

    internal fun scheduleFollowUpActivation(nextTask: AutomationTask) {
        handler.postDelayed({
            nextTask.activatedAtMs = System.currentTimeMillis()
            if (nextTask is AutomationTask.PlayFirstYouTubeVideo) {
                nextTask.readyToSearchAtMs = nextTask.activatedAtMs + 950L
            }
            nextTask.beforeActivateAction?.let { action ->
                runCatching { action.invoke() }
            }
            scheduleTaskEvaluation(delayMs = 520L)
        }, 420L)
    }

    private fun bringBondhuAppToFront(delayMs: Long = 800L, completionNotice: String? = null) {
        handler.postDelayed({
            val launchIntent = packageManager.getLaunchIntentForPackage(packageName)?.apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                )
            }
            val launched = launchIntent != null && runCatching {
                startActivity(launchIntent)
                true
            }.getOrDefault(false)

            if (!launched) {
                performGlobalAction(GLOBAL_ACTION_BACK)
            }
            if (!completionNotice.isNullOrBlank()) {
                handler.postDelayed({
                    AccessibilityAutomationBridge.markTaskDone(completionNotice)
                }, 350L)
            }
        }, delayMs)
    }

    private fun processPendingTask() {
        val task = AccessibilityAutomationBridge.consumePendingTask() ?: return

        when (task) {
            is AutomationTask.ReturnToBondhuApp -> {
                AccessibilityAutomationBridge.markTaskDone()
                bringBondhuAppToFront(delayMs = 60L)
            }

            is AutomationTask.PerformGlobal -> {
                AccessibilityAutomationBridge.markTaskDone()
                performGlobalAction(task.globalAction)
            }

            is AutomationTask.ScrollScreen -> {
                val root = rootInActiveWindow
                val scrolled = if (root != null) {
                    val scrollable = findFirstScrollable(root)
                    val action = if (task.forward) {
                        AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                    } else {
                        AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
                    }
                    scrollable?.performAction(action) == true
                } else {
                    false
                }
                if (scrolled) {
                    AccessibilityAutomationBridge.markTaskDone()
                } else if (System.currentTimeMillis() < task.effectiveExpiresAtMs()) {
                    scheduleTaskEvaluation(350L)
                }
            }

            is AutomationTask.TypeText -> {
                handleTypeTextTask(task)
            }

            is AutomationTask.ClickText -> {
                val root = rootInActiveWindow
                val target = if (root != null) findNodeByText(root, task.query) else null
                if (target != null && clickNodeOrAncestor(target)) {
                    AccessibilityAutomationBridge.markTaskDone()
                    if (task.returnBackAfter) {
                        bringBondhuAppToFront(
                            delayMs = 750L,
                            completionNotice = "কাজ শেষ।"
                        )
                    }
                } else if (System.currentTimeMillis() < task.effectiveExpiresAtMs()) {
                    scheduleTaskEvaluation(400L)
                }
            }

            is AutomationTask.PlayFirstYouTubeVideo -> {
                handlePlayFirstYouTubeVideoTask(task)
            }

            is AutomationTask.ToggleSwitchSetting -> {
                val root = rootInActiveWindow
                if (root == null) {
                    if (System.currentTimeMillis() < task.effectiveExpiresAtMs()) {
                        scheduleTaskEvaluation(350L)
                    }
                    return
                }
                val currentPkg = root.packageName?.toString().orEmpty()
                if (currentPkg == packageName) {
                    if (System.currentTimeMillis() < task.effectiveExpiresAtMs()) {
                        scheduleTaskEvaluation(300L)
                    }
                    return
                }

                val handled = tryToggleSettingSwitch(root, task.keywords, task.desiredOn)
                if (handled) {
                    AccessibilityAutomationBridge.markTaskDone()
                    if (task.returnBackAfter) {
                        bringBondhuAppToFront(
                            delayMs = 780L,
                            completionNotice = "সেটিংস শেষ।"
                        )
                    }
                } else if (System.currentTimeMillis() < task.effectiveExpiresAtMs()) {
                    scheduleTaskEvaluation(380L)
                }
            }

            is AutomationTask.SendChatMessage -> {
                handleSendChatMessageTask(task)
            }

            is AutomationTask.SendFromDeepLink -> {
                handleSendFromDeepLinkTask(task)
            }

            is AutomationTask.AutoFillFiverr -> {
                handleAutoFillFiverrTask(task)
            }
        }
    }

    private fun handlePlayFirstYouTubeVideoTask(task: AutomationTask.PlayFirstYouTubeVideo) {
        val now = System.currentTimeMillis()
        if (now < task.readyToSearchAtMs) {
            scheduleTaskEvaluation(delayMs = (task.readyToSearchAtMs - now).coerceIn(150L, 600L))
            return
        }
        val root = rootInActiveWindow
        if (root == null) {
            if (now < task.effectiveExpiresAtMs()) scheduleTaskEvaluation(380L)
            return
        }
        val currentPkg = root.packageName?.toString().orEmpty()
        if (currentPkg != "com.google.android.youtube") {
            if (now < task.effectiveExpiresAtMs()) scheduleTaskEvaluation(420L)
            return
        }

        val rootRect = Rect()
        root.getBoundsInScreen(rootRect)
        val screenHeight = rootRect.height().coerceAtLeast(1000)
        val minTop = rootRect.top + (screenHeight * 0.16f).toInt()
        val maxBottom = rootRect.top + (screenHeight * 0.89f).toInt()

        val nodes = collectNodes(root)
        val rect = Rect()
        val videoDurationRegex = Regex("\\b\\d{1,2}:\\d{2}\\b")
        val videoMetadataKeywords = listOf(
            "views", "view", "ago", "minutes", "seconds", "hours",
            "মিনিট", "সেকেন্ড", "ঘণ্টা", "ভিউ", "আগে", "play video"
        )
        val excludedUiTerms = listOf(
            "search", "navigate up", "filters", "voice search", "clear", "cast",
            "shorts", "sponsored", "ad ", "promoted", "watch later", "share",
            "add to queue", "more actions", "subscribe", "playlist"
        )

        val candidates = nodes.mapNotNull { node ->
            if (!node.isEnabled) return@mapNotNull null
            if (!node.isClickable && node.parent?.isClickable != true) return@mapNotNull null
            node.getBoundsInScreen(rect)
            if (rect.top < minTop || rect.bottom > maxBottom) return@mapNotNull null
            if (rect.width() < (rootRect.width() * 0.35f) || rect.height() < 80) return@mapNotNull null

            val combined = "${nodeLabel(node)} ${collectSubtreeText(node)}".trim()
            if (combined.length < 10) return@mapNotNull null
            val lower = combined.lowercase(Locale.getDefault())
            if (excludedUiTerms.any { lower == it || lower.startsWith("$it ") || (it == "sponsored" && lower.contains("sponsored")) }) {
                return@mapNotNull null
            }
            if (lower.contains("#shorts") || lower == "shorts") return@mapNotNull null

            val hasDuration = videoDurationRegex.containsMatchIn(lower)
            val hasMeta = videoMetadataKeywords.any { lower.contains(it) }
            val queryMatched = FriendNameMatcher.scoreMatch(combined, task.query) >= 60

            val score = buildVideoCandidateScore(
                hasDuration = hasDuration,
                hasMeta = hasMeta,
                queryMatched = queryMatched,
                isLargeCard = rect.height() >= 160 && rect.width() >= (rootRect.width() * 0.65f),
                textLength = combined.length,
                topPos = rect.top
            )
            if (score >= 40) Triple(node, score, rect.top) else null
        }

        val bestCandidate = candidates
            .sortedWith(compareBy<Triple<AccessibilityNodeInfo, Int, Int>> { it.third }.thenByDescending { it.second })
            .firstOrNull { (_, score, _) -> score >= 50 }
            ?: candidates.maxByOrNull { it.second }

        if (bestCandidate != null && clickNodeOrAncestor(bestCandidate.first)) {
            AccessibilityAutomationBridge.markTaskDone("ইউটিউবে '${task.query}' প্লে করেছি।")
            return
        }

        if (task.scrollAttempts < 1 && now < task.effectiveExpiresAtMs()) {
            val scrollable = findFirstScrollable(root)
            if (scrollable?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) == true) {
                task.scrollAttempts++
                scheduleTaskEvaluation(550L)
                return
            }
        }

        if (now < task.effectiveExpiresAtMs()) {
            scheduleTaskEvaluation(420L)
        } else {
            AccessibilityAutomationBridge.markTaskDone()
        }
    }

    private fun buildVideoCandidateScore(
        hasDuration: Boolean,
        hasMeta: Boolean,
        queryMatched: Boolean,
        isLargeCard: Boolean,
        textLength: Int,
        topPos: Int
    ): Int {
        var score = 0
        if (hasDuration) score += 45
        if (hasMeta) score += 35
        if (queryMatched) score += 30
        if (isLargeCard) score += 20
        if (textLength >= 20) score += 10
        if (topPos < 900) score += 10
        return score
    }

    private fun handleSendFromDeepLinkTask(task: AutomationTask.SendFromDeepLink) {
        val root = rootInActiveWindow
        val now = System.currentTimeMillis()
        if (root == null) {
            if (now < task.effectiveExpiresAtMs()) scheduleTaskEvaluation(320L)
            return
        }
        val currentPkg = root.packageName?.toString().orEmpty()
        if (currentPkg == packageName || currentPkg == "android" || currentPkg.isBlank()) {
            if (now < task.effectiveExpiresAtMs()) scheduleTaskEvaluation(320L)
            return
        }
        if (task.targetPackages.isNotEmpty() && currentPkg !in task.targetPackages) {
            if (now < task.effectiveExpiresAtMs()) scheduleTaskEvaluation(350L)
            return
        }

        val composer = findChatInputBox(root)
        if (composer != null && !task.confirmedTyped) {
            val currentText = composer.text?.toString().orEmpty().trim()
            if (currentText.isEmpty()) {
                setNodeText(composer, task.messageText)
                task.confirmedTyped = true
                scheduleTaskEvaluation(280L)
                return
            }
            task.confirmedTyped = true
        }

        val sendBtn = findSendButton(root)
        if (sendBtn != null && clickNodeOrAncestor(sendBtn)) {
            val hasMore = AccessibilityAutomationBridge.hasQueuedFollowUp()
            AccessibilityAutomationBridge.markTaskDone(
                if (hasMore) "${task.friendName}-কে কথা শুরু করার মেসেজ পাঠিয়েছি।" else null
            )
            if (!hasMore && task.returnBackAfter) {
                bringBondhuAppToFront(
                    delayMs = 850L,
                    completionNotice = "${task.friendName}-কে মেসেজ পাঠিয়েছি।"
                )
            }
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && composer != null) {
            if (composer.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)) {
                val hasMore = AccessibilityAutomationBridge.hasQueuedFollowUp()
                AccessibilityAutomationBridge.markTaskDone(
                    if (hasMore) "${task.friendName}-কে কথা শুরু করার মেসেজ পাঠিয়েছি।" else null
                )
                if (!hasMore && task.returnBackAfter) {
                    bringBondhuAppToFront(
                        delayMs = 850L,
                        completionNotice = "${task.friendName}-কে মেসেজ পাঠিয়েছি।"
                    )
                }
                return
            }
        }

        if (now < task.effectiveExpiresAtMs()) {
            scheduleTaskEvaluation(320L)
        } else {
            AccessibilityAutomationBridge.markTaskDone()
        }
    }

    private fun handleTypeTextTask(task: AutomationTask.TypeText) {
        val root = rootInActiveWindow
        val now = System.currentTimeMillis()
        if (root == null) {
            if (now < task.effectiveExpiresAtMs()) scheduleTaskEvaluation(300L)
            return
        }

        if (!task.didType) {
            val composer = findChatInputBox(root) ?: findEditableNode(root)
            if (composer != null) {
                setNodeText(composer, task.text)
                if (!task.sendAfter) {
                    AccessibilityAutomationBridge.markTaskDone()
                    return
                }
                task.didType = true
                scheduleTaskEvaluation(320L)
            } else if (now < task.effectiveExpiresAtMs()) {
                scheduleTaskEvaluation(350L)
            }
            return
        }

        val sendBtn = findSendButton(root)
        if (sendBtn != null && clickNodeOrAncestor(sendBtn)) {
            AccessibilityAutomationBridge.markTaskDone()
            if (task.returnBackAfter) {
                bringBondhuAppToFront(
                    delayMs = 850L,
                    completionNotice = "মেসেজ পাঠিয়েছি।"
                )
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val composer = findChatInputBox(root) ?: findEditableNode(root)
            if (composer?.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id) == true) {
                AccessibilityAutomationBridge.markTaskDone()
                if (task.returnBackAfter) {
                    bringBondhuAppToFront(
                        delayMs = 850L,
                        completionNotice = "মেসেজ পাঠিয়েছি।"
                    )
                }
            } else if (now < task.effectiveExpiresAtMs()) {
                scheduleTaskEvaluation(350L)
            }
        } else if (now < task.effectiveExpiresAtMs()) {
            scheduleTaskEvaluation(350L)
        }
    }

    private fun handleAutoFillFiverrTask(task: AutomationTask.AutoFillFiverr) {
        val root = rootInActiveWindow
        val now = System.currentTimeMillis()
        if (root == null) {
            if (now < task.effectiveExpiresAtMs()) scheduleTaskEvaluation(420L)
            return
        }
        val currentPkg = root.packageName?.toString().orEmpty()
        if (currentPkg == packageName || currentPkg == "android" || currentPkg.isBlank()) {
            if (now < task.effectiveExpiresAtMs()) scheduleTaskEvaluation(420L)
            return
        }

        val editableNodes = collectNodes(root).filter { node ->
            if (!node.isEditable || !node.isEnabled) return@filter false
            val id = node.viewIdResourceName?.lowercase(Locale.US).orEmpty()
            val hint = getHintTextLower(node)
            val isBrowserUrlBar = id.contains("url_bar") ||
                id.contains("omnibox") ||
                id.contains("location_bar") ||
                id.contains("search_box_text") ||
                hint.contains("search or type url") ||
                hint.contains("search or type web address")
            !isBrowserUrlBar
        }

        if (editableNodes.isEmpty()) {
            // If inside Fiverr native app on Categories/Home for a client reply, jump to Inbox tab automatically
            if (currentPkg == "com.fiverr.fiverr" && !task.isGigPack && task.navAttemptCount < 2) {
                val inboxNode = findNodeByText(root, "Inbox")
                if (inboxNode != null && clickNodeOrAncestor(inboxNode)) {
                    task.navAttemptCount++
                    scheduleTaskEvaluation(950L)
                    return
                }
            }
            if (now < task.effectiveExpiresAtMs()) {
                scheduleTaskEvaluation(550L)
            } else {
                AccessibilityAutomationBridge.markTaskDone()
            }
            return
        }

        val rootTextLower = collectSubtreeText(root).lowercase(Locale.getDefault())
        var filledAnyNow = false
        for (node in editableNodes) {
            val contextHint = buildString {
                append(node.viewIdResourceName.orEmpty())
                append(' ')
                append(getHintTextLower(node))
                append(' ')
                append(node.contentDescription?.toString().orEmpty())
                append(' ')
                node.parent?.let { append(collectSubtreeText(it)) }
            }.lowercase(Locale.getDefault())

            when {
                task.title != null &&
                    !task.filledFieldKeys.contains("title") &&
                    (contextHint.contains("title") || contextHint.contains("i will") || contextHint.contains("do something")) -> {
                    val hasSeparateIWill = rootTextLower.contains("i will") &&
                        !contextHint.contains("placeholder") &&
                        !getHintTextLower(node).startsWith("i will")
                    val value = if (hasSeparateIWill && !task.titleWithoutIWill.isNullOrBlank()) {
                        task.titleWithoutIWill
                    } else {
                        task.title
                    }
                    setBrowserOrNativeText(node, value, currentPkg)
                    task.filledFieldKeys.add("title")
                    filledAnyNow = true
                }
                task.tags.isNotEmpty() &&
                    !task.filledFieldKeys.contains("tags") &&
                    (contextHint.contains("tag") || contextHint.contains("keyword")) -> {
                    val isBrowser = isBrowserPackage(currentPkg)
                    if (isBrowser && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && task.nextTagIndex < task.tags.size) {
                        val singleTag = task.tags[task.nextTagIndex]
                        setBrowserOrNativeText(node, singleTag, currentPkg)
                        node.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
                        task.nextTagIndex++
                        if (task.nextTagIndex >= task.tags.size) {
                            task.filledFieldKeys.add("tags")
                        }
                    } else {
                        setBrowserOrNativeText(node, task.tags.joinToString(", "), currentPkg)
                        task.filledFieldKeys.add("tags")
                    }
                    filledAnyNow = true
                }
                task.description != null &&
                    !task.filledFieldKeys.contains("desc") &&
                    (contextHint.contains("description") || contextHint.contains("about") || contextHint.contains("briefly")) -> {
                    setBrowserOrNativeText(node, task.description, currentPkg)
                    task.filledFieldKeys.add("desc")
                    filledAnyNow = true
                }
                !task.filledFieldKeys.contains("msg") &&
                    (contextHint.contains("message") ||
                        contextHint.contains("reply") ||
                        contextHint.contains("deliver") ||
                        contextHint.contains("note") ||
                        contextHint.contains("type") ||
                        (!task.isGigPack && (editableNodes.size == 1 || node.isFocused))) -> {
                    setBrowserOrNativeText(node, task.fallbackMessage, currentPkg)
                    task.filledFieldKeys.add("msg")
                    filledAnyNow = true
                }
            }
        }

        if (filledAnyNow) {
            val nextClipboardValue = when {
                task.isGigPack && !task.filledFieldKeys.contains("tags") && task.tags.isNotEmpty() ->
                    task.tags.joinToString(", ")
                task.isGigPack && !task.filledFieldKeys.contains("desc") && !task.description.isNullOrBlank() ->
                    task.description
                else -> task.fallbackMessage
            }
            copyToSystemClipboard(nextClipboardValue)
        }

        val allGigFieldsDone = task.isGigPack &&
            (task.title == null || task.filledFieldKeys.contains("title")) &&
            (task.tags.isEmpty() || task.filledFieldKeys.contains("tags")) &&
            (task.description == null || task.filledFieldKeys.contains("desc"))
        val replyDone = !task.isGigPack && task.filledFieldKeys.contains("msg")

        if (allGigFieldsDone || replyDone) {
            AccessibilityAutomationBridge.markTaskDone("ফাইভারে সব লেখা বসিয়ে দিয়েছি!")
        } else if (now < task.effectiveExpiresAtMs()) {
            scheduleTaskEvaluation(if (filledAnyNow) 1_400L else 600L)
        } else {
            AccessibilityAutomationBridge.markTaskDone()
        }
    }

    private fun isBrowserPackage(pkg: String): Boolean {
        val lower = pkg.lowercase(Locale.US)
        return lower.contains("chrome") ||
            lower.contains("browser") ||
            lower.contains("firefox") ||
            lower.contains("opera") ||
            lower.contains("brave") ||
            lower.contains("emmx") ||
            lower.contains("duckduckgo")
    }

    private fun copyToSystemClipboard(text: String) {
        if (text.isBlank()) return
        runCatching {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("Bondhu Fiverr Field", text))
        }
    }

    private fun setBrowserOrNativeText(node: AccessibilityNodeInfo, text: String, currentPkg: String) {
        node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val setOk = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        val isBrowser = isBrowserPackage(currentPkg)
        if (!setOk || isBrowser) {
            runCatching { node.refresh() }
            val currentText = node.text?.toString().orEmpty().trim()
            val prefix = text.trim().take(12)
            if (prefix.isNotEmpty() && !currentText.startsWith(prefix, ignoreCase = true)) {
                copyToSystemClipboard(text)
                node.performAction(AccessibilityNodeInfo.ACTION_PASTE)
            }
        }
    }

    private fun handleSendChatMessageTask(task: AutomationTask.SendChatMessage) {
        val root = rootInActiveWindow
        val now = System.currentTimeMillis()
        if (root == null) {
            if (now < task.effectiveExpiresAtMs()) scheduleTaskEvaluation(350L)
            return
        }
        val currentPkg = root.packageName?.toString().orEmpty()
        if (currentPkg == packageName || currentPkg == "android" || currentPkg.isBlank()) {
            if (now < task.effectiveExpiresAtMs()) scheduleTaskEvaluation(320L)
            return
        }
        if (task.targetPackages.isNotEmpty() && currentPkg !in task.targetPackages) {
            if (now < task.effectiveExpiresAtMs()) scheduleTaskEvaluation(380L)
            return
        }

        when (task.stage) {
            ChatAutomationStage.OPEN_CHAT_OR_SEARCH -> {
                val composer = findChatInputBox(root)
                if (composer != null) {
                    if (isHeaderMatchingFriend(root, task.friendName)) {
                        task.stage = ChatAutomationStage.TYPE_AND_SEND
                        scheduleTaskEvaluation(160L)
                        return
                    }
                    // Currently inside a different friend's chat room — press Back to exit to chat list
                    if (task.wrongChatBackAttempts < 2) {
                        task.wrongChatBackAttempts++
                        performGlobalAction(GLOBAL_ACTION_BACK)
                        scheduleTaskEvaluation(550L)
                        return
                    }
                }

                val directRow = findFriendListRow(root, task.friendName)
                if (directRow != null && clickNodeOrAncestor(directRow)) {
                    task.stage = ChatAutomationStage.WAIT_FOR_CHAT_OPEN
                    scheduleTaskEvaluation(550L)
                    return
                }

                val searchTrigger = findSearchTrigger(root)
                if (searchTrigger != null && clickNodeOrAncestor(searchTrigger)) {
                    task.stage = ChatAutomationStage.SEARCH_FRIEND
                    scheduleTaskEvaluation(450L)
                    return
                }

                if (task.searchScrollAttempts < 2) {
                    val scrollable = findFirstScrollable(root)
                    if (scrollable?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) == true) {
                        task.searchScrollAttempts++
                        scheduleTaskEvaluation(500L)
                        return
                    }
                }

                if (now < task.effectiveExpiresAtMs()) {
                    scheduleTaskEvaluation(420L)
                } else {
                    AccessibilityAutomationBridge.markTaskDone()
                }
            }

            ChatAutomationStage.SEARCH_FRIEND -> {
                val searchInput = findSearchInputBox(root) ?: findEditableNode(root)
                if (searchInput != null) {
                    setNodeText(searchInput, task.friendName)
                    task.stage = ChatAutomationStage.PICK_SEARCH_RESULT
                    scheduleTaskEvaluation(700L)
                } else if (now < task.effectiveExpiresAtMs()) {
                    scheduleTaskEvaluation(350L)
                } else {
                    AccessibilityAutomationBridge.markTaskDone()
                }
            }

            ChatAutomationStage.PICK_SEARCH_RESULT -> {
                val resultRow = findFriendListRow(root, task.friendName)
                if (resultRow != null && clickNodeOrAncestor(resultRow)) {
                    task.stage = ChatAutomationStage.WAIT_FOR_CHAT_OPEN
                    scheduleTaskEvaluation(550L)
                } else if (task.searchScrollAttempts < 3) {
                    val scrollable = findFirstScrollable(root)
                    if (scrollable?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) == true) {
                        task.searchScrollAttempts++
                        scheduleTaskEvaluation(520L)
                    } else if (now < task.effectiveExpiresAtMs()) {
                        scheduleTaskEvaluation(450L)
                    } else {
                        AccessibilityAutomationBridge.markTaskDone()
                    }
                } else if (now < task.effectiveExpiresAtMs()) {
                    scheduleTaskEvaluation(450L)
                } else {
                    AccessibilityAutomationBridge.markTaskDone()
                }
            }

            ChatAutomationStage.WAIT_FOR_CHAT_OPEN -> {
                val composer = findChatInputBox(root)
                if (composer != null) {
                    task.stage = ChatAutomationStage.TYPE_AND_SEND
                    scheduleTaskEvaluation(180L)
                } else if (now < task.effectiveExpiresAtMs()) {
                    scheduleTaskEvaluation(380L)
                } else {
                    AccessibilityAutomationBridge.markTaskDone()
                }
            }

            ChatAutomationStage.TYPE_AND_SEND -> {
                val composer = findChatInputBox(root)
                if (composer != null) {
                    setNodeText(composer, task.messageText)
                    task.stage = ChatAutomationStage.CLICK_SEND
                    scheduleTaskEvaluation(320L)
                } else if (now < task.effectiveExpiresAtMs()) {
                    scheduleTaskEvaluation(350L)
                } else {
                    AccessibilityAutomationBridge.markTaskDone()
                }
            }

            ChatAutomationStage.CLICK_SEND -> {
                val sendBtn = findSendButton(root)
                if (sendBtn != null && clickNodeOrAncestor(sendBtn)) {
                    val hasMore = AccessibilityAutomationBridge.hasQueuedFollowUp()
                    AccessibilityAutomationBridge.markTaskDone(
                        if (hasMore) "${task.friendName}-কে কথা শুরু করার মেসেজ পাঠিয়েছি।" else null
                    )
                    if (!hasMore && task.returnBackAfter) {
                        bringBondhuAppToFront(
                            delayMs = 900L,
                            completionNotice = "${task.friendName}-কে মেসেজ পাঠিয়েছি।"
                        )
                    }
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val composer = findChatInputBox(root)
                    if (composer?.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id) == true) {
                        val hasMore = AccessibilityAutomationBridge.hasQueuedFollowUp()
                        AccessibilityAutomationBridge.markTaskDone(
                            if (hasMore) "${task.friendName}-কে কথা শুরু করার মেসেজ পাঠিয়েছি।" else null
                        )
                        if (!hasMore && task.returnBackAfter) {
                            bringBondhuAppToFront(
                                delayMs = 900L,
                                completionNotice = "${task.friendName}-কে মেসেজ পাঠিয়েছি।"
                            )
                        }
                    } else if (now < task.effectiveExpiresAtMs()) {
                        scheduleTaskEvaluation(350L)
                    } else {
                        AccessibilityAutomationBridge.markTaskDone()
                    }
                } else if (now < task.effectiveExpiresAtMs()) {
                    scheduleTaskEvaluation(350L)
                } else {
                    AccessibilityAutomationBridge.markTaskDone()
                }
            }
        }
    }

    private fun setNodeText(node: AccessibilityNodeInfo, text: String) {
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    private fun isHeaderMatchingFriend(root: AccessibilityNodeInfo, friendName: String): Boolean {
        val cleanQuery = friendName.trim()
        if (cleanQuery.isEmpty()) return false
        val rect = Rect()
        val nodes = collectNodes(root)
        return nodes.any { node ->
            if (node.isEditable) return@any false
            node.getBoundsInScreen(rect)
            val isNearTop = rect.top in 0..380
            val label = nodeLabel(node)
            isNearTop && FriendNameMatcher.scoreMatch(label, cleanQuery) >= 65
        }
    }

    private fun findFriendListRow(root: AccessibilityNodeInfo, friendName: String): AccessibilityNodeInfo? {
        val cleanQuery = friendName.trim()
        if (cleanQuery.isEmpty()) return null
        val nodes = collectNodes(root)
        val rect = Rect()
        val scoredCandidates = nodes.mapNotNull { node ->
            if (node.isEditable) return@mapNotNull null
            val viewId = node.viewIdResourceName?.lowercase(Locale.US).orEmpty()
            if (viewId.contains("search_src") || viewId.contains("search_bar") || viewId.contains("search_plate")) {
                return@mapNotNull null
            }
            node.getBoundsInScreen(rect)
            if (rect.height() <= 0 || rect.width() <= 0) return@mapNotNull null
            val label = nodeLabel(node)
            val score = FriendNameMatcher.scoreMatch(label, cleanQuery)
            if (score >= 60) Triple(node, score, rect.top) else null
        }
        return scoredCandidates
            .sortedWith(compareByDescending<Triple<AccessibilityNodeInfo, Int, Int>> { it.second }.thenByDescending { it.third })
            .firstOrNull()
            ?.first
    }

    private fun findSearchTrigger(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val nodes = collectNodes(root)
        val searchTerms = listOf("search", "খুঁজুন", "সার্চ", "meta ai or search")
        val idTerms = listOf("menuitem_search", "search_bar", "search_button", "search_btn", "search_container", "action_search", "et_search", "tv_search")
        return nodes.firstOrNull { node ->
            val viewId = node.viewIdResourceName?.lowercase(Locale.US).orEmpty()
            val label = "${nodeLabel(node)} ${getHintTextLower(node)}".lowercase(Locale.getDefault())
            (idTerms.any { viewId.contains(it) } || searchTerms.any { label.contains(it) }) &&
                (node.isClickable || node.isEditable || node.parent?.isClickable == true)
        }
    }

    private fun findSearchInputBox(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val nodes = collectNodes(root).filter { it.isEditable }
        return nodes.firstOrNull { node ->
            val id = node.viewIdResourceName?.lowercase(Locale.US).orEmpty()
            val hint = getHintTextLower(node)
            id.contains("search") || hint.contains("search") || hint.contains("খুঁজুন") || hint.contains("সার্চ")
        } ?: nodes.firstOrNull { it.isFocused }
    }

    private fun findChatInputBox(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val editableNodes = collectNodes(root).filter { it.isEditable }
        if (editableNodes.isEmpty()) return null

        val nonSearch = editableNodes.filterNot { node ->
            val id = node.viewIdResourceName?.lowercase(Locale.US).orEmpty()
            val hint = getHintTextLower(node)
            val desc = node.contentDescription?.toString()?.lowercase(Locale.getDefault()).orEmpty()
            id.contains("search") || hint.contains("search") || hint.contains("খুঁজুন") || desc.contains("search")
        }
        val pool = nonSearch.ifEmpty { return null }

        val preferredTerms = listOf("entry", "message", "compose", "chat", "input", "type", "বার্তা", "লিখুন", "মেসেজ")
        val matchingHintOrId = pool.firstOrNull { node ->
            val combined = "${node.viewIdResourceName.orEmpty()} ${getHintTextLower(node)} ${node.contentDescription ?: ""}"
                .lowercase(Locale.getDefault())
            preferredTerms.any { combined.contains(it) }
        }
        if (matchingHintOrId != null) return matchingHintOrId

        val rect = Rect()
        return pool.firstOrNull { it.isFocused } ?: pool.maxByOrNull { node ->
            node.getBoundsInScreen(rect)
            rect.bottom
        }
    }

    private fun findSendButton(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val nodes = collectNodes(root)
        val excluded = listOf("voice", "mic", "audio", "record", "camera", "attach", "emoji", "sticker", "gif", "ভয়েস", "মাইক")
        val sendTerms = listOf("send", "পাঠান", "সেন্ড")
        val sendIds = listOf("send_btn", "btn_send", "send_button", "ib_send", "chat_send", "msg_send", ":id/send")

        val rect = Rect()
        val matches = nodes.filter { node ->
            if (!node.isEnabled) return@filter false
            val viewId = node.viewIdResourceName?.lowercase(Locale.US).orEmpty()
            val label = nodeLabel(node).lowercase(Locale.getDefault())
            if (excluded.any { label.contains(it) || viewId.contains(it) }) return@filter false

            val isSendLabel = sendTerms.any { label == it || label.contains(it) }
            val isSendId = sendIds.any { viewId.contains(it) }
            (isSendLabel || isSendId)
        }

        return matches.maxByOrNull { node ->
            node.getBoundsInScreen(rect)
            var score = rect.bottom
            val label = nodeLabel(node).lowercase(Locale.getDefault())
            if (label == "send" || label == "পাঠান") score += 10_000
            if (node.isClickable) score += 2_000
            score
        }
    }

    private fun getHintTextLower(node: AccessibilityNodeInfo): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            node.hintText?.toString()?.lowercase(Locale.getDefault()).orEmpty()
        } else {
            ""
        }

    private fun tryToggleSettingSwitch(
        root: AccessibilityNodeInfo,
        keywords: List<String>,
        desiredOn: Boolean?
    ): Boolean {
        val allNodes = collectNodes(root)
        val normalizedKeywords = keywords.map { it.lowercase(Locale.getDefault()) }

        for (node in allNodes) {
            if (!node.isCheckable) continue
            val rowText = collectSubtreeText(node.parent ?: node).lowercase(Locale.getDefault())
            val selfText = nodeLabel(node).lowercase(Locale.getDefault())
            val matches = normalizedKeywords.any { kw -> rowText.contains(kw) || selfText.contains(kw) }
            if (matches) {
                val isCurrentlyOn = node.isChecked
                if (desiredOn != null && isCurrentlyOn == desiredOn) {
                    return true
                }
                if (clickNodeOrAncestor(node)) return true
            }
        }

        val switches = allNodes.filter { node ->
            val cls = node.className?.toString().orEmpty()
            node.isCheckable || cls.contains("Switch", ignoreCase = true)
        }
        if (switches.size == 1) {
            val singleSwitch = switches.first()
            val isCurrentlyOn = singleSwitch.isChecked
            if (desiredOn != null && isCurrentlyOn == desiredOn) {
                return true
            }
            return clickNodeOrAncestor(singleSwitch)
        }

        for (node in allNodes) {
            val label = nodeLabel(node).lowercase(Locale.getDefault())
            if (normalizedKeywords.any { label.contains(it) }) {
                val parent = node.parent
                val nearbySwitch = parent?.let { findCheckableDescendant(it) }
                if (nearbySwitch != null) {
                    if (desiredOn != null && nearbySwitch.isChecked == desiredOn) {
                        return true
                    }
                    if (clickNodeOrAncestor(nearbySwitch)) return true
                }
            }
        }
        return false
    }

    private fun collectNodes(root: AccessibilityNodeInfo): List<AccessibilityNodeInfo> {
        val result = mutableListOf<AccessibilityNodeInfo>()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty() && result.size < 320) {
            val current = queue.removeFirst()
            result.add(current)
            for (i in 0 until current.childCount) {
                current.getChild(i)?.let { queue.add(it) }
            }
        }
        return result
    }

    private fun collectSubtreeText(node: AccessibilityNodeInfo): String {
        val sb = StringBuilder()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(node)
        var count = 0
        while (queue.isNotEmpty() && count < 24) {
            val current = queue.removeFirst()
            count++
            val label = nodeLabel(current)
            if (label.isNotBlank()) {
                if (sb.isNotEmpty()) sb.append(' ')
                sb.append(label)
            }
            for (i in 0 until current.childCount) {
                current.getChild(i)?.let { queue.add(it) }
            }
        }
        return sb.toString()
    }

    private fun findCheckableDescendant(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        return collectNodes(root).firstOrNull { it.isCheckable }
    }

    private fun findNodeByText(root: AccessibilityNodeInfo, query: String): AccessibilityNodeInfo? {
        val q = query.trim().lowercase(Locale.getDefault())
        if (q.isEmpty()) return null
        val nodes = collectNodes(root)
        val exact = nodes.firstOrNull { node ->
            val t = node.text?.toString()?.trim()?.lowercase(Locale.getDefault()).orEmpty()
            val d = node.contentDescription?.toString()?.trim()?.lowercase(Locale.getDefault()).orEmpty()
            t == q || d == q
        }
        if (exact != null) return exact
        return nodes.firstOrNull { node ->
            val t = node.text?.toString()?.trim()?.lowercase(Locale.getDefault()).orEmpty()
            val d = node.contentDescription?.toString()?.trim()?.lowercase(Locale.getDefault()).orEmpty()
            t.contains(q) || d.contains(q)
        }
    }

    private fun findFirstScrollable(root: AccessibilityNodeInfo): AccessibilityNodeInfo? =
        collectNodes(root).firstOrNull { it.isScrollable }

    private fun findEditableNode(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val nodes = collectNodes(root)
        return nodes.firstOrNull { it.isEditable && it.isFocused }
            ?: nodes.firstOrNull { it.isEditable }
    }

    private fun clickNodeOrAncestor(node: AccessibilityNodeInfo): Boolean {
        var current: AccessibilityNodeInfo? = node
        var depth = 0
        while (current != null && depth < 5) {
            if (current.isClickable && current.isEnabled) {
                if (current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    return true
                }
            }
            current = current.parent
            depth++
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        } else {
            false
        }
    }

    private fun nodeLabel(node: AccessibilityNodeInfo): String {
        val text = node.text?.toString().orEmpty().trim()
        val desc = node.contentDescription?.toString().orEmpty().trim()
        return listOf(text, desc).filter { it.isNotEmpty() }.joinToString(" ")
    }
}
