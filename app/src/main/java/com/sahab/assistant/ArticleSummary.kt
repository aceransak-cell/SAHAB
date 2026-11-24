package com.sahab.assistant

/**
 * Persisted summary metadata only. The full article body is intentionally not stored.
 */
internal data class ArticleSummary(
    val id: String,
    val title: String,
    val sourceUrl: String,
    val points: List<String>,
    val conclusion: String,
    val createdAtMillis: Long,
    val sourceWordCount: Int,
    val readingComplete: Boolean,
    val summaryText: String = ""
)
