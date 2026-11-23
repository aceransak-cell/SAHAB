package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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

    @Test
    fun recipePromotionRequiresRepeatedVerifiedSuccesses() {
        assertEquals("candidate", NavigationRecipePolicy.status(1, 0))
        assertEquals("candidate", NavigationRecipePolicy.status(3, 2))
        assertEquals("verified", NavigationRecipePolicy.status(5, 0))
        assertEquals("verified", NavigationRecipePolicy.status(4, 1))
    }

    @Test
    fun recipeIdentityIsScopedToPackageAndStructuralScreen() {
        val first = NavigationRecipePolicy.recipeId(
            "com.whatsapp",
            "search_app",
            "a".repeat(64)
        )
        val same = NavigationRecipePolicy.recipeId(
            "com.whatsapp",
            "search_app",
            "a".repeat(64)
        )
        val otherScreen = NavigationRecipePolicy.recipeId(
            "com.whatsapp",
            "search_app",
            "b".repeat(64)
        )
        val otherApp = NavigationRecipePolicy.recipeId(
            "org.telegram.messenger",
            "search_app",
            "a".repeat(64)
        )

        assertEquals(first, same)
        assertNotEquals(first, otherScreen)
        assertNotEquals(first, otherApp)
        assertTrue(first.matches(Regex("^[a-f0-9]{64}$")))
    }
}
