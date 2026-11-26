package com.sahab.assistant

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessibilityTargetFreshnessPolicyTest {
    private fun canDispatch(
        refreshSucceeded: Boolean = true,
        expectedPackage: String? = "com.example",
        currentPackage: String? = "com.example",
        expectedWindow: Int = 7,
        currentWindow: Int = 7,
        expectedScreenSignature: String? = "screen-a",
        currentScreenSignature: String? = "screen-a",
        visible: Boolean = true,
        enabled: Boolean = true,
        password: Boolean = false,
        identityMatches: Boolean = true
    ) = AccessibilityTargetFreshnessPolicy.canDispatch(
        refreshSucceeded, expectedPackage, currentPackage,
        expectedWindow, currentWindow,
        expectedScreenSignature, currentScreenSignature,
        visible, enabled, password, identityMatches
    )

    @Test
    fun acceptsOnlyARefreshedTargetInTheSameAppWindowAndScreen() {
        assertTrue(canDispatch())
    }

    @Test
    fun rejectsStaleOrUnrefreshableNode() {
        assertFalse(canDispatch(refreshSucceeded = false))
    }

    @Test
    fun rejectsPackageWindowOrScreenTransition() {
        assertFalse(canDispatch(currentPackage = "com.other"))
        assertFalse(canDispatch(currentWindow = 8))
        assertFalse(canDispatch(currentScreenSignature = "screen-b"))
    }

    @Test
    fun rejectsHiddenDisabledPasswordOrReplacedTarget() {
        assertFalse(canDispatch(visible = false))
        assertFalse(canDispatch(enabled = false))
        assertFalse(canDispatch(password = true))
        assertFalse(canDispatch(identityMatches = false))
    }

    @Test
    fun rejectsMissingIdentityContext() {
        assertFalse(canDispatch(expectedPackage = " "))
        assertFalse(canDispatch(currentPackage = null))
        assertFalse(canDispatch(expectedWindow = -1))
        assertFalse(canDispatch(expectedScreenSignature = null))
    }
}
