package com.sahab.assistant

/**
 * Converts between the Android 0..255 screen-brightness setting and a
 * user-facing percentage. The percentage range is intentionally 1..100;
 * it must never be confused with the separate media-volume speech threshold.
 */
object BrightnessPolicy {
    const val MIN_PERCENT = 1
    const val MAX_PERCENT = 100

    fun clampPercent(percent: Int): Int =
        percent.coerceIn(MIN_PERCENT, MAX_PERCENT)

    fun fromSystemValue(value: Int): Int {
        val safe = value.coerceIn(1, 255)
        return ((safe * 100 + 127) / 255).coerceIn(MIN_PERCENT, MAX_PERCENT)
    }

    fun toSystemValue(percent: Int): Int =
        (clampPercent(percent) * 255 / 100).coerceIn(1, 255)

    fun adjust(currentPercent: Int, delta: Int): Int =
        clampPercent(clampPercent(currentPercent) + delta)
}
