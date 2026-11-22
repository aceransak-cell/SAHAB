package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AcademicMathEngineTest {
    @Test
    fun evaluatesArithmeticWithOperatorPrecedence() {
        assertEquals("الناتج الحسابي هو 14.", AcademicMathEngine.answer("احسب 2 + 3 * 4"))
    }

    @Test
    fun supportsArabicIndicDigitsAndParentheses() {
        assertEquals("الناتج الحسابي هو 20.", AcademicMathEngine.answer("احسب (١٢ - ٢) * ٢"))
    }

    @Test
    fun calculatesPercentOfAmount() {
        assertEquals("الناتج هو 100.", AcademicMathEngine.answer("احسب 20% من 500"))
    }

    @Test
    fun rejectsDivisionByZeroAndUnrequestedText() {
        assertNull(AcademicMathEngine.answer("احسب 5 / 0"))
        assertNull(AcademicMathEngine.answer("الطقس اليوم"))
    }

    @Test
    fun solvesSingleVariableLinearEquations() {
        assertEquals("حل المعادلة: س = 4.", AcademicMathEngine.answer("حل المعادلة 2x + 3 = 11"))
    }

    @Test
    fun calculatesSquareRootsAndRejectsNegativeRealRoots() {
        assertEquals("الجذر التربيعي هو 5.", AcademicMathEngine.answer("احسب الجذر التربيعي لـ 25"))
        assertEquals("لا يوجد جذر تربيعي حقيقي لعدد سالب.", AcademicMathEngine.answer("جذر -9"))
    }

    @Test
    fun evaluatesSpokenArabicNumbersAndTens() {
        assertEquals("الناتج الحسابي هو 12.", AcademicMathEngine.answer("احسب خمسة زائد سبعة"))
        assertEquals("الناتج الحسابي هو 125.", AcademicMathEngine.answer("احسب مئة وخمسة زائد عشرين"))
        assertEquals("الناتج الحسابي هو 21.", AcademicMathEngine.answer("احسب واحد وعشرين"))
    }

    @Test
    fun teachesTheArabicAlphabetFromAcademicKnowledge() {
        val answer = AcademicKnowledge.answer("علمني الحروف العربية")
        assertTrue(answer.contains("28 حرفاً"))
        assertTrue(answer.contains("ا، ب، ت، ث"))
        assertTrue(answer.contains("ي"))
    }

}
