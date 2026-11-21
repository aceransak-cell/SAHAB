package com.sahab.assistant

import org.junit.Assert.assertTrue
import org.junit.Test

class ChemistryKnowledgeEngineTest {
    @Test fun calculatesWaterMolarMass() {
        val answer = ChemistryKnowledgeEngine.answer("احسب الكتلة المولية لـ H2O").orEmpty()
        assertTrue(answer.contains("18.015"))
        assertTrue(answer.contains("غ/مول"))
    }

    @Test fun supportsParenthesizedChemicalFormulae() {
        val answer = ChemistryKnowledgeEngine.answer("الكتلة المولية Ca(OH)2").orEmpty()
        assertTrue(answer.contains("74.092"))
    }

    @Test fun explainsMoleAndAvogadroConstant() {
        assertTrue(ChemistryKnowledgeEngine.answer("ما هو المول").orEmpty().contains("6.02214076"))
    }

    @Test fun rejectsUnknownElementsInsteadOfGuessing() {
        assertTrue(ChemistryKnowledgeEngine.answer("احسب الكتلة المولية لـ Xx2").orEmpty().contains("لم أتمكن"))
    }
}
