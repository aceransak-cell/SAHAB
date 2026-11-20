package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScreenTargetMatcherTest {
    @Test
    fun exactLabelWinsOverBroaderPartialMatch() {
        val result = ScreenTargetMatcher.resolve(
            "الإعدادات",
            listOf(
                ScreenTargetMatcher.Candidate("إعدادات الحساب", "a"),
                ScreenTargetMatcher.Candidate("الإعدادات", "b")
            )
        )
        assertEquals(1, result?.index)
        assertEquals(100, result?.score)
    }

    @Test
    fun refusesTwoEquallyPlausibleVisibleTargets() {
        assertNull(ScreenTargetMatcher.resolve(
            "فتح",
            listOf(
                ScreenTargetMatcher.Candidate("فتح المحادثة", "bounds-a"),
                ScreenTargetMatcher.Candidate("فتح الإعدادات", "bounds-b")
            )
        ))
    }

    @Test
    fun collapsesDescendantsFromTheSameClickableContainer() {
        val result = ScreenTargetMatcher.resolve(
            "قناة التقنية",
            listOf(
                ScreenTargetMatcher.Candidate("قناة التقنية", "same-bounds"),
                ScreenTargetMatcher.Candidate("القناة التقنية · آخر فيديو", "same-bounds")
            )
        )
        assertEquals(0, result?.index)
    }

    @Test
    fun ignoresHiddenDisabledAndWeakCandidates() {
        assertNull(ScreenTargetMatcher.resolve(
            "الإعدادات",
            listOf(
                ScreenTargetMatcher.Candidate("الإعدادات", "hidden", visible = false),
                ScreenTargetMatcher.Candidate("الإعدادات", "disabled", enabled = false),
                ScreenTargetMatcher.Candidate("عام", "weak")
            )
        ))
    }

    @Test
    fun supportsArabicDiacriticAndAlefVariants() {
        val result = ScreenTargetMatcher.resolve(
            "الاعدادات",
            listOf(ScreenTargetMatcher.Candidate("الإِعْدَادَات", "settings"))
        )
        assertEquals(0, result?.index)
    }
}
