package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SahabIntentInterpreterTest {
    @Test
    fun classifiesChatQuestionAsCompoundChatIntent() {
        val result = SahabIntentInterpreter.interpret("افتح شات جي بي تي واسأله عن الرياضيات")
        assertEquals(SahabIntentDomain.CHAT_ASSISTANT, result.domain)
        assertEquals(3, result.taskPlan?.actions?.size)
        assertTrue(result.isActionable)
    }

    @Test
    fun routesReferenceScrollCommandsThroughTheSameIntentPathUsedByVoiceService() {
        val up = SahabIntentInterpreter.interpret("اطلع شوي")
        assertEquals(SahabIntentDomain.NAVIGATION, up.domain)
        assertEquals(
            SahabCommand.Scroll(SahabCommand.Direction.UP, 1, 0.25f),
            up.command
        )

        val down = SahabIntentInterpreter.interpret("انزل شوي")
        assertEquals(SahabIntentDomain.NAVIGATION, down.domain)
        assertEquals(
            SahabCommand.Scroll(SahabCommand.Direction.DOWN, 1, 0.25f),
            down.command
        )

        assertEquals(
            SahabCommand.Navigate(SahabCommand.Navigation.BACK),
            SahabIntentInterpreter.interpret("ارجع").command
        )
    }

    @Test
    fun classifiesNaturalScreenReferenceWithoutInventingTarget() {
        val result = SahabIntentInterpreter.interpret("اضغط على هذا")
        assertEquals(SahabIntentDomain.SCREEN_REFERENCE, result.domain)
        assertEquals(SahabCommand.TapReference, result.command)
        assertEquals(null, result.taskPlan)
        assertFalse(result.requiresClarification)
    }

    @Test
    fun incompleteLaunchIsFlaggedForClarification() {
        val result = SahabIntentInterpreter.interpret("افتح")
        assertTrue(result.requiresClarification)
        assertFalse(result.isActionable)
    }

    @Test
    fun keepsOriginalTranscriptSeparateFromNormalizedText() {
        val raw = "اكتب السَّلَامُ، كيف حالك؟"
        val result = SahabIntentInterpreter.interpret(raw)
        assertEquals(raw, result.originalTranscript)
        assertEquals("اكتب السلام كيف حالك", result.normalizedTranscript)
        assertEquals(
            SahabCommand.TypeText("السَّلَامُ، كيف حالك؟"),
            result.command
        )
    }

    @Test
    fun contextExpiresAndDoesNotCrossApps() {
        val analysis = SahabIntentInterpreter.interpret("اقرأ النتائج")
        DialogueContextMemory.clear()
        DialogueContextMemory.record(analysis, "app.one", "screen-a", 1_000L)
        assertEquals("app.one", DialogueContextMemory.current("app.one", 2_000L)?.packageName)
        assertEquals(null, DialogueContextMemory.current("app.two", 2_000L))
        DialogueContextMemory.record(analysis, "app.one", "screen-a", 1_000L)
        assertEquals(null, DialogueContextMemory.current("app.one", 50_001L))
        DialogueContextMemory.clear()
    }

    @Test
    fun classifiesTextCorrectionAndEditingAsTextEditingIntents() {
        assertEquals(
            SahabIntentDomain.TEXT_EDITING,
            SahabIntentInterpreter.interpret("استبدل كلمة خطأ بـ صحيح").domain
        )
        assertEquals(
            SahabIntentDomain.TEXT_EDITING,
            SahabIntentInterpreter.interpret("احذف الكلمة السابقة").domain
        )
    }
}
