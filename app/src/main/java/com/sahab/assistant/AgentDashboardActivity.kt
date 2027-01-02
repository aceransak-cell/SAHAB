package com.sahab.assistant

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.content.ClipData
import android.content.Intent
import androidx.core.content.FileProvider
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
    private val agentExecutor = Executors.newSingleThreadExecutor()
    private val agentCoordinator by lazy(LazyThreadSafetyMode.NONE) { SahabAgentCoordinator(this) }
    private lateinit var output: TextView
    private lateinit var agentStatusOutput: TextView
    private val agentStatusListener: (List<SahabAgentExecutionStatusStore.Entry>) -> Unit = { entries ->
        runOnUiThread {
            if (!isFinishing && !isDestroyed &&
                ::agentStatusOutput.isInitialized && agentStatusOutput.isAttachedToWindow
            ) {
                renderAgentStatuses(entries)
            }
        }
    }
    private var latestImageCandidates: List<CommonsImageSearchAgent.LicensedImage> = emptyList()
    private var narrationEngine: SystemVoiceNarrationEngine? = null
    private var videoExporter: Media3ContentVideoExporter? = null
    private var latestStoryboard: ContentStoryboardBuilder.Project? = null
    private var latestNarrationPackage: SystemVoiceNarrationEngine.GeneratedPackage? = null
    private var latestExportedVideo: Media3ContentVideoExporter.ExportedVideo? = null
    @Volatile private var activeSequenceCancellation: java.util.concurrent.atomic.AtomicBoolean? = null
    @Volatile private var activeSequenceDialog: AlertDialog? = null


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val statusStoreAvailable = SahabAgentExecutionStatusStore.initialize(applicationContext)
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
        agentStatusOutput = label(
            if (statusStoreAvailable) "لا توجد نتائج تنفيذ سابقة في هذه الجلسة."
            else "سجل التنفيذ المشفر غير متاح؛ سيتم رفض بدء المهام حتى استعادة التخزين.",
            12f
        )
        content.addView(agentStatusOutput)

        content.addView(label("تشغيل الوكلاء عبر المنسق المركزي", 18f))
        content.addView(label(
            "اكتب طلباً طبيعياً. البحث يستخدم مزود Gemini أو DeepSeek المحدد. إنتاج المحتوى يستخدم RSS أو أدلة البحث ويتطلب موافقة صريحة. حفظ الأدلة في المعرفة يتطلب تحديد دفتر وموافقة.",
            12f
        ))
        val agentRequest = EditText(this).apply {
            hint = "مثال: ابحث عن أحدث تطورات بطاريات الحالة الصلبة"
            textSize = 13f
            setTextColor(0xFFFFFFFF.toInt()); setHintTextColor(0xFF8996A3.toInt())
        }
        content.addView(agentRequest)
        val agentTarget = EditText(this).apply {
            hint = "اختياري: رابط RSS أو معرف دفتر المعرفة أو اسم حزمة التطبيق"
            setSingleLine(true); textSize = 13f
            setTextColor(0xFFFFFFFF.toInt()); setHintTextColor(0xFF8996A3.toInt())
        }
        content.addView(agentTarget)
        val knowledgeNotebookId = EditText(this).apply {
            hint = "اختياري: معرف دفتر المعرفة لحفظ أدلة البحث بعد الموافقة"
            setSingleLine(true); textSize = 12f
            setTextColor(0xFFFFFFFF.toInt()); setHintTextColor(0xFF8996A3.toInt())
        }
        content.addView(knowledgeNotebookId)
        var latestAgentPlan: SahabAgentCoordinator.Plan? = null
        content.addView(Button(this).apply {
            text = "حلل الطلب وحدد الوكيل المناسب"
            setOnClickListener {
                when (val planning = agentCoordinator.plan(
                    agentRequest.text.toString(),
                    agentTarget.text.toString()
                )) {
                    is SahabAgentCoordinator.PlanningResult.Rejected -> {
                        latestAgentPlan = null
                        output.text = planning.reason
                    }
                    is SahabAgentCoordinator.PlanningResult.Ready -> {
                        latestAgentPlan = planning.plan
                        val plan = planning.plan
                        output.text = buildString {
                            append("الوكيل: ").append(plan.specialist).appendLine()
                            append("المهمة: ").append(plan.envelope.task.kind).appendLine()
                            append("الوصف: ").append(plan.description.summary).appendLine()
                            append("معرف المهمة: ").append(plan.envelope.taskId).appendLine()
                            if (plan.requiresApproval) append("تتطلب المهمة موافقة صريحة قبل التنفيذ.")
                        }
                    }
                }
            }
        })
        content.addView(Button(this).apply {
            text = "تنفيذ الخطة المحددة"
            setOnClickListener {
                val plan = latestAgentPlan
                if (plan == null) {
                    output.text = "حلل الطلب أولاً وحدد الوكيل."
                } else {
                    val executeApproved: (Boolean) -> Unit = { approved ->
                        output.text = "جارٍ تنفيذ المهمة عبر المنسق…"
                        val freshContextVerified = plan.envelope.task.kind in setOf(
                            SahabAgentTaskKind.SCREEN_UNDERSTANDING,
                            SahabAgentTaskKind.DEVICE_TASK
                        ) && SahabAccessibilityService.isEnabled() &&
                            !SahabAccessibilityService.currentPackage().isNullOrBlank() &&
                            SahabAccessibilityService.currentInteractionGeneration() >= 0L
                        worker.execute {
                            val receipt = agentCoordinator.execute(
                                plan = plan,
                                executor = agentExecutor,
                                approvalGranted = approved,
                                freshContextVerified = freshContextVerified
                            )
                            postAgentUiUpdate {
                                output.text = buildString {
                                    append("الوكيل: ").append(plan.specialist).appendLine()
                                    append("الحالة: ").append(
                                        if (receipt.errorCode == "DEVICE_ACTION_OUTCOME_UNKNOWN") {
                                            "OUTCOME_UNKNOWN"
                                        } else receipt.state
                                    ).appendLine()
                                    append("المدة: ").append(receipt.durationMillis).append(" ms").appendLine()
                                    receipt.errorCode?.let { append("رمز الخطأ: ").append(it).appendLine() }
                                    receipt.result?.let { result ->
                                        appendLine().append(result.summary)
                                        if (result.evidence.isNotEmpty()) {
                                            appendLine().appendLine("المصادر والأدلة:")
                                            result.evidence.take(12).forEachIndexed { index, evidence ->
                                                append(index + 1).append(". ").append(evidence.description).appendLine()
                                                evidence.sourceUri?.let { append(it).appendLine() }
                                            }
                                        }
                                        result.nextAction?.let { appendLine().appendLine(it) }
                                    }
                                }
                            }
                        }
                    }
                    if (plan.requiresApproval) {
                        AlertDialog.Builder(this@AgentDashboardActivity)
                            .setTitle("موافقة على تنفيذ المهمة")
                            .setMessage(plan.description.summary)
                            .setNegativeButton("إلغاء", null)
                            .setPositiveButton("موافقة وتنفيذ") { _, _ -> executeApproved(true) }
                            .show()
                    } else {
                        executeApproved(false)
                    }
                }
            }
        })
        content.addView(label("تنفيذ سلسلة مهام الجهاز", 18f))
        content.addView(label(
            "اكتب من خطوتين إلى خمس خطوات صريحة، كل خطوة في سطر مستقل. ستظهر موافقة منفصلة لكل خطوة، ويُعاد فحص سياق الشاشة قبل تنفيذها. تتوقف السلسلة عند أول خطوة غير ناجحة.",
            12f
        ))
        val deviceSequenceInput = EditText(this).apply {
            hint = "مثال:\nافتح تطبيق الإعدادات\nارجع للخلف"
            minLines = 3
            maxLines = 5
            textSize = 13f
            setSingleLine(false)
            setTextColor(0xFFFFFFFF.toInt())
            setHintTextColor(0xFF8996A3.toInt())
        }
        content.addView(deviceSequenceInput)
        content.addView(Button(this).apply {
            text = "مراجعة وتنفيذ سلسلة الخطوات"
            setOnClickListener {
                val requests = deviceSequenceInput.text.toString()
                    .lineSequence().map(String::trim).filter(String::isNotEmpty).toList()
                val validation = SahabAgentSequencePolicy.validate(requests)
                if (validation.errorCode != null) {
                    output.text = "السلسلة غير صالحة: " + validation.errorCode +
                        "\nاستخدم من خطوتين إلى خمس خطوات جهاز واضحة، كل خطوة في سطر."
                    return@setOnClickListener
                }

                val cancellation = java.util.concurrent.atomic.AtomicBoolean(false)
                activeSequenceCancellation?.set(true)
                activeSequenceCancellation = cancellation
                isEnabled = false
                output.text = "جارٍ تخطيط جميع الخطوات قبل تنفيذ أي إجراء…"
                worker.execute {
                    val receipt = runCatching {
                        agentCoordinator.executeDeviceSequence(
                            requests = validation.requests,
                            executor = agentExecutor,
                            approveStep = { stepIndex, totalSteps, plan ->
                                val decision = java.util.concurrent.atomic.AtomicBoolean(false)
                                val resolved = java.util.concurrent.atomic.AtomicBoolean(false)
                                val latch = java.util.concurrent.CountDownLatch(1)
                                if (cancellation.get() || Thread.currentThread().isInterrupted) {
                                    return@executeDeviceSequence false
                                }
                                runOnUiThread {
                                    if (cancellation.get() || isFinishing || isDestroyed) {
                                        resolved.set(true)
                                        latch.countDown()
                                    } else {
                                        val dialog = AlertDialog.Builder(this@AgentDashboardActivity)
                                            .setTitle("موافقة الخطوة $stepIndex من $totalSteps")
                                            .setMessage(
                                                plan.description.summary +
                                                    "\n\nالطلب الصريح:\n" + plan.envelope.task.objective +
                                                    "\n\nلن تُنفذ الخطوات التالية إلا بعد نجاح هذه الخطوة."
                                            )
                                            .setNegativeButton("إلغاء السلسلة") { _, _ ->
                                                if (resolved.compareAndSet(false, true)) {
                                                    decision.set(false)
                                                    latch.countDown()
                                                }
                                            }
                                            .setPositiveButton("موافقة على هذه الخطوة") { _, _ ->
                                                if (!cancellation.get() && resolved.compareAndSet(false, true)) {
                                                    decision.set(true)
                                                    latch.countDown()
                                                }
                                            }
                                            .setOnCancelListener {
                                                if (resolved.compareAndSet(false, true)) latch.countDown()
                                            }
                                            .create()
                                        activeSequenceDialog = dialog
                                        dialog.setOnDismissListener {
                                            if (activeSequenceDialog === dialog) activeSequenceDialog = null
                                        }
                                        if (cancellation.get()) {
                                            resolved.set(true)
                                            latch.countDown()
                                        } else {
                                            dialog.show()
                                        }
                                    }
                                }
                                val approved = try {
                                    latch.await(45, java.util.concurrent.TimeUnit.SECONDS)
                                } catch (_: InterruptedException) {
                                    Thread.currentThread().interrupt()
                                    false
                                }
                                if (!approved || cancellation.get()) {
                                    resolved.set(true)
                                    runOnUiThread {
                                        activeSequenceDialog?.dismiss()
                                        activeSequenceDialog = null
                                    }
                                    false
                                } else {
                                    decision.get() && !cancellation.get()
                                }
                            },
                            verifyFreshContext = { _, _, _ ->
                                if (cancellation.get() || Thread.currentThread().isInterrupted) {
                                    return@executeDeviceSequence false
                                }
                                val fresh = java.util.concurrent.atomic.AtomicBoolean(false)
                                val latch = java.util.concurrent.CountDownLatch(1)
                                runOnUiThread {
                                    fresh.set(
                                        !cancellation.get() && !isFinishing && !isDestroyed &&
                                            SahabAccessibilityService.isEnabled() &&
                                            !SahabAccessibilityService.currentPackage().isNullOrBlank() &&
                                            SahabAccessibilityService.currentInteractionGeneration() >= 0L
                                    )
                                    latch.countDown()
                                }
                                try {
                                    latch.await(10, java.util.concurrent.TimeUnit.SECONDS) &&
                                        fresh.get() && !cancellation.get()
                                } catch (_: InterruptedException) {
                                    Thread.currentThread().interrupt()
                                    false
                                }
                            },
                            isCancelled = { cancellation.get() || Thread.currentThread().isInterrupted }
                        )
                    }
                    receipt.onFailure {
                        SahabAgentExecutionStatusStore.recordSequenceFailure("SEQUENCE_EXECUTION_FAILED")
                    }
                    postAgentUiUpdate {
                        if (activeSequenceCancellation === cancellation) {
                            activeSequenceCancellation = null
                            activeSequenceDialog = null
                        }
                        if (!isFinishing && !isDestroyed) {
                            isEnabled = true
                            output.text = receipt.fold(
                            { result ->
                                buildString {
                                    append("نتيجة سلسلة المهام").appendLine()
                                    append("الخطوات: ").append(result.receipts.size)
                                        .append("/").append(result.totalSteps).appendLine()
                                    append("الحالة: ").append(
                                        if (result.completed) "اكتملت جميع الخطوات" else "توقفت السلسلة"
                                    ).appendLine()
                                    result.stoppedAtStep?.let {
                                        append("توقفت عند الخطوة: ").append(it).appendLine()
                                    }
                                    result.stopReason?.let {
                                        append("السبب: ").append(it).appendLine()
                                    }
                                    result.receipts.forEachIndexed { index, step ->
                                        appendLine()
                                        append("الخطوة ").append(index + 1).append(": ")
                                            .append(
                                                if (step.errorCode == "DEVICE_ACTION_OUTCOME_UNKNOWN") {
                                                    "OUTCOME_UNKNOWN"
                                                } else step.state
                                            )
                                        step.errorCode?.let { append(" — ").append(it) }
                                    }
                                }
                            },
                            { error ->
                                "تعذر تنفيذ سلسلة المهام: " + (error.message ?: "خطأ غير معروف")
                            }
                            )
                        }
                    }
                }
            }
        })

        content.addView(Button(this).apply {
            text = "حفظ الخطة في الطابور المشفر"
            setOnClickListener {
                val plan = latestAgentPlan
                output.text = when {
                    plan == null -> "حلل الطلب أولاً قبل حفظه."
                    agentCoordinator.enqueue(plan) -> "حُفظت المهمة في الطابور المشفر لمدة تصل إلى 24 ساعة. لن تبدأ تلقائياً."
                    else -> "تعذر حفظ المهمة: تحقق من التكرار أو امتلاء الطابور أو صلاحية المهمة."
                }
            }
        })
        content.addView(Button(this).apply {
            text = "بحث موثق ثم إعداد مسودة محتوى"
            setOnClickListener {
                val topic = agentRequest.text.toString().trim()
                val feedUrl = agentTarget.text.toString().trim().ifBlank { null }
                if (topic.isBlank()) {
                    output.text = "اكتب موضوع البحث أولاً."
                } else {
                    output.text = "ينفذ وكيل البحث المرحلة الأولى…"
                    worker.execute {
                        val engine = SahabAgentWorkflowEngine(agentCoordinator)
                        val stage = engine.researchAndPrepareDraft(topic, feedUrl, agentExecutor)
                        runOnUiThread {
                            val research = stage.researchReceipt
                            if (stage.draftPlan == null) {
                                output.text = "تعذر تجهيز المسودة بعد البحث. الحالة: " +
                                    research.state + " — " + (research.errorCode ?: research.result?.summary.orEmpty())
                            } else {
                                AlertDialog.Builder(this@AgentDashboardActivity)
                                    .setTitle("مراجعة الأدلة والعمليات التالية")
                                    .setMessage(
                                        "اكتمل البحث وأعيدت " + (research.result?.evidence?.size ?: 0) +
                                            " أدلة مرتبطة بمصادر HTTPS. يمكنك إعداد مسودة محتوى أو حفظ الأدلة في دفتر معرفة بعد موافقة مستقلة."
                                    )
                                    .setNegativeButton("إغلاق", null)
                                    .setPositiveButton("موافقة وإنشاء مسودة") { _, _ ->
                                        output.text = "وكيل المحتوى يبني المسودة من أدلة البحث…"
                                        worker.execute {
                                            val result = engine.executeApprovedDraft(
                                                stage, agentExecutor, approvalGranted = true
                                            )
                                            runOnUiThread {
                                                output.text = buildString {
                                                    append("البحث: ").append(result.research.state).appendLine()
                                                    append("المسودة: ").append(result.draft?.state ?: "لم تُنفذ").appendLine()
                                                    result.draft?.result?.let { appendLine().append(it.summary) }
                                                    result.draft?.errorCode?.let { appendLine().append(it) }
                                                }
                                            }
                                        }
                                    }
                                    .setNeutralButton("حفظ الأدلة في دفتر المعرفة") { _, _ ->
                                        val notebookId = knowledgeNotebookId.text.toString().trim()
                                        val planned = engine.prepareKnowledgeHandoff(stage, notebookId)
                                        if (planned is SahabAgentCoordinator.PlanningResult.Rejected) {
                                            output.text = planned.reason
                                        } else if (planned is SahabAgentCoordinator.PlanningResult.Ready) {
                                            val knowledgePlan = planned.plan
                                            AlertDialog.Builder(this@AgentDashboardActivity)
                                                .setTitle("موافقة على حفظ أدلة البحث")
                                                .setMessage(
                                                    "سيتم حفظ الأدلة وروابطها داخل دفتر المعرفة المحدد. لن تُرسل محتويات الدفتر إلى أي مزود خارجي. هل توافق؟"
                                                )
                                                .setNegativeButton("إلغاء", null)
                                                .setPositiveButton("موافقة وحفظ") { _, _ ->
                                                    output.text = "جارٍ حفظ أدلة البحث محلياً…"
                                                    worker.execute {
                                                        val receipt = agentCoordinator.execute(
                                                            knowledgePlan, agentExecutor, approvalGranted = true
                                                        )
                                                        runOnUiThread {
                                                            output.text = "حفظ المعرفة: " + receipt.state + "\n" +
                                                                (receipt.result?.summary ?: receipt.errorCode.orEmpty())
                                                        }
                                                    }
                                                }
                                                .show()
                                        }
                                    }
                                    .show()
                            }
                        }
                    }
                }
            }
        })
        content.addView(Button(this).apply {
            text = "إدارة وتشغيل الطابور المشفر"
            setOnClickListener {
                val records = agentCoordinator.queuedTasks()
                if (records.isEmpty()) {
                    output.text = "لا توجد مهام معلقة في الطابور المشفر."
                } else {
                    val labels = records.map { record ->
                        record.task.kind.name + " — " + record.task.objective.take(90) +
                            if (SahabAgentOrchestrator.route(record.task)?.requiresUserApproval == true) {
                                " [تحتاج موافقة]"
                            } else ""
                    }.toTypedArray()
                    AlertDialog.Builder(this@AgentDashboardActivity)
                        .setTitle("المهام المحفوظة مشفراً")
                        .setItems(labels) { _, index ->
                            val record = records[index]
                            val requiresApproval =
                                SahabAgentOrchestrator.route(record.task)?.requiresUserApproval == true
                            val runSelected: (Boolean) -> Unit = { approved ->
                                output.text = "جارٍ تشغيل المهمة المحفوظة…"
                                worker.execute {
                                    val receipt = agentCoordinator.executeQueuedTask(
                                        record.taskId, agentExecutor, approvalGranted = approved
                                    )
                                    postAgentUiUpdate {
                                        output.text = receipt?.let {
                                            "الحالة: " +
                                                (if (it.errorCode == "DEVICE_ACTION_OUTCOME_UNKNOWN") {
                                                    "OUTCOME_UNKNOWN"
                                                } else it.state) + "\n" +
                                                (it.result?.summary ?: it.errorCode.orEmpty())
                                        } ?: "تعذر تشغيل المهمة أو تغيرت حالتها."
                                    }
                                }
                            }
                            if (requiresApproval) {
                                AlertDialog.Builder(this@AgentDashboardActivity)
                                    .setTitle("موافقة صريحة مطلوبة")
                                    .setMessage("هل توافق على تنفيذ مهمة إنتاج المحتوى المحفوظة؟\n\n" + record.task.objective)
                                    .setNegativeButton("إلغاء", null)
                                    .setPositiveButton("موافقة وتنفيذ") { _, _ -> runSelected(true) }
                                    .show()
                            } else {
                                runSelected(false)
                            }
                        }
                        .setNegativeButton("إغلاق", null)
                        .show()
                }
            }
        })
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

        val selectedImageIndices = EditText(this).apply {
            hint = "أرقام الصور المختارة (مثال: 1,3,4)"; setSingleLine(true); textSize = 13f
            setTextColor(0xFFFFFFFF.toInt()); setHintTextColor(0xFF8996A3.toInt())
        }
        content.addView(selectedImageIndices)
        val selectedSceneNumbers = EditText(this).apply {
            hint = "أرقام المشاهد المقابلة (مثال: 1,2,3)"; setSingleLine(true); textSize = 13f
            setTextColor(0xFFFFFFFF.toInt()); setHintTextColor(0xFF8996A3.toInt())
        }
        content.addView(selectedSceneNumbers)
        content.addView(Button(this).apply {
            text = "موافقة وتنزيل الصور المختارة محلياً"
            setOnClickListener {
                val candidates = latestImageCandidates
                fun parseNumbers(value: String): List<Int>? {
                    val tokens = value.split(',').map(String::trim)
                    if (tokens.isEmpty() || tokens.any(String::isBlank)) return null
                    val parsed = mutableListOf<Int>()
                    for (token in tokens) parsed += token.toIntOrNull() ?: return null
                    return parsed
                }
                val indices = parseNumbers(selectedImageIndices.text.toString())
                val scenes = parseNumbers(selectedSceneNumbers.text.toString())
                if (indices == null || scenes == null || indices.size != scenes.size ||
                    indices.size !in 1..12 || indices.distinct().size != indices.size ||
                    scenes.distinct().size != scenes.size || indices.any { it !in 1..candidates.size } ||
                    scenes.any { it !in 1..120 }) {
                    output.text = "أدخل أرقام صور ومشاهد صحيحة ومتساوية العدد؛ كل مشهد يحتاج صورة واحدة."
                } else {
                    val selections = indices.indices.map { index ->
                        LocalContentAssetStore.Selection(candidates[indices[index] - 1], scenes[index])
                    }
                    output.text = "تمت الموافقة. جارٍ تنزيل الصور وفحص الملفات…"
                    worker.execute {
                        val result = runCatching { LocalContentAssetStore.downloadAndRegister(this@AgentDashboardActivity, selections) }
                        runOnUiThread {
                            output.text = result.fold(
                                { downloaded ->
                                    "تم تنزيل وتسجيل ${downloaded.files.size} صور محلياً. الحجم: ${downloaded.totalBytes / 1024} KB.\n" +
                                        ContentAssetRegistry.renderAttribution(downloaded.records)
                                },
                                { "فشل تنزيل الصور: " + (it.message ?: "خطأ غير معروف") }
                            )
                        }
                    }
                }
            }
        })
        content.addView(label(
            "التنزيل لا يبدأ إلا بعد اختيار أرقام الصور وأرقام المشاهد والضغط على زر الموافقة. النطاق: Wikimedia upload فقط؛ 8 MB للصورة و40 MB إجمالاً و8 ميغابكسل للصورة، JPEG/PNG/WebP.",
            11f
        ))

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
            "الأصول المحفوظة محلياً: " + ContentAssetRegistry.load(this@AgentDashboardActivity).size +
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
                        ContentStoryboardBuilder.build(draft, ContentAssetRegistry.load(this@AgentDashboardActivity))
                            ?: error("تعذر بناء مخطط مشاهد صالح.")
                    }
                    runOnUiThread {
                        result.fold(
                            { storyboard ->
                                narrationEngine?.cancel()
                                latestStoryboard = storyboard
                                latestNarrationPackage = null
                                latestExportedVideo = null
                                val engine = SystemVoiceNarrationEngine(this@AgentDashboardActivity, storyboard.languageTag)
                                narrationEngine = engine
                                engine.generate(storyboard) { generated ->
                                    if (isFinishing || isDestroyed) return@generate
                                    output.text = generated.fold(
                                        { packageInfo ->
                                            latestNarrationPackage = packageInfo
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

        content.addView(label("تركيب الفيديو وتصدير MP4", 18f))
        content.addView(label(
            "يتطلب توليد WAV أولاً، ثم تنزيل صورة معتمدة واحدة على الأقل لكل مشهد. يركب Media3 الصور والصوت، ويحرق الترجمة العربية داخل MP4 ويحتفظ أيضاً بملف SRT جانبي.",
            12f
        ))
        content.addView(Button(this).apply {
            text = "تركيب وتصدير MP4"
            setOnClickListener {
                val baseStoryboard = latestStoryboard
                val narration = latestNarrationPackage
                if (baseStoryboard == null || narration == null) {
                    output.text = "أنشئ الصوت والترجمة أولاً قبل تصدير الفيديو."
                    return@setOnClickListener
                }
                val storyboard = ContentStoryboardBuilder.attachAssets(
                    baseStoryboard, ContentAssetRegistry.load(this@AgentDashboardActivity)
                )
                latestStoryboard = storyboard
                latestExportedVideo = null
                output.text = "جارٍ تجهيز Media3…"
                val exporter = Media3ContentVideoExporter(this@AgentDashboardActivity)
                videoExporter?.cancel()
                videoExporter = exporter
                exporter.export(storyboard, narration) { result ->
                    if (isFinishing || isDestroyed) return@export
                    output.text = result.fold(
                        { video ->
                            latestExportedVideo = video
                            "اكتمل تصدير MP4.\nالحجم: ${video.fileSizeBytes / 1024 / 1024} MB.\n" +
                                "المدة: ${video.durationMillis / 1000.0} ثانية.\n" +
                                "الفيديو: ${video.videoFile.absolutePath}\n" +
                                "الترجمة الجانبية: ${video.captionsFile.absolutePath}\n" +
                                "ملف المصادر والرخص: ${video.manifestFile.absolutePath}"
                        },
                        { "فشل تصدير MP4: " + (it.message ?: "خطأ غير معروف") }
                    )
                }
            }
        })
        content.addView(Button(this).apply {
            text = "مشاركة ملف MP4"
            setOnClickListener { shareOutputFile(latestExportedVideo?.videoFile, "video/mp4", "فيديو SAHAB") }
        })
        content.addView(Button(this).apply {
            text = "مشاركة الترجمة SRT"
            setOnClickListener { shareOutputFile(latestExportedVideo?.captionsFile, "application/x-subrip", "ترجمة SAHAB") }
        })
        content.addView(Button(this).apply {
            text = "مشاركة ملف المصادر والرخص"
            setOnClickListener { shareOutputFile(latestExportedVideo?.manifestFile, "application/json", "مصادر ورخص SAHAB") }
        })
        content.addView(Button(this).apply {
            text = "إلغاء تصدير الفيديو"
            setOnClickListener {
                videoExporter?.cancel()
                output.text = "تم طلب إلغاء التصدير."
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
        renderAgentStatuses(SahabAgentExecutionStatusStore.snapshot())
        val coordinator = agentCoordinator
        worker.execute {
            coordinator.recoverInterruptedQueueTasks()
        }
    }

    private fun postAgentUiUpdate(update: () -> Unit) {
        runOnUiThread {
            if (isFinishing || isDestroyed || !::output.isInitialized || !output.isAttachedToWindow) {
                return@runOnUiThread
            }
            update()
        }
    }

    private fun renderAgentStatuses(entries: List<SahabAgentExecutionStatusStore.Entry>) {
        if (!SahabAgentExecutionStatusStore.isStorageHealthy()) {
            agentStatusOutput.text =
                "سجل التنفيذ المشفر غير متاح؛ لن يبدأ أي وكيل دون حفظ علامة التنفيذ أولاً."
            return
        }
        val recent = entries.take(5)
        agentStatusOutput.text = if (recent.isEmpty()) {
            "لا توجد نتائج تنفيذ سابقة."
        } else {
            buildString {
                appendLine("حالات التنفيذ الأخيرة (بيانات الحالة فقط):")
                recent.forEach { entry ->
                    append(
                        if (entry.kind == "DEVICE_SEQUENCE") "سلسلة الجهاز" else "مهمة"
                    ).append(": ")
                    append(
                        when (entry.state) {
                            "OUTCOME_UNKNOWN" -> "نتيجة الإجراء غير معروفة — لن يعاد التنفيذ تلقائياً"
                            "INTERRUPTED" -> "توقفت المهمة عند إعادة تشغيل التطبيق"
                            "RUNNING" -> "قيد التنفيذ"
                            "SUCCEEDED" -> "اكتملت"
                            "FAILED" -> "فشلت"
                            "STOPPED" -> "توقفت"
                            "REJECTED" -> "مرفوضة"
                            "EXPIRED" -> "انتهت صلاحيتها"
                            "CANCELLED" -> "أُلغيت"
                            "BLOCKED" -> "محظورة"
                            "NEEDS_USER_INPUT" -> "تحتاج إلى إدخال المستخدم"
                            else -> entry.state
                        }
                    )
                    entry.errorCode?.let { append(" — ").append(it) }
                    if (entry.stepStates.isNotEmpty()) {
                        appendLine()
                        append("الخطوات: ").append(entry.stepStates.joinToString("، "))
                    }
                    appendLine()
                }
            }.trim()
        }
    }

    private fun shareOutputFile(file: java.io.File?, mimeType: String, title: String) {
        if (file == null || !file.isFile) {
            output.text = "لا يوجد ملف مكتمل للمشاركة."
            return
        }
        runCatching {
            val uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newUri(contentResolver, title, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, title))
        }.onFailure { output.text = "تعذرت مشاركة الملف: " + (it.message ?: "خطأ غير معروف") }
    }

    override fun onStart() {
        super.onStart()
        SahabAgentExecutionStatusStore.addListener(agentStatusListener)
    }

    override fun onStop() {
        SahabAgentExecutionStatusStore.removeListener(agentStatusListener)
        activeSequenceCancellation?.set(true)
        activeSequenceDialog?.dismiss()
        activeSequenceDialog = null
        super.onStop()
    }

    override fun onDestroy() {
        SahabAgentExecutionStatusStore.removeListener(agentStatusListener)
        activeSequenceCancellation?.set(true)
        activeSequenceDialog?.dismiss()
        activeSequenceDialog = null
        activeSequenceCancellation = null
        videoExporter?.cancel()
        videoExporter = null
        narrationEngine?.cancel()
        narrationEngine = null
        worker.shutdownNow()
        // Drop queued tasks and interrupt pre-dispatch work. Device agents that
        // already crossed dispatch now absorb interruption while collecting
        // their bounded Accessibility/app-launch verification result.
        agentExecutor.shutdownNow()
        super.onDestroy()
    }
}
