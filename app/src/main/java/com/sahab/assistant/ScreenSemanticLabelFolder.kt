package com.sahab.assistant

import java.util.Locale

/**
 * Recovers a useful label for an actionable container when Android exposes
 * the label only on non-actionable descendants. This is a read-only semantic
 * projection: it never changes target identity or grants action authority.
 */
internal object ScreenSemanticLabelFolder {
    private const val MAX_DEPTH = 4
    private const val MAX_CHILDREN_PER_NODE = 8
    private const val MAX_VISITED_DESCENDANTS = 32
    private const val MAX_LABELS = 8
    private const val MAX_LABEL_LENGTH = 512

    fun apply(elements: List<ScreenElementSnapshot>): List<ScreenElementSnapshot> {
        if (elements.isEmpty()) return elements
        val childrenByParent = elements.groupBy { it.parentId }

        return elements.map { element ->
            if (!isLabelableContainer(element) || element.label.isNotBlank()) {
                element
            } else {
                val labels = mutableListOf<String>()
                val visited = hashSetOf(element.id)
                val budget = intArrayOf(MAX_VISITED_DESCENDANTS)
                collect(
                    parentId = element.id,
                    windowId = element.windowId,
                    depth = 0,
                    childrenByParent = childrenByParent,
                    visited = visited,
                    budget = budget,
                    labels = labels
                )
                val folded = labels.distinctBy { it.lowercase(Locale.ROOT) }
                    .take(MAX_LABELS)
                    .joinToString("؛ ")
                    .take(MAX_LABEL_LENGTH)
                if (folded.isBlank()) element else element.copy(label = folded)
            }
        }
    }

    private fun isLabelableContainer(element: ScreenElementSnapshot): Boolean =
        !element.password && !element.editable &&
            (element.clickable || element.longClickable ||
                element.scrollable || element.checkable)

    private fun collect(
        parentId: String,
        windowId: Int,
        depth: Int,
        childrenByParent: Map<String?, List<ScreenElementSnapshot>>,
        visited: MutableSet<String>,
        budget: IntArray,
        labels: MutableList<String>
    ) {
        if (depth >= MAX_DEPTH || budget[0] <= 0 || labels.size >= MAX_LABELS) return
        val children = childrenByParent[parentId].orEmpty()
        for (child in children.take(MAX_CHILDREN_PER_NODE)) {
            if (budget[0] <= 0 || labels.size >= MAX_LABELS) return
            if (!visited.add(child.id)) continue
            budget[0]--
            if (!child.visible || child.windowId != windowId ||
                child.password || child.editable || isActionableChild(child)
            ) continue

            val label = child.label.trim()
            if (label.isNotBlank()) {
                labels.add(label)
            } else {
                collect(
                    parentId = child.id,
                    windowId = windowId,
                    depth = depth + 1,
                    childrenByParent = childrenByParent,
                    visited = visited,
                    budget = budget,
                    labels = labels
                )
            }
        }
    }

    private fun isActionableChild(element: ScreenElementSnapshot): Boolean =
        element.clickable || element.longClickable ||
            element.scrollable || element.checkable
}
