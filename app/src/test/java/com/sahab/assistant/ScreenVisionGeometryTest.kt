package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenVisionGeometryTest {

    @Test
    fun normalizedBoundsMapBetweenScreenshotAndDisplayCoordinates() {
        val geometry = ScreenImageGeometry(
            imageWidth = 1080,
            imageHeight = 2400,
            displayWidth = 540,
            displayHeight = 1200,
            displayOffsetX = 0,
            displayOffsetY = 24
        )
        val source = NormalizedScreenRect(0.1f, 0.2f, 0.5f, 0.4f)

        val display = geometry.toDisplay(source)

        assertNotNull(display)
        assertEquals(54, display!!.left)
        assertEquals(264, display.top)
        assertEquals(270, display.right)
        assertEquals(504, display.bottom)
        val roundTrip = geometry.toNormalized(display)
        assertNotNull(roundTrip)
        assertEquals(source.left, roundTrip!!.left, 0.001f)
        assertEquals(source.top, roundTrip.top, 0.001f)
        assertEquals(source.right, roundTrip.right, 0.001f)
        assertEquals(source.bottom, roundTrip.bottom, 0.001f)
    }

    @Test
    fun invalidAndOutOfFrameRectanglesAreRejectedOrSafelyClamped() {
        assertFalse(NormalizedScreenRect(0.8f, 0.2f, 0.3f, 0.7f).isValid)
        assertNull(NormalizedScreenRect(Float.NaN, 0f, 0.5f, 0.5f).clamp())
        assertEquals(
            NormalizedScreenRect(0f, 0.2f, 0.8f, 1f),
            NormalizedScreenRect(-0.2f, 0.2f, 0.8f, 1.4f).clamp()
        )
        assertNull(
            ScreenImageGeometry(0, 100, 100, 100)
                .toDisplay(NormalizedScreenRect(0f, 0f, 1f, 1f))
        )
    }

    @Test
    fun intersectionOverUnionIsBoundedAndGeometryAware() {
        val first = NormalizedScreenRect(0f, 0f, 0.5f, 0.5f)
        val same = NormalizedScreenRect(0f, 0f, 0.5f, 0.5f)
        val disjoint = NormalizedScreenRect(0.6f, 0.6f, 1f, 1f)

        assertEquals(1f, first.intersectionOverUnion(same), 0.0001f)
        assertEquals(0f, first.intersectionOverUnion(disjoint), 0.0001f)
        assertTrue(first.intersectionOverUnion(NormalizedScreenRect(0.25f, 0.25f, 0.75f, 0.75f)) in 0f..1f)
    }

    @Test
    fun visualEvidenceAloneNeverAuthorizesAccessibilityAction() {
        val bounds = NormalizedScreenRect(0.1f, 0.1f, 0.3f, 0.2f)
        val visionOnly = ScreenPerceptionRegion(
            bounds = bounds,
            role = ScreenVisualRole.BUTTON,
            caption = "زر",
            confidence = 0.99f,
            evidence = setOf(ScreenPerceptionSource.VISUAL_MODEL)
        )
        val ocrOnly = visionOnly.copy(evidence = setOf(ScreenPerceptionSource.OCR))
        val grounded = visionOnly.copy(
            evidence = setOf(
                ScreenPerceptionSource.VISUAL_MODEL,
                ScreenPerceptionSource.ACCESSIBILITY
            ),
            accessibilityElementId = "window-1/node-4",
            accessibilityActionable = true
        )

        assertFalse(visionOnly.safeForAccessibilityAction)
        assertFalse(ocrOnly.safeForAccessibilityAction)
        assertTrue(grounded.safeForAccessibilityAction)
        assertFalse(grounded.copy(accessibilityActionable = false).safeForAccessibilityAction)
        assertFalse(grounded.copy(confidence = 0.5f).safeForAccessibilityAction)
    }

    @Test
    fun visualCandidatesRejectInvalidConfidenceAndAccessibilityAsModelOutput() {
        val bounds = NormalizedScreenRect(0.1f, 0.1f, 0.4f, 0.3f)
        assertTrue(
            ScreenVisualCandidate(
                "det-1", bounds, ScreenVisualRole.ICON, confidence = 0.9f,
                source = ScreenPerceptionSource.VISUAL_MODEL
            ).isUsable
        )
        assertFalse(
            ScreenVisualCandidate(
                "det-2", bounds, confidence = 1.1f,
                source = ScreenPerceptionSource.VISUAL_MODEL
            ).isUsable
        )
        assertFalse(
            ScreenVisualCandidate(
                "det-3", bounds, confidence = 0.9f,
                source = ScreenPerceptionSource.ACCESSIBILITY
            ).isUsable
        )
    }
}
