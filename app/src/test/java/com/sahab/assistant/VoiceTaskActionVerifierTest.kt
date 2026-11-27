package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceTaskActionVerifierTest {
    @Test
    fun sharedOutcomeClassificationDistinguishesSuccessFailureAndAmbiguity() {
        val success = VoiceTaskActionVerifier.classify(
            actionAccepted = true,
            postconditionVerified = true,
            evidenceFresh = true,
            evidenceSource = ActionEvidenceSource.FOCUSED_TEXT,
            reasonCode = "TEXT_MATCHED"
        )
        assertEquals(ActionOutcome.VERIFIED_SUCCESS, success.outcome)
        assertTrue(success.isVerifiedSuccess)
        assertEquals(ActionEvidenceSource.FOCUSED_TEXT, success.evidenceSource)

        val failure = VoiceTaskActionVerifier.classify(
            actionAccepted = true,
            postconditionVerified = false,
            evidenceFresh = true,
            evidenceSource = ActionEvidenceSource.FOCUSED_TEXT,
            reasonCode = "TEXT_MISMATCH"
        )
        assertEquals(ActionOutcome.VERIFIED_FAILURE, failure.outcome)
        assertFalse(failure.isVerifiedSuccess)

        val inconclusive = VoiceTaskActionVerifier.classify(
            actionAccepted = true,
            postconditionVerified = null,
            evidenceFresh = true,
            evidenceSource = ActionEvidenceSource.SCREEN_SIGNATURE,
            reasonCode = "POSTCONDITION_NOT_OBSERVED"
        )
        assertEquals(ActionOutcome.AMBIGUOUS, inconclusive.outcome)

        val stale = VoiceTaskActionVerifier.classify(
            actionAccepted = true,
            postconditionVerified = true,
            evidenceFresh = false,
            evidenceSource = ActionEvidenceSource.SCREEN_SIGNATURE,
            reasonCode = "STALE_EVIDENCE"
        )
        assertEquals(ActionOutcome.AMBIGUOUS, stale.outcome)

        val rejected = VoiceTaskActionVerifier.classify(
            actionAccepted = false,
            postconditionVerified = null,
            evidenceFresh = false,
            evidenceSource = ActionEvidenceSource.VISIBLE_SCREEN_TEXT,
            reasonCode = "ACTION_REJECTED"
        )
        assertEquals(ActionOutcome.VERIFIED_FAILURE, rejected.outcome)
        assertEquals(ActionEvidenceSource.NONE, rejected.evidenceSource)
    }

    @Test
    fun clipboardEvidenceCanVerifyCopyAndMissingEvidenceStaysAmbiguous() {
        val copied = VoiceTaskActionVerifier.classify(
            actionAccepted = true,
            postconditionVerified = true,
            evidenceFresh = true,
            evidenceSource = ActionEvidenceSource.CLIPBOARD,
            reasonCode = "COPY_VERIFIED"
        )
        assertEquals(ActionOutcome.VERIFIED_SUCCESS, copied.outcome)
        assertEquals(ActionEvidenceSource.CLIPBOARD, copied.evidenceSource)

        val unconfirmedPaste = VoiceTaskActionVerifier.classify(
            actionAccepted = true,
            postconditionVerified = null,
            evidenceFresh = false,
            evidenceSource = ActionEvidenceSource.FOCUSED_TEXT,
            reasonCode = "PASTE_POSTCONDITION_UNCONFIRMED"
        )
        assertEquals(ActionOutcome.AMBIGUOUS, unconfirmedPaste.outcome)
        assertFalse(unconfirmedPaste.isVerifiedSuccess)
    }

    @Test
    fun typedTextRequiresExactTextAndSamePackage() {
        assertTrue(VoiceTaskActionVerifier.typedTextMatches("hello", " hello ", "app", "app"))
        assertFalse(VoiceTaskActionVerifier.typedTextMatches("hello", "hello!", "app", "app"))
        assertFalse(VoiceTaskActionVerifier.typedTextMatches("hello", "hello", "app", "other"))
    }

    @Test
    fun sendingRequiresTheExactTextInTheSameNonBlankPackage() {
        assertTrue(VoiceTaskActionVerifier.canSendTypedMessage("hello", "app", "app", "hello"))
        assertFalse(VoiceTaskActionVerifier.canSendTypedMessage("hello", "app", "other", "hello"))
        assertFalse(VoiceTaskActionVerifier.canSendTypedMessage("hello", "app", "app", "different"))
        assertFalse(VoiceTaskActionVerifier.canSendTypedMessage("", "app", "app", ""))
    }

    @Test
    fun sendVerificationRequiresChangedSignatureVisibleTextAndClearedComposer() {
        assertTrue(
            VoiceTaskActionVerifier.messageSendVerified(
                "before", "after", "hello",
                textAppearedOnScreen = true,
                composerCleared = true
            )
        )
        assertFalse(
            VoiceTaskActionVerifier.messageSendVerified(
                "before", "before", "hello",
                textAppearedOnScreen = true,
                composerCleared = true
            )
        )
        assertFalse(
            VoiceTaskActionVerifier.messageSendVerified(
                null, "after", "hello",
                textAppearedOnScreen = true,
                composerCleared = true
            )
        )
        assertFalse(
            VoiceTaskActionVerifier.messageSendVerified(
                "", "after", "hello",
                textAppearedOnScreen = true,
                composerCleared = true
            )
        )
        assertFalse(
            VoiceTaskActionVerifier.messageSendVerified(
                "before", "after", "hello",
                textAppearedOnScreen = true,
                composerCleared = false
            )
        )
        assertFalse(
            VoiceTaskActionVerifier.messageSendVerified(
                "before", "after", "hello",
                textAppearedOnScreen = false,
                composerCleared = true
            )
        )
        assertFalse(
            VoiceTaskActionVerifier.messageSendVerified(
                "before", "after", "",
                textAppearedOnScreen = true,
                composerCleared = true
            )
        )
        assertFalse(
            VoiceTaskActionVerifier.messageSendVerified(
                "before", "after", "hello",
                textAppearedOnScreen = true,
                composerCleared = true,
                textAlreadyVisibleBefore = true
            )
        )
    }

    @Test
    fun sendPostconditionRequiresANewVisibleMessageNodeAndAllowsRepeatedIdenticalText() {
        fun verify(
            beforeCount: Int? = 1,
            afterCount: Int? = 2,
            beforePackage: String? = "chat.app",
            afterPackage: String? = "chat.app",
            beforeWindowId: Int? = 12,
            afterWindowId: Int? = 12,
            signature: String? = "fresh-screen",
            composerCleared: Boolean = true
        ) = VoiceTaskActionVerifier.messageSendPostconditionVerified(
            expectedPackage = "chat.app",
            beforePackage = beforePackage,
            afterPackage = afterPackage,
            beforeWindowId = beforeWindowId,
            afterWindowId = afterWindowId,
            afterSignature = signature,
            beforeTextMatchCount = beforeCount,
            afterTextMatchCount = afterCount,
            composerCleared = composerCleared
        )

        // An identical message already existed; a second matching node is new evidence.
        assertTrue(verify(beforeCount = 1, afterCount = 2))
        assertTrue(verify(beforeCount = 0, afterCount = 1))
        assertFalse(verify(beforeCount = 1, afterCount = 1))
        assertFalse(verify(beforeCount = 2, afterCount = 1))
        assertFalse(verify(beforeCount = null, afterCount = 2))
        assertFalse(verify(beforeCount = 1, afterCount = null))
        assertFalse(verify(afterPackage = "other.app"))
        assertFalse(verify(beforeWindowId = null))
        assertFalse(verify(afterWindowId = 13))
        assertFalse(verify(signature = null))
        assertFalse(verify(composerCleared = false))
    }

    @Test
    fun elementLocalGesturesRequireFreshScreenChangeInSamePackage() {
        assertTrue(
            AccessibilityActionEvidencePolicy.isVerifiedScreenChange(
                "before", "after", "app.one", "app.one", requireSamePackage = true
            )
        )
        assertFalse(
            AccessibilityActionEvidencePolicy.isVerifiedScreenChange(
                "before", "after", "app.one", "app.two", requireSamePackage = true
            )
        )
        assertFalse(
            AccessibilityActionEvidencePolicy.isVerifiedScreenChange(
                "before", "before", "app.one", "app.one", requireSamePackage = true
            )
        )
        assertFalse(
            AccessibilityActionEvidencePolicy.isVerifiedScreenChange(
                null, "after", "app.one", "app.one", requireSamePackage = true
            )
        )
        assertTrue(
            AccessibilityActionEvidencePolicy.isVerifiedScreenChange(
                "before", "after", "app.one", "app.two", requireSamePackage = false
            )
        )
    }

    @Test
    fun webNavigationRequiresMatchingHostAndFreshPageEvidence() {
        assertTrue(
            VoiceTaskActionVerifier.webNavigationVerified(
                openAccepted = true,
                externalWindowVisible = true,
                beforeUrl = "https://example.com/old",
                afterUrl = "https://example.com/new",
                requestedUrl = "https://example.com/new",
                beforeScreenSignature = "screen-before",
                afterScreenSignature = "screen-after"
            )
        )
        assertTrue(
            VoiceTaskActionVerifier.webNavigationVerified(
                openAccepted = true,
                externalWindowVisible = true,
                beforeUrl = "https://example.com/new/",
                afterUrl = "https://example.com/new",
                requestedUrl = "https://example.com/new/",
                beforeScreenSignature = "same-screen",
                afterScreenSignature = "same-screen"
            )
        )
        assertFalse(
            VoiceTaskActionVerifier.webNavigationVerified(
                openAccepted = true,
                externalWindowVisible = true,
                beforeUrl = "https://example.com/old",
                afterUrl = "https://example.com/old",
                requestedUrl = "https://example.com/new",
                beforeScreenSignature = "same-screen",
                afterScreenSignature = "same-screen"
            )
        )
        assertFalse(
            VoiceTaskActionVerifier.webNavigationVerified(
                openAccepted = true,
                externalWindowVisible = false,
                beforeUrl = null,
                afterUrl = "https://example.com/new",
                requestedUrl = "https://example.com/new",
                beforeScreenSignature = null,
                afterScreenSignature = "screen-after"
            )
        )
        assertFalse(
            VoiceTaskActionVerifier.webNavigationVerified(
                openAccepted = true,
                externalWindowVisible = true,
                beforeUrl = "https://example.com/old",
                afterUrl = "https://unrelated.example/new",
                requestedUrl = "https://example.com/new",
                beforeScreenSignature = "screen-before",
                afterScreenSignature = "screen-after"
            )
        )
        assertFalse(
            VoiceTaskActionVerifier.webNavigationVerified(
                openAccepted = true,
                externalWindowVisible = true,
                beforeUrl = "https://example.com/old",
                afterUrl = "https://example.com/other",
                requestedUrl = "https://example.com/new",
                beforeScreenSignature = "screen-before",
                afterScreenSignature = "screen-after"
            )
        )
        assertFalse(
            VoiceTaskActionVerifier.webNavigationVerified(
                openAccepted = true,
                externalWindowVisible = true,
                beforeUrl = "http://example.com/new",
                afterUrl = "http://example.com/new",
                requestedUrl = "https://example.com/new",
                beforeScreenSignature = "screen-before",
                afterScreenSignature = "screen-after"
            )
        )
        assertFalse(
            VoiceTaskActionVerifier.webNavigationVerified(
                openAccepted = true,
                externalWindowVisible = true,
                beforeUrl = "https://example.com/new?old=1",
                afterUrl = "https://example.com/new?old=1",
                requestedUrl = "https://example.com/new?new=1",
                beforeScreenSignature = "screen-before",
                afterScreenSignature = "screen-after"
            )
        )
        assertFalse(
            VoiceTaskActionVerifier.webNavigationVerified(
                openAccepted = true,
                externalWindowVisible = true,
                beforeUrl = "https://example.com/new#old",
                afterUrl = "https://example.com/new#old",
                requestedUrl = "https://example.com/new",
                beforeScreenSignature = "screen-before",
                afterScreenSignature = "screen-after"
            )
        )
        assertFalse(
            VoiceTaskActionVerifier.webNavigationVerified(
                openAccepted = true,
                externalWindowVisible = true,
                beforeUrl = "mailto:user@example.com",
                afterUrl = "mailto:user@example.com",
                requestedUrl = "mailto:user@example.com",
                beforeScreenSignature = "screen-before",
                afterScreenSignature = "screen-after"
            )
        )
        assertFalse(
            VoiceTaskActionVerifier.webNavigationVerified(
                openAccepted = false,
                externalWindowVisible = true,
                beforeUrl = null,
                afterUrl = "https://example.com/new",
                requestedUrl = "https://example.com/new",
                beforeScreenSignature = null,
                afterScreenSignature = "screen-after"
            )
        )
    }

    @Test
    fun searchVerificationRequiresChangedNonEmptyResultsAfterSubmission() {
        assertTrue(
            VoiceTaskActionVerifier.searchResultsVerified(
                true, emptyList(), listOf("result")
            )
        )
        assertTrue(
            VoiceTaskActionVerifier.searchResultsVerified(
                true, listOf("old"), listOf("new")
            )
        )
        assertFalse(
            VoiceTaskActionVerifier.searchResultsVerified(
                true, listOf("same"), listOf("same")
            )
        )
        assertFalse(
            VoiceTaskActionVerifier.searchResultsVerified(
                false, emptyList(), listOf("result")
            )
        )
        assertFalse(
            VoiceTaskActionVerifier.searchResultsVerified(
                true, emptyList(), emptyList()
            )
        )
    }
}


class TypedActionVerificationResultTest {
    @Test
    fun classifiedOutcomeRetainsTheActionKindWithoutChangingEvidenceSemantics() {
        val click = VoiceTaskActionVerifier.classify(
            actionAccepted = true,
            postconditionVerified = true,
            evidenceFresh = true,
            evidenceSource = ActionEvidenceSource.ACCESSIBILITY_SCREEN_CHANGE,
            reasonCode = "TARGET_CLICK_SCREEN_CHANGED",
            action = UniversalInteractionAction.CLICK
        )
        assertEquals(ActionOutcome.VERIFIED_SUCCESS, click.outcome)
        assertEquals(UniversalInteractionAction.CLICK, click.action)
        assertTrue(click.actionAccepted)

        val uncertainSend = VoiceTaskActionVerifier.classify(
            actionAccepted = true,
            postconditionVerified = null,
            evidenceFresh = true,
            evidenceSource = ActionEvidenceSource.SCREEN_SIGNATURE,
            reasonCode = "SEND_OUTCOME_UNCONFIRMED",
            action = UniversalInteractionAction.SEND
        )
        assertEquals(ActionOutcome.AMBIGUOUS, uncertainSend.outcome)
        assertEquals(UniversalInteractionAction.SEND, uncertainSend.action)
        assertTrue(uncertainSend.actionAccepted)

        val rejectedSearch = VoiceTaskActionVerifier.classify(
            actionAccepted = false,
            postconditionVerified = null,
            evidenceFresh = false,
            evidenceSource = ActionEvidenceSource.NONE,
            reasonCode = "SEARCH_FIELD_NOT_IDENTIFIED",
            action = UniversalInteractionAction.SEARCH
        )
        assertEquals(ActionOutcome.VERIFIED_FAILURE, rejectedSearch.outcome)
        assertEquals(ActionEvidenceSource.NONE, rejectedSearch.evidenceSource)
        assertEquals(UniversalInteractionAction.SEARCH, rejectedSearch.action)
        assertFalse(rejectedSearch.actionAccepted)

        val staleGesture = VoiceTaskActionVerifier.classify(
            actionAccepted = true,
            postconditionVerified = null,
            evidenceFresh = false,
            evidenceSource = ActionEvidenceSource.NONE,
            reasonCode = "ACCESSIBILITY_SERVICE_LIFECYCLE_CHANGED",
            action = UniversalInteractionAction.LONG_PRESS
        )
        assertEquals(ActionOutcome.AMBIGUOUS, staleGesture.outcome)
        assertEquals(UniversalInteractionAction.LONG_PRESS, staleGesture.action)
        assertTrue(staleGesture.actionAccepted)
    }
}


class AccessibilityGestureCompletionPolicyTest {
    @Test
    fun cancelledGestureIsFailureButMissingCompletionIsAmbiguous() {
        val cancelled = AccessibilityGestureCompletionPolicy.classify(
            UniversalInteractionAction.DRAG,
            completionObserved = true,
            gestureCompleted = false
        )
        assertEquals(ActionOutcome.VERIFIED_FAILURE, cancelled.outcome)
        assertFalse(cancelled.actionAccepted)

        val timedOut = AccessibilityGestureCompletionPolicy.classify(
            UniversalInteractionAction.LONG_PRESS,
            completionObserved = false,
            gestureCompleted = false
        )
        assertEquals(ActionOutcome.AMBIGUOUS, timedOut.outcome)
        assertTrue(timedOut.actionAccepted)
        assertEquals(UniversalInteractionAction.LONG_PRESS, timedOut.action)

        val completed = AccessibilityGestureCompletionPolicy.classify(
            UniversalInteractionAction.DRAG,
            completionObserved = true,
            gestureCompleted = true
        )
        assertEquals(ActionOutcome.AMBIGUOUS, completed.outcome)
        assertTrue(completed.actionAccepted)
    }
}


class MessageSendDispatchResultTest {
    @Test
    fun acceptedSendDispatchRemainsAmbiguousUntilPostcondition() {
        val result = VoiceTaskActionVerifier.messageSendDispatchResult(true)
        assertEquals(ActionOutcome.AMBIGUOUS, result.outcome)
        assertEquals(ActionEvidenceSource.NONE, result.evidenceSource)
        assertEquals(UniversalInteractionAction.SEND, result.action)
        assertTrue(result.actionAccepted)
        assertFalse(result.isVerifiedSuccess)
        assertEquals(
            "MESSAGE_SEND_DISPATCH_ACCEPTED_AWAITING_POSTCONDITION",
            result.reasonCode
        )
    }

    @Test
    fun rejectedSendDispatchIsVerifiedFailure() {
        val result = VoiceTaskActionVerifier.messageSendDispatchResult(false)
        assertEquals(ActionOutcome.VERIFIED_FAILURE, result.outcome)
        assertEquals(ActionEvidenceSource.NONE, result.evidenceSource)
        assertEquals(UniversalInteractionAction.SEND, result.action)
        assertFalse(result.actionAccepted)
    }
}


class ActionSpecificVerificationEnforcementTest {
    @Test
    fun genericScreenChangeCannotVerifyAWrite() {
        val result = VoiceTaskActionVerifier.classify(
            actionAccepted = true,
            postconditionVerified = true,
            evidenceFresh = true,
            evidenceSource = ActionEvidenceSource.SCREEN_SIGNATURE,
            reasonCode = "SCREEN_CHANGED",
            action = UniversalInteractionAction.WRITE
        )
        assertEquals(ActionOutcome.AMBIGUOUS, result.outcome)
        assertEquals(ActionEvidenceSource.NONE, result.evidenceSource)
        assertEquals("ACTION_POSTCONDITION_EVIDENCE_MISMATCH", result.reasonCode)
        assertFalse(result.isVerifiedSuccess)
    }

    @Test
    fun matchingActionEvidenceCanStillVerifySuccess() {
        val write = VoiceTaskActionVerifier.classify(
            actionAccepted = true,
            postconditionVerified = true,
            evidenceFresh = true,
            evidenceSource = ActionEvidenceSource.FOCUSED_TEXT,
            reasonCode = "TEXT_MATCH",
            action = UniversalInteractionAction.WRITE
        )
        val launch = VoiceTaskActionVerifier.classify(
            actionAccepted = true,
            postconditionVerified = true,
            evidenceFresh = true,
            evidenceSource = ActionEvidenceSource.FOREGROUND_PACKAGE,
            reasonCode = "APP_FOREGROUND",
            action = UniversalInteractionAction.OPEN_APP
        )
        assertEquals(ActionOutcome.VERIFIED_SUCCESS, write.outcome)
        assertEquals(ActionOutcome.VERIFIED_SUCCESS, launch.outcome)
    }

    @Test
    fun dispatchAcceptanceWithoutPostconditionRemainsAmbiguous() {
        val result = VoiceTaskActionVerifier.classify(
            actionAccepted = true,
            postconditionVerified = null,
            evidenceFresh = false,
            evidenceSource = ActionEvidenceSource.NONE,
            reasonCode = "DISPATCH_ACCEPTED",
            action = UniversalInteractionAction.SEND
        )
        assertEquals(ActionOutcome.AMBIGUOUS, result.outcome)
        assertFalse(result.isVerifiedSuccess)
    }
}


class MessageSendPostconditionPolicyTest {
    @Test
    fun newVisibleTextAndClearedComposerVerifyOnlyWithinSameAppAndGeneration() {
        assertTrue(
            VoiceTaskActionVerifier.messageSendPostconditionVerified(
                expectedPackage = "chat.app",
                beforePackage = "chat.app",
                afterPackage = "chat.app",
                beforeGeneration = 7L,
                afterGeneration = 7L,
                afterSignature = "stable-screen",
                textVisibleBefore = false,
                textVisibleAfter = true,
                composerCleared = true
            )
        )
    }

    @Test
    fun preexistingTextCannotBeMistakenForNewOutgoingMessage() {
        assertFalse(
            VoiceTaskActionVerifier.messageSendPostconditionVerified(
                "chat.app", "chat.app", "chat.app", 7L, 7L,
                "stable-screen", true, true, true
            )
        )
    }

    @Test
    fun packageOrGenerationChangeCannotVerifySend() {
        assertFalse(
            VoiceTaskActionVerifier.messageSendPostconditionVerified(
                "chat.app", "chat.app", "other.app", 7L, 7L,
                "stable-screen", false, true, true
            )
        )
        assertFalse(
            VoiceTaskActionVerifier.messageSendPostconditionVerified(
                "chat.app", "chat.app", "chat.app", 7L, 8L,
                "stable-screen", false, true, true
            )
        )
    }

    @Test
    fun missingSignatureOrComposerCannotVerifySend() {
        assertFalse(
            VoiceTaskActionVerifier.messageSendPostconditionVerified(
                "chat.app", "chat.app", "chat.app", 7L, 7L,
                null, false, true, true
            )
        )
        assertFalse(
            VoiceTaskActionVerifier.messageSendPostconditionVerified(
                "chat.app", "chat.app", "chat.app", 7L, 7L,
                "stable-screen", false, true, false
            )
        )
    }
}


class ForegroundAppLaunchPolicyTest {
    @org.junit.Test
    fun doesNotRelaunchAnAppAlreadyInTheForeground() {
        org.junit.Assert.assertFalse(ForegroundAppLaunchPolicy.shouldLaunch(isTargetForeground = true))
    }

    @org.junit.Test
    fun launchesAnInstalledAppWhenItIsNotInTheForeground() {
        org.junit.Assert.assertTrue(ForegroundAppLaunchPolicy.shouldLaunch(isTargetForeground = false))
    }
}
