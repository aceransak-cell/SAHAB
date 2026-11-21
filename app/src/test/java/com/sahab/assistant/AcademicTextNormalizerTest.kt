package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Test

class AcademicTextNormalizerTest {
    @Test
    fun normalizesArabicSpellingDiacriticsAndDigits() {
        assertEquals(
            "اسراع 12.5 + كتلة",
            AcademicTextNormalizer.normalize("إِسْرَاع ١٢٫٥ + كَتْلَة")
        )
    }

    @Test
    fun digitNormalizationPreservesMathOperatorsAndParentheses() {
        assertEquals(
            "(12 - 2) * 2",
            AcademicTextNormalizer.normalizeDigits("(١٢ - ٢) * ٢")
        )
    }
}
