package com.sahab.assistant

/**
 * Merges Accessibility and local OCR text while suppressing line-level duplicates.
 * Accessibility order is preserved; OCR contributes only text not already represented.
 */
object ScreenTextFusion {
    fun merge(accessibilityText: String, ocrText: String, maxLines: Int = 200): String {
        val accepted = mutableListOf<String>()
        val normalized = mutableListOf<String>()

        fun append(source: String) {
            source.lineSequence()
                .map { it.replace(Regex("\\s+"), " ").trim() }
                .filter { it.isNotBlank() }
                .forEach { line ->
                    val key = normalize(line)
                    if (key.isBlank() || normalized.any { isDuplicate(key, it) }) return@forEach
                    accepted.add(line)
                    normalized.add(key)
                    if (accepted.size >= maxLines.coerceAtLeast(1)) return
                }
        }

        append(accessibilityText)
        if (accepted.size < maxLines.coerceAtLeast(1)) append(ocrText)
        return accepted.joinToString("\n")
    }

    private fun normalize(value: String): String =
        ArabicTextNormalizer.forMatching(value)
            .replace(Regex("[./:_@-]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun isDuplicate(candidate: String, existing: String): Boolean {
        if (candidate == existing) return true
        val shorter = minOf(candidate.length, existing.length)
        if (shorter >= 8 && (candidate.contains(existing) || existing.contains(candidate))) return true
        val left = candidate.split(' ').filter { it.length >= 2 }.toSet()
        val right = existing.split(' ').filter { it.length >= 2 }.toSet()
        if (left.size < 2 || right.size < 2) return false
        val union = left union right
        val intersection = left intersect right
        return union.isNotEmpty() && intersection.size.toFloat() / union.size >= 0.88f
    }
}
