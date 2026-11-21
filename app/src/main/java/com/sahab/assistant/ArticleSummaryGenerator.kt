package com.sahab.assistant

import java.text.Normalizer
import java.util.Locale

/**
 * Offline extractive baseline. It selects source sentences; it does not invent
 * paraphrases or claim to be a generative language model.
 */
internal object ArticleSummaryGenerator {
    data class Result(
        val points: List<String>,
        val conclusion: String,
        val wordCount: Int
    )

    private val stopWords = setOf(
        "من", "في", "على", "الى", "إلى", "عن", "مع", "هذا", "هذه", "ذلك", "تلك",
        "هو", "هي", "هم", "هن", "كان", "كانت", "يكون", "تكون", "قد", "ما", "لا",
        "لم", "لن", "ان", "أن", "إن", "او", "أو", "ثم", "كما", "لكن", "بين",
        "بعد", "قبل", "كل", "بعض", "أي", "اي", "وهو", "وهي", "التي", "الذي",
        "the", "a", "an", "and", "or", "but", "to", "of", "in", "on", "for",
        "with", "by", "from", "as", "is", "are", "was", "were", "be", "this",
        "that", "it", "its", "at", "after", "before", "into", "than"
    )

    fun summarize(title: String, articleText: String, maxPoints: Int = 5): Result? {
        val normalized = articleText
            .replace('\u00a0', ' ')
            .replace(Regex("[\\t ]+"), " ")
            .replace(Regex("\\n{3,}"), "\\n\\n")
            .trim()
        if (normalized.length < 350) return null

        val words = tokens(normalized)
        if (words.size < 80) return null

        val sentences = normalized
            .split(Regex("(?<=[.!؟?])\\s+|\\n+"))
            .map { it.trim() }
            .filter { sentence -> tokens(sentence).size >= 7 && sentence.length >= 45 }
            .distinct()
        if (sentences.size < 3) return null

        val frequencies = mutableMapOf<String, Int>()
        words.forEach { word ->
            if (word !in stopWords) frequencies[word] = (frequencies[word] ?: 0) + 1
        }
        val titleWords = tokens(title).filter { it !in stopWords }.toSet()

        val ranked = sentences.mapIndexed { index, sentence ->
            val sentenceWords = tokens(sentence).filter { it !in stopWords }
            val frequencyScore = sentenceWords.sumOf { (frequencies[it] ?: 0).toDouble() } /
                sentenceWords.size.coerceAtLeast(1)
            val titleScore = sentenceWords.count { it in titleWords } * 1.8
            val positionBoost = if (index < 2) 0.35 else 0.0
            Triple(index, sentence, frequencyScore + titleScore + positionBoost)
        }.sortedByDescending { it.third }

        val selected = ranked.take(maxPoints.coerceIn(3, 7)).sortedBy { it.first }
        if (selected.size < 3) return null

        val lastParagraph = normalized.split(Regex("\\n\\s*\\n"))
            .lastOrNull()
            .orEmpty()
            .split(Regex("(?<=[.!؟?])\\s+"))
            .lastOrNull()
            ?.trim()
            .orEmpty()
        val conclusion = if (tokens(lastParagraph).size >= 8 && lastParagraph.length >= 45) {
            lastParagraph
        } else {
            ranked.first().second
        }

        return Result(
            points = selected.map { it.second },
            conclusion = conclusion,
            wordCount = words.size
        )
    }

    private fun tokens(value: String): List<String> {
        val folded = Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFKC)
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ى', 'ي')
        return Regex("[\\p{L}\\p{N}]{2,}")
            .findAll(folded)
            .map { it.value }
            .toList()
    }
}
