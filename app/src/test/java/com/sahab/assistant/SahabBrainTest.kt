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

    @Test
    fun keepsSystemNavigationOutOfAppLauncherPlanner() {
        assertEquals(null, SahabBrain.plan("انتقل إلى التطبيق السابق"))
        assertEquals(null, SahabBrain.plan("افتح التطبيق السابق"))
        assertEquals(null, SahabBrain.plan("اذهب للرئيسية"))
    }

    @Test
    fun stripsNormalizedAlefMaqsuraPrepositionBeforeAppName() {
        val plan = SahabBrain.plan("افتح إلى يوتيوب")
        assertEquals(SahabTaskAction.OpenInstalledApp("يوتيوب"), plan?.actions?.single())
    }

    @Test
    fun understandsAlaFormInSearchCommands() {
        val inApp = SahabBrain.plan("دور على القنوات في تيليجرام")
        assertEquals(SahabTaskAction.SearchInApp("تيليجرام", "القنوات"), inApp?.actions?.single())
        val current = SahabBrain.plan("دور هنا على الطقس")
        assertEquals(SahabTaskAction.SearchCurrentApp("الطقس"), current?.actions?.single())
    }

    @Test
    fun understandsEnglishAppLaunchPhrases() {
        assertEquals(
            SahabTaskAction.OpenInstalledApp("youtube"),
            SahabBrain.plan("open youtube")?.actions?.single()
        )
        assertEquals(
            SahabTaskAction.OpenInstalledApp("youtube"),
            SahabBrain.plan("open the youtube app")?.actions?.single()
        )
        assertEquals(
            SahabTaskAction.OpenInstalledApp("whatsapp"),
            SahabBrain.plan("launch whatsapp")?.actions?.single()
        )
    }

    @Test
    fun keepsFeminineOrdinalOpenOutOfAppLauncherPlanner() {
        assertEquals(null, SahabBrain.plan("افتح الأولى"))
        assertEquals(null, SahabBrain.plan("اضغط على الثانية"))
    }
}
