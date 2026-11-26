package com.sahab.assistant

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessibilityTargetTraversalPolicyTest {
    @Test
    fun acceptsVisibleNonSensitiveNodesWithinBounds() {
        assertTrue(
            AccessibilityTargetTraversalPolicy.canVisit(
                depth = 0,
                visitedNodes = 0,
                candidateCount = 0,
                visible = true,
                password = false
            )
        )
    }

    @Test
    fun rejectsTraversalBeyondDepthOrNodeBudget() {
        assertFalse(
            AccessibilityTargetTraversalPolicy.canVisit(
                depth = AccessibilityTargetTraversalPolicy.MAX_DEPTH + 1,
                visitedNodes = 0,
                candidateCount = 0,
                visible = true,
                password = false
            )
        )
        assertFalse(
            AccessibilityTargetTraversalPolicy.canVisit(
                depth = 1,
                visitedNodes = AccessibilityTargetTraversalPolicy.MAX_VISITED_NODES,
                candidateCount = 0,
                visible = true,
                password = false
            )
        )
    }

    @Test
    fun rejectsMoreCandidatesThanTheResolverCanSafelyRank() {
        assertFalse(
            AccessibilityTargetTraversalPolicy.canVisit(
                depth = 1,
                visitedNodes = 10,
                candidateCount = AccessibilityTargetTraversalPolicy.MAX_CANDIDATES,
                visible = true,
                password = false
            )
        )
    }

    @Test
    fun marksDepthNodeAndCandidateBudgetExhaustionAsIncompleteTraversal() {
        assertTrue(
            AccessibilityTargetTraversalPolicy.requiresAbort(
                AccessibilityTargetTraversalPolicy.MAX_DEPTH + 1, 0, 0
            )
        )
        assertTrue(
            AccessibilityTargetTraversalPolicy.requiresAbort(
                0, AccessibilityTargetTraversalPolicy.MAX_VISITED_NODES, 0
            )
        )
        assertTrue(
            AccessibilityTargetTraversalPolicy.requiresAbort(
                0, 0, AccessibilityTargetTraversalPolicy.MAX_CANDIDATES
            )
        )
        assertFalse(AccessibilityTargetTraversalPolicy.requiresAbort(0, 0, 0))
    }

    @Test
    fun rejectsHiddenAndPasswordNodes() {
        assertFalse(
            AccessibilityTargetTraversalPolicy.canVisit(1, 1, 1, visible = false, password = false)
        )
        assertFalse(
            AccessibilityTargetTraversalPolicy.canVisit(1, 1, 1, visible = true, password = true)
        )
    }
}
