package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenOnnxUiDetectorTest {

    @Test
    fun decodesChannelFirstYoloV8Output() {
        val values = floatArrayOf(
            480f, 100f,
            480f, 100f,
            200f, 20f,
            100f, 20f,
            0.8f, 0.1f,
            0.2f, 0.9f
        )

        val result = ScreenOnnxUiDetector.decodeYoloV8(
            values = values,
            shape = longArrayOf(1, 6, 2),
            classCount = 2
        )

        assertEquals(2, result.size)
        assertEquals(0, result[0].classIndex)
        assertEquals(1, result[1].classIndex)
        assertEquals(380, result[0].bounds.left)
        assertEquals(430, result[0].bounds.top)
        assertEquals(580, result[0].bounds.right)
        assertEquals(530, result[0].bounds.bottom)
    }

    @Test
    fun decodesCandidateFirstYoloV8Output() {
        val values = floatArrayOf(
            480f, 480f, 200f, 100f, 0.8f, 0.2f,
            100f, 100f, 20f, 20f, 0.1f, 0.9f
        )

        val result = ScreenOnnxUiDetector.decodeYoloV8(
            values = values,
            shape = longArrayOf(1, 2, 6),
            classCount = 2
        )

        assertEquals(2, result.size)
        assertEquals(0, result[0].classIndex)
        assertEquals(1, result[1].classIndex)
    }

    @Test
    fun rejectsNonFiniteOrInvalidCandidates() {
        val values = floatArrayOf(
            Float.NaN, 480f,
            480f, 100f,
            200f, 20f,
            100f, 20f,
            0.8f, 0.1f,
            0.2f, 0.9f
        )

        val result = ScreenOnnxUiDetector.decodeYoloV8(
            values = values,
            shape = longArrayOf(1, 6, 2),
            classCount = 2
        )

        assertEquals(1, result.size)
        assertTrue(result.single().bounds.isValid)
    }
}
