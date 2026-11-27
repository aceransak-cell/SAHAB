package com.sahab.assistant

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

/**
 * Android owns the final system notification rendering. SAHAB supplies a
 * restrained graphite tint, private visibility and quiet channel defaults.
 */
internal object VoiceServiceNotifications {
    fun build(
        context: Context,
        channelId: String,
        message: String = "سحاب يستمع للأوامر الصوتية"
    ): Notification {
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            context, 1,
            Intent(context, SahabVoiceService::class.java).setAction(SahabVoiceService.ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_sahab)
            .setContentTitle("سحاب")
            .setContentText(message.take(120))
            .setContentIntent(open)
            .setColor(0xFF9EADB7.toInt())
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .addAction(
                Notification.Action.Builder(
                    android.R.drawable.ic_media_pause, "إيقاف الاستماع", stop
                ).build()
            )
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .build()
    }

    fun createChannel(context: Context, channelId: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            channelId, "استماع سحاب", NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "إشعار داكن منخفض الإزعاج أثناء الاستماع الصوتي"
            lightColor = 0xFF9ED9E5.toInt()
            enableLights(false)
            enableVibration(false)
        }
        context.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(channel)
    }
}
