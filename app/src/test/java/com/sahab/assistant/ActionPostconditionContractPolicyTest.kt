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
        assertTrue(ActionPostconditionContractPolicy.accepts(UniversalInteractionAction.NAVIGATE, ActionEvidenceSource.ACCESSIBILITY_SCREEN_CHANGE))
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
    fun elementActionsAcceptOnlyScreenTransitionEvidence() {
        listOf(
            UniversalInteractionAction.CLICK,
            UniversalInteractionAction.LONG_PRESS,
            UniversalInteractionAction.DRAG,
            UniversalInteractionAction.SCROLL,
            UniversalInteractionAction.SELECT,
            UniversalInteractionAction.DELETE,
            UniversalInteractionAction.FORMAT,
            UniversalInteractionAction.UNDO,
            UniversalInteractionAction.MEDIA_CONTROL,
            UniversalInteractionAction.CUSTOM_ACTION
        ).forEach { action ->
            assertTrue(ActionPostconditionContractPolicy.accepts(action, ActionEvidenceSource.ACCESSIBILITY_SCREEN_CHANGE))
            assertFalse(ActionPostconditionContractPolicy.accepts(action, ActionEvidenceSource.SCREEN_SIGNATURE))
            assertFalse(ActionPostconditionContractPolicy.accepts(action, ActionEvidenceSource.CLIPBOARD))
        }
    }
}
