package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SahabBrainTest {
    @Test
    fun understandsCurrentAppSearchParaphrase() {
        val plan = SahabBrain.plan("فتش في التطبيق الحالي عن الطقس")
        assertTrue(plan?.actions?.single() is SahabTaskAction.SearchCurrentApp)
        assertEquals("الطقس", (plan!!.actions.single() as SahabTaskAction.SearchCurrentApp).query)
    }

    @Test
    fun understandsReverseAppSearchParaphrase() {
        val plan = SahabBrain.plan("فتش عن القنوات في تيليجرام")
        assertTrue(plan?.actions?.single() is SahabTaskAction.SearchInApp)
        assertEquals("القنوات", (plan!!.actions.single() as SahabTaskAction.SearchInApp).query)
    }

    @Test
    fun understandsWritingToChatAssistant() {
        val plan = SahabBrain.plan("افتح شات جي بي تي واكتب له عن الذكاء الاصطناعي")
        assertEquals(3, plan?.actions?.size)
        assertEquals(SahabTaskAction.OpenChatGPT, plan?.actions?.first())
    }

    @Test
    fun stripsEmojiFromChatAssistantQuestion() {
        val plan = SahabBrain.plan("افتح شات جي بي تي واسأله عن الطقس ❤️")
        assertEquals(SahabTaskAction.TypeText("الطقس", true), plan?.actions?.get(1))
    }

    @Test
    fun preservesOriginalArabicQuestionWhenConjunctionIsJoined() {
        val plan = SahabBrain.plan("افتح شات جي بي تي واسأله عن السَّلَامُ، كيف حالك؟ ❤️")
        assertEquals(
            SahabTaskAction.TypeText("السَّلَامُ، كيف حالك؟", true),
            plan?.actions?.get(1)
        )
    }

    @Test
    fun stripsEmojiFromCompoundWriteAndSend() {
        val plan = SahabBrain.plan("اكتب مرحباً ❤️ ثم ارسل")
        assertEquals(SahabTaskAction.TypeText("مرحباً"), plan?.actions?.first())
    }

    @Test
    fun keepsDemonstrativeOpenCommandOutOfAppLauncherPlanner() {
        assertEquals(null, SahabBrain.plan("افتح هذا"))
        assertEquals(null, SahabBrain.plan("افتح تلك"))
    }

    @Test
    fun preservesPunctuationAndDiacriticsInCompoundMessage() {
        val plan = SahabBrain.plan("اكتب السَّلَامُ، كيف حالك؟ ثم ارسل")
        assertEquals(
            SahabTaskAction.TypeText("السَّلَامُ، كيف حالك؟"),
            plan?.actions?.first()
        )
    }
}
