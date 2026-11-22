package com.sahab.assistant

import kotlin.math.exp
import kotlin.math.max

/** Stable softmax helper for the two-class NAV_001 model output. */
internal object ScreenBinaryClassifierScore {
    fun backProbability(logits: FloatArray): Float? {
        if (logits.size != 2 || logits.any { !it.isFinite() }) return null
        val maximum = max(logits[0], logits[1])
        val notBack = exp((logits[0] - maximum).coerceAtLeast(-80f))
        val back = exp((logits[1] - maximum).coerceAtLeast(-80f))
        val total = notBack + back
        if (!total.isFinite() || total <= 0f) return null
        return (back / total).coerceIn(0f, 1f)
    }
}
