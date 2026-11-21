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
    private companion object {
        const val MAX_COPY_CHARS = 100_000
    }

    fun copyFocusedText(): Boolean {
        val root = service.rootInActiveWindow ?: return false
        val clipboard = service.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

        fun readClipboard(): String? = try {
            clipboard.primaryClip?.takeIf { it.itemCount > 0 }
                ?.getItemAt(0)?.coerceToText(service)?.toString()
        } catch (_: Exception) {
            null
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
            if (value.isBlank() || value.length > MAX_COPY_CHARS) return false
            return try {
                clipboard.setPrimaryClip(ClipData.newPlainText("SAHAB", value))
                readClipboard() == value
            } catch (_: Exception) {
                false
            }
        }

        fun copyNode(node: AccessibilityNodeInfo): Boolean {
            val previous = readClipboard()
            if (!node.performAction(AccessibilityNodeInfo.ACTION_COPY)) return false
            val copied = readClipboard()
            return !copied.isNullOrBlank() &&
                copied.length <= MAX_COPY_CHARS &&
                copied != previous &&
                (node.text.isNullOrBlank() || node.text.toString().contains(copied))
        }

        val field = AccessibilityNodeQueries.findFocusedEditable(root)
        if (field != null) {
            selectedText(field)?.let { return writeAndVerify(it) }
            val fieldValue = field.text?.toString().orEmpty()
            if (fieldValue.isNotBlank()) return writeAndVerify(fieldValue)
            if (copyNode(field)) return true
        }

        fun findSelection(node: AccessibilityNodeInfo, depth: Int): String? {
            if (depth > 30 || !node.isVisibleToUser || node.isPassword) return null
            selectedText(node)?.let { return it }
            for (index in 0 until node.childCount) {
                val child = node.getChild(index) ?: continue
                findSelection(child, depth + 1)?.let { return it }
            }
            return null
        }

        findSelection(root, 0)?.let { return writeAndVerify(it) }

        // When the user explicitly says "copy the text" without selecting a
        // range, copy readable visible text rather than silently requiring a
        // prior manual selection. Password nodes remain excluded by the reader.
        val visibleText = linkedSetOf<String>().also {
            AccessibilityNodeQueries.collectVisibleText(root, it)
        }.joinToString("\n").trim()
        return writeAndVerify(visibleText)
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
