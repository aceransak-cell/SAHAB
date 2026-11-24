package com.sahab.assistant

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
    private val service: SahabAccessibilityService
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

    /**
     * Copies only through ChatGPT's dedicated code-block copy control.
     * It never reads message text, OCR text, image text, or a focused editor.
     * Ambiguous/multiple controls are rejected rather than guessed.
     */
    fun copyChatGptCodeBlock(): Boolean {
        val root = service.rootInActiveWindow ?: return false
        if (root.packageName?.toString() != "com.openai.chatgpt") return false

        val clipboard = service.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        fun clipboardText(): String? = try {
            clipboard.primaryClip?.takeIf { it.itemCount > 0 }
                ?.getItemAt(0)?.coerceToText(service)?.toString()
        } catch (_: Exception) {
            null
        }

        val previous = clipboardText()
        val acceptedLabels = setOf(
            "copy code",
            "copy code block",
            "نسخ الكود",
            "نسخ الشيفرة",
            "نسخ التعليمات البرمجية"
        )
        val targets = linkedMapOf<String, AccessibilityNodeInfo>()

        fun normalizeLabel(value: CharSequence?): String =
            value?.toString()?.trim()?.lowercase()
                ?.replace(Regex("\\s+"), " ")
                .orEmpty()

        fun collect(node: AccessibilityNodeInfo, depth: Int) {
            if (depth > 30 || targets.size > 40 || !node.isVisibleToUser ||
                !node.isEnabled || node.isPassword
            ) return

            val labels = listOf(node.text, node.contentDescription, node.hintText)
            val isCodeCopyControl = labels.any { normalizeLabel(it) in acceptedLabels }
            if (isCodeCopyControl) {
                var clickable: AccessibilityNodeInfo? = node
                var parentDepth = 0
                while (clickable != null && parentDepth < 6 &&
                    (!clickable.isClickable || !clickable.isEnabled || !clickable.isVisibleToUser)
                ) {
                    clickable = clickable.parent
                    parentDepth++
                }
                if (clickable != null) {
                    val bounds = android.graphics.Rect()
                    clickable.getBoundsInScreen(bounds)
                    val key = listOf(
                        clickable.viewIdResourceName.orEmpty(),
                        bounds.left, bounds.top, bounds.right, bounds.bottom
                    ).joinToString("|")
                    targets[key] = clickable
                }
            }

            for (index in 0 until node.childCount) {
                val child = node.getChild(index) ?: continue
                collect(child, depth + 1)
            }
        }

        collect(root, 0)
        if (targets.size != 1) return false

        val clicked = targets.values.single().performAction(AccessibilityNodeInfo.ACTION_CLICK)
        if (!clicked) return false

        val copied = clipboardText() ?: return false
        return copied.isNotBlank() &&
            copied.length <= MAX_COPY_CHARS &&
            copied != previous
    }

    /**
     * One-shot paste transaction bound to a unique safe editor. Clipboard data
     * is used only in memory and is never returned in result metadata or logged.
     */
    fun pasteIntoFocusedFieldTransaction(): UniversalInteractionResult {
        fun result(
            outcome: ActionOutcome,
            target: InteractionTargetSnapshot?,
            evidence: ActionEvidenceSource,
            reason: String
        ) = UniversalInteractionResult(
            action = UniversalInteractionAction.INSERT,
            outcome = outcome,
            route = UniversalInputRoute.CLIPBOARD,
            target = target,
            evidenceSource = evidence,
            reasonCode = reason
        )

        val rootBefore = service.rootInActiveWindow
            ?: return result(ActionOutcome.VERIFIED_FAILURE, null, ActionEvidenceSource.NONE, "NO_ACTIVE_WINDOW")
        val fieldBefore = AccessibilityNodeQueries.findUniqueFocusedEditable(rootBefore)
            ?: return result(ActionOutcome.VERIFIED_FAILURE, null, ActionEvidenceSource.NONE, "NO_UNIQUE_SAFE_TARGET")
        val targetBefore = snapshotFor(fieldBefore, rootBefore)
            ?: return result(ActionOutcome.VERIFIED_FAILURE, null, ActionEvidenceSource.NONE, "TARGET_NOT_IDENTIFIABLE")
        if (targetBefore.generation != service.currentInteractionGeneration()) {
            return result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "STALE_TARGET_BEFORE_PASTE")
        }

        val clipboard = service.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val pastedText = try {
            clipboard.primaryClip?.takeIf { it.itemCount > 0 }
                ?.getItemAt(0)?.coerceToText(service)?.toString()
        } catch (_: Exception) {
            null
        } ?: return result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "CLIPBOARD_UNAVAILABLE")
        if (pastedText.isEmpty() || pastedText.length > 100_000) {
            return result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "INVALID_CLIPBOARD_LENGTH")
        }

        val before = fieldBefore.text?.toString().orEmpty()
        val start = fieldBefore.textSelectionStart
        val end = fieldBefore.textSelectionEnd
        if (start < 0 || end < start || end > before.length) {
            return result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "INVALID_SELECTION_RANGE")
        }
        val expected = before.substring(0, start) + pastedText + before.substring(end)
        if (expected == before || expected.length > 100_000) {
            return result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "NO_EFFECT_OR_RESULT_TOO_LARGE")
        }

        fun currentTarget(): Pair<AccessibilityNodeInfo, InteractionTargetSnapshot>? {
            val root = service.rootInActiveWindow ?: return null
            val field = AccessibilityNodeQueries.findUniqueFocusedEditable(root) ?: return null
            val snapshot = snapshotFor(field, root) ?: return null
            return field to snapshot
        }

        fun verifyAcceptedMutation(
            acceptedTarget: InteractionTargetSnapshot,
            reasonPrefix: String
        ): UniversalInteractionResult {
            val after = currentTarget()
                ?: return result(ActionOutcome.AMBIGUOUS, acceptedTarget, ActionEvidenceSource.NONE, "${reasonPrefix}_TARGET_UNAVAILABLE")
            val (fieldAfter, targetAfter) = after
            if (!acceptedTarget.identifiesSameTarget(targetAfter)) {
                return result(ActionOutcome.AMBIGUOUS, acceptedTarget, ActionEvidenceSource.NONE, "${reasonPrefix}_TARGET_CHANGED")
            }
            val verified = ClipboardPastePolicy.isPasteVerified(
                expectedText = expected,
                observedText = fieldAfter.text?.toString(),
                expectedCursor = start.toLong() + pastedText.length,
                observedSelectionStart = fieldAfter.textSelectionStart,
                observedSelectionEnd = fieldAfter.textSelectionEnd
            )
            return if (verified) {
                result(ActionOutcome.VERIFIED_SUCCESS, acceptedTarget, ActionEvidenceSource.FOCUSED_TEXT, "${reasonPrefix}_TEXT_AND_SELECTION_VERIFIED")
            } else {
                // The platform accepted a mutation request. A failed or missing
                // postcondition is ambiguous, not proof that nothing changed.
                result(ActionOutcome.AMBIGUOUS, acceptedTarget, ActionEvidenceSource.FOCUSED_TEXT, "${reasonPrefix}_POSTCONDITION_UNVERIFIED")
            }
        }

        return InteractionSessionCoordinator.withLease(
            targetBefore,
            UniversalInputRoute.CLIPBOARD,
            onBusy = {
                result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "INTERACTION_SESSION_BUSY")
            }
        ) {
            val beforeDispatch = currentTarget()
                ?: return@withLease result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "TARGET_LOST_BEFORE_PASTE")
            val (currentField, currentSnapshot) = beforeDispatch
            if (!targetBefore.identifiesSameTarget(currentSnapshot) ||
                service.currentInteractionGeneration() != targetBefore.generation ||
                currentField.text?.toString().orEmpty() != before
            ) {
                return@withLease result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "TARGET_OR_TEXT_CHANGED_BEFORE_PASTE")
            }

            val pasteAccepted = currentField.performAction(AccessibilityNodeInfo.ACTION_PASTE)
            if (pasteAccepted) {
                // Accepted-but-unverifiable is terminal: never issue ACTION_SET_TEXT
                // or another paste after this point.
                return@withLease verifyAcceptedMutation(targetBefore, "PASTE")
            }

            // ACTION_SET_TEXT is a fallback only after an explicit ACTION_PASTE
            // rejection, and only if the same target still owns focus/generation.
            val beforeFallback = currentTarget()
                ?: return@withLease result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "TARGET_LOST_AFTER_PASTE_REJECTION")
            val (fallbackField, fallbackTarget) = beforeFallback
            if (!targetBefore.identifiesSameTarget(fallbackTarget) ||
                service.currentInteractionGeneration() != targetBefore.generation ||
                fallbackField.text?.toString().orEmpty() != before
            ) {
                return@withLease result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "TARGET_CHANGED_BEFORE_FALLBACK")
            }
            val fallbackAccepted = fallbackField.performAction(
                AccessibilityNodeInfo.ACTION_SET_TEXT,
                Bundle().apply {
                    putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, expected)
                }
            )
            if (!fallbackAccepted) {
                return@withLease result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "FALLBACK_ACTION_REJECTED")
            }
            verifyAcceptedMutation(targetBefore, "FALLBACK")
        }
    }

    fun pasteIntoFocusedField(): Boolean =
        pasteIntoFocusedFieldTransaction().isVerifiedSuccess

    private fun snapshotFor(
        field: AccessibilityNodeInfo,
        root: AccessibilityNodeInfo
    ): InteractionTargetSnapshot? {
        val bounds = android.graphics.Rect()
        field.getBoundsInScreen(bounds)
        val snapshot = InteractionTargetSnapshot(
            packageName = field.packageName?.toString()
                ?.takeIf { it.isNotBlank() }
                ?: root.packageName?.toString().orEmpty(),
            windowId = field.windowId,
            viewIdResourceName = field.viewIdResourceName,
            className = field.className?.toString().orEmpty(),
            bounds = bounds.takeIf { it.width() > 0 && it.height() > 0 }?.let {
                InteractionBounds(it.left, it.top, it.right, it.bottom)
            },
            generation = service.currentInteractionGeneration()
        )
        return snapshot.takeIf { it.isIdentifiable }
    }
}
