package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Test

class AccessibilityLongPressTargetStatePolicyTest {
    private fun state(
        selected: Boolean = false,
        checked: Boolean = false,
        focused: Boolean = false,
        accessibilityFocused: Boolean = false,
        expanded: Boolean = false,
        contextClickable: Boolean = false,
        packageName: String = "example.app",
        windowId: Int = 7,
        viewId: String? = "example:id/item",
        className: String = "android.widget.TextView",
        left: Int = 10,
        top: Int = 20,
        right: Int = 210,
        bottom: Int = 70
    ) = AccessibilityLongPressTargetState(
        packageName, windowId, viewId, className,
        left, top, right, bottom,
        selected, checked, focused, accessibilityFocused, expanded, contextClickable
    )

    @Test
    fun detectsTargetLocalStateTransitions() {
        assertEquals(true, AccessibilityLongPressTargetStatePolicy.hasChanged(state(), state(selected = true)))
        assertEquals(true, AccessibilityLongPressTargetStatePolicy.hasChanged(state(), state(checked = true)))
        assertEquals(true, AccessibilityLongPressTargetStatePolicy.hasChanged(state(), state(focused = true)))
        assertEquals(true, AccessibilityLongPressTargetStatePolicy.hasChanged(state(), state(accessibilityFocused = true)))
        assertEquals(true, AccessibilityLongPressTargetStatePolicy.hasChanged(state(), state(expanded = true)))
        assertEquals(true, AccessibilityLongPressTargetStatePolicy.hasChanged(state(), state(contextClickable = true)))
    }

    @Test
    fun unchangedTargetIsNotVerified() {
        assertEquals(false, AccessibilityLongPressTargetStatePolicy.hasChanged(state(), state()))
    }

    @Test
    fun changedPackageWindowOrTargetIdentityIsUnavailableEvidence() {
        assertEquals(null, AccessibilityLongPressTargetStatePolicy.hasChanged(state(), state(packageName = "other.app")))
        assertEquals(null, AccessibilityLongPressTargetStatePolicy.hasChanged(state(), state(windowId = 8)))
        assertEquals(null, AccessibilityLongPressTargetStatePolicy.hasChanged(state(), state(viewId = "example:id/other")))
        assertEquals(null, AccessibilityLongPressTargetStatePolicy.hasChanged(state(), state(className = "android.widget.Button")))
        assertEquals(null, AccessibilityLongPressTargetStatePolicy.hasChanged(state(), state(left = 11)))
        assertEquals(null, AccessibilityLongPressTargetStatePolicy.hasChanged(null, state()))
        assertEquals(null, AccessibilityLongPressTargetStatePolicy.hasChanged(state(), null))
    }
}

class LongPressEvidenceContractTest {
    @Test
    fun genericScreenChangeCannotVerifyLongPress() {
        assertEquals(
            true,
            ActionPostconditionContractPolicy.accepts(
                UniversalInteractionAction.LONG_PRESS,
                ActionEvidenceSource.TARGET_STATE
            )
        )
        assertEquals(
            false,
            ActionPostconditionContractPolicy.accepts(
                UniversalInteractionAction.LONG_PRESS,
                ActionEvidenceSource.ACCESSIBILITY_SCREEN_CHANGE
            )
        )
        val result = VoiceTaskActionVerifier.classify(
            actionAccepted = true,
            postconditionVerified = true,
            evidenceFresh = true,
            evidenceSource = ActionEvidenceSource.ACCESSIBILITY_SCREEN_CHANGE,
            reasonCode = "SCREEN_CHANGED",
            action = UniversalInteractionAction.LONG_PRESS
        )
        assertEquals(ActionOutcome.AMBIGUOUS, result.outcome)
        assertEquals(ActionEvidenceSource.NONE, result.evidenceSource)
    }
}
