package com.sahab.assistant

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class GeminiSearchSettingsActivity : Activity() {
    private companion object {
        const val REQUEST_NOTIFICATIONS = 8102
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.TOP
            setPadding(dp(20), dp(24), dp(20), dp(24))
            setBackgroundColor(Color.WHITE)
        }
        root.addView(label("إعداد البحث الذكي", 24f, true))
        root.addView(label(
            "اختر محرك البحث الذكي لسحاب: Gemini أو DeepSeek. يحتفظ كل مزود بمفتاح API منفصل ومشفّر على هذا الجهاز. لا تُرسل مفاتيحك إلى مستودع GitHub.",
            16f, false
        ).apply { setPadding(0, dp(14), 0, dp(14)) })
        root.addView(label(
            "فهم الشاشة والأزرار غير المعروفة",
            19f, true
        ).apply { setPadding(0, dp(18), 0, dp(6)) })
        root.addView(label(
            "عند تفعيل الخيار، يمكن إرسال لقطة شاشة التطبيق إلى Gemini بعد إخفاء حقول كلمات المرور ورموز التحقق، مع خريطة Accessibility ونص OCR. قد تبقى أسماء أو رسائل ظاهرة في الصورة؛ لا تفعّله إلا إذا وافقت على مشاركة محتوى الشاشة مع Google.",
            14f, false
        ).apply { setPadding(0, dp(4), 0, dp(8)) })
        val cloudVisionConsent = CheckBox(this).apply {
            text = "أوافق على إرسال لقطات الشاشة إلى Gemini لتحليل الأزرار والأيقونات المجهولة"
            isChecked = ScreenVisionPreferences.isCloudAnalysisEnabled(this@GeminiSearchSettingsActivity)
            textSize = 14f
            setOnCheckedChangeListener { _, checked ->
                ScreenVisionPreferences.setCloudAnalysisEnabled(this@GeminiSearchSettingsActivity, checked)
            }
        }
        root.addView(cloudVisionConsent)
        val selectedProviderStatus = label(
            "محرك البحث المحدد حالياً: " +
                if (ResearchProviderPreferences.current(this) == ResearchProvider.DEEPSEEK) "DeepSeek" else "Gemini",
            14f, true
        ).apply { setPadding(0, dp(16), 0, dp(8)) }
        fun refreshProviderStatus() {
            selectedProviderStatus.text = "محرك البحث المحدد حالياً: " +
                if (ResearchProviderPreferences.current(this) == ResearchProvider.DEEPSEEK) "DeepSeek" else "Gemini"
        }
        val keyInput = EditText(this).apply {
            hint = "مفتاح Gemini API"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
        }
        root.addView(keyInput)
        root.addView(label(
            if (GeminiApiKeyVault.isConfigured(this)) "يوجد مفتاح محفوظ ومشفّر على هذا الجهاز."
            else "لم يتم إعداد مفتاح بعد.",
            14f, false
        ).apply { setPadding(0, dp(8), 0, dp(12)) })
        root.addView(button("حفظ المفتاح على هذا الجهاز") {
            if (GeminiApiKeyVault.save(this, keyInput.text?.toString().orEmpty())) {
                keyInput.text?.clear()
                Toast.makeText(this, "حُفظ المفتاح بشكل مشفّر.", Toast.LENGTH_LONG).show()
                finish()
            } else {
                Toast.makeText(this, "المفتاح فارغ أو غير صالح.", Toast.LENGTH_LONG).show()
            }
        })
        root.addView(button("استخدم Gemini للبحث في الويب") {
            ResearchProviderPreferences.set(this, ResearchProvider.GEMINI)
            refreshProviderStatus()
            Toast.makeText(this, "أصبح Gemini محرك البحث المحدد.", Toast.LENGTH_LONG).show()
        })
        root.addView(button("إنشاء أو إدارة مفتاح Google") {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/app/apikey")))
        })

        root.addView(label("محرك DeepSeek (اختياري)", 19f, true).apply {
            setPadding(0, dp(22), 0, dp(8))
        })
        root.addView(label(
            if (DeepSeekApiKeyVault.isConfigured(this)) "يوجد مفتاح DeepSeek محفوظ ومشفّر."
            else "لم يتم إعداد مفتاح DeepSeek بعد.",
            14f, false
        ).apply { setPadding(0, dp(6), 0, dp(8)) })
        val deepSeekKeyInput = EditText(this).apply {
            hint = "مفتاح DeepSeek API"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
        }
        root.addView(deepSeekKeyInput)
        root.addView(button("حفظ مفتاح DeepSeek على هذا الجهاز") {
            if (DeepSeekApiKeyVault.save(this, deepSeekKeyInput.text?.toString().orEmpty())) {
                deepSeekKeyInput.text?.clear()
                Toast.makeText(this, "حُفظ مفتاح DeepSeek بشكل مشفّر.", Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(this, "المفتاح فارغ أو غير صالح.", Toast.LENGTH_LONG).show()
            }
        })
        root.addView(button("فتح منصة DeepSeek لإدارة المفتاح") {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://platform.deepseek.com/")))
        })
        root.addView(button("استخدم DeepSeek للبحث في الويب") {
            if (!DeepSeekApiKeyVault.isConfigured(this)) {
                Toast.makeText(this, "أضف مفتاح DeepSeek أولاً.", Toast.LENGTH_LONG).show()
            } else {
                ResearchProviderPreferences.set(this, ResearchProvider.DEEPSEEK)
                refreshProviderStatus()
                Toast.makeText(this, "أصبح DeepSeek محرك البحث المحدد.", Toast.LENGTH_LONG).show()
            }
        })
        root.addView(button("حذف مفتاح DeepSeek المحفوظ") {
            DeepSeekApiKeyVault.clear(this)
            deepSeekKeyInput.text?.clear()
            if (ResearchProviderPreferences.current(this) == ResearchProvider.DEEPSEEK) {
                ResearchProviderPreferences.set(this, ResearchProvider.GEMINI)
            }
            refreshProviderStatus()
            Toast.makeText(this, "حُذف مفتاح DeepSeek، وعاد البحث إلى Gemini.", Toast.LENGTH_LONG).show()
        })
        root.addView(selectedProviderStatus)
        root.addView(button("فتح دفاتر المعرفة المحلية") {
            startActivity(Intent(this, KnowledgeNotebookActivity::class.java))
        })
        root.addView(button("السماح بإشعارات البحث والملخصات") {
            requestNotificationPermission()
        })
        root.addView(button("حذف المفتاح المحفوظ") {
            GeminiApiKeyVault.clear(this)
            keyInput.text?.clear()
            Toast.makeText(this, "حُذف المفتاح المحفوظ من سحاب.", Toast.LENGTH_LONG).show()
        })
        root.addView(label(
            "تنبيه: مفاتيح API لا تُرفع إلى مستودع SAHAB وتُخزّن مشفّرة باستخدام Android Keystore. استخدام Gemini أو DeepSeek API قد يخضع لحدود أو رسوم منفصلة حسب حسابك وخطتك؛ راجع الأسعار قبل الاستخدام.",
            13f, false
        ).apply { setPadding(0, dp(18), 0, 0) })
        setContentView(root)
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                REQUEST_NOTIFICATIONS
            )
        } else {
            openNotificationSettings()
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQUEST_NOTIFICATIONS) return
        val granted = grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED
        Toast.makeText(
            this,
            if (granted) "تم السماح بإشعارات سحاب." else "لم يُمنح إذن الإشعارات؛ يمكنك تفعيله من إعدادات التطبيق.",
            Toast.LENGTH_LONG
        ).show()
        if (!granted) openNotificationSettings()
    }

    private fun openNotificationSettings() {
        startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        })
    }

    private fun label(value: String, size: Float, bold: Boolean) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(Color.BLACK)
        textDirection = android.view.View.TEXT_DIRECTION_RTL
        gravity = Gravity.RIGHT
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        setLineSpacing(dp(4).toFloat(), 1.05f)
    }

    private fun button(value: String, action: () -> Unit) = Button(this).apply {
        text = value
        isAllCaps = false
        setOnClickListener { action() }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
