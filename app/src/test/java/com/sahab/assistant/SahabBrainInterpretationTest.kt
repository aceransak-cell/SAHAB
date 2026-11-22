package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SahabBrainInterpretationTest {
    @Test
    fun classifiesChatQuestionAsCompoundChatIntent() {
        val result = SahabBrain.interpret("افتح شات جي بي تي واسأله عن الرياضيات")
        assertEquals(SahabIntentDomain.CHAT_ASSISTANT, result.domain)
        assertEquals(3, result.taskPlan?.actions?.size)
        assertTrue(result.isActionable)
    }

    @Test
    fun routesReferenceScrollCommandsThroughTheSameIntentPathUsedByVoiceService() {
        val up = SahabBrain.interpret("اطلع شوي")
        assertEquals(SahabIntentDomain.NAVIGATION, up.domain)
        assertEquals(
            SahabCommand.Scroll(SahabCommand.Direction.UP, 1, 0.25f),
            up.command
        )

        val down = SahabBrain.interpret("انزل شوي")
        assertEquals(SahabIntentDomain.NAVIGATION, down.domain)
        assertEquals(
            SahabCommand.Scroll(SahabCommand.Direction.DOWN, 1, 0.25f),
            down.command
        )

        assertEquals(
            SahabCommand.Navigate(SahabCommand.Navigation.BACK),
            SahabBrain.interpret("ارجع").command
        )
    }

    @Test
    fun classifiesNaturalScreenReferenceWithoutInventingTarget() {
        val result = SahabBrain.interpret("اضغط على هذا")
        assertEquals(SahabIntentDomain.SCREEN_REFERENCE, result.domain)
        assertEquals(SahabCommand.TapReference, result.command)
        assertEquals(null, result.taskPlan)
        assertFalse(result.requiresClarification)
    }

    @Test
    fun incompleteLaunchIsFlaggedForClarification() {
        val result = SahabBrain.interpret("افتح")
        assertTrue(result.requiresClarification)
        assertFalse(result.isActionable)
    }

    @Test
    fun keepsOriginalTranscriptSeparateFromNormalizedText() {
        val raw = "اكتب السَّلَامُ، كيف حالك؟"
        val result = SahabBrain.interpret(raw)
        assertEquals(raw, result.originalTranscript)
        assertEquals("اكتب السلام كيف حالك", result.normalizedTranscript)
        assertEquals(
            SahabCommand.TypeText("السَّلَامُ، كيف حالك؟"),
            result.command
        )
    }

    @Test
    fun classifiesRecentlyAddedClipboardAndMultiAppCommands() {
        val copyCode = SahabBrain.interpret("انسخ الكود من شات جي بي تي")
        assertEquals(SahabCommand.CopyChatGptCodeBlock, copyCode.command)
        assertEquals(SahabIntentDomain.TEXT_EDITING, copyCode.domain)

        val openBoth = SahabBrain.interpret("افتح شات جي بي تي وترمكس")
        assertEquals(SahabCommand.OpenChatGPTAndTermux, openBoth.command)
        assertEquals(SahabIntentDomain.APP_LAUNCH, openBoth.domain)
    }

    @Test
    fun contextExpiresAndDoesNotCrossApps() {
        val analysis = SahabBrain.interpret("اقرأ النتائج")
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
            SahabBrain.interpret("استبدل كلمة خطأ بـ صحيح").domain
        )
        assertEquals(
            SahabIntentDomain.TEXT_EDITING,
            SahabBrain.interpret("احذف الكلمة السابقة").domain
        )
    }
}


class AssistantAppLaunchIntentTest {
    @org.junit.Test
    fun plansExplicitLaunchesForSahabGeminiAndAndroidSettings() {
        val expectedNames = listOf("سحاب", "جيمناي", "اعدادات اندرويد")
        expectedNames.forEach { name ->
            val plan = SahabTaskPlanner.plan("افتح $name")
            org.junit.Assert.assertNotNull("Expected an app-launch plan for $name", plan)
            org.junit.Assert.assertTrue(
                "Expected installed-app launch for $name",
                plan!!.actions.single() is SahabTaskAction.OpenInstalledApp
            )
        }
    }
}
