package com.sahab.assistant

import android.app.NotificationManager
import android.content.Context

/**
 * Persists voice-service status and listening state, keeping notification refresh
 * in sync with the service's current foreground state.
 */
internal class VoiceServiceStateStore(
    private val context: Context,
    private val preferencesName: String,
    private val notificationChannelId: String,
    private val notificationId: Int
) {

    fun saveStatus(value: String, foreground: Boolean) {
        preferences().edit().putString(SahabVoiceService.KEY_STATUS, value).apply()
        if (foreground) {
            context.getSystemService(NotificationManager::class.java)
                .notify(
                    notificationId,
                    VoiceServiceNotifications.build(context, notificationChannelId, value)
                )
        }
    }

    fun saveStatusQuietly(value: String) {
        preferences().edit().putString(SahabVoiceService.KEY_STATUS, value).apply()
    }

    fun saveListening(value: Boolean) {
        preferences().edit().putBoolean(SahabVoiceService.KEY_LISTENING, value).apply()
    }

    private fun preferences() =
        context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
}
