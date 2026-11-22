package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenVisualClassCatalogTest {

    @Test
    fun catalogContainsExactlyThreeHundredStableClasses() {
        assertEquals(300, ScreenVisualClassCatalog.all.size)
        assertEquals(300, ScreenVisualClassCatalog.all.map { it.id }.toSet().size)
    }

    @Test
    fun catalogContainsTwelveBalancedCategories() {
        val categories = ScreenVisualClassCatalog.all.groupBy { it.category }
        assertEquals(12, categories.size)
        assertTrue(categories.values.all { it.size == 25 })
    }

    @Test
    fun everyClassHasArabicEnglishLabelsAndAliases() {
        assertTrue(
            ScreenVisualClassCatalog.all.all {
                it.labelAr.isNotBlank() &&
                    it.labelEn.isNotBlank() &&
                    it.aliases.isNotEmpty()
            }
        )
    }

    @Test
    fun exactArabicAndEnglishAliasesResolveToSameClass() {
        val arabic = ScreenVisualClassCatalog.findExactAlias("رجوع").single()
        val english = ScreenVisualClassCatalog.findExactAlias("back").single()

        assertEquals("NAV_001", arabic.id)
        assertEquals(arabic.id, english.id)
    }

    @Test
    fun unknownOrApproximateAliasesDoNotResolve() {
        assertTrue(ScreenVisualClassCatalog.findExactAlias("maybe the back button").isEmpty())
        assertTrue(ScreenVisualClassCatalog.findExactAlias("unknown-control").isEmpty())
    }

    @Test
    fun visualQueryUsesCanonicalLabelOnlyForExactCatalogMatches() {
        assertEquals("back", ScreenVisualClassCatalog.visualQueryForTarget("رجوع"))
        assertEquals(
            "maybe the back button",
            ScreenVisualClassCatalog.visualQueryForTarget("maybe the back button")
        )
    }

    @Test
    fun idsAreStableAndCaseInsensitive() {
        assertNotNull(ScreenVisualClassCatalog.findById("nav_001"))
        assertEquals(
            ScreenVisualClassCatalog.findById("NAV_001"),
            ScreenVisualClassCatalog.findById("nav_001")
        )
        assertFalse(ScreenVisualClassCatalog.findById("NAV_999") != null)
    }

    @Test
    fun priorityOneContainsOnlyCriticalInteractionClasses() {
        val highPriority = ScreenVisualClassCatalog.highPriority()

        assertTrue(highPriority.isNotEmpty())
        assertTrue(highPriority.all { it.priority == 1 })
        assertTrue(highPriority.any { it.id == "INP_001" })
        assertTrue(highPriority.any { it.id == "ACC_001" })
    }
}
