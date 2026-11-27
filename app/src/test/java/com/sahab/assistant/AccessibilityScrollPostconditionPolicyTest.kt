package com.sahab.assistant

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessibilityScrollPostconditionPolicyTest {
    private fun snapshot(
        scrollX: Int = 0,
        scrollY: Int = 0,
        packageName: String = "example.app",
        windowId: Int = 7,
        viewId: String? = "example.app:id/list",
        className: String = "androidx.recyclerview.widget.RecyclerView",
        left: Int = 0,
        top: Int = 100,
        right: Int = 1080,
        bottom: Int = 2100
    ) = ScrollPositionSnapshot(
        packageName, windowId, viewId, className,
        left, top, right, bottom, scrollX, scrollY
    )

    @Test
    fun verifiesVerticalMovementOnTheSameContainer() {
        assertTrue(AccessibilityScrollPostconditionPolicy.hasMoved(
            snapshot(scrollY = 100), snapshot(scrollY = 420), horizontal = false
        ))
    }

    @Test
    fun verifiesHorizontalMovementOnTheSameContainer() {
        assertTrue(AccessibilityScrollPostconditionPolicy.hasMoved(
            snapshot(scrollX = 0), snapshot(scrollX = 240), horizontal = true
        ))
    }

    @Test
    fun rejectsScreenOnlyChangesAndUnchangedScrollPosition() {
        assertFalse(AccessibilityScrollPostconditionPolicy.hasMoved(
            snapshot(scrollY = 10), snapshot(scrollY = 10), horizontal = false
        ))
        assertFalse(AccessibilityScrollPostconditionPolicy.hasMoved(
            snapshot(scrollY = 10), snapshot(scrollY = 20, className = "android.widget.FrameLayout"),
            horizontal = false
        ))
    }

    @Test
    fun rejectsPackageWindowAndTargetIdentityChanges() {
        val before = snapshot(scrollY = 10)
        assertFalse(AccessibilityScrollPostconditionPolicy.hasMoved(
            before, snapshot(scrollY = 20, packageName = "other.app"), false
        ))
        assertFalse(AccessibilityScrollPostconditionPolicy.hasMoved(
            before, snapshot(scrollY = 20, windowId = 8), false
        ))
        assertFalse(AccessibilityScrollPostconditionPolicy.hasMoved(
            before, snapshot(scrollY = 20, viewId = "example.app:id/other"), false
        ))
    }

    @Test
    fun fallsBackToStableBoundsWhenViewIdIsUnavailable() {
        val before = snapshot(scrollY = 0, viewId = null)
        val after = snapshot(scrollY = 180, viewId = null)
        assertTrue(AccessibilityScrollPostconditionPolicy.hasMoved(before, after, false))
        assertFalse(AccessibilityScrollPostconditionPolicy.hasMoved(
            before, snapshot(scrollY = 180, viewId = null, left = 20), false
        ))
    }

    @Test
    fun rejectsMissingPostActionSnapshot() {
        assertFalse(AccessibilityScrollPostconditionPolicy.hasMoved(
            snapshot(), null, horizontal = false
        ))
    }
}
