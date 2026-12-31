package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OcrClickableTargetPolicyTest {
    private fun candidate(
        identity: String,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        visible: Boolean = true,
        enabled: Boolean = true,
        password: Boolean = false
    ) = OcrClickableTargetCandidate(
        identity = identity,
        bounds = OcrBounds(left, top, right, bottom),
        visible = visible,
        enabled = enabled,
        password = password
    )

    @Test
    fun selectsUniqueSmallestContainingClickableNode() {
        val selected = OcrClickableTargetPolicy.selectContainingCenter(
            listOf(
                candidate("parent", 0, 0, 100, 100),
                candidate("child", 20, 20, 80, 80)
            ),
            x = 50,
            y = 50
        )

        assertEquals("child", selected)
    }

    @Test
    fun rejectsEqualAreaOverlappingCandidates() {
        assertNull(OcrClickableTargetPolicy.selectContainingCenter(
            listOf(
                candidate("left", 0, 0, 60, 60),
                candidate("right", 40, 40, 100, 100)
            ),
            x = 50,
            y = 50
        ))
    }

    @Test
    fun rejectsDistinctNodesWithIdenticalBounds() {
        assertNull(OcrClickableTargetPolicy.selectContainingCenter(
            listOf(
                candidate("parent-path", 10, 10, 90, 90),
                candidate("child-path", 10, 10, 90, 90)
            ),
            x = 50,
            y = 50
        ))
    }

    @Test
    fun ignoresInvisibleDisabledAndPasswordCandidates() {
        val selected = OcrClickableTargetPolicy.selectContainingCenter(
            listOf(
                candidate("hidden", 0, 0, 100, 100, visible = false),
                candidate("disabled", 0, 0, 90, 90, enabled = false),
                candidate("password", 0, 0, 80, 80, password = true),
                candidate("safe", 10, 10, 70, 70)
            ),
            x = 30,
            y = 30
        )

        assertEquals("safe", selected)
    }

    @Test
    fun rejectsInvalidBoundsAndBlankIdentity() {
        assertNull(OcrClickableTargetPolicy.selectContainingCenter(
            listOf(
                candidate("invalid", 40, 40, 20, 20),
                candidate(" ", 0, 0, 100, 100)
            ),
            x = 50,
            y = 50
        ))
    }

    @Test
    fun rejectsCandidatesThatDoNotContainTheCenter() {
        assertNull(OcrClickableTargetPolicy.selectContainingCenter(
            listOf(candidate("outside", 0, 0, 20, 20)),
            x = 50,
            y = 50
        ))
    }

    @Test
    fun failsClosedWhenCandidateSetExceedsTheTraversalLimit() {
        val candidates = (0..400).map { index ->
            candidate("node-$index", 0, 0, 100, 100)
        }

        assertNull(OcrClickableTargetPolicy.selectContainingCenter(
            candidates,
            x = 50,
            y = 50
        ))
    }

    @Test
    fun rejectsConflictingDuplicateIdentities() {
        assertNull(OcrClickableTargetPolicy.selectContainingCenter(
            listOf(
                candidate("same-path", 0, 0, 100, 100),
                candidate("same-path", 10, 10, 90, 90)
            ),
            x = 50,
            y = 50
        ))
    }

    @Test
    fun handlesExtremeCoordinateBoundsWithoutOverflow() {
        assertEquals("wide", OcrClickableTargetPolicy.selectContainingCenter(
            listOf(candidate("wide", Int.MIN_VALUE, 0, Int.MAX_VALUE, 100)),
            x = 0,
            y = 50
        ))
    }
}
