package com.sahab.assistant

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertEquals
import org.junit.Test

class ScreenVisionMemoryTest {

    @Test
    fun highConfidenceVisualPurposeMapsOnlyToUniqueLiveClickableNode() {
        ScreenVisionMemory.clear()
        val snapshot = snapshot()
        val control = ScreenVisionControl(
            purpose = "إرسال",
            bounds = NormalizedScreenRect(0.25f, 0.125f, 0.5f, 0.25f),
            confidence = 0.96f,
            evidence = "رمز سهم ورقي بمحاذاة حقل الرسالة"
        )

        ScreenVisionMemory.remember(
            snapshot = snapshot,
            screenSignature = "screen-a",
            controls = listOf(control),
            imageWidth = 800,
            imageHeight = 1600
        )

        val learned = ScreenVisionMemory.resolve(
            packageName = "example.app",
            screenSignature = "screen-a",
            spokenTarget = "زر الإرسال"
        )

        assertNotNull(learned)
        assertEquals("n0.1", learned?.elementId)
    }

    @Test
    fun lowConfidenceVisualGuessIsNeverLearnedAsAnActionableAlias() {
        ScreenVisionMemory.clear()
        val control = ScreenVisionControl(
            purpose = "حذف",
            bounds = NormalizedScreenRect(0.25f, 0.125f, 0.5f, 0.25f),
            confidence = 0.62f
        )

        ScreenVisionMemory.remember(
            snapshot = snapshot(),
            screenSignature = "screen-b",
            controls = listOf(control),
            imageWidth = 400,
            imageHeight = 800
        )

        assertNull(
            ScreenVisionMemory.resolve(
                packageName = "example.app",
                screenSignature = "screen-b",
                spokenTarget = "زر حذف"
            )
        )
    }

    @Test
    fun overlappingAccessibilityTargetsAreRejectedAsAmbiguous() {
        ScreenVisionMemory.clear()
        val base = snapshot()
        val duplicate = base.elements.last().copy(
            id = "n0.2",
            resourceId = "example:id/duplicate"
        )
        val ambiguousSnapshot = base.copy(elements = base.elements + duplicate)

        ScreenVisionMemory.remember(
            snapshot = ambiguousSnapshot,
            screenSignature = "screen-ambiguous",
            controls = listOf(
                ScreenVisionControl(
                    purpose = "إرسال",
                    bounds = NormalizedScreenRect(0.25f, 0.125f, 0.5f, 0.25f),
                    confidence = 0.99f
                )
            ),
            imageWidth = 400,
            imageHeight = 800
        )

        assertNull(ScreenVisionMemory.resolve("example.app", "screen-ambiguous", "زر الإرسال"))
    }

    @Test
    fun learnedAliasCannotBeReusedOnAnotherScreenOrPackage() {
        ScreenVisionMemory.clear()
        ScreenVisionMemory.remember(
            snapshot = snapshot(),
            screenSignature = "screen-c",
            controls = listOf(
                ScreenVisionControl(
                    purpose = "إرسال",
                    bounds = NormalizedScreenRect(0.25f, 0.125f, 0.5f, 0.25f),
                    confidence = 0.94f
                )
            ),
            imageWidth = 400,
            imageHeight = 800
        )

        assertNull(ScreenVisionMemory.resolve("other.app", "screen-c", "زر إرسال"))
        assertNull(ScreenVisionMemory.resolve("example.app", "screen-d", "زر إرسال"))
    }

    private fun snapshot() = ScreenSemanticSnapshot(
        packageName = "example.app",
        windowClass = "ChatActivity",
        capturedAtMillis = 1L,
        screenWidth = 400,
        screenHeight = 800,
        density = 1f,
        elements = listOf(
            ScreenElementSnapshot(
                id = "n0",
                parentId = null,
                depth = 0,
                className = "android.view.View",
                role = "نافذة",
                label = "",
                hint = "",
                stateDescription = "",
                resourceId = "",
                bounds = ScreenElementBounds(0, 0, 400, 800),
                visible = true,
                enabled = true,
                clickable = false,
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
                actions = emptyList(),
                collectionInfo = null,
                collectionItemInfo = null,
                rangeInfo = null,
                windowId = 1
            ),
            ScreenElementSnapshot(
                id = "n0.1",
                parentId = "n0",
                depth = 1,
                className = "android.widget.ImageButton",
                role = "زر صورة",
                label = "",
                hint = "",
                stateDescription = "",
                resourceId = "example:id/send",
                bounds = ScreenElementBounds(100, 100, 200, 200),
                visible = true,
                enabled = true,
                clickable = true,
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
                actions = emptyList(),
                collectionInfo = null,
                collectionItemInfo = null,
                rangeInfo = null,
                windowId = 1
            )
        ),
        truncated = false
    )
}
