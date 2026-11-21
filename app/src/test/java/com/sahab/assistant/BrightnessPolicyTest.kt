package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Test

class BrightnessPolicyTest {
    @Test fun clampsVoiceBrightnessToZeroThroughOneHundredPercent() {
        assertEquals(0, BrightnessPolicy.clampPercent(-20))
        assertEquals(0, BrightnessPolicy.clampPercent(0))
        assertEquals(1, BrightnessPolicy.clampPercent(1))
        assertEquals(3, BrightnessPolicy.clampPercent(3))
        assertEquals(55, BrightnessPolicy.clampPercent(55))
        assertEquals(100, BrightnessPolicy.clampPercent(100))
        assertEquals(100, BrightnessPolicy.clampPercent(140))
    }

    @Test fun convertsTheFullBrightnessPercentageRangeToAndroidValues() {
        assertEquals(1, BrightnessPolicy.toSystemValue(0))
        assertEquals(4, BrightnessPolicy.toSystemValue(1))
        assertEquals(6, BrightnessPolicy.toSystemValue(2))
        assertEquals(9, BrightnessPolicy.toSystemValue(3))
        assertEquals(128, BrightnessPolicy.toSystemValue(50))
        assertEquals(255, BrightnessPolicy.toSystemValue(100))
        assertEquals(0, BrightnessPolicy.fromSystemValue(1))
        assertEquals(1, BrightnessPolicy.fromSystemValue(4))
        assertEquals(2, BrightnessPolicy.fromSystemValue(6))
        assertEquals(3, BrightnessPolicy.fromSystemValue(9))
        assertEquals(50, BrightnessPolicy.fromSystemValue(128))
        assertEquals(100, BrightnessPolicy.fromSystemValue(255))
    }

    @Test fun everySupportedPercentageRoundTripsThroughTheAndroidRange() {
        for (percent in 0..100) {
            assertEquals(
                percent,
                BrightnessPolicy.fromSystemValue(BrightnessPolicy.toSystemValue(percent))
            )
        }
    }

    @Test fun relativeAdjustmentIsBoundedToOneHundredPercent() {
        assertEquals(100, BrightnessPolicy.adjust(99, 5))
        assertEquals(0, BrightnessPolicy.adjust(1, -5))
        assertEquals(100, BrightnessPolicy.adjust(99, 1))
        assertEquals(1, BrightnessPolicy.adjust(0, 1))
    }
}
