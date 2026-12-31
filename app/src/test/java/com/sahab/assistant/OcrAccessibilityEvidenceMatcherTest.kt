package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OcrAccessibilityEvidenceMatcherTest {
    private val geometry = ScreenImageGeometry(100, 100, 100, 100)

    private fun element(
        id: String,
        label: String,
        bounds: ScreenElementBounds,
        windowId: Int = 7,
        visible: Boolean = true,
        password: Boolean = false
    ) = ScreenElementSnapshot(
        id = id,
        parentId = null,
        depth = 1,
        className = "android.widget.Button",
        role = "زر",
        label = label,
        hint = "",
        stateDescription = "",
        resourceId = "",
        bounds = bounds,
        visible = visible,
        enabled = true,
        clickable = true,
        longClickable = false,
        focusable = true,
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
        rangeInfo = null,
        windowId = windowId
    )

    private fun snapshot(elements: List<ScreenElementSnapshot>) = ScreenSemanticSnapshot(
        packageName = "example.app",
        windowClass = "Main",
        capturedAtMillis = 100L,
        screenWidth = 100,
        screenHeight = 100,
        density = 1f,
        elements = elements,
        truncated = false,
        windows = listOf(
            ScreenWindowDescriptor(7, 1, 2, true, true, "example.app", "Main", elements.size, false)
        )
    )

    private fun line(text: String, bounds: OcrBounds = OcrBounds(20, 20, 60, 35), confidence: Float = 92f) =
        OcrLine(text, bounds, confidence)

    @Test
    fun matchesNormalizedArabicTextOnlyInsideItsOwningActiveWindow() {
        val current = snapshot(
            listOf(element("n1", "الإعدادات", ScreenElementBounds(10, 10, 70, 45)))
        )

        val match = OcrAccessibilityEvidenceMatcher.match(
            line("الاعدادات"), NormalizedScreenRect(0.2f, 0.2f, 0.6f, 0.35f),
            current, geometry
        )

        assertEquals("n1", match?.elementId)
        assertEquals(7, match?.windowId)
    }

    @Test
    fun rejectsTextThatDoesNotMatchEvenWhenGeometryOverlaps() {
        val current = snapshot(
            listOf(element("n1", "إلغاء", ScreenElementBounds(10, 10, 70, 45)))
        )

        assertNull(
            OcrAccessibilityEvidenceMatcher.match(
                line("تأكيد"), NormalizedScreenRect(0.2f, 0.2f, 0.6f, 0.35f),
                current, geometry
            )
        )
    }

    @Test
    fun rejectsMatchingTextWhenGeometryIsDistant() {
        val current = snapshot(
            listOf(element("n1", "Continue", ScreenElementBounds(10, 10, 70, 45)))
        )

        assertNull(
            OcrAccessibilityEvidenceMatcher.match(
                line("Continue"), NormalizedScreenRect(0.75f, 0.75f, 0.95f, 0.9f),
                current, geometry
            )
        )
    }

    @Test
    fun rejectsElementsFromUnfocusedOrForeignPackageWindows() {
        val foreignWindow = ScreenWindowDescriptor(
            8, 1, 3, false, false, "other.app", "Overlay", 1, false
        )
        val current = snapshot(
            listOf(element("n1", "Continue", ScreenElementBounds(10, 10, 70, 45), windowId = 8))
        ).copy(windows = listOf(foreignWindow))

        assertNull(
            OcrAccessibilityEvidenceMatcher.match(
                line("Continue"), NormalizedScreenRect(0.2f, 0.2f, 0.6f, 0.35f),
                current, geometry
            )
        )
    }

    @Test
    fun rejectsAmbiguousSameTextAcrossTwoActiveWindows() {
        val first = element("n1", "Continue", ScreenElementBounds(10, 10, 70, 45), windowId = 7)
        val second = element("n2", "Continue", ScreenElementBounds(10, 10, 70, 45), windowId = 8)
        val current = snapshot(listOf(first, second)).copy(
            windows = listOf(
                ScreenWindowDescriptor(7, 1, 2, true, true, "example.app", "A", 1, false),
                ScreenWindowDescriptor(8, 1, 3, true, true, "example.app", "B", 1, false)
            )
        )

        assertNull(
            OcrAccessibilityEvidenceMatcher.match(
                line("Continue"), NormalizedScreenRect(0.2f, 0.2f, 0.6f, 0.35f),
                current, geometry
            )
        )
    }

    @Test
    fun rejectsCloseAlternativeInAnotherWindowEvenWhenSameWindowCandidateRanksSecond() {
        val first = element(
            "best", "Continue",
            ScreenElementBounds(10, 10, 70, 45),
            windowId = 7
        )
        val sameWindowAlternative = element(
            "same-window", "Continue More",
            ScreenElementBounds(5, 5, 90, 90),
            windowId = 7
        )
        val otherWindowAlternative = element(
            "other-window", "Continuxe",
            ScreenElementBounds(10, 10, 70, 45),
            windowId = 8
        )
        val current = snapshot(listOf(first, sameWindowAlternative, otherWindowAlternative))
            .copy(
                windows = listOf(
                    ScreenWindowDescriptor(7, 1, 2, true, true, "example.app", "Main", 2, false),
                    ScreenWindowDescriptor(8, 1, 3, true, true, "example.app", "Dialog", 1, false)
                )
            )

        assertNull(
            OcrAccessibilityEvidenceMatcher.match(
                line("Continue"), NormalizedScreenRect(0.2f, 0.2f, 0.6f, 0.35f),
                current, geometry
            )
        )
    }

    @Test
    fun rejectsPasswordInvisibleAndUnidentifiedWindowElements() {
        val elements = listOf(
            element("password", "Continue", ScreenElementBounds(10, 10, 70, 45), password = true),
            element("hidden", "Continue", ScreenElementBounds(10, 10, 70, 45), visible = false),
            element("unknown-window", "Continue", ScreenElementBounds(10, 10, 70, 45), windowId = -1)
        )
        val current = snapshot(elements)

        assertNull(
            OcrAccessibilityEvidenceMatcher.match(
                line("Continue"), NormalizedScreenRect(0.2f, 0.2f, 0.6f, 0.35f),
                current, geometry
            )
        )
    }

    @Test
    fun rejectsOversizedOcrAndAccessibilityLabelsBeforeSimilarityMatching() {
        val oversized = "Continue".repeat(20)
        val current = snapshot(
            listOf(element("n1", oversized, ScreenElementBounds(10, 10, 70, 45)))
        )

        assertNull(
            OcrAccessibilityEvidenceMatcher.match(
                line(oversized), NormalizedScreenRect(0.2f, 0.2f, 0.6f, 0.35f),
                current, geometry
            )
        )
    }

    @Test
    fun rejectsLowConfidenceOrInvalidGeometry() {
        val current = snapshot(
            listOf(element("n1", "Continue", ScreenElementBounds(10, 10, 70, 45)))
        )

        assertNull(
            OcrAccessibilityEvidenceMatcher.match(
                line("Continue", confidence = 40f),
                NormalizedScreenRect(0.2f, 0.2f, 0.6f, 0.35f), current, geometry
            )
        )
        assertNull(
            OcrAccessibilityEvidenceMatcher.match(
                line("Continue"), NormalizedScreenRect(Float.NaN, 0f, 0.5f, 0.5f),
                current, geometry
            )
        )
    }
}
