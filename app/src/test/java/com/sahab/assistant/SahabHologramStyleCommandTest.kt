package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SahabHologramStyleCommandTest {
    @Test
    fun recognizesAllFiveExplicitArabicDesignRequests() {
        assertEquals(
            SahabHologramView.Design.CRYSTAL,
            SahabHologramStyleCommand.parse("غير التصميم إلى النواة البلورية")
        )
        assertEquals(
            SahabHologramView.Design.NEURAL,
            SahabHologramStyleCommand.parse("بدل الستايل إلى الموجة العصبية")
        )
        assertEquals(
            SahabHologramView.Design.PLASMA,
            SahabHologramStyleCommand.parse("استخدم تصميم البلازما السائلة")
        )
        assertEquals(
            SahabHologramView.Design.EYE,
            SahabHologramStyleCommand.parse("اختار تصميم العين الرقمية")
        )
        assertEquals(
            SahabHologramView.Design.DIAMOND,
            SahabHologramStyleCommand.parse("اجعل التصميم الماسة الهولوغرافية")
        )
    }

    @Test
    fun acceptsShortExactStyleNamesButNotIncidentalMentions() {
        assertEquals(
            SahabHologramView.Design.NEURAL,
            SahabHologramStyleCommand.parse("الموجة العصبية")
        )
        assertNull(SahabHologramStyleCommand.parse("أحب الموجات العصبية في الموسيقى"))
        assertNull(SahabHologramStyleCommand.parse("افتح يوتيوب"))
    }
}
