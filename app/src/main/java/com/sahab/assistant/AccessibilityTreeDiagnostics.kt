package com.sahab.assistant

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import org.json.JSONArray
import org.json.JSONObject
import java.util.ArrayDeque

/**
 * Explicit, in-memory Accessibility tree inspection.
 *
 * The report never stores node text, content descriptions, hints, or screenshots.
 * Only exact generic control labels from a small allowlist may be emitted.
 */
internal object AccessibilityTreeDiagnostics {
    const val MAX_NODES = 500
    const val MAX_DEPTH = 24
    private const val SCHEMA_VERSION = 1

    internal data class NodeRecord(
        val snapshotId: String,
        val depth: Int,
        val className: String,
        val viewIdResourceName: String?,
        val semanticLabel: String?,
        val childCount: Int,
        val bounds: InteractionBounds?,
        val editable: Boolean,
        val focused: Boolean,
        val clickable: Boolean,
        val longClickable: Boolean,
        val enabled: Boolean,
        val visible: Boolean,
        val scrollable: Boolean,
        val checkable: Boolean,
        val checked: Boolean,
        val selected: Boolean,
        val actionFlags: Int
    )

    internal data class Report(
        val packageName: String,
        val windowId: Int,
        val nodes: List<NodeRecord>,
        val redactedSubtreeCount: Int,
        val truncated: Boolean
    ) {
        fun toJson(): String {
            val nodeArray = JSONArray()
            nodes.forEach { node ->
                nodeArray.put(JSONObject().apply {
                    put("id", node.snapshotId)
                    put("depth", node.depth)
                    put("class", node.className)
                    put("viewId", node.viewIdResourceName ?: JSONObject.NULL)
                    put("semanticLabel", node.semanticLabel ?: JSONObject.NULL)
                    put("childCount", node.childCount)
                    put("bounds", node.bounds?.let { bounds ->
                        JSONObject().apply {
                            put("left", bounds.left)
                            put("top", bounds.top)
                            put("right", bounds.right)
                            put("bottom", bounds.bottom)
                        }
                    } ?: JSONObject.NULL)
                    put("editable", node.editable)
                    put("focused", node.focused)
                    put("clickable", node.clickable)
                    put("longClickable", node.longClickable)
                    put("enabled", node.enabled)
                    put("visible", node.visible)
                    put("scrollable", node.scrollable)
                    put("checkable", node.checkable)
                    put("checked", node.checked)
                    put("selected", node.selected)
                    put("actionFlags", node.actionFlags)
                })
            }
            return JSONObject().apply {
                put("schemaVersion", SCHEMA_VERSION)
                put("packageName", packageName)
                put("windowId", windowId)
                put("nodeCount", nodes.size)
                put("redactedSubtreeCount", redactedSubtreeCount)
                put("truncated", truncated)
                put("nodes", nodeArray)
            }.toString()
        }
    }

    /**
     * Capture one live application root. Call only from an explicit,
     * user-initiated diagnostics/export flow; this method does not persist data.
     */
    fun capture(
        root: AccessibilityNodeInfo,
        expectedPackage: String
    ): Report? {
        if (expectedPackage.isBlank()) return null
        val actualPackage = root.packageName?.toString().orEmpty()
        if (actualPackage != expectedPackage) return null

        data class Pending(val node: AccessibilityNodeInfo, val id: String, val depth: Int)
        val pending = ArrayDeque<Pending>()
        val records = ArrayList<NodeRecord>()
        var redacted = 0
        var truncated = false
        pending.addLast(Pending(root, "n0", 0))

        while (pending.isNotEmpty()) {
            if (records.size >= MAX_NODES) {
                truncated = true
                break
            }
            val item = pending.removeFirst()
            val node = item.node

            val sensitiveEditable = node.isPassword ||
                (node.isEditable &&
                    AccessibilityNodeQueries.editableFieldSensitivity(node) !=
                    InteractionFieldSensitivity.NORMAL)
            if (sensitiveEditable) {
                redacted++
                continue
            }

            val boundsRect = Rect()
            runCatching { node.getBoundsInScreen(boundsRect) }
            val bounds = boundsRect.takeIf {
                it.width() > 0 && it.height() > 0
            }?.let { InteractionBounds(it.left, it.top, it.right, it.bottom) }

            val semanticLabel = AccessibilityDiagnosticLabelPolicy.safeToken(
                node.text?.toString(),
                node.contentDescription?.toString(),
                node.hintText?.toString()
            )
            val viewId = node.viewIdResourceName
                ?.takeIf(AccessibilityDiagnosticLabelPolicy::isSafeResourceId)

            records += NodeRecord(
                snapshotId = item.id,
                depth = item.depth,
                className = node.className?.toString().orEmpty().take(160),
                viewIdResourceName = viewId,
                semanticLabel = semanticLabel,
                childCount = node.childCount.coerceAtLeast(0),
                bounds = bounds,
                editable = node.isEditable,
                focused = node.isFocused,
                clickable = node.isClickable,
                longClickable = node.isLongClickable,
                enabled = node.isEnabled,
                visible = node.isVisibleToUser,
                scrollable = node.isScrollable,
                checkable = node.isCheckable,
                checked = node.isChecked,
                selected = node.isSelected,
                actionFlags = node.actions
            )

            if (item.depth >= MAX_DEPTH) {
                if (node.childCount > 0) truncated = true
                continue
            }
            for (index in 0 until node.childCount) {
                val child = runCatching { node.getChild(index) }.getOrNull() ?: continue
                pending.addLast(Pending(child, "${item.id}.$index", item.depth + 1))
            }
        }

        return Report(
            packageName = actualPackage,
            windowId = root.windowId,
            nodes = records,
            redactedSubtreeCount = redacted,
            truncated = truncated
        )
    }
}

/** Maps exact, generic UI labels to tokens; arbitrary user text is never emitted. */
internal object AccessibilityDiagnosticLabelPolicy {
    private val canonicalLabels = mapOf(
        "send" to "send",
        "send message" to "send",
        "إرسال" to "send",
        "ارسال" to "send",
        "إرسال رسالة" to "send",
        "ارسال رسالة" to "send",
        "search" to "search",
        "بحث" to "search",
        "message" to "message",
        "رسالة" to "message",
        "attach" to "attach",
        "attachment" to "attach",
        "إرفاق" to "attach",
        "رجوع" to "back",
        "back" to "back",
        "close" to "close",
        "إغلاق" to "close",
        "done" to "done",
        "تم" to "done",
        "next" to "next",
        "التالي" to "next",
        "submit" to "submit",
        "إرسال" to "send"
    )

    fun safeToken(vararg candidates: String?): String? =
        candidates.asSequence()
            .filterNotNull()
            .map(::normalize)
            .mapNotNull(canonicalLabels::get)
            .firstOrNull()

    fun isSafeResourceId(value: String): Boolean =
        value.length <= 240 &&
            value.matches(Regex("[A-Za-z0-9_.:/$-]+")) &&
            value.contains(":id/")

    private fun normalize(value: String): String =
        value.trim()
            .lowercase()
            .replace(Regex("[\\u064B-\\u065F\\u0670]"), "")
            .replace(Regex("\\s+"), " ")
}
