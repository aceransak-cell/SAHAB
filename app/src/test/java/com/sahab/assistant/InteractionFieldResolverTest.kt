package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InteractionFieldResolverTest {

    private fun candidate(
        value: String,
        editable: Boolean = true,
        focused: Boolean = true,
        visible: Boolean = true,
        enabled: Boolean = true,
        sensitivity: InteractionFieldSensitivity = InteractionFieldSensitivity.NORMAL
    ) = InteractionFieldCandidate(
        value = value,
        editable = editable,
        focused = focused,
        visible = visible,
        enabled = enabled,
        sensitivity = sensitivity
    )

    @Test
    fun resolvesOnlyOneEligibleCandidate() {
        assertEquals(
            "message",
            InteractionFieldResolver.resolveUniqueFocusedEditable(
                listOf(
                    candidate("hidden", visible = false),
                    candidate("disabled", enabled = false),
                    candidate("message")
                )
            )
        )
    }

    @Test
    fun rejectsNoEligibleCandidate() {
        assertNull(
            InteractionFieldResolver.resolveUniqueFocusedEditable(
                listOf(
                    candidate("not-focused", focused = false),
                    candidate("password", sensitivity = InteractionFieldSensitivity.PASSWORD),
                    candidate("unknown", sensitivity = InteractionFieldSensitivity.UNKNOWN)
                )
            )
        )
    }

    @Test
    fun rejectsAmbiguousMultipleEligibleCandidates() {
        assertNull(
            InteractionFieldResolver.resolveUniqueFocusedEditable(
                listOf(candidate("first"), candidate("second"))
            )
        )
    }

    @Test
    fun rejectsOneTimeCodeAndProtectedFields() {
        assertNull(
            InteractionFieldResolver.resolveUniqueFocusedEditable(
                listOf(candidate("otp", sensitivity = InteractionFieldSensitivity.ONE_TIME_CODE))
            )
        )
        assertNull(
            InteractionFieldResolver.resolveUniqueFocusedEditable(
                listOf(candidate("protected", sensitivity = InteractionFieldSensitivity.PROTECTED))
            )
        )
    }
}
