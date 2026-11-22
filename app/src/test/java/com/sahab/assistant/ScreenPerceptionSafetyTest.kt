package com.sahab.assistant

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenPerceptionSafetyTest {

    private val bounds = NormalizedScreenRect(0.1f, 0.1f, 0.4f, 0.3f)

    @Test
    fun visualOnlyEvidenceNeverAuthorizesAnAction() {
        val region = ScreenPerceptionRegion(
            bounds = bounds,
            role = ScreenVisualRole.BUTTON,
            caption = "Settings",
            confidence = 0.99f,
            evidence = setOf(ScreenPerceptionSource.VISUAL_MODEL)
        )

        assertFalse(region.safeForAccessibilityAction)
    }

    @Test
    fun freshActionableAccessibilityMatchCanBeUsedAsGroundingEvidence() {
        val region = ScreenPerceptionRegion(
            bounds = bounds,
            role = ScreenVisualRole.BUTTON,
            caption = "Settings",
            confidence = 0.95f,
            evidence = setOf(
                ScreenPerceptionSource.VISUAL_MODEL,
                ScreenPerceptionSource.ACCESSIBILITY
            ),
            accessibilityElementId = "node-12",
            accessibilityActionable = true
        )

        assertTrue(region.safeForAccessibilityAction)
    }

    @Test
    fun missingAccessibilityIdentityOrLowConfidenceFailsClosed() {
        val missingId = ScreenPerceptionRegion(
            bounds = bounds,
            role = ScreenVisualRole.BUTTON,
            caption = "Settings",
            confidence = 0.99f,
            evidence = setOf(ScreenPerceptionSource.ACCESSIBILITY),
            accessibilityActionable = true
        )
        val lowConfidence = ScreenPerceptionRegion(
            bounds = bounds,
            role = ScreenVisualRole.BUTTON,
            caption = "Settings",
            confidence = 0.5f,
            evidence = setOf(ScreenPerceptionSource.ACCESSIBILITY),
            accessibilityElementId = "node-13",
            accessibilityActionable = true
        )

        assertFalse(missingId.safeForAccessibilityAction)
        assertFalse(lowConfidence.safeForAccessibilityAction)
    }
}
