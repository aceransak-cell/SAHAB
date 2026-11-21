package com.sahab.assistant

import android.content.Context
import android.content.Intent

/**
 * Resolves and launches installed apps and external Android intents.
 * Accessibility gesture and node logic remain in SahabAccessibilityService.
 */
internal object AccessibilityAppLauncher {

    fun launchPackage(context: Context, packageName: String): Boolean {
        val resolvedIntent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        return launchIntent(context, resolvedIntent)
    }

    fun launchIntent(context: Context, intent: Intent): Boolean {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (intent.resolveActivity(context.packageManager) == null) return false
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }
}
