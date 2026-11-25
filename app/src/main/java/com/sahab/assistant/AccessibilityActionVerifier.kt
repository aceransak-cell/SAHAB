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
 * Produces one typed result for delayed screen actions. A dispatch acceptance
 * without fresh postcondition evidence remains AMBIGUOUS and is never success.
 */
internal class AccessibilityActionVerifier(
    private val handler: Handler,
    private val screenFingerprint: () -> String,
    private val currentPackage: () -> String? = { null },
    private val isCurrentService: () -> Boolean = { true }
) {

    fun verifyResult(
        actionKind: UniversalInteractionAction,
        delayMillis: Long,
        action: () -> Boolean,
        callback: (ActionVerificationResult) -> Unit,
        requireSamePackage: Boolean = false
    ) {
        val before = screenFingerprint()
        val beforePackage = currentPackage()
        if (!action()) {
            callback(
                VoiceTaskActionVerifier.classify(
                    actionAccepted = false,
                    postconditionVerified = null,
                    evidenceFresh = false,
                    evidenceSource = ActionEvidenceSource.NONE,
                    reasonCode = "ACCESSIBILITY_ACTION_REJECTED",
                    action = actionKind
                )
            )
            return
        }
        handler.postDelayed({
            if (!isCurrentService()) {
                callback(
                    VoiceTaskActionVerifier.classify(
                        actionAccepted = true,
                        postconditionVerified = null,
                        evidenceFresh = false,
                        evidenceSource = ActionEvidenceSource.NONE,
                        reasonCode = "ACCESSIBILITY_SERVICE_LIFECYCLE_CHANGED",
                        action = actionKind
                    )
                )
                return@postDelayed
            }
            val after = screenFingerprint()
            val afterPackage = currentPackage()
            val samePackage = !beforePackage.isNullOrBlank() &&
                beforePackage == afterPackage
            val changed = AccessibilityActionEvidencePolicy.isVerifiedScreenChange(
                beforeSignature = before,
                afterSignature = after,
                beforePackage = beforePackage,
                afterPackage = afterPackage,
                requireSamePackage = requireSamePackage
            )
            val evidenceFresh = !before.isNullOrBlank() && !after.isNullOrBlank() &&
                (!requireSamePackage || samePackage)
            callback(
                VoiceTaskActionVerifier.classify(
                    actionAccepted = true,
                    postconditionVerified = if (changed) true else null,
                    evidenceFresh = evidenceFresh,
                    evidenceSource = ActionEvidenceSource.SCREEN_SIGNATURE,
                    reasonCode = when {
                        changed -> "ACCESSIBILITY_SCREEN_CHANGE_VERIFIED"
                        requireSamePackage && !samePackage -> "ACCESSIBILITY_PACKAGE_CHANGED"
                        else -> "ACCESSIBILITY_SCREEN_CHANGE_UNCONFIRMED"
                    },
                    action = actionKind
                )
            )
        }, delayMillis)
    }

    /** Compatibility adapter for existing callbacks while callers migrate. */
    fun verify(
        delayMillis: Long,
        action: () -> Boolean,
        callback: (accepted: Boolean, changed: Boolean) -> Unit,
        requireSamePackage: Boolean = false,
        actionKind: UniversalInteractionAction = UniversalInteractionAction.NAVIGATE
    ) {
        verifyResult(
            actionKind = actionKind,
            delayMillis = delayMillis,
            action = action,
            callback = { result ->
                callback(result.actionAccepted, result.isVerifiedSuccess)
            },
            requireSamePackage = requireSamePackage
        )
    }
}
