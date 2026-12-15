package com.sahab.assistant

import android.content.Context
import android.graphics.Rect
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.security.MessageDigest

/**
 * Stores privacy-minimized structural screen context only.
 *
 * Text, content descriptions, screenshots, contact names and message contents
 * are deliberately excluded from this persistent memory. Geometry and control
 * state help detect layout changes; they are observations, not click scripts.
 */
object ScreenContextMemory {
    private const val PREFS = "sahab_screen_context"

    fun capture(context: Context, event: AccessibilityEvent, root: AccessibilityNodeInfo) {
        val structure = ArrayList<String>()
        collectStructure(root, structure, 0)
        val signatureInput = structure.sorted().joinToString("|")
        val signature = MessageDigest.getInstance("SHA-256")
            .digest(signatureInput.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        val packageName = root.packageName?.toString()?.takeIf { it.isNotBlank() }
            ?: event.packageName?.toString().orEmpty()
        val preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val previousPackage = preferences.getString("package", null)
        val previousSignature = preferences.getString("signature", null)

        // Learn only same-app structural transitions. User-visible content is
        // excluded from this fingerprint; the graph is advisory, never an action script.
        if (previousPackage == packageName && !previousSignature.isNullOrBlank()) {
            ScreenTransitionGraphMemory.record(context, packageName, previousSignature, signature)
        }

        preferences.edit()
            .putString("package", packageName)
            .putString(
                "window_class",
                root.className?.toString()?.takeIf { it.isNotBlank() }
                    ?: event.className?.toString().orEmpty()
            )
            .putString("signature", signature)
            .putInt("interactive_count", structure.size)
            .putInt("event_type", event.eventType)
            .putLong("updated_at", System.currentTimeMillis())
            .apply()
    }

    fun currentPackage(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("package", null)

    fun currentSignature(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("signature", null)

    /**
     * Computes a transient signature from the supplied live root. Unlike the
     * persisted last-event signature, this never returns a cached observation.
     */
    fun liveSignature(root: AccessibilityNodeInfo): String? {
        val structure = ArrayList<String>()
        collectStructure(root, structure, 0)
        if (structure.isEmpty()) return null
        val signatureInput = structure.sorted().joinToString("|")
        return MessageDigest.getInstance("SHA-256")
            .digest(signatureInput.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }

    /**
     * Records the semantic shape of actionable controls without persisting
     * their labels or values. Bounds are included so a layout relocation can
     * invalidate an old visual/navigation observation.
     */
    private fun collectStructure(
        node: AccessibilityNodeInfo,
        output: MutableList<String>,
        depth: Int
    ) {
        if (depth > 30 || output.size >= 500 || !node.isVisibleToUser || node.isPassword) return
        if (node.isEditable &&
            AccessibilityNodeQueries.editableFieldSensitivity(node) != InteractionFieldSensitivity.NORMAL
        ) return

        val relevant = node.isClickable || node.isFocusable || node.isEditable ||
            node.isScrollable || node.isCheckable || node.isLongClickable
        if (relevant) {
            val bounds = Rect()
            node.getBoundsInScreen(bounds)
            output.add(
                listOf(
                    depth.toString(),
                    node.className?.toString().orEmpty(),
                    node.viewIdResourceName.orEmpty(),
                    bounds.left.toString(),
                    bounds.top.toString(),
                    bounds.right.toString(),
                    bounds.bottom.toString(),
                    node.isClickable.toString(),
                    node.isLongClickable.toString(),
                    node.isFocusable.toString(),
                    node.isFocused.toString(),
                    node.isEditable.toString(),
                    node.isScrollable.toString(),
                    node.isCheckable.toString(),
                    node.isChecked.toString(),
                    node.isSelected.toString(),
                    node.isEnabled.toString()
                ).joinToString(":")
            )
        }
        for (index in 0 until node.childCount) {
            node.getChild(index)?.let { collectStructure(it, output, depth + 1) }
        }
    }
}
