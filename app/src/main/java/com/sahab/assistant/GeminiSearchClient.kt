package com.sahab.assistant

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors

/**
 * Uses Google's Gemini Interactions API with the supported Google Search tool.
 * Search answers require real URL citations; ungrounded output is not presented as search.
 */
internal object GeminiSearchClient {
    data class Source(val title: String, val url: String)
    data class Answer(val text: String, val sources: List<Source>)
    sealed class Outcome {
        data class Success(val answer: Answer) : Outcome()
        data class Failure(val message: String) : Outcome()
    }

    private const val MODEL = "gemini-3.8-flash"
    private const val ENDPOINT = "https://generativelanguage.googleapis.com/v1beta/interactions"
    private const val CONNECT_TIMEOUT_MS = 20_000
    private const val READ_TIMEOUT_MS = 60_000
    private const val MAX_RETRIES = 2
    private const val MIN_ARTICLE_CHARS = 500
    private const val MAX_ARTICLE_CHARS = 30_000
    private val retryableCodes = setOf(429, 500, 502, 503, 504)
    private val executor = Executors.newFixedThreadPool(2)
    private val mainHandler = Handler(Looper.getMainLooper())

    fun search(context: Context, query: String, callback: (Outcome) -> Unit) {
        val cleanQuery = query.trim().take(500)
        if (cleanQuery.isBlank()) {
            callback(Outcome.Failure("لم أستلم عبارة بحث واضحة."))
            return
        }
        val prompt = """
            ابحث في الويب باستخدام Google Search عن الموضوع التالي:
            $cleanQuery

            أجب بالعربية الواضحة. اكتب ملخصاً مفيداً من 4 إلى 6 نقاط، ثم فقرة قصيرة بعنوان الخلاصة.
            اعتمد على نتائج البحث الحديثة والموثوقة، وميّز بين الحقائق والآراء، واذكر التاريخ عندما تكون المعلومة زمنية.
            لا تخترع أسماء أو أرقاماً أو تواريخ أو روابط. إذا تعارضت المصادر فاشرح التعارض.
            أعد نص الملخص فقط؛ ستُعرض روابط المصادر الحقيقية التي يعيدها محرك البحث بشكل منفصل.
        """.trimIndent()
        execute(context, prompt, useGoogleSearch = true, requireSources = true, callback)
    }

    fun summarizeArticle(
        context: Context,
        title: String,
        sourceUrl: String,
        articleText: String,
        callback: (Outcome) -> Unit
    ) {
        val body = articleText.trim().take(MAX_ARTICLE_CHARS)
        if (body.length < MIN_ARTICLE_CHARS) {
            callback(Outcome.Failure("النص المستخرج من المقالة أقصر من الحد اللازم لتلخيص موثوق."))
            return
        }
        val prompt = """
            لخّص المقالة التالية اعتماداً حصرياً على النص المرفق، ولا تستخدم معلومات من ذاكرتك لإكمال أي نقص.
            العنوان: ${title.take(300)}
            رابط المصدر: $sourceUrl

            أخرج ملخصاً عربياً واضحاً:
            - عنوان موجز.
            - من 4 إلى 7 نقاط تغطي الأفكار الأساسية.
            - فقرة بعنوان "الخلاصة".
            - اذكر الأرقام والأسماء كما وردت فقط.
            - إذا كان النص مبتوراً أو لا يحتوي على متن المقالة، صرّح بذلك ولا تخمّن.
            لا تضع روابط أو مراجع غير موجودة في النص.

            نص المقالة:
            $body
        """.trimIndent()
        execute(context, prompt, useGoogleSearch = false, requireSources = false, callback)
    }

    private fun execute(
        context: Context,
        prompt: String,
        useGoogleSearch: Boolean,
        requireSources: Boolean,
        callback: (Outcome) -> Unit
    ) {
        val apiKey = GeminiApiKeyVault.read(context.applicationContext)
        if (apiKey.isNullOrBlank()) {
            callback(Outcome.Failure("لم يُضبط مفتاح Google Gemini بعد. افتح إعدادات سحاب ← إعداد البحث الذكي وأضف مفتاحك."))
            return
        }
        executor.execute {
            val outcome = request(apiKey, prompt, useGoogleSearch, requireSources)
            mainHandler.post { callback(outcome) }
        }
    }

    private fun request(
        apiKey: String,
        prompt: String,
        useGoogleSearch: Boolean,
        requireSources: Boolean
    ): Outcome {
        var lastMessage = "تعذر الاتصال بخدمة البحث."
        for (attempt in 0..MAX_RETRIES) {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("x-goog-api-key", apiKey)
                }
                val payload = JSONObject().put("model", MODEL).put("input", prompt)
                if (useGoogleSearch) {
                    payload.put("tools", JSONArray().put(JSONObject().put("type", "google_search")))
                }
                connection.outputStream.use {
                    it.write(payload.toString().toByteArray(StandardCharsets.UTF_8))
                }
                val status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                val responseText = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
                if (status in 200..299) {
                    val parsed = parseResponse(responseText)
                        ?: return Outcome.Failure("وصل رد من Google لكن لم أستطع قراءة بنية النتيجة.")
                    if (parsed.text.isBlank()) return Outcome.Failure("لم تُرجع Google نصاً قابلاً للعرض.")
                    if (requireSources && parsed.sources.isEmpty()) {
                        return Outcome.Failure("وصل رد بلا مراجع بحث قابلة للتحقق؛ لم أعرضه كبحث مكتمل.")
                    }
                    return Outcome.Success(parsed)
                }

                val detail = runCatching {
                    JSONObject(responseText).optJSONObject("error")?.optString("message").orEmpty()
                }.getOrDefault("")
                lastMessage = when (status) {
                    400 -> "رفضت Google صيغة الطلب: ${detail.ifBlank { "طلب غير صالح" }}"
                    401, 403 -> "مفتاح Google Gemini غير صالح أو لا يملك صلاحية استخدام الخدمة."
                    429 -> "وصلت إلى حد الطلبات المسموح به مؤقتاً في Google Gemini."
                    503, 504 -> "خدمة Google Gemini مشغولة أو لم تستجب في الوقت المحدد."
                    else -> "فشل طلب Google (HTTP $status): ${detail.take(180)}"
                }
                if (status !in retryableCodes || attempt == MAX_RETRIES) return Outcome.Failure(lastMessage)
            } catch (error: Exception) {
                lastMessage = when (error) {
                    is java.net.SocketTimeoutException -> "انتهت مهلة اتصال Google قبل وصول النتيجة."
                    is java.net.UnknownHostException -> "لا يوجد اتصال بالإنترنت أو تعذر الوصول إلى Google."
                    else -> "تعذر إكمال طلب البحث: ${error.javaClass.simpleName}"
                }
                if (attempt == MAX_RETRIES) return Outcome.Failure(lastMessage)
            } finally {
                connection?.disconnect()
            }
            try {
                Thread.sleep(700L * (attempt + 1))
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                return Outcome.Failure("أُلغي طلب البحث.")
            }
        }
        return Outcome.Failure(lastMessage)
    }

    private fun parseResponse(raw: String): Answer? = runCatching {
        val root = JSONObject(raw)
        val steps = root.optJSONArray("steps") ?: JSONArray()
        val textParts = mutableListOf<String>()
        val sources = linkedMapOf<String, Source>()
        for (stepIndex in 0 until steps.length()) {
            val step = steps.optJSONObject(stepIndex) ?: continue
            if (step.optString("type") != "model_output") continue
            val blocks = step.optJSONArray("content") ?: continue
            for (blockIndex in 0 until blocks.length()) {
                val block = blocks.optJSONObject(blockIndex) ?: continue
                if (block.optString("type") != "text") continue
                block.optString("text").takeIf { it.isNotBlank() }?.let(textParts::add)
                val annotations = block.optJSONArray("annotations") ?: JSONArray()
                for (annotationIndex in 0 until annotations.length()) {
                    val annotation = annotations.optJSONObject(annotationIndex) ?: continue
                    if (annotation.optString("type") != "url_citation") continue
                    val uri = annotation.optString("url")
                    if (!isSafeHttpsUrl(uri)) continue
                    sources.putIfAbsent(uri, Source(
                        annotation.optString("title").ifBlank { hostOf(uri) },
                        uri
                    ))
                }
            }
        }
        Answer(textParts.joinToString("\n\n").trim(), sources.values.toList())
    }.getOrNull()

    private fun isSafeHttpsUrl(value: String): Boolean = runCatching {
        val uri = java.net.URI(value)
        uri.scheme.equals("https", true) && !uri.host.isNullOrBlank()
    }.getOrDefault(false)

    private fun hostOf(value: String): String =
        runCatching { java.net.URI(value).host.orEmpty() }.getOrDefault("المصدر")
}
