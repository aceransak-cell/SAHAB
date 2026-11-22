package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenVisionInterpreterTest {

    private val stableEvidence = ScreenInterpretationEvidence(
        accessibilityRole = "button",
        accessibilityLabel = "Search",
        ocrText = "Search",
        sameWindow = true,
        screenUnchanged = true
    )

    @Test
    fun producesNormalizedPosteriorAndRanksCompetingClasses() {
        val result = ScreenVisionInterpreter.interpret(
            logits = listOf(
                ScreenClassLogit("NAV_006", 5f),
                ScreenClassLogit("NAV_007", 1f),
                ScreenClassLogit("ACT_005", -1f)
            ),
            evidence = stableEvidence
        )

        assertEquals(ScreenInterpretationDecision.STRONG_MATCH, result.confidenceBand)
        assertEquals("NAV_006", result.hypotheses.first().classId)
        assertTrue(result.hypotheses.sumOf { it.probability.toDouble() } in 0.999..1.001)
        assertTrue(result.topTwoMargin > 0.25f)
        assertTrue(result.supportingEvidence.any { it.contains("Accessibility label") })
        assertTrue(result.supportingEvidence.any { it.contains("OCR") })
    }

    @Test
    fun ambiguityAndMissingWindowEvidenceNeverBecomeStrongMatch() {
        val result = ScreenVisionInterpreter.interpret(
            logits = listOf(
                ScreenClassLogit("NAV_006", 2f),
                ScreenClassLogit("NAV_007", 1.9f)
            ),
            evidence = stableEvidence.copy(sameWindow = false)
        )

        assertEquals(ScreenInterpretationDecision.AMBIGUOUS, result.confidenceBand)
        assertTrue(result.contradictingEvidence.any { it.contains("verified as active") })
    }

    @Test
    fun exactSemanticEvidenceCanSupportOrContradictTheLeadingClass() {
        val supported = ScreenVisionInterpreter.interpret(
            listOf(ScreenClassLogit("NAV_006", 5f), ScreenClassLogit("NAV_007", 0f)),
            stableEvidence
        )
        val contradicted = ScreenVisionInterpreter.interpret(
            listOf(ScreenClassLogit("NAV_006", 5f), ScreenClassLogit("NAV_007", 0f)),
            stableEvidence.copy(accessibilityLabel = "Settings")
        )

        assertTrue(supported.supportingEvidence.any { it.contains("exactly matches catalog class NAV_006") })
        assertTrue(contradicted.contradictingEvidence.any { it.contains("NAV_007") })
    }

    @Test
    fun uncalibratedLogitsAreExplicitlyMarkedUncalibrated() {
        val result = ScreenVisionInterpreter.interpret(
            logits = listOf(ScreenClassLogit("NAV_006", 4f), ScreenClassLogit("NAV_007", 0f)),
            evidence = stableEvidence
        )

        assertFalse(result.calibrated)
    }

    @Test
    fun temperatureSoftensPosteriorWithoutChangingTopClass() {
        val sharp = ScreenVisionInterpreter.interpret(
            listOf(ScreenClassLogit("NAV_006", 4f), ScreenClassLogit("NAV_007", 1f)),
            stableEvidence,
            temperature = 1f
        )
        val soft = ScreenVisionInterpreter.interpret(
            listOf(ScreenClassLogit("NAV_006", 4f), ScreenClassLogit("NAV_007", 1f)),
            stableEvidence,
            temperature = 3f
        )

        assertEquals(sharp.hypotheses.first().classId, soft.hypotheses.first().classId)
        assertTrue(soft.hypotheses.first().probability < sharp.hypotheses.first().probability)
    }

    @Test
    fun invalidInputsFailClosed() {
        val invalid = ScreenVisionInterpreter.interpret(
            listOf(ScreenClassLogit("NAV_006", Float.NaN)),
            stableEvidence
        )
        val duplicate = ScreenVisionInterpreter.interpret(
            listOf(ScreenClassLogit("NAV_006", 1f), ScreenClassLogit("NAV_006", 2f)),
            stableEvidence
        )
        val invalidTemperature = ScreenVisionInterpreter.interpret(
            listOf(ScreenClassLogit("NAV_006", 1f)),
            stableEvidence,
            temperature = 0f
        )

        assertEquals(ScreenInterpretationDecision.INVALID_INPUT, invalid.confidenceBand)
        assertEquals(ScreenInterpretationDecision.INVALID_INPUT, duplicate.confidenceBand)
        assertEquals(ScreenInterpretationDecision.INVALID_INPUT, invalidTemperature.confidenceBand)
    }

    @Test
    fun singleClassHasZeroEntropyAndUnitProbability() {
        val result = ScreenVisionInterpreter.interpret(
            listOf(ScreenClassLogit("NAV_006", 3f)),
            stableEvidence
        )

        assertEquals(0f, result.normalizedEntropy, 0.0001f)
        assertEquals(1f, result.hypotheses.single().probability, 0.0001f)
    }
}
