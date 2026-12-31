package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenElementCandidateResolverTest {

    @Test
    fun exactLabelRanksAboveBroaderPartialLabel() {
        val broad = element(id = "broad", label = "إعدادات الخصوصية")
        val exact = element(id = "exact", label = "الإعدادات")

        val result = ScreenElementCandidateResolver.resolve(
            snapshot(listOf(broad, exact)),
            "الإعدادات"
        )

        assertEquals(ScreenCandidateResolutionStatus.MATCHED, result.status)
        assertSame(exact, result.selected?.element)
    }

    @Test
    fun arabicDiacriticsAndAlefFormsNormalizeForExactMatching() {
        val settings = element(id = "settings", label = "إِعْدَادَات")

        val result = ScreenElementCandidateResolver.resolve(
            snapshot(listOf(settings)),
            "اعدادات"
        )

        assertEquals(ScreenCandidateResolutionStatus.MATCHED, result.status)
        assertSame(settings, result.selected?.element)
    }

    @Test
    fun equalTopCandidatesAreReportedAsAmbiguous() {
        val first = element(id = "first", label = "الإعدادات")
        val second = element(id = "second", label = "الإعدادات")

        val result = ScreenElementCandidateResolver.resolve(
            snapshot(listOf(first, second)),
            "الإعدادات"
        )

        assertEquals(ScreenCandidateResolutionStatus.AMBIGUOUS, result.status)
        assertNull(result.selected)
        assertEquals(2, result.candidates.size)
    }

    @Test
    fun disabledAndPasswordElementsAreNeverCandidates() {
        val disabled = element(id = "disabled", label = "الإعدادات", enabled = false)
        val protected = element(id = "protected", label = "الإعدادات", password = true)

        val result = ScreenElementCandidateResolver.resolve(
            snapshot(listOf(disabled, protected)),
            "الإعدادات"
        )

        assertEquals(ScreenCandidateResolutionStatus.NOT_FOUND, result.status)
        assertTrue(result.candidates.isEmpty())
    }

    @Test
    fun truncatedSnapshotCannotClaimUniqueResolution() {
        val only = element(id = "only", label = "الإعدادات")

        val result = ScreenElementCandidateResolver.resolve(
            snapshot(listOf(only), truncated = true),
            "الإعدادات"
        )

        assertEquals(ScreenCandidateResolutionStatus.INCOMPLETE, result.status)
        assertNull(result.selected)
    }

    @Test
    fun resourceIdCanIdentifyAnUnlabelledActionableControl() {
        val icon = element(
            id = "icon",
            label = "",
            resourceId = "com.example:id/settings_button"
        )

        val result = ScreenElementCandidateResolver.resolve(
            snapshot(listOf(icon)),
            "settings"
        )

        assertEquals(ScreenCandidateResolutionStatus.MATCHED, result.status)
        assertSame(icon, result.selected?.element)
    }

    @Test
    fun unlabelledControlWithoutSemanticEvidenceIsNotGuessed() {
        val icon = element(id = "icon", label = "", resourceId = "")

        val result = ScreenElementCandidateResolver.resolve(
            snapshot(listOf(icon)),
            "settings"
        )

        assertEquals(ScreenCandidateResolutionStatus.NOT_FOUND, result.status)
        assertNull(result.selected)
    }

    @Test
    fun resolverReturnsAtMostFiveRankedCandidates() {
        val elements = (1..9).map { index ->
            element(id = "settings-$index", label = "الإعدادات $index")
        }

        val result = ScreenElementCandidateResolver.resolve(
            snapshot(elements),
            "الإعدادات"
        )

        assertEquals(5, result.candidates.size)
        assertTrue(result.candidates.zipWithNext().all { (left, right) ->
            left.score >= right.score
        })
    }


    @Test
    fun nearEqualLabelAndHintEvidenceRemainsAmbiguous() {
        val labelMatch = element(id = "label", label = "الإعدادات")
        val hintMatch = element(id = "hint", label = "خيارات", hint = "الإعدادات")

        val result = ScreenElementCandidateResolver.resolve(
            snapshot(listOf(labelMatch, hintMatch)),
            "الإعدادات"
        )

        assertEquals(ScreenCandidateResolutionStatus.AMBIGUOUS, result.status)
        assertNull(result.selected)
    }

    @Test
    fun hiddenNonActionableAndInvalidBoundsElementsAreExcluded() {
        val hidden = element(id = "hidden", label = "الإعدادات").copy(visible = false)
        val nonActionable = element(id = "static", label = "الإعدادات")
            .copy(clickable = false, actions = emptyList())
        val invalidBounds = element(id = "invalid", label = "الإعدادات")
            .copy(bounds = ScreenElementBounds(20, 30, 20, 90))
        val outsideDisplay = element(id = "outside", label = "الإعدادات")
            .copy(bounds = ScreenElementBounds(500, 500, 600, 600))

        val result = ScreenElementCandidateResolver.resolve(
            snapshot(listOf(hidden, nonActionable, invalidBounds, outsideDisplay)),
            "الإعدادات"
        )

        assertEquals(ScreenCandidateResolutionStatus.NOT_FOUND, result.status)
        assertTrue(result.candidates.isEmpty())
    }

    @Test
    fun blankQueryDoesNotReturnCandidates() {
        val result = ScreenElementCandidateResolver.resolve(
            snapshot(listOf(element(id = "settings", label = "الإعدادات"))),
            "   "
        )

        assertEquals(ScreenCandidateResolutionStatus.NOT_FOUND, result.status)
        assertTrue(result.candidates.isEmpty())
    }

    private fun snapshot(
        elements: List<ScreenElementSnapshot>,
        truncated: Boolean = false
    ) = ScreenSemanticSnapshot(
        packageName = "example.app",
        windowClass = "example.MainActivity",
        capturedAtMillis = 1_000L,
        screenWidth = 400,
        screenHeight = 800,
        density = 2f,
        elements = elements,
        truncated = truncated
    )

    private fun element(
        id: String,
        label: String,
        resourceId: String = "",
        enabled: Boolean = true,
        password: Boolean = false,
        hint: String = ""
    ) = ScreenElementSnapshot(
        id = id,
        parentId = "root",
        depth = 1,
        className = "android.widget.ImageButton",
        role = "زر صورة",
        label = label,
        hint = hint,
        stateDescription = "",
        resourceId = resourceId,
        bounds = ScreenElementBounds(20, 30, 80, 90),
        visible = true,
        enabled = enabled,
        clickable = true,
        longClickable = false,
        focusable = false,
        focused = false,
        accessibilityFocused = false,
        editable = false,
        password = password,
        checkable = false,
        checked = false,
        selected = false,
        scrollable = false,
        importantForAccessibility = true,
        actions = listOf("نقر"),
        collectionInfo = null,
        collectionItemInfo = null,
        rangeInfo = null
    )
}
