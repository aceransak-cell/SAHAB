package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModalStateClassifierTest {
    @Test fun detectsAndroidPermissionController() {
        val state = ModalStateClassifier.classify(
            "com.google.android.permissioncontroller",
            "android.widget.FrameLayout",
            listOf("Allow", "Don't allow")
        )
        assertEquals(ModalKind.SYSTEM_PERMISSION, state.kind)
        assertTrue(state.blocksAutomation)
    }

    @Test fun detectsPermissionPromptByVisibleLanguage() {
        val state = ModalStateClassifier.classify(
            "com.example.app",
            "android.widget.FrameLayout",
            listOf("السماح أثناء استخدام التطبيق", "عدم السماح")
        )
        assertEquals(ModalKind.SYSTEM_PERMISSION, state.kind)
    }

    @Test fun detectsExplicitDialogWindow() {
        val state = ModalStateClassifier.classify(
            "com.example.app",
            "android.app.Dialog",
            listOf("تأكيد", "إلغاء")
        )
        assertEquals(ModalKind.APP_DIALOG, state.kind)
    }

    @Test fun leavesOrdinaryScreenUnblocked() {
        val state = ModalStateClassifier.classify(
            "com.example.app",
            "android.widget.FrameLayout",
            listOf("الرئيسية", "بحث", "النتائج")
        )
        assertEquals(ModalKind.NONE, state.kind)
        assertFalse(state.blocksAutomation)
    }
}
