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
        AlertDialog.Builder(activity)
            .setTitle("سجل سحاب المحلي")
            .setMessage(SahabDiagnostics.recent(activity))
            .setPositiveButton("مسح السجل") { _, _ ->
                SahabDiagnostics.clear(activity)
                onStatus("تم مسح سجل التشخيص المحلي.")
            }
            .setNegativeButton("إغلاق", null)
            .show()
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
