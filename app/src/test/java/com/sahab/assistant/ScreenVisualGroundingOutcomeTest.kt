package com.sahab.assistant

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenVisualGroundingOutcomeTest {

    private val point = ScreenGroundingPoint(
        query = "Settings",
        xPixels = 50,
        yPixels = 40,
        normalizedX = 0.5f,
        normalizedY = 0.4f,
        imageWidth = 100,
        imageHeight = 100
    )

    private val bounds = ScreenElementBounds(40, 30, 60, 50)

    @Test
    fun onlyFreshGroundedClickableTargetsAreSafeToTap() {
        val outcome = ScreenVisualGroundingOutcome(
            success = true,
            point = point,
            matchedElementLabel = "",
            matchedElementBounds = bounds,
            actionableAccessibilityMatch = true,
            staleScreen = false,
            error = null
        )

        assertTrue(outcome.safeToTap)
    }

    @Test
    fun visualPointWithoutAccessibilityTargetCannotBeTapped() {
        val outcome = ScreenVisualGroundingOutcome(
            success = true,
            point = point,
            matchedElementLabel = null,
            matchedElementBounds = null,
            actionableAccessibilityMatch = false,
            staleScreen = false,
            error = null
        )

        assertFalse(outcome.safeToTap)
    }

    @Test
    fun staleScreenCannotBeTappedEvenWhenOldTargetWasClickable() {
        val outcome = ScreenVisualGroundingOutcome(
            success = true,
            point = point,
            matchedElementLabel = "Settings",
            matchedElementBounds = bounds,
            actionableAccessibilityMatch = true,
            staleScreen = true,
            error = "stale"
        )

        assertFalse(outcome.safeToTap)
    }

    @Test
    fun invalidPointOrBoundsCannotBeTapped() {
        val invalidPoint = point.copy(xPixels = 100)
        val invalidPointOutcome = ScreenVisualGroundingOutcome(
            success = true,
            point = invalidPoint,
            matchedElementLabel = "Settings",
            matchedElementBounds = bounds,
            actionableAccessibilityMatch = true,
            staleScreen = false,
            error = null
        )
        val invalidBoundsOutcome = ScreenVisualGroundingOutcome(
            success = true,
            point = point,
            matchedElementLabel = "Settings",
            matchedElementBounds = ScreenElementBounds(10, 10, 10, 20),
            actionableAccessibilityMatch = true,
            staleScreen = false,
            error = null
        )

        assertFalse(invalidPointOutcome.safeToTap)
        assertFalse(invalidBoundsOutcome.safeToTap)
    }

    @Test
    fun failureFactoryNeverAuthorizesTap() {
        assertFalse(ScreenVisualGroundingOutcome.failure("model unavailable").safeToTap)
    }
}
