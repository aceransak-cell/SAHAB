package com.sahab.assistant

/**
 * Why a text target could not be prepared.
 *
 * These are distinct because each needs a different user-facing message and a
 * different retry strategy: a missing field needs navigation, a sensitive field
 * needs the user, and an ambiguous field needs a more specific instruction.
 */
internal enum class TextTargetRejection {
    NO_EDITABLE_FIELD,
    ONLY_SENSITIVE_FIELDS,
    INVALID_FIELD_GEOMETRY,
    AMBIGUOUS_EDITABLE_FIELDS,

    /** The chosen field was no longer present or usable when focus was applied. */
    TARGET_DISAPPEARED,

    /** The system refused the focus request, or focus landed on another target. */
    FOCUS_REFUSED
}

/**
 * Outcome of preparing a field for text input.
 *
 * [requiresFocus] tells the caller whether focus must be requested before
 * writing; when false the field is already focused and the existing focused-field
 * write path can run unchanged.
 */
internal sealed interface TextTargetPreparation {
    data class Ready(
        val elementId: String,
        val requiresFocus: Boolean,
        val candidateCount: Int
    ) : TextTargetPreparation

    data class Rejected(
        val reason: TextTargetRejection,
        val candidateCount: Int
    ) : TextTargetPreparation
}

/**
 * Chooses the single field that a text write may target, or refuses.
 *
 * Previously every write path began from an already-focused editable field, so a
 * write could only succeed if the user had opened and focused the field manually.
 * This policy supplies the missing decision: which field to focus and write into,
 * or why none may be used.
 *
 * It never guesses. When several fields are eligible and nothing distinguishes
 * them, the result is [TextTargetRejection.AMBIGUOUS_EDITABLE_FIELDS] rather than
 * an arbitrary choice, because typing into the wrong field is a side effect that
 * cannot be undone.
 */
internal object TextTargetPreparationPolicy {

    fun prepare(
        elements: List<ScreenElementSnapshot>,
        screenWidth: Int,
        screenHeight: Int,
        targetHint: String? = null
    ): TextTargetPreparation {
        require(screenWidth > 0 && screenHeight > 0) { "screen dimensions must be positive" }

        val editableFields = elements.filter { it.editable && it.visible && it.enabled }

        // A password field must never receive injected text, so it is removed
        // before any ranking can select it.
        val usable = editableFields.filterNot { it.password }
        val sensitiveCount = editableFields.size - usable.size

        val located = usable.filter { field ->
            field.bounds.isValid && field.bounds.intersects(screenWidth, screenHeight)
        }

        if (located.isEmpty()) {
            return when {
                sensitiveCount > 0 && usable.isEmpty() ->
                    TextTargetPreparation.Rejected(TextTargetRejection.ONLY_SENSITIVE_FIELDS, 0)
                usable.isNotEmpty() ->
                    TextTargetPreparation.Rejected(TextTargetRejection.INVALID_FIELD_GEOMETRY, 0)
                else -> TextTargetPreparation.Rejected(TextTargetRejection.NO_EDITABLE_FIELD, 0)
            }
        }
        if (located.size == 1) {
            val only = located.single()
            return TextTargetPreparation.Ready(only.id, requiresFocus = !only.focused, 1)
        }

        // An already focused field is the strongest signal available: the user or a
        // previous verified step put the cursor there.
        val focused = located.filter { it.focused }
        if (focused.size == 1) {
            return TextTargetPreparation.Ready(
                focused.single().id,
                requiresFocus = false,
                located.size
            )
        }

        val hint = targetHint?.let { ArabicTextNormalizer.forMatching(it) }.orEmpty()
        if (hint.isNotBlank()) {
            val scored = located.map { field -> field to matchScore(field, hint) }
            val best = scored.maxOfOrNull { it.second } ?: 0
            if (best > 0) {
                val winners = scored.filter { it.second == best }
                if (winners.size == 1) {
                    return TextTargetPreparation.Ready(
                        winners.single().first.id,
                        requiresFocus = !winners.single().first.focused,
                        located.size
                    )
                }
            }
        }

        return TextTargetPreparation.Rejected(
            TextTargetRejection.AMBIGUOUS_EDITABLE_FIELDS,
            located.size
        )
    }

    /**
     * Scores how well a field's own labels describe [normalizedHint].
     *
     * A field may be labelled by its visible label, its hint text, or the leaf of
     * its resource identifier, so all three are compared. Equality outranks
     * containment so that a field named exactly after the hint wins over one that
     * merely mentions it.
     */
    private fun matchScore(field: ScreenElementSnapshot, normalizedHint: String): Int {
        val descriptors = listOf(
            field.label,
            field.hint,
            field.resourceId.substringAfterLast('/')
        ).map { ArabicTextNormalizer.forMatching(it) }.filter { it.isNotBlank() }
        if (descriptors.any { it == normalizedHint }) return EXACT_MATCH
        if (descriptors.any { it.contains(normalizedHint) || normalizedHint.contains(it) }) {
            return PARTIAL_MATCH
        }
        return 0
    }

    private const val EXACT_MATCH = 2
    private const val PARTIAL_MATCH = 1
}
