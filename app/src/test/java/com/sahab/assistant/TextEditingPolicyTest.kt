package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TextEditingPolicyTest {
    @Test
    fun deletesPreviousArabicWordAndItsTrailingWhitespace() {
        assertEquals("مرحبا ", TextEditingPolicy.deletePreviousWord("مرحبا بالعالم  ", 15))
        assertEquals("hello ", TextEditingPolicy.deletePreviousWord("hello world", 11))
    }

    @Test
    fun handlesSupplementaryCharactersBeforeCursor() {
        assertEquals("hello 😀", TextEditingPolicy.deletePreviousWord("hello 😀world", 13))
    }

    @Test
    fun deletesOnlyAValidSelectedRange() {
        assertEquals("ad", TextEditingPolicy.deleteSelection("abcd", 1, 3))
        assertEquals("ad", TextEditingPolicy.deleteSelection("abcd", 3, 1))
        assertNull(TextEditingPolicy.deleteSelection("abcd", -1, 2))
    }

    @Test
    fun insertsAtSelectionOrCursor() {
        assertEquals("ab\nef", TextEditingPolicy.insertAtSelection("abcdef", "\n", 2, 4))
        assertEquals("ab\nef", TextEditingPolicy.insertAtSelection("abcdef", "\n", 4, 2))
        assertNull(TextEditingPolicy.insertAtSelection("abcdef", "\n", -1, -1))
        assertNull(TextEditingPolicy.insertAtSelection("abcdef", "\n", 2, 99))
    }

    @Test
    fun dictationInsertionUsesTheActiveCaretAndReplacesOnlySelectedText() {
        assertEquals("hello brave world", TextEditingPolicy.insertAtSelection("hello world", "brave ", 6, 6))
        assertEquals("hello brave world", TextEditingPolicy.insertAtSelection("hello world", "brave ", 6, 11))
        assertEquals("hello brave world", TextEditingPolicy.insertAtSelection("hello world", "brave ", 11, 6))
    }

    @Test
    fun resolvesOnlyUniqueOrderedSelectionAnchors() {
        assertEquals(1 to 5, TextEditingPolicy.resolveUniqueRange("a bc d", "a", "d"))
        assertNull(TextEditingPolicy.resolveUniqueRange("a x a y d", "a", "d"))
        assertNull(TextEditingPolicy.resolveUniqueRange("a x d y d", "a", "d"))
        assertNull(TextEditingPolicy.resolveUniqueRange("d x a", "a", "d"))
        assertNull(TextEditingPolicy.resolveUniqueRange("abcdef", "", "d"))
    }

    @Test
    fun replacesOnlyAnUnambiguousOccurrence() {
        assertEquals("hello SAHAB", TextEditingPolicy.replaceUnique("hello world", "world", "SAHAB"))
        assertNull(TextEditingPolicy.replaceUnique("one two one", "one", "three"))
        assertNull(TextEditingPolicy.replaceUnique("hello", "missing", "new"))
    }
}

class TextEditHistoryTest {
    @Test
    fun undoRequiresSameFieldAndExactExpectedCurrentText() {
        TextEditHistory.clear()
        TextEditHistory.record("app", "field", "before", "after", 1_000L)
        assertEquals("before", TextEditHistory.undoValue("app", "field", "after", 2_000L))
        assertNull(TextEditHistory.undoValue("app", "other", "after", 2_000L))
        assertNull(TextEditHistory.undoValue("app", "field", "manually changed", 2_000L))
        TextEditHistory.clear()
    }

    @Test
    fun undoExpiresAndRejectsClockRollback() {
        TextEditHistory.clear()
        TextEditHistory.record("app", "field", "before", "after", 1_000L)
        assertEquals("before", TextEditHistory.undoValue("app", "field", "after", 61_000L))
        assertNull(TextEditHistory.undoValue("app", "field", "after", 61_001L))
        TextEditHistory.record("app", "field", "before", "after", 1_000L)
        assertNull(TextEditHistory.undoValue("app", "field", "after", 999L))
        TextEditHistory.clear()
    }

    @Test
    fun appendAddsNaturalSpacingWithoutTruncatingExistingText() {
        assertEquals("hello world", TextEditingPolicy.append("hello", "world"))
        assertEquals("hello\nworld", TextEditingPolicy.append("hello\n", "world"))
        assertEquals("hello\\n world", TextEditingPolicy.append("hello\\n", "world"))
        assertNull(TextEditingPolicy.append("12345", "67890", maxLength = 8))
    }
}


class TextEditHistorySelectionPolicyTest {
    @Test
    fun restoresOnlyValidOriginalSelectionRanges() {
        assertEquals(true, TextEditHistoryPolicy.isSelectionRestorable("abcdef", 2, 4))
        assertEquals(true, TextEditHistoryPolicy.isSelectionRestorable("abcdef", 3, 3))
        assertEquals(false, TextEditHistoryPolicy.isSelectionRestorable("abcdef", -1, -1))
        assertEquals(true, TextEditHistoryPolicy.isSelectionRestorable("abcdef", 4, 2))
        assertEquals(false, TextEditHistoryPolicy.isSelectionRestorable("abcdef", 2, 7))
    }
}
