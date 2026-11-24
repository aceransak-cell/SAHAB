package com.sahab.assistant

import android.content.Context
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.security.MessageDigest

/**
 * Stores structural screen context only. Text, screenshots, contact names and message contents
 * are deliberately excluded from this memory.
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
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(
                "package",
                root.packageName?.toString()?.takeIf { it.isNotBlank() }
                    ?: event.packageName?.toString().orEmpty()
            )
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

    private fun collectStructure(node: AccessibilityNodeInfo, output: MutableList<String>, depth: Int) {
        if (depth > 30 || output.size >= 500 || !node.isVisibleToUser || node.isPassword) return
        if (node.isClickable || node.isFocusable || node.isEditable) {
            output.add(
                listOf(
                    node.className?.toString().orEmpty(),
                    node.viewIdResourceName.orEmpty(),
                    node.isClickable.toString(),
                    node.isFocusable.toString(),
                    node.isEditable.toString()
                ).joinToString(":")
            )
        }
        for (index in 0 until node.childCount) {
            node.getChild(index)?.let { collectStructure(it, output, depth + 1) }
        }
    }
}
