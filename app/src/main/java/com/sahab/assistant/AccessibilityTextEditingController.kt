package com.sahab.assistant

import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Owns safe, verified editing of focused external text fields.
 * Text policy and undo history remain delegated to their dedicated domain classes.
 */
internal class AccessibilityTextEditingController(
    private val service: SahabAccessibilityService
) {

    /**
     * One-shot write transaction bound to the same Accessibility target before
     * and after mutation. Accepted-but-unverifiable writes are AMBIGUOUS and
     * must never be retried automatically.
     */
    fun typeIntoFocusedFieldTransaction(value: String): UniversalInteractionResult {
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

        val rootBefore = service.rootInActiveWindow
            ?: return result(ActionOutcome.VERIFIED_FAILURE, null, ActionEvidenceSource.NONE, "NO_ACTIVE_WINDOW")
        val fieldBefore = AccessibilityNodeQueries.findUniqueFocusedEditable(rootBefore)
            ?: return result(ActionOutcome.VERIFIED_FAILURE, null, ActionEvidenceSource.NONE, "NO_UNIQUE_SAFE_TARGET")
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
            val rootCurrent = service.rootInActiveWindow
                ?: return@withLease result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "WINDOW_LOST_BEFORE_WRITE")
            val fieldCurrent = AccessibilityNodeQueries.findUniqueFocusedEditable(rootCurrent)
                ?: return@withLease result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "TARGET_LOST_BEFORE_WRITE")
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

            val rootAfter = service.rootInActiveWindow
                ?: return@withLease result(ActionOutcome.AMBIGUOUS, targetBefore, ActionEvidenceSource.NONE, "WINDOW_UNAVAILABLE_AFTER_ACCEPT")
            val fieldAfter = AccessibilityNodeQueries.findUniqueFocusedEditable(rootAfter)
                ?: return@withLease result(ActionOutcome.AMBIGUOUS, targetBefore, ActionEvidenceSource.NONE, "TARGET_UNAVAILABLE_AFTER_ACCEPT")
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

        val rootBefore = service.rootInActiveWindow
            ?: return result(ActionOutcome.VERIFIED_FAILURE, null, ActionEvidenceSource.NONE, "NO_ACTIVE_WINDOW")
        val fieldBefore = AccessibilityNodeQueries.findUniqueFocusedEditable(rootBefore)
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
            val rootCurrent = service.rootInActiveWindow
                ?: return@withLease result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "WINDOW_LOST_BEFORE_SELECT")
            val fieldCurrent = AccessibilityNodeQueries.findUniqueFocusedEditable(rootCurrent)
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
            val rootAfter = service.rootInActiveWindow
                ?: return@withLease result(ActionOutcome.AMBIGUOUS, targetBefore, ActionEvidenceSource.NONE, "WINDOW_UNAVAILABLE_AFTER_SELECT")
            val fieldAfter = AccessibilityNodeQueries.findUniqueFocusedEditable(rootAfter)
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
        val root = service.rootInActiveWindow
            ?: return UniversalInteractionResult(
                UniversalInteractionAction.SELECT, ActionOutcome.VERIFIED_FAILURE,
                UniversalInputRoute.ACCESSIBILITY, null, ActionEvidenceSource.NONE, "NO_ACTIVE_WINDOW"
            )
        val field = AccessibilityNodeQueries.findUniqueFocusedEditable(root)
            ?: return UniversalInteractionResult(
                UniversalInteractionAction.SELECT, ActionOutcome.VERIFIED_FAILURE,
                UniversalInputRoute.ACCESSIBILITY, null, ActionEvidenceSource.NONE, "NO_UNIQUE_SAFE_TARGET"
            )
        val value = field.text?.toString().orEmpty()
        val start = value.indexOf(startText, ignoreCase = true)
        if (start < 0) {
            return UniversalInteractionResult(
                UniversalInteractionAction.SELECT, ActionOutcome.VERIFIED_FAILURE,
                UniversalInputRoute.ACCESSIBILITY, null, ActionEvidenceSource.NONE, "START_ANCHOR_NOT_FOUND"
            )
        }
        val endStart = value.indexOf(endText, start + startText.length, ignoreCase = true)
        if (endStart < 0) {
            return UniversalInteractionResult(
                UniversalInteractionAction.SELECT, ActionOutcome.VERIFIED_FAILURE,
                UniversalInputRoute.ACCESSIBILITY, null, ActionEvidenceSource.NONE, "END_ANCHOR_NOT_FOUND"
            )
        }
        return setFocusedSelectionTransaction(start, endStart + endText.length, value, "RANGE_SELECTION")
    }

    fun selectAllTransaction(): UniversalInteractionResult {
        val root = service.rootInActiveWindow
            ?: return UniversalInteractionResult(
                UniversalInteractionAction.SELECT, ActionOutcome.VERIFIED_FAILURE,
                UniversalInputRoute.ACCESSIBILITY, null, ActionEvidenceSource.NONE, "NO_ACTIVE_WINDOW"
            )
        val field = AccessibilityNodeQueries.findUniqueFocusedEditable(root)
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

    fun typeIntoFocusedField(value: String): Boolean =
        typeIntoFocusedFieldTransaction(value).isVerifiedSuccess

    fun deletePreviousWordInFocusedField(): Boolean {
        val root = service.rootInActiveWindow ?: return false
        val field = AccessibilityNodeQueries.findUniqueFocusedEditable(root) ?: return false
        val before = field.text?.toString().orEmpty()
        val cursor = field.textSelectionEnd.takeIf { it in 0..before.length } ?: before.length
        val expected = TextEditingPolicy.deletePreviousWord(before, cursor) ?: return false
        return applyVerifiedTextEdit(field, before, expected)
    }

    fun deleteSelectionInFocusedField(): Boolean {
        val root = service.rootInActiveWindow ?: return false
        val field = AccessibilityNodeQueries.findUniqueFocusedEditable(root) ?: return false
        val before = field.text?.toString().orEmpty()
        val expected = TextEditingPolicy.deleteSelection(
            before, field.textSelectionStart, field.textSelectionEnd
        ) ?: return false
        return applyVerifiedTextEdit(field, before, expected)
    }

    fun clearFocusedField(): Boolean {
        val root = service.rootInActiveWindow ?: return false
        val field = AccessibilityNodeQueries.findUniqueFocusedEditable(root) ?: return false
        val before = field.text?.toString().orEmpty()
        if (before.isEmpty()) return false
        return applyVerifiedTextEdit(field, before, "")
    }

    fun insertNewLineInFocusedField(): Boolean {
        val root = service.rootInActiveWindow ?: return false
        val field = AccessibilityNodeQueries.findUniqueFocusedEditable(root) ?: return false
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
        val field = AccessibilityNodeQueries.findUniqueFocusedEditable(root) ?: return false
        val before = field.text?.toString().orEmpty()
        val cleanReplacement = VoiceCommandParser.removeEmoji(newText)
        val expected = TextEditingPolicy.replaceUnique(before, oldText, cleanReplacement) ?: return false
        return applyVerifiedTextEdit(field, before, expected)
    }

    fun undoLastTextEdit(): Boolean {
        val root = service.rootInActiveWindow ?: return false
        val field = AccessibilityNodeQueries.findUniqueFocusedEditable(root) ?: return false
        val packageName = root.packageName?.toString().orEmpty()
        val identity = textFieldIdentity(field)
        val current = field.text?.toString().orEmpty()
        val previous = TextEditHistory.undoValue(packageName, identity, current) ?: return false
        val restored = applyVerifiedTextEdit(field, current, previous, recordUndo = false)
        if (restored) TextEditHistory.consume()
        return restored
    }

    /**
     * Shared one-shot edit transaction for delete/replace/append/newline/undo.
     * The caller's original node is revalidated against one unique safe target
     * before mutation; the exact postcondition must hold on that same target.
     */
    private fun applyVerifiedTextEdit(
        field: AccessibilityNodeInfo,
        before: String,
        expected: String,
        recordUndo: Boolean = true
    ): Boolean {
        if (field.isPassword || expected.length > 10_000 || expected == before) return false
        val rootBefore = service.rootInActiveWindow ?: return false
        val packageName = rootBefore.packageName?.toString().orEmpty()
        if (packageName.isBlank()) return false

        val currentField = AccessibilityNodeQueries.findUniqueFocusedEditable(rootBefore) ?: return false
        val targetBefore = snapshotFor(currentField, rootBefore) ?: return false
        val suppliedTarget = snapshotFor(field, rootBefore) ?: return false
        if (!targetBefore.identifiesSameTarget(suppliedTarget) ||
            targetBefore.generation != service.currentInteractionGeneration() ||
            currentField.text?.toString().orEmpty() != before
        ) return false

        return InteractionSessionCoordinator.withLease(
            targetBefore,
            UniversalInputRoute.ACCESSIBILITY,
            onBusy = { false }
        ) {
            val rootCurrent = service.rootInActiveWindow ?: return@withLease false
            val fieldCurrent = AccessibilityNodeQueries.findUniqueFocusedEditable(rootCurrent)
                ?: return@withLease false
            val currentTarget = snapshotFor(fieldCurrent, rootCurrent) ?: return@withLease false
            if (!targetBefore.identifiesSameTarget(currentTarget) ||
                service.currentInteractionGeneration() != targetBefore.generation ||
                fieldCurrent.text?.toString().orEmpty() != before
            ) return@withLease false

            val identity = textFieldIdentity(fieldCurrent)
            val accepted = fieldCurrent.performAction(
                AccessibilityNodeInfo.ACTION_SET_TEXT,
                Bundle().apply {
                    putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, expected)
                }
            )
            if (!accepted) return@withLease false
            val rootAfter = service.rootInActiveWindow ?: return@withLease false
            val fieldAfter = AccessibilityNodeQueries.findUniqueFocusedEditable(rootAfter) ?: return@withLease false
            val targetAfter = snapshotFor(fieldAfter, rootAfter) ?: return@withLease false
            if (!targetBefore.identifiesSameTarget(targetAfter)) return@withLease false

            val verified = fieldAfter.text?.toString() == expected
            if (verified && recordUndo) {
                TextEditHistory.record(packageName, identity, before, expected)
            }
            verified
        }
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

    /**
     * Resolve ChatGPT's composer using its own labels, ancestor labels, focused
     * editable state and lower-screen composer geometry. Never choose an arbitrary
     * editable field when multiple candidates are plausible.
     */
    fun typeIntoMessageFieldTransaction(value: String): UniversalInteractionResult {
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
        val rootBefore = service.rootInActiveWindow
            ?: return result(ActionOutcome.VERIFIED_FAILURE, null, ActionEvidenceSource.NONE, "NO_ACTIVE_WINDOW")
        if (rootBefore.packageName?.toString() != "com.openai.chatgpt") {
            return result(ActionOutcome.VERIFIED_FAILURE, null, ActionEvidenceSource.NONE, "NOT_CHATGPT")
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

        val metrics = service.resources.displayMetrics
        val ranked = candidates.filter { node ->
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
            node to (phraseScore + geometryScore + 12)
        }.sortedByDescending { it.second }

        val best = ranked.firstOrNull()
            ?: return result(ActionOutcome.VERIFIED_FAILURE, null, ActionEvidenceSource.NONE, "COMPOSER_NOT_FOCUSED")
        if (best.second < 18 || ranked.count { it.second == best.second } != 1) {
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
            val rootCurrent = service.rootInActiveWindow
                ?: return@withLease result(ActionOutcome.VERIFIED_FAILURE, targetBefore, ActionEvidenceSource.NONE, "COMPOSER_WINDOW_LOST_BEFORE_WRITE")
            val candidatesCurrent = mutableListOf<AccessibilityNodeInfo>()
            AccessibilityNodeQueries.collectEditableCandidates(rootCurrent, candidatesCurrent, 0)
            val currentMatches = candidatesCurrent.filter { node ->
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
            val rootAfter = service.rootInActiveWindow
                ?: return@withLease result(ActionOutcome.AMBIGUOUS, targetBefore, ActionEvidenceSource.NONE, "COMPOSER_WINDOW_UNAVAILABLE_AFTER_ACCEPT")
            val candidatesAfter = mutableListOf<AccessibilityNodeInfo>()
            AccessibilityNodeQueries.collectEditableCandidates(rootAfter, candidatesAfter, 0)
            val matchingAfter = candidatesAfter.filter { node ->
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

    fun typeIntoMessageField(value: String): Boolean =
        typeIntoMessageFieldTransaction(value).isVerifiedSuccess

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
        return service.dispatchGesture(gesture, null, null)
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
        val field = AccessibilityNodeQueries.findUniqueFocusedEditable(root) ?: return false
        val current = field.text?.toString().orEmpty()
        val combined = TextEditingPolicy.append(current, cleanValue) ?: return false
        return applyVerifiedTextEdit(field, current, combined)
    }

    fun hasFocusedTextField(): Boolean {
        val root = service.rootInActiveWindow ?: return false
        return AccessibilityNodeQueries.findUniqueFocusedEditable(root) != null
    }

    fun readFocusedFieldText(): String? {
        val root = service.rootInActiveWindow ?: return null
        val field = AccessibilityNodeQueries.findUniqueFocusedEditable(root) ?: return null
        if (field.isPassword || !field.isVisibleToUser) return null
        return field.text?.toString()
    }

    fun typeIntoFocusedFieldVerified(value: String): Pair<Boolean, String?> {
        val cleanValue = VoiceCommandParser.removeEmoji(value)
        if (cleanValue.isEmpty()) return false to null
        val result = typeIntoFocusedFieldTransaction(cleanValue)
        return result.isVerifiedSuccess to if (result.isVerifiedSuccess) readFocusedFieldText() else null
    }

}
