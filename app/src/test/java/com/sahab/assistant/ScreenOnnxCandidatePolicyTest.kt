package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenOnnxCandidatePolicyTest {

    @Test
    fun excludesDisabledCandidatesEvenWhenTheyAdvertiseClickActions() {
        val disabled = element("disabled", 20, 20, 60, 60).copy(enabled = false)

        val selected = ScreenOnnxCandidatePolicy.select(snapshot(listOf(disabled)))

        assertTrue(selected.isEmpty())
    }

    @Test
    fun incompleteSnapshotCannotSupplyNavCandidates() {
        val candidate = element("back", 20, 20, 60, 60)

        val selected = ScreenOnnxCandidatePolicy.select(
            snapshot(listOf(candidate), truncated = true)
        )

        assertTrue(selected.isEmpty())
    }

    @Test
    fun invalidDisplayGeometryOrDensityFailsClosed() {
        val candidate = element("back", 20, 20, 60, 60)

        assertTrue(ScreenOnnxCandidatePolicy.select(
            snapshot(listOf(candidate), width = 0)
        ).isEmpty())
        assertTrue(ScreenOnnxCandidatePolicy.select(
            snapshot(listOf(candidate), height = -1)
        ).isEmpty())
        assertTrue(ScreenOnnxCandidatePolicy.select(
            snapshot(listOf(candidate), density = Float.NaN)
        ).isEmpty())
        assertTrue(ScreenOnnxCandidatePolicy.select(
            snapshot(listOf(candidate), density = 0f)
        ).isEmpty())
    }

    @Test
    fun excludesPartiallyAndFullyOffDisplayBounds() {
        val partial = element("partial", -2, 20, 60, 60)
        val outside = element("outside", 500, 20, 560, 60)

        val selected = ScreenOnnxCandidatePolicy.select(
            snapshot(listOf(partial, outside))
        )

        assertTrue(selected.isEmpty())
    }

    @Test
    fun excludesPasswordEditableAndScrollableElements() {
        val password = element("password", 20, 20, 60, 60).copy(password = true)
        val editable = element("editable", 80, 20, 120, 60).copy(editable = true)
        val scrollable = element("scroll", 140, 20, 180, 60).copy(scrollable = true)

        val selected = ScreenOnnxCandidatePolicy.select(
            snapshot(listOf(password, editable, scrollable))
        )

        assertTrue(selected.isEmpty())
    }

    @Test
    fun keepsOnlySmallTopBarControls() {
        val top = element("top", 20, 20, 60, 60)
        val tooLow = element("low", 20, 400, 60, 440)
        val tooWide = element("wide", 20, 20, 220, 60)
        val tooSmall = element("tiny", 20, 20, 26, 26)

        val selected = ScreenOnnxCandidatePolicy.select(
            snapshot(listOf(top, tooLow, tooWide, tooSmall))
        )

        assertEquals(listOf("top"), selected.map { it.id })
    }

    @Test
    fun ordersCandidatesByTopThenNearestHorizontalEdge() {
        val lower = element("lower", 20, 70, 60, 110)
        val center = element("center", 160, 20, 200, 60)
        val left = element("left", 10, 20, 50, 60)
        val right = element("right", 350, 20, 390, 60)

        val selected = ScreenOnnxCandidatePolicy.select(
            snapshot(listOf(lower, center, right, left))
        )

        assertEquals(listOf("left", "right", "center", "lower"), selected.map { it.id })
    }

    @Test
    fun returnsNoMoreThanEightCandidates() {
        val elements = (0 until 12).map { index ->
            element("candidate-$index", 10 + index * 30, 20, 40 + index * 30, 60)
        }

        val selected = ScreenOnnxCandidatePolicy.select(snapshot(elements))

        assertEquals(8, selected.size)
        assertEquals(listOf("candidate-0", "candidate-11", "candidate-1", "candidate-10", "candidate-2", "candidate-9", "candidate-3", "candidate-8"), selected.map { it.id })
    }

    @Test
    fun returnsVisibleEnabledActionableCandidateInsideDisplay() {
        val candidate = element("back", 20, 20, 60, 60)

        val selected = ScreenOnnxCandidatePolicy.select(snapshot(listOf(candidate)))

        assertEquals(listOf(candidate), selected)
    }

    private fun snapshot(
        elements: List<ScreenElementSnapshot>,
        truncated: Boolean = false,
        width: Int = 400,
        height: Int = 800,
        density: Float = 2f
    ) = ScreenSemanticSnapshot(
        packageName = "example.app",
        windowClass = "example.MainActivity",
        capturedAtMillis = 1_000L,
        screenWidth = width,
        screenHeight = height,
        density = density,
        elements = elements,
        truncated = truncated
    )

    private fun element(
        id: String,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int
    ) = ScreenElementSnapshot(
        id = id,
        parentId = "root",
        depth = 1,
        className = "android.widget.ImageButton",
        role = "زر صورة",
        label = "",
        hint = "",
        stateDescription = "",
        resourceId = "",
        bounds = ScreenElementBounds(left, top, right, bottom),
        visible = true,
        enabled = true,
        clickable = true,
        longClickable = false,
        focusable = false,
        focused = false,
        accessibilityFocused = false,
        editable = false,
        password = false,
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
