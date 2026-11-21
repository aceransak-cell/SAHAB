package com.sahab.assistant

/**
 * Converts voice-controlled screen brightness across the full 0–100 percent range.
 * Android itself cannot set the public brightness value below 1/255, so 0%
 * maps to the device's lowest supported brightness.
 */
object BrightnessPolicy {
    const val MIN_PERCENT = 0
    const val MAX_PERCENT = 100

    fun clampPercent(percent: Int): Int =
        percent.coerceIn(MIN_PERCENT, MAX_PERCENT)

    fun fromSystemValue(value: Int): Int {
        val safe = value.coerceIn(1, 255)
        return (((safe - 1) * 100 + 127) / 254)
            .coerceIn(MIN_PERCENT, MAX_PERCENT)
    }

    fun toSystemValue(percent: Int): Int {
        val safe = clampPercent(percent)
        // Android's public screen-brightness setting has a minimum of 1/255;
        // a requested 0% therefore maps to the device's lowest supported value.
        if (safe == 0) return 1
        return (1 + (safe * 254 + 50) / 100).coerceIn(1, 255)
    }

    fun adjust(currentPercent: Int, delta: Int): Int =
        clampPercent(clampPercent(currentPercent) + delta)
}
