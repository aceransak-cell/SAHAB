package com.sahab.assistant

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotebookQuestionComposerTest {
    @Test
    fun promptContainsOnlyTheSourcesPassedAsSelected() {
        val prompt = NotebookQuestionComposer.buildPrompt(
            "دفتر الفيزياء",
            "ما قانون السرعة؟",
            listOf(NotebookPromptSource("المصدر المحدد", "السرعة تساوي المسافة مقسومة على الزمن."))
        )

        assertTrue(prompt.orEmpty().contains("المصدر المحدد"))
        assertTrue(prompt.orEmpty().contains("السرعة تساوي المسافة"))
        assertFalse(prompt.orEmpty().contains("مصدر غير محدد"))
        assertTrue(prompt.orEmpty().contains("لا تستخدم معلومات من ذاكرتك أو الإنترنت"))
    }

    @Test
    fun refusesEmptyOversizedOrExcessiveSourceSetsInsteadOfTruncating() {
        assertNull(NotebookQuestionComposer.buildPrompt("دفتر", "سؤال", emptyList()))
        assertNull(NotebookQuestionComposer.buildPrompt("دفتر", " ", listOf(
            NotebookPromptSource("مصدر", "نص")
        )))
        assertNull(NotebookQuestionComposer.buildPrompt("دفتر", "سؤال", listOf(
            NotebookPromptSource("مصدر", "نص".repeat(12_100))
        )))
        assertNull(NotebookQuestionComposer.buildPrompt("دفتر", "سؤال", (1..21).map {
            NotebookPromptSource("مصدر $it", "نص")
        }))
    }

    @Test
    fun removesCitationIndicesThatDoNotExist() {
        assertEqualsText(
            "الإجابة [1] صحيحة، أما [4] فلا يوجد.",
            NotebookQuestionComposer.sanitizeCitationMarkers(
                "الإجابة [1] صحيحة، أما [9] فلا يوجد.",
                1
            )
        )
    }

    private fun assertEqualsText(expected: String, actual: String) {
        org.junit.Assert.assertEquals(expected, actual)
    }
}
