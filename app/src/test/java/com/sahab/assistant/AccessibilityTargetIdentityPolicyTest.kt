package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessibilityTargetIdentityPolicyTest {
    @Test
    fun sameResolvedClickableAncestorProducesSameIdentity() {
        val first = AccessibilityTargetIdentityPolicy.create(
            "com.example", 4, "android.widget.Button", "send", 10, 20, 110, 70
        )
        val second = AccessibilityTargetIdentityPolicy.create(
            "com.example", 4, "android.widget.Button", "send", 10, 20, 110, 70
        )
        assertEquals(first, second)
    }

    @Test
    fun overlappingControlsWithDifferentSemanticIdentityDoNotCollapse() {
        val first = AccessibilityTargetIdentityPolicy.create(
            "com.example", 4, "android.widget.Button", "send", 10, 20, 110, 70
        )
        val second = AccessibilityTargetIdentityPolicy.create(
            "com.example", 4, "android.widget.ImageButton", "attach", 10, 20, 110, 70
        )
        assertNotEquals(first, second)
    }

    @Test
    fun packageAndWindowArePartOfIdentity() {
        val baseline = AccessibilityTargetIdentityPolicy.create(
            "com.example", 4, "android.widget.Button", "send", 10, 20, 110, 70
        )
        val otherPackage = AccessibilityTargetIdentityPolicy.create(
            "com.other", 4, "android.widget.Button", "send", 10, 20, 110, 70
        )
        val otherWindow = AccessibilityTargetIdentityPolicy.create(
            "com.example", 5, "android.widget.Button", "send", 10, 20, 110, 70
        )
        assertNotEquals(baseline, otherPackage)
        assertNotEquals(baseline, otherWindow)
    }

    @Test
    fun missingOwnerRoleOrNonPositiveBoundsAreRejected() {
        assertTrue(AccessibilityTargetIdentityPolicy.create(
            null, 4, "android.widget.Button", "send", 10, 20, 110, 70
        ).isEmpty())
        assertTrue(AccessibilityTargetIdentityPolicy.create(
            "com.example", 4, null, "send", 10, 20, 110, 70
        ).isEmpty())
        assertTrue(AccessibilityTargetIdentityPolicy.create(
            "com.example", 4, "android.widget.Button", "send", 10, 20, 10, 70
        ).isEmpty())
    }
}
