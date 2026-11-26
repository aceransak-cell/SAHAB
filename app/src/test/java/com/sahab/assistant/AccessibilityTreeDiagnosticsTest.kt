package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessibilityTreeDiagnosticsTest {
    @Test
    fun onlyExactGenericLabelsAreReducedToSemanticTokens() {
        assertEquals("send", AccessibilityDiagnosticLabelPolicy.safeToken("إرسال"))
        assertEquals("send", AccessibilityDiagnosticLabelPolicy.safeToken(" Send message "))
        assertEquals("search", AccessibilityDiagnosticLabelPolicy.safeToken("بحث"))
        assertEquals("message", AccessibilityDiagnosticLabelPolicy.safeToken("رسالة"))
    }

    @Test
    fun arbitraryScreenAndMessageTextIsNeverReturnedAsLabel() {
        assertNull(
            AccessibilityDiagnosticLabelPolicy.safeToken(
                "مرحبا كيف حالك؟",
                "رسالة من أحمد",
                "اكتب رسالة إلى رقم 12345"
            )
        )
        assertNull(AccessibilityDiagnosticLabelPolicy.safeToken("Send to Ahmed"))
        assertNull(AccessibilityDiagnosticLabelPolicy.safeToken("Verification code"))
    }

    @Test
    fun resourceIdsMustBeBoundedAndHaveAnIdSegment() {
        assertTrue(AccessibilityDiagnosticLabelPolicy.isSafeResourceId("com.example:id/send"))
        assertFalse(AccessibilityDiagnosticLabelPolicy.isSafeResourceId("com.example:layout/send"))
        assertFalse(AccessibilityDiagnosticLabelPolicy.isSafeResourceId("private user text"))
        assertFalse(AccessibilityDiagnosticLabelPolicy.isSafeResourceId("x".repeat(241) + ":id/a"))
    }

    @Test
    fun traversalLimitsAreFinite() {
        assertTrue(AccessibilityTreeDiagnostics.MAX_NODES in 1..1000)
        assertTrue(AccessibilityTreeDiagnostics.MAX_DEPTH in 1..32)
    }
}
