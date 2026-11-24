package com.sahab.assistant

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build

internal object ArticleSummaryNotifications {
    private const val CHANNEL_ID = "article_summaries"
    private const val CHANNEL_NAME = "ملخصات سحاب"

    fun show(context: Context, summary: ArticleSummary): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return false

        return runCatching {
            createChannel(context)
            val openSummary = PendingIntent.getActivity(
                context,
                summary.id.hashCode(),
                Intent(context, ArticleSummaryActivity::class.java).apply {
                    putExtra(ArticleSummaryActivity.EXTRA_SUMMARY_ID, summary.id)
                    flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val manager = context.getSystemService(NotificationManager::class.java)
            val channelBlocked = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                manager.getNotificationChannel(CHANNEL_ID)?.importance == NotificationManager.IMPORTANCE_NONE
            if (!manager.areNotificationsEnabled() || channelBlocked) {
                false
            } else {
                val notification = android.app.Notification.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_sahab)
                    .setContentTitle("اكتمل تلخيص الصفحة")
                    .setContentText(summary.title.take(110))
                    .setStyle(
                        android.app.Notification.BigTextStyle()
                            .bigText(summary.summaryText.ifBlank { summary.points.firstOrNull().orEmpty() }.take(600))
                    )
                    .setContentIntent(openSummary)
                    .setAutoCancel(true)
                    .setCategory(android.app.Notification.CATEGORY_STATUS)
                    .build()
                manager.notify(summary.id.hashCode(), notification)
                true
            }
        }.getOrDefault(false)
    }

    private fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            CHANNEL_NAME,
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "تنبيه عند اكتمال قراءة مقال وتلخيصه"
        }
        context.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(channel)
    }
}
