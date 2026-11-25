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

/** Pure policy separating Android gesture completion from dispatch queue acceptance. */
internal object AccessibilityGestureCompletionPolicy {
    fun classify(
        actionKind: UniversalInteractionAction,
        completionObserved: Boolean,
        gestureCompleted: Boolean
    ): ActionVerificationResult = VoiceTaskActionVerifier.classify(
        actionAccepted = !completionObserved || gestureCompleted,
        postconditionVerified = null,
        evidenceFresh = false,
        evidenceSource = ActionEvidenceSource.NONE,
        reasonCode = when {
            !completionObserved -> "ACCESSIBILITY_GESTURE_COMPLETION_TIMEOUT"
            !gestureCompleted -> "ACCESSIBILITY_GESTURE_CANCELLED"
            else -> "ACCESSIBILITY_GESTURE_COMPLETED_AWAITING_POSTCONDITION"
        },
        action = actionKind
    )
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
        if (!isCurrentService()) {
            callback(
                VoiceTaskActionVerifier.classify(
                    actionAccepted = false,
                    postconditionVerified = null,
                    evidenceFresh = false,
                    evidenceSource = ActionEvidenceSource.NONE,
                    reasonCode = "ACCESSIBILITY_SERVICE_UNAVAILABLE",
                    action = actionKind
                )
            )
            return
        }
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

    /**
     * Verifies gestures only after Android reports their actual completion.
     * A missing completion callback times out as ambiguous; it is not success.
     */
    fun verifyAsyncResult(
        actionKind: UniversalInteractionAction,
        delayMillis: Long,
        dispatch: (
            expectedPackage: String?,
            expectedScreenSignature: String,
            completion: (Boolean) -> Unit
        ) -> Unit,
        callback: (ActionVerificationResult) -> Unit,
        requireSamePackage: Boolean = false,
        completionTimeoutMillis: Long = 3_000L,
        expectedPackage: String? = null,
        expectedScreenSignature: String? = null
    ) {
        if (!isCurrentService()) {
            callback(
                VoiceTaskActionVerifier.classify(
                    false, null, false, ActionEvidenceSource.NONE,
                    "ACCESSIBILITY_SERVICE_UNAVAILABLE", actionKind
                )
            )
            return
        }
        val before = screenFingerprint()
        val beforePackage = currentPackage()
        if ((!expectedPackage.isNullOrBlank() && beforePackage != expectedPackage) ||
            (!expectedScreenSignature.isNullOrBlank() && before != expectedScreenSignature)
        ) {
            callback(
                VoiceTaskActionVerifier.classify(
                    actionAccepted = false,
                    postconditionVerified = null,
                    evidenceFresh = false,
                    evidenceSource = ActionEvidenceSource.NONE,
                    reasonCode = "ACCESSIBILITY_TARGET_PRECONDITION_CHANGED",
                    action = actionKind
                )
            )
            return
        }
        val completionHandled = java.util.concurrent.atomic.AtomicBoolean(false)
        val watchdog = Runnable {
            if (completionHandled.compareAndSet(false, true)) {
                callback(
                    AccessibilityGestureCompletionPolicy.classify(
                        actionKind = actionKind,
                        completionObserved = false,
                        gestureCompleted = false
                    )
                )
            }
        }
        handler.postDelayed(watchdog, completionTimeoutMillis.coerceIn(500L, 10_000L))
        try {
            dispatch(beforePackage, before) { completed ->
                if (!completionHandled.compareAndSet(false, true)) return@dispatch
                handler.removeCallbacks(watchdog)
                if (!completed) {
                    callback(
                        AccessibilityGestureCompletionPolicy.classify(
                            actionKind = actionKind,
                            completionObserved = true,
                            gestureCompleted = false
                        )
                    )
                    return@dispatch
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
                                changed -> "ACCESSIBILITY_GESTURE_AND_SCREEN_CHANGE_VERIFIED"
                                requireSamePackage && !samePackage -> "ACCESSIBILITY_PACKAGE_CHANGED"
                                else -> "ACCESSIBILITY_GESTURE_SCREEN_CHANGE_UNCONFIRMED"
                            },
                            action = actionKind
                        )
                    )
                }, delayMillis)
            }
        } catch (_: Exception) {
            if (completionHandled.compareAndSet(false, true)) {
                handler.removeCallbacks(watchdog)
                callback(
                    VoiceTaskActionVerifier.classify(
                        actionAccepted = false,
                        postconditionVerified = null,
                        evidenceFresh = false,
                        evidenceSource = ActionEvidenceSource.NONE,
                        reasonCode = "ACCESSIBILITY_GESTURE_DISPATCH_EXCEPTION",
                        action = actionKind
                    )
                )
            }
        }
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
