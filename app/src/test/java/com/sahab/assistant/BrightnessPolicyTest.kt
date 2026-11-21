package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Test

class BrightnessPolicyTest {
    @Test fun clampsVoiceBrightnessToZeroThroughThreePercent() {
        assertEquals(0, BrightnessPolicy.clampPercent(-20))
        assertEquals(0, BrightnessPolicy.clampPercent(0))
        assertEquals(1, BrightnessPolicy.clampPercent(1))
        assertEquals(3, BrightnessPolicy.clampPercent(3))
        assertEquals(3, BrightnessPolicy.clampPercent(55))
        assertEquals(3, BrightnessPolicy.clampPercent(100))
        assertEquals(3, BrightnessPolicy.clampPercent(140))
    }

    @Test fun convertsOnlyTheSupportedBrightnessRangeToAndroidValues() {
        assertEquals(1, BrightnessPolicy.toSystemValue(0))
        assertEquals(4, BrightnessPolicy.toSystemValue(1))
        assertEquals(6, BrightnessPolicy.toSystemValue(2))
        assertEquals(9, BrightnessPolicy.toSystemValue(3))
        assertEquals(0, BrightnessPolicy.fromSystemValue(1))
        assertEquals(1, BrightnessPolicy.fromSystemValue(4))
        assertEquals(2, BrightnessPolicy.fromSystemValue(6))
        assertEquals(3, BrightnessPolicy.fromSystemValue(9))
        assertEquals(3, BrightnessPolicy.fromSystemValue(255))
    }

    @Test fun everySupportedPercentageRoundTripsThroughTheAndroidRange() {
        for (percent in 0..3) {
            assertEquals(
                percent,
                BrightnessPolicy.fromSystemValue(BrightnessPolicy.toSystemValue(percent))
            )
        }
    }

    @Test fun relativeAdjustmentIsBoundedToThreePercent() {
        assertEquals(3, BrightnessPolicy.adjust(2, 5))
        assertEquals(0, BrightnessPolicy.adjust(1, -5))
        assertEquals(3, BrightnessPolicy.adjust(2, 1))
    }
}
