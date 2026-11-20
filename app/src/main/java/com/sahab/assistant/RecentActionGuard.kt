package com.sahab.assistant

import java.security.MessageDigest

/**
 * Short-lived process guard for repeated irreversible actions.
 * Only SHA-256 fingerprints are retained; action payloads are never stored.
 */
object RecentActionGuard {
    private const val MAX_ENTRIES = 16
    private val recent = LinkedHashMap<String, Long>()

    @Synchronized
    fun allow(
        actionKey: String,
        nowMillis: Long = System.currentTimeMillis(),
        windowMillis: Long = 3_500L
    ): Boolean {
        if (actionKey.isBlank() || windowMillis < 0L) return false
        val fingerprint = MessageDigest.getInstance("SHA-256")
            .digest(actionKey.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

        val expired = recent.filterValues { acceptedAt ->
            nowMillis < acceptedAt || nowMillis - acceptedAt > windowMillis
        }.keys
        expired.forEach(recent::remove)

        val previous = recent[fingerprint]
        if (previous != null && nowMillis >= previous &&
            nowMillis - previous <= windowMillis
        ) return false

        recent[fingerprint] = nowMillis
        while (recent.size > MAX_ENTRIES) {
            recent.remove(recent.keys.first())
        }
        return true
    }

    @Synchronized
    fun clear() {
        recent.clear()
    }
}
