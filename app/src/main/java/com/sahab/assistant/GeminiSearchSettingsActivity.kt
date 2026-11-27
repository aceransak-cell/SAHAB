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
        SahabGlassUi.applySystemBars(this)
        val content = SahabGlassUi.screen(this)
        SahabGlassUi.addFull(content, SahabGlassUi.hero(this,
            "SAHAB / INTELLIGENCE CONTROL", "إعدادات الذكاء",
            "مركز التحكم بالمحركات والرؤية والخصوصية والاتصال."
        ), bottom = 16)
        val selectedProviderStatus = SahabGlassUi.label(this,
            "المحرك النشط: " + if (ResearchProviderPreferences.current(this) == ResearchProvider.DEEPSEEK) "DeepSeek" else "Gemini",
            13f, true, SahabGlassUi.ACCENT)
        fun refreshProviderStatus() {
            selectedProviderStatus.text = "المحرك النشط: " +
                if (ResearchProviderPreferences.current(this) == ResearchProvider.DEEPSEEK) "DeepSeek" else "Gemini"
        }
        val cloudCard = SahabGlassUi.surface(this, 24f, true)
        SahabGlassUi.addFull(cloudCard, SahabGlassUi.label(this, "الرؤية وفهم الشاشة", 18f, true))
        SahabGlassUi.addFull(cloudCard, SahabGlassUi.body(this,
            "عند تفعيل التحليل السحابي، قد تُرسل لقطة شاشة التطبيق إلى Gemini بعد إخفاء حقول كلمات المرور ورموز التحقق، مع خريطة Accessibility ونص OCR. قد تبقى أسماء أو رسائل ظاهرة في الصورة. لا تفعّل ذلك إلا إذا وافقت على مشاركة محتوى الشاشة مع Google."
        ))
        val cloudVisionConsent = CheckBox(this).apply {
            text = "أوافق على إرسال لقطات الشاشة إلى Gemini لتحليل الأزرار والأيقونات المجهولة"
            isChecked = ScreenVisionPreferences.isCloudAnalysisEnabled(this@GeminiSearchSettingsActivity)
            textSize = 13f
            setTextColor(SahabGlassUi.TEXT)
            buttonTintList = android.content.res.ColorStateList.valueOf(SahabGlassUi.ACCENT)
            setOnCheckedChangeListener { _, checked ->
                ScreenVisionPreferences.setCloudAnalysisEnabled(this@GeminiSearchSettingsActivity, checked)
            }
        }
        cloudCard.addView(cloudVisionConsent)
        SahabGlassUi.addFull(content, cloudCard, bottom = 16)

        val geminiCard = SahabGlassUi.surface(this, 24f, true)
        SahabGlassUi.addFull(geminiCard, SahabGlassUi.label(this, "Google Gemini", 19f, true))
        SahabGlassUi.addFull(geminiCard, SahabGlassUi.body(this,
            "مفتاح Gemini يُحفظ مشفّراً على هذا الجهاز عبر Android Keystore، ولا يُكتب في مستودع GitHub."
        ))
        val keyInput = SahabGlassUi.field(this, "مفتاح Gemini API", true)
        SahabGlassUi.addFull(geminiCard, keyInput)
        SahabGlassUi.addFull(geminiCard, SahabGlassUi.chip(this,
            if (GeminiApiKeyVault.isConfigured(this)) "مفتاح محفوظ ومشفّر" else "لم يتم إعداد مفتاح",
            if (GeminiApiKeyVault.isConfigured(this)) SahabGlassUi.SUCCESS else SahabGlassUi.WARNING))
        SahabGlassUi.addFull(geminiCard, SahabGlassUi.action(this, "حفظ مفتاح Gemini على الجهاز", true) {
            if (GeminiApiKeyVault.save(this, keyInput.text?.toString().orEmpty())) {
                keyInput.text?.clear()
                Toast.makeText(this, "حُفظ المفتاح بشكل مشفّر.", Toast.LENGTH_LONG).show()
            } else Toast.makeText(this, "المفتاح فارغ أو غير صالح.", Toast.LENGTH_LONG).show()
        })
        SahabGlassUi.addFull(geminiCard, SahabGlassUi.action(this, "تفعيل Gemini كمحرك البحث") {
            ResearchProviderPreferences.set(this, ResearchProvider.GEMINI)
            refreshProviderStatus()
            Toast.makeText(this, "أصبح Gemini محرك البحث المحدد.", Toast.LENGTH_LONG).show()
        })
        SahabGlassUi.addFull(geminiCard, SahabGlassUi.action(this, "إدارة مفتاح Google AI Studio") {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/app/apikey")))
        })
        SahabGlassUi.addFull(geminiCard, SahabGlassUi.action(this, "حذف مفتاح Gemini المحفوظ") {
            GeminiApiKeyVault.clear(this)
            keyInput.text?.clear()
            Toast.makeText(this, "حُذف المفتاح المحفوظ من سحاب.", Toast.LENGTH_LONG).show()
        })
        SahabGlassUi.addFull(content, geminiCard, bottom = 16)

        val deepSeekCard = SahabGlassUi.surface(this, 24f, true)
        SahabGlassUi.addFull(deepSeekCard, SahabGlassUi.label(this, "DeepSeek", 19f, true))
        SahabGlassUi.addFull(deepSeekCard, SahabGlassUi.body(this,
            "مزود اختياري مستقل. لا يمكن اختياره كمحرك نشط قبل إعداد مفتاح صالح."
        ))
        val deepSeekKeyInput = SahabGlassUi.field(this, "مفتاح DeepSeek API", true)
        SahabGlassUi.addFull(deepSeekCard, deepSeekKeyInput)
        SahabGlassUi.addFull(deepSeekCard, SahabGlassUi.chip(this,
            if (DeepSeekApiKeyVault.isConfigured(this)) "مفتاح محفوظ ومشفّر" else "مفتاح غير مضبوط",
            if (DeepSeekApiKeyVault.isConfigured(this)) SahabGlassUi.SUCCESS else SahabGlassUi.WARNING))
        SahabGlassUi.addFull(deepSeekCard, SahabGlassUi.action(this, "حفظ مفتاح DeepSeek على الجهاز", true) {
            if (DeepSeekApiKeyVault.save(this, deepSeekKeyInput.text?.toString().orEmpty())) {
                deepSeekKeyInput.text?.clear()
                Toast.makeText(this, "حُفظ مفتاح DeepSeek بشكل مشفّر.", Toast.LENGTH_LONG).show()
            } else Toast.makeText(this, "المفتاح فارغ أو غير صالح.", Toast.LENGTH_LONG).show()
        })
        SahabGlassUi.addFull(deepSeekCard, SahabGlassUi.action(this, "فتح منصة DeepSeek لإدارة المفتاح") {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://platform.deepseek.com/")))
        })
        SahabGlassUi.addFull(deepSeekCard, SahabGlassUi.action(this, "تفعيل DeepSeek كمحرك البحث") {
            if (!DeepSeekApiKeyVault.isConfigured(this)) {
                Toast.makeText(this, "أضف مفتاح DeepSeek أولاً.", Toast.LENGTH_LONG).show()
            } else {
                ResearchProviderPreferences.set(this, ResearchProvider.DEEPSEEK)
                refreshProviderStatus()
                Toast.makeText(this, "أصبح DeepSeek محرك البحث المحدد.", Toast.LENGTH_LONG).show()
            }
        })
        SahabGlassUi.addFull(deepSeekCard, SahabGlassUi.action(this, "حذف مفتاح DeepSeek المحفوظ") {
            DeepSeekApiKeyVault.clear(this)
            deepSeekKeyInput.text?.clear()
            if (ResearchProviderPreferences.current(this) == ResearchProvider.DEEPSEEK) {
                ResearchProviderPreferences.set(this, ResearchProvider.GEMINI)
            }
            refreshProviderStatus()
            Toast.makeText(this, "حُذف مفتاح DeepSeek، وعاد البحث إلى Gemini.", Toast.LENGTH_LONG).show()
        })
        SahabGlassUi.addFull(content, deepSeekCard, bottom = 16)

        val systemCard = SahabGlassUi.surface(this, 24f, false)
        SahabGlassUi.addFull(systemCard, SahabGlassUi.label(this, "حالة المزوّد والإشعارات", 16f, true))
        SahabGlassUi.addFull(systemCard, selectedProviderStatus)
        SahabGlassUi.addFull(systemCard, SahabGlassUi.body(this,
            "تُحفظ مفاتيح API في مخزن محلي مشفّر. قد يخضع استخدام Gemini أو DeepSeek لحدود أو رسوم منفصلة؛ راجع الأسعار وسياسات كل مزود."
        ))
        SahabGlassUi.addFull(systemCard, SahabGlassUi.action(this, "فتح دفاتر المعرفة المحلية") {
            startActivity(Intent(this, KnowledgeNotebookActivity::class.java))
        })
        SahabGlassUi.addFull(systemCard, SahabGlassUi.action(this, "إدارة إشعارات البحث والملخصات") {
            requestNotificationPermission()
        })
        SahabGlassUi.addFull(content, systemCard, bottom = 20)
        SahabGlassUi.addFull(content, SahabGlassUi.action(this, "العودة إلى سحاب") { finish() })
        setContentView(SahabGlassUi.scrollRoot(this, content))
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
