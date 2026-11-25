package com.sahab.assistant

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenCustomAccessibilityActionTest {

    @Test
    fun labeledCustomActionMakesOtherwiseUnlabeledNodeDiscoverable() {
        val element = element(
            clickable = false,
            customActions = listOf(ScreenCustomActionSnapshot(0x01000001, "أرشفة"))
        )

        assertTrue(element.actionable)
        assertFalse(element.hasLabel)
    }

    @Test
    fun readableScreenExposesCustomActionLabelAndShortLivedId() {
        val snapshot = ScreenSemanticSnapshot(
            packageName = "example.app",
            windowClass = "MainActivity",
            capturedAtMillis = 1L,
            screenWidth = 1080,
            screenHeight = 2400,
            density = 3f,
            elements = listOf(
                element(
                    clickable = false,
                    customActions = listOf(
                        ScreenCustomActionSnapshot(0x01000001, "أرشفة"),
                        ScreenCustomActionSnapshot(0x01000002, "وضع علامة كمقروء")
                    )
                )
            ),
            truncated = false
        )

        val readable = snapshot.toReadableText()

        assertTrue(readable.contains("أرشفة"))
        assertTrue(readable.contains("وضع علامة كمقروء"))
        assertTrue(readable.contains("16777217"))
        assertTrue(readable.contains("إجراءات مخصصة يعلنها التطبيق"))
    }

    private fun element(
        clickable: Boolean,
        customActions: List<ScreenCustomActionSnapshot>
    ) = ScreenElementSnapshot(
        id = "n0.1",
        parentId = "n0",
        depth = 1,
        className = "android.widget.ImageButton",
        role = "زر صورة",
        label = "",
        hint = "",
        stateDescription = "",
        resourceId = "example:id/action",
        bounds = ScreenElementBounds(900, 20, 1040, 160),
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
        actions = emptyList(),
        collectionInfo = null,
        collectionItemInfo = null,
        rangeInfo = null,
        windowId = 1,
        customActions = customActions
    )
}
