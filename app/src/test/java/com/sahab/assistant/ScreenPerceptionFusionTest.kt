package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenPerceptionFusionTest {

    private fun element(
        id: String,
        bounds: ScreenElementBounds,
        label: String = "Settings",
        clickable: Boolean = true
    ) = ScreenElementSnapshot(
        id = id,
        parentId = null,
        depth = 0,
        className = "android.widget.Button",
        role = "زر",
        label = label,
        hint = "",
        stateDescription = "",
        resourceId = "",
        bounds = bounds,
        visible = true,
        enabled = true,
        clickable = clickable,
        longClickable = false,
        focusable = true,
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

    private fun snapshot(elements: List<ScreenElementSnapshot>) = ScreenSemanticSnapshot(
        packageName = "example.app",
        windowClass = "Main",
        capturedAtMillis = 1L,
        screenWidth = 100,
        screenHeight = 100,
        density = 1f,
        elements = elements,
        truncated = false
    )

    private val geometry = ScreenImageGeometry(100, 100, 100, 100)

    private fun ocrFrame(result: OcrResult, snapshot: ScreenSemanticSnapshot) =
        ScreenOcrFrame(
            identity = ScreenOcrFrameIdentity(
                packageName = snapshot.packageName,
                capturedAtMillis = snapshot.capturedAtMillis,
                interactionGeneration = 42L,
                windowIds = snapshot.windows.map { it.id }.distinct().sorted(),
                imageWidth = 100,
                imageHeight = 100
            ),
            result = result
        )

    @Test
    fun fusesVisualRegionWithOcrAndActionableAccessibilityNode() {
        val visual = ScreenVisualCandidate(
            id = "visual-1",
            bounds = NormalizedScreenRect(0.1f, 0.1f, 0.5f, 0.4f),
            role = ScreenVisualRole.BUTTON,
            confidence = 0.93f,
            source = ScreenPerceptionSource.VISUAL_MODEL
        )
        val ocr = OcrResult(
            text = "Settings",
            words = listOf(OcrWord("Settings", OcrBounds(15, 15, 45, 28), 94f)),
            meanConfidence = 94,
            imageWidth = 100,
            imageHeight = 100
        )

        val currentSnapshot = snapshot(
            listOf(element("node-1", ScreenElementBounds(10, 10, 50, 40)))
        )
        val regions = ScreenPerceptionFusion.fuse(
            currentSnapshot,
            ocrFrame(ocr, currentSnapshot),
            42L,
            listOf(visual),
            geometry
        )

        assertEquals(1, regions.size)
        val region = regions.single()
        assertEquals("node-1", region.accessibilityElementId)
        assertEquals("Settings", region.caption)
        assertTrue(region.evidence.containsAll(setOf(
            ScreenPerceptionSource.VISUAL_MODEL,
            ScreenPerceptionSource.OCR,
            ScreenPerceptionSource.ACCESSIBILITY
        )))
        assertTrue(region.safeForAccessibilityAction)
    }

    @Test
    fun rejectsOcrFromDifferentCaptureEvenWhenPixelDimensionsMatch() {
        val currentSnapshot = snapshot(emptyList())
        val staleFrame = ocrFrame(
            OcrResult(
                text = "Stale",
                words = listOf(OcrWord("Stale", OcrBounds(5, 70, 45, 88), 91f)),
                meanConfidence = 91,
                imageWidth = 100,
                imageHeight = 100
            ),
            currentSnapshot
        ).copy(identity = ocrFrame(
            OcrResult("ignored", emptyList(), 0, imageWidth = 100, imageHeight = 100),
            currentSnapshot
        ).identity.copy(capturedAtMillis = 0L))

        val regions = ScreenPerceptionFusion.fuse(
            currentSnapshot, staleFrame, 42L, emptyList(), geometry
        )

        assertTrue(regions.isEmpty())
    }

    @Test
    fun unmatchedVisualRegionRemainsNonActionable() {
        val visual = ScreenVisualCandidate(
            id = "visual-only",
            bounds = NormalizedScreenRect(0.6f, 0.6f, 0.9f, 0.9f),
            role = ScreenVisualRole.ICON,
            confidence = 0.98f,
            source = ScreenPerceptionSource.VISUAL_MODEL
        )

        val region = ScreenPerceptionFusion.fuse(
            snapshot(emptyList()), null, 42L, listOf(visual), geometry
        ).single()

        assertEquals(null, region.accessibilityElementId)
        assertFalse(region.safeForAccessibilityAction)
    }

    @Test
    fun ocrTextOutsideDetectedRegionsIsPreservedAsTextEvidence() {
        val ocr = OcrResult(
            text = "Continue",
            words = listOf(OcrWord("Continue", OcrBounds(5, 70, 45, 88), 91f)),
            meanConfidence = 91,
            imageWidth = 100,
            imageHeight = 100
        )

        val currentSnapshot = snapshot(emptyList())
        val regions = ScreenPerceptionFusion.fuse(
            currentSnapshot, ocrFrame(ocr, currentSnapshot), 42L, emptyList(), geometry
        )

        assertEquals(1, regions.size)
        assertEquals("Continue", regions.single().caption)
        assertEquals(ScreenVisualRole.TEXT, regions.single().role)
        assertFalse(regions.single().safeForAccessibilityAction)
    }

    @Test
    fun inaccessibleAndInvisibleElementsAreNotGrounded() {
        val invisible = element(
            "hidden-node",
            ScreenElementBounds(10, 10, 50, 40)
        ).copy(visible = false)
        val disabled = element(
            "disabled-node",
            ScreenElementBounds(10, 10, 50, 40)
        ).copy(enabled = false)
        val visual = ScreenVisualCandidate(
            id = "visual-1",
            bounds = NormalizedScreenRect(0.1f, 0.1f, 0.5f, 0.4f),
            role = ScreenVisualRole.BUTTON,
            confidence = 0.95f,
            source = ScreenPerceptionSource.VISUAL_MODEL
        )

        val regions = ScreenPerceptionFusion.fuse(
            snapshot(listOf(invisible, disabled)), null, 42L, listOf(visual), geometry
        )

        assertEquals(1, regions.size)
        assertTrue(regions.none { it.safeForAccessibilityAction })
    }
}
