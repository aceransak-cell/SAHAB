package com.sahab.assistant

import android.view.accessibility.AccessibilityNodeInfo

/**
 * Resolves a spoken ordinal against visible, ranked clickable screen candidates.
 * Fresh semantic result memory takes precedence over geometric ordering.
 */
internal object AccessibilityOrdinalTargetResolver {

    fun resolve(
        root: AccessibilityNodeInfo,
        index: Int,
        density: Float,
        screenSignature: String
    ): AccessibilityNodeInfo? {
        if (index !in 0..9) return null

        val candidates = mutableListOf<Pair<AccessibilityNodeInfo, ScreenCandidateRanker.Candidate>>()
        val minWidth = (90f * density).toInt()
        val minHeight = (36f * density).toInt()

        fun collect(node: AccessibilityNodeInfo, depth: Int) {
            if (depth > 30 || candidates.size >= 300 || !node.isVisibleToUser || node.isPassword) return
            val label = (node.text?.toString().orEmpty() + " " +
                node.contentDescription?.toString().orEmpty()).trim()
            if (label.isNotBlank()) {
                var target: AccessibilityNodeInfo? = node
                var levels = 0
                while (target != null && levels < 8 && !target.isClickable) {
                    target = target.parent
                    levels++
                }
                val clickable = target
                if (clickable != null && clickable.isClickable &&
                    clickable.isEnabled && clickable.isVisibleToUser
                ) {
                    val bounds = android.graphics.Rect()
                    clickable.getBoundsInScreen(bounds)
                    val duplicate = candidates.any {
                        it.second.top == bounds.top && it.second.left == bounds.left &&
                            it.second.width == bounds.width() && it.second.height == bounds.height()
                    }
                    if (bounds.width() >= minWidth && bounds.height() >= minHeight && !duplicate) {
                        candidates.add(clickable to ScreenCandidateRanker.Candidate(
                            label = label,
                            top = bounds.top,
                            left = bounds.left,
                            width = bounds.width(),
                            height = bounds.height(),
                            role = clickable.className?.toString().orEmpty() + " " +
                                node.className?.toString().orEmpty(),
                            enabled = clickable.isEnabled,
                            visible = clickable.isVisibleToUser
                        ))
                    }
                }
            }
            for (index in 0 until node.childCount) {
                val child = node.getChild(index) ?: continue
                collect(child, depth + 1)
            }
        }

        collect(root, 0)
        val ordered = ScreenCandidateRanker.orderedIndices(
            candidates.map { it.second },
            minWidth,
            minHeight
        )
        val packageName = root.packageName?.toString().orEmpty()
        val contextualLabel = ScreenResultMemory.resolve(packageName, screenSignature, index)
        val contextualIndex = contextualLabel?.let { wanted ->
            ScreenResultMemory.resolveCandidateIndex(
                ordered.map { candidates[it].second.label },
                AccessibilityTargetResolver.normalizeLabel(wanted)
            )?.let { ordered.getOrNull(it) }
        }
        val selectedIndex = if (contextualLabel != null) {
            contextualIndex ?: return null
        } else {
            ordered.getOrNull(index) ?: return null
        }
        return candidates.getOrNull(selectedIndex)?.first
    }
}
