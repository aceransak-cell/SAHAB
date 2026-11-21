package com.sahab.assistant

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleReadingCommandParserTest {

    @Test
    fun recognizesArabicReadAndSummarizeVariants() {
        listOf(
            "افتح الموقع واقرأه",
            "افتح الموقع واقرأ المقال",
            "اقرأ المقالة",
            "اقرأ هذا المقال",
            "اقرأ الصفحة ولخصها",
            "اقرأ هذا ولخصه",
            "اقرأ المقال ولخصه",
            "لخص الموضوع",
            "لخص لي الموضوع",
            "لخص المقال",
            "لخص الصفحة",
            "اعطني ملخص المقال",
            "اقرأ المقال حتى النهاية ثم لخصه"
        ).forEach { phrase ->
            assertTrue("phrase: $phrase", ArticleReadingCommandParser.isReadAndSummarizeRequest(phrase))
        }
    }

    @Test
    fun recognizesEnglishReadAndSummarizeVariants() {
        listOf(
            "read this article",
            "read the full article",
            "read this page",
            "summarize this page",
            "summarize the article",
            "summarize this topic"
        ).forEach { phrase ->
            assertTrue("phrase: $phrase", ArticleReadingCommandParser.isReadAndSummarizeRequest(phrase))
        }
    }

    @Test
    fun doesNotCaptureUnrelatedConversation() {
        listOf(
            "ما موضوع هذا المقال؟",
            "لخص لي درسي غداً",
            "افتح الإعدادات",
            "اقرأ الرسالة",
            "أريد قراءة كتاب"
        ).forEach { phrase ->
            assertFalse("phrase: $phrase", ArticleReadingCommandParser.isReadAndSummarizeRequest(phrase))
        }
    }
}
