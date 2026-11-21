package com.sahab.assistant

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Owns safe, verified editing of focused external text fields.
 * Text policy and undo history remain delegated to their dedicated domain classes.
 */
internal class AccessibilityTextEditingController(
    private val service: AccessibilityService
) {

    fun typeIntoFocusedField(value: String): Boolean {
        val root = service.rootInActiveWindow ?: return false
        val field = AccessibilityNodeQueries.findFocusedEditable(root, 0) ?: return false
        return field.performAction(
            AccessibilityNodeInfo.ACTION_SET_TEXT,
            Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value) }
        )
    }

    fun deletePreviousWordInFocusedField(): Boolean {
        val root = service.rootInActiveWindow ?: return false
        val field = AccessibilityNodeQueries.findFocusedEditable(root, 0) ?: return false
        val before = field.text?.toString().orEmpty()
        val cursor = field.textSelectionEnd.takeIf { it in 0..before.length } ?: before.length
        val expected = TextEditingPolicy.deletePreviousWord(before, cursor) ?: return false
        return applyVerifiedTextEdit(field, before, expected)
    }

    fun deleteSelectionInFocusedField(): Boolean {
        val root = service.rootInActiveWindow ?: return false
        val field = AccessibilityNodeQueries.findFocusedEditable(root, 0) ?: return false
        val before = field.text?.toString().orEmpty()
        val expected = TextEditingPolicy.deleteSelection(
            before, field.textSelectionStart, field.textSelectionEnd
        ) ?: return false
        return applyVerifiedTextEdit(field, before, expected)
    }

    fun clearFocusedField(): Boolean {
        val root = service.rootInActiveWindow ?: return false
        val field = AccessibilityNodeQueries.findFocusedEditable(root, 0) ?: return false
        val before = field.text?.toString().orEmpty()
        if (before.isEmpty()) return false
        return applyVerifiedTextEdit(field, before, "")
    }

    fun insertNewLineInFocusedField(): Boolean {
        val root = service.rootInActiveWindow ?: return false
        val field = AccessibilityNodeQueries.findFocusedEditable(root, 0) ?: return false
        if (!field.isMultiLine) return false
        val before = field.text?.toString().orEmpty()
        val expected = TextEditingPolicy.insertAtSelection(
            before, "\n", field.textSelectionStart, field.textSelectionEnd
        )
        if (expected == before) return false
        return applyVerifiedTextEdit(field, before, expected)
    }

    fun replaceTextInFocusedField(oldText: String, newText: String): Boolean {
        val root = service.rootInActiveWindow ?: return false
        val field = AccessibilityNodeQueries.findFocusedEditable(root, 0) ?: return false
        val before = field.text?.toString().orEmpty()
        val cleanReplacement = VoiceCommandParser.removeEmoji(newText)
        val expected = TextEditingPolicy.replaceUnique(before, oldText, cleanReplacement) ?: return false
        return applyVerifiedTextEdit(field, before, expected)
    }

    fun undoLastTextEdit(): Boolean {
        val root = service.rootInActiveWindow ?: return false
        val field = AccessibilityNodeQueries.findFocusedEditable(root, 0) ?: return false
        val packageName = root.packageName?.toString().orEmpty()
        val identity = textFieldIdentity(field)
        val current = field.text?.toString().orEmpty()
        val previous = TextEditHistory.undoValue(packageName, identity, current) ?: return false
        val restored = applyVerifiedTextEdit(field, current, previous, recordUndo = false)
        if (restored) TextEditHistory.consume()
        return restored
    }

    private fun applyVerifiedTextEdit(
        field: AccessibilityNodeInfo,
        before: String,
        expected: String,
        recordUndo: Boolean = true
    ): Boolean {
        if (field.isPassword || expected.length > 10_000) return false
        val root = service.rootInActiveWindow ?: return false
        val packageName = root.packageName?.toString().orEmpty()
        if (packageName.isBlank()) return false
        val identity = textFieldIdentity(field)
        val accepted = field.performAction(
            AccessibilityNodeInfo.ACTION_SET_TEXT,
            Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, expected)
            }
        )
        val actual = service.rootInActiveWindow?.let { AccessibilityNodeQueries.findFocusedEditable(it, 0)?.text?.toString() }
        val verified = accepted && actual == expected
        if (verified && recordUndo) {
            TextEditHistory.record(packageName, identity, before, expected)
        }
        return verified
    }

    private fun textFieldIdentity(field: AccessibilityNodeInfo): String {
        val bounds = Rect()
        field.getBoundsInScreen(bounds)
        return listOf(
            field.viewIdResourceName.orEmpty(),
            field.className?.toString().orEmpty(),
            field.hintText?.toString().orEmpty(),
            field.contentDescription?.toString().orEmpty(),
            bounds.left, bounds.top, bounds.right, bounds.bottom
        ).joinToString("|")
    }

    fun typeIntoMessageField(value: String): Boolean {
        if (value.isBlank()) return false
        val root = service.rootInActiveWindow ?: return false
        if (root.packageName?.toString() != "com.openai.chatgpt") return false
        val candidates = mutableListOf<AccessibilityNodeInfo>()
        collectEditableCandidates(root, candidates, 0)
        if (candidates.isEmpty()) return false

        fun score(node: AccessibilityNodeInfo): Int {
            val label = listOf(
                node.text?.toString().orEmpty(),
                node.contentDescription?.toString().orEmpty(),
                node.hintText?.toString().orEmpty(),
                node.viewIdResourceName.orEmpty()
            ).joinToString(" ").lowercase()
            return when {
                listOf("message", "ask anything", "اسأل", "اسال", "رسالة", "اكتب رسالتك",
                    "prompt", "composer", "message_input").any(label::contains) -> 10
                else -> 0
            }
        }

        val ranked = candidates.map { it to score(it) }.sortedByDescending { it.second }
        val bestScore = ranked.first().second
        val selected = if (bestScore > 0 && ranked.count { it.second == bestScore } == 1) {
            ranked.first().first
        } else {
            return false
        }
        selected.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        selected.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        return selected.performAction(
            AccessibilityNodeInfo.ACTION_SET_TEXT,
            Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
            }
        )
    }

    private fun collectEditableCandidates(
        node: AccessibilityNodeInfo,
        output: MutableList<AccessibilityNodeInfo>,
        depth: Int
    ) {
        if (depth > 30 || output.size >= 30) return
        if (node.isEditable && !node.isPassword && node.isVisibleToUser) output.add(node)
        for (index in 0 until node.childCount) {
            val child = node.getChild(index) ?: continue
            collectEditableCandidates(child, output, depth + 1)
        }
    }

    fun screenContainsText(expected: String): Boolean {
        if (expected.isBlank()) return false
        val root = service.rootInActiveWindow ?: return false
        val wanted = AccessibilityTargetResolver.normalizeLabel(expected)
        return containsVisibleText(root, wanted, 0)
    }

    private fun containsVisibleText(
        node: AccessibilityNodeInfo,
        wanted: String,
        depth: Int
    ): Boolean {
        if (depth > 30 || node.isPassword) return false
        val visible = if (node.isEditable) "" else AccessibilityTargetResolver.normalizeLabel(node.text?.toString().orEmpty())
        if (visible.contains(wanted)) return true
        for (index in 0 until node.childCount) {
            val child = node.getChild(index) ?: continue
            if (containsVisibleText(child, wanted, depth + 1)) return true
        }
        return false
    }

    fun appendToFocusedField(value: String): Boolean {
        val cleanValue = VoiceCommandParser.removeEmoji(value)
        if (cleanValue.isBlank()) return false
        val root = service.rootInActiveWindow ?: return false
        val field = AccessibilityNodeQueries.findFocusedEditable(root, 0) ?: return false
        val current = field.text?.toString().orEmpty()
        val combined = TextEditingPolicy.append(current, cleanValue) ?: return false
        return applyVerifiedTextEdit(field, current, combined)
    }

    fun hasFocusedTextField(): Boolean {
        val root = service.rootInActiveWindow ?: return false
        return AccessibilityNodeQueries.findFocusedEditable(root, 0) != null
    }

    private fun readFocusedFieldText(): String? {
        val root = service.rootInActiveWindow ?: return null
        val field = AccessibilityNodeQueries.findFocusedEditable(root, 0) ?: return null
        if (field.isPassword || !field.isVisibleToUser) return null
        return field.text?.toString()
    }

    fun typeIntoFocusedFieldVerified(value: String): Pair<Boolean, String?> {
        val cleanValue = VoiceCommandParser.removeEmoji(value)
        if (cleanValue.isEmpty()) return false to null
        val root = service.rootInActiveWindow ?: return false to null
        val field = AccessibilityNodeQueries.findFocusedEditable(root, 0) ?: return false to null
        if (!field.isEnabled || !field.isVisibleToUser) return false to null
        val accepted = field.performAction(
            AccessibilityNodeInfo.ACTION_SET_TEXT,
            Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, cleanValue)
            }
        )
        val actual = service.rootInActiveWindow?.let { AccessibilityNodeQueries.findFocusedEditable(it, 0)?.text?.toString() }
        return (accepted && actual == cleanValue) to actual
    }

}
