package com.sahab.assistant

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.Gravity
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import androidx.core.content.FileProvider
import java.io.File
import java.util.Locale

/**
 * Local Arabic/English speech synthesis workbench.
 *
 * Uses only the Android system TTS engine and local voices. It does not send
 * text to a remote service, retain recordings, or add a third-party SDK.
 */
class SpeechSynthesisLabActivity : Activity() {
    private data class LanguageChoice(val tag: String, val label: String) {
        val locale: Locale get() = Locale.forLanguageTag(tag)
    }

    private lateinit var languageSpinner: Spinner
    private lateinit var voiceSpinner: Spinner
    private lateinit var textInput: EditText
    private lateinit var rateValue: TextView
    private lateinit var pitchValue: TextView
    private lateinit var engineStatus: TextView
    private lateinit var voiceStatus: TextView
    private lateinit var speakButton: Button
    private lateinit var saveButton: Button
    private var tts: TextToSpeech? = null
    private var initialized = false
    private var localVoices: List<android.speech.tts.Voice> = emptyList()
    private var selectedVoice: android.speech.tts.Voice? = null
    private var selectedLanguage = LanguageChoice("ar-SA", "العربية")
    private var rate = 1.0f
    private var pitch = 1.0f
    private var pendingShareFile: File? = null

    private val languages = listOf(
        LanguageChoice("ar-SA", "العربية — السعودية"),
        LanguageChoice("en-US", "English — United States")
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildScreen()
        initializeEngine()
    }

    private fun buildScreen() {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(18), dp(22), dp(18), dp(28))
            setBackgroundColor(Color.rgb(10, 13, 17))
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(page)
        }

        page.addView(label("SAHAB / VOICE LAB", 12f, ACCENT))
        page.addView(label("مختبر توليد الصوت", 25f, TEXT).apply {
            setPadding(0, dp(7), 0, dp(5))
        })
        page.addView(label(
            "اختبر النطق العربي والإنجليزي باستخدام أصوات Android المحلية المثبتة على الجهاز.",
            13f,
            MUTED
        ))

        engineStatus = panelText("جارٍ تهيئة محرك النطق...")
        page.addView(engineStatus, marginTop(16))

        page.addView(section("لغة النطق"))
        languageSpinner = Spinner(this)
        languageSpinner.adapter = adapter(languages.map { it.label })
        languageSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                selectedLanguage = languages[position]
                refreshVoices()
            }
        }
        page.addView(languageSpinner, matchWrap())

        page.addView(section("الصوت المحلي"))
        voiceSpinner = Spinner(this)
        voiceSpinner.adapter = adapter(listOf("بانتظار المحرك..."))
        voiceSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                val voice = localVoices.getOrNull(position) ?: return
                selectedVoice = voice
                val result = tts?.setVoice(voice) ?: TextToSpeech.ERROR
                voiceStatus.text = if (result == TextToSpeech.SUCCESS) {
                    "الصوت المحدد: ${voice.locale.toLanguageTag()} — محلي"
                } else {
                    "تعذر تفعيل الصوت المحدد."
                }
                updateReadyState()
            }
        }
        page.addView(voiceSpinner, matchWrap())

        voiceStatus = panelText("لم يتم اختيار صوت بعد.")
        page.addView(voiceStatus, marginTop(8))

        page.addView(section("النص التجريبي"))
        textInput = EditText(this).apply {
            setTextColor(TEXT)
            setHintTextColor(MUTED)
            setHint("اكتب نصاً عربياً أو English text هنا...")
            textSize = 17f
            minLines = 5
            maxLines = 10
            gravity = Gravity.TOP or Gravity.RIGHT
            textDirection = View.TEXT_DIRECTION_FIRST_STRONG
            setPadding(dp(14), dp(13), dp(14), dp(13))
            setBackgroundColor(Color.rgb(28, 34, 41))
            setText("مرحباً بك في مختبر سحاب الصوتي.\nWelcome to the SAHAB voice laboratory.")
        }
        page.addView(textInput, marginTop(8))

        val examples = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
        }
        examples.addView(smallButton("عربي") {
            textInput.setText("مرحباً بك في مختبر سحاب. هذا اختبار لجودة النطق العربي ووضوح الحروف.")
            selectLanguage("ar-SA")
        }, weightParams())
        examples.addView(smallButton("English") {
            textInput.setText("Welcome to SAHAB. This is an English speech quality and pronunciation test.")
            selectLanguage("en-US")
        }, weightParams())
        examples.addView(smallButton("Mixed") {
            textInput.setText("أهلاً بك في SAHAB. Today we are testing Arabic and English in one paragraph.")
            selectLanguage("ar-SA")
        }, weightParams())
        page.addView(examples, marginTop(8))

        page.addView(section("التحكم في الأداء"))
        rateValue = label("السرعة: 100%", 13f, TEXT)
        page.addView(rateValue)
        page.addView(seekBar(100) { value ->
            rate = value / 100f
            rateValue.text = "السرعة: $value%"
            if (initialized) tts?.setSpeechRate(rate)
        })
        pitchValue = label("طبقة الصوت: 100%", 13f, TEXT)
        page.addView(pitchValue, marginTop(8))
        page.addView(seekBar(100) { value ->
            pitch = value / 100f
            pitchValue.text = "طبقة الصوت: $value%"
            if (initialized) tts?.setPitch(pitch)
        })

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        speakButton = actionButton("▶  استمع إلى النتيجة") { speakText() }
        saveButton = actionButton("⇩  إنشاء ملف صوتي ومشاركته") { synthesizeFile() }
        actions.addView(speakButton, matchWrap())
        actions.addView(saveButton, marginTop(8))
        page.addView(actions, marginTop(18))

        page.addView(actionButton("إعدادات أصوات Android / تثبيت بيانات النطق") {
            openTtsDataSettings()
        }, marginTop(10))
        page.addView(label(
            "الخصوصية: النص لا يُرسل إلى خادم سحاب ولا يُحفظ في سجل سحاب. ملف الصوت المؤقت يُنشأ محلياً عند طلب التصدير.",
            11f,
            MUTED
        ).apply { setPadding(0, dp(18), 0, 0) })

        speakButton.isEnabled = false
        saveButton.isEnabled = false
        setContentView(scroll)
    }

    private fun initializeEngine() {
        try {
            tts = TextToSpeech(this) { status ->
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    initialized = status == TextToSpeech.SUCCESS
                    if (!initialized) {
                        engineStatus.text = "تعذر تشغيل محرك Android TTS. تحقق من تثبيت محرك النطق في النظام."
                        updateReadyState()
                        return@runOnUiThread
                    }
                    val engineName = tts?.defaultEngine ?: "محرك النظام"
                    engineStatus.text = "المحرك: $engineName\nالمصدر: Android TextToSpeech — دون خدمة خارجية"
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) = Unit
                        override fun onDone(utteranceId: String?) {
                            runOnUiThread {
                                if (utteranceId?.startsWith("share-") == true) {
                                    pendingShareFile?.takeIf { it.exists() && it.length() > 0L }?.let {
                                        shareAudio(it)
                                    }
                                }
                            }
                        }
                        override fun onError(utteranceId: String?) {
                            runOnUiThread { voiceStatus.text = "فشل محرك النطق أثناء إنشاء الصوت." }
                        }
                    })
                    refreshVoices()
                }
            }
        } catch (error: Exception) {
            engineStatus.text = "تعذر إنشاء محرك النطق: ${error.message ?: "خطأ غير معروف"}"
        }
    }

    private fun refreshVoices() {
        if (!initialized) return
        val engine = tts ?: return
        val locale = selectedLanguage.locale
        localVoices = engine.voices.orEmpty()
            .filter { it.locale.language == locale.language && !it.isNetworkConnectionRequired }
            .sortedWith(
                compareByDescending<android.speech.tts.Voice> { it.locale.country == locale.country }
                    .thenByDescending { it.quality }
                    .thenBy { it.name }
            )

        val labels = localVoices.map { voice ->
            "${voice.name}  ·  ${voice.locale.toLanguageTag()}  ·  محلي"
        }
        voiceSpinner.adapter = adapter(labels.ifEmpty { listOf("لا يوجد صوت محلي مثبت لهذه اللغة") })
        if (localVoices.isNotEmpty()) {
            engine.setLanguage(locale)
            val chosen = localVoices.first()
            selectedVoice = chosen
            val voiceResult = engine.setVoice(chosen)
            voiceStatus.text = if (voiceResult == TextToSpeech.SUCCESS) {
                "الصوت المحلي المتاح: ${chosen.locale.toLanguageTag()}"
            } else {
                "تعذر تفعيل الصوت المحلي المحدد على هذا المحرك."
            }
        } else {
            voiceStatus.text = "لا يوجد صوت محلي لهذه اللغة. افتح إعدادات Android وثبّت بيانات النطق أولاً."
        }
        updateReadyState()
    }

    private fun selectLanguage(tag: String) {
        val index = languages.indexOfFirst { it.tag == tag }
        if (index >= 0) languageSpinner.setSelection(index)
    }

    private fun speakText() {
        val text = textInput.text?.toString()?.trim().orEmpty()
        if (text.isBlank()) {
            voiceStatus.text = "اكتب نصاً قبل تشغيل الصوت."
            return
        }
        if (text.length > MAX_TEXT_LENGTH) {
            voiceStatus.text = "النص طويل جداً. الحد الحالي $MAX_TEXT_LENGTH حرف."
            return
        }
        val engine = tts ?: return
        val languageResult = engine.setLanguage(selectedLanguage.locale)
        val voiceResult = selectedVoice?.let { engine.setVoice(it) } ?: TextToSpeech.ERROR
        if (localVoices.isEmpty() ||
            (voiceResult != TextToSpeech.SUCCESS && languageResult < TextToSpeech.LANG_AVAILABLE)
        ) {
            voiceStatus.text = "لا يتوفر صوت محلي متوافق مع اللغة المحددة."
            return
        }
        engine.setSpeechRate(rate)
        engine.setPitch(pitch)
        val speakResult = engine.speak(text, TextToSpeech.QUEUE_FLUSH, Bundle(), "lab-preview")
        voiceStatus.text = if (speakResult == TextToSpeech.SUCCESS) {
            "جارٍ نطق النص باستخدام الصوت المحلي..."
        } else {
            "تعذر بدء النطق. تحقق من حالة محرك Android."
        }
    }

    private fun synthesizeFile() {
        val text = textInput.text?.toString()?.trim().orEmpty()
        if (text.isBlank() || text.length > MAX_TEXT_LENGTH) {
            voiceStatus.text = "أدخل نصاً صالحاً لا يتجاوز $MAX_TEXT_LENGTH حرف."
            return
        }
        val engine = tts ?: return
        val languageResult = engine.setLanguage(selectedLanguage.locale)
        val voiceResult = selectedVoice?.let { engine.setVoice(it) } ?: TextToSpeech.ERROR
        if (localVoices.isEmpty() ||
            (voiceResult != TextToSpeech.SUCCESS && languageResult < TextToSpeech.LANG_AVAILABLE)
        ) {
            voiceStatus.text = "لا يتوفر صوت محلي للغة المحددة."
            return
        }
        val directory = File(cacheDir, "speech-lab").apply { mkdirs() }
        val output = File(directory, "sahab-voice-${System.currentTimeMillis()}.wav")
        pendingShareFile = output
        engine.setSpeechRate(rate)
        engine.setPitch(pitch)
        val result = engine.synthesizeToFile(text, Bundle(), output, "share-${output.name}")
        voiceStatus.text = if (result == TextToSpeech.SUCCESS) {
            "جارٍ إنشاء الملف الصوتي محلياً..."
        } else {
            pendingShareFile = null
            "لم يتمكن محرك النطق من إنشاء الملف."
        }
    }

    private fun shareAudio(file: File) {
        try {
            val uri: Uri = FileProvider.getUriForFile(
                this,
                "$packageName.fileprovider",
                file
            )
            val share = Intent(Intent.ACTION_SEND).apply {
                type = "audio/wav"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(share, "مشاركة صوت سحاب"))
            voiceStatus.text = "اكتمل إنشاء الملف الصوتي."
        } catch (error: Exception) {
            voiceStatus.text = "تم إنشاء الملف لكن تعذرت مشاركته: ${error.message ?: "خطأ"}"
        }
    }

    private fun openTtsDataSettings() {
        try {
            startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA))
        } catch (_: Exception) {
            try {
                startActivity(Intent(android.provider.Settings.ACTION_SETTINGS))
            } catch (_: Exception) {
                voiceStatus.text = "تعذر فتح إعدادات النظام."
            }
        }
    }

    private fun updateReadyState() {
        val ready = initialized && localVoices.isNotEmpty()
        speakButton.isEnabled = ready
        saveButton.isEnabled = ready
    }

    private fun adapter(items: List<String>) = ArrayAdapter(
        this,
        android.R.layout.simple_spinner_item,
        items
    ).also { it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }

    private fun label(value: String, size: Float, color: Int) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL
    }

    private fun panelText(value: String) = label(value, 12f, ACCENT).apply {
        setPadding(dp(12), dp(12), dp(12), dp(12))
        setBackgroundColor(Color.rgb(26, 34, 41))
    }

    private fun section(value: String) = label(value, 14f, ACCENT).apply {
        setPadding(0, dp(17), 0, dp(7))
    }

    private fun actionButton(value: String, action: () -> Unit) = Button(this).apply {
        text = value
        isAllCaps = false
        textSize = 14f
        setTextColor(TEXT)
        setBackgroundColor(Color.rgb(40, 58, 68))
        setOnClickListener { action() }
    }

    private fun smallButton(value: String, action: () -> Unit) = Button(this).apply {
        text = value
        isAllCaps = false
        textSize = 11f
        setTextColor(TEXT)
        setOnClickListener { action() }
    }

    private fun seekBar(initial: Int, changed: (Int) -> Unit) = SeekBar(this).apply {
        max = 150
        progress = initial - 50
        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                changed(progress + 50)
            }
            override fun onStartTrackingTouch(bar: SeekBar?) = Unit
            override fun onStopTrackingTouch(bar: SeekBar?) = Unit
        })
    }

    private fun matchWrap() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    )

    private fun marginTop(value: Int) = matchWrap().apply { topMargin = dp(value) }

    private fun weightParams() = LinearLayout.LayoutParams(0, dp(46), 1f).apply {
        marginStart = dp(3)
        marginEnd = dp(3)
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }

    private companion object {
        const val MAX_TEXT_LENGTH = 4000
        val TEXT = Color.rgb(232, 238, 242)
        val MUTED = Color.rgb(153, 166, 176)
        val ACCENT = Color.rgb(121, 190, 204)
    }
}
