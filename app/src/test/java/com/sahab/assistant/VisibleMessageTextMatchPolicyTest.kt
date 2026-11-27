package com.sahab.assistant

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VisibleMessageTextMatchPolicyTest {
    @Test
    fun requiresExactNormalizedMatchInsteadOfSubstring() {
        assertTrue(AccessibilityTargetResolver.matchesExactLabel("ok", "ok"))
        assertFalse(AccessibilityTargetResolver.matchesExactLabel("ok", "token"))
        assertFalse(AccessibilityTargetResolver.matchesExactLabel("hello", "hello there"))
    }

    @Test
    fun preservesArabicNormalizationWithoutBroadeningToSubstrings() {
        assertTrue(AccessibilityTargetResolver.matchesExactLabel("أهلاً", "اهلا"))
        assertFalse(AccessibilityTargetResolver.matchesExactLabel("اهلا", "اهلا وسهلا"))
    }

    @Test
    fun rejectsBlankExpectedOrActualLabels() {
        assertFalse(AccessibilityTargetResolver.matchesExactLabel("", "message"))
        assertFalse(AccessibilityTargetResolver.matchesExactLabel("message", "  "))
    }
}
