package com.sahab.assistant

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessibilityDragPostconditionPolicyTest {
    private fun snapshot(
        packageName: String = "example.app",
        windowId: Int = 7,
        sourceViewId: String? = "example.app:id/card",
        sourceClassName: String = "android.view.View",
        sourceLeft: Int = 10,
        sourceTop: Int = 10,
        sourceRight: Int = 90,
        sourceBottom: Int = 90,
        destinationViewId: String? = "example.app:id/drop_target",
        destinationClassName: String = "android.view.View",
        destinationLeft: Int = 200,
        destinationTop: Int = 0,
        destinationRight: Int = 320,
        destinationBottom: Int = 120
    ) = AccessibilityDragPostconditionSnapshot(
        packageName, windowId, sourceViewId, sourceClassName,
        sourceLeft, sourceTop, sourceRight, sourceBottom,
        destinationViewId, destinationClassName,
        destinationLeft, destinationTop, destinationRight, destinationBottom
    )

    @Test
    fun verifiesSourceMovedInsideSameDestination() {
        assertTrue(AccessibilityDragPostconditionPolicy.hasMovedToDestination(
            snapshot(),
            snapshot(sourceLeft = 210, sourceTop = 20, sourceRight = 290, sourceBottom = 100)
        ))
    }

    @Test
    fun rejectsUnchangedSourceAndMovementOutsideDestination() {
        assertFalse(AccessibilityDragPostconditionPolicy.hasMovedToDestination(
            snapshot(), snapshot()
        ))
        assertFalse(AccessibilityDragPostconditionPolicy.hasMovedToDestination(
            snapshot(),
            snapshot(sourceLeft = 400, sourceTop = 10, sourceRight = 480, sourceBottom = 90)
        ))
    }

    @Test
    fun rejectsPackageWindowAndSourceIdentityChanges() {
        val before = snapshot()
        assertFalse(AccessibilityDragPostconditionPolicy.hasMovedToDestination(
            before, snapshot(packageName = "other.app", sourceLeft = 210, sourceRight = 290)
        ))
        assertFalse(AccessibilityDragPostconditionPolicy.hasMovedToDestination(
            before, snapshot(windowId = 8, sourceLeft = 210, sourceRight = 290)
        ))
        assertFalse(AccessibilityDragPostconditionPolicy.hasMovedToDestination(
            before, snapshot(sourceViewId = "example.app:id/other", sourceLeft = 210, sourceRight = 290)
        ))
    }

    @Test
    fun rejectsDestinationReplacementOrMovementWithoutStableId() {
        val before = snapshot(destinationViewId = null)
        assertFalse(AccessibilityDragPostconditionPolicy.hasMovedToDestination(
            before,
            snapshot(destinationViewId = null, destinationLeft = 330, destinationRight = 450,
                sourceLeft = 210, sourceRight = 290)
        ))
        assertFalse(AccessibilityDragPostconditionPolicy.hasMovedToDestination(
            snapshot(),
            snapshot(destinationViewId = "example.app:id/other", sourceLeft = 210, sourceRight = 290)
        ))
    }

    @Test
    fun permitsBoundsIdentityFallbackWhenResourceIdsAreAbsent() {
        val before = snapshot(sourceViewId = null, destinationViewId = null)
        val after = snapshot(
            sourceViewId = null, destinationViewId = null,
            sourceLeft = 210, sourceTop = 20, sourceRight = 290, sourceBottom = 100
        )
        assertTrue(AccessibilityDragPostconditionPolicy.hasMovedToDestination(before, after))
    }

    @Test
    fun rejectsMissingPostActionSnapshot() {
        assertFalse(AccessibilityDragPostconditionPolicy.hasMovedToDestination(snapshot(), null))
    }
}
