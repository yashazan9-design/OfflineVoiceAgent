package com.voiceagent.offline.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.voiceagent.offline.brain.NavAction
import com.voiceagent.offline.brain.ScrollDirection

/**
 * Executes UI-level actions across any Android app completely offline:
 * - Find & click buttons/text on screen
 * - Type text into the currently focused input box
 * - Scroll up/down via real touch gestures
 * - Automatically click the WhatsApp "Send" button after opening a chat
 */
class AgentAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: AgentAccessibilityService? = null
            private set

        fun isConnected(): Boolean = instance != null
    }

    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Event-driven hooks can be added here if needed.
    }

    override fun onInterrupt() {
        // Required override.
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instance === this) instance = null
    }

    fun performSystemNav(navAction: NavAction): Boolean {
        val globalAction = when (navAction) {
            NavAction.BACK -> GLOBAL_ACTION_BACK
            NavAction.HOME -> GLOBAL_ACTION_HOME
            NavAction.RECENTS -> GLOBAL_ACTION_RECENTS
            NavAction.NOTIFICATIONS -> GLOBAL_ACTION_NOTIFICATIONS
        }
        return performGlobalAction(globalAction)
    }

    /**
     * Scans the active screen for any node matching [targetText] (text or contentDescription)
     * and clicks it or its nearest clickable parent.
     */
    fun tapByText(targetText: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val query = targetText.trim().lowercase()
        val match = findNodeMatching(root, query) ?: return false
        return clickNodeOrParent(match)
    }

    /**
     * Types [text] directly into the currently focused EditText field.
     */
    fun typeIntoFocusedField(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    /**
     * Performs a smooth vertical swipe gesture on the screen.
     */
    fun scrollScreen(direction: ScrollDirection): Boolean {
        val metrics = resources.displayMetrics
        val centerX = metrics.widthPixels / 2f
        val startY = if (direction == ScrollDirection.DOWN) metrics.heightPixels * 0.72f else metrics.heightPixels * 0.28f
        val endY = if (direction == ScrollDirection.DOWN) metrics.heightPixels * 0.28f else metrics.heightPixels * 0.72f

        val path = Path().apply {
            moveTo(centerX, startY)
            lineTo(centerX, endY)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 260))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    /**
     * Waits briefly for WhatsApp chat screen to render, then taps the Send button.
     */
    fun scheduleWhatsAppSendClick(delayMs: Long = 1600L) {
        mainHandler.postDelayed({
            val root = rootInActiveWindow ?: return@postDelayed
            // Try standard WhatsApp Send button resource ID first, then contentDescription "Send"
            val byId = root.findAccessibilityNodeInfosByViewId("com.whatsapp:id/send")
            val target = byId?.firstOrNull()
                ?: root.findAccessibilityNodeInfosByViewId("com.whatsapp.w4b:id/send")?.firstOrNull()
                ?: findNodeMatching(root, "send")
            if (target != null) {
                clickNodeOrParent(target)
            }
        }, delayMs)
    }

    private fun findNodeMatching(node: AccessibilityNodeInfo, queryLower: String): AccessibilityNodeInfo? {
        val text = node.text?.toString()?.lowercase().orEmpty()
        val desc = node.contentDescription?.toString()?.lowercase().orEmpty()
        if (text.contains(queryLower) || desc.contains(queryLower)) {
            return node
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findNodeMatching(child, queryLower)
            if (found != null) return found
        }
        return null
    }

    private fun clickNodeOrParent(node: AccessibilityNodeInfo): Boolean {
        var current: AccessibilityNodeInfo? = node
        while (current != null) {
            if (current.isClickable) {
                return current.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            current = current.parent
        }
        return false
    }
}
