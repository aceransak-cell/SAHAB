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


    private fun imeEditor(
        inputType: Int = 0x00000001,
        sensitivity: InteractionFieldSensitivity = InteractionFieldSensitivity.NORMAL,
        packageName: String = "example.app",
        selectionStart: Int = 0,
        selectionEnd: Int = 0,
        generation: Long = 4L,
        inputConnectionAvailable: Boolean = true
    ) = InputMethodEditorSnapshot(
        packageName = packageName,
        fieldId = 12,
        inputType = inputType,
        selectionStart = selectionStart,
        selectionEnd = selectionEnd,
        sensitivity = sensitivity,
        target = target(generation = generation),
        generation = generation,
        inputConnectionAvailable = inputConnectionAvailable
    )

    @Test
    fun inputMethodAcceptsOrdinaryTextNumberPhoneAndDateEditors() {
        assertTrue(InputMethodRoutePolicy.canCommitText(imeEditor(inputType = 0x00000001), 4))
        assertTrue(InputMethodRoutePolicy.canCommitText(imeEditor(inputType = 0x00000002), 4))
        assertTrue(InputMethodRoutePolicy.canCommitText(imeEditor(inputType = 0x00000003), 4))
        assertTrue(InputMethodRoutePolicy.canCommitText(imeEditor(inputType = 0x00000004), 4))
    }

    @Test
    fun inputMethodRejectsPasswordVariationsAndSensitiveFields() {
        assertFalse(InputMethodRoutePolicy.canCommitText(imeEditor(inputType = 0x00000081), 4))
        assertFalse(InputMethodRoutePolicy.canCommitText(imeEditor(inputType = 0x00000091), 4))
        assertFalse(InputMethodRoutePolicy.canCommitText(imeEditor(inputType = 0x000000e1), 4))
        assertFalse(InputMethodRoutePolicy.canCommitText(imeEditor(inputType = 0x00000012), 4))
        assertFalse(InputMethodRoutePolicy.canCommitText(
            imeEditor(sensitivity = InteractionFieldSensitivity.ONE_TIME_CODE), 4
        ))
        assertFalse(InputMethodRoutePolicy.canCommitText(
            imeEditor(sensitivity = InteractionFieldSensitivity.UNKNOWN), 4
        ))
        assertFalse(InputMethodRoutePolicy.canCommitText(
            imeEditor(sensitivity = InteractionFieldSensitivity.PROTECTED), 4
        ))
    }

    @Test
    fun inputMethodRequiresMatchingLiveTargetAndConnection() {
        assertFalse(InputMethodRoutePolicy.canCommitText(imeEditor(packageName = "other.app"), 4))
        assertFalse(InputMethodRoutePolicy.canCommitText(imeEditor(generation = 5L), 4))
        assertFalse(InputMethodRoutePolicy.canCommitText(
            imeEditor(inputConnectionAvailable = false), 4
        ))
        assertFalse(InputMethodRoutePolicy.canCommitText(
            imeEditor(selectionStart = -1, selectionEnd = -1), 4
        ))
        assertFalse(InputMethodRoutePolicy.canCommitText(
            imeEditor(selectionStart = 8, selectionEnd = 3), 4
        ))
    }

    @Test
    fun inputMethodRejectsEmptyOversizedAndUnsupportedEditorTypes() {
        assertFalse(InputMethodRoutePolicy.canCommitText(imeEditor(), 0))
        assertFalse(InputMethodRoutePolicy.canCommitText(imeEditor(), 10_001))
        assertFalse(InputMethodRoutePolicy.canCommitText(imeEditor(inputType = 0), 4))
        assertFalse(InputMethodRoutePolicy.canCommitText(imeEditor(inputType = 0x00000005), 4))
    }


    @Test
    fun inputMethodCommitPostconditionRequiresExactTextAndCollapsedExpectedCursor() {
        assertTrue(
            InputMethodRoutePolicy.isCommitVerified(
                expectedText = "مرحبا",
                beforeSelectionStart = 8,
                observedTextBeforeCursor = "مرحبا",
                afterSelectionStart = 13,
                afterSelectionEnd = 13
            )
        )
        assertFalse(
            InputMethodRoutePolicy.isCommitVerified(
                expectedText = "مرحبا",
                beforeSelectionStart = 8,
                observedTextBeforeCursor = "مرحبا!",
                afterSelectionStart = 13,
                afterSelectionEnd = 13
            )
        )
        assertFalse(
            InputMethodRoutePolicy.isCommitVerified(
                expectedText = "مرحبا",
                beforeSelectionStart = 8,
                observedTextBeforeCursor = "مرحبا",
                afterSelectionStart = 12,
                afterSelectionEnd = 12
            )
        )
        assertFalse(
            InputMethodRoutePolicy.isCommitVerified(
                expectedText = "مرحبا",
                beforeSelectionStart = 8,
                observedTextBeforeCursor = "مرحبا",
                afterSelectionStart = 13,
                afterSelectionEnd = 14
            )
        )
        assertFalse(
            InputMethodRoutePolicy.isCommitVerified(
                expectedText = "x",
                beforeSelectionStart = Int.MAX_VALUE,
                observedTextBeforeCursor = "x",
                afterSelectionStart = Int.MIN_VALUE,
                afterSelectionEnd = Int.MIN_VALUE
            )
        )
    }
