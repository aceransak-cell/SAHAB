package com.sahab.assistant

import android.view.accessibility.AccessibilityWindowInfo
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationDestinationPostconditionPolicyTest {
    private fun snapshot(
        packageName: String = "example.app",
        windowId: Int = 7,
        windowType: Int = AccessibilityWindowInfo.TYPE_APPLICATION,
        isActive: Boolean = true,
        isFocused: Boolean = true,
        screenSignature: String = "screen-a"
    ) = NavigationDestinationSnapshot(
        packageName, windowId, windowType, isActive, isFocused, screenSignature
    )

    @Test
    fun homeRequiresTheResolvedLauncherPackage() {
        assertTrue(NavigationDestinationPostconditionPolicy.isReached(
            SahabCommand.Navigation.HOME,
            snapshot(),
            snapshot(packageName = "com.example.launcher", screenSignature = "home"),
            expectedHomePackage = "com.example.launcher"
        ))
        assertFalse(NavigationDestinationPostconditionPolicy.isReached(
            SahabCommand.Navigation.HOME,
            snapshot(),
            snapshot(packageName = "com.android.systemui", screenSignature = "other"),
            expectedHomePackage = "com.example.launcher"
        ))
        assertFalse(NavigationDestinationPostconditionPolicy.isReached(
            SahabCommand.Navigation.HOME,
            snapshot(),
            snapshot(packageName = "com.example.launcher", windowType = 2),
            expectedHomePackage = "com.example.launcher"
        ))
    }

    @Test
    fun backRequiresAChangedFreshDestination() {
        val before = snapshot()
        assertTrue(NavigationDestinationPostconditionPolicy.isReached(
            SahabCommand.Navigation.BACK,
            before,
            snapshot(screenSignature = "previous-screen"),
            expectedHomePackage = null
        ))
        assertFalse(NavigationDestinationPostconditionPolicy.isReached(
            SahabCommand.Navigation.BACK,
            before,
            snapshot(),
            expectedHomePackage = null
        ))
        assertFalse(NavigationDestinationPostconditionPolicy.isReached(
            SahabCommand.Navigation.BACK,
            null,
            snapshot(screenSignature = "previous-screen"),
            expectedHomePackage = null
        ))
    }

    @Test
    fun recentsRequiresTheConfiguredOverviewPackageAndChangedDestination() {
        val before = snapshot()
        assertTrue(NavigationDestinationPostconditionPolicy.isReached(
            SahabCommand.Navigation.RECENTS,
            before,
            snapshot(packageName = "com.android.systemui", screenSignature = "overview"),
            expectedHomePackage = null,
            expectedRecentsPackage = "com.android.systemui"
        ))
        assertTrue(NavigationDestinationPostconditionPolicy.isReached(
            SahabCommand.Navigation.RECENTS,
            before,
            snapshot(packageName = "com.android.launcher3", screenSignature = "overview"),
            expectedHomePackage = null,
            expectedRecentsPackage = "com.android.launcher3"
        ))
        assertFalse(NavigationDestinationPostconditionPolicy.isReached(
            SahabCommand.Navigation.RECENTS,
            before,
            snapshot(packageName = "com.android.launcher3", screenSignature = "overview"),
            expectedHomePackage = null,
            expectedRecentsPackage = "com.android.systemui"
        ))
        assertFalse(NavigationDestinationPostconditionPolicy.isReached(
            SahabCommand.Navigation.RECENTS,
            before,
            snapshot(packageName = "com.android.systemui", screenSignature = "screen-a"),
            expectedHomePackage = null,
            expectedRecentsPackage = "com.android.systemui"
        ))
        assertFalse(NavigationDestinationPostconditionPolicy.isReached(
            SahabCommand.Navigation.RECENTS,
            before,
            snapshot(packageName = "com.android.systemui", windowType = 2, screenSignature = "overview"),
            expectedHomePackage = null,
            expectedRecentsPackage = "com.android.systemui"
        ))
        assertFalse(NavigationDestinationPostconditionPolicy.isReached(
            SahabCommand.Navigation.RECENTS,
            before,
            snapshot(packageName = "com.android.systemui", screenSignature = "overview"),
            expectedHomePackage = null
        ))
    }

    @Test
    fun rejectsMissingOrUnfocusedDestinationEvidence() {
        assertFalse(NavigationDestinationPostconditionPolicy.isReached(
            SahabCommand.Navigation.BACK,
            snapshot(),
            null,
            expectedHomePackage = null
        ))
        assertFalse(NavigationDestinationPostconditionPolicy.isReached(
            SahabCommand.Navigation.BACK,
            snapshot(),
            snapshot(screenSignature = "new", isActive = false, isFocused = false),
            expectedHomePackage = null
        ))
        assertFalse(NavigationDestinationPostconditionPolicy.isReached(
            SahabCommand.Navigation.HOME,
            snapshot(),
            snapshot(packageName = "com.example.launcher", screenSignature = ""),
            expectedHomePackage = "com.example.launcher"
        ))
    }
}
