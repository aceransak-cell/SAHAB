package com.sahab.assistant

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

internal object AccessibilityNodeTraversalPolicy {
    const val MAX_DEPTH = 30
    const val MAX_VISITED_NODES = 1_500

    fun canVisit(depth: Int, visitedNodes: Int): Boolean =
        depth in 0..MAX_DEPTH && visitedNodes < MAX_VISITED_NODES
}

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
    fun editableFieldSensitivity(node: AccessibilityNodeInfo): InteractionFieldSensitivity {
        val semanticHints = listOfNotNull(
            node.hintText?.toString(),
            node.contentDescription?.toString(),
            node.viewIdResourceName
        ).joinToString(" ")
        return InteractionFieldSensitivityPolicy.classify(
            semanticHints = semanticHints,
            password = node.isPassword
        )
    }

    fun findUniqueFocusedEditable(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val candidates = mutableListOf<InteractionFieldCandidate<AccessibilityNodeInfo>>()
        var visitedNodes = 0
        var traversalTruncated = false

        fun collect(current: AccessibilityNodeInfo, depth: Int) {
            if (!AccessibilityNodeTraversalPolicy.canVisit(depth, visitedNodes)) {
                traversalTruncated = true
                return
            }
            visitedNodes++
            if (current.isEditable) {
                // Semantic metadata is inspected only in memory; shared policy
                // rejects password, OTP, payment-card, PIN and protected fields.
                val sensitivity = editableFieldSensitivity(current)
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
                if (traversalTruncated) return
            }
        }

        collect(node, 0)
        // A partial tree cannot establish uniqueness. Fail closed instead of
        // selecting the only candidate seen before the traversal budget ended.
        if (traversalTruncated) return null
        return InteractionFieldResolver.resolveUniqueFocusedEditable(candidates)
    }

    fun findFocusedEditable(node: AccessibilityNodeInfo, depth: Int = 0): AccessibilityNodeInfo? {
        var visitedNodes = 0
        var traversalTruncated = false

        fun collect(current: AccessibilityNodeInfo, currentDepth: Int): AccessibilityNodeInfo? {
            if (!AccessibilityNodeTraversalPolicy.canVisit(currentDepth, visitedNodes)) {
                traversalTruncated = true
                return null
            }
            visitedNodes++
            if (current.isEditable &&
                editableFieldSensitivity(current) != InteractionFieldSensitivity.NORMAL
            ) return null
            if (current.isEditable && current.isFocused && current.isVisibleToUser && current.isEnabled) {
                return current
            }

            for (index in 0 until current.childCount) {
                val child = current.getChild(index) ?: continue
                val found = collect(child, currentDepth + 1)
                if (traversalTruncated) return null
                if (found != null) return found
            }
            return null
        }

        val found = collect(node, depth)
        return found.takeUnless { traversalTruncated }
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
        var visitedNodes = 0
        var traversalTruncated = false

        fun collect(node: AccessibilityNodeInfo, depth: Int) {
            if (!AccessibilityNodeTraversalPolicy.canVisit(depth, visitedNodes)) {
                traversalTruncated = true
                return
            }
            visitedNodes++
            if (!node.isVisibleToUser || node.isPassword) return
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
                if (traversalTruncated) return
            }
        }

        collect(root, 0)
        // Do not return a "largest" node selected from an incomplete tree.
        return best.takeUnless { traversalTruncated }
    }
    fun collectEditableCandidates(
        node: AccessibilityNodeInfo,
        output: MutableList<AccessibilityNodeInfo>,
        depth: Int = 0
    ) {
        val originalSize = output.size
        var visitedNodes = 0
        var traversalTruncated = false

        fun collect(current: AccessibilityNodeInfo, currentDepth: Int) {
            if (!AccessibilityNodeTraversalPolicy.canVisit(currentDepth, visitedNodes) ||
                output.size - originalSize >= 30
            ) {
                traversalTruncated = true
                return
            }
            visitedNodes++
            if (current.isEditable && current.isVisibleToUser && current.isEnabled &&
                editableFieldSensitivity(current) == InteractionFieldSensitivity.NORMAL
            ) output.add(current)
            for (index in 0 until current.childCount) {
                val child = current.getChild(index) ?: continue
                collect(child, currentDepth + 1)
                if (traversalTruncated) return
            }
        }

        collect(node, depth)
        // The caller must not treat a truncated subset as a complete candidate set.
        if (traversalTruncated) {
            output.subList(originalSize, output.size).clear()
        }
    }

}
