package com.sahab.assistant

import android.graphics.Rect
import android.util.DisplayMetrics
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Maps OCR text to a live clickable accessibility node. It never taps raw OCR
 * coordinates: the OCR line must lie inside one verified clickable container.
 */
internal object AccessibilityOcrTargetMapper {

    private data class ClickableBucket(
        val node: AccessibilityNodeInfo,
        val bounds: Rect,
        val labels: LinkedHashSet<String> = linkedSetOf()
    )

    fun click(
        root: AccessibilityNodeInfo,
        target: String,
        screenSignature: String,
        metrics: DisplayMetrics,
        dispatchClick: (Rect) -> Boolean
    ): Boolean {
        val packageName = root.packageName?.toString().orEmpty()
        val ocr = ScreenOcrMemory.current(packageName, screenSignature) ?: return false
        if (ocr.meanConfidence < 35 || ocr.imageWidth <= 0 || ocr.imageHeight <= 0) return false

        val scaleX = metrics.widthPixels.toFloat() / ocr.imageWidth.toFloat()
        val scaleY = metrics.heightPixels.toFloat() / ocr.imageHeight.toFloat()
        val clickables = mutableListOf<Pair<AccessibilityNodeInfo, Rect>>()

        fun collectClickable(node: AccessibilityNodeInfo, depth: Int) {
            if (depth > 30 || clickables.size >= 400 || !node.isVisibleToUser || node.isPassword) return
            if (node.isClickable && node.isEnabled) {
                val bounds = Rect()
                node.getBoundsInScreen(bounds)
                val minTouch = (24f * metrics.density).toInt()
                if (bounds.width() >= minTouch && bounds.height() >= minTouch) {
                    clickables.add(node to bounds)
                }
            }
            for (index in 0 until node.childCount) {
                val child = node.getChild(index) ?: continue
                collectClickable(child, depth + 1)
            }
        }

        collectClickable(root, 0)
        val buckets = linkedMapOf<String, ClickableBucket>()
        for (line in OcrLineGrouper.group(ocr.words)) {
            if (line.confidence < 72f || line.text.length < 2) continue
            val centerX = ((line.bounds.left + line.bounds.right) / 2f * scaleX).toInt()
            val centerY = ((line.bounds.top + line.bounds.bottom) / 2f * scaleY).toInt()
            val container = clickables
                .filter { (_, bounds) -> bounds.contains(centerX, centerY) }
                .minByOrNull { (_, bounds) -> bounds.width().toLong() * bounds.height().toLong() }
                ?: continue
            val node = container.first
            val bounds = container.second
            val identity = "${bounds.left}:${bounds.top}:${bounds.right}:${bounds.bottom}"
            buckets.getOrPut(identity) { ClickableBucket(node, Rect(bounds)) }.labels.add(line.text)
        }

        val candidates = buckets.values.map { bucket ->
            ScreenTargetMatcher.Candidate(
                label = bucket.labels.joinToString(" · ").take(360),
                identity = "${bucket.bounds.left}:${bucket.bounds.top}:${bucket.bounds.right}:${bucket.bounds.bottom}",
                role = bucket.node.className?.toString().orEmpty() + " ocr-clickable",
                visible = bucket.node.isVisibleToUser,
                enabled = bucket.node.isEnabled
            )
        }
        val selection = ScreenTargetMatcher.resolve(target, candidates) ?: return false
        val selected = buckets.values.elementAtOrNull(selection.index) ?: return false
        if (!selected.node.isVisibleToUser || !selected.node.isEnabled) return false

        val currentBounds = Rect()
        selected.node.getBoundsInScreen(currentBounds)
        if (currentBounds.width() <= 0 || currentBounds.height() <= 0 ||
            currentBounds != selected.bounds
        ) return false

        return selected.node.performAction(AccessibilityNodeInfo.ACTION_CLICK) ||
            dispatchClick(Rect(selected.bounds))
    }
}
