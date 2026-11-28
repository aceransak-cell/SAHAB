package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessibilityPostconditionWaitPolicyTest {
    @Test
    fun requiresRepeatedMatchingConditionAndScreenSignature() {
        var progress = AccessibilityPostconditionProgress(0, null)
        progress = AccessibilityPostconditionWaitPolicy.advance(
            progress, AccessibilityPostconditionSample("app", "screen-a", 1L, true)
        )
        assertFalse(AccessibilityPostconditionWaitPolicy.isReady(progress, 2))
        progress = AccessibilityPostconditionWaitPolicy.advance(
            progress, AccessibilityPostconditionSample("app", "screen-a", 1L, true)
        )
        assertTrue(AccessibilityPostconditionWaitPolicy.isReady(progress, 2))
    }

    @Test
    fun signatureChangeRestartsStabilityWindow() {
        var progress = AccessibilityPostconditionProgress(2, "screen-a")
        progress = AccessibilityPostconditionWaitPolicy.advance(
            progress, AccessibilityPostconditionSample("app", "screen-b", 1L, true)
        )
        assertEquals(1, progress.consecutiveStableSamples)
        assertFalse(AccessibilityPostconditionWaitPolicy.isReady(progress, 2))
    }

    @Test
    fun packageOrGenerationChangeRestartsStabilityWindow() {
        val progress = AccessibilityPostconditionWaitPolicy.advance(
            AccessibilityPostconditionProgress(2, "screen-a", "app.one", 7L),
            AccessibilityPostconditionSample("app.two", "screen-a", 8L, true)
        )
        assertEquals(1, progress.consecutiveStableSamples)
        assertFalse(AccessibilityPostconditionWaitPolicy.isReady(progress, 2))
    }

    @Test
    fun generationChangeRestartsEvidenceAndCanStabilizeWithinNewGeneration() {
        var progress = AccessibilityPostconditionProgress(0, null)
        progress = AccessibilityPostconditionWaitPolicy.advance(
            progress, AccessibilityPostconditionSample("app", "screen-a", 7L, true)
        )
        progress = AccessibilityPostconditionWaitPolicy.advance(
            progress, AccessibilityPostconditionSample("app", "screen-a", 8L, true)
        )
        assertEquals(1, progress.consecutiveStableSamples)
        assertFalse(AccessibilityPostconditionWaitPolicy.isReady(progress, 2))

        progress = AccessibilityPostconditionWaitPolicy.advance(
            progress, AccessibilityPostconditionSample("app", "screen-a", 8L, true)
        )
        assertTrue(AccessibilityPostconditionWaitPolicy.isReady(progress, 2))
    }

    @Test
    fun unmetConditionResetsConsecutiveEvidence() {
        val progress = AccessibilityPostconditionWaitPolicy.advance(
            AccessibilityPostconditionProgress(2, "screen-a"),
            AccessibilityPostconditionSample("app", "screen-a", 1L, false)
        )
        assertEquals(0, progress.consecutiveStableSamples)
        assertFalse(AccessibilityPostconditionWaitPolicy.isReady(progress, 2))
    }

    @Test
    fun missingSignatureCannotVerifyPostcondition() {
        val progress = AccessibilityPostconditionWaitPolicy.advance(
            AccessibilityPostconditionProgress(1, "screen-a"),
            AccessibilityPostconditionSample("app", null, 1L, true)
        )
        assertEquals(0, progress.consecutiveStableSamples)
        assertFalse(AccessibilityPostconditionWaitPolicy.isReady(progress, 1))
    }

    @Test
    fun stableSampleRequirementIsBounded() {
        val progress = AccessibilityPostconditionProgress(5, "screen-a")
        assertTrue(AccessibilityPostconditionWaitPolicy.isReady(progress, 99))
    }
}
