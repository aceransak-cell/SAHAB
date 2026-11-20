package com.sahab.assistant

/**
 * Conservative semantic target matcher shared by tap, long-press and drag.
 * It intentionally uses deterministic matching rather than speculative AI.
 */
object ScreenTargetMatcher {
    data class Candidate(
        val label: String,
        val identity: String,
        val role: String = "",
        val visible: Boolean = true,
        val enabled: Boolean = true
    )

    data class Selection(val index: Int, val score: Int)

    fun resolve(query: String, candidates: List<Candidate>): Selection? {
        val wanted = normalize(query)
        if (wanted.length < 2) return null

        val ranked = candidates.mapIndexedNotNull { index, candidate ->
            if (!candidate.visible || !candidate.enabled || candidate.identity.isBlank()) {
                return@mapIndexedNotNull null
            }
            val label = normalize(candidate.label)
            if (label.isBlank()) return@mapIndexedNotNull null
            val score = score(wanted, label, candidate.role)
            if (score < MIN_SCORE) null else Triple(index, score, candidate.identity)
        }

        // Multiple accessibility descendants can describe the same clickable row.
        // Collapse only identical bounds/identity, never distinct on-screen targets.
        val unique = ranked.groupBy { it.third }.values.map { sameTarget ->
            sameTarget.maxBy { it.second }
        }
        if (unique.isEmpty()) return null
        val ordered = unique.sortedByDescending { it.second }
        val best = ordered.first()
        val runnerUp = ordered.getOrNull(1)
        if (runnerUp != null && best.second - runnerUp.second < MIN_SCORE_GAP) return null
        return Selection(best.first, best.second)
    }

    private fun score(query: String, label: String, role: String): Int {
        if (label == query) return 100
        if (label.startsWith(query) || label.endsWith(query)) return 86
        if (label.contains(query)) return 78

        val queryTokens = query.split(' ').filter { it.length >= 2 }.toSet()
        val labelTokens = label.split(' ').filter { it.length >= 2 }.toSet()
        if (queryTokens.isEmpty() || labelTokens.isEmpty()) return 0
        val coverage = queryTokens.count { it in labelTokens }.toFloat() / queryTokens.size
        if (coverage < 0.75f) return 0
        val roleBonus = if (role.contains("button", true) || role.contains("clickable", true)) 3 else 0
        return (68 + (coverage * 8).toInt() + roleBonus).coerceAtMost(79)
    }

    private fun normalize(value: String): String =
        ArabicTextNormalizer.forMatching(value)
            .replace(Regex("[./:_@-]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    private const val MIN_SCORE = 70
    private const val MIN_SCORE_GAP = 12
}
