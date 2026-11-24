package com.sahab.assistant

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray

class GoogleSearchSummaryActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val query = intent.getStringExtra(EXTRA_QUERY).orEmpty()
        val summary = intent.getStringExtra(EXTRA_SUMMARY).orEmpty()
        val sources = runCatching { JSONArray(intent.getStringExtra(EXTRA_SOURCES).orEmpty()) }
            .getOrDefault(JSONArray())
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(20), dp(24), dp(20), dp(32))
            setBackgroundColor(Color.WHITE)
        }
        content.addView(text("بحث سحاب في Google", 24f, true))
        content.addView(text(query, 16f, true).apply { setPadding(0, dp(12), 0, dp(18)) })
        content.addView(text(summary, 17f, false))
        content.addView(text("المصادر", 19f, true).apply { setPadding(0, dp(24), 0, dp(8)) })
        for (index in 0 until sources.length()) {
            val source = sources.optJSONObject(index) ?: continue
            val title = source.optString("title").ifBlank { "فتح المصدر " + (index + 1) }
            val url = source.optString("url")
            if (!isSafeHttpsUrl(url)) continue
            content.addView(text((index + 1).toString() + ". " + title, 15f, true).apply {
                setTextColor(0xFF174EA6.toInt())
                setPadding(0, dp(8), 0, dp(8))
                setOnClickListener { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            })
        }
        setContentView(ScrollView(this).apply { isFillViewport = true; addView(content) })
    }

    private fun text(value: String, size: Float, bold: Boolean) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(Color.BLACK)
        gravity = Gravity.RIGHT
        textDirection = View.TEXT_DIRECTION_RTL
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        setLineSpacing(dp(4).toFloat(), 1.05f)
        setTextIsSelectable(true)
    }

    private fun isSafeHttpsUrl(value: String): Boolean = runCatching {
        val uri = java.net.URI(value)
        uri.scheme.equals("https", true) && !uri.host.isNullOrBlank()
    }.getOrDefault(false)

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        const val EXTRA_QUERY = "com.sahab.assistant.extra.GOOGLE_QUERY"
        const val EXTRA_SUMMARY = "com.sahab.assistant.extra.GOOGLE_SUMMARY"
        const val EXTRA_SOURCES = "com.sahab.assistant.extra.GOOGLE_SOURCES"
    }
}
