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

    fun copyFocusedText(): Boolean = copyFocusedTextTransaction().isVerifiedSuccess

    fun copyFocusedTextTransaction(): UniversalInteractionResult {
        fun result(
            outcome: ActionOutcome,
            target: InteractionTargetSnapshot?,
            evidence: ActionEvidenceSource,
            reason: String
        ) = UniversalInteractionResult(
            action = UniversalInteractionAction.COPY,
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
            return result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "STALE_TARGET_BEFORE_COPY")
        }

        val beforeText = fieldBefore.text?.toString()
        val beforeSelectionStart = fieldBefore.textSelectionStart
        val beforeSelectionEnd = fieldBefore.textSelectionEnd
        val copyValue = ClipboardCopyPolicy.resolveText(
            beforeText,
            beforeSelectionStart,
            beforeSelectionEnd,
            MAX_COPY_CHARS
        ) ?: return result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "NO_VALID_COPY_VALUE")

        return InteractionSessionCoordinator.withLease(
            targetBefore,
            UniversalInputRoute.CLIPBOARD,
            onBusy = {
                result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "INTERACTION_SESSION_BUSY")
            }
        ) {
            val rootCurrent = service.rootInActiveWindow
                ?: return@withLease result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "WINDOW_LOST_BEFORE_COPY")
            val fieldCurrent = AccessibilityNodeQueries.findUniqueFocusedEditable(rootCurrent)
                ?: return@withLease result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "TARGET_LOST_BEFORE_COPY")
            val targetCurrent = snapshotFor(fieldCurrent, rootCurrent)
                ?: return@withLease result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "TARGET_NOT_IDENTIFIABLE_BEFORE_COPY")
            if (!targetBefore.identifiesSameTarget(targetCurrent) ||
                service.currentInteractionGeneration() != targetBefore.generation ||
                fieldCurrent.text?.toString() != beforeText ||
                fieldCurrent.textSelectionStart != beforeSelectionStart ||
                fieldCurrent.textSelectionEnd != beforeSelectionEnd
            ) return@withLease result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "TARGET_OR_SELECTION_CHANGED_BEFORE_COPY")

            val clipboard = service.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            try {
                clipboard.setPrimaryClip(ClipData.newPlainText("SAHAB", copyValue))
            } catch (_: Exception) {
                return@withLease result(ActionOutcome.AMBIGUOUS, targetBefore, ActionEvidenceSource.NONE, "CLIPBOARD_WRITE_UNCONFIRMED")
            }
            val copied = try {
                clipboard.primaryClip?.takeIf { it.itemCount > 0 }
                    ?.getItemAt(0)?.coerceToText(service)?.toString()
            } catch (_: Exception) {
                null
            }
            if (copied == copyValue) {
                result(ActionOutcome.VERIFIED_SUCCESS, targetBefore, ActionEvidenceSource.CLIPBOARD, "CLIPBOARD_CONTENT_VERIFIED")
            } else {
                result(ActionOutcome.AMBIGUOUS, targetBefore, ActionEvidenceSource.CLIPBOARD, "CLIPBOARD_POSTCONDITION_UNVERIFIED")
            }
        }
    }

    /**
     * Copies only through ChatGPT's dedicated code-block copy control.
     * It never reads message text, OCR text, image text, or a focused editor.
     * Ambiguous/multiple controls are rejected rather than guessed.
     */
    fun copyChatGptCodeBlock(): Boolean =
        copyChatGptCodeBlockTransaction().isVerifiedSuccess

    /**
     * One-shot ChatGPT code-copy transaction. The dedicated control is resolved
     * uniquely, bound to its window/node generation, and clicked only while the
     * shared clipboard lease is held. Clipboard payload is never retained.
     */
    fun copyChatGptCodeBlockTransaction(): UniversalInteractionResult {
        fun result(
            outcome: ActionOutcome,
            target: InteractionTargetSnapshot?,
            evidence: ActionEvidenceSource,
            reason: String
        ) = UniversalInteractionResult(
            action = UniversalInteractionAction.COPY,
            outcome = outcome,
            route = UniversalInputRoute.CLIPBOARD,
            target = target,
            evidenceSource = evidence,
            reasonCode = reason
        )

        val acceptedLabels = setOf(
            "copy code",
            "copy code block",
            "نسخ الكود",
            "نسخ الشيفرة",
            "نسخ التعليمات البرمجية"
        )
        fun normalizeLabel(value: CharSequence?): String =
            value?.toString()?.trim()?.lowercase()
                ?.replace(Regex("\\s+"), " ")
                .orEmpty()

        fun resolveUniqueControl(): Pair<AccessibilityNodeInfo, InteractionTargetSnapshot>? {
            val root = service.rootInActiveWindow ?: return null
            if (root.packageName?.toString() != "com.openai.chatgpt") return null
            val targets = linkedMapOf<String, Pair<AccessibilityNodeInfo, InteractionTargetSnapshot>>()
            var visited = 0
            fun collect(node: AccessibilityNodeInfo, depth: Int) {
                if (depth > 30 || ++visited > 1500 || !node.isVisibleToUser ||
                    !node.isEnabled || node.isPassword
                ) return
                val isCodeCopyControl = listOf(node.text, node.contentDescription, node.hintText)
                    .any { normalizeLabel(it) in acceptedLabels }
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
                        val snapshot = snapshotFor(clickable, root)
                        if (snapshot != null) {
                            val key = listOf(
                                snapshot.packageName, snapshot.windowId,
                                snapshot.viewIdResourceName, snapshot.className,
                                snapshot.bounds, snapshot.generation
                            ).joinToString("|")
                            targets[key] = clickable to snapshot
                        }
                    }
                }
                for (index in 0 until node.childCount) {
                    val child = node.getChild(index) ?: continue
                    collect(child, depth + 1)
                }
            }
            collect(root, 0)
            return targets.values.singleOrNull()
        }

        val (controlBefore, targetBefore) = resolveUniqueControl()
            ?: return result(ActionOutcome.VERIFIED_FAILURE, null, ActionEvidenceSource.NONE, "NO_UNIQUE_CHATGPT_CODE_COPY_CONTROL")
        if (targetBefore.generation != service.currentInteractionGeneration()) {
            return result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "STALE_CODE_COPY_TARGET")
        }
        val clipboard = service.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        fun clipboardText(): String? = try {
            clipboard.primaryClip?.takeIf { it.itemCount > 0 }
                ?.getItemAt(0)?.coerceToText(service)?.toString()
        } catch (_: Exception) {
            null
        }
        return InteractionSessionCoordinator.withLease(
            targetBefore,
            UniversalInputRoute.CLIPBOARD,
            onBusy = {
                result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "INTERACTION_SESSION_BUSY")
            }
        ) {
            val (controlCurrent, targetCurrent) = resolveUniqueControl()
                ?: return@withLease result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "CODE_COPY_CONTROL_LOST_OR_AMBIGUOUS")
            if (!targetBefore.identifiesSameTarget(targetCurrent) ||
                service.currentInteractionGeneration() != targetBefore.generation
            ) return@withLease result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "CODE_COPY_TARGET_CHANGED_BEFORE_CLICK")

            // Snapshot clipboard only after lease acquisition so an unrelated
            // clipboard update while waiting cannot be mistaken for this click.
            val previousClipboard = clipboardText()
            val accepted = try {
                controlCurrent.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            } catch (_: Exception) {
                false
            }
            if (!accepted) {
                return@withLease result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "CODE_COPY_CLICK_REJECTED")
            }

            val postRoot = service.rootInActiveWindow
            if (postRoot?.packageName?.toString() != "com.openai.chatgpt" ||
                service.currentInteractionGeneration() != targetBefore.generation
            ) {
                return@withLease result(ActionOutcome.AMBIGUOUS, targetBefore, ActionEvidenceSource.NONE, "CODE_COPY_ACCEPTED_BUT_WINDOW_CHANGED")
            }
            val copied = clipboardText()
            if (copied.isNullOrBlank() || copied.length > MAX_COPY_CHARS || copied == previousClipboard) {
                result(ActionOutcome.AMBIGUOUS, targetBefore, ActionEvidenceSource.CLIPBOARD, "CODE_COPY_ACCEPTED_BUT_CLIPBOARD_CHANGE_UNVERIFIED")
            } else {
                result(ActionOutcome.VERIFIED_SUCCESS, targetBefore, ActionEvidenceSource.CLIPBOARD, "CODE_COPY_CLIPBOARD_CHANGED")
            }
        }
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
                observedSelectionEnd = fieldAfter.textSelectionEnd,
                expectedPayloadStart = start,
                expectedPayloadLength = pastedText.length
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
            val currentClipboard = try {
                clipboard.primaryClip?.takeIf { it.itemCount > 0 }
                    ?.getItemAt(0)?.coerceToText(service)?.toString()
            } catch (_: Exception) {
                null
            }
            if (!targetBefore.identifiesSameTarget(currentSnapshot) ||
                service.currentInteractionGeneration() != targetBefore.generation ||
                !ClipboardPastePolicy.isPreDispatchStateValid(
                    expectedFieldText = before,
                    observedFieldText = currentField.text?.toString().orEmpty(),
                    expectedSelectionStart = start,
                    expectedSelectionEnd = end,
                    observedSelectionStart = currentField.textSelectionStart,
                    observedSelectionEnd = currentField.textSelectionEnd,
                    expectedClipboardText = pastedText,
                    observedClipboardText = currentClipboard
                )
            ) {
                return@withLease result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "TARGET_SELECTION_OR_CLIPBOARD_CHANGED_BEFORE_PASTE")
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
