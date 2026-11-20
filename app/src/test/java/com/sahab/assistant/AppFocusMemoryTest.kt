package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppFocusMemoryTest {
    @Test fun returnsPreviousAppWhenAnExternalAppIsForeground() {
        AppFocusMemory.clear()
        AppFocusMemory.record("com.google.android.youtube", 1_000L)
        AppFocusMemory.record("com.openai.chatgpt", 2_000L)
        assertEquals("com.google.android.youtube", AppFocusMemory.previousPackage("com.openai.chatgpt", 2_500L))
    }

    @Test fun returnsLastExternalAppWhenOnHomeOrInsideSahab() {
        AppFocusMemory.clear()
        AppFocusMemory.record("com.google.android.youtube", 1_000L)
        AppFocusMemory.record("com.openai.chatgpt", 2_000L)
        assertEquals("com.openai.chatgpt", AppFocusMemory.previousPackage("com.oneplus.launcher", 2_500L))
        assertEquals("com.openai.chatgpt", AppFocusMemory.previousPackage("com.sahab.assistant", 2_500L))
    }

    @Test fun ignoresSystemUiAndKeyboardPackageTransitions() {
        AppFocusMemory.clear()
        AppFocusMemory.record("com.google.android.youtube", 1_000L)
        AppFocusMemory.record("com.sahab.assistant", 1_500L)
        AppFocusMemory.record("com.google.android.inputmethod.latin", 1_600L)
        assertEquals("com.google.android.youtube", AppFocusMemory.previousPackage("com.sahab.assistant", 1_700L))
    }

    @Test fun previousAppExpiresAfterThirtyMinutes() {
        AppFocusMemory.clear()
        AppFocusMemory.record("com.google.android.youtube", 1_000L)
        AppFocusMemory.record("com.openai.chatgpt", 2_000L)
        assertNull(AppFocusMemory.previousPackage("com.openai.chatgpt", 2_000L + 30L * 60L * 1000L + 1L))
    }
}
