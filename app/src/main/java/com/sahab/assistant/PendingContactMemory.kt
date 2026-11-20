package com.sahab.assistant

/**
 * Temporary contact disambiguation state. Names and phone numbers stay in
 * process memory and are discarded after five minutes or explicit selection.
 */
object PendingContactMemory {
    private const val MAX_AGE_MILLIS = 5L * 60L * 1000L

    private data class Snapshot(
        val matches: List<SahabContactMatch>,
        val updatedAtMillis: Long
    )

    @Volatile private var latest: Snapshot? = null

    @Synchronized
    fun store(matches: List<SahabContactMatch>, nowMillis: Long = System.currentTimeMillis()) {
        latest = matches.take(10).takeIf { it.isNotEmpty() }?.let {
            Snapshot(it.toList(), nowMillis)
        }
    }

    @Synchronized
    fun get(index: Int, nowMillis: Long = System.currentTimeMillis()): SahabContactMatch? {
        val snapshot = latest ?: return null
        if (nowMillis < snapshot.updatedAtMillis ||
            nowMillis - snapshot.updatedAtMillis > MAX_AGE_MILLIS
        ) {
            latest = null
            return null
        }
        return snapshot.matches.getOrNull(index)
    }

    @Synchronized
    fun clear() {
        latest = null
    }
}
