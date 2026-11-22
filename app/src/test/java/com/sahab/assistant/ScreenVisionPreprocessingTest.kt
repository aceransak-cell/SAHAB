package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenVisionPreprocessingTest {

    @Test
    fun letterboxPreservesAspectRatioForPortraitScreens() {
        val transform = ScreenLetterboxTransform.create(
            sourceWidth = 1080,
            sourceHeight = 2400,
            inputWidth = 960,
            inputHeight = 960
        )

        assertTrue(transform!!.isValid)
        assertEquals(432, transform.resizedWidth)
        assertEquals(960, transform.resizedHeight)
        assertEquals(264, transform.paddingLeft)
        assertEquals(0, transform.paddingTop)
    }

    @Test
    fun letterboxPreservesAspectRatioForLandscapeScreens() {
        val transform = ScreenLetterboxTransform.create(
            sourceWidth = 2400,
            sourceHeight = 1080,
            inputWidth = 960,
            inputHeight = 960
        )

        assertTrue(transform!!.isValid)
        assertEquals(960, transform.resizedWidth)
        assertEquals(432, transform.resizedHeight)
        assertEquals(0, transform.paddingLeft)
        assertEquals(264, transform.paddingTop)
    }

    @Test
    fun modelCoordinatesMapBackToOriginalScreenshot() {
        val transform = ScreenLetterboxTransform.create(1080, 2400, 960, 960)!!
        val source = ScreenElementBounds(100, 300, 800, 1700)
        val model = ScreenElementBounds(
            left = (source.left * transform.scale).toInt() + transform.paddingLeft,
            top = (source.top * transform.scale).toInt() + transform.paddingTop,
            right = (source.right * transform.scale).toInt() + transform.paddingLeft,
            bottom = (source.bottom * transform.scale).toInt() + transform.paddingTop
        )

        val mapped = transform.modelRectToSource(model)

        assertTrue(mapped!!.isValid)
        assertEquals(source.left, mapped.left)
        assertEquals(source.top, mapped.top)
        assertEquals(source.right, mapped.right)
        assertEquals(source.bottom, mapped.bottom)
    }

    @Test
    fun detectionsOutsideLetterboxedImageAreClippedToSourceBounds() {
        val transform = ScreenLetterboxTransform.create(1080, 2400, 960, 960)!!
        val mapped = transform.modelRectToSource(ScreenElementBounds(0, 0, 960, 960))

        assertTrue(mapped!!.isValid)
        assertEquals(0, mapped.left)
        assertEquals(0, mapped.top)
        assertEquals(1080, mapped.right)
        assertEquals(2400, mapped.bottom)
    }

    @Test
    fun invalidDimensionsAndPaddingOnlyBoxesAreRejected() {
        assertNull(ScreenLetterboxTransform.create(0, 100, 960, 960))
        val transform = ScreenLetterboxTransform.create(1080, 2400, 960, 960)!!
        assertNull(transform.modelRectToSource(ScreenElementBounds(0, 0, 100, 100)))
        assertFalse(
            ScreenLetterboxTransform.create(1080, 2400, 0, 960)?.isValid ?: false
        )
    }
}
