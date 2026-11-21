package com.sahab.assistant

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.role.RoleManager
import android.content.Intent
import android.content.BroadcastReceiver
import android.content.IntentFilter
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
    private var pressToTalkStarted = false
    private var liveTranscriptReceiverRegistered = false
    private val liveTranscriptReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: android.content.Context?, intent: Intent?) {
            if (intent?.action != SahabVoiceService.ACTION_LIVE_TRANSCRIPT ||
                isFinishing || isDestroyed || !pressToTalkStarted
            ) return
            val liveText = intent.getStringExtra(SahabVoiceService.EXTRA_LIVE_TRANSCRIPT).orEmpty()
            transcriptText.text = liveText
            transcriptText.visibility = if (liveText.isBlank()) View.GONE else View.VISIBLE
        }
    }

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

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    override fun onStart() {
        super.onStart()
        val filter = IntentFilter(SahabVoiceService.ACTION_LIVE_TRANSCRIPT)
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(liveTranscriptReceiver, filter, android.content.Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(liveTranscriptReceiver, filter)
        }
        liveTranscriptReceiverRegistered = true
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

    override fun onStop() {
        if (liveTranscriptReceiverRegistered) {
            unregisterReceiver(liveTranscriptReceiver)
            liveTranscriptReceiverRegistered = false
        }
        if (pressToTalkStarted) finishPressToTalk()
        super.onStop()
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
            onPressToTalkStart = ::startPressToTalk,
            onPressToTalkEnd = ::finishPressToTalk,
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
    private fun startPressToTalk() {
        if (pressToTalkStarted) return
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            statusText.text = "امنح سحاب إذن الميكروفون، ثم اضغط مطولاً للتسجيل."
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_AUDIO)
            return
        }
        transcriptText.text = ""
        transcriptText.visibility = View.GONE
        try {
            startForegroundService(
                Intent(this, SahabVoiceService::class.java)
                    .setAction(SahabVoiceService.ACTION_PRESS_TO_TALK_START)
            )
            pressToTalkStarted = true
            statusText.text = "استمع الآن... ارفع إصبعك لإرسال الكلام إلى سحاب."
            listenButton.text = "●"
            listenButton.contentDescription = "جارٍ الاستماع؛ ارفع إصبعك للإرسال"
        } catch (error: Exception) {
            statusText.text = "تعذر بدء التسجيل الصوتي: ${error.message ?: "تحقق من إذن الميكروفون"}"
        }
    }

    private fun finishPressToTalk() {
        if (!pressToTalkStarted) return
        pressToTalkStarted = false
        try {
            startService(
                Intent(this, SahabVoiceService::class.java)
                    .setAction(SahabVoiceService.ACTION_PRESS_TO_TALK_END)
            )
        } catch (error: Exception) {
            statusText.text = "تعذر إنهاء جلسة التعرف الصوتي."
        }
        transcriptText.text = ""
        transcriptText.visibility = View.GONE
        listenButton.text = "🎙"
        listenButton.contentDescription = "اضغط مطولاً للتحدث إلى سحاب"
        statusText.text = "تم استلام التسجيل؛ جارٍ إنهاء التعرف على الكلام..."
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
