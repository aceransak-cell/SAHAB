package com.sahab.assistant

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class SahabAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    fun scroll(direction: SahabCommand.Direction, steps: Int): Boolean {
        val root = rootInActiveWindow ?: return false
        val action = if (direction == SahabCommand.Direction.DOWN) {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        } else {
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        }

        repeat(steps.coerceIn(1, 5)) {
            val scrollable = findScrollableNode(root) ?: root
            if (!scrollable.performAction(action)) return it > 0
        }
        return true
    }

    private fun findScrollableNode(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isScrollable) return node
        for (index in 0 until node.childCount) {
            val child = node.getChild(index) ?: continue
            val found = findScrollableNode(child)
            if (found != null) return found
        }
        return null
    }

    companion object {
        @Volatile
        private var instance: SahabAccessibilityService? = null

        fun scrollCurrentScreen(direction: SahabCommand.Direction, steps: Int): Boolean {
            return instance?.scroll(direction, steps) ?: false
        }

        fun isEnabled(): Boolean = instance != null
    }
}
