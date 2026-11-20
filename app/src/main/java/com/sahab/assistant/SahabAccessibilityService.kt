package com.sahab.assistant

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class SahabAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val packageName = event?.packageName?.toString() ?: return
        val root = rootInActiveWindow ?: return
        val labels = mutableSetOf<String>()
        collectLabels(root, labels, 0)
        if (labels.isNotEmpty()) {
            val prefs = getSharedPreferences("app_learning_memory", MODE_PRIVATE)
            val key = "labels_$packageName"
            val remembered = prefs.getStringSet(key, emptySet())?.toMutableSet() ?: mutableSetOf()
            remembered.addAll(labels)
            prefs.edit().putStringSet(key, remembered.takeLast(250).toSet()).apply()
        }
    }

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
        var performed = false
        repeat(steps.coerceIn(1, 10)) {
            val currentRoot = rootInActiveWindow ?: return performed
            val scrollable = findScrollableNode(currentRoot) ?: currentRoot
            if (!scrollable.performAction(action)) return performed
            performed = true
        }
        return performed
    }

    fun readCurrentScreen(): String {
        val root = rootInActiveWindow ?: return "لا أستطيع قراءة الشاشة الحالية. تأكد من تفعيل خدمة إمكانية الوصول."
        val lines = linkedSetOf<String>()
        collectLabels(root, lines, 0)
        return if (lines.isEmpty()) "لم أجد نصوصاً أو عناصر مقروءة في الشاشة الحالية."
        else lines.take(120).joinToString("\n")
    }

    fun clickByLabel(target: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val wanted = normalizeLabel(target)
        return clickMatchingNode(root, wanted, 0)
    }

    private fun clickMatchingNode(node: AccessibilityNodeInfo, wanted: String, depth: Int): Boolean {
        if (depth > 30) return false
        val label = normalizeLabel(
            node.text?.toString().orEmpty() + " " + node.contentDescription?.toString().orEmpty()
        )
        if (label.isNotBlank() && (label == wanted || label.contains(wanted))) {
            var candidate: AccessibilityNodeInfo? = node
            var levels = 0
            while (candidate != null && levels < 8) {
                if (candidate.isClickable && candidate.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
                candidate = candidate.parent
                levels++
            }
        }
        for (index in 0 until node.childCount) {
            val child = node.getChild(index) ?: continue
            if (clickMatchingNode(child, wanted, depth + 1)) return true
        }
        return false
    }

    private fun collectLabels(node: AccessibilityNodeInfo, output: MutableSet<String>, depth: Int) {
        if (depth > 30 || output.size >= 300) return
        val text = node.text?.toString()?.trim().orEmpty()
        val description = node.contentDescription?.toString()?.trim().orEmpty()
        if (text.isNotBlank()) output.add(text)
        if (description.isNotBlank()) output.add(description)
        for (index in 0 until node.childCount) {
            val child = node.getChild(index) ?: continue
            collectLabels(child, output, depth + 1)
        }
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

    private fun normalizeLabel(value: String): String = value.lowercase()
        .replace(Regex("[\\u064B-\\u065F\\u0670]"), "")
        .replace("أ", "ا").replace("إ", "ا").replace("آ", "ا")
        .replace(Regex("\\s+"), " ").trim()

    companion object {
        @Volatile private var instance: SahabAccessibilityService? = null

        fun scrollCurrentScreen(direction: SahabCommand.Direction, steps: Int): Boolean =
            instance?.scroll(direction, steps) ?: false

        fun readScreen(): String =
            instance?.readCurrentScreen() ?: "خدمة إمكانية الوصول غير مفعلة."

        fun clickScreenElement(target: String): Boolean =
            instance?.clickByLabel(target) ?: false

        fun isEnabled(): Boolean = instance != null
    }
}
