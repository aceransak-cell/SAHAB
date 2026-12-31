package com.sahab.assistant

/**
 * A ranked, read-only candidate from one immutable screen snapshot.
 * This value is descriptive only and never authorizes an Android action.
 */
internal data class ScreenElementCandidate(
    val element: ScreenElementSnapshot,
    val score: Int,
    val evidence: List<String>
)

internal enum class ScreenCandidateResolutionStatus {
    MATCHED,
    AMBIGUOUS,
    NOT_FOUND,
    INCOMPLETE
}

internal data class ScreenElementCandidateResolution(
    val status: ScreenCandidateResolutionStatus,
    val candidates: List<ScreenElementCandidate>
) {
    /** Only a MATCHED result exposes a selected element. */
    val selected: ScreenElementCandidate?
        get() = candidates.firstOrNull().takeIf {
            status == ScreenCandidateResolutionStatus.MATCHED
        }
}

/**
 * Resolves a spoken/text target against a fresh semantic screen snapshot.
 *
 * Matching is intentionally conservative: only visible, enabled, actionable,
 * non-password elements with a valid clipped rectangle can be candidates.
 * A truncated snapshot cannot establish uniqueness. Ambiguous results never
 * expose a selected element, and this resolver does not dispatch actions.
 */
internal object ScreenElementCandidateResolver {
    private const val MAX_CANDIDATES = 5
    private const val MINIMUM_SCORE = 70
    private const val MINIMUM_SCORE_MARGIN = 12

    fun resolve(
        snapshot: ScreenSemanticSnapshot,
        query: String
    ): ScreenElementCandidateResolution {
        val normalizedQuery = ArabicTextNormalizer.forMatching(query).take(120)
        if (normalizedQuery.isBlank()) {
            return ScreenElementCandidateResolution(
                ScreenCandidateResolutionStatus.NOT_FOUND,
                emptyList()
            )
        }
        if (snapshot.truncated) {
            return ScreenElementCandidateResolution(
                ScreenCandidateResolutionStatus.INCOMPLETE,
                emptyList()
            )
        }

        val ranked = snapshot.elements.asSequence()
            .filter { element ->
                element.visible && element.enabled && element.actionable &&
                    !element.password && element.bounds.isValid &&
                    element.bounds.intersects(snapshot.screenWidth, snapshot.screenHeight)
            }
            .mapNotNull { element -> score(element, normalizedQuery) }
            .filter { it.score >= MINIMUM_SCORE }
            .sortedWith(
                compareByDescending<ScreenElementCandidate> { it.score }
                    .thenBy { it.element.depth }
                    .thenBy { it.element.bounds.top }
                    .thenBy { it.element.bounds.left }
                    .thenBy { it.element.id }
            )
            .take(MAX_CANDIDATES)
            .toList()

        if (ranked.isEmpty()) {
            return ScreenElementCandidateResolution(
                ScreenCandidateResolutionStatus.NOT_FOUND,
                emptyList()
            )
        }

        val secondScore = ranked.getOrNull(1)?.score
        val status = if (
            secondScore != null &&
            ranked.first().score - secondScore < MINIMUM_SCORE_MARGIN
        ) {
            ScreenCandidateResolutionStatus.AMBIGUOUS
        } else {
            ScreenCandidateResolutionStatus.MATCHED
        }
        return ScreenElementCandidateResolution(status, ranked)
    }

    private fun score(
        element: ScreenElementSnapshot,
        query: String
    ): ScreenElementCandidate? {
        val evidence = ArrayList<String>(2)
        var best = 0

        fun consider(value: String, exact: Int, contains: Int, reverseContains: Int, label: String) {
            val normalized = ArabicTextNormalizer.forMatching(value).take(512)
            if (normalized.isBlank()) return
            val candidateScore = when {
                normalized == query -> exact
                normalized.contains(query) -> contains
                query.length >= 3 && query.contains(normalized) -> reverseContains
                else -> 0
            }
            if (candidateScore > best) {
                best = candidateScore
                evidence.clear()
                evidence.add(label)
            } else if (candidateScore > 0 && candidateScore == best && label !in evidence) {
                evidence.add(label)
            }
        }

        consider(element.label, 100, 88, 76, "label")
        consider(element.hint, 94, 82, 74, "hint")
        consider(element.stateDescription, 90, 78, 70, "state")
        consider(element.resourceId, 86, 78, 70, "resource-id")
        consider(element.role, 60, 0, 0, "role")
        consider(element.className.substringAfterLast('.'), 56, 0, 0, "class")

        if (best < MINIMUM_SCORE) return null
        return ScreenElementCandidate(element, best, evidence.toList())
    }
}
