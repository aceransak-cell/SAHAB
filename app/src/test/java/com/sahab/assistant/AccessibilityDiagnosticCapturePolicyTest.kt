package com.sahab.assistant

import android.view.accessibility.AccessibilityEvent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessibilityDiagnosticCapturePolicyTest {
    @Test
    fun onlyWindowStateAndContentChangesCanTriggerCapture() {
        assertFalse(
            AccessibilityDiagnosticCapturePolicy.isEligibleEvent(
                AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
            )
        )
        assertTrue(
            AccessibilityDiagnosticCapturePolicy.isEligibleEvent(
                AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
            )
        )
        assertFalse(
            AccessibilityDiagnosticCapturePolicy.isEligibleEvent(
                AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED
            )
        )
        assertFalse(
            AccessibilityDiagnosticCapturePolicy.isEligibleEvent(
                AccessibilityEvent.TYPE_VIEW_CLICKED
            )
        )
    }

    @Test
    fun incompleteTreesDoNotConsumeTheOneShotRequest() {
        assertFalse(AccessibilityDiagnosticCapturePolicy.hasUsableTree(0))
        assertFalse(AccessibilityDiagnosticCapturePolicy.hasUsableTree(1))
        assertFalse(AccessibilityDiagnosticCapturePolicy.hasUsableTree(2))
        assertTrue(AccessibilityDiagnosticCapturePolicy.hasUsableTree(3))
        assertTrue(AccessibilityDiagnosticCapturePolicy.hasUsableTree(500))
    }

    @Test
    fun captureRequiresExactNonBlankArmedPackageMatch() {
        assertTrue(AccessibilityDiagnosticCapturePolicy.matches("com.whatsapp", "com.whatsapp"))
        assertFalse(AccessibilityDiagnosticCapturePolicy.matches("com.whatsapp", "org.telegram.messenger"))
        assertFalse(AccessibilityDiagnosticCapturePolicy.matches("", "com.whatsapp"))
        assertFalse(AccessibilityDiagnosticCapturePolicy.matches("com.whatsapp", ""))
    }
}
