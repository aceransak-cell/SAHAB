package com.sahab.assistant

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Read-only queries over an accessibility node tree.
 * Node traversal limits and privacy exclusions live here rather than in the service.
 */
internal object AccessibilityNodeQueries {

    /**
     * Re-resolves a snapshot path (n0.2.1) against the current live tree.
     * The caller must still validate package, window, bounds and node state.
     */
    fun findBySnapshotId(root: AccessibilityNodeInfo, snapshotId: String): AccessibilityNodeInfo? {
        if (snapshotId == "n0") return root
        if (!snapshotId.startsWith("n0.")) return null
        val indices = snapshotId.removePrefix("n0.")
            .split('.')
            .map { it.toIntOrNull() ?: return null }
        if (indices.size > 50 || indices.any { it < 0 }) return null
        var current = root
        for (index in indices) {
            if (index !in 0 until current.childCount) return null
            current = current.getChild(index) ?: return null
        }
        return current
    }

    /**
     * Returns a focused editor only when exactly one visible, enabled,
     * non-sensitive editable exists in the active tree. The legacy first-match
     * resolver remains available until individual callers are migrated.
     */
    fun findUniqueFocusedEditable(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val candidates = mutableListOf<InteractionFieldCandidate<AccessibilityNodeInfo>>()

        fun collect(current: AccessibilityNodeInfo, depth: Int) {
            if (depth > 30) return
            if (current.isEditable) {
                // These labels are inspected only in memory to classify the
                // field. They are never copied into a snapshot, log, or memory.
                val semanticHints = listOfNotNull(
                    current.hintText?.toString(),
                    current.contentDescription?.toString(),
                    current.viewIdResourceName
                ).joinToString(" ").lowercase()
                val otpSemanticHint = listOf(
                    "otp",
                    "one-time-code",
                    "one_time_code",
                    "verification",
                    "passcode",
                    "security code",
                    "رمز التحقق",
                    "رمز تحقق",
                    "رمز لمرة واحدة",
                    "كود التحقق",
                    "رمز الدخول"
                ).any(semanticHints::contains)
                val sensitivity = when {
                    current.isPassword -> InteractionFieldSensitivity.PASSWORD
                    otpSemanticHint -> InteractionFieldSensitivity.ONE_TIME_CODE
                    else -> InteractionFieldSensitivity.NORMAL
                }
                candidates += InteractionFieldCandidate(
                    value = current,
                    editable = current.isEditable,
                    focused = current.isFocused,
                    visible = current.isVisibleToUser,
                    enabled = current.isEnabled,
                    sensitivity = sensitivity
                )
            }

            for (index in 0 until current.childCount) {
                val child = current.getChild(index) ?: continue
                collect(child, depth + 1)
            }
        }

        collect(node, 0)
        return InteractionFieldResolver.resolveUniqueFocusedEditable(candidates)
    }

    fun findFocusedEditable(node: AccessibilityNodeInfo, depth: Int = 0): AccessibilityNodeInfo? {
        if (depth > 30 || node.isPassword) return null
        if (node.isEditable && node.isFocused) return node

        for (index in 0 until node.childCount) {
            val child = node.getChild(index) ?: continue
            val found = findFocusedEditable(child, depth + 1)
            if (found != null) return found
        }
        return null
    }

    fun collectVisibleText(
        node: AccessibilityNodeInfo,
        output: MutableSet<String>,
        depth: Int = 0
    ) {
        if (depth > 30 || output.size >= 500 || node.isPassword) return
        if (depth > 0 && !node.isVisibleToUser) return

        val text = node.text?.toString()?.trim().orEmpty()
        val description = node.contentDescription?.toString()?.trim().orEmpty()
        if (text.isNotBlank()) output.add(text)
        if (description.isNotBlank()) output.add(description)

        for (index in 0 until node.childCount) {
            val child = node.getChild(index) ?: continue
            collectVisibleText(child, output, depth + 1)
        }
    }

    fun findScrollableNode(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var best: AccessibilityNodeInfo? = null
        var bestArea = 0L

        fun collect(node: AccessibilityNodeInfo, depth: Int) {
            if (depth > 30 || !node.isVisibleToUser || node.isPassword) return
            if (node.isScrollable && node.isEnabled) {
                val bounds = Rect()
                node.getBoundsInScreen(bounds)
                val area = bounds.width().toLong() * bounds.height().toLong()
                if (bounds.width() > 0 && bounds.height() > 0 && area > bestArea) {
                    best = node
                    bestArea = area
                }
            }
            for (index in 0 until node.childCount) {
                val child = node.getChild(index) ?: continue
                collect(child, depth + 1)
            }
        }

        collect(root, 0)
        return best
    }
    fun collectEditableCandidates(
        node: AccessibilityNodeInfo,
        output: MutableList<AccessibilityNodeInfo>,
        depth: Int = 0
    ) {
        if (depth > 30 || output.size >= 30) return
        if (node.isEditable && !node.isPassword && node.isVisibleToUser) output.add(node)
        for (index in 0 until node.childCount) {
            val child = node.getChild(index) ?: continue
            collectEditableCandidates(child, output, depth + 1)
        }
    }

}
