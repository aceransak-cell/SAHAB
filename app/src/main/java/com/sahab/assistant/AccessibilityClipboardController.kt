package com.sahab.assistant

import android.accessibilityservice.AccessibilityService
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Performs guarded clipboard copy/paste against the currently focused editable field.
 * Password fields and unverified clipboard contents are excluded.
 */
internal class AccessibilityClipboardController(
    private val service: AccessibilityService
) {

    fun copyFocusedText(): Boolean {
        val root = service.rootInActiveWindow ?: return false
        val clipboard = service.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

        fun readClipboard(): String? = try {
            clipboard.primaryClip?.takeIf { it.itemCount > 0 }
                ?.getItemAt(0)?.coerceToText(service)?.toString()
        } catch (_: Exception) {
            null
        }

        fun isReasonableCopy(value: String?, sourceText: String?): Boolean {
            if (value.isNullOrBlank() || value.length > 100_000) return false
            val source = sourceText.orEmpty()
            return source.isBlank() || source.contains(value)
        }

        fun selectedText(node: AccessibilityNodeInfo): String? {
            if (node.isPassword) return null
            val value = node.text?.toString().orEmpty()
            val start = node.textSelectionStart
            val end = node.textSelectionEnd
            return if (value.isNotBlank() && start >= 0 && end > start && end <= value.length) {
                value.substring(start, end).takeIf { it.isNotBlank() }
            } else null
        }

        fun writeAndVerify(value: String): Boolean {
            if (value.isBlank() || value.length > 100_000) return false
            return try {
                clipboard.setPrimaryClip(ClipData.newPlainText("SAHAB", value))
                readClipboard() == value
            } catch (_: Exception) {
                false
            }
        }

        fun copyNode(node: AccessibilityNodeInfo): Boolean {
            val previous = readClipboard()
            val accepted = node.performAction(AccessibilityNodeInfo.ACTION_COPY)
            if (!accepted) return false
            val copied = readClipboard()
            return copied != previous && isReasonableCopy(copied, node.text?.toString())
        }

        val field = AccessibilityNodeQueries.findFocusedEditable(root)
        if (field != null) {
            selectedText(field)?.let { return writeAndVerify(it) }
            if (copyNode(field)) return true
        }

        fun visit(node: AccessibilityNodeInfo, depth: Int): Boolean {
            if (depth > 30 || !node.isVisibleToUser || node.isPassword) return false
            selectedText(node)?.let { return writeAndVerify(it) }
            if (node.isFocused && copyNode(node)) return true
            for (index in 0 until node.childCount) {
                val child = node.getChild(index) ?: continue
                if (visit(child, depth + 1)) return true
            }
            return false
        }
        return visit(root, 0)
    }

    fun pasteIntoFocusedField(): Boolean {
        val root = service.rootInActiveWindow ?: return false
        val field = AccessibilityNodeQueries.findFocusedEditable(root) ?: return false
        val before = field.text?.toString().orEmpty()
        val clipboard = service.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val pastedText = try {
            clipboard.primaryClip?.takeIf { it.itemCount > 0 }
                ?.getItemAt(0)?.coerceToText(service)?.toString()
        } catch (_: Exception) {
            null
        } ?: return false
        if (pastedText.isEmpty() || pastedText.length > 100_000) return false

        val start = field.textSelectionStart
        val end = field.textSelectionEnd
        val hasValidSelection = start >= 0 && end >= start && end <= before.length
        val expected = if (hasValidSelection) {
            before.substring(0, start) + pastedText + before.substring(end)
        } else {
            null
        }
        if (expected == before) return false

        val accepted = field.performAction(AccessibilityNodeInfo.ACTION_PASTE)
        val refreshed = service.rootInActiveWindow?.let {
            AccessibilityNodeQueries.findFocusedEditable(it)?.text?.toString()
        }
        if (accepted && refreshed != null && refreshed != before) return true

        if (expected == null) return false
        val set = field.performAction(
            AccessibilityNodeInfo.ACTION_SET_TEXT,
            Bundle().apply {
                putCharSequence(
                    AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                    expected
                )
            }
        )
        val actual = service.rootInActiveWindow?.let {
            AccessibilityNodeQueries.findFocusedEditable(it)?.text?.toString()
        }
        return set && actual == expected
    }
}
