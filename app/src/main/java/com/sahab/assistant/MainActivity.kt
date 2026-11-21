package com.sahab.assistant

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.role.RoleManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.FileProvider
import java.io.File

class MainActivity : Activity() {

    // --- State ---
    private lateinit var statusText: TextView
    private lateinit var transcriptText: TextView
    private lateinit var listenButton: Button
    private lateinit var hologramView: SahabHologramView
    private lateinit var toolsPanel: LinearLayout
    private var lastObservedServiceStatus: String? = null
    private var lastObservedPanel: String? = null
    private val uiRefreshRunnable = object : Runnable {
        override fun run() {
            if (isFinishing || isDestroyed) return
            refreshListeningState()
            mainHandler.postDelayed(this, 180L)
        }
    }
    private var pendingCameraFile: File? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var isUiBusy = false
    private var pendingAssistLaunch = false
    private var permissionRequestInProgress = false

    // --- Lifecycle ---
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildInterface()
        requestRequiredPermissions()
        handleLaunchAction(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchAction(intent)
    }

    override fun onResume() {
        super.onResume()
        refreshListeningState()
        mainHandler.removeCallbacks(uiRefreshRunnable)
        mainHandler.post(uiRefreshRunnable)
        handlePendingContactSelection()
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            continueFirstRunSpecialAccessSetup()
        }
    }

    override fun onPause() {
        mainHandler.removeCallbacks(uiRefreshRunnable)
        super.onPause()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        if (isFinishing) {
            pendingCameraFile?.let { if (it.exists()) it.delete() }
            pendingCameraFile = null
        }
        super.onDestroy()
    }

    private fun handleLaunchAction(intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_ASSIST -> startListeningFromAssist()
            ACTION_CAPTURE_QUESTION_PAGE -> captureTextImage()
            ACTION_PICK_QUESTION_IMAGE -> pickQuestionImage()
        }
    }

    // --- UI ---
    private fun buildInterface() {
        val scroll = ScrollView(this).apply { isFillViewport = true }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(22), dp(22), dp(22), dp(18))
            setBackgroundColor(0xFF050A18.toInt())
        }

        val title = TextView(this).apply {
            text = "سَحاب"
            textSize = 30f
            gravity = Gravity.CENTER
            setTextColor(0xFFE8F8FF.toInt())
            letterSpacing = 0.10f
        }
        val subtitle = TextView(this).apply {
            text = "مساعدك الصوتي"
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(0xFF82BFD7.toInt())
        }
        statusText = TextView(this).apply {
            text = "جاهز"
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(14), dp(8), dp(8))
            setTextColor(0xFF9CEEFF.toInt())
        }
        hologramView = SahabHologramView(this).apply {
            contentDescription = "الصورة الهولوغرافية التفاعلية لسحاب"
        }
        listenButton = Button(this).apply {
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
            setOnClickListener { withBusyGuard { toggleListening() } }
        }
        val microphoneControl = FrameLayout(this).apply {
            addView(
                listenButton,
                FrameLayout.LayoutParams(dp(68), dp(68), Gravity.CENTER)
            )
        }
        transcriptText = TextView(this).apply {
            text = "قل: يا سحاب، أظهر الأدوات أو افتح الإعدادات."
            textSize = 14f
            gravity = Gravity.CENTER
            visibility = View.GONE
            setTextColor(0xFFC5D9EA.toInt())
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setBackgroundColor(0xFF101B30.toInt())
            setTextIsSelectable(true)
        }

        toolsPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = android.view.View.GONE
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setBackgroundColor(0xFF0C1729.toInt())
        }

        fun toolButton(label: String, action: () -> Unit): Button =
            Button(this).apply {
                text = label
                textSize = 14f
                setTextColor(0xFFE1F5FF.toInt())
                backgroundTintList = android.content.res.ColorStateList.valueOf(0xFF1A3150.toInt())
                setOnClickListener { withBusyGuard(action) }
            }

        val settingsGroup = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        settingsGroup.addView(toolButton("تعيين سحاب مساعداً افتراضياً", ::requestAssistantRole))
        settingsGroup.addView(toolButton("إعدادات قراءة الشاشة والتحكم", {
            openSettingsSafe(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS), "إعدادات إمكانية الوصول")
        }))
        settingsGroup.addView(toolButton("إعدادات البطارية", {
            openSettingsSafe(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.parse("package:$packageName")
                },
                "تفاصيل التطبيق"
            )
        }))
        settingsGroup.addView(toolButton("السماح بالتحكم بسطوع الشاشة", {
            openSettingsSafe(
                Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                    data = Uri.parse("package:$packageName")
                },
                "إعدادات الكتابة على النظام"
            )
        }))
        settingsGroup.addView(toolButton("السماح بقراءة جهات الاتصال", ::requestContactsIfNeeded))

        val toolsGroup = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        toolsGroup.addView(toolButton("التطبيقات المثبتة", ::showInstalledApps))
        toolsGroup.addView(toolButton("ذاكرة التعلم الذكي", ::showLearningMemory))
        toolsGroup.addView(toolButton("سجل التشخيص المحلي", ::showDiagnostics))
        val learningGroup = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        learningGroup.addView(toolButton("عرض ذاكرة التعلم الذكي", ::showLearningMemory))
        val diagnosticsGroup = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        diagnosticsGroup.addView(toolButton("عرض سجل التشخيص المحلي", ::showDiagnostics))

        toolsPanel.addView(settingsGroup)
        toolsPanel.addView(toolsGroup)
        toolsPanel.addView(learningGroup)
        toolsPanel.addView(diagnosticsGroup)
        val closePanelButton = toolButton("إخفاء الأدوات") {
            getSharedPreferences(SahabVoiceService.PREFS, MODE_PRIVATE).edit()
                .putString(SahabVoiceService.KEY_UI_PANEL, "hidden").apply()
            refreshListeningState()
        }
        toolsPanel.addView(closePanelButton)
        toolsPanel.tag = listOf(settingsGroup, toolsGroup, learningGroup, diagnosticsGroup)

        listOf(
            title to dp(46),
            subtitle to dp(26),
            hologramView to dp(330),
            statusText to dp(48),
            microphoneControl to dp(76),
            transcriptText to dp(76),
            toolsPanel to LinearLayout.LayoutParams.WRAP_CONTENT
        ).forEach { (view, height) ->
            content.addView(
                view,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    height
                ).apply { bottomMargin = dp(8) }
            )
        }
        scroll.addView(content)
        setContentView(scroll)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    // --- Android assistant integration ---
    private fun requestAssistantRole() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            statusText.text = "تعيين المساعد الافتراضي يحتاج Android 10 أو أحدث."
            return
        }
        val roleManager = getSystemService(RoleManager::class.java)
        if (!roleManager.isRoleAvailable(RoleManager.ROLE_ASSISTANT)) {
            statusText.text = "ميزة المساعد الافتراضي غير متاحة من نظام Android على هذا الجهاز."
            return
        }
        if (roleManager.isRoleHeld(RoleManager.ROLE_ASSISTANT)) {
            statusText.text = "سحاب معيّن بالفعل كمساعد Android الافتراضي."
            return
        }
        try {
            startActivityForResult(
                roleManager.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT),
                REQUEST_ASSISTANT_ROLE
            )
        } catch (error: Exception) {
            statusText.text = "تعذر طلب تعيين سحاب كمساعد افتراضي: ${error.message ?: "خطأ غير معروف"}"
        }
    }

    private fun startListeningFromAssist() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            pendingAssistLaunch = true
            if (!permissionRequestInProgress) {
                permissionRequestInProgress = true
                requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_AUDIO)
            }
            statusText.text = "اسمح لسحاب باستخدام الميكروفون لإكمال الاستدعاء."
            return
        }
        val alreadyListening = getSharedPreferences(SahabVoiceService.PREFS, MODE_PRIVATE)
            .getBoolean(SahabVoiceService.KEY_LISTENING, false)
        if (alreadyListening) {
            statusText.text = "سحاب يعمل بالفعل ويستقبل الأوامر."
            return
        }
        try {
            startForegroundService(
                Intent(this, SahabVoiceService::class.java).setAction(SahabVoiceService.ACTION_START)
            )
            statusText.text = "تم استدعاء سحاب من Android. جارٍ تشغيل الاستماع..."
            listenButton.text = "■"
            listenButton.contentDescription = "إيقاف الاستماع"
        } catch (error: Exception) {
            statusText.text = "استُدعي سحاب، لكن تعذر تشغيل الميكروفون: ${error.message ?: "تحقق من الأذونات"}"
        }
    }

    // --- Actions ---
    private fun requestContactsIfNeeded() {
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
            statusText.text = "إذن جهات الاتصال مفعّل"
        } else {
            requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), REQUEST_CONTACTS)
        }
    }

    private fun openSettingsSafe(intent: Intent, label: String) {
        try {
            if (intent.resolveActivity(packageManager) == null) {
                statusText.text = "تعذر فتح $label على هذا الجهاز."
                return
            }
            startActivity(intent)
        } catch (error: Exception) {
            statusText.text = "تعذر فتح $label: ${error.message ?: "خطأ غير معروف"}"
        }
    }

    private fun withBusyGuard(block: () -> Unit) {
        if (isUiBusy) return
        isUiBusy = true
        try {
            block()
        } finally {
            mainHandler.postDelayed({ isUiBusy = false }, 350L)
        }
    }

    // --- Camera / Picker ---
    private fun captureTextImage() {
        try {
            val directory = File(cacheDir, "camera").apply { mkdirs() }
            val image = File.createTempFile("sahab_capture_", ".jpg", directory)
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", image)
            pendingCameraFile = image
            val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
                putExtra(MediaStore.EXTRA_OUTPUT, uri)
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
            pendingCameraFile?.delete()
            pendingCameraFile = null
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
        } catch (error: Exception) {
            statusText.text = "تعذر فتح معرض الصور: ${error.message ?: "خطأ غير معروف"}"
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (isFinishing || isDestroyed) return

        when (requestCode) {
            REQUEST_ASSISTANT_ROLE -> {
                val held = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                    getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_ASSISTANT)
                statusText.text = if (held) {
                    "تم تعيين سحاب كمساعد Android الافتراضي. يمكنك استدعاؤه من زر/إيماءة المساعد في الهاتف."
                } else {
                    "لم يتم تعيين سحاب كمساعد افتراضي. يمكنك المحاولة مجدداً من الزر."
                }
            }
            REQUEST_PICK_QUESTION_IMAGE -> {
                if (resultCode != RESULT_OK || data?.data == null) {
                    statusText.text = "لم يتم اختيار صورة."
                    return
                }
                try {
                    val directory = File(cacheDir, "camera").apply { mkdirs() }
                    val image = File.createTempFile("sahab_import_", ".img", directory)
                    contentResolver.openInputStream(data.data!!)?.use { input ->
                        image.outputStream().use { output -> input.copyTo(output) }
                    } ?: error("تعذر قراءة الصورة المختارة")
                    if (image.length() == 0L) {
                        image.delete()
                        statusText.text = "الملف المختار فارغ."
                        return
                    }
                    processQuestionImage(image)
                } catch (error: Exception) {
                    statusText.text = "تعذر استيراد الصورة: ${error.message ?: "خطأ"}"
                }
            }
            REQUEST_CAMERA_CAPTURE -> {
                val image = pendingCameraFile
                pendingCameraFile = null
                if (resultCode != RESULT_OK || image == null || !image.exists() || image.length() == 0L) {
                    image?.delete()
                    statusText.text = "تم إلغاء التصوير أو لم تُحفظ الصورة."
                    return
                }
                processQuestionImage(image)
            }
        }
    }

    private fun processQuestionImage(image: File) {
        statusText.text = "أحلل الصورة محلياً بالعربية والإنجليزية والروسية..."
        CameraOcrEngine.recognize(this, image) { extracted ->
            if (isFinishing || isDestroyed) {
                image.delete()
                return@recognize
            }
            image.delete()
            if (extracted.isBlank() ||
                extracted.startsWith("تعذر استخراج النص:") ||
                extracted == "لم أجد نصاً واضحاً في الصورة."
            ) {
                statusText.text = extracted.ifBlank { "لم أجد نصاً واضحاً في الصورة." }
                transcriptText.text = statusText.text
                transcriptText.visibility = View.VISIBLE
                return@recognize
            }
            transcriptText.text = "النص المستخرج محلياً:\n\n$extracted"
            transcriptText.visibility = View.VISIBLE
            copyToClipboard(extracted)
            statusText.text = "استخرجت النص ونسخته إلى الحافظة محلياً. أفتح ChatGPT..."
            sendExtractedTextToChatGPT(extracted)
        }
    }

    private fun copyToClipboard(text: String) {
        val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("SAHAB OCR", text))
    }

    private fun sendExtractedTextToChatGPT(extracted: String) {
        if (extracted.isBlank()) return
        val prompt = """
            Пожалуйста, реши это задание и объясни ответ простыми словами на русском языке.
            Дай краткое решение по шагам. Сначала напиши готовый ответ, затем коротко объясни ход решения.
            Если текст содержит несколько вопросов, пронумеруй ответы.

            Текст задания:
            $extracted
        """.trimIndent()

        if (!SahabAccessibilityService.launchApp(CHATGPT_PACKAGE)) {
            val launchIntent = packageManager.getLaunchIntentForPackage(CHATGPT_PACKAGE)
            if (launchIntent == null) {
                statusText.text = "لم أجد تطبيق ChatGPT مثبتاً. احتفظت بالنص المستخرج داخل سحاب."
                return
            }
            try {
                startActivity(launchIntent)
            } catch (error: Exception) {
                statusText.text = "تعذر فتح ChatGPT: ${error.message ?: "خطأ غير معروف"}"
                return
            }
        }
        waitForChatGptAndDraft(prompt)
    }

    private fun waitForChatGptAndDraft(prompt: String) {
        var attempts = 0
        val maxAttempts = 12
        val runnable = object : Runnable {
            override fun run() {
                if (isFinishing || isDestroyed) return
                attempts++
                if (!SahabAccessibilityService.isPackageForeground(CHATGPT_PACKAGE)) {
                    if (attempts < maxAttempts) {
                        mainHandler.postDelayed(this, 700L)
                    } else {
                        statusText.text =
                            "فتحت ChatGPT لكن لم أتحقق من ظهوره. النص المستخرج ما زال محفوظاً داخل سحاب."
                    }
                    return
                }
                if (!SahabAccessibilityService.typeIntoMessageField(prompt)) {
                    if (attempts < maxAttempts) {
                        mainHandler.postDelayed(this, 700L)
                    } else {
                        statusText.text =
                            "ظهر ChatGPT لكن لم أتعرف على خانة الرسالة. لم أكتب أو أرسل النص."
                    }
                    return
                }
                // OCR content can contain private information. Never submit it
                // automatically: leave it as a draft for the user to review.
                statusText.text =
                    "أدخلت النص المستخرج في ChatGPT كمسودة. راجعه ثم اضغط إرسال بنفسك."
            }
        }
        mainHandler.postDelayed(runnable, 1100L)
    }

    // --- Dialogs ---
    private fun showInstalledApps() {
        val apps = AppCatalog.installedApps(this)
        if (apps.isEmpty()) {
            AlertDialog.Builder(this)
                .setMessage("لم يتمكن Android من عرض التطبيقات المثبتة.")
                .setPositiveButton("حسناً", null)
                .show()
            return
        }
        val labelCounts = apps.groupingBy { it.label }.eachCount()
        val labels = apps.map { app ->
            val dupSuffix = if ((labelCounts[app.label] ?: 0) > 1) {
                " · " + (app.launchIntent.component?.className?.substringAfterLast('.')
                    ?: app.packageName.substringAfterLast('.'))
            } else ""
            val profileSuffix = if (app.profileLabel == "الشخصي") "" else " · " + app.profileLabel
            app.label + profileSuffix + dupSuffix
        }
        AlertDialog.Builder(this)
            .setTitle("التطبيقات المثبتة على الهاتف")
            .setItems(labels.toTypedArray()) { _, which ->
                val app = apps[which]
                AppCatalog.rememberChoice(this, app)
                val opened = try { AppCatalog.launch(this, app) } catch (_: Exception) { null }
                statusText.text = if (opened != null) {
                    "طلبت فتح ${app.label} · ${app.profileLabel}"
                } else {
                    "تعذر فتح ${app.label} في ${app.profileLabel}"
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

    // --- Permissions ---
    private fun requestRequiredPermissions() {
        val missing = mutableListOf<String>()
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            missing.add(Manifest.permission.RECORD_AUDIO)
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            missing.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (missing.isNotEmpty()) {
            permissionRequestInProgress = true
            requestPermissions(missing.toTypedArray(), REQUEST_INITIAL)
        }
    }

    private fun isSahabAccessibilityEnabled(): Boolean {
        val enabled = Settings.Secure.getString(
            contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty()
        val component = ComponentName(this, SahabAccessibilityService::class.java).flattenToString()
        return enabled.split(':').any { it.equals(component, ignoreCase = true) }
    }

    private fun continueFirstRunSpecialAccessSetup() {
        val prefs = getSharedPreferences("sahab_first_run_setup", MODE_PRIVATE)
        if (!Settings.System.canWrite(this) &&
            !prefs.getBoolean("brightness_settings_opened", false)
        ) {
            prefs.edit().putBoolean("brightness_settings_opened", true).apply()
            openSettingsSafe(
                Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                    data = Uri.parse("package:$packageName")
                },
                "إعدادات تعديل إعدادات النظام"
            )
            return
        }
        if (!isSahabAccessibilityEnabled() &&
            !prefs.getBoolean("accessibility_settings_opened", false)
        ) {
            prefs.edit().putBoolean("accessibility_settings_opened", true).apply()
            openSettingsSafe(
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
                "إعدادات إمكانية الوصول"
            )
        }
    }

    // --- Voice ---
    private fun toggleListening() {
        val prefs = getSharedPreferences(SahabVoiceService.PREFS, MODE_PRIVATE)
        val isListening = prefs.getBoolean(SahabVoiceService.KEY_LISTENING, false)
        if (isListening) {
            startService(
                Intent(this, SahabVoiceService::class.java).setAction(SahabVoiceService.ACTION_STOP)
            )
            statusText.text = "طلبت إيقاف الاستماع"
            refreshListeningState()
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_AUDIO)
            return
        }
        // The service checks Android's default speech-recognition provider and reports startup failures.
        try {
            startForegroundService(
                Intent(this, SahabVoiceService::class.java).setAction(SahabVoiceService.ACTION_START)
            )
            statusText.text = "جارٍ تشغيل الاستماع..."
            listenButton.text = "■"
            listenButton.contentDescription = "إيقاف الاستماع"
        } catch (error: Exception) {
            statusText.text = "تعذر بدء خدمة الاستماع: ${error.message ?: "تحقق من الأذونات وإعدادات النظام"}"
        }
    }

    private fun refreshListeningState() {
        if (!::listenButton.isInitialized || !::statusText.isInitialized ||
            !::transcriptText.isInitialized || !::hologramView.isInitialized ||
            !::toolsPanel.isInitialized
        ) return
        val prefs = getSharedPreferences(SahabVoiceService.PREFS, MODE_PRIVATE)
        val listening = prefs.getBoolean(SahabVoiceService.KEY_LISTENING, false)
        val status = prefs.getString(SahabVoiceService.KEY_STATUS, "جاهز") ?: "جاهز"
        val panel = prefs.getString(SahabVoiceService.KEY_UI_PANEL, "hidden") ?: "hidden"
        val level = prefs.getFloat(SahabVoiceService.KEY_VOICE_LEVEL, 0f)
        listenButton.text = if (listening) "■" else "🎙"
        listenButton.contentDescription = if (listening) "إيقاف الاستماع" else "ابدأ الاستماع"
        if (status != lastObservedServiceStatus) {
            statusText.text = status
            lastObservedServiceStatus = status
        }
        hologramView.setInputLevel(level)
        val mode = when {
            !listening -> SahabHologramView.Mode.IDLE
            listOf("تعذر", "خطأ", "منع", "لم أجد").any { phrase -> status.contains(phrase) } ->
                SahabHologramView.Mode.ERROR
            listOf("أحلل", "أحلله", "أتحقق", "أنفذ", "فهمت", "أفهم", "أبحث", "أستخرج").any { phrase -> status.contains(phrase) } ->
                SahabHologramView.Mode.THINKING
            else -> SahabHologramView.Mode.LISTENING
        }
        hologramView.setMode(mode)

        val groups = toolsPanel.tag as? List<*> ?: emptyList<Any>()
        val groupsToShow = when (panel) {
            "settings" -> setOf(0)
            "learning" -> setOf(2)
            "diagnostics" -> setOf(3)
            "hidden" -> emptySet()
            else -> setOf(0, 1)
        }
        if (panel == "hidden") {
            toolsPanel.visibility = android.view.View.GONE
        } else {
            toolsPanel.visibility = android.view.View.VISIBLE
            groups.forEachIndexed { index, item ->
                (item as? android.view.View)?.visibility =
                    if (index in groupsToShow) android.view.View.VISIBLE else android.view.View.GONE
            }
        }
        if (panel != lastObservedPanel) {
            if (panel == "hidden") {
                transcriptText.visibility = View.GONE
            } else {
                transcriptText.visibility = View.VISIBLE
                transcriptText.text = when (panel) {
                    "settings" -> "الإعدادات ظهرت بطلبك الصوتي. قل: أخفِ الأدوات لإغلاقها."
                    "learning" -> "أدوات التعلم متاحة. اختر ذاكرة التعلم لعرض الخبرة المحفوظة."
                    "diagnostics" -> "أدوات التشخيص متاحة. يمكنك فتح سجل سحاب المحلي."
                    else -> "أظهرت أدوات سحاب. قل: أخفِ الأزرار لإخفائها."
                }
            }
            lastObservedPanel = panel
        }
    }

    // --- Contacts ---
    private fun handlePendingContactSelection() {
        val prefs = getSharedPreferences(SahabVoiceService.PREFS, MODE_PRIVATE)
        val name = prefs.getString(SahabVoiceService.KEY_PENDING_CONTACT, null) ?: return
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            statusText.text = "امنح إذن جهات الاتصال لاختيار الشخص: $name"
            requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), REQUEST_CONTACTS)
            return
        }
        prefs.edit().remove(SahabVoiceService.KEY_PENDING_CONTACT).apply()
        val matches = try { ContactLookup.find(this, name) } catch (_: Exception) { emptyList() }
        when (matches.size) {
            0 -> statusText.text = "لم أجد جهة اتصال باسم $name"
            1 -> openDialer(matches.first())
            else -> AlertDialog.Builder(this)
                .setTitle("أي شخص تقصد؟")
                .setItems(matches.map { "${it.name} — ${it.phone}" }.toTypedArray()) { _, which ->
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
        if (isFinishing || isDestroyed) return

        if (requestCode == REQUEST_AUDIO || requestCode == REQUEST_INITIAL) {
            permissionRequestInProgress = false
            val granted = checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
            statusText.text = if (granted) "إذن الميكروفون متاح." else "يحتاج سحاب إلى إذن الميكروفون."
            if (granted) {
                if (pendingAssistLaunch) {
                    pendingAssistLaunch = false
                    window.decorView.post { startListeningFromAssist() }
                }
                window.decorView.post { continueFirstRunSpecialAccessSetup() }
            } else if (pendingAssistLaunch) {
                pendingAssistLaunch = false
                statusText.text = "لم يُمنح إذن الميكروفون؛ لم يبدأ سحاب الاستماع."
            }
        }
        if (requestCode == REQUEST_CONTACTS) {
            val granted = grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED
            statusText.text = if (granted) "إذن جهات الاتصال مفعّل" else "لم تمنح إذن جهات الاتصال"
            if (granted) handlePendingContactSelection()
        }
    }

    companion object {
        const val ACTION_CAPTURE_QUESTION_PAGE = "com.sahab.assistant.action.CAPTURE_QUESTION_PAGE"
        const val ACTION_PICK_QUESTION_IMAGE = "com.sahab.assistant.action.PICK_QUESTION_IMAGE"
        private const val CHATGPT_PACKAGE = "com.openai.chatgpt"
        private const val REQUEST_INITIAL = 100
        private const val REQUEST_AUDIO = 101
        private const val REQUEST_CONTACTS = 102
        private const val REQUEST_CAMERA_CAPTURE = 104
        private const val REQUEST_PICK_QUESTION_IMAGE = 105
        private const val REQUEST_ASSISTANT_ROLE = 106
    }
}
