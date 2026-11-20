package com.sahab.assistant

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    private var speechRecognizer: SpeechRecognizer? = null
    private var listening = false
    private lateinit var statusText: TextView
    private lateinit var transcriptText: TextView
    private lateinit var listenButton: Button
    private val handler = Handler(Looper.getMainLooper())
    private val brightnessCap = 10
    private var pendingContactName: String? = null
    private val restartListening = Runnable { if (listening) startRecognition() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildInterface()
        requestAudioPermissionIfNeeded()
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
            text = "إعدادات البطارية وتحسين الطاقة"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.parse("package:$packageName")
                })
            }
        }
        val brightnessButton = Button(this).apply {
            text = "السماح بالتحكم بالإضاءة"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                    data = Uri.parse("package:$packageName")
                })
            }
        }
        transcriptText = TextView(this).apply {
            text = "الكلام الذي يسمعه سحاب ونتائج قراءة الشاشة ستظهر هنا."
            textSize = 16f; setTextColor(0xFF34245E.toInt()); setPadding(16, 22, 16, 22)
            setBackgroundColor(0xFFEAE5F4.toInt())
        }
        val note = TextView(this).apply {
            text = "الأوامر الصوتية تعمل أثناء نشاط التطبيق. فعّل خدمة إمكانية الوصول لقراءة عناصر الشاشة والضغط عليها والتمرير. سقف الإضاءة 10%."
            textSize = 13f; setTextColor(0xFF625B71.toInt()); setPadding(8, 24, 8, 8)
        }
        listOf(logo, title, subtitle, statusText, listenButton, accessibilityButton,
            batteryButton, brightnessButton, transcriptText, note).forEach { view ->
            content.addView(view, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 12 })
        }
        scroll.addView(content)
        setContentView(scroll)
    }

    private fun requestAudioPermissionIfNeeded() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 100)
        }
    }

    private fun toggleListening() {
        if (listening) stopListening() else {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                requestAudioPermissionIfNeeded(); return
            }
            if (!SpeechRecognizer.isRecognitionAvailable(this)) {
                statusText.text = "لا تتوفر خدمة التعرف على الصوت في الهاتف"; return
            }
            listening = true
            listenButton.text = "إيقاف الاستماع"
            statusText.text = "سحاب يستمع..."
            startRecognition()
        }
    }

    private fun startRecognition() {
        if (!listening) return
        try {
            speechRecognizer?.destroy()
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).also { recognizer ->
                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) { statusText.text = "أنا أسمعك..." }
                    override fun onBeginningOfSpeech() { statusText.text = "أستمع إلى كلامك..." }
                    override fun onRmsChanged(rmsdB: Float) = Unit
                    override fun onBufferReceived(buffer: ByteArray?) = Unit
                    override fun onEndOfSpeech() { statusText.text = "أحلل الأمر..." }
                    override fun onError(error: Int) {
                        if (listening) handler.postDelayed(restartListening, 700)
                    }
                    override fun onResults(results: Bundle?) {
                        val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull().orEmpty()
                        if (spoken.isNotBlank()) {
                            transcriptText.text = "سمعت: $spoken"
                            executeCommand(VoiceCommandParser.parse(spoken))
                        }
                        if (listening) handler.postDelayed(restartListening, 350)
                    }
                    override fun onPartialResults(partialResults: Bundle?) = Unit
                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar")
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ar")
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                }
                recognizer.startListening(intent)
            }
        } catch (_: Exception) {
            statusText.text = "تعذر بدء الاستماع"
            if (listening) handler.postDelayed(restartListening, 1200)
        }
    }

    private fun executeCommand(command: SahabCommand) {
        when (command) {
            is SahabCommand.Scroll -> {
                val success = SahabAccessibilityService.scrollCurrentScreen(command.direction, command.steps)
                statusText.text = if (success) "تم التمرير \${command.steps} خطوة" else "فعّل خدمة إمكانية الوصول أولاً"
            }
            is SahabCommand.Brightness -> setBrightness(command.percent)
            is SahabCommand.BrightnessAdjust -> adjustBrightness(command.delta)
            SahabCommand.BrightnessUp -> adjustBrightness(1)
            SahabCommand.BrightnessDown -> adjustBrightness(-1)
            is SahabCommand.Tap -> {
                val success = SahabAccessibilityService.clickScreenElement(command.target)
                statusText.text = if (success) "ضغطت على: \${command.target}" else "لم أجد عنصراً قابلاً للضغط باسم: \${command.target}"
            }
            is SahabCommand.TypeText -> {
                val success = SahabAccessibilityService.typeText(command.text)
                statusText.text = if (success) "كتبت النص في الحقل النشط" else "افتح حقل الكتابة واضغط عليه أولاً، ثم أعد الأمر"
            }
            SahabCommand.SendMessage -> {
                val success = SahabAccessibilityService.sendMessage()
                statusText.text = if (success) "طلبت إرسال الرسالة" else "لم أجد زر إرسال في الشاشة الحالية"
            }
            SahabCommand.ReadScreen -> {
                transcriptText.text = SahabAccessibilityService.readScreen()
                statusText.text = "تمت قراءة عناصر الشاشة المتاحة"
            }
            SahabCommand.OpenChatGPT -> openChatGPT()
            is SahabCommand.CallContact -> callContactByName(command.name)
            SahabCommand.StopListening -> stopListening()
            SahabCommand.Unknown -> statusText.text = "لم أفهم الأمر بعد. جرّب أمراً أبسط."
        }
    }

    private fun adjustBrightness(delta: Int) {
        if (!Settings.System.canWrite(this)) {
            statusText.text = "اسمح لسحاب بتعديل إعدادات النظام أولاً"
            startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                data = Uri.parse("package:$packageName")
            })
            return
        }
        val current = Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, 10)
        val currentPercent = (current * 100 / 255).coerceIn(1, brightnessCap)
        setBrightness((currentPercent + delta).coerceIn(1, brightnessCap))
    }

    private fun setBrightness(percent: Int) {
        if (!Settings.System.canWrite(this)) {
            statusText.text = "اسمح لسحاب بتعديل إعدادات النظام أولاً"
            startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                data = Uri.parse("package:$packageName")
            })
            return
        }
        val safePercent = percent.coerceIn(1, brightnessCap)
        val value = (safePercent * 255 / 100).coerceAtLeast(1)
        val changed = Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, value)
        statusText.text = if (changed) "الإضاءة الآن $safePercent% (الحد الأعلى 10%)" else "تعذر تغيير الإضاءة"
    }

    private fun callContactByName(name: String) {
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            pendingContactName = name
            requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), 101)
            statusText.text = "اسمح لسحاب بالوصول إلى جهات الاتصال لتنفيذ الطلب"
            return
        }
        val matches = try { ContactLookup.find(this, name) }
            catch (_: SecurityException) { emptyList<SahabContactMatch>() }
        when (matches.size) {
            0 -> statusText.text = "لم أجد جهة اتصال باسم $name"
            1 -> openDialer(matches.first())
            else -> AlertDialog.Builder(this).setTitle("أي شخص تقصد؟")
                .setItems(matches.map { it.name + " — " + it.phone }.toTypedArray()) { _, which ->
                    openDialer(matches[which])
                }.setNegativeButton("إلغاء", null).show()
        }
    }

    private fun openDialer(contact: SahabContactMatch) {
        statusText.text = "فتح الاتصال مع " + contact.name + " — راجع الرقم واضغط اتصال"
        startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(contact.phone))))
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 101) {
            val name = pendingContactName
            pendingContactName = null
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED && name != null) {
                callContactByName(name)
            } else statusText.text = "لم تمنح إذن جهات الاتصال"
        }
    }

    private fun openChatGPT() {
        val launch = packageManager.getLaunchIntentForPackage("com.openai.chatgpt")
        if (launch != null) startActivity(launch)
        else statusText.text = "تطبيق ChatGPT غير مثبت"
    }

    private fun stopListening() {
        listening = false
        handler.removeCallbacks(restartListening)
        speechRecognizer?.cancel()
        speechRecognizer?.destroy()
        speechRecognizer = null
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        listenButton.text = "ابدأ الاستماع"
        statusText.text = "توقف الاستماع"
    }

    override fun onDestroy() {
        stopListening()
        super.onDestroy()
    }
}
