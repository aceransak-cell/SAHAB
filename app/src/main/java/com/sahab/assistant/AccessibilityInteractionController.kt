package com.sahab.assistant

import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Owns direct interaction with the active app's accessibility tree.
 *
 * This controller deliberately requires unambiguous targets and uses OCR only
 * as a guarded fallback through AccessibilityOcrTargetMapper.
 */
internal class AccessibilityInteractionController(
    private val service: SahabAccessibilityService,
    private val screenFingerprint: () -> String
) {
    fun clickOrdinal(index: Int): Boolean {
        val root = service.rootInActiveWindow ?: return false
        val selected = AccessibilityOrdinalTargetResolver.resolve(
            root,
            index,
            service.resources.displayMetrics.density,
            screenFingerprint()
        ) ?: return false
        if (selected.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true

        val bounds = Rect()
        selected.getBoundsInScreen(bounds)
        if (bounds.width() <= 0 || bounds.height() <= 0) return false
        val path = Path().apply { moveTo(bounds.exactCenterX(), bounds.exactCenterY()) }
        return dispatchTap(path)
    }

    fun submitSearch(): Boolean {
        val root = service.rootInActiveWindow ?: return false
        val field = findFocusedEditable(root, 0)
        if (field != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            field.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)) return true
        return clickAnyLabel(listOf("بحث", "Search", "Go", "ابحث"))
    }

    fun typeIntoSearchField(value: String): Boolean {
        val cleanValue = VoiceCommandParser.removeEmoji(value)
        if (cleanValue.isBlank()) return false
        val root = service.rootInActiveWindow ?: return false
        val candidates = mutableListOf<AccessibilityNodeInfo>()
        AccessibilityNodeQueries.collectEditableCandidates(root, candidates, 0)
        if (candidates.isEmpty()) return false

        fun score(node: AccessibilityNodeInfo): Int {
            val label = listOf(
                node.hintText?.toString().orEmpty(),
                node.contentDescription?.toString().orEmpty(),
                node.viewIdResourceName.orEmpty(),
                node.text?.toString().orEmpty()
            ).joinToString(" ").lowercase()
            return when {
                listOf("search", "بحث", "ابحث", "query").any(label::contains) -> 10
                node.isFocused -> 8
                else -> 0
            }
        }

        val ranked = candidates.map { it to score(it) }.sortedByDescending { it.second }
        val best = ranked.first()
        val selected = when {
            best.second > 0 && ranked.count { it.second == best.second } == 1 -> best.first
            candidates.size == 1 -> candidates.first()
            else -> return false
        }
        selected.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        selected.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        return selected.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, cleanValue)
        })
    }

    fun dragBetweenLabels(source: String, destination: String): Boolean {
        val root = service.rootInActiveWindow ?: return false
        val start = resolveUniqueScreenTarget(root, normalizeLabel(source))?.bounds ?: return false
        val end = resolveUniqueScreenTarget(root, normalizeLabel(destination))?.bounds ?: return false
        if (start == end || start.contains(end.exactCenterX().toInt(), end.exactCenterY().toInt())) return false
        val path = Path().apply {
            moveTo(start.exactCenterX(), start.exactCenterY())
            lineTo(end.exactCenterX(), end.exactCenterY())
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 700L))
            .build()
        return service.dispatchGesture(gesture, null, null)
    }

    fun longPressByLabel(target: String): Boolean {
        val root = service.rootInActiveWindow ?: return false
        val selected = resolveUniqueScreenTarget(root, normalizeLabel(target)) ?: return false
        if (selected.node.isClickable &&
            selected.node.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK)) return true
        val path = Path().apply {
            moveTo(selected.bounds.exactCenterX(), selected.bounds.exactCenterY())
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 850L))
            .build()
        return service.dispatchGesture(gesture, null, null)
    }


    /**
     * Executes only when exactly one fresh clickable accessibility node has the
     * exact bounds returned by visual grounding. Visual coordinates alone never tap.
     */
    fun clickByBounds(expected: ScreenElementBounds): Boolean {
        if (!expected.isValid) return false
        val root = service.rootInActiveWindow ?: return false
        val matches = ArrayList<AccessibilityNodeInfo>(2)

        fun collect(node: AccessibilityNodeInfo, depth: Int) {
            if (depth > 40 || matches.size > 1 || !node.isVisibleToUser ||
                !node.isEnabled || node.isPassword
            ) return

            if (node.isClickable) {
                val bounds = Rect()
                node.getBoundsInScreen(bounds)
                if (bounds.left == expected.left && bounds.top == expected.top &&
                    bounds.right == expected.right && bounds.bottom == expected.bottom
                ) {
                    matches.add(node)
                }
            }

            for (index in 0 until node.childCount) {
                val child = node.getChild(index) ?: continue
                collect(child, depth + 1)
            }
        }

        collect(root, 0)
        return matches.size == 1 &&
            matches.single().performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    fun clickByViewId(viewId: String): Boolean {
        val root = service.rootInActiveWindow ?: return false
        val requestedId = viewId.trim().removePrefix("@id/").removePrefix("id/")
        if (requestedId.isBlank()) return false
        val qualifiedId = if (requestedId.contains(":id/")) {
            requestedId
        } else {
            "${root.packageName}:id/$requestedId"
        }
        val matches = try {
            root.findAccessibilityNodeInfosByViewId(qualifiedId)
        } catch (_: Exception) {
            emptyList()
        }.filter { it.isVisibleToUser && it.isEnabled && !it.isPassword }
        if (matches.size != 1) return false

        var target: AccessibilityNodeInfo? = matches.first()
        var depth = 0
        while (target != null && depth < 8 &&
            !(target.isClickable && target.isEnabled && target.isVisibleToUser)
        ) {
            target = target.parent
            depth++
        }
        val clickable = target ?: matches.first()
        if (!clickable.isVisibleToUser || !clickable.isEnabled) return false
        return clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    fun clickByLabel(target: String): Boolean {
        val root = service.rootInActiveWindow ?: return false
        val accessibilityResult = clickUniqueMatchingNode(root, normalizeLabel(target))
        if (accessibilityResult != null) return accessibilityResult
        return clickOcrMappedTarget(root, target)
    }

    fun clickAnyLabel(labels: List<String>): Boolean = labels.any { clickByLabel(it) }

    private fun clickOcrMappedTarget(root: AccessibilityNodeInfo, target: String): Boolean =
        AccessibilityOcrTargetMapper.click(
            root,
            target,
            screenFingerprint(),
            service.resources.displayMetrics
        ) { bounds ->
            val path = Path().apply {
                moveTo(bounds.exactCenterX(), bounds.exactCenterY())
            }
            dispatchTap(path)
        }

    private fun resolveUniqueScreenTarget(
        root: AccessibilityNodeInfo,
        wanted: String
    ): ResolvedAccessibilityTarget? = AccessibilityTargetResolver.resolveUnique(
        root,
        wanted,
        service.resources.displayMetrics.density
    )

    private fun clickUniqueMatchingNode(root: AccessibilityNodeInfo, wanted: String): Boolean? {
        val selected = resolveUniqueScreenTarget(root, wanted) ?: return null
        if (selected.node.isClickable &&
            selected.node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
        val path = Path().apply {
            moveTo(selected.bounds.exactCenterX(), selected.bounds.exactCenterY())
        }
        return dispatchTap(path)
    }

    private fun dispatchTap(path: Path): Boolean = service.dispatchGesture(
        GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 80L))
            .build(),
        null,
        null
    )

    private fun findFocusedEditable(
        node: AccessibilityNodeInfo,
        depth: Int
    ): AccessibilityNodeInfo? = AccessibilityNodeQueries.findFocusedEditable(node, depth)

    private fun normalizeLabel(value: String): String =
        AccessibilityTargetResolver.normalizeLabel(value)
}
