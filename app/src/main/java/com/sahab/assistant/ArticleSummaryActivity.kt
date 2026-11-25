package com.sahab.assistant

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.DateFormat
import java.util.Date

class ArticleSummaryActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyReadingSystemBars()
        renderSummary(intent.getStringExtra(EXTRA_SUMMARY_ID).orEmpty())
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        renderSummary(intent.getStringExtra(EXTRA_SUMMARY_ID).orEmpty())
    }

    private fun renderSummary(id: String) {
        val summary = ArticleSummaryStore.get(this, id)
            ?: ArticleSummaryStore.latest(this)
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.WHITE)
            isFillViewport = true
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(22), dp(22), dp(32))
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setBackgroundColor(Color.WHITE)
        }
        val header = text("ملخص الصفحة", 27f, true).apply {
            gravity = Gravity.RIGHT
        }
        content.addView(header, matchWrap())
        if (summary == null) {
            content.addView(text("لا يوجد ملخص محفوظ لعرضه.", 18f, false))
            scroll.addView(content)
            setContentView(scroll)
            return
        }

        content.addView(text(summary.title, 22f, true).apply {
            setPadding(0, dp(18), 0, dp(8))
        }, matchWrap())
        content.addView(text("ملخص المقالة عبر Gemini · ${DateFormat.getDateTimeInstance().format(Date(summary.createdAtMillis))}", 13f, false).apply {
            setTextColor(0xFF555555.toInt())
        }, matchWrap())
        addDivider(content)

        if (summary.summaryText.isNotBlank()) {
            content.addView(text(summary.summaryText, 18f, false).apply {
                setPadding(0, dp(14), 0, dp(10))
            }, matchWrap())
        } else {
            content.addView(text("أهم النقاط", 20f, true).apply {
                setPadding(0, dp(16), 0, dp(8))
            }, matchWrap())
            summary.points.forEach { point ->
                content.addView(text("•  $point", 18f, false).apply {
                    setPadding(0, dp(6), 0, dp(6))
                    gravity = Gravity.RIGHT
                }, matchWrap())
            }
            addDivider(content)
            content.addView(text("الخلاصة", 20f, true).apply {
                setPadding(0, dp(16), 0, dp(8))
            }, matchWrap())
            content.addView(text(summary.conclusion, 18f, false), matchWrap())
        }
        addDivider(content)

        content.addView(text("المصدر", 16f, true).apply {
            setPadding(0, dp(12), 0, dp(4))
        }, matchWrap())
        content.addView(text(summary.sourceUrl, 14f, false).apply {
            setTextColor(0xFF174EA6.toInt())
            setTextIsSelectable(true)
            setOnClickListener {
                if (GeminiSearchClient.isSafeHttpsUrl(summary.sourceUrl)) {
                    runCatching {
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(summary.sourceUrl)))
                    }
                }
            }
        }, matchWrap())
        content.addView(text("أُنشئ الملخص من محتوى المقالة المتاح. لم تُحفظ نسخة المقالة.", 13f, false).apply {
            setTextColor(0xFF666666.toInt())
            setPadding(0, dp(16), 0, 0)
        }, matchWrap())
        content.addView(text("عرض الملخصات السابقة", 16f, true).apply {
            setPadding(0, dp(24), 0, dp(8))
            paintFlags = paintFlags or android.graphics.Paint.UNDERLINE_TEXT_FLAG
            setOnClickListener {
                startActivity(Intent(this@ArticleSummaryActivity, ArticleSummaryHistoryActivity::class.java))
            }
        }, matchWrap())

        scroll.addView(content)
        setContentView(scroll)
    }

    private fun text(value: String, size: Float, bold: Boolean) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(Color.BLACK)
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        textDirection = View.TEXT_DIRECTION_RTL
        gravity = Gravity.RIGHT
        setLineSpacing(dp(4).toFloat(), 1.05f)
        setTextIsSelectable(true)
    }

    private fun addDivider(parent: LinearLayout) {
        parent.addView(View(this).apply {
            setBackgroundColor(0xFFE0E0E0.toInt())
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)).apply {
            topMargin = dp(14)
            bottomMargin = dp(8)
        })
    }

    private fun applyReadingSystemBars() {
        window.statusBarColor = Color.WHITE
        window.navigationBarColor = Color.WHITE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            window.decorView.systemUiVisibility =
                window.decorView.systemUiVisibility or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            window.decorView.systemUiVisibility =
                window.decorView.systemUiVisibility or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        }
    }

    private fun matchWrap() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    )

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    companion object {
        const val EXTRA_SUMMARY_ID = "com.sahab.assistant.extra.ARTICLE_SUMMARY_ID"
    }
}
