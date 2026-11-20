package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Test

class ScreenTextFusionTest {
    @Test
    fun keepsAccessibilityOrderAndAddsOnlyNewOcrLines() {
        val merged = ScreenTextFusion.merge(
            "العنوان الرئيسي\nافتح الإعدادات",
            "العنوان الرئيسي\nافتح الاعدادات\nنص ظهر داخل الصورة فقط"
        )
        assertEquals(
            "العنوان الرئيسي\nافتح الإعدادات\nنص ظهر داخل الصورة فقط",
            merged
        )
    }

    @Test
    fun preservesDistinctShortNumericLines() {
        assertEquals(
            "1\n2\n3",
            ScreenTextFusion.merge("1\n2", "2\n3")
        )
    }

    @Test
    fun removesRepeatedLinesWithinEachSource() {
        assertEquals(
            "مرحبا\nكيف حالك",
            ScreenTextFusion.merge("مرحبا\nمرحبا", "كيف حالك\nكيف حالك")
        )
    }

    @Test
    fun respectsOutputLineLimit() {
        assertEquals(
            "one\ntwo",
            ScreenTextFusion.merge("one\ntwo\nthree", "four", maxLines = 2)
        )
    }
}
