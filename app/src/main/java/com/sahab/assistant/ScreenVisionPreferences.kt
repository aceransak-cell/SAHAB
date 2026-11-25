package com.sahab.assistant

import android.content.Context

/**
 * Explicit opt-in for sending a redacted application screenshot to Gemini
 * when local Accessibility/OCR evidence cannot explain an interactive control.
 */
internal object ScreenVisionPreferences {
    private const val PREFS = "sahab_screen_vision"
    private const val KEY_CLOUD_ANALYSIS = "cloud_analysis_enabled"

    fun isCloudAnalysisEnabled(context: Context): Boolean =
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_CLOUD_ANALYSIS, false)

    fun setCloudAnalysisEnabled(context: Context, enabled: Boolean) {
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_CLOUD_ANALYSIS, enabled)
            .apply()
    }
}
