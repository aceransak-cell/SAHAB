package com.sahab.assistant

import android.os.Handler

/**
 * Verifies asynchronous accessibility actions by comparing the visible-screen signature.
 */
internal class AccessibilityActionVerifier(
    private val handler: Handler,
    private val screenFingerprint: () -> String
) {

    fun verify(
        delayMillis: Long,
        action: () -> Boolean,
        callback: (accepted: Boolean, changed: Boolean) -> Unit
    ) {
        val before = screenFingerprint()
        if (!action()) {
            callback(false, false)
            return
        }
        handler.postDelayed({
            val after = screenFingerprint()
            callback(
                true,
                before.isNotBlank() && after.isNotBlank() && before != after
            )
        }, delayMillis)
    }
}
