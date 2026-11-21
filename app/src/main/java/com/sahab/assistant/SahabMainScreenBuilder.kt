package com.sahab.assistant

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.graphics.drawable.GradientDrawable
import android.widget.Button
import android.widget.FrameLayout
import android.view.MotionEvent
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

internal data class SahabMainScreen(
    val root: View,
    val statusText: TextView,
    val transcriptText: TextView,
    val listenButton: Button,
    val hologramView: SahabHologramView,
    val toolsPanel: LinearLayout
)

/**
 * Builds the main SAHAB screen and wires UI actions to Activity-owned callbacks.
 * Business state and Android lifecycle remain outside this view factory.
 */
internal class SahabMainScreenBuilder(
    private val activity: Activity,
    private val withBusyGuard: (() -> Unit) -> Unit,
    private val onPressToTalkStart: () -> Unit,
    private val onPressToTalkEnd: () -> Unit,
    private val onAssistantRole: () -> Unit,
    private val onOpenSettings: (Intent, String) -> Unit,
    private val onContacts: () -> Unit,
    private val onShowApps: () -> Unit,
    private val onShowLearning: () -> Unit,
    private val onShowDiagnostics: () -> Unit,
    private val onHidePanel: () -> Unit
) {

    fun build(): SahabMainScreen {
        val root = FrameLayout(activity)
        val scroll = ScrollView(activity).apply { isFillViewport = true }
        val content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(22), dp(22), dp(22), dp(18))
            setBackgroundColor(0xFF050A18.toInt())
        }

        val title = TextView(activity).apply {
            text = "سَحاب"
            textSize = 30f
            gravity = Gravity.CENTER
            setTextColor(0xFFE8F8FF.toInt())
            letterSpacing = 0.10f
        }
        val subtitle = TextView(activity).apply {
            text = "مساعدك الصوتي"
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(0xFF82BFD7.toInt())
        }
        val statusText = TextView(activity).apply {
            text = "جاهز"
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(14), dp(8), dp(8))
            setTextColor(0xFF9CEEFF.toInt())
        }
        val hologramView = SahabHologramView(activity).apply {
            contentDescription = "الصورة الهولوغرافية التفاعلية لسحاب"
        }
        val listenButton = Button(activity).apply {
            text = "🎙"
            textSize = 25f
            isAllCaps = false
            contentDescription = "تشغيل أو إيقاف الاستماع الصوتي"
            setTextColor(0xFF061321.toInt())
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xFF76E8FF.toInt())
                setStroke(dp(2), 0xFFB7F5FF.toInt())
            }
            setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        withBusyGuard(onPressToTalkStart)
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        onPressToTalkEnd()
                        true
                    }
                    else -> true
                }
            }
        }
        val microphoneControl = FrameLayout(activity).apply {
            addView(listenButton, FrameLayout.LayoutParams(dp(68), dp(68), Gravity.CENTER))
        }
        val transcriptText = TextView(activity).apply {
            text = "قل: يا سحاب، أظهر الأدوات أو افتح الإعدادات."
            textSize = 14f
            gravity = Gravity.CENTER
            visibility = View.GONE
            setTextColor(0xFFC5D9EA.toInt())
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setBackgroundColor(0xFF101B30.toInt())
            setTextIsSelectable(true)
        }
        val toolsPanel = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setBackgroundColor(0xFF0C1729.toInt())
        }

        fun toolButton(label: String, action: () -> Unit): Button =
            Button(activity).apply {
                text = label
                textSize = 14f
                setTextColor(0xFFE1F5FF.toInt())
                backgroundTintList = android.content.res.ColorStateList.valueOf(0xFF1A3150.toInt())
                setOnClickListener { withBusyGuard(action) }
            }

        val settingsGroup = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        settingsGroup.addView(toolButton("تعيين سحاب مساعداً افتراضياً", onAssistantRole))
        settingsGroup.addView(toolButton("إعدادات قراءة الشاشة والتحكم", {
            onOpenSettings(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS), "إعدادات إمكانية الوصول")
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

        val toolsGroup = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        toolsGroup.addView(toolButton("التطبيقات المثبتة", onShowApps))
        toolsGroup.addView(toolButton("ذاكرة التعلم الذكي", onShowLearning))
        toolsGroup.addView(toolButton("سجل التشخيص المحلي", onShowDiagnostics))
        val learningGroup = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        learningGroup.addView(toolButton("عرض ذاكرة التعلم الذكي", onShowLearning))
        val diagnosticsGroup = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        diagnosticsGroup.addView(toolButton("عرض سجل التشخيص المحلي", onShowDiagnostics))

        toolsPanel.addView(settingsGroup)
        toolsPanel.addView(toolsGroup)
        toolsPanel.addView(learningGroup)
        toolsPanel.addView(diagnosticsGroup)
        toolsPanel.addView(toolButton("إخفاء الأدوات", onHidePanel))
        toolsPanel.tag = listOf(settingsGroup, toolsGroup, learningGroup, diagnosticsGroup)

        listOf(
            title to dp(46),
            subtitle to dp(26),
            hologramView to dp(330),
            statusText to dp(48),
            toolsPanel to LinearLayout.LayoutParams.WRAP_CONTENT
        ).forEach { (view, height) ->
            content.addView(
                view,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, height)
                    .apply { bottomMargin = dp(8) }
            )
        }
        scroll.addView(content)
        root.addView(scroll, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))
        root.addView(
            transcriptText,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            ).apply {
                leftMargin = dp(22)
                rightMargin = dp(22)
                bottomMargin = dp(98)
            }
        )
        root.addView(
            microphoneControl,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                dp(84),
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            ).apply { bottomMargin = dp(8) }
        )
        return SahabMainScreen(root, statusText, transcriptText, listenButton, hologramView, toolsPanel)
    }

    private fun dp(value: Int): Int =
        (value * activity.resources.displayMetrics.density).toInt()
}
