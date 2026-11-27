package com.sahab.assistant

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessibilityClickPostconditionPolicyTest {
    private fun snapshot(
        packageName: String = "example.app",
        windowId: Int = 3,
        viewId: String? = "example.app:id/toggle",
        className: String = "android.widget.Switch",
        left: Int = 10,
        top: Int = 20,
        right: Int = 210,
        bottom: Int = 100,
        checkable: Boolean = true,
        checked: Boolean = false,
        selected: Boolean = false,
        focused: Boolean = false,
        enabled: Boolean = true
    ) = AccessibilityClickTargetSnapshot(
        packageName, windowId, viewId, className,
        left, top, right, bottom, checkable, checked, selected, focused, enabled
    )

    @Test
    fun verifiesCheckedStateChangeOnSameTarget() {
        assertTrue(AccessibilityClickPostconditionPolicy.hasChanged(
            snapshot(), snapshot(checked = true)
        ))
    }

    @Test
    fun verifiesSelectedFocusedAndEnabledStateChanges() {
        assertTrue(AccessibilityClickPostconditionPolicy.hasChanged(
            snapshot(), snapshot(selected = true)
        ))
        assertTrue(AccessibilityClickPostconditionPolicy.hasChanged(
            snapshot(), snapshot(focused = true)
        ))
        assertTrue(AccessibilityClickPostconditionPolicy.hasChanged(
            snapshot(), snapshot(enabled = false)
        ))
    }

    @Test
    fun rejectsUnchangedTargetAndUnrelatedScreenChanges() {
        assertFalse(AccessibilityClickPostconditionPolicy.hasChanged(
            snapshot(), snapshot()
        ))
        assertFalse(AccessibilityClickPostconditionPolicy.hasChanged(
            snapshot(), snapshot(left = 40, right = 240, viewId = null)
        ))
    }

    @Test
    fun rejectsPackageWindowAndIdentityReplacement() {
        val before = snapshot()
        assertFalse(AccessibilityClickPostconditionPolicy.hasChanged(
            before, snapshot(packageName = "other.app", checked = true)
        ))
        assertFalse(AccessibilityClickPostconditionPolicy.hasChanged(
            before, snapshot(windowId = 4, checked = true)
        ))
        assertFalse(AccessibilityClickPostconditionPolicy.hasChanged(
            before, snapshot(viewId = "example.app:id/other", checked = true)
        ))
        assertFalse(AccessibilityClickPostconditionPolicy.hasChanged(
            snapshot(viewId = null), snapshot(viewId = null, className = "android.widget.Button", checked = true)
        ))
    }

    @Test
    fun verifiesBoundsIdentifiedTargetWithoutResourceId() {
        val before = snapshot(viewId = null, checkable = true, checked = false)
        val after = snapshot(viewId = null, checkable = true, checked = true)
        assertTrue(AccessibilityClickPostconditionPolicy.hasChanged(before, after))
    }

    @Test
    fun rejectsMissingPostActionTarget() {
        assertFalse(AccessibilityClickPostconditionPolicy.hasChanged(snapshot(), null))
    }
}
