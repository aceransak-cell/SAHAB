package com.sahab.assistant

enum class ModalKind { NONE, SYSTEM_PERMISSION, APP_DIALOG }

data class ModalState(val kind: ModalKind) {
    val blocksAutomation: Boolean get() = kind != ModalKind.NONE

    val userMessage: String
        get() = when (kind) {
            ModalKind.NONE -> ""
            ModalKind.SYSTEM_PERMISSION ->
                "ظهرت نافذة إذن من Android. اختر السماح أو الرفض بنفسك، ثم أعد الأمر؛ لم يضغط سحاب أي خيار."
            ModalKind.APP_DIALOG ->
                "ظهرت نافذة حوار داخل التطبيق. عالجها بنفسك ثم أعد الأمر؛ أوقف سحاب التفاعل لتجنب اختيار غير مقصود."
        }

    companion object {
        val NONE = ModalState(ModalKind.NONE)
    }
}

/**
 * Classifies only high-confidence blocking windows. It never chooses or clicks
 * a permission/dialog button; the user remains in control of the prompt.
 */
object ModalStateClassifier {
    fun classify(
        packageName: String,
        windowClass: String,
        visibleLabels: List<String>
    ): ModalState {
        val pkg = packageName.lowercase()
        val window = windowClass.lowercase()
        val labels = visibleLabels.map { it.lowercase().trim() }.filter { it.isNotBlank() }

        val permissionController = listOf(
            "com.android.permissioncontroller",
            "com.google.android.permissioncontroller",
            "com.android.packageinstaller"
        ).any(pkg::startsWith)
        val permissionLanguage = labels.any { label ->
            listOf(
                "allow", "don't allow", "while using the app", "only this time",
                "السماح", "عدم السماح", "أثناء استخدام التطبيق", "هذه المرة فقط",
                "إذن التطبيق", "أذونات التطبيق"
            ).any(label::contains)
        }
        if (permissionController || permissionLanguage && labels.size <= 40) {
            return ModalState(ModalKind.SYSTEM_PERMISSION)
        }

        val dialogWindow = window.contains("dialog") || window.contains("popupwindow")
        return if (dialogWindow) ModalState(ModalKind.APP_DIALOG) else ModalState.NONE
    }
}
