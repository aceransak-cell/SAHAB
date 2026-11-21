package com.sahab.assistant

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.DateFormat
import java.util.Date

class ArticleSummaryHistoryActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val scroll = ScrollView(this).apply { setBackgroundColor(Color.WHITE) }
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(20), dp(22), dp(20), dp(30))
            setBackgroundColor(Color.WHITE)
        }
        list.addView(label("سجل ملخصات سحاب", 25f, true))
        val summaries = ArticleSummaryStore.history(this)
        if (summaries.isEmpty()) {
            list.addView(label("لا توجد ملخصات محفوظة حتى الآن.", 17f, false))
        } else {
            summaries.forEach { summary ->
                val item = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(8), dp(14), dp(8), dp(14))
                    setOnClickListener {
                        startActivity(Intent(this@ArticleSummaryHistoryActivity, ArticleSummaryActivity::class.java).apply {
                            putExtra(ArticleSummaryActivity.EXTRA_SUMMARY_ID, summary.id)
                        })
                    }
                }
                item.addView(label(summary.title, 18f, true))
                item.addView(label(DateFormat.getDateTimeInstance().format(Date(summary.createdAtMillis)), 12f, false))
                item.addView(label(summary.points.firstOrNull().orEmpty(), 14f, false))
                list.addView(item)
                list.addView(View(this).apply { setBackgroundColor(0xFFE0E0E0.toInt()) },
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)))
            }
        }
        scroll.addView(list)
        setContentView(scroll)
        window.statusBarColor = Color.WHITE
        window.navigationBarColor = Color.WHITE
        if (android.os.Build.VERSION.SDK_INT >= 23) {
            window.decorView.systemUiVisibility =
                window.decorView.systemUiVisibility or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        }
    }

    private fun label(value: String, size: Float, bold: Boolean) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(Color.BLACK)
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        textDirection = View.TEXT_DIRECTION_RTL
        gravity = Gravity.RIGHT
        setPadding(0, dp(4), 0, dp(4))
        setTextIsSelectable(true)
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}
