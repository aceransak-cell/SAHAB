package com.sahab.assistant

/**
 * Recognizes natural-language requests to read and summarize the current web article.
 * Context resolution (current browser page versus a missing URL) belongs to the executor.
 */
internal object ArticleReadingCommandParser {

    fun isReadAndSummarizeRequest(raw: String): Boolean {
        val text = ArabicCommandVocabulary.normalize(raw)
        if (text.isBlank()) return false

        val phrases = listOf(
            "افتح الموقع واقراه",
            "افتح الموقع واقرا",
            "افتح الموقع واقرأه",
            "افتح الموقع واقرا المقال",
            "افتح الموقع واقرا المقاله",
            "افتح الموقع واقرأ المقال",
            "افتح الموقع واقرأ المقالة",
            "اقرا الموقع",
            "اقرا المقال",
            "اقرا المقاله",
            "اقرا هذا المقال",
            "اقرا هذه المقاله",
            "اقرا الصفحة ولخصها",
            "اقرا الصفحه ولخصها",
            "اقرا هذا ولخصه",
            "اقراها ولخصها",
            "اقرا المقال ولخصه",
            "اقرا المقاله ولخصها",
            "لخص الموضوع",
            "لخص لي الموضوع",
            "لخص المقال",
            "لخص المقاله",
            "لخص الصفحة",
            "لخص الصفحه",
            "اعطني ملخص المقال",
            "اعطني ملخص الموضوع",
            "اعطني ملخص الصفحه",
            "اقرا الموقع حتى النهايه ثم لخصه",
            "اقرا المقال حتى النهايه ثم لخصه",
            "read this article",
            "read the article",
            "read the full article",
            "read this page",
            "summarize this page",
            "summarize the page",
            "summarize this article",
            "summarize the article",
            "summarize this topic"
        )
        return phrases.any { rawPhrase ->
            val phrase = ArabicCommandVocabulary.normalize(rawPhrase)
            text == phrase || text.startsWith("$phrase ") || text.endsWith(" $phrase")
        }
    }
}
