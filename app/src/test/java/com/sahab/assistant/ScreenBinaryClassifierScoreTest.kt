package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenBinaryClassifierScoreTest {

    @Test
    fun computesBackProbabilityFromTwoClassLogits() {
        val probability = ScreenBinaryClassifierScore.backProbability(floatArrayOf(0f, 4f))
        assertTrue(probability != null && probability > 0.98f)
    }

    @Test
    fun returnsLowBackProbabilityWhenNotBackWins() {
        val probability = ScreenBinaryClassifierScore.backProbability(floatArrayOf(5f, 0f))
        assertTrue(probability != null && probability < 0.01f)
    }

    @Test
    fun rejectsMalformedOrNonFiniteLogits() {
        assertNull(ScreenBinaryClassifierScore.backProbability(floatArrayOf(1f)))
        assertNull(ScreenBinaryClassifierScore.backProbability(floatArrayOf(Float.NaN, 1f)))
        assertNull(ScreenBinaryClassifierScore.backProbability(floatArrayOf(Float.POSITIVE_INFINITY, 1f)))
    }

    @Test
    fun remainsStableForLargeLogitMagnitudes() {
        val probability = ScreenBinaryClassifierScore.backProbability(floatArrayOf(-10000f, 10000f))
        assertEquals(1f, probability ?: 0f, 0.0001f)
    }
}
