package com.sahab.assistant

import android.util.DisplayMetrics
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Extracts semantic result rows from the accessibility tree and updates contextual memory.
 */
internal object AccessibilityResultReader {

    private data class ResultBucket(
        val labels: LinkedHashSet<String> = linkedSetOf(),
        var role: String = "",
        var viewId: String = "",
        val top: Int,
        val left: Int
    )

    fun read(root: AccessibilityNodeInfo, metrics: DisplayMetrics, screenSignature: String): List<String> {
        val buckets = linkedMapOf<String, ResultBucket>()
        val minWidth = (90f * metrics.density).toInt()
        val minHeight = (36f * metrics.density).toInt()

        fun collect(node: AccessibilityNodeInfo, depth: Int) {
            if (depth > 30 || buckets.size >= 160 || !node.isVisibleToUser || node.isPassword) return
            val label = (node.text?.toString().orEmpty() + " " +
                node.contentDescription?.toString().orEmpty())
                .replace(Regex("\\s+"), " ").trim()

            if (label.length >= 2 && !node.isEditable) {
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
                    val plausibleContainer = bounds.width() > 0 && bounds.height() > 0 &&
                        bounds.width() >= minWidth && bounds.height() >= minHeight &&
                        bounds.width() <= (metrics.widthPixels * 0.99f).toInt() &&
                        bounds.height() <= (metrics.heightPixels * 0.82f).toInt()
                    if (plausibleContainer) {
                        val key = "${bounds.top}:${bounds.left}:${bounds.right}:${bounds.bottom}"
                        val bucket = buckets.getOrPut(key) {
                            ResultBucket(
                                role = clickable.className?.toString().orEmpty() + " " +
                                    node.className?.toString().orEmpty(),
                                viewId = clickable.viewIdResourceName.orEmpty() + " " +
                                    node.viewIdResourceName.orEmpty(),
                                top = bounds.top,
                                left = bounds.left
                            )
                        }
                        bucket.labels.add(label.take(180))
                        if (node.viewIdResourceName?.contains("result", true) == true ||
                            node.viewIdResourceName?.contains("title", true) == true
                        ) {
                            bucket.viewId += " " + node.viewIdResourceName
                        }
                    }
                }
            }

            for (index in 0 until node.childCount) {
                val child = node.getChild(index) ?: continue
                collect(child, depth + 1)
            }
        }

        collect(root, 0)
        val candidates = buckets.values.mapNotNull { bucket ->
            val combined = AppResultAdapter.combineLabels(bucket.labels.toList())
            if (combined.isBlank()) null else AppResultAdapter.Candidate(
                combined, bucket.role, bucket.viewId, bucket.top, bucket.left
            )
        }
        val packageName = root.packageName?.toString().orEmpty()
        val results = AppResultAdapter.rank(packageName, candidates)
            .map { it.label }.distinct().take(12)
        ScreenResultMemory.update(packageName, screenSignature, results)
        return results
    }
}
