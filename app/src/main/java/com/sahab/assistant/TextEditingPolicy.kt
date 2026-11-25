package com.sahab.assistant

/**
 * Pure text-edit transformations. All offsets are UTF-16 indices to match
 * Android AccessibilityNodeInfo text-selection arguments.
 */
object TextEditingPolicy {
    fun append(value: String, addition: String, maxLength: Int = 10_000): String? {
        val separator = if (value.isBlank() || value.endsWith(" ") || value.endsWith("\n")) "" else " "
        val result = value + separator + addition.trim()
        return result.takeIf { it.length <= maxLength.coerceAtLeast(0) }
    }

    fun deletePreviousWord(value: String, cursor: Int): String? {
        val end = cursor.coerceIn(0, value.length)
        if (end == 0) return null
        var start = end
        while (start > 0 && Character.isWhitespace(value.codePointBefore(start))) {
            start -= Character.charCount(value.codePointBefore(start))
        }
        val wordEnd = start
        while (start > 0 && isWordCodePoint(value.codePointBefore(start))) {
            start -= Character.charCount(value.codePointBefore(start))
        }
        if (start == wordEnd) {
            if (start == 0) return null
            start -= Character.charCount(value.codePointBefore(start))
        }
        return value.removeRange(start, end)
    }

    fun deleteSelection(value: String, selectionStart: Int, selectionEnd: Int): String? {
        val range = validSelection(value, selectionStart, selectionEnd) ?: return null
        if (range.first == range.second) return null
        return value.removeRange(range.first, range.second)
    }

    fun insertAtSelection(
        value: String,
        insertion: String,
        selectionStart: Int,
        selectionEnd: Int
    ): String? {
        val range = validSelection(value, selectionStart, selectionEnd) ?: return null
        return value.substring(0, range.first) + insertion + value.substring(range.second)
    }

    /**
     * Resolves the text strictly between two unique anchors. The anchor phrases
     * themselves are excluded from the selected range; repeated anchors are ambiguous.
     */
    fun resolveUniqueRange(value: String, startText: String, endText: String): Pair<Int, Int>? {
        if (startText.isBlank() || endText.isBlank()) return null
        val start = value.indexOf(startText, ignoreCase = true)
        if (start < 0 || value.indexOf(startText, start + startText.length, ignoreCase = true) >= 0) {
            return null
        }
        val endStart = value.indexOf(endText, start + startText.length, ignoreCase = true)
        if (endStart < 0 ||
            value.indexOf(endText, endStart + endText.length, ignoreCase = true) >= 0
        ) return null
        return (start + startText.length) to endStart
    }

    fun replaceUnique(value: String, oldText: String, newText: String): String? {
        if (oldText.isBlank()) return null
        val first = value.indexOf(oldText, ignoreCase = true)
        if (first < 0) return null
        val second = value.indexOf(oldText, first + oldText.length, ignoreCase = true)
        if (second >= 0) return null
        return value.substring(0, first) + newText + value.substring(first + oldText.length)
    }

    private fun validSelection(value: String, start: Int, end: Int): Pair<Int, Int>? {
        if (start < 0 || end < 0 || start > value.length || end > value.length) return null
        return minOf(start, end) to maxOf(start, end)
    }

    private fun isWordCodePoint(codePoint: Int): Boolean {
        val type = Character.getType(codePoint)
        return Character.isLetterOrDigit(codePoint) ||
            type == Character.NON_SPACING_MARK.toInt() ||
            type == Character.COMBINING_SPACING_MARK.toInt() ||
            type == Character.ENCLOSING_MARK.toInt() ||
            codePoint == '_'.code
    }
}

/**
 * Single-entry, process-memory-only undo record. It is never persisted and is
 * valid only while the same field still contains the exact edited value.
 */
object TextEditHistory {
    data class Entry(
        val packageName: String,
        val fieldIdentity: String,
        val before: String,
        val after: String,
        val beforeSelectionStart: Int,
        val beforeSelectionEnd: Int,
        val updatedAtMillis: Long
    )

    private const val MAX_AGE_MILLIS = 60_000L
    @Volatile private var latest: Entry? = null

    @Synchronized
    fun record(
        packageName: String,
        fieldIdentity: String,
        before: String,
        after: String,
        nowMillis: Long = System.currentTimeMillis(),
        beforeSelectionStart: Int = -1,
        beforeSelectionEnd: Int = -1
    ) {
        if (packageName.isBlank() || fieldIdentity.isBlank() || before == after) return
        latest = Entry(
            packageName, fieldIdentity, before, after,
            beforeSelectionStart, beforeSelectionEnd, nowMillis
        )
    }

    @Synchronized
    fun undoValue(
        packageName: String,
        fieldIdentity: String,
        currentValue: String,
        nowMillis: Long = System.currentTimeMillis()
    ): String? {
        val entry = latest ?: return null
        if (nowMillis < entry.updatedAtMillis ||
            nowMillis - entry.updatedAtMillis > MAX_AGE_MILLIS ||
            entry.packageName != packageName ||
            entry.fieldIdentity != fieldIdentity ||
            entry.after != currentValue
        ) {
            latest = null
            return null
        }
        return entry.before
    }

    @Synchronized
    fun undoEntry(
        packageName: String,
        fieldIdentity: String,
        currentValue: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Entry? {
        val entry = latest ?: return null
        if (nowMillis < entry.updatedAtMillis ||
            nowMillis - entry.updatedAtMillis > MAX_AGE_MILLIS ||
            entry.packageName != packageName ||
            entry.fieldIdentity != fieldIdentity ||
            entry.after != currentValue
        ) {
            latest = null
            return null
        }
        return entry
    }

    @Synchronized
    fun consume() {
        latest = null
    }

    @Synchronized
    fun clear() {
        latest = null
    }
}


/** Pure guard for restoring the exact pre-edit UTF-16 selection. */
object TextEditHistoryPolicy {
    fun isSelectionRestorable(text: String, start: Int, end: Int): Boolean =
        start in 0..text.length && end in 0..text.length
}
