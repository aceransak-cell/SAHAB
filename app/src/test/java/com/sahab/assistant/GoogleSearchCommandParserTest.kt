package com.sahab.assistant

import org.junit.Assert.assertEquals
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
            SahabCommand.SearchWeb("Android accessibility APIs"),
            VoiceCommandParser.parse("Google search Android accessibility APIs")
        )
    }

    @Test
    fun doesNotStealInAppSearchCommands() {
        assertEquals(
            SahabCommand.Unknown,
            VoiceCommandParser.parse("ابحث عن رسالة في واتساب")
        )
    }
}
