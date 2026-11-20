package com.sahab.assistant

import java.security.MessageDigest

/**
 * Short-lived process guard for repeated irreversible actions.
 * Only a SHA-256 fingerprint is retained; payloads are never stored.
 */
object RecentActionGuard {
    private var lastFingerprint: String? = null
    private var lastAcceptedAtMillis: Long = Long.MIN_VALUE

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
        val elapsed = nowMillis - lastAcceptedAtMillis
        if (fingerprint == lastFingerprint && nowMillis >= lastAcceptedAtMillis &&
            elapsed in 0..windowMillis
        ) return false
        lastFingerprint = fingerprint
        lastAcceptedAtMillis = nowMillis
        return true
    }

    @Synchronized
    fun clear() {
        lastFingerprint = null
        lastAcceptedAtMillis = Long.MIN_VALUE
    }
}
