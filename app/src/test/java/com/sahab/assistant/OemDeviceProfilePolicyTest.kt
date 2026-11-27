package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Test

class OemDeviceProfilePolicyTest {
    @Test
    fun recognizesOnePlusFromManufacturerOrBrand() {
        assertEquals(
            OemDeviceProfile.DeviceFamily.ONEPLUS,
            OemDeviceProfile.classifyFamily("OnePlus", "CPH2653")
        )
        assertEquals(
            OemDeviceProfile.DeviceFamily.ONEPLUS,
            OemDeviceProfile.classifyFamily("unknown", "OnePlus")
        )
    }

    @Test
    fun recognizesOtherOemFamiliesWithoutTreatingThemAsOnePlus() {
        assertEquals(
            OemDeviceProfile.DeviceFamily.OPPO,
            OemDeviceProfile.classifyFamily("OPPO", "OPPO")
        )
        assertEquals(
            OemDeviceProfile.DeviceFamily.REALME,
            OemDeviceProfile.classifyFamily("realme", "realme")
        )
        assertEquals(
            OemDeviceProfile.DeviceFamily.OTHER,
            OemDeviceProfile.classifyFamily("Google", "Pixel")
        )
    }
}
