package com.sahab.assistant

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import java.security.MessageDigest

/**
 * Creates a stable signature for the visible accessibility tree.
 * The service supplies the current root; this class owns fingerprint policy only.
 */
internal object ScreenFingerprint {

    fun create(root: AccessibilityNodeInfo?): String {
        root ?: return ""
        val parts = ArrayList<String>()

        fun collect(node: AccessibilityNodeInfo, depth: Int) {
            if (depth > 24 || parts.size >= 350 || node.isPassword) return
            if (depth > 0 && !node.isVisibleToUser) return

            val text = (node.text?.toString().orEmpty() + " " +
                node.contentDescription?.toString().orEmpty()).trim()
            if (text.isNotBlank() || node.isClickable || node.isScrollable) {
                val bounds = Rect()
                node.getBoundsInScreen(bounds)
                if (bounds.width() > 0 && bounds.height() > 0) {
                    parts.add(listOf(
                        node.className?.toString().orEmpty(),
                        text.take(100),
                        bounds.left, bounds.top, bounds.right, bounds.bottom,
                        node.isClickable, node.isScrollable
                    ).joinToString("|"))
                }
            }

            for (index in 0 until node.childCount) {
                val child = node.getChild(index) ?: continue
                collect(child, depth + 1)
            }
        }

        collect(root, 0)
        val input = root.packageName?.toString().orEmpty() + "|" +
            root.className?.toString().orEmpty() + "|" + parts.joinToString(";")
        return MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }
}
