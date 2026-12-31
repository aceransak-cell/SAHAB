package com.sahab.assistant

/**
 * Chooses the Readability result unless it loses too much of the existing
 * semantic extractor's candidate text. The legacy path remains a safety net
 * for pages whose structure Readability cannot parse reliably.
 */
internal object ArticleExtractionPolicy {
    private const val MIN_ARTICLE_CHARACTERS = 240
    private const val MIN_READABILITY_RETENTION_NUMERATOR = 6L
    private const val MIN_READABILITY_RETENTION_DENOMINATOR = 10L

    fun selectText(readabilityText: String?, fallbackText: String?): String? {
        val readability = readabilityText
            ?.trim()
            ?.takeIf { it.length >= MIN_ARTICLE_CHARACTERS }
        val fallback = fallbackText
            ?.trim()
            ?.takeIf { it.length >= MIN_ARTICLE_CHARACTERS }

        return when {
            readability == null -> fallback
            fallback == null -> readability
            readability.length.toLong() * MIN_READABILITY_RETENTION_DENOMINATOR >=
                fallback.length.toLong() * MIN_READABILITY_RETENTION_NUMERATOR -> readability
            else -> fallback
        }
    }
}
