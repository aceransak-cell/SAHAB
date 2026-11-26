package com.sahab.assistant

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessibilityDiagnosticCapturePolicyTest {
    @Test
    fun captureRequiresExactNonBlankArmedPackageMatch() {
        assertTrue(AccessibilityDiagnosticCapturePolicy.matches("com.whatsapp", "com.whatsapp"))
        assertFalse(AccessibilityDiagnosticCapturePolicy.matches("com.whatsapp", "org.telegram.messenger"))
        assertFalse(AccessibilityDiagnosticCapturePolicy.matches("", "com.whatsapp"))
        assertFalse(AccessibilityDiagnosticCapturePolicy.matches("com.whatsapp", ""))
    }

    @Test
    fun incompleteTreesDoNotConsumeTheOneShotRequest() {
        assertFalse(AccessibilityDiagnosticCapturePolicy.hasUsableTree(0))
        assertFalse(AccessibilityDiagnosticCapturePolicy.hasUsableTree(1))
        assertFalse(AccessibilityDiagnosticCapturePolicy.hasUsableTree(2))
        assertTrue(AccessibilityDiagnosticCapturePolicy.hasUsableTree(3))
        assertTrue(AccessibilityDiagnosticCapturePolicy.hasUsableTree(500))
    }
}
