package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Test

class ScreenOcrFramePolicyTest {
    private val snapshot = ScreenSemanticSnapshot(
        packageName = "example.app",
        windowClass = "Main",
        capturedAtMillis = 1_000L,
        screenWidth = 100,
        screenHeight = 200,
        density = 1f,
        elements = emptyList(),
        truncated = false,
        windows = listOf(
            ScreenWindowDescriptor(7, 1, 2, true, true, "example.app", "Main", 0, false)
        )
    )

    private val geometry = ScreenImageGeometry(
        imageWidth = 100,
        imageHeight = 200,
        displayWidth = 100,
        displayHeight = 200
    )

    private fun frame(
        packageName: String = "example.app",
        capturedAtMillis: Long = 1_000L,
        interactionGeneration: Long = 42L,
        windowIds: List<Int> = listOf(7),
        imageWidth: Int = 100,
        imageHeight: Int = 200,
        resultWidth: Int = imageWidth,
        resultHeight: Int = imageHeight,
        words: List<OcrWord> = listOf(
            OcrWord("Continue", OcrBounds(10, 20, 70, 40), 91f)
        )
    ) = ScreenOcrFrame(
        identity = ScreenOcrFrameIdentity(
            packageName, capturedAtMillis, interactionGeneration,
            windowIds, imageWidth, imageHeight
        ),
        result = OcrResult(
            text = "Continue",
            words = words,
            meanConfidence = 91,
            imageWidth = resultWidth,
            imageHeight = resultHeight
        )
    )

    @Test
    fun acceptsOcrOnlyWhenCaptureIdentityAndImageGeometryMatch() {
        val accepted = ScreenOcrFramePolicy.validatedResult(
            frame(), snapshot, 42L, geometry
        )

        assertNotNull(accepted)
        assertEquals("Continue", accepted!!.words.single().text)
    }

    @Test
    fun rejectsOcrFromAnotherPackageOrCaptureTimestamp() {
        assertNull(
            ScreenOcrFramePolicy.validatedResult(
                frame(packageName = "other.app"), snapshot, 42L, geometry
            )
        )
        assertNull(
            ScreenOcrFramePolicy.validatedResult(
                frame(capturedAtMillis = 999L), snapshot, 42L, geometry
            )
        )
    }

    @Test
    fun rejectsOcrFromAnotherInteractionGenerationOrWindow() {
        assertNull(
            ScreenOcrFramePolicy.validatedResult(
                frame(interactionGeneration = 41L), snapshot, 42L, geometry
            )
        )
        assertNull(
            ScreenOcrFramePolicy.validatedResult(
                frame(windowIds = listOf(8)), snapshot, 42L, geometry
            )
        )
    }

    @Test
    fun rejectsOcrWhenResultOrFrameDimensionsDifferFromCapturedBitmap() {
        assertNull(
            ScreenOcrFramePolicy.validatedResult(
                frame(resultWidth = 99), snapshot, 42L, geometry
            )
        )
        assertNull(
            ScreenOcrFramePolicy.validatedResult(
                frame(imageHeight = 199, resultHeight = 199), snapshot, 42L, geometry
            )
        )
    }

    @Test
    fun dropsMalformedWordGeometryAndConfidenceWithoutLosingValidWords() {
        val accepted = ScreenOcrFramePolicy.validatedResult(
            frame(
                words = listOf(
                    OcrWord("valid", OcrBounds(10, 20, 30, 40), 80f),
                    OcrWord("outside", OcrBounds(-1, 20, 30, 40), 90f),
                    OcrWord("beyond", OcrBounds(10, 20, 101, 40), 90f),
                    OcrWord("nan", OcrBounds(10, 20, 30, 40), Float.NaN),
                    OcrWord("over", OcrBounds(10, 20, 30, 40), 101f)
                )
            ),
            snapshot, 42L, geometry
        )

        assertEquals(listOf("valid"), accepted?.words?.map { it.text })
    }

    @Test
    fun rejectsInvalidExpectedCaptureContext() {
        assertNull(
            ScreenOcrFramePolicy.validatedResult(
                frame(interactionGeneration = -1L), snapshot, -1L, geometry
            )
        )
        assertNull(
            ScreenOcrFramePolicy.validatedResult(
                frame(packageName = ""), snapshot, 42L, geometry
            )
        )
    }
}
