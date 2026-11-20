package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Test

class AppCatalogTest {
    @Test
    fun normalizesArabicDiacriticsAndLetterVariants() {
        assertEquals(AppCatalog.normalize("إِنستغرام"), AppCatalog.normalize("انستغرام"))
        assertEquals(AppCatalog.normalize("أحمد"), AppCatalog.normalize("احمد"))
    }

    @Test
    fun normalizesSeparatorsAndRepeatedSpaces() {
        assertEquals(AppCatalog.normalize("Chat   GPT"), AppCatalog.normalize("chat-gpt"))
    }

    @Test
    fun normalizesArabicPunctuationAndRegexCharacterClasses() {
        assertEquals("اهلا يا سحاب", AppCatalog.normalize("أهلاً،   يا سحاب!"))
    }
}
