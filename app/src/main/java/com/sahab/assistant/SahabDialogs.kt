package com.sahab.assistant

import android.app.Activity
import android.app.AlertDialog

/**
 * Presents local SAHAB data and installed-app dialogs.
 * Activity lifecycle and status view ownership remain in MainActivity.
 */
internal object SahabDialogs {

    fun showInstalledApps(activity: Activity, onStatus: (String) -> Unit) {
        val apps = AppCatalog.installedApps(activity)
        if (apps.isEmpty()) {
            AlertDialog.Builder(activity)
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

        AlertDialog.Builder(activity)
            .setTitle("التطبيقات المثبتة على الهاتف")
            .setItems(labels.toTypedArray()) { _, which ->
                val app = apps[which]
                AppCatalog.rememberChoice(activity, app)
                val opened = try { AppCatalog.launch(activity, app) } catch (_: Exception) { null }
                onStatus(if (opened != null) {
                    "طلبت فتح ${app.label} · ${app.profileLabel}"
                } else {
                    "تعذر فتح ${app.label} في ${app.profileLabel}"
                })
            }
            .setNegativeButton("إغلاق", null)
            .show()
    }

    fun showDiagnostics(activity: Activity, onStatus: (String) -> Unit) {
        val report = AccessibilityDiagnosticCaptureCoordinator.savedReport(activity)
        val inventory = report?.let { AccessibilityTreeReportAnalyzer.analyze(it.json) }
        val pendingPackage = AccessibilityDiagnosticCaptureCoordinator.pendingPackage(activity)
        val reportStatus = when {
            report != null -> {
                val sendCount = inventory?.sendCandidates?.size ?: 0
                val actionableSendCount = inventory?.sendCandidates
                    ?.count { it.actionableByMetadata } ?: 0
                val editableCount = inventory?.editableFields?.size ?: 0
                val redactedCount = inventory?.redactedSubtreeCount ?: 0
                val truncationNote = if (inventory?.truncated == true) {
                    "\\nتنبيه: التقرير مقتطع؛ قد توجد عناصر إضافية لم تدخل في التحليل."
                } else ""
                "\\n\\nتقرير بنية جاهز: ${report.packageName} · ${report.nodeCount} عنصر.\\nمرشحو الإرسال: $sendCount · المؤهلون مبدئياً حسب خصائص العقدة: $actionableSendCount · حقول الكتابة: $editableCount · أجزاء مستبعدة لحماية الخصوصية: $redactedCount.$truncationNote"
            }
            pendingPackage != null -> "\n\nبانتظار فتح التطبيق المحدد لالتقاط بنيته: $pendingPackage"
            else -> "\n\nلا يوجد تقرير بنية محفوظ حالياً."
        }
        AlertDialog.Builder(activity)
            .setTitle("سجل سحاب المحلي")
            .setMessage(SahabDiagnostics.recent(activity) + reportStatus)
            .setPositiveButton(if (report != null) "مشاركة التقرير" else "التقاط بنية تطبيق") { _, _ ->
                if (report != null) {
                    shareAccessibilityReport(activity, report.json, onStatus)
                } else {
                    chooseDiagnosticTarget(activity, onStatus)
                }
            }
            .setNeutralButton("مسح البيانات المحلية") { _, _ ->
                SahabDiagnostics.clear(activity)
                AccessibilityDiagnosticCaptureCoordinator.clearPending(activity)
                AccessibilityDiagnosticCaptureCoordinator.clearReport(activity)
                onStatus("تم مسح سجل التشخيص وتقارير البنية المحلية.")
            }
            .setNegativeButton("إغلاق", null)
            .show()
    }

    private fun chooseDiagnosticTarget(activity: Activity, onStatus: (String) -> Unit) {
        if (!SahabAccessibilityService.isEnabled()) {
            AlertDialog.Builder(activity)
                .setTitle("يلزم تفعيل قراءة الشاشة")
                .setMessage("فعّل خدمة سحاب Accessibility أولاً حتى يظهر زر التقاط بنية الشاشة داخل التطبيق المحدد.")
                .setPositiveButton("فتح إعدادات الوصول") { _, _ ->
                    try {
                        activity.startActivity(
                            android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
                        )
                    } catch (_: Exception) {
                        onStatus("تعذر فتح إعدادات الوصول.")
                    }
                }
                .setNegativeButton("إلغاء", null)
                .show()
            return
        }
        val targets = AccessibilityDiagnosticCaptureCoordinator.supportedTargets
        val available = targets.filter { target ->
            runCatching {
                activity.packageManager.getLaunchIntentForPackage(target.packageName) != null
            }.getOrDefault(false)
        }
        if (available.isEmpty()) {
            onStatus("لم يتم العثور على WhatsApp أو Telegram أو ChatGPT كتطبيقات قابلة للفتح.")
            return
        }
        AlertDialog.Builder(activity)
            .setTitle("اختر التطبيق لالتقاط بنيته")
            .setItems(available.map { it.label }.toTypedArray()) { _, which ->
                val target = available[which]
                if (!AccessibilityDiagnosticCaptureCoordinator.arm(activity, target.packageName)) {
                    onStatus("تعذر تجهيز التقاط بنية التطبيق.")
                    return@setItems
                }
                val launchIntent = runCatching {
                    activity.packageManager.getLaunchIntentForPackage(target.packageName)
                }.getOrNull()
                if (launchIntent == null) {
                    AccessibilityDiagnosticCaptureCoordinator.clearPending(activity)
                    onStatus("التطبيق لم يعد متاحاً للفتح.")
                    return@setItems
                }
                try {
                    activity.startActivity(launchIntent)
                    onStatus("انتقل إلى الشاشة المطلوبة في ${target.label} واضغط زر «التقاط بنية الشاشة» الذي سيظهر مؤقتاً؛ ثم عُد إلى سحاب لمشاركة التقرير.")
                } catch (_: Exception) {
                    AccessibilityDiagnosticCaptureCoordinator.clearPending(activity)
                    onStatus("تعذر فتح ${target.label} لالتقاط بنيته.")
                }
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun shareAccessibilityReport(
        activity: Activity,
        reportJson: String,
        onStatus: (String) -> Unit
    ) {
        val sendIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(android.content.Intent.EXTRA_SUBJECT, "SAHAB Accessibility structure report")
            putExtra(android.content.Intent.EXTRA_TEXT, reportJson)
        }
        try {
            activity.startActivity(
                android.content.Intent.createChooser(sendIntent, "مشاركة تقرير بنية التطبيق")
            )
            onStatus("تم فتح نافذة مشاركة التقرير. اختر الجهة التي تريد إرسال التقرير إليها.")
        } catch (_: Exception) {
            onStatus("تعذر فتح نافذة مشاركة التقرير.")
        }
    }

    fun showLearningMemory(activity: Activity, onStatus: (String) -> Unit) {
        AlertDialog.Builder(activity)
            .setTitle("ذاكرة التعلم المحلي")
            .setMessage(SkillMemory.summary(activity))
            .setPositiveButton("مسح ذاكرة الخبرة") { _, _ ->
                SkillMemory.clear(activity)
                onStatus("تم مسح إحصاءات التعلم المحلي.")
            }
            .setNegativeButton("إغلاق", null)
            .show()
    }
}
