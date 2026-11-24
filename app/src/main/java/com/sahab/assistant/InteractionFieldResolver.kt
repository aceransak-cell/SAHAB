package com.sahab.assistant

/**
 * Pure candidate gate shared by Accessibility tree discovery and unit tests.
 * It returns a value only when exactly one candidate is safe to target.
 */
internal data class InteractionFieldCandidate<T>(
    val value: T,
    val editable: Boolean,
    val focused: Boolean,
    val visible: Boolean,
    val enabled: Boolean,
    val sensitivity: InteractionFieldSensitivity
)

internal object InteractionFieldResolver {

    fun <T> resolveUniqueFocusedEditable(
        candidates: List<InteractionFieldCandidate<T>>
    ): T? {
        val eligible = candidates.filter { candidate ->
            candidate.editable &&
                candidate.focused &&
                candidate.visible &&
                candidate.enabled &&
                candidate.sensitivity == InteractionFieldSensitivity.NORMAL
        }
        return eligible.singleOrNull()?.value
    }
}
