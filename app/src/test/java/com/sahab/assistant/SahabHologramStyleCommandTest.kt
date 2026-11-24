package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SahabHologramStyleCommandTest {
    @Test fun recognizesFiveArabicPremiumDesigns() {
        assertEquals(SahabHologramView.Design.NEBULA,SahabHologramStyleCommand.parse("غير التصميم إلى زهرة السديم"))
        assertEquals(SahabHologramView.Design.QUANTUM,SahabHologramStyleCommand.parse("بدل الستايل إلى الشبكة الكمية"))
        assertEquals(SahabHologramView.Design.SILK,SahabHologramStyleCommand.parse("استخدم تصميم الدوامة الحريرية"))
        assertEquals(SahabHologramView.Design.OBSIDIAN,SahabHologramStyleCommand.parse("اختار تصميم صدى السبج"))
        assertEquals(SahabHologramView.Design.AURORA,SahabHologramStyleCommand.parse("اجعل التصميم منشور الشفق"))
    }
    @Test fun recognizesEnglishAliases() {
        assertEquals(SahabHologramView.Design.NEBULA,SahabHologramStyleCommand.parse("change design to Nebula Bloom"))
        assertEquals(SahabHologramView.Design.QUANTUM,SahabHologramStyleCommand.parse("use Quantum Lattice"))
        assertEquals(SahabHologramView.Design.AURORA,SahabHologramStyleCommand.parse("Aurora Prism"))
    }
    @Test fun cyclesOnlyOnExplicitRequests() {
        assertEquals(1,SahabHologramStyleCommand.direction("التصميم التالي"))
        assertEquals(1,SahabHologramStyleCommand.direction("غير الستايل"))
        assertEquals(1,SahabHologramStyleCommand.direction("غير الواجهة"))
        assertEquals(1,SahabHologramStyleCommand.direction("غير التصميم"))
        assertEquals(-1,SahabHologramStyleCommand.direction("التصميم السابق"))
        assertEquals(-1,SahabHologramStyleCommand.direction("الستايل السابق"))
        assertNull(SahabHologramStyleCommand.direction("غير الستايل إلى الشبكة الكمية"))
        assertNull(SahabHologramStyleCommand.direction("افتح يوتيوب"))
    }
    @Test fun ignoresIncidentalMentions() {
        assertNull(SahabHologramStyleCommand.parse("أحب الزهور الكونية في الموسيقى"))
        assertNull(SahabHologramStyleCommand.parse("افتح يوتيوب"))
    }
}
