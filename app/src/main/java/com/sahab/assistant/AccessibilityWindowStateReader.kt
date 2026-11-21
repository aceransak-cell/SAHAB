package com.sahab.assistant

import android.view.accessibility.AccessibilityNodeInfo

/**
 * Reads the active accessibility window's package and modal semantics.
 */
internal object AccessibilityWindowStateReader {

    fun currentModalState(root: AccessibilityNodeInfo?): ModalState {
        root ?: return ModalState.NONE
        val labels = ArrayList<String>()

        fun collect(node: AccessibilityNodeInfo, depth: Int) {
            if (depth > 20 || labels.size >= 200 || node.isPassword) return
            if (depth > 0 && !node.isVisibleToUser) return
            node.text?.toString()?.takeIf { it.isNotBlank() }?.let(labels::add)
            node.contentDescription?.toString()?.takeIf { it.isNotBlank() }?.let(labels::add)
            for (index in 0 until node.childCount) {
                val child = node.getChild(index) ?: continue
                collect(child, depth + 1)
            }
        }

        collect(root, 0)
        return ModalStateClassifier.classify(
            root.packageName?.toString().orEmpty(),
            root.className?.toString().orEmpty(),
            labels
        )
    }

    fun activePackageName(root: AccessibilityNodeInfo?): String? =
        root?.packageName?.toString()

    fun isPackageForeground(root: AccessibilityNodeInfo?, packageName: String): Boolean =
        root?.packageName?.toString() == packageName

    fun hasExternalWindow(root: AccessibilityNodeInfo?, ownPackageName: String): Boolean {
        val current = root?.packageName?.toString() ?: return false
        return current != ownPackageName
    }
}
