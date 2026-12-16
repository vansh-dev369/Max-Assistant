package com.example.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class MaxAccessibilityService : AccessibilityService() {

    private enum class MessageStep {
        OPEN_SEARCH,
        TYPE_CONTACT,
        CLICK_CONTACT,
        TYPE_AND_SEND
    }

    private data class PendingAppMessage(
        val packageName: String,
        val contactName: String,
        val messageText: String,
        var step: MessageStep = MessageStep.OPEN_SEARCH,
        val expiresAtMs: Long = System.currentTimeMillis() + 18_000L
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    private var lastAutomationStepMs = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        activeInstance = this
        _isConnected.value = true
        Log.i(TAG, "MaxAccessibilityService connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pending = pendingMessage ?: return
        if (System.currentTimeMillis() > pending.expiresAtMs) {
            pendingMessage = null
            return
        }
        val activePkg = event?.packageName?.toString() ?: rootInActiveWindow?.packageName?.toString()
        if (activePkg == pending.packageName) {
            val now = System.currentTimeMillis()
            if (now - lastAutomationStepMs >= 450L) {
                lastAutomationStepMs = now
                mainHandler.postDelayed({ processPendingMessage() }, 250L)
            }
        }
    }

    override fun onInterrupt() {
        Log.w(TAG, "MaxAccessibilityService interrupted")
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        if (activeInstance === this) {
            activeInstance = null
        }
        _isConnected.value = false
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (activeInstance === this) {
            activeInstance = null
        }
        _isConnected.value = false
        super.onDestroy()
    }

    fun executeScreenCommand(command: String, targetText: String?): Pair<Boolean, String> {
        val normalized = command.trim().uppercase()
        return when (normalized) {
            "BACK" -> {
                val ok = performGlobalAction(GLOBAL_ACTION_BACK)
                ok to if (ok) "Navigated back." else "Failed to perform Back action."
            }
            "HOME" -> {
                val ok = performGlobalAction(GLOBAL_ACTION_HOME)
                ok to if (ok) "Returned to Home screen." else "Failed to perform Home action."
            }
            "RECENTS" -> {
                val ok = performGlobalAction(GLOBAL_ACTION_RECENTS)
                ok to if (ok) "Opened Recent Apps." else "Failed to open Recent Apps."
            }
            "NOTIFICATIONS" -> {
                val ok = performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
                ok to if (ok) "Opened Notification Shade." else "Failed to open Notifications."
            }
            "SCREENSHOT" -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val ok = performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
                    ok to if (ok) "Captured screenshot." else "Failed to take screenshot."
                } else {
                    false to "Screenshot global action requires Android 9 (API 28) or higher."
                }
            }
            "SCROLL_DOWN" -> scrollScreen(forward = true)
            "SCROLL_UP" -> scrollScreen(forward = false)
            "TAP_TEXT" -> {
                val query = targetText?.trim().orEmpty()
                if (query.isEmpty()) {
                    false to "Specify the visible text to tap."
                } else {
                    tapVisibleText(query)
                }
            }
            else -> false to "Unsupported screen command: $command"
        }
    }

    private fun scrollScreen(forward: Boolean): Pair<Boolean, String> {
        val root = rootInActiveWindow
        if (root != null) {
            val scrollable = findFirstNode(root) { it.isScrollable }
            if (scrollable != null) {
                val action = if (forward) {
                    AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                } else {
                    AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
                }
                val ok = scrollable.performAction(action)
                if (ok) {
                    return true to if (forward) "Scrolled down." else "Scrolled up."
                }
            }
        }
        // Fallback swipe gesture
        val metrics = resources.displayMetrics
        val x = metrics.widthPixels * 0.5f
        val startY = if (forward) metrics.heightPixels * 0.72f else metrics.heightPixels * 0.30f
        val endY = if (forward) metrics.heightPixels * 0.28f else metrics.heightPixels * 0.74f
        val path = Path().apply {
            moveTo(x, startY)
            lineTo(x, endY)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 280L))
            .build()
        val dispatched = dispatchGesture(gesture, null, null)
        return dispatched to if (dispatched) {
            if (forward) "Scrolled down." else "Scrolled up."
        } else {
            "Unable to scroll active window."
        }
    }

    private fun tapVisibleText(query: String): Pair<Boolean, String> {
        val root = rootInActiveWindow ?: return false to "No active window available to inspect."
        val targetNode = findFirstNode(root) { node ->
            val textMatch = node.text?.toString()?.contains(query, ignoreCase = true) == true
            val descMatch = node.contentDescription?.toString()?.contains(query, ignoreCase = true) == true
            textMatch || descMatch
        } ?: return false to "Could not find visible text \"$query\" on the screen."

        val clicked = clickNodeOrAncestor(targetNode)
        return clicked to if (clicked) {
            "Tapped \"$query\"."
        } else {
            "Found \"$query\" on screen, but it was not clickable."
        }
    }

    private fun processPendingMessage() {
        val pending = pendingMessage ?: return
        if (System.currentTimeMillis() > pending.expiresAtMs) {
            pendingMessage = null
            return
        }
        val root = rootInActiveWindow ?: return
        if (root.packageName?.toString() != pending.packageName) return

        // If we are already inside a conversation with a message box & matching title, skip search
        val messageInputAlreadyVisible = findMessageInputNode(root)
        val contactHeaderVisible = findFirstNode(root) { node ->
            val txt = node.text?.toString().orEmpty()
            txt.contains(pending.contactName, ignoreCase = true) && !isEditable(node)
        } != null

        if (pending.step == MessageStep.OPEN_SEARCH && messageInputAlreadyVisible != null && contactHeaderVisible) {
            pending.step = MessageStep.TYPE_AND_SEND
        }

        when (pending.step) {
            MessageStep.OPEN_SEARCH -> {
                val searchEdit = findSearchEditText(root)
                if (searchEdit != null) {
                    setNodeText(searchEdit, pending.contactName)
                    pending.step = MessageStep.CLICK_CONTACT
                    schedulePoll()
                    return
                }
                val searchBtn = findSearchButton(root)
                if (searchBtn != null && clickNodeOrAncestor(searchBtn)) {
                    pending.step = MessageStep.TYPE_CONTACT
                    schedulePoll()
                }
            }

            MessageStep.TYPE_CONTACT -> {
                val searchEdit = findSearchEditText(root)
                if (searchEdit != null) {
                    setNodeText(searchEdit, pending.contactName)
                    pending.step = MessageStep.CLICK_CONTACT
                    schedulePoll()
                }
            }

            MessageStep.CLICK_CONTACT -> {
                val contactNode = findFirstNode(root) { node ->
                    if (isEditable(node)) return@findFirstNode false
                    val text = node.text?.toString().orEmpty()
                    val desc = node.contentDescription?.toString().orEmpty()
                    text.contains(pending.contactName, ignoreCase = true) ||
                        desc.contains(pending.contactName, ignoreCase = true)
                }
                if (contactNode != null && clickNodeOrAncestor(contactNode)) {
                    pending.step = MessageStep.TYPE_AND_SEND
                    schedulePoll()
                }
            }

            MessageStep.TYPE_AND_SEND -> {
                val inputBox = findMessageInputNode(root) ?: return
                copyToClipboard(pending.messageText)
                setNodeText(inputBox, pending.messageText)
                mainHandler.postDelayed({
                    val refreshedRoot = rootInActiveWindow ?: return@postDelayed
                    val sendBtn = findSendButton(refreshedRoot)
                    if (sendBtn != null && clickNodeOrAncestor(sendBtn)) {
                        Log.i(TAG, "Automated message sent via ${pending.packageName}")
                        pendingMessage = null
                    }
                }, 350L)
            }
        }
    }

    private fun schedulePoll() {
        mainHandler.postDelayed({ processPendingMessage() }, 650L)
    }

    private fun findSearchButton(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        return findFirstNode(root) { node ->
            val desc = node.contentDescription?.toString().orEmpty().lowercase()
            val id = node.viewIdResourceName.orEmpty().lowercase()
            (desc.contains("search") || id.contains("search")) && !isEditable(node)
        }
    }

    private fun findSearchEditText(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        return findFirstNode(root) { node ->
            if (!isEditable(node)) return@findFirstNode false
            val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                node.hintText?.toString().orEmpty().lowercase()
            } else ""
            val id = node.viewIdResourceName.orEmpty().lowercase()
            hint.contains("search") || id.contains("search")
        } ?: findFirstNode(root) { node ->
            if (!isEditable(node)) return@findFirstNode false
            val rect = Rect()
            node.getBoundsInScreen(rect)
            rect.top < resources.displayMetrics.heightPixels / 3
        }
    }

    private fun findMessageInputNode(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val editNodes = mutableListOf<AccessibilityNodeInfo>()
        collectNodes(root, editNodes) { isEditable(it) }
        if (editNodes.isEmpty()) return null

        // Prefer bottom-most EditText (typical chat composer) or id containing message/entry/compose
        return editNodes.firstOrNull { node ->
            val id = node.viewIdResourceName.orEmpty().lowercase()
            id.contains("message") || id.contains("entry") || id.contains("compose") || id.contains("chat")
        } ?: editNodes.maxByOrNull { node ->
            val r = Rect()
            node.getBoundsInScreen(r)
            r.bottom
        }
    }

    private fun findSendButton(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        return findFirstNode(root) { node ->
            val desc = node.contentDescription?.toString().orEmpty().lowercase()
            val text = node.text?.toString().orEmpty().lowercase()
            val id = node.viewIdResourceName.orEmpty().lowercase()
            (desc == "send" || desc.contains("send message") || text == "send" ||
                id.endsWith("send") || id.contains("send_button")) && !isEditable(node)
        }
    }

    private fun isEditable(node: AccessibilityNodeInfo): Boolean {
        return node.isEditable || node.className?.toString()?.contains("EditText") == true
    }

    private fun setNodeText(node: AccessibilityNodeInfo, text: String): Boolean {
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    private fun copyToClipboard(text: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(ClipData.newPlainText("Max Message", text))
    }

    private fun clickNodeOrAncestor(node: AccessibilityNodeInfo): Boolean {
        var current: AccessibilityNodeInfo? = node
        var depth = 0
        while (current != null && depth < 6) {
            if (current.isClickable) {
                return current.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            current = current.parent
            depth++
        }
        return node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    private fun findFirstNode(
        root: AccessibilityNodeInfo,
        predicate: (AccessibilityNodeInfo) -> Boolean
    ): AccessibilityNodeInfo? {
        if (predicate(root)) return root
        for (i in 0 until root.childCount) {
            val child = root.getChild(i) ?: continue
            val match = findFirstNode(child, predicate)
            if (match != null) return match
        }
        return null
    }

    private fun collectNodes(
        root: AccessibilityNodeInfo,
        out: MutableList<AccessibilityNodeInfo>,
        predicate: (AccessibilityNodeInfo) -> Boolean
    ) {
        if (predicate(root)) out.add(root)
        for (i in 0 until root.childCount) {
            val child = root.getChild(i) ?: continue
            collectNodes(child, out, predicate)
        }
    }

    companion object {
        private const val TAG = "MaxAccessibilitySvc"

        @Volatile
        private var activeInstance: MaxAccessibilityService? = null

        @Volatile
        private var pendingMessage: PendingAppMessage? = null

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        fun getInstance(): MaxAccessibilityService? = activeInstance

        fun scheduleAutomatedMessage(
            packageName: String,
            contactName: String,
            messageText: String
        ) {
            pendingMessage = PendingAppMessage(
                packageName = packageName,
                contactName = contactName,
                messageText = messageText
            )
            activeInstance?.mainHandler?.postDelayed({
                activeInstance?.processPendingMessage()
            }, 800L)
        }
    }
}
