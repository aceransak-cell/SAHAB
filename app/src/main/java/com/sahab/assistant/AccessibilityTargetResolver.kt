package com.sahab.assistant

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

internal data class ResolvedAccessibilityTarget(
    val node: AccessibilityNodeInfo,
    val bounds: Rect
)

/**
 * Resolves a spoken label to one unambiguous, visible, touch-sized screen target.
 */
internal object AccessibilityTargetTraversalPolicy {
    const val MAX_DEPTH = 30
    const val MAX_VISITED_NODES = 1_500
    const val MAX_CANDIDATES = 180

    fun requiresAbort(depth: Int, visitedNodes: Int, candidateCount: Int): Boolean =
        depth > MAX_DEPTH ||
            visitedNodes >= MAX_VISITED_NODES ||
            candidateCount >= MAX_CANDIDATES

    fun canVisit(
        depth: Int,
        visitedNodes: Int,
        candidateCount: Int,
        visible: Boolean,
        password: Boolean
    ): Boolean =
        !requiresAbort(depth, visitedNodes, candidateCount) &&
            visible &&
            !password
}

internal object AccessibilityTargetResolver {

    /**
     * Exact normalized equality for message-body evidence. Substring matching
     * is unsafe for short payloads (for example, "ok" inside "token").
     */
    fun matchesExactLabel(expected: String, actual: String): Boolean {
        val wanted = normalizeLabel(expected)
        return wanted.isNotBlank() && normalizeLabel(actual) == wanted
    }

    fun normalizeLabel(value: String): String = value.lowercase()
        .replace(Regex("[\\u064B-\\u065F\\u0670]"), "")
        .replace("أ", "ا").replace("إ", "ا").replace("آ", "ا")
        .replace(Regex("\\s+"), " ").trim()

    fun resolveUnique(
        root: AccessibilityNodeInfo,
        wanted: String,
        density: Float
    ): ResolvedAccessibilityTarget? {
        val nodes = mutableListOf<ResolvedAccessibilityTarget>()
        val candidates = mutableListOf<ScreenTargetMatcher.Candidate>()
        var visitedNodes = 0
        var traversalTruncated = false

        fun collect(node: AccessibilityNodeInfo, depth: Int) {
            // A partial hierarchy cannot establish that a spoken label resolves
            // uniquely. Mark budget exhaustion and reject the entire result.
            if (AccessibilityTargetTraversalPolicy.requiresAbort(
                    depth = depth,
                    visitedNodes = visitedNodes,
                    candidateCount = candidates.size
                )
            ) {
                traversalTruncated = true
                return
            }
            visitedNodes++
            if (!node.isVisibleToUser || node.isPassword) return

            val label = normalizeLabel(
                node.text?.toString().orEmpty() + " " + node.contentDescription?.toString().orEmpty()
            )
            if (label.isNotBlank()) {
                var target: AccessibilityNodeInfo? = node
                var levels = 0
                while (target != null && levels < 8 &&
                    !(target.isClickable && target.isEnabled && target.isVisibleToUser)
                ) {
                    target = target.parent
                    levels++
                }

                val selected = target ?: node
                val bounds = Rect()
                selected.getBoundsInScreen(bounds)
                val minTouch = (24f * density).toInt()
                if (selected.isVisibleToUser && !selected.isPassword && selected.isEnabled &&
                    bounds.width() >= minTouch && bounds.height() >= minTouch
                ) {
                    val identity = AccessibilityTargetIdentityPolicy.create(
                        packageName = selected.packageName?.toString(),
                        windowId = selected.windowId,
                        className = selected.className?.toString(),
                        viewId = selected.viewIdResourceName,
                        left = bounds.left,
                        top = bounds.top,
                        right = bounds.right,
                        bottom = bounds.bottom
                    )
                    nodes.add(ResolvedAccessibilityTarget(selected, Rect(bounds)))
                    candidates.add(ScreenTargetMatcher.Candidate(
                        label = label,
                        identity = identity,
                        role = selected.className?.toString().orEmpty() + " " + node.className?.toString().orEmpty(),
                        visible = selected.isVisibleToUser,
                        enabled = selected.isEnabled
                    ))
                }
            }

            for (index in 0 until node.childCount) {
                val child = node.getChild(index) ?: continue
                collect(child, depth + 1)
                if (traversalTruncated) return
            }
        }

        collect(root, 0)
        if (traversalTruncated) return null
        val selection = ScreenTargetMatcher.resolve(wanted, candidates) ?: return null
        return nodes.getOrNull(selection.index)
    }
}
