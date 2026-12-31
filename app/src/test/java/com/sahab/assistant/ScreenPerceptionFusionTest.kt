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
        clickable: Boolean = true,
        windowId: Int = -1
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
        rangeInfo = null,
        windowId = windowId
    )

    private fun snapshot(
        elements: List<ScreenElementSnapshot>,
        windows: List<ScreenWindowDescriptor> = emptyList()
    ) = ScreenSemanticSnapshot(
        packageName = "example.app",
        windowClass = "Main",
        capturedAtMillis = 1L,
        screenWidth = 100,
        screenHeight = 100,
        density = 1f,
        elements = elements,
        truncated = false,
        windows = windows
    )

    private val geometry = ScreenImageGeometry(100, 100, 100, 100)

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

        val current = snapshot(
            listOf(
                element(
                    "node-1",
                    ScreenElementBounds(10, 10, 50, 40),
                    windowId = 7
                )
            ),
            listOf(ScreenWindowDescriptor(7, 1, 2, true, true, "example.app", "Main", 1, false))
        )
        val regions = ScreenPerceptionFusion.fuse(
            current,
            ocr,
            listOf(visual),
            geometry
        )

        assertEquals(1, regions.size)
        val region = regions.single()
        assertEquals("7/node-1", region.accessibilityElementId)
        assertEquals("Settings", region.caption)
        assertTrue(region.evidence.containsAll(setOf(
            ScreenPerceptionSource.VISUAL_MODEL,
            ScreenPerceptionSource.OCR,
            ScreenPerceptionSource.ACCESSIBILITY
        )))
        assertTrue(region.safeForAccessibilityAction)
    }

    @Test
    fun addsOcrEvidenceToAccessibilityRegionOnlyWhenTextGeometryAndWindowMatch() {
        val target = element(
            "node-1",
            ScreenElementBounds(10, 10, 70, 45),
            label = "Continue",
            windowId = 7
        )
        val current = snapshot(
            listOf(target),
            listOf(ScreenWindowDescriptor(7, 1, 2, true, true, "example.app", "Main", 1, false))
        )
        val ocr = OcrResult(
            text = "Continue",
            words = listOf(OcrWord("Continue", OcrBounds(20, 20, 60, 35), 92f)),
            meanConfidence = 92,
            imageWidth = 100,
            imageHeight = 100
        )

        val region = ScreenPerceptionFusion.fuse(current, ocr, emptyList(), geometry)
            .single { it.accessibilityElementId == "7/node-1" }

        assertTrue(region.evidence.contains(ScreenPerceptionSource.ACCESSIBILITY))
        assertTrue(region.evidence.contains(ScreenPerceptionSource.OCR))
    }

    @Test
    fun doesNotAttachSpatiallyOverlappingOcrWhenTextDisagrees() {
        val target = element(
            "node-1",
            ScreenElementBounds(10, 10, 70, 45),
            label = "Cancel",
            windowId = 7
        )
        val current = snapshot(
            listOf(target),
            listOf(ScreenWindowDescriptor(7, 1, 2, true, true, "example.app", "Main", 1, false))
        )
        val ocr = OcrResult(
            text = "Continue",
            words = listOf(OcrWord("Continue", OcrBounds(20, 20, 60, 35), 92f)),
            meanConfidence = 92,
            imageWidth = 100,
            imageHeight = 100
        )

        val regions = ScreenPerceptionFusion.fuse(current, ocr, emptyList(), geometry)
        val accessible = regions.single { it.accessibilityElementId == "7/node-1" }

        assertFalse(accessible.evidence.contains(ScreenPerceptionSource.OCR))
        assertTrue(regions.any {
            it.accessibilityElementId == null &&
                it.caption == "Continue" &&
                it.evidence == setOf(ScreenPerceptionSource.OCR)
        })
    }

    @Test
    fun doesNotFuseOcrIntoForeignOrInactiveApplicationWindow() {
        val target = element(
            "node-1",
            ScreenElementBounds(10, 10, 70, 45),
            label = "Continue",
            windowId = 8
        )
        val current = snapshot(
            listOf(target),
            listOf(ScreenWindowDescriptor(8, 1, 3, false, false, "other.app", "Overlay", 1, false))
        )
        val ocr = OcrResult(
            text = "Continue",
            words = listOf(OcrWord("Continue", OcrBounds(20, 20, 60, 35), 92f)),
            meanConfidence = 92,
            imageWidth = 100,
            imageHeight = 100
        )

        val region = ScreenPerceptionFusion.fuse(current, ocr, emptyList(), geometry).single()

        assertEquals(null, region.accessibilityElementId)
        assertEquals(setOf(ScreenPerceptionSource.OCR), region.evidence)
    }

    @Test
    fun leavesOcrUnmatchedWhenTwoActiveWindowsHaveIndistinguishableTargets() {
        val first = element(
            "node-1", ScreenElementBounds(10, 10, 70, 45),
            label = "Continue", windowId = 7
        )
        val second = element(
            "node-2", ScreenElementBounds(10, 10, 70, 45),
            label = "Continue", windowId = 8
        )
        val current = snapshot(
            listOf(first, second),
            listOf(
                ScreenWindowDescriptor(7, 1, 2, true, true, "example.app", "Main", 1, false),
                ScreenWindowDescriptor(8, 1, 3, true, true, "example.app", "Dialog", 1, false)
            )
        )
        val ocr = OcrResult(
            text = "Continue",
            words = listOf(OcrWord("Continue", OcrBounds(20, 20, 60, 35), 92f)),
            meanConfidence = 92,
            imageWidth = 100,
            imageHeight = 100
        )

        val visual = ScreenVisualCandidate(
            id = "visual-ambiguous",
            bounds = NormalizedScreenRect(0.1f, 0.1f, 0.7f, 0.45f),
            role = ScreenVisualRole.BUTTON,
            confidence = 0.9f,
            source = ScreenPerceptionSource.VISUAL_MODEL
        )
        val regions = ScreenPerceptionFusion.fuse(current, ocr, listOf(visual), geometry)

        assertTrue(regions.none {
            it.evidence.contains(ScreenPerceptionSource.OCR) &&
                it.evidence.contains(ScreenPerceptionSource.ACCESSIBILITY)
        })
        val visualRegion = regions.single {
            it.evidence.contains(ScreenPerceptionSource.VISUAL_MODEL)
        }
        assertEquals(null, visualRegion.accessibilityElementId)
    }

    @Test
    fun doesNotGroundVisualCandidateToIndistinguishableNodesInOneWindow() {
        val first = element(
            "node-1", ScreenElementBounds(10, 10, 70, 45),
            label = "Continue", windowId = 7
        )
        val second = element(
            "node-2", ScreenElementBounds(10, 10, 70, 45),
            label = "Continue", windowId = 7
        )
        val current = snapshot(
            listOf(first, second),
            listOf(ScreenWindowDescriptor(7, 1, 2, true, true, "example.app", "Main", 2, false))
        )
        val visual = ScreenVisualCandidate(
            id = "visual-duplicate",
            bounds = NormalizedScreenRect(0.1f, 0.1f, 0.7f, 0.45f),
            role = ScreenVisualRole.BUTTON,
            confidence = 0.9f,
            source = ScreenPerceptionSource.VISUAL_MODEL
        )

        val regions = ScreenPerceptionFusion.fuse(current, null, listOf(visual), geometry)
        val visualRegion = regions.single {
            it.evidence.contains(ScreenPerceptionSource.VISUAL_MODEL)
        }

        assertEquals(null, visualRegion.accessibilityElementId)
    }

    @Test
    fun keepsLegacyAccessibilityButDoesNotGuessOcrWindowWithoutDescriptors() {
        val target = element(
            "node-1",
            ScreenElementBounds(10, 10, 70, 45),
            label = "Continue"
        )
        val ocr = OcrResult(
            text = "Continue",
            words = listOf(OcrWord("Continue", OcrBounds(20, 20, 60, 35), 92f)),
            meanConfidence = 92,
            imageWidth = 100,
            imageHeight = 100
        )

        val regions = ScreenPerceptionFusion.fuse(
            snapshot(listOf(target)), ocr, emptyList(), geometry
        )
        val accessible = regions.single { it.accessibilityElementId == "node-1" }

        assertTrue(accessible.evidence.contains(ScreenPerceptionSource.ACCESSIBILITY))
        assertFalse(accessible.evidence.contains(ScreenPerceptionSource.OCR))
        assertTrue(regions.any {
            it.accessibilityElementId == null &&
                it.caption == "Continue" &&
                it.evidence == setOf(ScreenPerceptionSource.OCR)
        })
    }

    @Test
    fun doesNotGroundLargeVisualRegionToOneOfSeveralContainedControls() {
        val first = element(
            "node-1", ScreenElementBounds(10, 10, 40, 30),
            label = "Continue", windowId = 7
        )
        val second = element(
            "node-2", ScreenElementBounds(50, 10, 90, 40),
            label = "Cancel", windowId = 7
        )
        val current = snapshot(
            listOf(first, second),
            listOf(ScreenWindowDescriptor(7, 1, 2, true, true, "example.app", "Main", 2, false))
        )
        val visual = ScreenVisualCandidate(
            id = "visual-large-container",
            bounds = NormalizedScreenRect(0f, 0f, 1f, 1f),
            role = ScreenVisualRole.CARD,
            confidence = 0.9f,
            source = ScreenPerceptionSource.VISUAL_MODEL
        )

        val regions = ScreenPerceptionFusion.fuse(current, null, listOf(visual), geometry)
        val visualRegion = regions.single {
            it.evidence.contains(ScreenPerceptionSource.VISUAL_MODEL)
        }

        assertEquals(null, visualRegion.accessibilityElementId)
    }

    @Test
    fun namespacesAccessibilityIdentityByOwningWindow() {
        val first = element(
            "n0.1", ScreenElementBounds(10, 10, 40, 35),
            label = "Continue", windowId = 7
        )
        val second = element(
            "n0.1", ScreenElementBounds(60, 10, 90, 35),
            label = "Cancel", windowId = 8
        )
        val current = snapshot(
            listOf(first, second),
            listOf(
                ScreenWindowDescriptor(7, 1, 2, true, true, "example.app", "Main", 1, false),
                ScreenWindowDescriptor(8, 1, 3, true, true, "example.app", "Dialog", 1, false)
            )
        )

        val regions = ScreenPerceptionFusion.fuse(current, null, emptyList(), geometry)

        assertEquals(setOf("7/n0.1", "8/n0.1"), regions.mapNotNull {
            it.accessibilityElementId
        }.toSet())
    }

    @Test
    fun preservesAdditionalOcrLinesInsideOneAccessibilityContainer() {
        val target = element(
            "node-1",
            ScreenElementBounds(10, 10, 70, 65),
            label = "Continue More",
            windowId = 7
        )
        val current = snapshot(
            listOf(target),
            listOf(ScreenWindowDescriptor(7, 1, 2, true, true, "example.app", "Main", 1, false))
        )
        val ocr = OcrResult(
            text = "Continue\\nMore",
            words = listOf(
                OcrWord("Continue", OcrBounds(20, 20, 60, 35), 92f),
                OcrWord("More", OcrBounds(20, 40, 60, 55), 92f)
            ),
            meanConfidence = 92,
            imageWidth = 100,
            imageHeight = 100
        )

        val regions = ScreenPerceptionFusion.fuse(current, ocr, emptyList(), geometry)

        assertTrue(regions.any { it.accessibilityElementId == "7/node-1" })
        assertTrue(regions.any {
            it.accessibilityElementId == null &&
                it.caption == "More" &&
                it.evidence == setOf(ScreenPerceptionSource.OCR)
        })
    }

    @Test
    fun rejectsNonFiniteConfidenceAndOutOfFrameOcrGeometry() {
        val ocr = OcrResult(
            text = "Unsafe",
            words = listOf(
                OcrWord("NaN", OcrBounds(20, 20, 60, 35), Float.NaN),
                OcrWord("Outside", OcrBounds(-5, 20, 60, 35), 92f),
                OcrWord("Beyond", OcrBounds(20, 20, 105, 35), 92f)
            ),
            meanConfidence = 92,
            imageWidth = 100,
            imageHeight = 100
        )

        val regions = ScreenPerceptionFusion.fuse(
            snapshot(emptyList()), ocr, emptyList(), geometry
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
            snapshot(emptyList()), null, listOf(visual), geometry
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

        val regions = ScreenPerceptionFusion.fuse(
            snapshot(emptyList()), ocr, emptyList(), geometry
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
            snapshot(listOf(invisible, disabled)), null, listOf(visual), geometry
        )

        assertEquals(1, regions.size)
        assertTrue(regions.none { it.safeForAccessibilityAction })
    }
}
