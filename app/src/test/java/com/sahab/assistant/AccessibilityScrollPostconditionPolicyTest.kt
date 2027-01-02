package com.sahab.assistant

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessibilityScrollPostconditionPolicyTest {
    private fun anchors(vararg positions: Pair<Int, Int>): List<ScrollAnchor> =
        positions.map { (top, left) ->
            ScrollAnchor("android.widget.TextView", top = top, left = left)
        }

    private fun snapshot(
        anchors: List<ScrollAnchor> = anchors(100 to 0, 300 to 0),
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
        left, top, right, bottom, anchors
    )

    @Test
    fun verifiesVerticalMovementOnTheSameContainer() {
        assertTrue(AccessibilityScrollPostconditionPolicy.hasMoved(
            snapshot(anchors = anchors(100 to 0, 300 to 0)),
            snapshot(anchors = anchors(60 to 0, 260 to 0)),
            horizontal = false
        ))
    }

    @Test
    fun verifiesHorizontalMovementOnTheSameContainer() {
        assertTrue(AccessibilityScrollPostconditionPolicy.hasMoved(
            snapshot(anchors = anchors(100 to 0, 300 to 0)),
            snapshot(anchors = anchors(100 to 240, 300 to 120)),
            horizontal = true
        ))
    }

    @Test
    fun rejectsUnchangedPositionsAndSubPixelNoise() {
        assertFalse(AccessibilityScrollPostconditionPolicy.hasMoved(
            snapshot(), snapshot(), horizontal = false
        ))
        assertFalse(AccessibilityScrollPostconditionPolicy.hasMoved(
            snapshot(anchors = anchors(100 to 0)),
            snapshot(anchors = anchors(102 to 0)),
            horizontal = false
        ))
    }

    @Test
    fun rejectsMovementOnADifferentContainerClass() {
        assertFalse(AccessibilityScrollPostconditionPolicy.hasMoved(
            snapshot(anchors = anchors(100 to 0)),
            snapshot(
                anchors = anchors(160 to 0),
                className = "android.widget.FrameLayout"
            ),
            horizontal = false
        ))
    }

    @Test
    fun rejectsPackageWindowAndTargetIdentityChanges() {
        val before = snapshot(anchors = anchors(100 to 0))
        val moved = anchors(40 to 0)
        assertFalse(AccessibilityScrollPostconditionPolicy.hasMoved(
            before, snapshot(anchors = moved, packageName = "other.app"), false
        ))
        assertFalse(AccessibilityScrollPostconditionPolicy.hasMoved(
            before, snapshot(anchors = moved, windowId = 8), false
        ))
        assertFalse(AccessibilityScrollPostconditionPolicy.hasMoved(
            before, snapshot(anchors = moved, viewId = "example.app:id/other"), false
        ))
    }

    @Test
    fun fallsBackToStableBoundsWhenViewIdIsUnavailable() {
        val before = snapshot(anchors = anchors(100 to 0), viewId = null)
        val after = snapshot(anchors = anchors(20 to 0), viewId = null)
        assertTrue(AccessibilityScrollPostconditionPolicy.hasMoved(before, after, false))
        assertFalse(AccessibilityScrollPostconditionPolicy.hasMoved(
            before, snapshot(anchors = anchors(20 to 0), viewId = null, left = 20), false
        ))
    }

    @Test
    fun rejectsMovementWithoutComparableAnchors() {
        assertFalse(AccessibilityScrollPostconditionPolicy.hasMoved(
            snapshot(anchors = emptyList()), snapshot(anchors = emptyList()), false
        ))
        assertFalse(AccessibilityScrollPostconditionPolicy.hasMoved(
            snapshot(anchors = emptyList()), snapshot(anchors = anchors(20 to 0)), false
        ))
    }

    @Test
    fun rejectsMissingPostActionSnapshot() {
        assertFalse(AccessibilityScrollPostconditionPolicy.hasMoved(
            snapshot(), null, horizontal = false
        ))
    }
}
