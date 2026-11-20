package com.sahab.assistant

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.core.content.FileProvider
import java.io.File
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
    private var pendingCameraFile: File? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildInterface()
        requestRequiredPermissions()
        when (intent?.action) {
            ACTION_CAPTURE_QUESTION_PAGE -> captureTextImage()
            ACTION_PICK_QUESTION_IMAGE -> pickQuestionImage()
        }
    }

    override fun onResume() {
        super.onResume()
        refreshListeningState()
        handlePendingContactSelection()
        continueFirstRunSpecialAccessSetup()
    }

    private fun buildInterface() {
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(28, 36, 28, 28)
            setBackgroundColor(0xFFF5F2FA.toInt())
        }
        val logo = TextView(this).apply { text = "س"; textSize = 64f; gravity = Gravity.CENTER }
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
            text = "يعمل الاستماع عبر خدمة ميكروفون أمامية مع إشعار دائم بعد تشغيله من هنا. فعّل إمكانية الوصول لقراءة الشاشة والضغط والتمرير. قد يقيّد Android أو الشركة المصنّعة استمرار الخدمة. يمكن التحكم بالسطوع بين 1% و100%."
            textSize = 13f; setTextColor(0xFF625B71.toInt()); setPadding(8, 24, 8, 8)
        }
        listOf(logo, title, subtitle, statusText, listenButton, accessibilityButton,
            batteryButton, brightnessButton, contactsButton, diagnosticsButton, learningButton, localSpeechButton, transcriptText, note).forEach { view ->
            content.addView(view, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 12 })
        }
        scroll.addView(content)
        setContentView(scroll)
    }


    private fun captureTextImage() {
        try {
            val directory = File(cacheDir, "camera").apply { mkdirs() }
            val image = File.createTempFile("sahab_capture_", ".jpg", directory)
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", image)
            pendingCameraFile = image
            val intent = Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE).apply {
                putExtra(android.provider.MediaStore.EXTRA_OUTPUT, uri)
                clipData = ClipData.newUri(contentResolver, "SAHAB camera image", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }
            if (intent.resolveActivity(packageManager) == null) {
                image.delete()
                pendingCameraFile = null
                statusText.text = "لا يوجد تطبيق كاميرا متاح."
                return
            }
            startActivityForResult(intent, REQUEST_CAMERA_CAPTURE)
            statusText.text = "التقط الصورة؛ سيحلل سحاب النص محلياً."
        } catch (error: Exception) {
            statusText.text = "تعذر فتح الكاميرا: ${error.message ?: "خطأ"}"
        }
    }

    private fun pickQuestionImage() {
        val picker = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            startActivityForResult(picker, REQUEST_PICK_QUESTION_IMAGE)
            statusText.text = "اختر الصورة أو لقطة الشاشة التي التقطتها."
        } catch (_: Exception) {
            statusText.text = "تعذر فتح معرض الصور."
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_PICK_QUESTION_IMAGE) {
            val uri = if (resultCode == RESULT_OK) data?.data else null
            if (uri == null) {
                statusText.text = "لم يتم اختيار صورة."
                return
            }
            try {
                val directory = File(cacheDir, "camera").apply { mkdirs() }
                val image = File.createTempFile("sahab_import_", ".img", directory)
                contentResolver.openInputStream(uri)?.use { input ->
                    image.outputStream().use { output -> input.copyTo(output) }
                } ?: error("تعذر قراءة الصورة المختارة")
                processQuestionImage(image)
            } catch (error: Exception) {
                statusText.text = "تعذر استيراد الصورة: ${error.message ?: "خطأ"}"
            }
            return
        }
        if (requestCode != REQUEST_CAMERA_CAPTURE) return
        val image = pendingCameraFile
        pendingCameraFile = null
        if (resultCode != RESULT_OK || image == null || !image.exists() || image.length() == 0L) {
            image?.delete()
            statusText.text = "تم إلغاء التصوير أو لم تُحفظ الصورة."
            return
        }
        processQuestionImage(image)
    }

    private fun processQuestionImage(image: File) {
        statusText.text = "أحلل الصورة محلياً بالعربية والإنجليزية والروسية..."
        CameraOcrEngine.recognize(this, image) { extracted ->
            image.delete()
            if (extracted.isBlank() || extracted.startsWith("تعذر استخراج النص:") ||
                extracted == "لم أجد نصاً واضحاً في الصورة.") {
                statusText.text = extracted.ifBlank { "لم أجد نصاً واضحاً في الصورة." }
                transcriptText.text = statusText.text
                return@recognize
            }
            transcriptText.text = "النص المستخرج محلياً:\n\n$extracted"
            val clipboard = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("SAHAB OCR", extracted))
            statusText.text = "استخرجت النص ونسخته إلى الحافظة محلياً. أفتح ChatGPT..."
            sendExtractedTextToChatGPT(extracted)
        }
    }

    private fun showExtractedText(extracted: String) {
        val body = TextView(this).apply {
            text = extracted
            textSize = 16f
            setTextIsSelectable(true)
            setPadding(24, 16, 24, 16)
        }
        AlertDialog.Builder(this)
            .setTitle("النص المستخرج")
            .setView(ScrollView(this).apply { addView(body) })
            .setPositiveButton("نسخ النص") { _, _ ->
                val clipboard = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("SAHAB OCR", extracted))
                statusText.text = "نُسخ النص المستخرج."
            }
            .setNeutralButton("مشاركة النص") { _, _ ->
                val share = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, "نص مستخرج من صورة. أريد فهمه وشرحه لأغراض الدراسة والمراجعة:\n\n$extracted")
                }
                startActivity(Intent.createChooser(share, "مشاركة النص المستخرج"))
            }
            .setNegativeButton("إغلاق", null)
            .show()
        statusText.text = "اكتمل استخراج النص محلياً؛ لم تُرفع الصورة إلى خادم."
    }

    private fun sendExtractedTextToChatGPT(extracted: String) {
        val prompt = """
            Пожалуйста, реши это задание и объясни ответ простыми словами на русском языке.
            Дай краткое решение по шагам. Сначала напиши готовый ответ, затем коротко объясни ход решения.
            Если текст содержит несколько вопросов, пронумеруй ответы.

            Текст задания:
            $extracted
        """.trimIndent()
        val launched = SahabAccessibilityService.launchApp("com.openai.chatgpt")
        if (!launched) {
            val launchIntent = packageManager.getLaunchIntentForPackage("com.openai.chatgpt")
            if (launchIntent == null) {
                statusText.text = "لم أجد تطبيق ChatGPT مثبتاً. احتفظت بالنص المستخرج داخل سحاب."
                return
            }
            try {
                startActivity(launchIntent)
            } catch (_: Exception) {
                statusText.text = "تعذر فتح ChatGPT. النص المستخرج محفوظ في شاشة سحاب."
                return
            }
        }
        val handler = Handler(Looper.getMainLooper())
        var attempts = 0
        fun continueSend() {
            attempts++
            if (!SahabAccessibilityService.isPackageForeground("com.openai.chatgpt")) {
                if (attempts < 12) handler.postDelayed({ continueSend() }, 700L)
                else statusText.text = "فتحت طلب ChatGPT لكن لم أتحقق من ظهوره. فعّل خدمة إمكانية الوصول ثم أعد المحاولة."
                return
            }
            if (!SahabAccessibilityService.typeIntoMessageField(prompt)) {
                if (attempts < 12) handler.postDelayed({ continueSend() }, 700L)
                else statusText.text = "ظهر ChatGPT لكن لم أتعرف على خانة الرسالة. لم أضغط إرسال."
                return
            }
            statusText.text = "أدخلت السؤال في ChatGPT. أرسل الآن..."
            handler.postDelayed({
                val sent = SahabAccessibilityService.sendMessage()
                statusText.text = if (sent) {
                    "ضغط سحاب زر الإرسال في ChatGPT. انتظر ظهور الإجابة."
                } else {
                    "كتبت السؤال في ChatGPT لكن لم أتعرف على زر الإرسال؛ لم أكرر الضغط. أرسل يدوياً."
                }
            }, 650L)
        }
        handler.postDelayed({ continueSend() }, 1100L)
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
            val duplicateSuffix = if ((labelCounts[app.label] ?: 0) > 1) {
                " · " + (app.launchIntent.component?.className?.substringAfterLast('.') ?: app.packageName.substringAfterLast('.'))
            } else ""
            val profileSuffix = if (app.profileLabel == "الشخصي") "" else " · " + app.profileLabel
            app.label + profileSuffix + duplicateSuffix
        }
        AlertDialog.Builder(this)
            .setTitle("التطبيقات المثبتة على الهاتف")
            .setItems(labels.toTypedArray()) { _, which ->
                AppCatalog.rememberChoice(this, apps[which])
                try {
                    val opened = AppCatalog.launch(this, apps[which])
                    statusText.text = if (opened != null) {
                        "طلبت فتح " + apps[which].label + " · " + apps[which].profileLabel
                    } else {
                        "تعذر فتح " + apps[which].label + " في " + apps[which].profileLabel
                    }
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

    private fun isSahabAccessibilityEnabled(): Boolean {
        val enabled = Settings.Secure.getString(
            contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty()
        val component = android.content.ComponentName(
            this, SahabAccessibilityService::class.java
        ).flattenToString()
        return enabled.split(':').any { it.equals(component, ignoreCase = true) }
    }

    private fun continueFirstRunSpecialAccessSetup() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
        val prefs = getSharedPreferences("sahab_first_run_setup", MODE_PRIVATE)
        if (!Settings.System.canWrite(this) &&
            !prefs.getBoolean("brightness_settings_opened", false)) {
            prefs.edit().putBoolean("brightness_settings_opened", true).apply()
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                    data = Uri.parse("package:$packageName")
                })
            } catch (_: Exception) {
                statusText.text = "افتح إعدادات تعديل إعدادات النظام واسمح لسحاب بالتحكم بالإضاءة."
            }
            return
        }
        if (!isSahabAccessibilityEnabled() &&
            !prefs.getBoolean("accessibility_settings_opened", false)) {
            prefs.edit().putBoolean("accessibility_settings_opened", true).apply()
            try {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            } catch (_: Exception) {
                statusText.text = "فعّل خدمة سحاب من إعدادات إمكانية الوصول لقراءة الشاشة والتحكم."
            }
        }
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
        PendingContactMemory.clear()
        statusText.text = "جهزت شاشة الاتصال. راجع الرقم واضغط اتصال."
        startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(contact.phone))))
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_AUDIO || requestCode == REQUEST_INITIAL) {
            statusText.text = if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                "إذن الميكروفون متاح."
            } else "يحتاج سحاب إلى إذن الميكروفون."
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                window.decorView.post { continueFirstRunSpecialAccessSetup() }
            }
        }
        if (requestCode == REQUEST_CONTACTS) {
            statusText.text = if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
                "إذن جهات الاتصال مفعّل"
            } else "لم تمنح إذن جهات الاتصال"
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) handlePendingContactSelection()
        }
    }

    companion object {
        const val ACTION_CAPTURE_QUESTION_PAGE = "com.sahab.assistant.action.CAPTURE_QUESTION_PAGE"
        const val ACTION_PICK_QUESTION_IMAGE = "com.sahab.assistant.action.PICK_QUESTION_IMAGE"
        private const val REQUEST_INITIAL = 100
        private const val REQUEST_AUDIO = 101
        private const val REQUEST_CONTACTS = 102
        private const val REQUEST_CAMERA_CAPTURE = 104
        private const val REQUEST_PICK_QUESTION_IMAGE = 105
    }
}
