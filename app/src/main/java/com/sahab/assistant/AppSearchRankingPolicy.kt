package com.sahab.assistant

/**
 * Deterministic ranking for installed-app labels and package identifiers.
 * Fuzzy matching is a final fallback and never outranks exact/native matches.
 */
internal object AppSearchRankingPolicy {
    fun score(
        label: String,
        packageName: String,
        query: String,
        aliasLabel: String? = null
    ): Int {
        if (query.isBlank()) return 0
        val normalizedLabel = AppCatalog.normalize(label)
        val normalizedPackage = AppCatalog.normalize(packageName)
        val normalizedQuery = AppCatalog.normalize(query)
        if (normalizedQuery.isBlank()) return 0

        val compactQuery = normalizedQuery.replace(" ", "")
        val compactLabel = normalizedLabel.replace(" ", "")
        val compactPackage = normalizedPackage.replace(" ", "")
        val queryTokens = normalizedQuery.split(" ").filter { it.isNotBlank() }
        val labelTokens = normalizedLabel.split(" ").filter { it.isNotBlank() }
        val packageTokens = normalizedPackage.split(" ").filter { it.isNotBlank() }

        val deterministic = when {
            normalizedLabel == normalizedQuery || normalizedPackage == normalizedQuery -> 120
            aliasLabel != null && normalizedLabel == AppCatalog.normalize(aliasLabel) -> 118
            compactLabel == compactQuery || compactPackage.endsWith(compactQuery) -> 112
            normalizedLabel.startsWith(normalizedQuery) -> 100
            queryTokens.size > 1 && queryTokens.all { it in labelTokens } -> 96
            queryTokens.size > 1 && queryTokens.all { it in packageTokens } -> 90
            normalizedLabel.contains(normalizedQuery) -> 82
            normalizedPackage.endsWith(" $normalizedQuery") -> 78
            normalizedPackage.contains(normalizedQuery) -> if (normalizedQuery.length >= 4) 68 else 0
            normalizedQuery.length >= 4 && compactLabel.contains(compactQuery) -> 62
            else -> 0
        }
        if (deterministic > 0) return deterministic

        // Typo tolerance is intentionally limited to short, single-token names.
        // This avoids fuzzy-matching arbitrary multi-word commands into apps.
        if (queryTokens.size != 1 || compactQuery.length !in 4..32) return 0

        val labelSimilarity = similarity(compactQuery, compactLabel)
        val packageLeaf = normalizedPackage.substringAfterLast('.').replace(" ", "")
        val packageSimilarity = similarity(compactQuery, packageLeaf)
        val bestSimilarity = maxOf(labelSimilarity, packageSimilarity)
        if (bestSimilarity < MIN_FUZZY_SIMILARITY) return 0

        // 70..77: useful for a minor speech/transcription typo, always below
        // exact, prefix, token and substring matches.
        return 70 + (bestSimilarity * 7f).toInt().coerceIn(0, 7)
    }

    private const val MIN_FUZZY_SIMILARITY = 0.78f

    private fun similarity(left: String, right: String): Float {
        if (left.isEmpty() || right.isEmpty()) return 0f
        if (left == right) return 1f
        // Bound work for speech input and unexpectedly long package labels.
        if (left.length > 32 || right.length > 48) return 0f
        val distance = levenshtein(left, right)
        return 1f - distance.toFloat() / maxOf(left.length, right.length)
    }

    private fun levenshtein(left: String, right: String): Int {
        var previous = IntArray(right.length + 1) { it }
        var current = IntArray(right.length + 1)
        for (i in left.indices) {
            current[0] = i + 1
            for (j in right.indices) {
                val substitution = previous[j] + if (left[i] == right[j]) 0 else 1
                current[j + 1] = minOf(
                    previous[j + 1] + 1,
                    current[j] + 1,
                    substitution
                )
            }
            val swap = previous
            previous = current
            current = swap
        }
        return previous[right.length]
    }
}
