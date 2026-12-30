package com.sahab.assistant

import android.app.Activity
import android.content.Intent
import android.net.Uri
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
 * The primary SAHAB command cockpit. The five visual layers are kept stable
 * because VoiceUiStateController addresses the status, hologram, transcript
 * and tool groups independently of their presentation.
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
    private val onShowAgents: () -> Unit,
    private val onVoiceLab: () -> Unit,
    private val onHidePanel: () -> Unit,
    private val onStopListening: () -> Unit
) {
    fun build(): SahabMainScreen {
        val root = FrameLayout(activity).apply { setBackgroundColor(SahabGlassUi.CANVAS) }
        val scroll = ScrollView(activity).apply {
            isFillViewport = true
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
        }
        val content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(20), dp(28), dp(20), dp(126))
            background = SahabGlassUi.verticalGradient(
                intArrayOf(0xFF0B0E12.toInt(), 0xF012171D.toInt(), 0xF0080B0F.toInt()),
                dp(28).toFloat(),
                0x334E626D
            )
        }

        val topLine = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        val brand = TextView(activity).apply {
            text = "سَحاب"
            textSize = 34f
            gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL
            letterSpacing = 0.055f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(SahabGlassUi.TEXT)
            setShadowLayer(dp(12).toFloat(), 0f, dp(2).toFloat(), 0x665BA8B7)
        }
        val edition = SahabGlassUi.chip(activity, "OBSIDIAN / 01", SahabGlassUi.CHROME)
        topLine.addView(brand, LinearLayout.LayoutParams(0, dp(54), 1f))
        topLine.addView(edition, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, dp(30)
        ).apply { marginStart = dp(7) })
        val appearanceButton = Button(activity).apply {
            text = "المظهر: تلقائي"
            textSize = 10f
            isAllCaps = false
            minHeight = dp(34)
            minWidth = 0
            setPadding(dp(9), 0, dp(9), 0)
            setOnClickListener {
                SahabInterfaceTheme.cycle(activity)
                val selectedDesign = activity.getSharedPreferences(
                    SahabVoiceService.PREFS, Activity.MODE_PRIVATE
                ).getString(SahabHologramView.PREFS_KEY, "nebula")
                SahabInterfaceTheme.apply(root, SahabHologramView.Design.fromKey(selectedDesign))
            }
        }
        topLine.addView(appearanceButton, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, dp(34)
        ).apply { marginStart = dp(7) })
        val subtitle = TextView(activity).apply {
            text = "ذكاء يتفاعل مع عالمك"
            textSize = 13f
            gravity = Gravity.RIGHT
            letterSpacing = 0.07f
            setTextColor(SahabGlassUi.TEXT_SECONDARY)
            setPadding(0, dp(1), 0, dp(16))
        }

        val statusText = TextView(activity).apply {
            text = "جاهز للاستماع"
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(SahabGlassUi.ACCENT)
            setPadding(dp(17), dp(12), dp(17), dp(12))
            background = SahabGlassUi.glassDrawable(activity, 30f, true)
            elevation = dp(3).toFloat()
            letterSpacing = 0.015f
        }

        val hologramCard = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(10), dp(12), dp(10), dp(9))
            background = SahabGlassUi.glassDrawable(activity, 30f, true)
            elevation = dp(12).toFloat()
        }
        val hologramView = SahabHologramView(activity).apply {
            contentDescription = "سحاب، نواة التفاعل الصوتي"
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        }
        val hint = TextView(activity).apply {
            text = "قل ما تريد… وسأفهم السياق وأتحقق من النتيجة"
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(SahabGlassUi.TEXT_SECONDARY)
            setPadding(dp(8), dp(3), dp(8), dp(12))
            letterSpacing = 0.01f
        }
        hologramCard.addView(hologramView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(300)
        ))
        hologramCard.addView(hint, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(34)
        ))

        val transcriptText = TextView(activity).apply {
            text = "سيظهر هنا النص الذي يتعرف عليه سحاب أثناء الاستماع."
            textSize = 13f
            gravity = Gravity.RIGHT
            textDirection = View.TEXT_DIRECTION_RTL
            visibility = View.GONE
            setTextColor(SahabGlassUi.TEXT)
            setPadding(dp(17), dp(14), dp(17), dp(14))
            background = SahabGlassUi.glassDrawable(activity, 22f, true)
            setTextIsSelectable(true)
            elevation = dp(16).toFloat()
        }

        val toolsPanel = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            visibility = View.GONE
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = SahabGlassUi.glassDrawable(activity, 26f, true)
            elevation = dp(7).toFloat()
        }

        fun sectionTitle(label: String): TextView =
            SahabGlassUi.label(activity, label, 13f, true, SahabGlassUi.ACCENT).apply {
                gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL
                setPadding(dp(5), dp(13), dp(5), dp(8))
            }

        fun toolButton(label: String, action: () -> Unit): Button =
            SahabGlassUi.action(activity, label, false) { withBusyGuard(action) }

        val settingsGroup = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(sectionTitle("إعدادات النظام والربط"))
        }
        settingsGroup.addView(toolButton("تعيين سحاب مساعداً افتراضياً", onAssistantRole))
        settingsGroup.addView(toolButton("تفعيل لوحة سحاب الصوتية", onInputMethodSettings))
        settingsGroup.addView(toolButton("تفعيل قراءة الشاشة والتحكم", onAccessibilitySettings))
        settingsGroup.addView(toolButton("حل إعدادات الوصول المحمية", onRestrictedSettings))
        settingsGroup.addView(toolButton("إعداد البحث الذكي والخصوصية") {
            activity.startActivity(Intent(activity, GeminiSearchSettingsActivity::class.java))
        })
        settingsGroup.addView(toolButton("إعدادات التطبيق والبطارية") {
            onOpenSettings(
                Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.parse("package:${activity.packageName}")
                },
                "تفاصيل التطبيق"
            )
        })
        settingsGroup.addView(toolButton("السماح بالتحكم بسطوع الشاشة") {
            onOpenSettings(
                Intent(android.provider.Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                    data = Uri.parse("package:${activity.packageName}")
                },
                "إعدادات الكتابة على النظام"
            )
        })
        settingsGroup.addView(toolButton("السماح بقراءة جهات الاتصال", onContacts))

        val toolsGroup = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(sectionTitle("مساحات العمل"))
        }
        toolsGroup.addView(toolButton("التطبيقات المثبتة", onShowApps))
        toolsGroup.addView(toolButton("مختبر توليد الصوت العربي والإنجليزي", onVoiceLab))
        toolsGroup.addView(toolButton("دفاتر المعرفة المحلية") {
            activity.startActivity(Intent(activity, KnowledgeNotebookActivity::class.java))
        })
        toolsGroup.addView(toolButton("وكلاء سحاب الذكيون", onShowAgents))
        toolsGroup.addView(toolButton("ذاكرة التعلم التكيفي", onShowLearning))
        toolsGroup.addView(toolButton("سجل التشخيص المحلي", onShowDiagnostics))
        toolsGroup.addView(toolButton("إيقاف الاستماع", onStopListening))

        val learningGroup = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(sectionTitle("الذاكرة والخبرة"))
            addView(SahabGlassUi.body(activity,
                "يتعلم سحاب من نتائج المهام المؤكدة فقط، ويحتفظ بمسارات محلية قابلة للمراجعة."))
            addView(toolButton("عرض ذاكرة التعلم", onShowLearning))
        }
        val diagnosticsGroup = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(sectionTitle("مركز الحالة والتشخيص"))
            addView(SahabGlassUi.body(activity,
                "التقارير محلية، ويمكنك مراجعتها قبل مشاركتها. لا تُخزَّن نصوص المحادثات أو التسجيلات في سجل التشخيص."))
            addView(toolButton("فتح سجل التشخيص", onShowDiagnostics))
        }

        toolsPanel.addView(settingsGroup)
        toolsPanel.addView(toolsGroup)
        toolsPanel.addView(learningGroup)
        toolsPanel.addView(diagnosticsGroup)
        toolsPanel.addView(toolButton("إخفاء لوحة الأدوات", onHidePanel))
        toolsPanel.tag = listOf(settingsGroup, toolsGroup, learningGroup, diagnosticsGroup)

        content.addView(topLine, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(56)
        ))
        content.addView(subtitle, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(35)
        ))
        content.addView(statusText, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, dp(46)
        ).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            topMargin = dp(4)
            bottomMargin = dp(18)
        })
        content.addView(hologramCard, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(18) })
        content.addView(toolsPanel, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        scroll.addView(content)
        root.addView(scroll, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ))
        root.addView(transcriptText, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        ).apply {
            leftMargin = dp(18)
            rightMargin = dp(18)
            bottomMargin = dp(16)
        })
        return SahabMainScreen(root, statusText, transcriptText, hologramView, toolsPanel)
    }

    private fun dp(value: Int): Int =
        (value * activity.resources.displayMetrics.density).toInt()
}
