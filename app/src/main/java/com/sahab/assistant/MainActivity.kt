package com.sahab.assistant

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.SpeechRecognizer
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var statusText: TextView
    private lateinit var transcriptText: TextView
    private lateinit var listenButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildInterface()
        requestRequiredPermissions()
    }

    override fun onResume() {
        super.onResume()
        refreshListeningState()
        handlePendingContactSelection()
    }

    private fun buildInterface() {
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(28, 36, 28, 28)
            setBackgroundColor(0xFFF5F2FA.toInt())
        }
        val logo = TextView(this).apply { text = "🌩️"; textSize = 64f; gravity = Gravity.CENTER }
        val title = TextView(this).apply {
            text = "سحاب"; textSize = 32f; setTextColor(0xFF34245E.toInt()); gravity = Gravity.CENTER
        }
        val subtitle = TextView(this).apply {
            text = "مساعدك الصوتي للتحكم بالهاتف"; textSize = 16f
            setTextColor(0xFF625B71.toInt()); gravity = Gravity.CENTER
        }
        statusText = TextView(this).apply {
            text = "جاهز"; textSize = 17f; gravity = Gravity.CENTER; setPadding(8, 28, 8, 18)
        }
        listenButton = Button(this).apply {
            text = "ابدأ الاستماع"; textSize = 18f; setOnClickListener { toggleListening() }
        }
        val accessibilityButton = Button(this).apply {
            text = "تفعيل قراءة الشاشة والتحكم"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }
        val batteryButton = Button(this).apply {
            text = "إعدادات البطارية"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.parse("package:" + packageName)
                })
            }
        }
        val brightnessButton = Button(this).apply {
            text = "السماح بالتحكم بالإضاءة"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                    data = Uri.parse("package:" + packageName)
                })
            }
        }
        val contactsButton = Button(this).apply {
            text = "السماح بقراءة جهات الاتصال"
            setOnClickListener {
                if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), REQUEST_CONTACTS)
                } else statusText.text = "إذن جهات الاتصال مفعّل"
            }
        }
        val appsButton = Button(this).apply {
            text = "التطبيقات المثبتة"
            setOnClickListener { showInstalledApps() }
        }
        val diagnosticsButton = Button(this).apply {
            text = "سجل التشخيص المحلي"
            setOnClickListener { showDiagnostics() }
        }
        val learningButton = Button(this).apply {
            text = "ذاكرة التعلم الذكي"
            setOnClickListener { showLearningMemory() }
        }
        val localSpeechButton = Button(this).apply {
            text = if (getSharedPreferences(SahabVoiceService.PREFS, MODE_PRIVATE)
                    .getBoolean(SahabVoiceService.KEY_LOCAL_ONLY, false))
                "وضع الصوت: محلي فقط" else "وضع الصوت: محلي أولاً مع السماح بمزود النظام"
            setOnClickListener {
                val prefs = getSharedPreferences(SahabVoiceService.PREFS, MODE_PRIVATE)
                val localOnly = !prefs.getBoolean(SahabVoiceService.KEY_LOCAL_ONLY, false)
                prefs.edit().putBoolean(SahabVoiceService.KEY_LOCAL_ONLY, localOnly).apply()
                text = if (localOnly) "وضع الصوت: محلي فقط" else "وضع الصوت: محلي أولاً مع السماح بمزود النظام"
                statusText.text = if (prefs.getBoolean(SahabVoiceService.KEY_LISTENING, false))
                    "تم تغيير التفضيل. أوقف الاستماع وأعد تشغيله لتطبيق المحرك الجديد."
                else "تم حفظ تفضيل التعرف الصوتي."
            }
        }
        transcriptText = TextView(this).apply {
            text = "ستظهر هنا آخر حالة لسحاب. الإملاء والإرسال لا ينفذان إلا بأمر صريح."
            textSize = 16f; setTextColor(0xFF34245E.toInt()); setPadding(16, 22, 16, 22)
            setBackgroundColor(0xFFEAE5F4.toInt())
        }
        val note = TextView(this).apply {
            text = "يعمل الاستماع عبر خدمة ميكروفون أمامية مع إشعار دائم بعد تشغيله من هنا. فعّل إمكانية الوصول لقراءة الشاشة والضغط والتمرير. قد يقيّد Android أو الشركة المصنّعة استمرار الخدمة. سقف الإضاءة 10%."
            textSize = 13f; setTextColor(0xFF625B71.toInt()); setPadding(8, 24, 8, 8)
        }
        listOf(logo, title, subtitle, statusText, listenButton, accessibilityButton,
            batteryButton, brightnessButton, contactsButton, appsButton, diagnosticsButton, learningButton, localSpeechButton, transcriptText, note).forEach { view ->
            content.addView(view, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 12 })
        }
        scroll.addView(content)
        setContentView(scroll)
    }

    private fun showInstalledApps() {
        val apps = AppCatalog.installedApps(this)
        if (apps.isEmpty()) {
            AlertDialog.Builder(this).setMessage("لم يتمكن Android من عرض التطبيقات المثبتة.")
                .setPositiveButton("حسناً", null).show()
            return
        }
        val labelCounts = apps.groupingBy { it.label }.eachCount()
        val labels = apps.map { app ->
            if ((labelCounts[app.label] ?: 0) > 1) app.label + " · " +
                (app.launchIntent.component?.className?.substringAfterLast('.') ?: app.packageName.substringAfterLast('.'))
            else app.label
        }
        AlertDialog.Builder(this)
            .setTitle("التطبيقات المثبتة على الهاتف")
            .setItems(labels.toTypedArray()) { _, which ->
                AppCatalog.rememberChoice(this, apps[which])
                try {
                    startActivity(apps[which].launchIntent)
                    statusText.text = "طلبت فتح " + apps[which].label
                } catch (_: Exception) {
                    statusText.text = "تعذر فتح " + apps[which].label
                }
            }
            .setNegativeButton("إغلاق", null)
            .show()
    }

    private fun showDiagnostics() {
        AlertDialog.Builder(this)
            .setTitle("سجل سحاب المحلي")
            .setMessage(SahabDiagnostics.recent(this))
            .setPositiveButton("مسح السجل") { _, _ ->
                SahabDiagnostics.clear(this)
                statusText.text = "تم مسح سجل التشخيص المحلي."
            }
            .setNegativeButton("إغلاق", null)
            .show()
    }

    private fun showLearningMemory() {
        AlertDialog.Builder(this)
            .setTitle("ذاكرة التعلم المحلي")
            .setMessage(SkillMemory.summary(this))
            .setPositiveButton("مسح ذاكرة الخبرة") { _, _ ->
                SkillMemory.clear(this)
                statusText.text = "تم مسح إحصاءات التعلم المحلي."
            }
            .setNegativeButton("إغلاق", null)
            .show()
    }

    private fun requestRequiredPermissions() {
        val missing = mutableListOf<String>()
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            missing.add(Manifest.permission.RECORD_AUDIO)
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            missing.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (missing.isNotEmpty()) requestPermissions(missing.toTypedArray(), REQUEST_INITIAL)
    }

    private fun toggleListening() {
        val prefs = getSharedPreferences(SahabVoiceService.PREFS, MODE_PRIVATE)
        val isListening = prefs.getBoolean(SahabVoiceService.KEY_LISTENING, false)
        if (isListening) {
            startService(Intent(this, SahabVoiceService::class.java).setAction(SahabVoiceService.ACTION_STOP))
            statusText.text = "طلبت إيقاف الاستماع"
            refreshListeningState()
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_AUDIO)
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            statusText.text = "لا تتوفر خدمة التعرف على الصوت في الهاتف"
            return
        }
        try {
            startForegroundService(Intent(this, SahabVoiceService::class.java).setAction(SahabVoiceService.ACTION_START))
            statusText.text = "جارٍ تشغيل الاستماع..."
            listenButton.text = "إيقاف الاستماع"
        } catch (_: Exception) {
            statusText.text = "تعذر بدء خدمة الاستماع. افتح التطبيق وامنح الأذونات المطلوبة."
        }
    }

    private fun refreshListeningState() {
        val prefs = getSharedPreferences(SahabVoiceService.PREFS, MODE_PRIVATE)
        val listening = prefs.getBoolean(SahabVoiceService.KEY_LISTENING, false)
        listenButton.text = if (listening) "إيقاف الاستماع" else "ابدأ الاستماع"
        statusText.text = prefs.getString(SahabVoiceService.KEY_STATUS, "جاهز") ?: "جاهز"
        transcriptText.text = if (listening) {
            "سحاب نشط في الخلفية. استخدم أوامرك داخل ChatGPT أو التطبيقات الأخرى."
        } else {
            "سحاب متوقف عن الاستماع. اضغط ابدأ الاستماع لتشغيله."
        }
    }

    private fun handlePendingContactSelection() {
        val prefs = getSharedPreferences(SahabVoiceService.PREFS, MODE_PRIVATE)
        val name = prefs.getString(SahabVoiceService.KEY_PENDING_CONTACT, null) ?: return
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            statusText.text = "امنح إذن جهات الاتصال لاختيار الشخص: " + name
            requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), REQUEST_CONTACTS)
            return
        }
        prefs.edit().remove(SahabVoiceService.KEY_PENDING_CONTACT).apply()
        val matches = try { ContactLookup.find(this, name) } catch (_: Exception) { emptyList() }
        when (matches.size) {
            0 -> statusText.text = "لم أجد جهة اتصال باسم " + name
            1 -> openDialer(matches.first())
            else -> AlertDialog.Builder(this)
                .setTitle("أي شخص تقصد؟")
                .setItems(matches.map { it.name + " — " + it.phone }.toTypedArray()) { _, which ->
                    openDialer(matches[which])
                }
                .setNegativeButton("إلغاء", null)
                .show()
        }
    }

    private fun openDialer(contact: SahabContactMatch) {
        statusText.text = "فتح الاتصال مع " + contact.name + ". راجع الرقم واضغط اتصال."
        startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(contact.phone))))
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_AUDIO || requestCode == REQUEST_INITIAL) {
            statusText.text = if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                "إذن الميكروفون متاح. اضغط ابدأ الاستماع."
            } else "يحتاج سحاب إلى إذن الميكروفون."
        }
        if (requestCode == REQUEST_CONTACTS) {
            statusText.text = if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
                "إذن جهات الاتصال مفعّل"
            } else "لم تمنح إذن جهات الاتصال"
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) handlePendingContactSelection()
        }
    }

    companion object {
        private const val REQUEST_INITIAL = 100
        private const val REQUEST_AUDIO = 101
        private const val REQUEST_CONTACTS = 102
    }
}
