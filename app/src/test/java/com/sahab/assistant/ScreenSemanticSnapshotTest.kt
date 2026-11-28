package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenSemanticSnapshotTest {

    @Test
    fun screenCaptureUsesApplicationWindowsNotImeOrSystemOverlays() {
        assertTrue(
            AccessibilityScreenSnapshotReader.isApplicationWindow(
                android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION
            )
        )
        assertFalse(
            AccessibilityScreenSnapshotReader.isApplicationWindow(
                android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD
            )
        )
        assertFalse(
            AccessibilityScreenSnapshotReader.isApplicationWindow(
                android.view.accessibility.AccessibilityWindowInfo.TYPE_SYSTEM
            )
        )
    }

    @Test
    fun keepsUnlabelledInteractiveControlsInTheScreenMap() {
        val iconButton = element(
            id = "n0.2",
            role = "زر صورة",
            label = "",
            clickable = true,
            actions = listOf("نقر")
        )
        val snapshot = snapshot(listOf(iconButton))

        assertEquals(1, snapshot.actionableElements.size)
        assertTrue(snapshot.toReadableText().contains("عنصر بلا تسمية ظاهرة"))
        assertTrue(snapshot.toReadableText().contains("الموضع 20,30 إلى 80,90"))
    }

    @Test
    fun doesNotTreatAccessibilityFocusAsAnActionableClickTarget() {
        val text = element(
            id = "n0.1",
            role = "نص",
            label = "عنوان المقال",
            actions = listOf("تركيز")
        )
        val snapshot = snapshot(listOf(text))

        assertTrue(snapshot.actionableElements.isEmpty())
        assertTrue(snapshot.toReadableText().contains("عنوان المقال"))
    }

    @Test
    fun editableFieldContentIsNotRequiredForItsSemanticIdentity() {
        val field = element(
            id = "n0.3",
            role = "حقل إدخال",
            label = "",
            hint = "اكتب رسالة",
            editable = true,
            password = false
        )
        val secure = element(
            id = "n0.4",
            role = "حقل محمي",
            label = "",
            password = true
        )
        val text = snapshot(listOf(field, secure)).toReadableText()

        assertTrue(text.contains("اكتب رسالة"))
        assertTrue(text.contains("حقل محمي"))
        assertFalse(secure.hasLabel)
    }

    @Test
    fun labelsPermissionDialogAsContextWithoutGrantingActionAuthority() {
        val permissionText = element(
            id = "n0.1",
            role = "نص",
            label = "السماح أثناء استخدام التطبيق"
        )
        val snapshot = snapshot(listOf(permissionText)).copy(
            windowClass = "android.app.Dialog"
        )

        val readable = snapshot.toReadableText()

        assertTrue(readable.contains("حوار إذن أو صلاحية محتمل"))
        assertTrue(readable.contains("غير تنفيذي"))
    }

    @Test
    fun identifiesPotentialConversationFromComposerAndSendControl() {
        val composer = element(
            id = "n0.1",
            role = "حقل إدخال",
            label = "",
            hint = "اكتب رسالة",
            editable = true
        )
        val send = element(
            id = "n0.2",
            role = "زر",
            label = "إرسال",
            clickable = true,
            actions = listOf("نقر")
        )

        assertTrue(snapshot(listOf(composer, send)).toReadableText()
            .contains("شاشة محادثة أو كتابة رسالة محتملة"))
    }

    @Test
    fun marksPotentialPaymentScreensAsSensitive() {
        val paymentText = element(
            id = "n0.1",
            role = "نص",
            label = "تأكيد الدفع باستخدام بطاقة بنكية"
        )

        val readable = snapshot(listOf(paymentText)).toReadableText()

        assertTrue(readable.contains("شاشة دفع أو شراء محتملة"))
        assertTrue(readable.contains("تنبيه أمان"))
    }

    @Test
    fun doesNotClassifyPermissionWordsAsDialogOutsideDialogWindow() {
        val permissionText = element(
            id = "n0.1",
            role = "نص",
            label = "السماح بالإشعارات"
        )

        val readable = snapshot(listOf(permissionText)).toReadableText()

        assertFalse(readable.contains("حوار إذن أو صلاحية محتمل"))
    }

    private fun snapshot(elements: List<ScreenElementSnapshot>) =
        ScreenSemanticSnapshot(
            packageName = "example.app",
            windowClass = "example.MainActivity",
            capturedAtMillis = 1_000L,
            screenWidth = 400,
            screenHeight = 800,
            density = 2f,
            elements = elements,
            truncated = false
        )

    private fun element(
        id: String,
        role: String,
        label: String,
        hint: String = "",
        clickable: Boolean = false,
        editable: Boolean = false,
        password: Boolean = false,
        actions: List<String> = emptyList()
    ) = ScreenElementSnapshot(
        id = id,
        parentId = "n0",
        depth = 1,
        className = "android.view.View",
        role = role,
        label = label,
        hint = hint,
        stateDescription = "",
        resourceId = "",
        bounds = ScreenElementBounds(20, 30, 80, 90),
        visible = true,
        enabled = true,
        clickable = clickable,
        longClickable = false,
        focusable = false,
        focused = false,
        accessibilityFocused = false,
        editable = editable,
        password = password,
        checkable = false,
        checked = false,
        selected = false,
        scrollable = false,
        importantForAccessibility = true,
        actions = actions,
        collectionInfo = null,
        collectionItemInfo = null,
        rangeInfo = null
    )
}
