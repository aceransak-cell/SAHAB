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

    /**
     * Waits for a caller-defined UI postcondition, requiring repeated samples
     * from the same screen before reporting success. Package, generation, and
     * service lifecycle changes terminate the wait as ambiguous; no action is
     * retried and no UI text is retained by this verifier.
     */
    fun verifyUntil(
        actionKind: UniversalInteractionAction,
        timeoutMillis: Long = 2_500L,
        pollIntervalMillis: Long = 120L,
        requiredStableSamples: Int = 2,
        expectedPackage: String? = null,
        expectedGeneration: Long? = null,
        currentGeneration: () -> Long? = { null },
        observeCondition: () -> Boolean?,
        callback: (ActionVerificationResult) -> Unit
    ) {
        if (!isCurrentService()) {
            callback(VoiceTaskActionVerifier.classify(
                false, null, false, ActionEvidenceSource.NONE,
                "ACCESSIBILITY_SERVICE_UNAVAILABLE", actionKind
            ))
            return
        }
        val initialPackage = currentPackage()
        val initialGeneration = currentGeneration()
        if ((!expectedPackage.isNullOrBlank() && initialPackage != expectedPackage) ||
            (expectedGeneration != null && initialGeneration != expectedGeneration)
        ) {
            callback(VoiceTaskActionVerifier.classify(
                false, null, false, ActionEvidenceSource.NONE,
                "ACCESSIBILITY_POSTCONDITION_PRECONDITION_CHANGED", actionKind
            ))
            return
        }

        val deadline = android.os.SystemClock.uptimeMillis() +
            timeoutMillis.coerceIn(250L, 10_000L)
        val stableRequired = requiredStableSamples.coerceIn(1, 5)
        val interval = pollIntervalMillis.coerceIn(50L, 500L)
        val finished = java.util.concurrent.atomic.AtomicBoolean(false)
        var progress = AccessibilityPostconditionProgress(0, null)
        val poll = object : Runnable {
            override fun run() {
                if (finished.get()) return
                if (!isCurrentService()) {
                    finish(VoiceTaskActionVerifier.classify(
                        true, null, false, ActionEvidenceSource.NONE,
                        "ACCESSIBILITY_SERVICE_LIFECYCLE_CHANGED", actionKind
                    ))
                    return
                }
                val observedPackage = currentPackage()
                val observedGeneration = currentGeneration()
                if ((!initialPackage.isNullOrBlank() && observedPackage != initialPackage) ||
                    (!expectedPackage.isNullOrBlank() && observedPackage != expectedPackage) ||
                    (initialGeneration != null && observedGeneration != initialGeneration) ||
                    (expectedGeneration != null && observedGeneration != expectedGeneration)
                ) {
                    finish(VoiceTaskActionVerifier.classify(
                        true, null, false, ActionEvidenceSource.NONE,
                        "ACCESSIBILITY_POSTCONDITION_CONTEXT_CHANGED", actionKind
                    ))
                    return
                }

                val condition = try {
                    observeCondition()
                } catch (_: Exception) {
                    null
                }
                val signature = screenFingerprint()
                progress = AccessibilityPostconditionWaitPolicy.advance(
                    progress,
                    AccessibilityPostconditionSample(
                        packageName = observedPackage,
                        screenSignature = signature,
                        generation = observedGeneration,
                        conditionMet = condition == true
                    )
                )
                if (condition == true &&
                    AccessibilityPostconditionWaitPolicy.isReady(progress, stableRequired)
                ) {
                    finish(VoiceTaskActionVerifier.classify(
                        true, true, true, ActionEvidenceSource.SCREEN_SIGNATURE,
                        "ACCESSIBILITY_POSTCONDITION_STABLE", actionKind
                    ))
                    return
                }
                if (android.os.SystemClock.uptimeMillis() >= deadline) {
                    finish(VoiceTaskActionVerifier.classify(
                        true, null, false, ActionEvidenceSource.NONE,
                        if (condition == null) "ACCESSIBILITY_POSTCONDITION_UNAVAILABLE"
                        else "ACCESSIBILITY_POSTCONDITION_TIMEOUT",
                        actionKind
                    ))
                    return
                }
                handler.postDelayed(this, interval)
            }
        }
        fun complete(result: ActionVerificationResult) {
            if (finished.compareAndSet(false, true)) callback(result)
        }
        // Local helper is captured by the polling runnable through this holder.
        lateinit var finish: (ActionVerificationResult) -> Unit
        finish = ::complete
        handler.post(poll)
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
