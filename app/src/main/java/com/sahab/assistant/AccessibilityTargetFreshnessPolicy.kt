package com.sahab.assistant

/**
 * Fail-closed gate for the final dispatch boundary of a resolved accessibility
 * target. This policy deliberately contains no Android framework objects.
 */
internal object AccessibilityTargetFreshnessPolicy {
    fun canDispatch(
        refreshSucceeded: Boolean,
        expectedPackage: String?,
        currentPackage: String?,
        expectedWindow: Int,
        currentWindow: Int,
        expectedScreenSignature: String?,
        currentScreenSignature: String?,
        visible: Boolean,
        enabled: Boolean,
        password: Boolean,
        identityMatches: Boolean
    ): Boolean =
        refreshSucceeded &&
            !expectedPackage.isNullOrBlank() &&
            expectedPackage == currentPackage &&
            expectedWindow >= 0 &&
            expectedWindow == currentWindow &&
            !expectedScreenSignature.isNullOrBlank() &&
            expectedScreenSignature == currentScreenSignature &&
            visible &&
            enabled &&
            !password &&
            identityMatches
}
