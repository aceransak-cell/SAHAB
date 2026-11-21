package com.sahab.assistant

/**
 * Converts between Android's 1..255 screen-brightness setting and a
 * user-facing percentage. Both endpoints are preserved: 1% maps to 1 and
 * 100% maps to 255. This is separate from the media-volume speech threshold.
 */
object BrightnessPolicy {
    const val MIN_PERCENT = 0
    const val MAX_PERCENT = 3

    fun clampPercent(percent: Int): Int =
        percent.coerceIn(MIN_PERCENT, MAX_PERCENT)

    fun fromSystemValue(value: Int): Int {
        val safe = value.coerceIn(1, 255)
        return (1 + ((safe - 1) * 99 + 127) / 254)
            .coerceIn(MIN_PERCENT, MAX_PERCENT)
    }

    fun toSystemValue(percent: Int): Int {
        val safe = clampPercent(percent)
        // Android's public screen-brightness setting has a minimum of 1/255;
        // a requested 0% therefore maps to the device's lowest supported value.
        if (safe == 0) return 1
        return (1 + ((safe - 1) * 254 + 49) / 99).coerceIn(1, 255)
    }

    fun adjust(currentPercent: Int, delta: Int): Int =
        clampPercent(clampPercent(currentPercent) + delta)
}
