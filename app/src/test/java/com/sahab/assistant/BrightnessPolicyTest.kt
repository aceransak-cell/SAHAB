package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Test

class BrightnessPolicyTest {
    @Test fun acceptsFullPercentageRange() {
        assertEquals(1, BrightnessPolicy.clampPercent(-20))
        assertEquals(1, BrightnessPolicy.clampPercent(1))
        assertEquals(55, BrightnessPolicy.clampPercent(55))
        assertEquals(100, BrightnessPolicy.clampPercent(100))
        assertEquals(100, BrightnessPolicy.clampPercent(140))
    }

    @Test fun convertsSystemBrightnessAcrossFullRange() {
        assertEquals(1, BrightnessPolicy.toSystemValue(1))
        assertEquals(127, BrightnessPolicy.toSystemValue(50))
        assertEquals(255, BrightnessPolicy.toSystemValue(100))
        assertEquals(1, BrightnessPolicy.fromSystemValue(1))
        assertEquals(50, BrightnessPolicy.fromSystemValue(127))
        assertEquals(100, BrightnessPolicy.fromSystemValue(255))
    }

    @Test fun everyPercentageRoundTripsThroughTheAndroidRange() {
        for (percent in 1..100) {
            assertEquals(percent, BrightnessPolicy.fromSystemValue(BrightnessPolicy.toSystemValue(percent)))
        }
    }

    @Test fun relativeAdjustmentIsBoundedToOneHundredPercent() {
        assertEquals(100, BrightnessPolicy.adjust(99, 5))
        assertEquals(1, BrightnessPolicy.adjust(2, -5))
        assertEquals(61, BrightnessPolicy.adjust(60, 1))
    }
}
