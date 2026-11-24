package com.sahab.assistant

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject

internal object GoogleSearchResultNotifications {
    private const val CHANNEL_ID = "sahab_google_search_results"
    private const val CHANNEL_NAME = "نتائج بحث سحاب"

    fun show(context: Context, query: String, answer: GeminiSearchClient.Answer): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        return runCatching {
            val manager = context.getSystemService(NotificationManager::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                manager.createNotificationChannel(NotificationChannel(
                    CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "ملخصات البحث التي يطلبها المستخدم أثناء استخدام التطبيقات"
                })
                if (manager.getNotificationChannel(CHANNEL_ID)?.importance == NotificationManager.IMPORTANCE_NONE) {
                    return false
                }
            }
            if (!manager.areNotificationsEnabled()) return false
            val sourcesJson = JSONArray().apply {
                answer.sources.forEach { put(JSONObject().put("title", it.title).put("url", it.url)) }
            }
            val openResult = PendingIntent.getActivity(
                context,
                query.hashCode(),
                Intent(context, GoogleSearchSummaryActivity::class.java).apply {
                    putExtra(GoogleSearchSummaryActivity.EXTRA_QUERY, query)
                    putExtra(GoogleSearchSummaryActivity.EXTRA_SUMMARY, answer.text)
                    putExtra(GoogleSearchSummaryActivity.EXTRA_SOURCES, sourcesJson.toString())
                    flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = android.app.Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_sahab)
                .setContentTitle("اكتمل بحث Google")
                .setContentText(answer.text.lineSequence().firstOrNull().orEmpty().take(120))
                .setStyle(android.app.Notification.BigTextStyle()
                    .bigText(answer.text.take(650) + "\n\nالمصادر: " + answer.sources.size))
                .setContentIntent(openResult)
                .setAutoCancel(true)
                .setCategory(android.app.Notification.CATEGORY_RECOMMENDATION)
                .build()
            manager.notify(query.hashCode(), notification)
            true
        }.getOrDefault(false)
    }
}
