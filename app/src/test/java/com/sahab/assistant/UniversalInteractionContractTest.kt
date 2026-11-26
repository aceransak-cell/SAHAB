package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UniversalInteractionContractTest {
    private fun target(
        generation: Long = 4L,
        windowId: Int? = 7,
        viewId: String? = "app:id/message",
        bounds: InteractionBounds? = InteractionBounds(10, 20, 300, 90)
    ) = InteractionTargetSnapshot(
        packageName = "example.app",
        windowId = windowId,
        viewIdResourceName = viewId,
        className = "android.widget.EditText",
        bounds = bounds,
        generation = generation
    )

    @Test
    fun targetIdentityRequiresSamePackageWindowViewBoundsAndGeneration() {
        val original = target()
        assertTrue(original.identifiesSameTarget(target()))
        assertFalse(original.identifiesSameTarget(target(generation = 5L)))
        assertFalse(original.identifiesSameTarget(target(windowId = 8)))
        assertFalse(original.identifiesSameTarget(target(viewId = "app:id/search")))
        assertTrue(original.identifiesSameTarget(target(bounds = InteractionBounds(11, 20, 300, 90))))
    }


    @Test
    fun boundsAreFallbackIdentityOnlyWhenStableViewIdIsUnavailable() {
        val withoutViewId = target(viewId = null)
        assertFalse(
            withoutViewId.identifiesSameTarget(
                target(viewId = null, bounds = InteractionBounds(11, 20, 300, 90))
            )
        )
    }

    @Test
    fun targetWithoutStableViewOrValidGeometryIsNotIdentifiable() {
        assertFalse(target(viewId = null, bounds = null).isIdentifiable)
        assertFalse(
            target(
                viewId = null,
                bounds = InteractionBounds(10, 10, 10, 30)
            ).isIdentifiable
        )
        assertFalse(target(generation = -1L).isIdentifiable)
    }

    @Test
    fun ordinaryVisibleEnabledFocusedFieldCanAcceptSupportedWrite() {
        val capabilities = InteractionFieldCapabilities(
            editable = true,
            focused = true,
            visible = true,
            enabled = true,
            multiline = false,
            supportsSelection = true,
            sensitivity = InteractionFieldSensitivity.NORMAL,
            supportedActions = setOf(UniversalInteractionAction.WRITE)
        )
        assertTrue(capabilities.canAccept(UniversalInteractionAction.WRITE))
    }

    @Test
    fun protectedUnknownOrNonFocusedFieldsFailClosed() {
        val base = InteractionFieldCapabilities(
            editable = true,
            focused = true,
            visible = true,
            enabled = true,
            multiline = false,
            supportsSelection = false,
            sensitivity = InteractionFieldSensitivity.NORMAL,
            supportedActions = setOf(UniversalInteractionAction.WRITE)
        )
        assertFalse(base.copy(sensitivity = InteractionFieldSensitivity.UNKNOWN)
            .canAccept(UniversalInteractionAction.WRITE))
        assertFalse(base.copy(sensitivity = InteractionFieldSensitivity.PASSWORD)
            .canAccept(UniversalInteractionAction.WRITE))
        assertFalse(base.copy(visible = false).canAccept(UniversalInteractionAction.WRITE))
        assertFalse(base.copy(enabled = false).canAccept(UniversalInteractionAction.WRITE))
        assertFalse(base.copy(focused = false).canAccept(UniversalInteractionAction.WRITE))
        assertFalse(base.canAccept(UniversalInteractionAction.SEND))
        assertFalse(
            base.copy(supportedActions = setOf(UniversalInteractionAction.CLICK))
                .canAccept(UniversalInteractionAction.CLICK)
        )
        assertFalse(
            base.copy(supportedActions = setOf(UniversalInteractionAction.OPEN_URL))
                .canAccept(UniversalInteractionAction.OPEN_URL)
        )
        assertFalse(
            base.copy(supportedActions = setOf(UniversalInteractionAction.CUSTOM_ACTION))
                .canAccept(UniversalInteractionAction.CUSTOM_ACTION)
        )
    }

    private fun imeEditor(
        inputType: Int = 0x00000001,
        sensitivity: InteractionFieldSensitivity = InteractionFieldSensitivity.NORMAL,
        packageName: String = "example.app",
        selectionStart: Int = 0,
        selectionEnd: Int = 0,
        generation: Long = 4L,
        targetGeneration: Long = generation,
        inputConnectionAvailable: Boolean = true
    ) = InputMethodEditorSnapshot(
        packageName = packageName,
        fieldId = 12,
        inputType = inputType,
        selectionStart = selectionStart,
        selectionEnd = selectionEnd,
        sensitivity = sensitivity,
        target = target(generation = targetGeneration),
        generation = generation,
        inputConnectionAvailable = inputConnectionAvailable
    )

    @Test
    fun inputMethodAcceptsOrdinaryTextNumberPhoneAndDateEditors() {
        assertTrue(InputMethodRoutePolicy.canCommitText(imeEditor(inputType = 0x00000001), 4))
        assertTrue(InputMethodRoutePolicy.canCommitText(imeEditor(inputType = 0x00000002), 4))
        assertTrue(InputMethodRoutePolicy.canCommitText(imeEditor(inputType = 0x00000003), 4))
        assertTrue(InputMethodRoutePolicy.canCommitText(imeEditor(inputType = 0x00000004), 4))
    }

    @Test
    fun inputMethodRejectsPasswordVariationsAndSensitiveFields() {
        assertFalse(InputMethodRoutePolicy.canCommitText(imeEditor(inputType = 0x00000081), 4))
        assertFalse(InputMethodRoutePolicy.canCommitText(imeEditor(inputType = 0x00000091), 4))
        assertFalse(InputMethodRoutePolicy.canCommitText(imeEditor(inputType = 0x000000e1), 4))
        assertFalse(InputMethodRoutePolicy.canCommitText(imeEditor(inputType = 0x00000012), 4))
        assertFalse(InputMethodRoutePolicy.canCommitText(
            imeEditor(sensitivity = InteractionFieldSensitivity.ONE_TIME_CODE), 4
        ))
        assertFalse(InputMethodRoutePolicy.canCommitText(
            imeEditor(sensitivity = InteractionFieldSensitivity.UNKNOWN), 4
        ))
        assertFalse(InputMethodRoutePolicy.canCommitText(
            imeEditor(sensitivity = InteractionFieldSensitivity.PROTECTED), 4
        ))
    }

    @Test
    fun editorMetadataClassifiesPasswordOtpAndPaymentFieldsBeforeDictation() {
        assertEquals(
            InteractionFieldSensitivity.PASSWORD,
            InputMethodRoutePolicy.classifySensitivity(0x00000081, null, null, null)
        )
        assertEquals(
            InteractionFieldSensitivity.ONE_TIME_CODE,
            InputMethodRoutePolicy.classifySensitivity(0x00000002, "Verification code", null, null)
        )
        assertEquals(
            InteractionFieldSensitivity.ONE_TIME_CODE,
            InputMethodRoutePolicy.classifySensitivity(0x00000001, null, "رمز التحقق", null)
        )
        assertEquals(
            InteractionFieldSensitivity.PROTECTED,
            InputMethodRoutePolicy.classifySensitivity(0x00000002, "Card number", null, null)
        )
        assertEquals(
            InteractionFieldSensitivity.PROTECTED,
            InputMethodRoutePolicy.classifySensitivity(0x00000002, null, null, "pin-entry")
        )
        assertEquals(
            InteractionFieldSensitivity.NORMAL,
            InputMethodRoutePolicy.classifySensitivity(0x00000001, "Search messages", null, null)
        )
    }

    @Test
    fun inputMethodRequiresMatchingLiveTargetAndConnection() {
        assertFalse(InputMethodRoutePolicy.canCommitText(imeEditor(packageName = "other.app"), 4))
        assertFalse(InputMethodRoutePolicy.canCommitText(imeEditor(generation = 5L, targetGeneration = 4L), 4))
        assertFalse(InputMethodRoutePolicy.canCommitText(
            imeEditor(inputConnectionAvailable = false), 4
        ))
        assertFalse(InputMethodRoutePolicy.canCommitText(
            imeEditor(selectionStart = -1, selectionEnd = -1), 4
        ))
        assertFalse(InputMethodRoutePolicy.canCommitText(
            imeEditor(selectionStart = 8, selectionEnd = 3), 4
        ))
    }

    @Test
    fun inputMethodRejectsEmptyOversizedAndUnsupportedEditorTypes() {
        assertFalse(InputMethodRoutePolicy.canCommitText(imeEditor(), 0))
        assertFalse(InputMethodRoutePolicy.canCommitText(imeEditor(), 10_001))
        assertFalse(InputMethodRoutePolicy.canCommitText(imeEditor(inputType = 0), 4))
        assertFalse(InputMethodRoutePolicy.canCommitText(imeEditor(inputType = 0x00000005), 4))
    }


    @Test
    fun inputMethodCommitPostconditionRequiresExactTextAndCollapsedExpectedCursor() {
        assertTrue(
            InputMethodRoutePolicy.isCommitVerified(
                expectedText = "مرحبا",
                beforeSelectionStart = 8,
                observedTextBeforeCursor = "مرحبا",
                afterSelectionStart = 13,
                afterSelectionEnd = 13
            )
        )
        assertFalse(
            InputMethodRoutePolicy.isCommitVerified(
                expectedText = "مرحبا",
                beforeSelectionStart = 8,
                observedTextBeforeCursor = "مرحبا!",
                afterSelectionStart = 13,
                afterSelectionEnd = 13
            )
        )
        assertFalse(
            InputMethodRoutePolicy.isCommitVerified(
                expectedText = "مرحبا",
                beforeSelectionStart = 8,
                observedTextBeforeCursor = "مرحبا",
                afterSelectionStart = 12,
                afterSelectionEnd = 12
            )
        )
        assertFalse(
            InputMethodRoutePolicy.isCommitVerified(
                expectedText = "مرحبا",
                beforeSelectionStart = 8,
                observedTextBeforeCursor = "مرحبا",
                afterSelectionStart = 13,
                afterSelectionEnd = 14
            )
        )
        assertFalse(
            InputMethodRoutePolicy.isCommitVerified(
                expectedText = "x",
                beforeSelectionStart = Int.MAX_VALUE,
                observedTextBeforeCursor = "x",
                afterSelectionStart = Int.MIN_VALUE,
                afterSelectionEnd = Int.MIN_VALUE
            )
        )
    }
}

class DictationTargetPolicyTest {
    private fun snapshot(
        packageName: String = "example.app",
        windowId: Int? = 7,
        viewId: String? = "example.app:id/message",
        generation: Long = 12L
    ) = InteractionTargetSnapshot(
        packageName = packageName,
        windowId = windowId,
        viewIdResourceName = viewId,
        className = "android.widget.EditText",
        bounds = InteractionBounds(10, 20, 300, 80),
        generation = generation
    )

    @Test
    fun acceptsOnlyTheExactRecognitionStartTarget() {
        val start = snapshot()
        assertTrue(DictationTargetPolicy.matchesRecognitionTarget(start, snapshot()))
        assertFalse(DictationTargetPolicy.matchesRecognitionTarget(start, snapshot(packageName = "other.app")))
        assertFalse(DictationTargetPolicy.matchesRecognitionTarget(start, snapshot(windowId = 8)))
        assertFalse(DictationTargetPolicy.matchesRecognitionTarget(start, snapshot(viewId = "example.app:id/other")))
        assertFalse(DictationTargetPolicy.matchesRecognitionTarget(start, snapshot(generation = 13L)))
    }

    @Test
    fun missingOrUnidentifiableStartTargetFailsClosed() {
        assertFalse(DictationTargetPolicy.matchesRecognitionTarget(null, snapshot()))
        assertFalse(DictationTargetPolicy.matchesRecognitionTarget(snapshot(), null))
        val invalid = snapshot(generation = -1L)
        assertFalse(DictationTargetPolicy.matchesRecognitionTarget(invalid, snapshot(generation = -1L)))
    }
}


class ClipboardPastePolicyTest {
    @Test
    fun preDispatchRequiresUnchangedFieldSelectionAndClipboardSnapshot() {
        assertTrue(
            ClipboardPastePolicy.isPreDispatchStateValid(
                "hello world", "hello world",
                5, 5, 5, 5,
                "paste", "paste"
            )
        )
        assertFalse(
            ClipboardPastePolicy.isPreDispatchStateValid(
                "hello world", "hello world",
                5, 5, 6, 6,
                "paste", "paste"
            )
        )
        assertFalse(
            ClipboardPastePolicy.isPreDispatchStateValid(
                "hello world", "hello world",
                5, 5, 5, 5,
                "paste", "changed"
            )
        )
        assertFalse(
            ClipboardPastePolicy.isPreDispatchStateValid(
                "hello world", "hello!",
                5, 5, 5, 5,
                "paste", "paste"
            )
        )
    }

    @Test
    fun pasteRequiresExactTextAndCollapsedCursorAfterInsertedPayload() {
        assertTrue(
            ClipboardPastePolicy.isPasteVerified(
                expectedText = "hello world",
                observedText = "hello world",
                expectedCursor = 11L,
                observedSelectionStart = 11,
                observedSelectionEnd = 11
            )
        )
    }

    @Test
    fun pasteRejectsTextOrSelectionMismatchAndUnavailableSelection() {
        assertFalse(ClipboardPastePolicy.isPasteVerified("hello", "hello!", 5L, 5, 5))
        assertFalse(ClipboardPastePolicy.isPasteVerified("hello", "hello", 4L, 4, 4))
        assertFalse(ClipboardPastePolicy.isPasteVerified("hello", "hello", 5L, 4, 4))
        assertFalse(ClipboardPastePolicy.isPasteVerified("hello", "hello", 5L, -1, -1))
        assertFalse(ClipboardPastePolicy.isPasteVerified("hello", "hello", Int.MAX_VALUE.toLong()+1L, Int.MIN_VALUE, Int.MIN_VALUE))
    }
}

class AcceptedMutationPostconditionPolicyTest {
    @Test
    fun acceptedMutationIsSuccessfulOnlyWithSameTargetAndVerifiedPostcondition() {
        assertEquals(
            ActionOutcome.VERIFIED_SUCCESS,
            AcceptedMutationPostconditionPolicy.outcome(
                sameTarget = true,
                postconditionVerified = true
            )
        )
    }

    @Test
    fun acceptedMutationWithMissingOrMismatchedEvidenceIsAmbiguous() {
        assertEquals(
            ActionOutcome.AMBIGUOUS,
            AcceptedMutationPostconditionPolicy.outcome(
                sameTarget = true,
                postconditionVerified = false
            )
        )
        assertEquals(
            ActionOutcome.AMBIGUOUS,
            AcceptedMutationPostconditionPolicy.outcome(
                sameTarget = false,
                postconditionVerified = true
            )
        )
        assertEquals(
            ActionOutcome.AMBIGUOUS,
            AcceptedMutationPostconditionPolicy.outcome(
                sameTarget = false,
                postconditionVerified = false
            )
        )
    }
}

class TextEditPostconditionPolicyTest {
    @Test
    fun editRequiresExactTextAndCollapsedCursorAtPlannedUtf16Offset() {
        assertTrue(TextEditPostconditionPolicy.isVerified("hello", "hello", 2L, 2, 2))
        assertTrue(TextEditPostconditionPolicy.isVerified("😀x", "😀x", 2L, 2, 2))
    }

    @Test
    fun editRejectsTextCursorSelectionAndOverflowMismatches() {
        assertFalse(TextEditPostconditionPolicy.isVerified("hello", "hello!", 2L, 2, 2))
        assertFalse(TextEditPostconditionPolicy.isVerified("hello", "hello", 3L, 2, 2))
        assertFalse(TextEditPostconditionPolicy.isVerified("hello", "hello", 2L, 2, 3))
        assertFalse(TextEditPostconditionPolicy.isVerified("hello", "hello", -1L, -1, -1))
        assertFalse(TextEditPostconditionPolicy.isVerified("hello", "hello", 6L, 6, 6))
        assertFalse(TextEditPostconditionPolicy.isVerified("hello", "hello", Long.MAX_VALUE, 0, 0))
    }
}

class ClipboardCopyPolicyTest {
    @Test
    fun copyUsesSelectedRangeWhenSelectionIsValid() {
        assertEquals("world", ClipboardCopyPolicy.resolveText("hello world", 6, 11))
    }

    @Test
    fun copyUsesOnlyFocusedFieldWhenNoValidSelectionExists() {
        assertEquals("hello world", ClipboardCopyPolicy.resolveText("hello world", -1, -1))
        assertEquals("hello world", ClipboardCopyPolicy.resolveText("hello world", 4, 4))
    }


    @Test
    fun copyRejectsPartiallyMissingOrOutOfBoundsSelectionMetadata() {
        assertNull(ClipboardCopyPolicy.resolveText("hello", -1, 2))
        assertNull(ClipboardCopyPolicy.resolveText("hello", 2, -1))
        assertNull(ClipboardCopyPolicy.resolveText("hello", 6, 6))
        assertNull(ClipboardCopyPolicy.resolveText("hello", 4, 2))
    }

    @Test
    fun copyRejectsMissingBlankAndOversizedFieldValues() {
        assertNull(ClipboardCopyPolicy.resolveText(null, -1, -1))
        assertNull(ClipboardCopyPolicy.resolveText("  ", -1, -1))
        assertNull(ClipboardCopyPolicy.resolveText("12345", -1, -1, maxChars = 4))
    }
}


class TextEditSelectionPostconditionPolicyTest {
    @Test
    fun undoRequiresExactRestoredTextAndOriginalSelectionRange() {
        assertTrue(
            TextEditPostconditionPolicy.isSelectionVerified(
                "abcdef", "abcdef", 2, 4, 2, 4
            )
        )
        assertTrue(
            TextEditPostconditionPolicy.isSelectionVerified(
                "abcdef", "abcdef", 3, 3, 3, 3
            )
        )
        assertFalse(
            TextEditPostconditionPolicy.isSelectionVerified(
                "abcdef", "abcdef", 2, 4, 2, 2
            )
        )
        assertFalse(
            TextEditPostconditionPolicy.isSelectionVerified(
                "abcdef", "changed", 2, 4, 2, 4
            )
        )
        assertFalse(
            TextEditPostconditionPolicy.isSelectionVerified(
                "abcdef", "abcdef", 2, 7, 2, 7
            )
        )
    }
}


class DictationRoutePolicyTest {
    private fun target(
        packageName: String = "com.example.app",
        windowId: Int = 1,
        viewId: String? = "com.example:id/editor",
        generation: Long = 7L
    ) = InteractionTargetSnapshot(
        packageName = packageName,
        windowId = windowId,
        viewIdResourceName = viewId,
        className = "android.widget.EditText",
        bounds = InteractionBounds(0, 0, 100, 40),
        generation = generation
    )

    @Test
    fun prefersAnExplicitlyBoundImeTarget() {
        val ime = target()
        val accessibility = target(viewId = "com.example:id/other")
        val binding = DictationRoutePolicy.bindAtRecognitionStart(ime, accessibility)
        assertEquals(UniversalInputRoute.INPUT_METHOD, binding?.route)
        assertTrue(DictationRoutePolicy.matchesCurrentTarget(binding, ime))
        assertFalse(DictationRoutePolicy.matchesCurrentTarget(binding, accessibility))
    }

    @Test
    fun usesAccessibilityOnlyWhenNoImeDictationTargetExists() {
        val accessibility = target(viewId = "com.example:id/accessibility")
        val binding = DictationRoutePolicy.bindAtRecognitionStart(null, accessibility)
        assertEquals(UniversalInputRoute.ACCESSIBILITY, binding?.route)
        assertTrue(DictationRoutePolicy.matchesCurrentTarget(binding, accessibility))
    }

    @Test
    fun rejectsMissingOrChangedRecognitionTargetsWithoutRouteFallback() {
        val binding = DictationRoutePolicy.bindAtRecognitionStart(target(), null)
        assertFalse(DictationRoutePolicy.matchesCurrentTarget(binding, null))
        assertFalse(DictationRoutePolicy.matchesCurrentTarget(binding, target(generation = 8L)))
        assertFalse(DictationRoutePolicy.matchesCurrentTarget(binding, target(packageName = "other.app")))
        assertFalse(DictationRoutePolicy.matchesCurrentTarget(binding, target(windowId = 2)))
        assertFalse(DictationRoutePolicy.matchesCurrentTarget(null, target()))
        assertNull(DictationRoutePolicy.bindAtRecognitionStart(null, null))
    }
}



class TypedMessageExactTextPolicyTest {
    @Test
    fun sendRequiresTheExactTextWrittenByTheCurrentTask() {
        assertTrue(
            VoiceTaskActionVerifier.canSendTypedMessage(
                lastTypedText = "  hello  ",
                lastTypedPackage = "example.app",
                currentPackage = "example.app",
                focusedText = "  hello  "
            )
        )
        assertFalse(
            VoiceTaskActionVerifier.canSendTypedMessage(
                lastTypedText = "  hello  ",
                lastTypedPackage = "example.app",
                currentPackage = "example.app",
                focusedText = "hello"
            )
        )
        assertFalse(
            VoiceTaskActionVerifier.canSendTypedMessage(
                lastTypedText = "hello",
                lastTypedPackage = "example.app",
                currentPackage = "example.app",
                focusedText = "hello "
            )
        )
    }
}

class TaskActionPostconditionPolicyTest {
    @Test
    fun messageSendRequiresScreenChangeVisibleMessageAndClearedComposer() {
        assertTrue(
            VoiceTaskActionVerifier.messageSendVerified(
                beforeSignature = "before",
                afterSignature = "after",
                textToVerify = "hello",
                textAppearedOnScreen = true,
                composerCleared = true
            )
        )
        assertFalse(
            VoiceTaskActionVerifier.messageSendVerified(
                beforeSignature = "before",
                afterSignature = "after",
                textToVerify = "hello",
                textAppearedOnScreen = true,
                composerCleared = false
            )
        )
        assertFalse(
            VoiceTaskActionVerifier.messageSendVerified(
                beforeSignature = "same",
                afterSignature = "same",
                textToVerify = "hello",
                textAppearedOnScreen = true,
                composerCleared = true
            )
        )
    }

    @Test
    fun searchRequiresNewNonEmptyResultsRatherThanPreexistingResults() {
        assertTrue(
            VoiceTaskActionVerifier.searchResultsVerified(
                submitted = true,
                beforeResults = listOf("old result"),
                afterResults = listOf("new result")
            )
        )
        assertTrue(
            VoiceTaskActionVerifier.searchResultsVerified(
                submitted = true,
                beforeResults = emptyList(),
                afterResults = listOf("first result")
            )
        )
        assertFalse(
            VoiceTaskActionVerifier.searchResultsVerified(
                submitted = true,
                beforeResults = listOf("old result"),
                afterResults = listOf("old result")
            )
        )
        assertFalse(
            VoiceTaskActionVerifier.searchResultsVerified(
                submitted = false,
                beforeResults = emptyList(),
                afterResults = listOf("first result")
            )
        )
        assertFalse(
            VoiceTaskActionVerifier.searchResultsVerified(
                submitted = true,
                beforeResults = emptyList(),
                afterResults = emptyList()
            )
        )
    }
}


class SendDispatchPolicyTest {
    private val target = InteractionTargetSnapshot(
        packageName = "example.app",
        windowId = 7,
        viewIdResourceName = "example.app:id/composer",
        className = "android.widget.EditText",
        bounds = InteractionBounds(10, 20, 300, 90),
        generation = 12L
    )
    private val sendControl = InteractionControlSnapshot(
        packageName = "example.app",
        windowId = 7,
        viewIdResourceName = "example.app:id/send",
        className = "android.widget.Button",
        bounds = InteractionBounds(310, 20, 350, 70)
    )

    private fun allowed(
        packageName: String = "example.app",
        text: String = "hello",
        currentTarget: InteractionTargetSnapshot? = target,
        currentControl: InteractionControlSnapshot? = sendControl,
        generation: Long = 12L
    ) = SendDispatchPolicy.canDispatch(
        expectedPackage = "example.app",
        currentPackage = packageName,
        expectedText = "hello",
        currentText = text,
        expectedTarget = target,
        currentTarget = currentTarget,
        expectedControl = sendControl,
        currentControl = currentControl,
        currentGeneration = generation
    )

    @Test
    fun sendDispatchRequiresExactPackagePayloadEditorAndControl() {
        assertTrue(allowed())
        assertFalse(allowed(packageName = "other.app"))
        assertFalse(allowed(text = "hello changed"))
        assertFalse(allowed(currentTarget = target.copy(generation = 13L)))
        assertFalse(allowed(currentTarget = target.copy(viewIdResourceName = "example.app:id/other")))
        assertFalse(allowed(currentControl = sendControl.copy(bounds = InteractionBounds(311, 20, 350, 70))))
        assertFalse(allowed(currentControl = null))
        assertFalse(allowed(generation = 13L))
    }
}

class SendControlFreshnessPolicyTest {
    private val control = InteractionControlSnapshot(
        packageName = "example.app",
        windowId = 7,
        viewIdResourceName = "example.app:id/send",
        className = "android.widget.Button",
        bounds = InteractionBounds(310, 20, 360, 70)
    )

    private fun allowed(
        refreshSucceeded: Boolean = true,
        currentPackage: String = "example.app",
        currentControl: InteractionControlSnapshot? = control,
        visible: Boolean = true,
        enabled: Boolean = true,
        clickable: Boolean = true,
        explicitSendSemantics: Boolean = true
    ) = SendControlFreshnessPolicy.canDispatch(
        refreshSucceeded = refreshSucceeded,
        expectedPackage = "example.app",
        currentPackage = currentPackage,
        expectedControl = control,
        currentControl = currentControl,
        visible = visible,
        enabled = enabled,
        clickable = clickable,
        explicitSendSemantics = explicitSendSemantics
    )

    @Test
    fun freshUniqueSendControlCanPassFinalGate() {
        assertTrue(allowed())
    }

    @Test
    fun staleOrChangedSendControlFailsClosed() {
        assertFalse(allowed(refreshSucceeded = false))
        assertFalse(allowed(currentPackage = "other.app"))
        assertFalse(allowed(currentControl = control.copy(
            bounds = InteractionBounds(311, 20, 361, 70)
        )))
        assertFalse(allowed(visible = false))
        assertFalse(allowed(enabled = false))
        assertFalse(allowed(clickable = false))
        assertFalse(allowed(explicitSendSemantics = false))
    }
}

class OneShotSendAttemptGateTest {
    @Test
    fun sendAttemptCanBeConsumedOnlyOnceUntilAnewVerifiedWrite() {
        val gate = OneShotSendAttemptGate()
        assertFalse(gate.isConsumed())
        assertTrue(gate.tryConsume())
        assertTrue(gate.isConsumed())
        assertFalse(gate.tryConsume())

        // An accepted-but-unverified or rejected send does not re-arm the gate.
        assertFalse(gate.tryConsume())
        assertTrue(gate.isConsumed())

        gate.armAfterVerifiedWrite()
        assertFalse(gate.isConsumed())
        assertTrue(gate.tryConsume())
        assertFalse(gate.tryConsume())
    }
}

class MessageSendFreshnessPolicyTest {
    @Test
    fun previouslyVisibleIdenticalTextCannotProveTheNewSend() {
        assertTrue(
            VoiceTaskActionVerifier.messageSendVerified(
                beforeSignature = "before",
                afterSignature = "after",
                textToVerify = "hello",
                textAppearedOnScreen = true,
                composerCleared = true,
                textAlreadyVisibleBefore = false
            )
        )
        assertFalse(
            VoiceTaskActionVerifier.messageSendVerified(
                beforeSignature = "before",
                afterSignature = "after",
                textToVerify = "hello",
                textAppearedOnScreen = true,
                composerCleared = true,
                textAlreadyVisibleBefore = true
            )
        )
    }
}
