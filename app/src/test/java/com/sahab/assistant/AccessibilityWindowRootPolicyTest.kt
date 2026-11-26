package com.sahab.assistant

import android.view.accessibility.AccessibilityWindowInfo
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessibilityWindowRootPolicyTest {

    @Test
    fun onlyConfirmedApplicationWindowRootsAreAccepted() {
        assertTrue(
            AccessibilityWindowRootPolicy.isApplicationWindow(
                AccessibilityWindowInfo.TYPE_APPLICATION
            )
        )
        assertFalse(
            AccessibilityWindowRootPolicy.isApplicationWindow(
                AccessibilityWindowInfo.TYPE_INPUT_METHOD
            )
        )
        assertFalse(AccessibilityWindowRootPolicy.isApplicationWindow(null))
        assertFalse(AccessibilityWindowRootPolicy.isApplicationWindow(-1))
    }
}
