package com.sahab.assistant

import android.view.accessibility.AccessibilityEvent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessibilityDiagnosticCapturePolicyTest {
    @Test
    fun onlyWindowStateAndContentChangesCanTriggerCapture() {
        assertTrue(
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
    fun captureRequiresExactNonBlankArmedPackageMatch() {
        assertTrue(AccessibilityDiagnosticCapturePolicy.matches("com.whatsapp", "com.whatsapp"))
        assertFalse(AccessibilityDiagnosticCapturePolicy.matches("com.whatsapp", "org.telegram.messenger"))
        assertFalse(AccessibilityDiagnosticCapturePolicy.matches("", "com.whatsapp"))
        assertFalse(AccessibilityDiagnosticCapturePolicy.matches("com.whatsapp", ""))
    }
}
