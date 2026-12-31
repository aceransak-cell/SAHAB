package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OcrEngineResultFusionTest {
    private fun result(
        text: String = "",
        words: List<OcrWord> = emptyList(),
        confidence: Int = 0,
        failure: String? = null,
        width: Int = 100,
        height: Int = 100
    ) = OcrResult(text, words, confidence, failure, width, height)

    private fun word(
        text: String,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        confidence: Float = 90f
    ) = OcrWord(text, OcrBounds(left, top, right, bottom), confidence)

    @Test
    fun scalesWordGeometryIntoActualBitmapDimensions() {
        val fused = OcrEngineResultFusion.combine(
            result(words = listOf(word("Hello", 10, 20, 20, 30))),
            result(),
            imageWidth = 200,
            imageHeight = 300
        )
        assertEquals(OcrBounds(20, 60, 40, 90), fused.words.single().bounds)
        assertEquals(200, fused.imageWidth)
        assertEquals(300, fused.imageHeight)
    }

    @Test
    fun clipsPartiallyOutsideWordsAndRejectsFullyOutsideWords() {
        val fused = OcrEngineResultFusion.combine(
            result(words = listOf(
                word("edge", -10, 10, 20, 30),
                word("outside", 120, 10, 140, 30)
            )),
            result(),
            imageWidth = 100,
            imageHeight = 100
        )
        assertEquals(listOf("edge"), fused.words.map { it.text })
        assertEquals(OcrBounds(0, 10, 20, 30), fused.words.single().bounds)
    }

    @Test
    fun rejectsNonFiniteAndOutOfRangeConfidenceButKeepsZero() {
        val fused = OcrEngineResultFusion.combine(
            result(words = listOf(
                word("zero", 0, 0, 10, 10, 0f),
                word("nan", 12, 0, 22, 10, Float.NaN),
                word("infinite", 24, 0, 34, 10, Float.POSITIVE_INFINITY),
                word("negative", 36, 0, 46, 10, -1f),
                word("too-high", 48, 0, 58, 10, 101f),
                word("valid", 60, 0, 70, 10, 80f)
            )),
            result(),
            imageWidth = 100,
            imageHeight = 100
        )
        assertEquals(listOf("zero", "valid"), fused.words.map { it.text })
        assertEquals(40, fused.meanConfidence)
    }

    @Test
    fun overlappingNormalizedDuplicateKeepsHigherConfidence() {
        val fused = OcrEngineResultFusion.combine(
            result(words = listOf(word("Hello", 10, 10, 50, 30, 75f))),
            result(words = listOf(word(" hello ", 11, 10, 51, 30, 96f))),
            imageWidth = 100,
            imageHeight = 100
        )
        assertEquals(1, fused.words.size)
        assertEquals("hello", fused.words.single().text)
        assertEquals(96f, fused.words.single().confidence, 0.001f)
    }

    @Test
    fun preservesSameLabelAtSeparateScreenPositions() {
        val fused = OcrEngineResultFusion.combine(
            result(words = listOf(
                word("OK", 5, 5, 25, 25),
                word("OK", 70, 5, 90, 25)
            )),
            result(),
            imageWidth = 100,
            imageHeight = 100
        )
        assertEquals(2, fused.words.size)
    }

    @Test
    fun preservesDifferentTextEvenWhenBoxesOverlap() {
        val fused = OcrEngineResultFusion.combine(
            result(words = listOf(word("OK", 10, 10, 50, 30))),
            result(words = listOf(word("Cancel", 11, 10, 51, 30))),
            imageWidth = 100,
            imageHeight = 100
        )
        assertEquals(setOf("OK", "Cancel"), fused.words.map { it.text }.toSet())
    }

    @Test
    fun outputNeverExceedsMaximumWordCount() {
        val words = (0 until 2_100).map { index ->
            word("word$index", index * 2, 0, index * 2 + 1, 10)
        }
        val fused = OcrEngineResultFusion.combine(
            result(words = words, width = 5_000, height = 20),
            result(),
            imageWidth = 5_000,
            imageHeight = 20
        )
        assertEquals(OcrResult.MAX_WORDS, fused.words.size)
    }

    @Test
    fun keepsSuccessfulEngineWhenTheOtherFails() {
        val fused = OcrEngineResultFusion.combine(
            result(failure = "tesseract unavailable"),
            result(
                text = "Continue",
                words = listOf(word("Continue", 10, 10, 50, 30)),
                confidence = 91
            ),
            imageWidth = 100,
            imageHeight = 100
        )
        assertNull(fused.failureMessage)
        assertEquals("Continue", fused.text)
        assertEquals("Continue", fused.words.single().text)
    }

    @Test
    fun combinesFailureMessagesOnlyWhenBothEnginesFail() {
        val fused = OcrEngineResultFusion.combine(
            result(failure = "tesseract failed"),
            result(failure = "mlkit failed"),
            imageWidth = 100,
            imageHeight = 100
        )
        assertEquals("tesseract failed; mlkit failed", fused.failureMessage)
        assertTrue(fused.words.isEmpty())
    }

    @Test
    fun fallsBackToEngineConfidenceWhenNoWordGeometryExists() {
        val fused = OcrEngineResultFusion.combine(
            result(text = "Arabic text", confidence = 84),
            result(text = "English text", confidence = 72),
            imageWidth = 100,
            imageHeight = 100
        )
        assertEquals(78, fused.meanConfidence)
        assertTrue(fused.words.isEmpty())
    }

    @Test
    fun zeroDimensionResultCanContributeTextButNotUnanchoredGeometry() {
        val fused = OcrEngineResultFusion.combine(
            result(
                text = "Unanchored",
                words = listOf(word("Unanchored", 10, 10, 50, 30)),
                confidence = 90,
                width = 0,
                height = 0
            ),
            result(),
            imageWidth = 100,
            imageHeight = 100
        )
        assertEquals("Unanchored", fused.text)
        assertTrue(fused.words.isEmpty())
    }

    @Test
    fun equalConfidenceDuplicateChoiceIsIndependentOfInputOrder() {
        val first = word("Same", 10, 10, 50, 30, 90f)
        val second = word(" same ", 10, 10, 45, 28, 90f)
        val forward = OcrEngineResultFusion.combine(
            result(words = listOf(first, second)),
            result(),
            imageWidth = 100,
            imageHeight = 100
        )
        val reversed = OcrEngineResultFusion.combine(
            result(words = listOf(second, first)),
            result(),
            imageWidth = 100,
            imageHeight = 100
        )
        assertEquals(forward.words, reversed.words)
        assertEquals(OcrBounds(10, 10, 45, 28), forward.words.single().bounds)
    }

    @Test
    fun clipsExtremeIntegerCoordinatesWithoutOverflow() {
        val fused = OcrEngineResultFusion.combine(
            result(words = listOf(word("wide", Int.MIN_VALUE, 0, Int.MAX_VALUE, 10))),
            result(),
            imageWidth = 100,
            imageHeight = 100
        )
        assertEquals(OcrBounds(0, 0, 100, 10), fused.words.single().bounds)
    }

    @Test
    fun rejectsInvalidTargetDimensions() {
        val fused = OcrEngineResultFusion.combine(
            result(text = "text"),
            result(),
            imageWidth = 0,
            imageHeight = 100
        )
        assertEquals("Invalid OCR image dimensions", fused.failureMessage)
        assertTrue(fused.words.isEmpty())
        assertEquals("", fused.text)
    }

    @Test
    fun ignoresEmptyEngineConfidenceInGeometryFreeFallback() {
        val fused = OcrEngineResultFusion.combine(
            result(text = "", confidence = 0),
            result(text = "recognized", confidence = 72),
            imageWidth = 100,
            imageHeight = 100
        )
        assertEquals(72, fused.meanConfidence)
    }

    @Test
    fun reportsGenericFailureWhenBothFailureMessagesAreBlank() {
        val fused = OcrEngineResultFusion.combine(
            result(failure = ""),
            result(failure = "   "),
            imageWidth = 100,
            imageHeight = 100
        )

        assertEquals("OCR recognition failed", fused.failureMessage)
    }
}
