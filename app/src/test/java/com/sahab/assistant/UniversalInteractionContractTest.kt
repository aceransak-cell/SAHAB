package com.sahab.assistant

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UniversalInteractionContractTest {
    private fun target(
        generation: Long = 4L,
        windowId: Int? = 7,
        viewId: String? = "app:id/message",
        bounds: InteractionBounds? = InteractionBounds(10, 20, 300, 90)
    ) = InteractionTargetSnapshot(
        packageName = "example.app",
        windowId = windowId,
        viewIdResourceName = viewId,
        className = "android.widget.EditText",
        bounds = bounds,
        generation = generation
    )

    @Test
    fun targetIdentityRequiresSamePackageWindowViewBoundsAndGeneration() {
        val original = target()
        assertTrue(original.identifiesSameTarget(target()))
        assertFalse(original.identifiesSameTarget(target(generation = 5L)))
        assertFalse(original.identifiesSameTarget(target(windowId = 8)))
        assertFalse(original.identifiesSameTarget(target(viewId = "app:id/search")))
        assertTrue(original.identifiesSameTarget(target(bounds = InteractionBounds(11, 20, 300, 90))))
    }


    @Test
    fun boundsAreFallbackIdentityOnlyWhenStableViewIdIsUnavailable() {
        val withoutViewId = target(viewId = null)
        assertFalse(
            withoutViewId.identifiesSameTarget(
                target(viewId = null, bounds = InteractionBounds(11, 20, 300, 90))
            )
        )
    }

    @Test
    fun targetWithoutStableViewOrValidGeometryIsNotIdentifiable() {
        assertFalse(target(viewId = null, bounds = null).isIdentifiable)
        assertFalse(
            target(
                viewId = null,
                bounds = InteractionBounds(10, 10, 10, 30)
            ).isIdentifiable
        )
        assertFalse(target(generation = -1L).isIdentifiable)
    }

    @Test
    fun ordinaryVisibleEnabledFocusedFieldCanAcceptSupportedWrite() {
        val capabilities = InteractionFieldCapabilities(
            editable = true,
            focused = true,
            visible = true,
            enabled = true,
            multiline = false,
            supportsSelection = true,
            sensitivity = InteractionFieldSensitivity.NORMAL,
            supportedActions = setOf(UniversalInteractionAction.WRITE)
        )
        assertTrue(capabilities.canAccept(UniversalInteractionAction.WRITE))
    }

    @Test
    fun protectedUnknownOrNonFocusedFieldsFailClosed() {
        val base = InteractionFieldCapabilities(
            editable = true,
            focused = true,
            visible = true,
            enabled = true,
            multiline = false,
            supportsSelection = false,
            sensitivity = InteractionFieldSensitivity.NORMAL,
            supportedActions = setOf(UniversalInteractionAction.WRITE)
        )
        assertFalse(base.copy(sensitivity = InteractionFieldSensitivity.UNKNOWN)
            .canAccept(UniversalInteractionAction.WRITE))
        assertFalse(base.copy(sensitivity = InteractionFieldSensitivity.PASSWORD)
            .canAccept(UniversalInteractionAction.WRITE))
        assertFalse(base.copy(visible = false).canAccept(UniversalInteractionAction.WRITE))
        assertFalse(base.copy(enabled = false).canAccept(UniversalInteractionAction.WRITE))
        assertFalse(base.copy(focused = false).canAccept(UniversalInteractionAction.WRITE))
        assertFalse(base.canAccept(UniversalInteractionAction.SEND))
    }
}
