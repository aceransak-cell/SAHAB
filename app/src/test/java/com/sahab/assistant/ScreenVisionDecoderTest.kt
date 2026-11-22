package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenVisionDecoderTest {

    private val transform = ScreenLetterboxTransform.create(1000, 2000, 960, 960)!!

    private fun modelBounds(source: ScreenElementBounds) = ScreenElementBounds(
        left = (source.left * transform.scale).toInt() + transform.paddingLeft,
        top = (source.top * transform.scale).toInt() + transform.paddingTop,
        right = (source.right * transform.scale).toInt() + transform.paddingLeft,
        bottom = (source.bottom * transform.scale).toInt() + transform.paddingTop
    )

    @Test
    fun decodesBoxesIntoOriginalNormalizedScreenshotCoordinates() {
        val source = ScreenElementBounds(100, 200, 500, 600)
        val decoded = ScreenVisionDecoder.decode(
            detections = listOf(ScreenRawDetection(modelBounds(source), 0.91f, 0)),
            transform = transform,
            classLabels = listOf("Button")
        )

        assertEquals(1, decoded.size)
        assertEquals(ScreenVisualRole.BUTTON, decoded.single().role)
        assertEquals("Button", decoded.single().modelLabel)
        assertEquals(0.1f, decoded.single().bounds.left, 0.001f)
        assertEquals(0.1f, decoded.single().bounds.top, 0.001f)
        assertEquals(0.5f, decoded.single().bounds.right, 0.001f)
        assertEquals(0.3f, decoded.single().bounds.bottom, 0.001f)
    }

    @Test
    fun resolvesCanonicalBackPilotToNavigationRoleAndArabicCaption() {
        val source = ScreenElementBounds(100, 200, 500, 600)
        val decoded = ScreenVisionDecoder.decode(
            detections = listOf(ScreenRawDetection(modelBounds(source), 0.94f, 0)),
            transform = transform,
            classLabels = listOf("NAV_001")
        )

        assertEquals(1, decoded.size)
        assertEquals(ScreenVisualRole.NAVIGATION, decoded.single().role)
        assertEquals(
            ScreenVisualClassCatalog.findById("NAV_001")?.labelAr,
            decoded.single().caption
        )
    }

    @Test
    fun suppressesOverlappingDetectionsOfSameClassButKeepsDifferentClasses() {
        val source = ScreenElementBounds(100, 200, 500, 600)
        val box = modelBounds(source)
        val decoded = ScreenVisionDecoder.decode(
            detections = listOf(
                ScreenRawDetection(box, 0.95f, 0),
                ScreenRawDetection(box, 0.80f, 0),
                ScreenRawDetection(box, 0.88f, 1)
            ),
            transform = transform,
            classLabels = listOf("Button", "Icon")
        )

        assertEquals(2, decoded.size)
        assertTrue(decoded.any { it.role == ScreenVisualRole.BUTTON })
        assertTrue(decoded.any { it.role == ScreenVisualRole.ICON })
    }

    @Test
    fun filtersLowConfidenceInvalidClassesAndPaddingOnlyBoxes() {
        val source = ScreenElementBounds(100, 200, 500, 600)
        val decoded = ScreenVisionDecoder.decode(
            detections = listOf(
                ScreenRawDetection(modelBounds(source), 0.1f, 0),
                ScreenRawDetection(modelBounds(source), 0.9f, 3),
                ScreenRawDetection(ScreenElementBounds(0, 0, 100, 100), 0.9f, 0)
            ),
            transform = transform,
            classLabels = listOf("Button"),
            confidenceThreshold = 0.2f
        )

        assertTrue(decoded.isEmpty())
    }

    @Test
    fun attachesCalibratedSelfExplanationForCanonicalThreeHundredClassLogits() {
        val labels = ScreenVisualClassCatalog.all.map { it.id }
        val logits = List(300) { index -> if (index == 5) 7f else -2f }
        val source = ScreenElementBounds(100, 200, 500, 600)
        val decoded = ScreenVisionDecoder.decode(
            detections = listOf(
                ScreenRawDetection(modelBounds(source), 0.99f, 5, logits)
            ),
            transform = transform,
            classLabels = labels,
            temperature = 1.4f,
            calibrated = true
        )

        assertEquals(1, decoded.size)
        assertEquals("NAV_006", decoded.single().modelLabel)
        assertEquals("NAV_006", decoded.single().interpretation?.hypotheses?.first()?.classId)
        assertEquals(true, decoded.single().interpretation?.calibrated)
    }

    @Test
    fun rejectsDetectionWhenClassIndexConflictsWithItsOwnPosterior() {
        val labels = ScreenVisualClassCatalog.all.map { it.id }
        val logits = List(300) { index -> if (index == 6) 7f else -2f }
        val source = ScreenElementBounds(100, 200, 500, 600)
        val decoded = ScreenVisionDecoder.decode(
            detections = listOf(
                ScreenRawDetection(modelBounds(source), 0.99f, 5, logits)
            ),
            transform = transform,
            classLabels = labels
        )

        assertTrue(decoded.isEmpty())
    }

    @Test
    fun invalidDecoderConfigurationProducesNoCandidates() {
        val source = ScreenElementBounds(100, 200, 500, 600)
        assertTrue(
            ScreenVisionDecoder.decode(
                listOf(ScreenRawDetection(modelBounds(source), 0.9f, 0)),
                transform,
                listOf("Button"),
                confidenceThreshold = Float.NaN
            ).isEmpty()
        )
    }
}
