package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Test

class VoicePersonaPolicyTest {
    @Test
    fun usesMeasuredTechnicalStyleForAcademicTopics() {
        assertEquals(VoiceStyle(0.96f, 0.98f), VoicePersonaPolicy.styleFor("معادلة سرعة الضوء"))
    }

    @Test
    fun usesDramaticStyleForWarnings() {
        assertEquals(VoiceStyle(0.88f, 0.92f), VoicePersonaPolicy.styleFor("تحذير: البطارية منخفضة جداً"))
    }

    @Test
    fun defaultsToBalancedStyle() {
        assertEquals(VoiceStyle(1.0f, 1.0f), VoicePersonaPolicy.styleFor("الوقت الحالي"))
    }
}
