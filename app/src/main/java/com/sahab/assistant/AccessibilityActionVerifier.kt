package com.sahab.assistant

import android.os.Handler

/**
 * Verifies asynchronous accessibility actions by comparing the visible-screen signature.
 */
internal object AccessibilityActionEvidencePolicy {
    fun isVerifiedScreenChange(
        beforeSignature: String?,
        afterSignature: String?,
        beforePackage: String?,
        afterPackage: String?,
        requireSamePackage: Boolean
    ): Boolean {
        if (beforeSignature.isNullOrBlank() || afterSignature.isNullOrBlank() ||
            beforeSignature == afterSignature
        ) return false
        if (!requireSamePackage) return true
        return !beforePackage.isNullOrBlank() && beforePackage == afterPackage
    }
}

/**
 * Verifies asynchronous accessibility actions by comparing fresh screen
 * signatures. Element-local gestures additionally require the app package to
 * remain unchanged; global navigation may legitimately change packages.
 */
internal class AccessibilityActionVerifier(
    private val handler: Handler,
    private val screenFingerprint: () -> String,
    private val currentPackage: () -> String? = { null }
) {

    fun verify(
        delayMillis: Long,
        action: () -> Boolean,
        callback: (accepted: Boolean, changed: Boolean) -> Unit,
        requireSamePackage: Boolean = false
    ) {
        val before = screenFingerprint()
        val beforePackage = currentPackage()
        if (!action()) {
            callback(false, false)
            return
        }
        handler.postDelayed({
            val after = screenFingerprint()
            val afterPackage = currentPackage()
            val changed = AccessibilityActionEvidencePolicy.isVerifiedScreenChange(
                beforeSignature = before,
                afterSignature = after,
                beforePackage = beforePackage,
                afterPackage = afterPackage,
                requireSamePackage = requireSamePackage
            )
            callback(true, changed)
        }, delayMillis)
    }
}
