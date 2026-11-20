package com.sahab.assistant

object BrowserTabPolicy {
    private val supportedPackages = setOf(
        "com.android.chrome",
        "com.sec.android.app.sbrowser",
        "org.mozilla.firefox",
        "com.brave.browser",
        "com.microsoft.emmx"
    )

    fun supports(packageName: String?): Boolean = packageName in supportedPackages

    fun labels(action: SahabCommand.BrowserTabAction): List<String> = when (action) {
        SahabCommand.BrowserTabAction.OPEN_NEW -> listOf(
            "علامة تبويب جديدة", "تبويب جديد", "New tab", "New Tab"
        )
        SahabCommand.BrowserTabAction.CLOSE_CURRENT -> listOf(
            "إغلاق علامة التبويب", "إغلاق التبويب الحالي", "Close tab", "Close current tab"
        )
        SahabCommand.BrowserTabAction.NEXT -> listOf(
            "التبويب التالي", "علامة التبويب التالية", "Next tab", "Switch to next tab"
        )
        SahabCommand.BrowserTabAction.PREVIOUS -> listOf(
            "التبويب السابق", "علامة التبويب السابقة", "Previous tab", "Switch to previous tab"
        )
    }
}
