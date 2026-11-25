package com.sahab.assistant

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

internal data class SahabMainScreen(
    val root: View,
    val statusText: TextView,
    val transcriptText: TextView,
    val hologramView: SahabHologramView,
    val toolsPanel: LinearLayout
)

/**
 * Native Android, voice-first home screen.
 * UI styling is deliberately isolated here; assistant services, permissions,
 * persisted state and action callbacks remain owned by MainActivity.
 */
internal class SahabMainScreenBuilder(
    private val activity: Activity,
    private val withBusyGuard: (() -> Unit) -> Unit,
    private val onAssistantRole: () -> Unit,
    private val onOpenSettings: (Intent, String) -> Unit,
    private val onAccessibilitySettings: () -> Unit,
    private val onRestrictedSettings: () -> Unit,
    private val onInputMethodSettings: () -> Unit,
    private val onContacts: () -> Unit,
    private val onShowApps: () -> Unit,
    private val onShowLearning: () -> Unit,
    private val onShowDiagnostics: () -> Unit,
    private val onHidePanel: () -> Unit,
    private val onStopListening: () -> Unit
) {
    fun build(): SahabMainScreen {
        val root = FrameLayout(activity).apply {
            setBackgroundColor(Color.rgb(7, 13, 20))
        }
        val scroll = ScrollView(activity).apply {
            isFillViewport = true
            clipToPadding = false
            setVerticalScrollBarEnabled(false)
        }
        val content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(22), dp(26), dp(22), dp(112))
            background = gradient(
                intArrayOf(0xFF081521.toInt(), 0xFF0A1822.toInt(), 0xFF0D1C27.toInt()),
                dp(28).toFloat()
            )
        }

        val brand = TextView(activity).apply {
            text = "سَحاب"
            textSize = 32f
            gravity = Gravity.CENTER
            letterSpacing = 0.08f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(0xFFE7F0EE.toInt())
        }
        val subtitle = TextView(activity).apply {
            text = "مساعدك الذكي، حاضر بصوتك"
            textSize = 13f
            gravity = Gravity.CENTER
            letterSpacing = 0.035f
            setTextColor(0xFF9EB9B6.toInt())
        }

        val statusText = TextView(activity).apply {
            text = "جاهز للاستماع"
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(0xFFC6E4DF.toInt())
            setPadding(dp(18), dp(10), dp(18), dp(10))
            background = gradient(
                intArrayOf(0xFF18313A.toInt(), 0xFF142A35.toInt()),
                dp(30).toFloat(),
                0x557DBDB3
            )
            elevation = dp(3).toFloat()
        }

        val hologramCard = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(12), dp(10), dp(8))
            background = gradient(
                intArrayOf(0xCC142833.toInt(), 0xCC0D1E29.toInt()),
                dp(30).toFloat(),
                0x5577BDB4
            )
            elevation = dp(8).toFloat()
        }
        val hologramView = SahabHologramView(activity).apply {
            contentDescription = "سحاب، الصورة الهولوغرافية التفاعلية"
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        }
        val hint = TextView(activity).apply {
            text = "تحدث بشكل طبيعي، أنا أستمع إليك"
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(0xFFA9C4C1.toInt())
            setPadding(dp(8), dp(2), dp(8), dp(12))
        }
        hologramCard.addView(
            hologramView,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(310))
        )
        hologramCard.addView(
            hint,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(34))
        )

        val transcriptText = TextView(activity).apply {
            text = "سيظهر هنا النص الذي يتعرف عليه سحاب أثناء الاستماع."
            textSize = 14f
            gravity = Gravity.CENTER
            visibility = View.GONE
            setTextColor(0xFFE0F4FF.toInt())
            setPadding(dp(18), dp(14), dp(18), dp(14))
            background = gradient(
                intArrayOf(0xF01C303A.toInt(), 0xF0142730.toInt()),
                dp(22).toFloat(),
                0x557DBDB3
            )
            setTextIsSelectable(true)
            elevation = dp(12).toFloat()
        }

        val toolsPanel = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = gradient(
                intArrayOf(0xFF182B35.toInt(), 0xFF10232D.toInt()),
                dp(24).toFloat(),
                0x557DBDB3
            )
            elevation = dp(5).toFloat()
        }

        fun sectionTitle(label: String): TextView = TextView(activity).apply {
            text = label
            textSize = 13f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(0xFF83BDB4.toInt())
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(12), dp(8), dp(6))
        }

        fun toolButton(label: String, action: () -> Unit): Button =
            Button(activity).apply {
                text = label
                textSize = 13f
                isAllCaps = false
                setTextColor(0xFFE9F8FF.toInt())
                minHeight = dp(48)
                setPadding(dp(12), dp(7), dp(12), dp(7))
                background = gradient(
                    intArrayOf(0xFF28434A.toInt(), 0xFF1D343D.toInt()),
                    dp(15).toFloat(),
                    0x557DBDB3
                )
                setOnClickListener { withBusyGuard(action) }
            }

        val settingsGroup = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(sectionTitle("إعدادات المساعد"))
        }
        settingsGroup.addView(toolButton("تعيين سحاب مساعداً افتراضياً", onAssistantRole))
        settingsGroup.addView(toolButton("تفعيل لوحة سحاب الصوتية", onInputMethodSettings))
        settingsGroup.addView(toolButton("تفعيل قراءة الشاشة والتحكم (Accessibility)", onAccessibilitySettings))
        settingsGroup.addView(toolButton("حل حظر إعدادات الوصول المحمية", onRestrictedSettings))
        settingsGroup.addView(toolButton("إعداد البحث الذكي (Gemini / DeepSeek)", {
            activity.startActivity(Intent(activity, GeminiSearchSettingsActivity::class.java))
        }))
        settingsGroup.addView(toolButton("إعدادات البطارية", {
            onOpenSettings(
                Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.parse("package:${activity.packageName}")
                },
                "تفاصيل التطبيق"
            )
        }))
        settingsGroup.addView(toolButton("السماح بالتحكم بسطوع الشاشة", {
            onOpenSettings(
                Intent(android.provider.Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                    data = Uri.parse("package:${activity.packageName}")
                },
                "إعدادات الكتابة على النظام"
            )
        }))
        settingsGroup.addView(toolButton("السماح بقراءة جهات الاتصال", onContacts))

        val toolsGroup = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(sectionTitle("أدوات سحاب"))
        }
        toolsGroup.addView(toolButton("التطبيقات المثبتة", onShowApps))
        toolsGroup.addView(toolButton("دفاتر المعرفة", {
            activity.startActivity(Intent(activity, KnowledgeNotebookActivity::class.java))
        }))
        toolsGroup.addView(toolButton("ذاكرة التعلم الذكي", onShowLearning))
        toolsGroup.addView(toolButton("سجل التشخيص المحلي", onShowDiagnostics))
        toolsGroup.addView(toolButton("إيقاف الاستماع", onStopListening))

        val learningGroup = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(sectionTitle("التعلم والذاكرة"))
            addView(toolButton("عرض ذاكرة التعلم الذكي", onShowLearning))
        }
        val diagnosticsGroup = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(sectionTitle("حالة النظام"))
            addView(toolButton("عرض سجل التشخيص المحلي", onShowDiagnostics))
        }

        toolsPanel.addView(settingsGroup)
        toolsPanel.addView(toolsGroup)
        toolsPanel.addView(learningGroup)
        toolsPanel.addView(diagnosticsGroup)
        toolsPanel.addView(toolButton("إخفاء الأدوات", onHidePanel))
        toolsPanel.tag = listOf(settingsGroup, toolsGroup, learningGroup, diagnosticsGroup)

        content.addView(brand, matchHeight(dp(48)))
        content.addView(subtitle, matchHeight(dp(28)))
        content.addView(statusText, centeredHeight(dp(44)).apply {
            topMargin = dp(16)
            bottomMargin = dp(18)
        })
        content.addView(hologramCard, matchHeight(LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(18)
        })
        content.addView(toolsPanel, matchHeight(LinearLayout.LayoutParams.WRAP_CONTENT))

        scroll.addView(content)
        root.addView(
            scroll,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        root.addView(
            transcriptText,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            ).apply {
                leftMargin = dp(18)
                rightMargin = dp(18)
                bottomMargin = dp(18)
            }
        )
        return SahabMainScreen(root, statusText, transcriptText, hologramView, toolsPanel)
    }

    private fun gradient(
        colors: IntArray,
        radius: Float,
        strokeColor: Int? = null
    ): GradientDrawable = GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM,
        colors
    ).apply {
        cornerRadius = radius
        if (strokeColor != null) setStroke(dp(1), strokeColor)
    }

    private fun matchHeight(height: Int): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, height).apply {
            bottomMargin = dp(8)
        }

    private fun centeredHeight(height: Int): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, height).apply {
            gravity = Gravity.CENTER_HORIZONTAL
        }

    private fun dp(value: Int): Int =
        (value * activity.resources.displayMetrics.density).toInt()
}
