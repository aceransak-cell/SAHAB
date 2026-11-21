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
            "افتح الموقع واقرا المقالة",
            "افتح الموقع واقرا المقاله",
            "افتح الموقع واقرأ المقال",
            "افتح الموقع واقرأ المقالة",
            "اقرا الموقع",
            "اقرا المقال",
            "اقرا المقالة",
            "اقرا المقاله",
            "اقرا هذا المقال",
            "اقرا هذه المقاله",
            "اقرا الصفحة ولخصها",
            "اقرا الصفحه ولخصها",
            "اقرا هذا ولخصه",
            "اقراه",
            "اقراها",
            "اقراها ولخصها",
            "اقرا المقال ولخصه",
            "اقرا المقالة ولخصها",
            "اقرا المقاله ولخصها",
            "لخص الموضوع",
            "لخصه",
            "لخصها",
            "اختصره",
            "اختصرها",
            "لخص لي الموضوع",
            "لخص لي هذا الموضوع",
            "لخص هذا الموضوع",
            "لخص المقال",
            "لخص لي المقال",
            "لخص المقالة",
            "لخص لي المقالة",
            "لخص هذه المقالة",
            "لخص هذا المقال",
            "لخص المقاله",
            "لخص لي المقاله",
            "لخص هذه المقاله",
            "لخص الصفحة",
            "لخص لي الصفحة",
            "لخص الصفحة الحاليه",
            "لخص الصفحه",
            "لخص لي الصفحه",
            "لخص محتوى الصفحة",
            "لخص محتوى المقال",
            "لخص ما في الصفحة",
            "اختصر الموضوع",
            "اختصر لي الموضوع",
            "اعمل ملخص للمقال",
            "اعمل ملخص للموضوع",
            "اعطني ملخص المقال",
            "اعطني ملخص المقالة",
            "اعطني ملخص الموضوع",
            "اعطني ملخص الصفحه",
            "اعطني الخلاصه",
            "ما خلاصة هذا المقال",
            "اقرا لي هذا المقال",
            "اقرا لي المقالة كاملة",
            "اقرا لي المقالة كامله",
            "اقرا لي المقاله كامله",
            "اقرا المقالة كاملة",
            "اقرا المقالة كامله",
            "اقرا المقاله كامله",
            "اقرا المقال بالكامل",
            "اقرا المقال كاملا",
            "اقراها بالكامل",
            "افتح الرابط واقراه",
            "افتح الرابط واقرا المقال",
            "اقرا الموقع حتى النهاية ثم لخصه",
            "اقرا الموقع حتى النهايه ثم لخصه",
            "اقرا المقال حتى النهاية ثم لخصه",
            "اقرا المقال حتى النهايه ثم لخصه",
            "read this article",
            "read the article",
            "read the full article",
            "read this page",
            "read and summarize",
            "read it and summarize",
            "summarize this",
            "summarize it",
            "read it",
            "read it fully",
            "summarize this page",
            "summarize the page",
            "summarize this article",
            "summarize the article",
            "summarize this topic"
        )
        val exactOrWrappedPhrase = phrases.any { rawPhrase ->
            val phrase = ArabicCommandVocabulary.normalize(rawPhrase)
            text == phrase || text.startsWith("$phrase ") || text.endsWith(" $phrase")
        }
        if (exactOrWrappedPhrase) return true

        val articleTarget = listOf(
            "المقال", "المقالة", "المقاله", "الموقع", "الصفحة", "الصفحه",
            "الموضوع", "هذا المقال", "هذه المقالة", "هذه المقاله"
        ).any(text::contains)
        val readVerb = Regex("(^|\\s)(اقرا|اقراه|اقراها|read)(\\s|$)").containsMatchIn(text)
        val summarizeVerb = Regex("(^|\\s)(لخص|اختصر|summarize)(\\s|$)").containsMatchIn(text)
        return articleTarget && (readVerb || summarizeVerb)
    }
}
