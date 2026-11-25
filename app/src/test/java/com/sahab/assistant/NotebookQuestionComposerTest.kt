package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotebookQuestionComposerTest {

    @Test
    fun retrievesOnlyPassagesRelevantToArabicQuestion() {
        val result = NotebookQuestionComposer.buildEvidencePrompt(
            "دفتر تجارب",
            "كيف تعمل الطاقة الشمسية؟",
            listOf(
                NotebookPromptSource(
                    "مصدر الطاقة",
                    "تعمل الطاقة الشمسية عبر تحويل ضوء الشمس إلى كهرباء باستخدام الخلايا الكهروضوئية. " +
                        "تنتج الخلايا تياراً كهربائياً عند تعرضها للفوتونات."
                ),
                NotebookPromptSource(
                    "مصدر الطبخ",
                    "تختلف طرق إعداد الطعام بين الشوي والسلق والقلي. وتؤثر الحرارة في قوام الطعام."
                )
            )
        )

        assertNotNull(result)
        assertTrue(result!!.passages.any { it.sourceTitle == "مصدر الطاقة" })
        assertFalse(result.passages.any { it.sourceTitle == "مصدر الطبخ" })
        assertTrue(result.prompt.contains("[E1]"))
    }

    @Test
    fun arabicNormalizationMatchesAlefAndTaMarbutaVariants() {
        val result = NotebookQuestionComposer.buildEvidencePrompt(
            "الطاقة",
            "ما فائدة الخلايا الشمسية؟",
            listOf(
                NotebookPromptSource(
                    "الخلايا الشمسية",
                    "الخلايا الشمسيه تحول ضوء الشمس إلى كهرباء."
                )
            )
        )

        assertNotNull(result)
        assertTrue(result!!.passages.isNotEmpty())
    }

    @Test
    fun rejectsInventedEvidenceIdentifiers() {
        val clean = NotebookQuestionComposer.sanitizeEvidenceCitations(
            "المعلومة الأولى [E1] والمعلومة المختلقة [E99].",
            setOf("E1")
        )

        assertTrue(clean.contains("[E1]"))
        assertFalse(clean.contains("[E99]"))
    }

    @Test
    fun marksQuotesThatDoNotMatchTheSelectedEvidence() {
        val passage = NotebookEvidencePassage(
            id = "E1",
            sourceTitle = "مصدر السرعة",
            excerpt = "السرعة تساوي المسافة مقسومة على الزمن.",
            sourceIndex = 1,
            relevanceScore = 3
        )
        val result = NotebookQuestionComposer.markUnverifiedDirectQuotes(
            "النص يقول «السرعة تساوي المسافة» بينما «السرعة تساوي الزمن» غير مطابق.",
            listOf(passage)
        )

        assertTrue(result.contains("«السرعة تساوي المسافة»"))
        assertTrue(result.contains("صياغة غير حرفية"))
    }

    @Test
    fun rejectsQuestionsWithoutRetrievableEvidence() {
        val result = NotebookQuestionComposer.buildEvidencePrompt(
            "دفتر",
            "ما هي الكواكب؟",
            listOf(NotebookPromptSource("ملاحظات الطبخ", "نستخدم الدقيق والماء لصنع الخبز."))
        )

        assertNull(result)
    }

    @Test
    fun preservesEvidenceIndexToOriginalSourceMapping() {
        val result = NotebookQuestionComposer.buildEvidencePrompt(
            "دفتر",
            "ما هي البطارية؟",
            listOf(
                NotebookPromptSource("المصدر الأول", "تحتوي البطارية على أقطاب ومواد كيميائية."),
                NotebookPromptSource("المصدر الثاني", "تخزن البطارية الطاقة الكيميائية وتحولها إلى طاقة كهربائية.")
            )
        )

        assertNotNull(result)
        assertEquals(result!!.passages.size, result.passages.map { it.id }.distinct().size)
        assertTrue(result.passages.all { it.sourceIndex in 1..2 })
        assertTrue(NotebookQuestionComposer.formatEvidenceIndex(result.passages).contains("المصدر"))
    }
}
