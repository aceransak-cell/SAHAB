package com.sahab.assistant

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONObject
import java.util.UUID

/**
 * Internal web reader. It scrolls the loaded page to trigger lazy content and
 * only summarizes after the article text and bottom position remain stable.
 */
class ArticleReaderActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var status: TextView
    private lateinit var urlInput: EditText
    private lateinit var webView: WebView
    private var extractionStarted = false
    private var extractionGeneration = 0
    private var lastUrl = ""
    private var awaitingGeminiKey = false
    private val readabilityScript by lazy(LazyThreadSafetyMode.NONE) {
        assets.open("readability/Readability.js").bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildReaderUi()
        configureWebView()

        val requestedUrl = intent.getStringExtra(EXTRA_URL)
            ?: SahabAccessibilityService.currentWebUrl()
        if (!requestedUrl.isNullOrBlank()) {
            urlInput.setText(requestedUrl)
            openArticle(requestedUrl)
        } else {
            status.text = "أدخل رابط المقالة أو افتح المقالة في المتصفح ثم اطلب تلخيصها."
            urlInput.requestFocus()
        }
    }

    override fun onResume() {
        super.onResume()
        if (::webView.isInitialized &&
            awaitingGeminiKey &&
            GeminiApiKeyVault.isConfigured(this) &&
            webView.url?.startsWith("https://") == true
        ) {
            awaitingGeminiKey = false
            handler.postDelayed({ startArticleReading() }, 250L)
        }
    }

    override fun onDestroy() {
        extractionGeneration++
        handler.removeCallbacksAndMessages(null)
        if (::webView.isInitialized) {
            webView.stopLoading()
            webView.removeAllViews()
            webView.destroy()
        }
        super.onDestroy()
    }

    private fun buildReaderUi() {
        SahabGlassUi.applySystemBars(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(16), dp(18), dp(16), dp(10))
            background = SahabGlassUi.verticalGradient(
                intArrayOf(SahabGlassUi.CANVAS, 0xFF151B21.toInt(), SahabGlassUi.CANVAS),
                dp(26).toFloat(),
                0x334E626D
            )
        }
        SahabGlassUi.addFull(root, SahabGlassUi.hero(
            this, "SAHAB / DEEP READING", "قارئ المقالات",
            "قراءة آمنة، استخراج تدريجي، ثم تلخيص بعد التحقق من اكتمال المحتوى."
        ), bottom = 10)

        val controlCard = SahabGlassUi.surface(this, 22f, true)
        status = SahabGlassUi.label(this, "جاهز لقراءة المقالة", 12f, false, SahabGlassUi.ACCENT)
        status.setPadding(0, dp(3), 0, dp(10))
        urlInput = SahabGlassUi.field(this, "رابط المقالة الآمن https://", false).apply {
            textSize = 13f
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_VARIATION_URI
            setSingleLine(true)
            setTextColor(SahabGlassUi.TEXT)
        }
        SahabGlassUi.addFull(controlCard, status, bottom = 8)
        SahabGlassUi.addFull(controlCard, urlInput, bottom = 10)
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            gravity = Gravity.CENTER_VERTICAL
        }
        controls.addView(SahabGlassUi.action(this, "افتح واقرأ", true) {
            openArticle(urlInput.text?.toString().orEmpty())
        }, LinearLayout.LayoutParams(0, dp(50), 1.1f).apply { marginEnd = dp(6) })
        controls.addView(SahabGlassUi.action(this, "إعداد Gemini", false) {
            startActivity(Intent(this@ArticleReaderActivity, GeminiSearchSettingsActivity::class.java))
        }, LinearLayout.LayoutParams(0, dp(50), 0.9f).apply { marginStart = dp(6) })
        controlCard.addView(controls)
        SahabGlassUi.addFull(root, controlCard, bottom = 12)

        webView = WebView(this).apply {
            setBackgroundColor(0xFF11161B.toInt())
            elevation = dp(5).toFloat()
        }
        root.addView(webView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ).apply { topMargin = dp(4) })
        setContentView(root)
    }

    private fun configureWebView() {
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            allowFileAccessFromFileURLs = false
            allowUniversalAccessFromFileURLs = false
            mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
        }
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            webView.settings.safeBrowsingEnabled = true
        }
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest
            ): Boolean {
                val scheme = request.url.scheme?.lowercase()
                return scheme != "https"
            }

            override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                extractionStarted = false
                extractionGeneration++
                lastUrl = url
                status.text = "فتح الصفحة وتحميل المقالة..."
            }

            override fun onPageFinished(view: WebView, url: String) {
                if (url.startsWith("https://")) {
                    handler.postDelayed({ startArticleReading() }, 700L)
                }
            }
        }
    }

    private fun openArticle(rawUrl: String) {
        val candidate = rawUrl.trim()
        val uri = runCatching { Uri.parse(candidate) }.getOrNull()
        if (uri == null || uri.scheme != "https" || uri.host.isNullOrBlank()) {
            status.text = "أدخل رابطاً آمناً يبدأ بـ https://."
            return
        }
        extractionStarted = false
        extractionGeneration++
        lastUrl = uri.toString()
        webView.loadUrl(lastUrl)
    }

    private fun startArticleReading() {
        if (extractionStarted) return
        if (!GeminiApiKeyVault.isConfigured(this)) {
            awaitingGeminiKey = true
            status.text = "لإكمال التلخيص، اضغط إعداد Gemini وأضف مفتاح Google AI Studio. لم أرسل أي طلب قبل ضبط المفتاح."
            return
        }
        awaitingGeminiKey = false
        extractionStarted = true
        val generation = extractionGeneration
        status.text = "أجهّز محرك استخراج المقالات ثم أقرأ الصفحة تدريجياً..."
        val bootstrap = runCatching {
            "(function(module) {\n" + readabilityScript +
                "\n;window.__sahabReadability = Readability; return true;\n})(undefined);"
        }.getOrNull()
        if (bootstrap == null) {
            status.text = "تعذر تحميل Readability؛ أتابع بمستخرج سحاب الاحتياطي..."
            readPass(
                generation,
                pass = 0,
                previousLength = -1,
                previousHeight = -1,
                stablePasses = 0
            )
            return
        }
        webView.evaluateJavascript(bootstrap) { ready ->
            if (generation != extractionGeneration || isFinishing || isDestroyed) {
                return@evaluateJavascript
            }
            status.text = if (ready == "true" || ready == "\"true\"") {
                "أقرأ متن المقالة بمحرك Readability مع تحقق سحاب..."
            } else {
                "تعذر تهيئة Readability؛ أتابع بمستخرج سحاب الاحتياطي..."
            }
            readPass(
                generation,
                pass = 0,
                previousLength = -1,
                previousHeight = -1,
                stablePasses = 0
            )
        }
    }

    private fun readPass(
        generation: Int,
        pass: Int,
        previousLength: Int,
        previousHeight: Int,
        stablePasses: Int
    ) {
        if (isFinishing || isDestroyed || generation != extractionGeneration) return
        webView.evaluateJavascript(ArticlePageExtractorScript.script) { raw ->
            if (generation != extractionGeneration || isFinishing || isDestroyed) return@evaluateJavascript
            val data = runCatching { JSONObject(raw ?: "{}") }.getOrNull()
            if (data == null) {
                failReading("تعذر تحليل بنية الصفحة. لم أبدأ التلخيص.")
                return@evaluateJavascript
            }
            if (data.optBoolean("blocked")) {
                failReading("يبدو أن المقالة محمية باشتراك أو تسجيل دخول. لن أتجاوز الحماية أو ألخص محتوى غير متاح.")
                return@evaluateJavascript
            }
            val articleText = ArticleExtractionPolicy.selectText(
                data.optString("readabilityText"),
                data.optString("fallbackText")
            ).orEmpty()
            if (articleText.isBlank()) {
                failReading("لم أستطع استخراج متن المقالة بصورة موثوقة؛ لم أبدأ التلخيص.")
                return@evaluateJavascript
            }
            val title = data.optString("title").ifBlank { "مقالة من الإنترنت" }
            val url = data.optString("url").ifBlank { lastUrl }
            val atBottom = data.optBoolean("atBottom")
            val loadMoreClicked = data.optBoolean("loadMoreClicked")
            val documentHeight = data.optInt("documentHeight", -1)
            val lengthStable = previousLength < 0 ||
                kotlin.math.abs(articleText.length - previousLength) <= 20
            val heightStable = previousHeight < 0 ||
                documentHeight < 0 ||
                kotlin.math.abs(documentHeight - previousHeight) <= 8
            val nextStable = if (
                !loadMoreClicked && atBottom && lengthStable && heightStable
            ) stablePasses + 1 else 0

            if (atBottom && nextStable >= REQUIRED_STABLE_PASSES) {
                finishReading(title, url, articleText, generation, extractionComplete = true)
            } else if (pass + 1 >= MAX_READ_PASSES) {
                status.text = "لم أتحقق من نهاية الصفحة محلياً؛ أحاول جلب المقالة العامة مباشرة من Google قبل رفض التلخيص الجزئي."
                finishReading(title, url, articleText, generation, extractionComplete = false)
            } else {
                webView.evaluateJavascript(
                    "window.scrollBy(0, Math.max(320, Math.floor(window.innerHeight * 0.75)));",
                    null
                )
                status.text = "قرأت ${articleText.length} حرفاً من متن المقالة؛ أتحقق من المحتوى المحمّل..."
                handler.postDelayed({
                    readPass(generation, pass + 1, articleText.length, documentHeight, nextStable)
                }, READ_PASS_DELAY_MS)
            }
        }
    }

    private fun finishReading(
        title: String,
        url: String,
        articleText: String,
        generation: Int,
        extractionComplete: Boolean
    ) {
        if (generation != extractionGeneration) return
        status.text = if (extractionComplete) {
            "اكتمل استخراج متن المقالة؛ أطلب الآن ملخصاً عربياً من Gemini..."
        } else {
            "أطلب من Google قراءة الرابط مباشرة؛ لن أستخدم النص المحلي لأنه لم يصل إلى نهاية المقالة."
        }
        GeminiSearchClient.summarizeArticle(
            this,
            title,
            url,
            articleText,
            allowExtractedTextFallback = extractionComplete
        ) { outcome ->
            if (generation != extractionGeneration || isFinishing || isDestroyed) return@summarizeArticle
            when (outcome) {
                is GeminiSearchClient.Outcome.Failure -> failReading(outcome.message)
                is GeminiSearchClient.Outcome.Success -> {
                    val summaryText = outcome.answer.text.trim()
                    if (summaryText.isBlank()) {
                        failReading("لم يُرجع محرك التلخيص محتوى صالحاً؛ لم أحفظ ملخصاً فارغاً.")
                        return@summarizeArticle
                    }
                    val points = summaryText.lineSequence()
                        .map { it.trim().removePrefix("-").removePrefix("•").removePrefix("*").trim() }
                        .filter { it.length >= 20 }
                        .take(7)
                        .toList()
                    val conclusion = summaryText.substringAfter("الخلاصة", "")
                        .trimStart(':', '：', ' ', '\n')
                        .ifBlank { summaryText.lineSequence().lastOrNull().orEmpty() }
                    val summary = ArticleSummary(
                        id = UUID.randomUUID().toString(),
                        title = title,
                        sourceUrl = url,
                        points = points,
                        conclusion = conclusion,
                        createdAtMillis = System.currentTimeMillis(),
                        sourceWordCount = articleText.trim().split(Regex("\\s+")).size,
                        readingComplete = true,
                        summaryText = summaryText
                    )
                    ArticleSummaryStore.save(this, summary)
                    val notified = ArticleSummaryNotifications.show(this, summary)
                    status.text = if (notified) {
                        "اكتملت قراءة المقالة وتلخيصها. فتحت الملخص داخل سحاب وأرسلت إشعاراً للعودة إليه."
                    } else {
                        "اكتمل التلخيص. أعرضه داخل سحاب؛ الإشعارات غير متاحة حالياً."
                    }
                    startActivity(Intent(this, ArticleSummaryActivity::class.java).apply {
                        putExtra(ArticleSummaryActivity.EXTRA_SUMMARY_ID, summary.id)
                    })
                }
            }
        }
    }

    private fun failReading(message: String) {
        status.text = message
        extractionStarted = false
        awaitingGeminiKey = false
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    companion object {
        const val EXTRA_URL = "com.sahab.assistant.extra.ARTICLE_URL"
        private const val MAX_READ_PASSES = 60
        private const val REQUIRED_STABLE_PASSES = 3
        private const val READ_PASS_DELAY_MS = 800L
    }
}
