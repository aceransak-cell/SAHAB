package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SahabBrainTest {
    @Test
    fun googleSearchPlanningUsesJvmSafeUtf8QueryEncoding() {
        val plan = SahabTaskPlanner.plan("ابحث عن الطقس اليوم")
        assertEquals(
            SahabTaskAction.OpenUrl(
                "https://www.google.com/search?q=%D8%A7%D9%84%D8%B7%D9%82%D8%B3%20%D8%A7%D9%84%D9%8A%D9%88%D9%85",
                "نتائج البحث"
            ),
            plan?.actions?.single()
        )
    }

    @Test
    fun understandsCurrentAppSearchParaphrase() {
        val plan = SahabTaskPlanner.plan("فتش في التطبيق الحالي عن الطقس")
        assertTrue(plan?.actions?.single() is SahabTaskAction.SearchCurrentApp)
        assertEquals("الطقس", (plan!!.actions.single() as SahabTaskAction.SearchCurrentApp).query)
    }

    @Test
    fun understandsReverseAppSearchParaphrase() {
        val plan = SahabTaskPlanner.plan("فتش عن القنوات في تيليجرام")
        assertTrue(plan?.actions?.single() is SahabTaskAction.SearchInApp)
        assertEquals("القنوات", (plan!!.actions.single() as SahabTaskAction.SearchInApp).query)
    }

    @Test
    fun understandsWritingToChatAssistant() {
        val plan = SahabTaskPlanner.plan("افتح شات جي بي تي واكتب له عن الذكاء الاصطناعي")
        assertEquals(3, plan?.actions?.size)
        assertEquals(SahabTaskAction.OpenChatGPT, plan?.actions?.first())
    }

    @Test
    fun stripsEmojiFromChatAssistantQuestion() {
        val plan = SahabTaskPlanner.plan("افتح شات جي بي تي واسأله عن الطقس ❤️")
        assertEquals(SahabTaskAction.TypeText("الطقس", true), plan?.actions?.get(1))
    }

    @Test
    fun preservesOriginalArabicQuestionWhenConjunctionIsJoined() {
        val plan = SahabTaskPlanner.plan("افتح شات جي بي تي واسأله عن السَّلَامُ، كيف حالك؟ ❤️")
        assertEquals(
            SahabTaskAction.TypeText("السَّلَامُ، كيف حالك؟", true),
            plan?.actions?.get(1)
        )
    }

    @Test
    fun stripsEmojiFromCompoundWriteAndSend() {
        val plan = SahabTaskPlanner.plan("اكتب مرحباً ❤️ ثم ارسل")
        assertEquals(SahabTaskAction.TypeText("مرحباً"), plan?.actions?.first())
    }

    @Test
    fun keepsDemonstrativeOpenCommandOutOfAppLauncherPlanner() {
        assertEquals(null, SahabTaskPlanner.plan("افتح هذا"))
        assertEquals(null, SahabTaskPlanner.plan("افتح تلك"))
    }

    @Test
    fun preservesPunctuationAndDiacriticsInCompoundMessage() {
        val plan = SahabTaskPlanner.plan("اكتب السَّلَامُ، كيف حالك؟ ثم ارسل")
        assertEquals(
            SahabTaskAction.TypeText("السَّلَامُ، كيف حالك؟"),
            plan?.actions?.first()
        )
    }

    @Test
    fun keepsSystemNavigationOutOfAppLauncherPlanner() {
        assertEquals(null, SahabTaskPlanner.plan("انتقل إلى التطبيق السابق"))
        assertEquals(null, SahabTaskPlanner.plan("افتح التطبيق السابق"))
        assertEquals(null, SahabTaskPlanner.plan("اذهب للرئيسية"))
    }

    @Test
    fun stripsNormalizedAlefMaqsuraPrepositionBeforeAppName() {
        val plan = SahabTaskPlanner.plan("افتح إلى يوتيوب")
        assertEquals(SahabTaskAction.OpenInstalledApp("يوتيوب"), plan?.actions?.single())
    }

    @Test
    fun understandsAlaFormInSearchCommands() {
        val inApp = SahabTaskPlanner.plan("دور على القنوات في تيليجرام")
        assertEquals(SahabTaskAction.SearchInApp("تيليجرام", "القنوات"), inApp?.actions?.single())
        val current = SahabTaskPlanner.plan("دور هنا على الطقس")
        assertEquals(SahabTaskAction.SearchCurrentApp("الطقس"), current?.actions?.single())
    }

    @Test
    fun understandsEnglishAppLaunchPhrases() {
        assertEquals(
            SahabTaskAction.OpenInstalledApp("youtube"),
            SahabTaskPlanner.plan("open youtube")?.actions?.single()
        )
        assertEquals(
            SahabTaskAction.OpenInstalledApp("youtube"),
            SahabTaskPlanner.plan("open the youtube app")?.actions?.single()
        )
        assertEquals(
            SahabTaskAction.OpenInstalledApp("whatsapp"),
            SahabTaskPlanner.plan("launch whatsapp")?.actions?.single()
        )
    }

    @Test
    fun keepsFeminineOrdinalOpenOutOfAppLauncherPlanner() {
        assertEquals(null, SahabTaskPlanner.plan("افتح الأولى"))
        assertEquals(null, SahabTaskPlanner.plan("اضغط على الثانية"))
    }
}
