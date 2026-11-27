package com.sahab.assistant

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ActionPostconditionContractPolicyTest {
    @Test
    fun textMutationRequiresFocusedEditorEvidence() {
        listOf(
            UniversalInteractionAction.WRITE,
            UniversalInteractionAction.REPLACE,
            UniversalInteractionAction.APPEND,
            UniversalInteractionAction.INSERT,
            UniversalInteractionAction.STRUCTURED_INPUT
        ).forEach { action ->
            assertTrue(ActionPostconditionContractPolicy.accepts(action, ActionEvidenceSource.FOCUSED_TEXT))
            assertFalse(ActionPostconditionContractPolicy.accepts(action, ActionEvidenceSource.SCREEN_SIGNATURE))
        }
    }

    @Test
    fun copySearchLaunchAndNavigationRequireTheirOwnEvidenceKinds() {
        assertTrue(ActionPostconditionContractPolicy.accepts(UniversalInteractionAction.COPY, ActionEvidenceSource.CLIPBOARD))
        assertFalse(ActionPostconditionContractPolicy.accepts(UniversalInteractionAction.COPY, ActionEvidenceSource.FOCUSED_TEXT))
        assertTrue(ActionPostconditionContractPolicy.accepts(UniversalInteractionAction.SEARCH, ActionEvidenceSource.SEARCH_RESULTS))
        assertTrue(ActionPostconditionContractPolicy.accepts(UniversalInteractionAction.OPEN_APP, ActionEvidenceSource.FOREGROUND_PACKAGE))
        assertTrue(ActionPostconditionContractPolicy.accepts(UniversalInteractionAction.OPEN_URL, ActionEvidenceSource.WEB_URL))
        assertTrue(ActionPostconditionContractPolicy.accepts(UniversalInteractionAction.NAVIGATE, ActionEvidenceSource.NAVIGATION_DESTINATION))
        assertFalse(ActionPostconditionContractPolicy.accepts(UniversalInteractionAction.NAVIGATE, ActionEvidenceSource.ACCESSIBILITY_SCREEN_CHANGE))
        assertFalse(ActionPostconditionContractPolicy.accepts(UniversalInteractionAction.NAVIGATE, ActionEvidenceSource.SCREEN_SIGNATURE))
    }

    @Test
    fun sendAndSubmitNeedVisibleUiEvidenceNotDispatchAcknowledgement() {
        listOf(UniversalInteractionAction.SEND, UniversalInteractionAction.SUBMIT).forEach { action ->
            assertTrue(ActionPostconditionContractPolicy.accepts(action, ActionEvidenceSource.VISIBLE_SCREEN_TEXT))
            assertFalse(ActionPostconditionContractPolicy.accepts(action, ActionEvidenceSource.SCREEN_SIGNATURE))
            assertFalse(ActionPostconditionContractPolicy.accepts(action, ActionEvidenceSource.NONE))
        }
    }

    @Test
    fun clickAndElementStateActionsRequireTargetStateEvidence() {
        listOf(
            UniversalInteractionAction.CLICK,
            UniversalInteractionAction.LONG_PRESS,
            UniversalInteractionAction.SELECT,
            UniversalInteractionAction.DELETE,
            UniversalInteractionAction.FORMAT,
            UniversalInteractionAction.UNDO,
            UniversalInteractionAction.MEDIA_CONTROL
        ).forEach { action ->
            assertTrue(ActionPostconditionContractPolicy.accepts(action, ActionEvidenceSource.TARGET_STATE))
            assertFalse(ActionPostconditionContractPolicy.accepts(action, ActionEvidenceSource.ACCESSIBILITY_SCREEN_CHANGE))
            assertFalse(ActionPostconditionContractPolicy.accepts(action, ActionEvidenceSource.SCREEN_SIGNATURE))
        }
    }

    @Test
    fun dragScrollAndCustomActionsRequireTheirOwnPostconditions() {
        assertTrue(ActionPostconditionContractPolicy.accepts(UniversalInteractionAction.DRAG, ActionEvidenceSource.ELEMENT_BOUNDS))
        assertFalse(ActionPostconditionContractPolicy.accepts(UniversalInteractionAction.DRAG, ActionEvidenceSource.ACCESSIBILITY_SCREEN_CHANGE))
        assertTrue(ActionPostconditionContractPolicy.accepts(UniversalInteractionAction.SCROLL, ActionEvidenceSource.SCROLL_POSITION))
        assertFalse(ActionPostconditionContractPolicy.accepts(UniversalInteractionAction.SCROLL, ActionEvidenceSource.ACCESSIBILITY_SCREEN_CHANGE))
        assertTrue(ActionPostconditionContractPolicy.accepts(UniversalInteractionAction.CUSTOM_ACTION, ActionEvidenceSource.CUSTOM_ACTION_STATE))
        assertFalse(ActionPostconditionContractPolicy.accepts(UniversalInteractionAction.CUSTOM_ACTION, ActionEvidenceSource.ACCESSIBILITY_SCREEN_CHANGE))
    }
}
