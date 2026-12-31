package com.sahab.assistant

import android.graphics.Rect
import android.util.DisplayMetrics
import android.view.accessibility.AccessibilityNodeInfo
import kotlin.math.ceil

/**
 * Maps OCR text to a live clickable accessibility node. It never taps raw OCR
 * coordinates: the OCR line must lie inside one uniquely verified clickable container.
 */
internal object AccessibilityOcrTargetMapper {

    internal data class ResolvedTarget(
        val node: AccessibilityNodeInfo,
        val bounds: Rect
    )

    private data class ClickableNode(
        val identity: String,
        val node: AccessibilityNodeInfo,
        val bounds: Rect
    )

    private data class ClickableBucket(
        val identity: String,
        val node: AccessibilityNodeInfo,
        val bounds: Rect,
        val labels: LinkedHashSet<String> = linkedSetOf()
    )

    private const val MAX_CLICKABLE_NODES = 400
    private const val MAX_VISITED_NODES = 2_000
    private const val MAX_TREE_DEPTH = 30

    fun resolve(
        root: AccessibilityNodeInfo,
        target: String,
        screenSignature: String,
        metrics: DisplayMetrics
    ): ResolvedTarget? {
        if (!OcrClickableTargetPolicy.isValidDisplay(
                metrics.widthPixels,
                metrics.heightPixels,
                metrics.density
            )
        ) return null

        val packageName = root.packageName?.toString().orEmpty()
        if (packageName.isBlank()) return null
        val ocr = ScreenOcrMemory.current(packageName, screenSignature) ?: return null
        if (ocr.meanConfidence !in 35..100 ||
            ocr.imageWidth <= 0 || ocr.imageHeight <= 0
        ) return null

        val scaleX = metrics.widthPixels.toFloat() / ocr.imageWidth.toFloat()
        val scaleY = metrics.heightPixels.toFloat() / ocr.imageHeight.toFloat()
        if (!scaleX.isFinite() || !scaleY.isFinite() || scaleX <= 0f || scaleY <= 0f) {
            return null
        }

        val minTouch = ceil(24.0 * metrics.density.toDouble()).toLong()
        val clickables = mutableListOf<ClickableNode>()
        var visitedNodes = 0
        var traversalTruncated = false

        fun collectClickable(node: AccessibilityNodeInfo, depth: Int, path: String) {
            if (traversalTruncated) return
            if (depth > MAX_TREE_DEPTH || ++visitedNodes > MAX_VISITED_NODES) {
                traversalTruncated = true
                return
            }
            if (!node.isVisibleToUser || node.isPassword) return

            if (node.packageName?.toString() == packageName &&
                node.isClickable && node.isEnabled
            ) {
                val bounds = Rect()
                node.getBoundsInScreen(bounds)
                val width = bounds.right.toLong() - bounds.left.toLong()
                val height = bounds.bottom.toLong() - bounds.top.toLong()
                if (width >= minTouch && height >= minTouch) {
                    if (clickables.size >= MAX_CLICKABLE_NODES) {
                        traversalTruncated = true
                        return
                    }
                    clickables.add(ClickableNode(path, node, Rect(bounds)))
                }
            }

            for (index in 0 until node.childCount) {
                val child = node.getChild(index) ?: continue
                collectClickable(child, depth + 1, "$path/$index")
                if (traversalTruncated) return
            }
        }

        collectClickable(root, 0, "root")
        if (traversalTruncated) return null

        val policyCandidates = clickables.map { clickable ->
            OcrClickableTargetCandidate(
                identity = clickable.identity,
                bounds = OcrBounds(
                    clickable.bounds.left,
                    clickable.bounds.top,
                    clickable.bounds.right,
                    clickable.bounds.bottom
                ),
                visible = clickable.node.isVisibleToUser,
                enabled = clickable.node.isEnabled,
                password = clickable.node.isPassword
            )
        }

        val buckets = linkedMapOf<String, ClickableBucket>()
        for (line in OcrLineGrouper.group(ocr.words)) {
            if (!line.confidence.isFinite() || line.confidence !in 72f..100f ||
                line.text.length < 2
            ) continue

            val center = OcrClickableTargetPolicy.mapCenter(
                bounds = line.bounds,
                imageWidth = ocr.imageWidth,
                imageHeight = ocr.imageHeight,
                displayWidth = metrics.widthPixels,
                displayHeight = metrics.heightPixels
            ) ?: continue

            val identity = OcrClickableTargetPolicy.selectContainingCenter(
                policyCandidates,
                center.x,
                center.y
            ) ?: continue
            val clickable = clickables.firstOrNull { it.identity == identity } ?: continue
            buckets.getOrPut(identity) {
                ClickableBucket(identity, clickable.node, Rect(clickable.bounds))
            }.labels.add(line.text)
        }

        val bucketList = buckets.values.toList()
        val candidates = bucketList.map { bucket ->
            ScreenTargetMatcher.Candidate(
                label = bucket.labels.joinToString(" · ").take(360),
                identity = bucket.identity,
                role = bucket.node.className?.toString().orEmpty() + " ocr-clickable",
                visible = bucket.node.isVisibleToUser,
                enabled = bucket.node.isEnabled
            )
        }
        val selection = ScreenTargetMatcher.resolve(target, candidates) ?: return null
        val selected = bucketList.getOrNull(selection.index) ?: return null
        if (selected.node.packageName?.toString() != packageName ||
            !selected.node.isVisibleToUser || !selected.node.isEnabled ||
            selected.node.isPassword
        ) return null

        val currentBounds = Rect()
        selected.node.getBoundsInScreen(currentBounds)
        if (currentBounds.width() <= 0 || currentBounds.height() <= 0 ||
            currentBounds != selected.bounds
        ) return null

        return ResolvedTarget(selected.node, Rect(selected.bounds))
    }

    fun click(
        root: AccessibilityNodeInfo,
        target: String,
        screenSignature: String,
        metrics: DisplayMetrics,
        dispatchClick: (Rect) -> Boolean
    ): Boolean {
        val selected = resolve(root, target, screenSignature, metrics) ?: return false
        return selected.node.performAction(AccessibilityNodeInfo.ACTION_CLICK) ||
            dispatchClick(Rect(selected.bounds))
    }

    /** Dispatches a live OCR-mapped target and reports actual gesture completion. */
    fun clickAsync(
        root: AccessibilityNodeInfo,
        target: String,
        screenSignature: String,
        metrics: DisplayMetrics,
        dispatchClick: (Rect, (Boolean) -> Unit) -> Unit,
        callback: (Boolean) -> Unit,
        isStillCurrent: () -> Boolean = { true }
    ) {
        val selected = resolve(root, target, screenSignature, metrics)
        if (selected == null || !isStillCurrent()) {
            callback(false)
            return
        }
        if (!isStillCurrent()) {
            callback(false)
            return
        }
        if (selected.node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            callback(true)
            return
        }
        val currentBounds = Rect()
        selected.node.getBoundsInScreen(currentBounds)
        if (selected.node.packageName?.toString() != root.packageName?.toString() ||
            !selected.node.isVisibleToUser || !selected.node.isEnabled ||
            selected.node.isPassword || currentBounds != selected.bounds ||
            !isStillCurrent()
        ) {
            callback(false)
            return
        }
        dispatchClick(Rect(selected.bounds), callback)
    }
}
