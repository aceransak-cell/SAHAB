package com.sahab.assistant

import android.Manifest
import android.app.Activity
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Button
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import java.io.File

class MainActivity : Activity() {

    // --- State ---
    private lateinit var statusText: TextView
    private lateinit var transcriptText: TextView
    private lateinit var listenButton: Button
    private lateinit var hologramView: SahabHologramView
    private lateinit var toolsPanel: LinearLayout
    private var voiceUiStateController: VoiceUiStateController? = null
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
        val screen = SahabMainScreenBuilder(
            activity = this,
            withBusyGuard = ::withBusyGuard,
            onToggleListening = ::toggleListening,
            onAssistantRole = ::requestAssistantRole,
            onOpenSettings = ::openSettingsSafe,
            onContacts = ::requestContactsIfNeeded,
            onShowApps = ::showInstalledApps,
            onShowLearning = ::showLearningMemory,
            onShowDiagnostics = ::showDiagnostics,
            onHidePanel = {
                getSharedPreferences(SahabVoiceService.PREFS, MODE_PRIVATE).edit()
                    .putString(SahabVoiceService.KEY_UI_PANEL, "hidden").apply()
                refreshListeningState()
            }
        ).build()

        statusText = screen.statusText
        transcriptText = screen.transcriptText
        listenButton = screen.listenButton
        hologramView = screen.hologramView
        toolsPanel = screen.toolsPanel
        setContentView(screen.root)
        voiceUiStateController = VoiceUiStateController(
            this,
            listenButton,
            statusText,
            transcriptText,
            hologramView,
            toolsPanel
        )
    }

    // --- Android assistant integration ---
    private fun requestAssistantRole() {
        systemAccessCoordinator().requestAssistantRole(REQUEST_ASSISTANT_ROLE)
    }

    private fun systemAccessCoordinator() = SahabSystemAccessCoordinator(this) { message ->
        if (!isFinishing && !isDestroyed) statusText.text = message
    }

    private fun openSettingsSafe(intent: Intent, label: String) {
        systemAccessCoordinator().openSettingsSafe(intent, label)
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
            val capture = QuestionImageInput.createCameraCapture(this)
            val image = capture.file
            val intent = capture.intent
            pendingCameraFile = image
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
                    val image = QuestionImageInput.importSelectedImage(this, data.data!!)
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
        QuestionImageOcrWorkflow(
            activity = this,
            handler = mainHandler,
            onStatus = { message ->
                if (!isFinishing && !isDestroyed) statusText.text = message
            },
            onTranscript = { text ->
                if (!isFinishing && !isDestroyed) {
                    transcriptText.text = text
                    transcriptText.visibility = View.VISIBLE
                }
            }
        ).process(image)
    }

    // --- Dialogs ---
    private fun showInstalledApps() {
        SahabDialogs.showInstalledApps(this) { message -> statusText.text = message }
    }

    private fun showDiagnostics() {
        SahabDialogs.showDiagnostics(this) { message -> statusText.text = message }
    }

    private fun showLearningMemory() {
        SahabDialogs.showLearningMemory(this) { message -> statusText.text = message }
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

    private fun continueFirstRunSpecialAccessSetup() {
        systemAccessCoordinator().continueFirstRunSpecialAccessSetup()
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
        voiceUiStateController?.refresh()
    }

    // --- Contacts ---
    private fun handlePendingContactSelection() {
        PendingContactCoordinator(this, REQUEST_CONTACTS) { message ->
            if (!isFinishing && !isDestroyed) statusText.text = message
        }.handlePendingSelection()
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
