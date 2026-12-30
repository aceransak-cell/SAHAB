package com.sahab.assistant

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.concurrent.Executors

/** Reviewable console for agent capabilities, RSS research, licensed images and content planning. */
internal class AgentDashboardActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var output: TextView
    private var latestImageCandidates: List<CommonsImageSearchAgent.LicensedImage> = emptyList()
    private var narrationEngine: SystemVoiceNarrationEngine? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        fun label(value: String, size: Float = 14f) = TextView(this).apply {
            text = value; textSize = size; setTextColor(0xFFE7EDF2.toInt())
            setPadding(dp(12), dp(9), dp(12), dp(9))
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(16), dp(22), dp(16), dp(30)); setBackgroundColor(0xFF0B0E12.toInt())
        }
        content.addView(label("وكلاء سحاب الذكيون", 24f))
        content.addView(label("المنسق يوجه المهام إلى وكلاء متخصصين. الحالة أدناه تميز الموجود عن المخطط."))
        SahabAgentCatalog.capabilities.forEach { capability ->
            val state = when (capability.state) {
                SahabAgentCapability.State.AVAILABLE -> "متاح"
                SahabAgentCapability.State.PARTIAL -> "متاح جزئياً"
                SahabAgentCapability.State.PLANNED -> "قيد التنفيذ"
            }
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; setPadding(dp(8), dp(8), dp(8), dp(8))
                setBackgroundColor(0xFF171E25.toInt())
            }
            card.addView(label(capability.title + " — " + state))
            card.addView(label(capability.responsibility, 12f))
            card.addView(label("الأنظمة: " + capability.backingSystems.joinToString("، "), 10f))
            content.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
        }

        content.addView(label("اختبار مصدر RSS", 18f))
        content.addView(label("أدخل رابط HTTPS لخلاصة RSS أو Atom. الجلب محدود بالحجم والوقت وعدد النتائج."))
        val feedInput = EditText(this).apply {
            hint = "https://example.com/feed.xml"; setSingleLine(true); textSize = 13f
            setTextColor(0xFFFFFFFF.toInt()); setHintTextColor(0xFF8996A3.toInt())
        }
        content.addView(feedInput)
        output = label("النتائج ستظهر هنا.")
        content.addView(output)
        content.addView(Button(this).apply {
            text = "قراءة الخلاصة"
            setOnClickListener {
                val feedUrl = feedInput.text.toString().trim()
                output.text = "جارٍ جلب الخلاصة…"
                worker.execute {
                    val result = runCatching { RssResearchAgent.fetch(feedUrl) }
                    runOnUiThread {
                        output.text = result.fold(
                            { feed -> buildString {
                                appendLine(feed.title); appendLine("المقالات: " + feed.entries.size)
                                feed.entries.forEachIndexed { index, entry ->
                                    appendLine(); appendLine((index + 1).toString() + ". " + entry.title)
                                    appendLine(entry.url); if (entry.summary.isNotBlank()) appendLine(entry.summary.take(240))
                                }
                            } },
                            { "تعذر قراءة الخلاصة: " + (it.message ?: "خطأ غير معروف") }
                        )
                    }
                }
            }
        })

        content.addView(label("إعداد بحث موثق وكتابة سيناريو", 18f))
        content.addView(label("يجمع عناوين ومقتطفات RSS وروابطها في سجل أدلة، ثم ينشئ مسودة مشاهد لا تضيف حقائق من خارج تلك المصادر."))
        val researchTopic = EditText(this).apply {
            hint = "موضوع البحث / عنوان الفيديو"; setSingleLine(true); textSize = 13f
            setTextColor(0xFFFFFFFF.toInt()); setHintTextColor(0xFF8996A3.toInt())
        }
        content.addView(researchTopic)
        content.addView(Button(this).apply {
            text = "إنشاء سيناريو موثق من RSS"
            setOnClickListener {
                val topic = researchTopic.text.toString().trim()
                val feedUrl = feedInput.text.toString().trim()
                output.text = "جارٍ جمع الأدلة وصياغة المسودة…"
                worker.execute {
                    val result = runCatching {
                        val feed = RssResearchAgent.fetch(feedUrl)
                        val brief = ResearchEvidenceLedger.fromRss(topic, feed)
                        val draft = SourceGroundedScriptAgent.draft(brief)
                            ?: error("لا توجد أدلة صالحة كافية لإنشاء المسودة.")
                        SourceGroundedScriptAgent.render(draft)
                    }
                    runOnUiThread {
                        output.text = result.fold(
                            { it },
                            { "تعذر إنشاء السيناريو: " + (it.message ?: "خطأ غير معروف") }
                        )
                    }
                }
            }
        })

        content.addView(label("البحث عن صور مرخصة", 18f))
        content.addView(label("يبحث في Wikimedia Commons ويعرض فقط الصور التي اجتازت فحص الرخصة."))
        val imageQuery = EditText(this).apply {
            hint = "مثال: solar system"; setSingleLine(true); textSize = 13f
            setTextColor(0xFFFFFFFF.toInt()); setHintTextColor(0xFF8996A3.toInt())
        }
        content.addView(imageQuery)
        val sceneNumberInput = EditText(this).apply {
            hint = "رقم المشهد لربط الصور به (1–120)"; setSingleLine(true); textSize = 13f
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setTextColor(0xFFFFFFFF.toInt()); setHintTextColor(0xFF8996A3.toInt())
        }
        content.addView(sceneNumberInput)
        content.addView(Button(this).apply {
            text = "البحث عن صور مرخصة"
            setOnClickListener {
                val query = imageQuery.text.toString()
                latestImageCandidates = emptyList()
                output.text = "جارٍ البحث عن صور مرخصة…"
                worker.execute {
                    val result = runCatching { CommonsImageSearchAgent.search(query) }
                    runOnUiThread {
                        output.text = result.fold(
                            { found ->
                                latestImageCandidates = found.images
                                buildString {
                                appendLine("الصور المقبولة: " + found.images.size)
                                appendLine("مرفوضة أو تحتاج مراجعة: " + found.reviewedOrRejectedCount)
                                found.images.forEachIndexed { index, image ->
                                    appendLine(); appendLine((index + 1).toString() + ". " + image.title)
                                    appendLine("الرخصة: " + image.licenseId)
                                    appendLine("المؤلف: " + (image.creator ?: "غير محدد"))
                                    appendLine("الصورة: " + image.imageUrl)
                                    appendLine("المصدر: " + image.sourcePageUrl)
                                    appendLine("الإسناد مطلوب: " + image.assessment.requiresAttribution)
                                }
                                if (found.images.isEmpty()) appendLine("لم يتم العثور على صور اجتازت شروط الرخصة.")
                            } },
                            { "تعذر البحث: " + (it.message ?: "خطأ غير معروف") }
                        )
                    }
                }
            }
        })

        content.addView(Button(this).apply {
            text = "حفظ بيانات الصور وربطها بالمشهد"
            setOnClickListener {
                val sceneNumber = sceneNumberInput.text.toString().toIntOrNull()
                val candidates = latestImageCandidates
                if (sceneNumber == null || sceneNumber !in 1..120) {
                    output.text = "أدخل رقم مشهد صحيحاً من 1 إلى 120."
                } else if (candidates.isEmpty()) {
                    output.text = "ابحث عن صور مرخصة أولاً؛ لا توجد نتائج محفوظة حالياً."
                } else {
                    val records = candidates.mapNotNull { ContentAssetRegistry.fromLicensedImage(it, sceneNumber) }
                    val result = runCatching { ContentAssetRegistry.save(this@AgentDashboardActivity, records) }
                    output.text = result.fold(
                        { saved ->
                            if (!saved.saved) "تعذر حفظ سجل الأصول محلياً."
                            else "تم حفظ ${records.size} أصل/مرشح للمشهد $sceneNumber. إجمالي السجل: ${saved.totalRecords}.\n\n" +
                                ContentAssetRegistry.renderAttribution(records)
                        },
                        { "تعذر حفظ سجل الأصول: " + (it.message ?: "خطأ غير معروف") }
                    )
                }
            }
        })
        content.addView(label(
            "الأصول المحفوظة محلياً: " + ContentAssetRegistry.load(this).size +
                " — تحفظ الروابط والبيانات الوصفية والإسناد فقط؛ لا يتم تنزيل ملفات الصور.",
            11f
        ))
        content.addView(label("توليد التعليق الصوتي والترجمة", 18f))
        content.addView(label(
            "ينشئ ملف WAV مستقلاً لكل مشهد باستخدام صوت Android المحلي فقط، ثم يقيس مدة WAV الفعلية وينشئ ملف SRT متزامناً وملف manifest للمصادر والرخص. يتطلب صوتاً عربياً محلياً مثبتاً.",
            12f
        ))
        content.addView(Button(this).apply {
            text = "إنشاء صوت المشاهد + SRT"
            setOnClickListener {
                val topic = researchTopic.text.toString().trim()
                val feedUrl = feedInput.text.toString().trim()
                if (topic.isBlank() || feedUrl.isBlank()) {
                    output.text = "أدخل موضوع الفيديو ورابط RSS أولاً."
                    return@setOnClickListener
                }
                output.text = "جارٍ بناء المشاهد وتجهيز الصوت المحلي…"
                worker.execute {
                    val result = runCatching {
                        val feed = RssResearchAgent.fetch(feedUrl)
                        val brief = ResearchEvidenceLedger.fromRss(topic, feed)
                        val draft = SourceGroundedScriptAgent.draft(brief)
                            ?: error("لا توجد أدلة صالحة لإنشاء مشاهد.")
                        ContentStoryboardBuilder.build(draft, ContentAssetRegistry.load(this))
                            ?: error("تعذر بناء مخطط مشاهد صالح.")
                    }
                    runOnUiThread {
                        result.fold(
                            { storyboard ->
                                narrationEngine?.cancel()
                                val engine = SystemVoiceNarrationEngine(this@AgentDashboardActivity, storyboard.languageTag)
                                narrationEngine = engine
                                engine.generate(storyboard) { generated ->
                                    if (isFinishing || isDestroyed) return@generate
                                    output.text = generated.fold(
                                        { packageInfo ->
                                            "اكتمل توليد " + packageInfo.audioFiles.size + " مقاطع WAV محلية.\n" +
                                                "المدة المقاسة: " + (packageInfo.totalDurationMillis / 1000.0) + " ثانية.\n" +
                                                "الترجمة: " + packageInfo.captionsFile.name + "\n" +
                                                "المجلد: " + packageInfo.directory.absolutePath + "\n" +
                                                "تم إنشاء manifest يتضمن المصادر والأصول وإسناد الرخص."
                                        },
                                        { error -> "فشل توليد الصوت أو الترجمة: " + (error.message ?: "خطأ غير معروف") }
                                    )
                                }
                            },
                            { error -> output.text = "تعذر إعداد مشروع الصوت: " + (error.message ?: "خطأ غير معروف") }
                        )
                    }
                }
            }
        })

        content.addView(label("تخطيط إنتاج فيديو", 18f))
        val titleInput = EditText(this).apply {
            hint = "عنوان الفيديو أو الموضوع"; textSize = 13f
            setTextColor(0xFFFFFFFF.toInt()); setHintTextColor(0xFF8996A3.toInt())
        }
        content.addView(titleInput)
        content.addView(Button(this).apply {
            text = "إنشاء خطة الإنتاج"
            setOnClickListener {
                val plan = ContentProductionPlanner.create(titleInput.text.toString())
                output.text = if (plan == null) "أدخل عنواناً صالحاً." else buildString {
                    appendLine(plan.title)
                    plan.steps.forEach { appendLine(it.stage.toString() + ": " + it.state + " — " + it.description) }
                    appendLine(); append(plan.note)
                }
            }
        })
        content.addView(Button(this).apply { text = "إغلاق"; setOnClickListener { finish() } })
        setContentView(ScrollView(this).apply { addView(content) })
    }

    override fun onDestroy() { narrationEngine?.cancel(); narrationEngine = null; worker.shutdownNow(); super.onDestroy() }
}
