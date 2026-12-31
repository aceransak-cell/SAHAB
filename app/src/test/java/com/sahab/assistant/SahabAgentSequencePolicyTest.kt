package com.sahab.assistant

import org.junit.Assert.*
import org.junit.Test

class SahabAgentSequencePolicyTest {
    @Test fun acceptsTwoToFiveExplicitDeviceSteps() {
        val result = SahabAgentSequencePolicy.validate(
            listOf("افتح تطبيق الإعدادات", "ارجع للخلف")
        )
        assertNull(result.errorCode)
        assertEquals(2, result.requests.size)
    }

    @Test fun rejectsSequencesOutsideBoundedStepCount() {
        assertEquals(
            "DEVICE_SEQUENCE_STEP_COUNT_OUT_OF_RANGE",
            SahabAgentSequencePolicy.validate(listOf("ارجع للخلف")).errorCode
        )
        assertEquals(
            "DEVICE_SEQUENCE_STEP_COUNT_OUT_OF_RANGE",
            SahabAgentSequencePolicy.validate(List(6) { "ارجع للخلف" }).errorCode
        )
    }

    @Test fun rejectsBlankAndOversizedSteps() {
        assertEquals(
            "DEVICE_SEQUENCE_INVALID_STEP_TEXT",
            SahabAgentSequencePolicy.validate(listOf("ارجع للخلف", " ")).errorCode
        )
        assertEquals(
            "DEVICE_SEQUENCE_INVALID_STEP_TEXT",
            SahabAgentSequencePolicy.validate(listOf("ارجع للخلف", "ا".repeat(2_001))).errorCode
        )
    }

    @Test fun rejectsNonDeviceAndModelOnlyRequests() {
        assertEquals(
            "DEVICE_SEQUENCE_CONTAINS_NON_DEVICE_STEP",
            SahabAgentSequencePolicy.validate(listOf("ارجع للخلف", "ابحث عن الطقس")).errorCode
        )
        assertEquals(
            "DEVICE_SEQUENCE_CONTAINS_NON_DEVICE_STEP",
            SahabAgentSequencePolicy.validate(listOf("ارجع للخلف", "افعل الشيء المناسب")).errorCode
        )
    }

    @Test fun trimsEachStepBeforeClassification() {
        val result = SahabAgentSequencePolicy.validate(
            listOf("  ارجع للخلف  ", " افتح تطبيق الإعدادات ")
        )
        assertNull(result.errorCode)
        assertEquals(listOf("ارجع للخلف", "افتح تطبيق الإعدادات"), result.requests)
    }
}
