package com.sahab.assistant

import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationKnowledgeSummaryTest {

    @Test
    fun distinguishesSeedCatalogFromLiveInstalledApps() {
        val summary = NavigationKnowledgeSummary.render(
            NavigationKnowledgeStats(
                appPackageRecords = 145,
                voiceIntentTemplates = 15,
                actionSkillTemplates = 7,
                observedScreens = 0,
                learnedRecipes = 0,
                verifiedRecipes = 0
            )
        )

        assertTrue(summary.contains("حزم مرجعية: 145"))
        assertTrue(summary.contains("ليست دليلاً على أن التطبيقات مثبتة حالياً"))
        assertTrue(summary.contains("قوالب أوامر صوتية: 15"))
        assertTrue(summary.contains("مهارات تنفيذ عامة: 7"))
    }

    @Test
    fun reportsMissingRealScreenEvidenceWithoutCallingSeedRecipesVerified() {
        val summary = NavigationKnowledgeSummary.render(
            NavigationKnowledgeStats(
                appPackageRecords = 145,
                voiceIntentTemplates = 15,
                actionSkillTemplates = 7,
                observedScreens = 0,
                learnedRecipes = 0,
                verifiedRecipes = 0
            )
        )

        assertTrue(summary.contains("ملاحظات شاشات فعلية: 0"))
        assertTrue(summary.contains("وصفات تنقل متعلمة: 0"))
        assertTrue(summary.contains("وصفات موثقة: 0"))
        assertTrue(summary.contains("يجب تعلمها من الجهاز والتحقق منها"))
    }
}
