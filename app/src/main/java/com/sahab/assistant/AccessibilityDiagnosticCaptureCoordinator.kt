package com.sahab.assistant

import android.content.Context
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * One-shot, user-armed diagnostics capture. The report stays in app-private
 * preferences until the user explicitly shares or clears it.
 */
internal object AccessibilityDiagnosticCaptureCoordinator {
    private const val PREFS = "sahab_accessibility_tree_diagnostics"
    private const val KEY_PENDING_PACKAGE = "pending_package"
    private const val KEY_PENDING_AT = "pending_at"
    private const val PENDING_TTL_MS = 5 * 60 * 1000L
    private const val KEY_REPORT = "report_json"
    private const val KEY_REPORT_PACKAGE = "report_package"
    private const val KEY_CAPTURED_AT = "captured_at"

    data class Target(val label: String, val packageName: String)
    data class SavedReport(
        val packageName: String,
        val json: String,
        val capturedAt: Long,
        val nodeCount: Int
    )

    val supportedTargets = listOf(
        Target("WhatsApp", "com.whatsapp"),
        Target("Telegram", "org.telegram.messenger"),
        Target("ChatGPT", "com.openai.chatgpt")
    )

    fun arm(context: Context, packageName: String): Boolean {
        if (supportedTargets.none { it.packageName == packageName }) return false
        synchronized(this) {
            preferences(context).edit()
                .remove(KEY_REPORT)
                .remove(KEY_REPORT_PACKAGE)
                .remove(KEY_CAPTURED_AT)
                .putString(KEY_PENDING_PACKAGE, packageName)
                .putLong(KEY_PENDING_AT, System.currentTimeMillis())
                .apply()
        }
        return true
    }

    fun pendingPackage(context: Context): String? {
        val prefs = preferences(context)
        val pending = prefs.getString(KEY_PENDING_PACKAGE, null) ?: return null
        if (System.currentTimeMillis() - prefs.getLong(KEY_PENDING_AT, 0L) > PENDING_TTL_MS) {
            clearPending(context)
            return null
        }
        return pending
    }

    /**
     * Capture only after an explicit arm and only on a real app-window event.
     * The first eligible matching event consumes the one-shot request.
     */
    fun captureIfArmed(
        context: Context,
        root: AccessibilityNodeInfo,
        eventType: Int
    ): Boolean {
        if (!AccessibilityDiagnosticCapturePolicy.isEligibleEvent(eventType)) return false
        synchronized(this) {
            val prefs = preferences(context)
            val expectedPackage = prefs.getString(KEY_PENDING_PACKAGE, null) ?: return false
            if (System.currentTimeMillis() - prefs.getLong(KEY_PENDING_AT, 0L) > PENDING_TTL_MS) {
                prefs.edit().remove(KEY_PENDING_PACKAGE).remove(KEY_PENDING_AT).apply()
                return false
            }
            val actualPackage = root.packageName?.toString().orEmpty()
            if (!AccessibilityDiagnosticCapturePolicy.matches(expectedPackage, actualPackage)) {
                return false
            }
            val report = AccessibilityTreeDiagnostics.capture(root, expectedPackage)
                ?: return false
            if (!AccessibilityDiagnosticCapturePolicy.hasUsableTree(report.nodes.size)) return false
            val json = report.toJson()
            prefs.edit()
                .remove(KEY_PENDING_PACKAGE)
                .remove(KEY_PENDING_AT)
                .putString(KEY_REPORT, json)
                .putString(KEY_REPORT_PACKAGE, expectedPackage)
                .putLong(KEY_CAPTURED_AT, System.currentTimeMillis())
                .apply()
            return true
        }
    }

    fun savedReport(context: Context): SavedReport? {
        val prefs = preferences(context)
        val json = prefs.getString(KEY_REPORT, null) ?: return null
        val packageName = prefs.getString(KEY_REPORT_PACKAGE, null) ?: return null
        val nodeCount = runCatching {
            org.json.JSONObject(json).optInt("nodeCount", 0)
        }.getOrDefault(0)
        if (nodeCount <= 0) return null
        return SavedReport(
            packageName = packageName,
            json = json,
            capturedAt = prefs.getLong(KEY_CAPTURED_AT, 0L),
            nodeCount = nodeCount
        )
    }

    fun clearPending(context: Context) {
        preferences(context).edit().remove(KEY_PENDING_PACKAGE).remove(KEY_PENDING_AT).apply()
    }

    fun clearReport(context: Context) {
        preferences(context).edit()
            .remove(KEY_REPORT)
            .remove(KEY_REPORT_PACKAGE)
            .remove(KEY_CAPTURED_AT)
            .apply()
    }

    private fun preferences(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

/** Pure gate for the one-shot target/event match. */
internal object AccessibilityDiagnosticCapturePolicy {
    fun isEligibleEvent(eventType: Int): Boolean =
        eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED

    fun hasUsableTree(nodeCount: Int): Boolean = nodeCount >= 3

    fun matches(expectedPackage: String, actualPackage: String): Boolean =
        expectedPackage.isNotBlank() && expectedPackage == actualPackage
}
