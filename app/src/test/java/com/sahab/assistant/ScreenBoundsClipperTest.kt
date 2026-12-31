package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScreenBoundsClipperTest {

    @Test
    fun clipsPartiallyVisibleElementToWindowAndViewport() {
        val result = ScreenBoundsClipper.clip(
            bounds = ScreenElementBounds(-20, 40, 120, 160),
            screenWidth = 100,
            screenHeight = 120,
            windowBounds = ScreenElementBounds(10, 30, 90, 110)
        )

        assertEquals(ScreenElementBounds(10, 40, 90, 110), result)
    }

    @Test
    fun rejectsElementOutsideWindowEvenWhenInsideDisplay() {
        val result = ScreenBoundsClipper.clip(
            bounds = ScreenElementBounds(210, 40, 280, 100),
            screenWidth = 400,
            screenHeight = 800,
            windowBounds = ScreenElementBounds(0, 0, 200, 800)
        )

        assertNull(result)
    }

    @Test
    fun intersectsEveryScrollableAncestorClip() {
        val result = ScreenBoundsClipper.clip(
            bounds = ScreenElementBounds(20, 20, 180, 180),
            screenWidth = 300,
            screenHeight = 300,
            windowBounds = ScreenElementBounds(0, 0, 300, 300),
            scrollableAncestorBounds = listOf(
                ScreenElementBounds(10, 10, 150, 150),
                ScreenElementBounds(40, 30, 120, 130)
            )
        )

        assertEquals(ScreenElementBounds(40, 30, 120, 130), result)
    }

    @Test
    fun returnsNullWhenScrollableAncestorFullyClipsElement() {
        val result = ScreenBoundsClipper.clip(
            bounds = ScreenElementBounds(160, 160, 220, 220),
            screenWidth = 300,
            screenHeight = 300,
            scrollableAncestorBounds = listOf(ScreenElementBounds(0, 0, 150, 150))
        )

        assertNull(result)
    }

    @Test
    fun rejectsInvalidViewportDimensions() {
        assertNull(
            ScreenBoundsClipper.clip(
                bounds = ScreenElementBounds(0, 0, 20, 20),
                screenWidth = 0,
                screenHeight = 200
            )
        )
    }
}
