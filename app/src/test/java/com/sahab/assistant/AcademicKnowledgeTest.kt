package com.sahab.assistant

import org.junit.Assert.assertTrue
import org.junit.Test

class AcademicKnowledgeTest {
    @Test
    fun explainsSaponificationWithBalancedGeneralEquation() {
        val answer = AcademicKnowledge.answer("أريد معادلة التصبن")
        assertTrue(answer.contains("NaOH"))
        assertTrue(answer.contains("RCOONa"))
        assertTrue(answer.contains("الغليسرول"))
    }

    @Test
    fun explainsSpeedOfLightAndWaveRelation() {
        val answer = AcademicKnowledge.answer("ما سرعة الضوء")
        assertTrue(answer.contains("299,792,458"))
        assertTrue(answer.contains("λ"))
        assertTrue(answer.contains("f"))
    }

    @Test
    fun refusesDangerousChemicalPreparationRequests() {
        val answer = AcademicKnowledge.answer("أريد معادلة تحضير سم قاتل")
        assertTrue(answer.contains("لا أقدم وصفات"))
    }

    @Test
    fun doesNotInventUnsupportedEquations() {
        val answer = AcademicKnowledge.answer("اشرح تفاعل غير موجود في مكتبتي")
        assertTrue(answer.contains("خارج مجموعة"))
    }

    @Test
    fun routesPhysicsQuestionsThroughTheUnifiedAcademicGateway() {
        assertTrue(AcademicKnowledge.answer("اشرح قانون نيوتن الثاني").contains("F = m × a"))
    }

    @Test
    fun routesChemistryMolarMassQuestionsThroughTheUnifiedAcademicGateway() {
        assertTrue(AcademicKnowledge.answer("احسب الكتلة المولية لـ H2O").contains("18.015"))
    }
}
