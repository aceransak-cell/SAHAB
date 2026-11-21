package com.sahab.assistant

/** Removes emoji grapheme sequences from spoken text without corrupting ordinary digits. */
internal object ArabicEmojiSanitizer {
    fun removeEmoji(value: String): String {
        val result = StringBuilder(value.length)
        var index = 0
        while (index < value.length) {
            val codePoint = value.codePointAt(index)
            val nextIndex = index + Character.charCount(codePoint)

            // Keycap emoji are built from ordinary digits/#/* plus an optional
            // variation selector and U+20E3. Remove the whole grapheme, not its digit.
            if (isKeycapBase(codePoint)) {
                var markerIndex = nextIndex
                if (markerIndex < value.length && value.codePointAt(markerIndex) == 0xFE0F) {
                    markerIndex += Character.charCount(0xFE0F)
                }
                if (markerIndex < value.length && value.codePointAt(markerIndex) == 0x20E3) {
                    index = markerIndex + Character.charCount(0x20E3)
                    continue
                }
            }

            if (isEmojiCodePoint(codePoint)) {
                index = nextIndex
                // Consume selectors, skin tones, tag characters and ZWJ-linked
                // emoji as one sequence so no fragments of a composite remain.
                while (index < value.length) {
                    val current = value.codePointAt(index)
                    // Skin-tone modifiers are consumed here as part of a preceding
                    // emoji sequence, and filtered below if encountered independently.
                    if (current == 0xFE0E || current == 0xFE0F ||
                        current in 0x1F3FB..0x1F3FF || current in 0xE0020..0xE007F) {
                        index += Character.charCount(current)
                        continue
                    }
                    if (current == 0x200D) {
                        index += Character.charCount(current)
                        if (index < value.length) {
                            val joined = value.codePointAt(index)
                            index += Character.charCount(joined)
                            continue
                        }
                    }
                    break
                }
                continue
            }

            // These are only meaningful as parts of emoji sequences.
            if (codePoint == 0x200D || codePoint == 0x20E3 ||
                codePoint in 0xFE00..0xFE0F || codePoint in 0xE0020..0xE007F ||
                codePoint in 0x1F3FB..0x1F3FF) {
                index = nextIndex
                continue
            }

            result.appendCodePoint(codePoint)
            index = nextIndex
        }
        return result.toString().replace(Regex("\\s+"), " ").trim()
    }

    private fun isKeycapBase(codePoint: Int): Boolean =
        codePoint in '0'.code..'9'.code || codePoint == '#'.code || codePoint == '*'.code

    private fun isEmojiCodePoint(codePoint: Int): Boolean =
        codePoint in 0x1F000..0x1FAFF ||
            codePoint in 0x1FC00..0x1FFFD ||
            codePoint in 0x2600..0x27BF ||
            codePoint in 0x2300..0x23FF ||
            codePoint in 0x1F1E6..0x1F1FF ||
            codePoint == 0x00A9 || codePoint == 0x00AE ||
            codePoint == 0x203C || codePoint == 0x2049 ||
            codePoint == 0x2122 || codePoint == 0x2139 ||
            codePoint == 0x3030 || codePoint == 0x303D ||
            codePoint == 0x3297 || codePoint == 0x3299

}
