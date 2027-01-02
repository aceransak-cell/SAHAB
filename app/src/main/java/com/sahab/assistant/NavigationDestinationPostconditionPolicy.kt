package com.sahab.assistant

/**
 * Minimal destination evidence for global navigation actions.
 *
 * The snapshot intentionally excludes screen text. A screen signature is a
 * one-way digest produced by ScreenFingerprint, not retained UI content.
 */
internal data class NavigationDestinationSnapshot(
    val packageName: String,
    val windowId: Int,
    val windowType: Int,
    val isActive: Boolean,
    val isFocused: Boolean,
    val screenSignature: String
)

internal object NavigationDestinationPostconditionPolicy {
    fun isReached(
        action: SahabCommand.Navigation,
        before: NavigationDestinationSnapshot?,
        after: NavigationDestinationSnapshot?,
        expectedHomePackage: String?,
        expectedRecentsPackage: String? = null
    ): Boolean {
        after ?: return false
        if (after.packageName.isBlank() || after.screenSignature.isBlank()) return false
        if (!after.isActive && !after.isFocused) return false

        return when (action) {
            SahabCommand.Navigation.HOME ->
                !expectedHomePackage.isNullOrBlank() &&
                    after.packageName == expectedHomePackage &&
                    after.windowType == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION

            SahabCommand.Navigation.BACK ->
                before != null && hasDestinationChanged(before, after)

            SahabCommand.Navigation.RECENTS ->
                before != null &&
                    !expectedRecentsPackage.isNullOrBlank() &&
                    after.packageName == expectedRecentsPackage &&
                    after.windowType == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION &&
                    // The overview surface has its own screen signature. If the
                    // signature is unchanged we have no evidence that the recents
                    // destination was actually reached rather than merely
                    // announced by an overlay in the previous screen.
                    before.screenSignature != after.screenSignature &&
                    hasDestinationChanged(before, after)
        }
    }

    private fun hasDestinationChanged(
        before: NavigationDestinationSnapshot,
        after: NavigationDestinationSnapshot
    ): Boolean =
        before.packageName != after.packageName ||
            before.windowId != after.windowId ||
            before.windowType != after.windowType ||
            before.screenSignature != after.screenSignature
}
