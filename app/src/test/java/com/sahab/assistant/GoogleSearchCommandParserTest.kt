package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class GoogleSearchCommandParserTest {
    @Test
    fun parsesArabicGoogleSearchBeforeAndAfterTheQuery() {
        assertEquals(
            SahabCommand.SearchWeb(ArabicCommandVocabulary.normalize("الذكاء الاصطناعي في أندرويد")),
            VoiceCommandParser.parse("ابحث في قوقل عن الذكاء الاصطناعي في أندرويد")
        )
        assertEquals(
            SahabCommand.SearchWeb(ArabicCommandVocabulary.normalize("أفضل محركات OCR العربية")),
            VoiceCommandParser.parse("ابحث عن أفضل محركات OCR العربية في جوجل")
        )
    }

    @Test
    fun parsesEnglishGoogleSearch() {
        assertEquals(
            SahabCommand.SearchWeb(ArabicCommandVocabulary.normalize("Android accessibility APIs")),
            VoiceCommandParser.parse("Google search Android accessibility APIs")
        )
    }

    @Test
    fun centralBrainRoutesGoogleSearchToGroundedSearchWithoutOpeningBrowser() {
        val result = SahabBrain.interpret("ابحث في قوقل عن واجهات Android Accessibility")
        assertEquals(SahabCommand.SearchWeb(ArabicCommandVocabulary.normalize("واجهات Android Accessibility")), result.command)
        assertEquals(SahabIntentDomain.WEB_SEARCH, result.domain)
        assertEquals(null, result.taskPlan)
    }


    @Test
    fun genericSearchDefaultsToGroundedGoogleWithoutOpeningBrowser() {
        assertEquals(
            SahabCommand.SearchWeb(ArabicCommandVocabulary.normalize("آخر أخبار Android 16")),
            VoiceCommandParser.parse("ابحث عن آخر أخبار Android 16")
        )
        val analysis = SahabBrain.interpret("ابحث عن مطاعم جيدة في تالين")
        assertEquals(SahabCommand.SearchWeb(ArabicCommandVocabulary.normalize("مطاعم جيدة في تالين")), analysis.command)
        assertEquals(null, analysis.taskPlan)
    }


    @Test
    fun recognizesArabicInternetSearchWording() {
        assertEquals(
            SahabCommand.SearchWeb(ArabicCommandVocabulary.normalize("أحدث أخبار التقنية")),
            VoiceCommandParser.parse("ابحث لي في الإنترنت عن أحدث أخبار التقنية")
        )
    }

    @Test
    fun explicitInAppSearchRemainsAnAppTask() {
        val analysis = SahabBrain.interpret("ابحث عن رسالة في واتساب")
        assertEquals(SahabCommand.Unknown, analysis.command)
        assertNotNull(analysis.taskPlan)
    }

    @Test
    fun doesNotStealInAppSearchCommands() {
        assertEquals(
            SahabCommand.Unknown,
            VoiceCommandParser.parse("ابحث عن رسالة في واتساب")
        )
        assertEquals(
            SahabCommand.Unknown,
            VoiceCommandParser.parse("ابحث عن رسالة في تطبيق واتساب")
        )
    }
}
