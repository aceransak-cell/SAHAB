package com.sahab.assistant

import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo

/** Prefix of the root element identifier produced by AccessibilityScreenSnapshotReader. */
private const val ROOT_SNAPSHOT_ID = "n0"

/**
 * Owns safe, verified editing of focused external text fields.
 * Text policy and undo history remain delegated to their dedicated domain classes.
 */
internal class AccessibilityTextEditingController(
    private val service: SahabAccessibilityService
) {

    /**
     * Focus the only visible, enabled, non-password editable control in the
     * active application. This lets a bare voice "write" request enter
     * dictation without forcing the user to tap an already identifiable field.
     * Multiple editors are deliberately treated as ambiguous.
     */
    fun focusUniqueEditableField(): Boolean {
        val rootBefore = service.currentApplicationRoot() ?: return false
        val candidates = mutableListOf<AccessibilityNodeInfo>()
        AccessibilityNodeQueries.collectEditableCandidates(rootBefore, candidates, 0)
        val eligible = candidates.filter { node ->
            node.isVisibleToUser && node.isEnabled && node.isEditable &&
                node.isFocusable &&
                AccessibilityNodeQueries.editableFieldSensitivity(node) == InteractionFieldSensitivity.NORMAL
        }
        val selected = eligible.singleOrNull() ?: return false
        val targetBefore = snapshotFor(selected, rootBefore) ?: return false
        if (!selected.isFocused &&
            !selected.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        ) return false

        val (rootAfter, focusedAfter) = service.focusedEditableApplicationTarget()
            ?: return false
        val targetAfter = snapshotFor(focusedAfter, rootAfter) ?: return false
        return focusedAfter.isFocused &&
            rootBefore.packageName?.toString() == rootAfter.packageName?.toString() &&
            targetBefore.identifiesSameTarget(targetAfter)
    }

    /**
     * Prepares the field a text write should target, focusing it when necessary.
     *
     * Before this existed, every write path required the user to have focused a
     * field already, so writing only worked if they had tapped the field first.
     * The decision of which field to use belongs to
     * [TextTargetPreparationPolicy]; this method supplies the screen, applies the
     * focus request, and verifies that focus actually landed on the intended
     * target.
     *
     * A returned [TextTargetPreparation.Ready] with `requiresFocus = false` means
     * the field is focused and the existing focused-field write path may run. Any
     * rejection is returned as-is so the caller can report a specific reason
     * instead of failing silently.
     */
    fun prepareTextTarget(targetHint: String? = null): TextTargetPreparation {
        val snapshot = runCatching {
            AccessibilityScreenSnapshotReader.capture(service)
        }.getOrNull() ?: return TextTargetPreparation.Rejected(
            TextTargetRejection.NO_EDITABLE_FIELD, 0
        )
        return prepareTextTarget(snapshot, targetHint)
    }

    /** Applies [TextTargetPreparationPolicy] to an already captured screen. */
    fun prepareTextTarget(
        snapshot: ScreenSemanticSnapshot,
        targetHint: String? = null
    ): TextTargetPreparation {
        val decision = TextTargetPreparationPolicy.prepare(
            elements = snapshot.elements,
            screenWidth = snapshot.screenWidth,
            screenHeight = snapshot.screenHeight,
            targetHint = targetHint
        )
        if (decision !is TextTargetPreparation.Ready) return decision
        // An already focused field needs no focus request and no verification.
        if (!decision.requiresFocus) return decision

        val root = service.currentApplicationRoot() ?: return TextTargetPreparation.Rejected(
            TextTargetRejection.TARGET_DISAPPEARED, decision.candidateCount
        )
        // The snapshot is not authoritative by the time we act: the screen may have
        // changed between capture and focus. Resolving the node again and rechecking
        // its state keeps us from focusing something that is no longer there.
        val node = resolveNodeBySnapshotId(root, decision.elementId)
            ?: return TextTargetPreparation.Rejected(
                TextTargetRejection.TARGET_DISAPPEARED, decision.candidateCount
            )
        if (!node.isVisibleToUser || !node.isEnabled || !node.isEditable) {
            return TextTargetPreparation.Rejected(
                TextTargetRejection.TARGET_DISAPPEARED, decision.candidateCount
            )
        }
        val targetBefore = snapshotFor(node, root) ?: return TextTargetPreparation.Rejected(
            TextTargetRejection.TARGET_DISAPPEARED, decision.candidateCount
        )
        if (!node.isFocused &&
            !node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        ) {
            return TextTargetPreparation.Rejected(
                TextTargetRejection.FOCUS_REFUSED, decision.candidateCount
            )
        }

        val (rootAfter, focusedAfter) = service.focusedEditableApplicationTarget()
            ?: return TextTargetPreparation.Rejected(
                TextTargetRejection.FOCUS_REFUSED, decision.candidateCount
            )
        val targetAfter = snapshotFor(focusedAfter, rootAfter)
            ?: return TextTargetPreparation.Rejected(
                TextTargetRejection.FOCUS_REFUSED, decision.candidateCount
            )
        val focusLanded = focusedAfter.isFocused &&
            root.packageName?.toString() == rootAfter.packageName?.toString() &&
            targetBefore.identifiesSameTarget(targetAfter)
        if (!focusLanded) {
            return TextTargetPreparation.Rejected(
                TextTargetRejection.FOCUS_REFUSED, decision.candidateCount
            )
        }
        return TextTargetPreparation.Ready(
            elementId = decision.elementId,
            requiresFocus = false,
            candidateCount = decision.candidateCount
        )
    }

    /**
     * Resolves a snapshot element back to a live node.
     *
     * [AccessibilityScreenSnapshotReader] identifies elements by their position in
     * the tree ("n0" then ".<childIndex>" per level), so the identifier is a
     * reproducible path rather than an opaque handle. Returns null when the tree
     * no longer has that path.
     */
    private fun resolveNodeBySnapshotId(
        root: AccessibilityNodeInfo,
        elementId: String
    ): AccessibilityNodeInfo? {
        if (!elementId.startsWith(ROOT_SNAPSHOT_ID)) return null
        val segments = elementId.removePrefix(ROOT_SNAPSHOT_ID)
        if (segments.isEmpty()) return root
        var node = root
        for (segment in segments.split('.')) {
            if (segment.isEmpty()) return null
            val index = segment.toIntOrNull() ?: return null
            if (index !in 0 until node.childCount) return null
            node = node.getChild(index) ?: return null
        }
        return node
    }

    /**
     * One-shot write transaction bound to the same Accessibility target before
     * and after mutation. Accepted-but-unverifiable writes are AMBIGUOUS and
     * must never be retried automatically.
     */
    fun typeIntoFocusedFieldTransaction(
        value: String,
        expectedPackage: String
    ): UniversalInteractionResult {
        fun result(
            outcome: ActionOutcome,
            target: InteractionTargetSnapshot?,
            evidence: ActionEvidenceSource,
            reason: String
        ) = UniversalInteractionResult(
            action = UniversalInteractionAction.WRITE,
            outcome = outcome,
            route = UniversalInputRoute.ACCESSIBILITY,
            target = target,
            evidenceSource = evidence,
            reasonCode = reason
        )

        if (value.isEmpty() || value.length > 10_000) {
            return result(
                ActionOutcome.VERIFIED_FAILURE,
                null,
                ActionEvidenceSource.NONE,
                "INVALID_TEXT_LENGTH"
            )
        }

        if (expectedPackage.isBlank()) {
            return result(ActionOutcome.VERIFIED_FAILURE, null, ActionEvidenceSource.NONE, "EXPECTED_PACKAGE_REQUIRED")
        }
        val (rootBefore, fieldBefore) = service.focusedEditableApplicationTarget()
            ?: return result(ActionOutcome.VERIFIED_FAILURE, null, ActionEvidenceSource.NONE, "NO_UNIQUE_SAFE_TARGET")
        if (rootBefore.packageName?.toString() != expectedPackage) {
            return result(ActionOutcome.VERIFIED_FAILURE, null, ActionEvidenceSource.NONE, "EXPECTED_PACKAGE_MISMATCH")
        }
        val targetBefore = snapshotFor(fieldBefore, rootBefore)
            ?: return result(ActionOutcome.VERIFIED_FAILURE, null, ActionEvidenceSource.NONE, "TARGET_NOT_IDENTIFIABLE")

        if (targetBefore.generation != service.currentInteractionGeneration()) {
            return result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "STALE_TARGET_BEFORE_WRITE")
        }

        return InteractionSessionCoordinator.withLease(
            targetBefore,
            UniversalInputRoute.ACCESSIBILITY,
            onBusy = {
                result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "INTERACTION_SESSION_BUSY")
            }
        ) {
            val (rootCurrent, fieldCurrent) = service.focusedEditableApplicationTarget()
            ?: return@withLease result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "TARGET_LOST_BEFORE_WRITE")
            if (rootCurrent.packageName?.toString() != expectedPackage) {
                return@withLease result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "EXPECTED_PACKAGE_CHANGED_BEFORE_WRITE")
            }
            val currentTarget = snapshotFor(fieldCurrent, rootCurrent)
                ?: return@withLease result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "TARGET_NOT_IDENTIFIABLE_BEFORE_WRITE")
            if (!targetBefore.identifiesSameTarget(currentTarget) ||
                service.currentInteractionGeneration() != targetBefore.generation
            ) {
                return@withLease result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "TARGET_CHANGED_BEFORE_WRITE")
            }

            val accepted = fieldCurrent.performAction(
                AccessibilityNodeInfo.ACTION_SET_TEXT,
                Bundle().apply {
                    putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
                }
            )
            if (!accepted) {
                return@withLease result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "ACTION_REJECTED")
            }

            val (rootAfter, fieldAfter) = service.focusedEditableApplicationTarget()
            ?: return@withLease result(ActionOutcome.AMBIGUOUS, targetBefore, ActionEvidenceSource.NONE, "TARGET_UNAVAILABLE_AFTER_ACCEPT")
            if (rootAfter.packageName?.toString() != expectedPackage) {
                return@withLease result(ActionOutcome.AMBIGUOUS, targetBefore, ActionEvidenceSource.NONE, "EXPECTED_PACKAGE_CHANGED_AFTER_ACCEPT")
            }
            val targetAfter = snapshotFor(fieldAfter, rootAfter)
                ?: return@withLease result(ActionOutcome.AMBIGUOUS, targetBefore, ActionEvidenceSource.NONE, "TARGET_NOT_IDENTIFIABLE_AFTER_ACCEPT")
            if (!targetBefore.identifiesSameTarget(targetAfter)) {
                return@withLease result(ActionOutcome.AMBIGUOUS, targetBefore, ActionEvidenceSource.NONE, "TARGET_IDENTITY_CHANGED_AFTER_ACCEPT")
            }
            val textVerified = fieldAfter.text?.toString() == value
            val outcome = AcceptedMutationPostconditionPolicy.outcome(
                sameTarget = true,
                postconditionVerified = textVerified
            )
            result(
                outcome,
                targetBefore,
                ActionEvidenceSource.FOCUSED_TEXT,
                if (textVerified) "TEXT_MATCHED_ON_SAME_TARGET"
                else "TEXT_POSTCONDITION_MISMATCH_AFTER_ACCEPT"
            )
        }
    }

    private fun snapshotFor(
        field: AccessibilityNodeInfo,
        root: AccessibilityNodeInfo
    ): InteractionTargetSnapshot? {
        val bounds = Rect()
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

    private fun setFocusedSelectionTransaction(
        start: Int,
        end: Int,
        expectedText: String,
        reason: String
    ): UniversalInteractionResult {
        fun result(
            outcome: ActionOutcome,
            target: InteractionTargetSnapshot?,
            evidence: ActionEvidenceSource,
            code: String
        ) = UniversalInteractionResult(
            action = UniversalInteractionAction.SELECT,
            outcome = outcome,
            route = UniversalInputRoute.ACCESSIBILITY,
            target = target,
            evidenceSource = evidence,
            reasonCode = code
        )

        val (rootBefore, fieldBefore) = service.focusedEditableApplicationTarget()
            ?: return result(ActionOutcome.VERIFIED_FAILURE, null, ActionEvidenceSource.NONE, "NO_UNIQUE_SAFE_TARGET")
        val targetBefore = snapshotFor(fieldBefore, rootBefore)
            ?: return result(ActionOutcome.VERIFIED_FAILURE, null, ActionEvidenceSource.NONE, "TARGET_NOT_IDENTIFIABLE")
        val currentText = fieldBefore.text?.toString().orEmpty()
        val textLength = currentText.length
        if (currentText != expectedText || start < 0 || end < start || end > textLength) {
            return result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "INVALID_SELECTION_RANGE")
        }
        if (targetBefore.generation != service.currentInteractionGeneration()) {
            return result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "STALE_TARGET_BEFORE_SELECT")
        }

        return InteractionSessionCoordinator.withLease(
            targetBefore,
            UniversalInputRoute.ACCESSIBILITY,
            onBusy = {
                result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "INTERACTION_SESSION_BUSY")
            }
        ) {
            val (rootCurrent, fieldCurrent) = service.focusedEditableApplicationTarget()
            ?: return@withLease result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "TARGET_LOST_BEFORE_SELECT")
            val currentTarget = snapshotFor(fieldCurrent, rootCurrent)
                ?: return@withLease result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "TARGET_NOT_IDENTIFIABLE_BEFORE_SELECT")
            if (!targetBefore.identifiesSameTarget(currentTarget) ||
                service.currentInteractionGeneration() != targetBefore.generation ||
                fieldCurrent.text?.toString().orEmpty() != expectedText
            ) {
                return@withLease result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "TARGET_OR_TEXT_CHANGED_BEFORE_SELECT")
            }

            val accepted = fieldCurrent.performAction(
                AccessibilityNodeInfo.ACTION_SET_SELECTION,
                Bundle().apply {
                    putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, start)
                    putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, end)
                }
            )
            if (!accepted) {
                return@withLease result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "SELECTION_ACTION_REJECTED")
            }
            val (rootAfter, fieldAfter) = service.focusedEditableApplicationTarget()
            ?: return@withLease result(ActionOutcome.AMBIGUOUS, targetBefore, ActionEvidenceSource.NONE, "TARGET_UNAVAILABLE_AFTER_SELECT")
            val targetAfter = snapshotFor(fieldAfter, rootAfter)
                ?: return@withLease result(ActionOutcome.AMBIGUOUS, targetBefore, ActionEvidenceSource.NONE, "TARGET_NOT_IDENTIFIABLE_AFTER_SELECT")
            if (!targetBefore.identifiesSameTarget(targetAfter)) {
                return@withLease result(ActionOutcome.AMBIGUOUS, targetBefore, ActionEvidenceSource.NONE, "TARGET_CHANGED_AFTER_SELECT")
            }
            val selectionVerified =
                fieldAfter.textSelectionStart == start && fieldAfter.textSelectionEnd == end
            val outcome = AcceptedMutationPostconditionPolicy.outcome(
                sameTarget = true,
                postconditionVerified = selectionVerified
            )
            result(
                outcome,
                targetBefore,
                ActionEvidenceSource.FOCUSED_TEXT,
                if (selectionVerified) "${reason}_VERIFIED"
                else "${reason}_POSTCONDITION_MISMATCH_AFTER_ACCEPT"
            )
        }
    }

    fun selectTextRangeTransaction(startText: String, endText: String): UniversalInteractionResult {
        if (startText.isBlank() || endText.isBlank()) {
            return UniversalInteractionResult(
                UniversalInteractionAction.SELECT,
                ActionOutcome.VERIFIED_FAILURE,
                UniversalInputRoute.ACCESSIBILITY,
                null,
                ActionEvidenceSource.NONE,
                "EMPTY_SELECTION_ANCHOR"
            )
        }
        val (root, field) = service.focusedEditableApplicationTarget()
            ?: return UniversalInteractionResult(
                UniversalInteractionAction.SELECT, ActionOutcome.VERIFIED_FAILURE,
                UniversalInputRoute.ACCESSIBILITY, null, ActionEvidenceSource.NONE, "NO_UNIQUE_SAFE_TARGET"
            )
        val value = field.text?.toString().orEmpty()
        val range = TextEditingPolicy.resolveUniqueRange(value, startText, endText)
            ?: return UniversalInteractionResult(
                UniversalInteractionAction.SELECT, ActionOutcome.VERIFIED_FAILURE,
                UniversalInputRoute.ACCESSIBILITY, null, ActionEvidenceSource.NONE,
                "SELECTION_ANCHORS_MISSING_OR_AMBIGUOUS"
            )
        return setFocusedSelectionTransaction(range.first, range.second, value, "RANGE_SELECTION")
    }

    fun selectAllTransaction(): UniversalInteractionResult {
        val (root, field) = service.focusedEditableApplicationTarget()
            ?: return UniversalInteractionResult(
                UniversalInteractionAction.SELECT, ActionOutcome.VERIFIED_FAILURE,
                UniversalInputRoute.ACCESSIBILITY, null, ActionEvidenceSource.NONE, "NO_UNIQUE_SAFE_TARGET"
            )
        val length = field.text?.length ?: 0
        if (length <= 0) {
            return UniversalInteractionResult(
                UniversalInteractionAction.SELECT, ActionOutcome.VERIFIED_FAILURE,
                UniversalInputRoute.ACCESSIBILITY, null, ActionEvidenceSource.NONE, "EMPTY_FIELD"
            )
        }
        return setFocusedSelectionTransaction(0, length, field.text?.toString().orEmpty(), "SELECT_ALL")
    }

    fun typeIntoFocusedField(value: String): Boolean {
        val expectedPackage = service.currentApplicationRoot()?.packageName?.toString().orEmpty()
        if (expectedPackage.isBlank()) return false
        return typeIntoFocusedFieldTransaction(value, expectedPackage).isVerifiedSuccess
    }

    fun deletePreviousWordInFocusedField(): Boolean =
        deletePreviousWordTransaction().isVerifiedSuccess

    fun deletePreviousWordTransaction(): UniversalInteractionResult {
        val (root, field) = service.focusedEditableApplicationTarget()
            ?: return editFailure(UniversalInteractionAction.DELETE, null, "NO_UNIQUE_SAFE_TARGET")
        val before = field.text?.toString().orEmpty()
        val selection = readSelection(field, before.length)
            ?: return editFailure(UniversalInteractionAction.DELETE, null, "SELECTION_UNAVAILABLE")
        if (selection.first != selection.second) {
            return editFailure(UniversalInteractionAction.DELETE, snapshotFor(field, root), "SELECTION_MUST_BE_COLLAPSED")
        }
        val cursor = selection.second
        val expected = TextEditingPolicy.deletePreviousWord(before, cursor)
            ?: return editFailure(UniversalInteractionAction.DELETE, snapshotFor(field, root), "NO_PREVIOUS_WORD")
        val expectedCursor = cursor - (before.length - expected.length)
        return applyVerifiedTextEditTransaction(
            field, before, expected, expectedCursor, selection.first, selection.second,
            UniversalInteractionAction.DELETE, "DELETE_PREVIOUS_WORD"
        )
    }

    fun deleteSelectionInFocusedField(): Boolean =
        deleteSelectionTransaction().isVerifiedSuccess

    fun deleteSelectionTransaction(): UniversalInteractionResult {
        val (root, field) = service.focusedEditableApplicationTarget()
            ?: return editFailure(UniversalInteractionAction.DELETE, null, "NO_UNIQUE_SAFE_TARGET")
        val before = field.text?.toString().orEmpty()
        val selection = readSelection(field, before.length)
            ?: return editFailure(UniversalInteractionAction.DELETE, snapshotFor(field, root), "SELECTION_UNAVAILABLE")
        val expected = TextEditingPolicy.deleteSelection(before, selection.first, selection.second)
            ?: return editFailure(UniversalInteractionAction.DELETE, snapshotFor(field, root), "NO_VALID_SELECTION")
        return applyVerifiedTextEditTransaction(
            field, before, expected, minOf(selection.first, selection.second),
            selection.first, selection.second, UniversalInteractionAction.DELETE, "DELETE_SELECTION"
        )
    }

    fun clearFocusedField(): Boolean =
        clearFocusedFieldTransaction().isVerifiedSuccess

    fun clearFocusedFieldTransaction(): UniversalInteractionResult {
        val (root, field) = service.focusedEditableApplicationTarget()
            ?: return editFailure(UniversalInteractionAction.DELETE, null, "NO_UNIQUE_SAFE_TARGET")
        val before = field.text?.toString().orEmpty()
        if (before.isEmpty()) {
            return editFailure(UniversalInteractionAction.DELETE, snapshotFor(field, root), "FIELD_ALREADY_EMPTY")
        }
        val selection = selectionSnapshot(field)
        return applyVerifiedTextEditTransaction(
            field, before, "", 0, selection.first, selection.second,
            UniversalInteractionAction.DELETE, "DELETE_ALL"
        )
    }

    fun insertNewLineInFocusedField(): Boolean =
        insertNewLineTransaction().isVerifiedSuccess

    fun insertNewLineTransaction(): UniversalInteractionResult {
        val (root, field) = service.focusedEditableApplicationTarget()
            ?: return editFailure(UniversalInteractionAction.INSERT, null, "NO_UNIQUE_SAFE_TARGET")
        if (!field.isMultiLine) {
            return editFailure(UniversalInteractionAction.INSERT, snapshotFor(field, root), "FIELD_NOT_MULTILINE")
        }
        val before = field.text?.toString().orEmpty()
        val selection = readSelection(field, before.length)
            ?: return editFailure(UniversalInteractionAction.INSERT, snapshotFor(field, root), "SELECTION_UNAVAILABLE")
        val insertionStart = minOf(selection.first, selection.second)
        val expected = TextEditingPolicy.insertAtSelection(before, "\n", selection.first, selection.second)
            ?: return editFailure(UniversalInteractionAction.INSERT, snapshotFor(field, root), "INVALID_SELECTION_RANGE")
        if (expected == before) {
            return editFailure(UniversalInteractionAction.INSERT, snapshotFor(field, root), "NO_TEXT_CHANGE")
        }
        return applyVerifiedTextEditTransaction(
            field, before, expected, insertionStart + 1, selection.first, selection.second,
            UniversalInteractionAction.INSERT, "INSERT_NEW_LINE"
        )
    }

    fun replaceTextInFocusedField(oldText: String, newText: String): Boolean =
        replaceTextTransaction(oldText, newText).isVerifiedSuccess

    fun replaceTextTransaction(oldText: String, newText: String): UniversalInteractionResult {
        val (root, field) = service.focusedEditableApplicationTarget()
            ?: return editFailure(UniversalInteractionAction.REPLACE, null, "NO_UNIQUE_SAFE_TARGET")
        val before = field.text?.toString().orEmpty()
        val cleanReplacement = VoiceCommandParser.removeEmoji(newText)
        val start = before.indexOf(oldText, ignoreCase = true)
        val expected = TextEditingPolicy.replaceUnique(before, oldText, cleanReplacement)
            ?: return editFailure(UniversalInteractionAction.REPLACE, snapshotFor(field, root), "REPLACEMENT_NOT_UNIQUE")
        val selection = selectionSnapshot(field)
        return applyVerifiedTextEditTransaction(
            field, before, expected, start + cleanReplacement.length,
            selection.first, selection.second, UniversalInteractionAction.REPLACE, "REPLACE_TEXT"
        )
    }

    fun undoLastTextEdit(): Boolean =
        undoLastTextEditTransaction().isVerifiedSuccess

    fun undoLastTextEditTransaction(): UniversalInteractionResult {
        val (root, field) = service.focusedEditableApplicationTarget()
            ?: return editFailure(UniversalInteractionAction.UNDO, null, "NO_UNIQUE_SAFE_TARGET")
        val packageName = root.packageName?.toString().orEmpty()
        val identity = textFieldIdentity(field, service.currentInteractionGeneration())
        val current = field.text?.toString().orEmpty()
        val entry = TextEditHistory.undoEntry(packageName, identity, current)
            ?: return editFailure(UniversalInteractionAction.UNDO, snapshotFor(field, root), "NO_VALID_UNDO_ENTRY")
        if (!TextEditHistoryPolicy.isSelectionRestorable(
                entry.before, entry.beforeSelectionStart, entry.beforeSelectionEnd
            )
        ) return editFailure(
            UniversalInteractionAction.UNDO,
            snapshotFor(field, root),
            "UNDO_SELECTION_SNAPSHOT_UNAVAILABLE"
        )
        val selection = selectionSnapshot(field)
        val result = applyVerifiedTextEditTransaction(
            field, current, entry.before, entry.beforeSelectionEnd,
            selection.first, selection.second,
            UniversalInteractionAction.UNDO, "UNDO_TEXT_EDIT", recordUndo = false,
            expectedSelectionStart = entry.beforeSelectionStart,
            expectedSelectionEnd = entry.beforeSelectionEnd
        )
        if (result.isVerifiedSuccess) TextEditHistory.consume()
        return result
    }

    private fun editFailure(
        action: UniversalInteractionAction,
        target: InteractionTargetSnapshot?,
        reason: String
    ) = UniversalInteractionResult(
        action, ActionOutcome.VERIFIED_FAILURE, UniversalInputRoute.ACCESSIBILITY,
        target, ActionEvidenceSource.NONE, reason
    )

    private fun selectionSnapshot(field: AccessibilityNodeInfo): Pair<Int, Int> =
        field.textSelectionStart to field.textSelectionEnd

    private fun readSelection(field: AccessibilityNodeInfo, textLength: Int): Pair<Int, Int>? {
        val start = field.textSelectionStart
        val end = field.textSelectionEnd
        if (start !in 0..textLength || end !in 0..textLength) return null
        return start to end
    }

    /**
     * All direct edits use one target-bound transaction. Android acceptance is
     * never enough: exact text and a collapsed cursor at the planned UTF-16
     * offset must be observed on the same target before success is reported.
     */
    private fun applyVerifiedTextEditTransaction(
        field: AccessibilityNodeInfo,
        before: String,
        expected: String,
        expectedCursor: Int,
        originalSelectionStart: Int,
        originalSelectionEnd: Int,
        action: UniversalInteractionAction,
        reason: String,
        recordUndo: Boolean = true,
        expectedSelectionStart: Int = expectedCursor,
        expectedSelectionEnd: Int = expectedCursor
    ): UniversalInteractionResult {
        if (field.isPassword || expected.length > 10_000 || expected == before ||
            expectedCursor !in 0..expected.length ||
            expectedSelectionStart !in 0..expected.length ||
            expectedSelectionEnd !in 0..expected.length
        ) return editFailure(action, null, "${reason}_INVALID_PLAN")

        val (rootBefore, currentField) = service.focusedEditableApplicationTarget()
            ?: return editFailure(action, null, "${reason}_NO_UNIQUE_TARGET")
        val packageName = rootBefore.packageName?.toString().orEmpty()
        if (packageName.isBlank()) return editFailure(action, null, "${reason}_PACKAGE_UNAVAILABLE")
        val targetBefore = snapshotFor(currentField, rootBefore)
            ?: return editFailure(action, null, "${reason}_TARGET_NOT_IDENTIFIABLE")
        val suppliedTarget = snapshotFor(field, rootBefore)
            ?: return editFailure(action, targetBefore, "${reason}_SUPPLIED_TARGET_INVALID")
        if (!targetBefore.identifiesSameTarget(suppliedTarget) ||
            targetBefore.generation != service.currentInteractionGeneration() ||
            currentField.text?.toString().orEmpty() != before ||
            currentField.textSelectionStart != originalSelectionStart ||
            currentField.textSelectionEnd != originalSelectionEnd
        ) return editFailure(action, targetBefore, "${reason}_STALE_PRECONDITION")

        return InteractionSessionCoordinator.withLease(
            targetBefore,
            UniversalInputRoute.ACCESSIBILITY,
            onBusy = {
                editFailure(action, targetBefore, "${reason}_INTERACTION_SESSION_BUSY")
            }
        ) {
            val (rootCurrent, fieldCurrent) = service.focusedEditableApplicationTarget()
            ?: return@withLease editFailure(action, targetBefore, "${reason}_TARGET_LOST_BEFORE_DISPATCH")
            val currentTarget = snapshotFor(fieldCurrent, rootCurrent)
                ?: return@withLease editFailure(action, targetBefore, "${reason}_TARGET_NOT_IDENTIFIABLE_BEFORE_DISPATCH")
            if (!targetBefore.identifiesSameTarget(currentTarget) ||
                service.currentInteractionGeneration() != targetBefore.generation ||
                fieldCurrent.text?.toString().orEmpty() != before ||
                fieldCurrent.textSelectionStart != originalSelectionStart ||
                fieldCurrent.textSelectionEnd != originalSelectionEnd
            ) return@withLease editFailure(action, targetBefore, "${reason}_PRECONDITION_CHANGED")

            val identity = textFieldIdentity(fieldCurrent, targetBefore.generation)
            val accepted = fieldCurrent.performAction(
                AccessibilityNodeInfo.ACTION_SET_TEXT,
                Bundle().apply {
                    putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, expected)
                }
            )
            if (!accepted) {
                return@withLease editFailure(action, targetBefore, "${reason}_ACTION_REJECTED")
            }

            val (rootAfter, fieldAfter) = service.focusedEditableApplicationTarget()
            ?: return@withLease editAmbiguous(action, targetBefore, "${reason}_TARGET_UNAVAILABLE_AFTER_ACCEPT")
            val targetAfter = snapshotFor(fieldAfter, rootAfter)
                ?: return@withLease editAmbiguous(action, targetBefore, "${reason}_TARGET_UNIDENTIFIABLE_AFTER_ACCEPT")
            if (!targetBefore.identifiesSameTarget(targetAfter)) {
                return@withLease editAmbiguous(action, targetBefore, "${reason}_TARGET_CHANGED_AFTER_ACCEPT")
            }

            if (fieldAfter.text?.toString() != expected) {
                return@withLease editAmbiguous(
                    action, targetBefore, "${reason}_TEXT_POSTCONDITION_MISMATCH_AFTER_ACCEPT"
                )
            }
            if (service.currentInteractionGeneration() != targetBefore.generation) {
                return@withLease editAmbiguous(
                    action, targetBefore, "${reason}_GENERATION_CHANGED_AFTER_TEXT_ACCEPT"
                )
            }

            // ACTION_SET_TEXT implementations differ in where they leave the
            // caret. Set the planned cursor explicitly, once, on the same target.
            val selectionAccepted = fieldAfter.performAction(
                AccessibilityNodeInfo.ACTION_SET_SELECTION,
                Bundle().apply {
                    putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, expectedSelectionStart)
                    putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, expectedSelectionEnd)
                }
            )
            if (!selectionAccepted) {
                return@withLease editAmbiguous(
                    action, targetBefore, "${reason}_CURSOR_ACTION_UNCONFIRMED_AFTER_TEXT_ACCEPT"
                )
            }

            val (rootVerified, fieldVerified) = service.focusedEditableApplicationTarget()
            ?: return@withLease editAmbiguous(action, targetBefore, "${reason}_TARGET_UNAVAILABLE_AFTER_CURSOR")
            val verifiedTarget = snapshotFor(fieldVerified, rootVerified)
                ?: return@withLease editAmbiguous(action, targetBefore, "${reason}_TARGET_UNIDENTIFIABLE_AFTER_CURSOR")
            if (!targetBefore.identifiesSameTarget(verifiedTarget)) {
                return@withLease editAmbiguous(action, targetBefore, "${reason}_TARGET_CHANGED_AFTER_CURSOR")
            }

            val textVerified = fieldVerified.text?.toString() == expected
            val postconditionVerified = TextEditPostconditionPolicy.isSelectionVerified(
                expectedText = expected,
                observedText = fieldVerified.text?.toString(),
                expectedSelectionStart = expectedSelectionStart,
                expectedSelectionEnd = expectedSelectionEnd,
                observedSelectionStart = fieldVerified.textSelectionStart,
                observedSelectionEnd = fieldVerified.textSelectionEnd
            )
            val outcome = AcceptedMutationPostconditionPolicy.outcome(
                sameTarget = true,
                postconditionVerified = postconditionVerified
            )
            if (outcome == ActionOutcome.VERIFIED_SUCCESS && recordUndo) {
                TextEditHistory.record(
                    packageName, identity, before, expected,
                    beforeSelectionStart = originalSelectionStart,
                    beforeSelectionEnd = originalSelectionEnd
                )
            }
            UniversalInteractionResult(
                action, outcome, UniversalInputRoute.ACCESSIBILITY, targetBefore,
                ActionEvidenceSource.FOCUSED_TEXT,
                when {
                    outcome == ActionOutcome.VERIFIED_SUCCESS -> "${reason}_TEXT_AND_CURSOR_VERIFIED"
                    !textVerified -> "${reason}_TEXT_POSTCONDITION_MISMATCH_AFTER_ACCEPT"
                    else -> "${reason}_CURSOR_POSTCONDITION_MISMATCH_AFTER_ACCEPT"
                }
            )
        }
    }

    private fun editAmbiguous(
        action: UniversalInteractionAction,
        target: InteractionTargetSnapshot?,
        reason: String
    ) = UniversalInteractionResult(
        action, ActionOutcome.AMBIGUOUS, UniversalInputRoute.ACCESSIBILITY,
        target, ActionEvidenceSource.NONE, reason
    )

    /**
     * Undo identity contains only structural target metadata. Hint and
     * content-description strings are deliberately excluded because apps may
     * populate them with user-provided or otherwise sensitive content.
     */
    private fun textFieldIdentity(
        field: AccessibilityNodeInfo,
        generation: Long
    ): String {
        val bounds = Rect()
        field.getBoundsInScreen(bounds)
        return listOf(
            field.windowId,
            field.viewIdResourceName.orEmpty(),
            field.className?.toString().orEmpty(),
            bounds.left, bounds.top, bounds.right, bounds.bottom,
            generation
        ).joinToString("|")
    }

    /**
     * Resolve ChatGPT's composer using its own labels, ancestor labels, focused
     * editable state and lower-screen composer geometry. Never choose an arbitrary
     * editable field when multiple candidates are plausible.
     */
    fun typeIntoMessageFieldTransaction(
        value: String,
        expectedPackage: String
    ): UniversalInteractionResult {
        fun result(
            outcome: ActionOutcome,
            target: InteractionTargetSnapshot?,
            evidence: ActionEvidenceSource,
            reason: String
        ) = UniversalInteractionResult(
            action = UniversalInteractionAction.WRITE,
            outcome = outcome,
            route = UniversalInputRoute.ACCESSIBILITY,
            target = target,
            evidenceSource = evidence,
            reasonCode = reason
        )

        if (value.isBlank() || value.length > 10_000) {
            return result(ActionOutcome.VERIFIED_FAILURE, null, ActionEvidenceSource.NONE, "INVALID_TEXT_LENGTH")
        }
        val rootBefore = service.currentApplicationRoot()
            ?: return result(ActionOutcome.VERIFIED_FAILURE, null, ActionEvidenceSource.NONE, "NO_APPLICATION_WINDOW")
        if (expectedPackage != "com.openai.chatgpt" ||
            rootBefore.packageName?.toString() != expectedPackage
        ) {
            return result(ActionOutcome.VERIFIED_FAILURE, null, ActionEvidenceSource.NONE, "NOT_EXPECTED_CHATGPT_PACKAGE")
        }

        val candidates = mutableListOf<AccessibilityNodeInfo>()
        AccessibilityNodeQueries.collectEditableCandidates(rootBefore, candidates, 0)
        val phrases = listOf(
            "message", "ask anything", "ask chatgpt", "reply to chatgpt",
            "write a reply", "write your message", "type a message", "prompt", "composer",
            "message_input", "اسأل", "اسال", "اسأل chatgpt", "الرد على chatgpt",
            "اكتب رد", "اكتب الرد", "اكتب رسالتك", "أرسل رسالتك", "ارسل رسالتك",
            "رسالة", "رسالتك", "اكتب رسالة"
        ).map(AccessibilityTargetResolver::normalizeLabel)

        fun contextualLabel(node: AccessibilityNodeInfo): String {
            val parts = mutableListOf<String>()
            var current: AccessibilityNodeInfo? = node
            var depth = 0
            while (current != null && depth < 5) {
                parts += current.text?.toString().orEmpty()
                parts += current.contentDescription?.toString().orEmpty()
                parts += current.hintText?.toString().orEmpty()
                parts += current.viewIdResourceName.orEmpty()
                current = current.parent
                depth++
            }
            return AccessibilityTargetResolver.normalizeLabel(parts.joinToString(" "))
        }

        // Learned roles are consulted only against the exact live node in the
        // same package/version/screen. The stored role contains no field text.
        val screenSnapshot = AccessibilityScreenSnapshotReader.capture(service)
        val knownMessageFieldCache = mutableMapOf<String, Boolean>()
        fun hasObservedMessageRole(node: AccessibilityNodeInfo): Boolean {
            if (screenSnapshot.packageName != expectedPackage) return false
            val bounds = Rect().also(node::getBoundsInScreen)
            val matchingElements = screenSnapshot.elements.filter { element ->
                element.editable && !element.password && element.visible && element.enabled &&
                    element.className == node.className?.toString().orEmpty() &&
                    element.resourceId == node.viewIdResourceName.orEmpty() &&
                    element.windowId == node.windowId &&
                    element.bounds.left == bounds.left && element.bounds.top == bounds.top &&
                    element.bounds.right == bounds.right && element.bounds.bottom == bounds.bottom
            }
            val element = matchingElements.singleOrNull() ?: return false
            val signature = FieldObservationPolicy.fieldSignature(element)
            return knownMessageFieldCache.getOrPut(signature) {
                NavigationKnowledgeStore.observedFieldRole(service, screenSnapshot, element) == "message"
            }
        }

        val metrics = service.resources.displayMetrics
        val ranked = candidates.filter { node ->
            node.packageName?.toString() == expectedPackage &&
                node.isEnabled && node.isVisibleToUser && !node.isPassword &&
                node.isEditable && node.isFocused
        }.map { node ->
            val label = contextualLabel(node)
            val bounds = Rect().also(node::getBoundsInScreen)
            val widthRatio = bounds.width().toFloat() / metrics.widthPixels.coerceAtLeast(1)
            val bottomRatio = bounds.bottom.toFloat() / metrics.heightPixels.coerceAtLeast(1)
            val phraseScore = phrases.maxOfOrNull { phrase ->
                if (phrase.length >= 5 && label.contains(phrase)) {
                    if (phrase in setOf("رسالة", "رسالتك", "message")) 8 else 20
                } else 0
            } ?: 0
            val geometryScore = if (
                widthRatio >= 0.45f && bottomRatio >= 0.55f &&
                bounds.height() >= (28f * metrics.density).toInt() &&
                bounds.height() <= (240f * metrics.density).toInt()
            ) 6 else 0
            val score = MessageComposerDiscoveryPolicy.score(
                phraseScore = phraseScore,
                geometryScore = geometryScore,
                hasRepeatedMessageRole = hasObservedMessageRole(node)
            )
            node to score
        }.filter { MessageComposerDiscoveryPolicy.isEligible(it.second) }
            .sortedByDescending { it.second }

        val best = ranked.firstOrNull()
            ?: return result(ActionOutcome.VERIFIED_FAILURE, null, ActionEvidenceSource.NONE, "COMPOSER_NOT_FOCUSED")
        if (!MessageComposerDiscoveryPolicy.hasUniqueBest(ranked.map { it.second })) {
            return result(ActionOutcome.VERIFIED_FAILURE, null, ActionEvidenceSource.NONE, "COMPOSER_TARGET_AMBIGUOUS")
        }

        val targetBefore = snapshotFor(best.first, rootBefore)
            ?: return result(ActionOutcome.VERIFIED_FAILURE, null, ActionEvidenceSource.NONE, "COMPOSER_TARGET_NOT_IDENTIFIABLE")
        if (targetBefore.generation != service.currentInteractionGeneration()) {
            return result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "STALE_COMPOSER_TARGET")
        }

        return InteractionSessionCoordinator.withLease(
            targetBefore,
            UniversalInputRoute.ACCESSIBILITY,
            onBusy = {
                result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "INTERACTION_SESSION_BUSY")
            }
        ) {
            val rootCurrent = service.currentApplicationRoot()
                ?: return@withLease result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "COMPOSER_WINDOW_LOST_BEFORE_WRITE")
            if (rootCurrent.packageName?.toString() != expectedPackage) {
                return@withLease result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "COMPOSER_PACKAGE_CHANGED_BEFORE_WRITE")
            }
            val candidatesCurrent = mutableListOf<AccessibilityNodeInfo>()
            AccessibilityNodeQueries.collectEditableCandidates(rootCurrent, candidatesCurrent, 0)
            val currentMatches = candidatesCurrent.filter { node ->
                node.packageName?.toString() == expectedPackage &&
                    node.isEnabled && node.isVisibleToUser && !node.isPassword &&
                    node.isEditable && node.isFocused
            }
            val currentTargetNode = currentMatches.singleOrNull()
                ?: return@withLease result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "COMPOSER_TARGET_NOT_UNIQUE_BEFORE_WRITE")
            val currentTarget = snapshotFor(currentTargetNode, rootCurrent)
                ?: return@withLease result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "COMPOSER_TARGET_NOT_IDENTIFIABLE_BEFORE_WRITE")
            if (!targetBefore.identifiesSameTarget(currentTarget) ||
                service.currentInteractionGeneration() != targetBefore.generation
            ) {
                return@withLease result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "COMPOSER_TARGET_CHANGED_BEFORE_WRITE")
            }

            val accepted = currentTargetNode.performAction(
                AccessibilityNodeInfo.ACTION_SET_TEXT,
                Bundle().apply {
                    putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
                }
            )
            if (!accepted) {
                return@withLease result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "COMPOSER_ACTION_REJECTED")
            }
            val rootAfter = service.currentApplicationRoot()
                ?: return@withLease result(ActionOutcome.AMBIGUOUS, targetBefore, ActionEvidenceSource.NONE, "COMPOSER_WINDOW_UNAVAILABLE_AFTER_ACCEPT")
            if (rootAfter.packageName?.toString() != expectedPackage) {
                return@withLease result(ActionOutcome.AMBIGUOUS, targetBefore, ActionEvidenceSource.NONE, "COMPOSER_PACKAGE_CHANGED_AFTER_ACCEPT")
            }
            val candidatesAfter = mutableListOf<AccessibilityNodeInfo>()
            AccessibilityNodeQueries.collectEditableCandidates(rootAfter, candidatesAfter, 0)
            val matchingAfter = candidatesAfter.filter { node ->
                node.packageName?.toString() == expectedPackage &&
                    node.isEnabled && node.isVisibleToUser && !node.isPassword &&
                    node.isEditable && node.isFocused && node.text?.toString() == value
            }
            if (matchingAfter.size != 1) {
                return@withLease result(ActionOutcome.AMBIGUOUS, targetBefore, ActionEvidenceSource.NONE, "COMPOSER_POSTCONDITION_NOT_UNIQUE")
            }
            val targetAfter = snapshotFor(matchingAfter.single(), rootAfter)
                ?: return@withLease result(ActionOutcome.AMBIGUOUS, targetBefore, ActionEvidenceSource.NONE, "COMPOSER_TARGET_UNAVAILABLE_AFTER_ACCEPT")
            if (!targetBefore.identifiesSameTarget(targetAfter)) {
                return@withLease result(ActionOutcome.AMBIGUOUS, targetBefore, ActionEvidenceSource.NONE, "COMPOSER_TARGET_CHANGED_AFTER_ACCEPT")
            }
            result(ActionOutcome.VERIFIED_SUCCESS, targetBefore, ActionEvidenceSource.FOCUSED_TEXT, "COMPOSER_TEXT_MATCHED_ON_SAME_TARGET")
        }
    }

    fun typeIntoMessageField(value: String, expectedPackage: String): Boolean =
        typeIntoMessageFieldTransaction(value, expectedPackage).isVerifiedSuccess

    /**
     * Short touch fallback only when the node's native click action is unavailable.
     * A 90 ms tap is deliberate; 400 ms risks being interpreted as a long press.
     */
    private fun dispatchHumanLikeTap(node: AccessibilityNodeInfo): Boolean {
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        if (bounds.isEmpty) return false
        val path = Path().apply { moveTo(bounds.exactCenterX(), bounds.exactCenterY()) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 90L))
            .build()
        return AccessibilityGestureCoordinator.dispatch(service, gesture)
    }

    fun screenContainsText(expected: String): Boolean {
        if (expected.isBlank()) return false
        val root = service.currentApplicationRoot() ?: return false
        val wanted = AccessibilityTargetResolver.normalizeLabel(expected)
        return containsVisibleText(root, wanted, 0)
    }

    /**
     * Counts distinct leaf-most visible accessibility nodes matching the
     * expected message text. A null result means the active tree was missing
     * or traversal was truncated, so callers must not treat a partial count as
     * evidence. Parent containers that repeat a child's text are not counted.
     */
    fun visibleTextMatchCount(expected: String): Int? {
        if (expected.isBlank()) return null
        val root = service.currentApplicationRoot() ?: return null
        val wanted = AccessibilityTargetResolver.normalizeLabel(expected)
        if (wanted.isBlank()) return null

        var visitedNodes = 0
        var traversalTruncated = false

        fun count(node: AccessibilityNodeInfo, depth: Int): Int {
            if (!AccessibilityNodeTraversalPolicy.canVisit(depth, visitedNodes)) {
                traversalTruncated = true
                return 0
            }
            visitedNodes++
            if (node.isPassword || (depth > 0 && !node.isVisibleToUser)) return 0

            var descendantMatches = 0
            for (index in 0 until node.childCount) {
                val child = node.getChild(index) ?: continue
                descendantMatches += count(child, depth + 1)
                if (traversalTruncated) return 0
            }

            val ownText = if (node.isEditable) "" else
                AccessibilityTargetResolver.normalizeLabel(node.text?.toString().orEmpty())
            val ownDescription = if (node.isEditable) "" else
                AccessibilityTargetResolver.normalizeLabel(node.contentDescription?.toString().orEmpty())
            val ownMatch =
                AccessibilityTargetResolver.matchesExactLabel(wanted, ownText) ||
                    AccessibilityTargetResolver.matchesExactLabel(wanted, ownDescription)
            return if (descendantMatches > 0) descendantMatches else if (ownMatch) 1 else 0
        }

        val matches = count(root, 0)
        return matches.takeUnless { traversalTruncated }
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

    fun appendToFocusedField(value: String): Boolean =
        appendToFocusedFieldTransaction(value).isVerifiedSuccess

    fun appendToFocusedFieldTransaction(
        value: String,
        expectedTarget: InteractionTargetSnapshot? = null
    ): UniversalInteractionResult {
        val cleanValue = VoiceCommandParser.removeEmoji(value)
        if (cleanValue.isBlank()) {
            return editFailure(UniversalInteractionAction.APPEND, null, "EMPTY_APPEND_PAYLOAD")
        }
        val (root, field) = service.focusedEditableApplicationTarget()
            ?: return editFailure(UniversalInteractionAction.APPEND, null, "NO_UNIQUE_SAFE_TARGET")
        val currentTarget = snapshotFor(field, root)
            ?: return editFailure(UniversalInteractionAction.APPEND, null, "TARGET_NOT_IDENTIFIABLE")
        if (expectedTarget != null && !expectedTarget.identifiesSameTarget(currentTarget)) {
            return editFailure(
                UniversalInteractionAction.APPEND,
                currentTarget,
                "RECOGNITION_START_TARGET_CHANGED"
            )
        }
        val current = field.text?.toString().orEmpty()
        // Dictation must behave like typing at the live caret: insert at the
        // current selection (replacing a selected range), not append to the
        // end of the field and silently move the user's insertion point.
        val selection = readSelection(field, current.length)
            ?: return editFailure(
                UniversalInteractionAction.APPEND,
                snapshotFor(field, root),
                "APPEND_SELECTION_UNAVAILABLE"
            )
        val insertionStart = minOf(selection.first, selection.second)
        val expected = TextEditingPolicy.insertAtSelection(
            current, cleanValue, selection.first, selection.second
        ) ?: return editFailure(
            UniversalInteractionAction.APPEND,
            snapshotFor(field, root),
            "APPEND_REJECTED_BY_POLICY"
        )
        if (expected.length > 10_000) {
            return editFailure(
                UniversalInteractionAction.APPEND,
                snapshotFor(field, root),
                "APPEND_LENGTH_LIMIT_EXCEEDED"
            )
        }
        return applyVerifiedTextEditTransaction(
            field, current, expected, insertionStart + cleanValue.length,
            selection.first, selection.second,
            UniversalInteractionAction.APPEND, "APPEND_TEXT"
        )
    }

    fun hasFocusedTextField(): Boolean =
        service.focusedEditableApplicationTarget() != null

    fun readFocusedFieldText(): String? {
        val (_, field) = service.focusedEditableApplicationTarget() ?: return null
        if (field.isPassword || !field.isVisibleToUser) return null
        return field.text?.toString()
    }

    fun typeIntoFocusedFieldVerified(value: String): Pair<Boolean, String?> {
        val cleanValue = VoiceCommandParser.removeEmoji(value)
        if (cleanValue.isEmpty()) return false to null
        val expectedPackage = service.currentApplicationRoot()?.packageName?.toString().orEmpty()
        if (expectedPackage.isBlank()) return false to null
        val result = typeIntoFocusedFieldTransaction(cleanValue, expectedPackage)
        return result.isVerifiedSuccess to if (result.isVerifiedSuccess) readFocusedFieldText() else null
    }

}
