package com.sahab.assistant

import android.net.Uri

sealed class SahabTaskAction {
    data object OpenChatGPT : SahabTaskAction()
    data class TypeText(val text: String, val chatComposerOnly: Boolean = false) : SahabTaskAction()
    data object SendMessage : SahabTaskAction()
    data class OpenInstalledApp(val spokenName: String) : SahabTaskAction()
    data class ClickScreenElement(val target: String) : SahabTaskAction()
    data class SearchInApp(val spokenName: String, val query: String) : SahabTaskAction()
    data class SearchCurrentApp(val query: String) : SahabTaskAction()
    data class OpenUrl(val url: String, val label: String) : SahabTaskAction()
}

data class SahabTaskPlan(val description: String, val actions: List<SahabTaskAction>)
