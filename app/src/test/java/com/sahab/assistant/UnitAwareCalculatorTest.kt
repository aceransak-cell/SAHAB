package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UnitAwareCalculatorTest {
    @Test fun convertsMetricLengthAndArabicDigits() {
        assertEquals("5 كم = 5000 م.", UnitAwareCalculator.answer("حوّل ٥ كم إلى متر"))
    }

    @Test fun convertsTemperature() {
        assertEquals("0 °م = 32 °ف.", UnitAwareCalculator.answer("حول 0 مئوية الى فهرنهايت"))
    }

    @Test fun convertsSpeed() {
        assertEquals("36 كم/س = 10 م/ث.", UnitAwareCalculator.answer("حول 36 كم في الساعة الى متر في الثانية"))
    }

    @Test fun refusesCrossDimensionConversion() {
        val answer = UnitAwareCalculator.answer("حول 5 كغ الى متر")
        assertTrue(answer?.contains("بُعدين مختلفين") == true)
    }

    @Test fun acceptsTargetUnitWithArabicBiPrefix() {
        assertEquals("5 كم = 5000 م.", UnitAwareCalculator.answer("حول لي 5 كم بالمتر"))
    }

    @Test fun rejectsTemperatureBelowAbsoluteZero() {
        assertTrue(UnitAwareCalculator.answer("حول -300 مئوية الى كلفن")?.contains("الصفر المطلق") == true)
    }

    @Test fun ignoresUnrecognizedQuestions() {
        assertEquals(null, UnitAwareCalculator.answer("ما قانون نيوتن الثاني"))
    }
}
