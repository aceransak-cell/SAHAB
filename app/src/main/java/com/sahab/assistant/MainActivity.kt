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
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {

    // --- State ---
    private lateinit var statusText: TextView
    private lateinit var transcriptText: TextView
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
    private val mainHandler = Handler(Looper.getMainLooper())
    private val questionImageCoordinator by lazy(LazyThreadSafetyMode.NONE) {
        QuestionImageActivityCoordinator(
            activity = this,
            cameraRequestCode = REQUEST_CAMERA_CAPTURE,
            pickerRequestCode = REQUEST_PICK_QUESTION_IMAGE,
            onStatus = { message -> if (!isFinishing && !isDestroyed) statusText.text = message },
            onTranscript = { text ->
                if (!isFinishing && !isDestroyed) {
                    transcriptText.text = text
                    transcriptText.visibility = View.VISIBLE
                }
            }
        )
    }
    private var isUiBusy = false
    private var pendingAssistLaunch = false
    private var permissionRequestInProgress = false

    // --- Lifecycle ---
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ModelAssetStartupReconciliationScheduler.schedule(applicationContext)
        buildInterface()
        requestRequiredPermissions()
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            startContinuousListening()
        }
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
        questionImageCoordinator.onDestroy(isFinishing)
        super.onDestroy()
    }

    private fun handleLaunchAction(intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_ASSIST -> startListeningFromAssist()
            else -> questionImageCoordinator.handleLaunchAction(intent?.action)
        }
    }

    // --- UI ---
    private fun buildInterface() {
        val screen = SahabMainScreenBuilder(
            activity = this,
            withBusyGuard = ::withBusyGuard,
            onAssistantRole = ::requestAssistantRole,
            onOpenSettings = ::openSettingsSafe,
            onAccessibilitySettings = ::openAccessibilitySettings,
            onRestrictedSettings = ::openRestrictedSettingsHelp,
            onInputMethodSettings = ::openInputMethodSettings,
            onContacts = ::requestContactsIfNeeded,
            onShowApps = ::showInstalledApps,
            onShowLearning = ::showLearningMemory,
            onShowDiagnostics = ::showDiagnostics,
            onShowAgents = { startActivity(Intent(this, AgentDashboardActivity::class.java)) },
            onVoiceLab = {
                startActivity(Intent(this, SpeechSynthesisLabActivity::class.java))
            },
            onStopListening = ::stopListeningFromUi,
            onHidePanel = {
                getSharedPreferences(SahabVoiceService.PREFS, MODE_PRIVATE).edit()
                    .putString(SahabVoiceService.KEY_UI_PANEL, "hidden").apply()
                refreshListeningState()
            }
        ).build()

        statusText = screen.statusText
        transcriptText = screen.transcriptText
        hologramView = screen.hologramView
        toolsPanel = screen.toolsPanel
        setContentView(screen.root)
        voiceUiStateController = VoiceUiStateController(
            this,
            screen.root,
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

    private fun openAccessibilitySettings() {
        systemAccessCoordinator().openAccessibilitySettings()
    }

    private fun openRestrictedSettingsHelp() {
        systemAccessCoordinator().openRestrictedSettingsHelp()
    }

    private fun openInputMethodSettings() {
        openSettingsSafe(
            Intent(Settings.ACTION_INPUT_METHOD_SETTINGS),
            "إعدادات لوحات المفاتيح"
        )
    }

    private fun startListeningFromAssist() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            pendingAssistLaunch = true
            if (!permissionRequestInProgress) {
                permissionRequestInProgress = true
                requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_INITIAL)
            }
            statusText.text = "اسمح لسحاب باستخدام الميكروفون لإكمال الاستدعاء."
            return
        }
        startContinuousListening()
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

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (isFinishing || isDestroyed) return
        if (questionImageCoordinator.onActivityResult(requestCode, resultCode, data)) return

        if (requestCode == REQUEST_ASSISTANT_ROLE) {
            val held = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_ASSISTANT)
            statusText.text = if (held) {
                "تم تعيين سحاب كمساعد Android الافتراضي. يمكنك استدعاؤه من زر/إيماءة المساعد في الهاتف."
            } else {
                "لم يتم تعيين سحاب كمساعد افتراضي. يمكنك المحاولة مجدداً من الزر."
            }
        }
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
    private fun startContinuousListening() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
        try {
            startForegroundService(
                Intent(this, SahabVoiceService::class.java).setAction(SahabVoiceService.ACTION_START)
            )
            statusText.text = "جارٍ تشغيل الاستماع المستمر..."
        } catch (error: Exception) {
            statusText.text = "تعذر تشغيل الاستماع المستمر: ${error.message ?: "تحقق من الأذونات"}"
        }
    }

    private fun stopListeningFromUi() {
        getSharedPreferences(SahabVoiceService.PREFS, MODE_PRIVATE).edit()
            .putString(SahabVoiceService.KEY_UI_PANEL, "hidden")
            .apply()
        try {
            startService(
                Intent(this, SahabVoiceService::class.java)
                    .setAction(SahabVoiceService.ACTION_STOP)
            )
            statusText.text = "أرسلت طلب إيقاف الاستماع."
        } catch (error: Exception) {
            statusText.text = "تعذر إرسال طلب إيقاف الاستماع. حاول مرة أخرى."
        }
        refreshListeningState()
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

        if (requestCode == REQUEST_INITIAL) {
            permissionRequestInProgress = false
            val granted = checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
            statusText.text = if (granted) "إذن الميكروفون متاح." else "يحتاج سحاب إلى إذن الميكروفون."
            if (granted) {
                if (pendingAssistLaunch) {
                    pendingAssistLaunch = false
                    window.decorView.post { startListeningFromAssist() }
                } else {
                    window.decorView.post { startContinuousListening() }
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
        private const val REQUEST_CONTACTS = 102
        private const val REQUEST_CAMERA_CAPTURE = 104
        private const val REQUEST_PICK_QUESTION_IMAGE = 105
        private const val REQUEST_ASSISTANT_ROLE = 106
    }
}
