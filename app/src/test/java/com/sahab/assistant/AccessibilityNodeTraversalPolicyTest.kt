package com.sahab.assistant

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessibilityNodeTraversalPolicyTest {
    @Test
    fun acceptsRootAndNodesWithinTheTraversalBudget() {
        assertTrue(AccessibilityNodeTraversalPolicy.canVisit(0, 0))
        assertTrue(
            AccessibilityNodeTraversalPolicy.canVisit(
                AccessibilityNodeTraversalPolicy.MAX_DEPTH,
                AccessibilityNodeTraversalPolicy.MAX_VISITED_NODES - 1
            )
        )
    }

    @Test
    fun rejectsDepthBeyondTheTraversalBudget() {
        assertFalse(
            AccessibilityNodeTraversalPolicy.canVisit(
                AccessibilityNodeTraversalPolicy.MAX_DEPTH + 1,
                0
            )
        )
    }

    @Test
    fun rejectsNodeCountAtTheTraversalBudget() {
        assertFalse(
            AccessibilityNodeTraversalPolicy.canVisit(
                0,
                AccessibilityNodeTraversalPolicy.MAX_VISITED_NODES
            )
        )
    }
}
