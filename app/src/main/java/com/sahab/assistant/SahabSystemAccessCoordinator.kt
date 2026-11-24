package com.sahab.assistant

import android.app.Activity
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings

/**
 * Coordinates Android assistant-role and first-run special-access setup.
 * Permission-result state and Activity lifecycle remain owned by MainActivity.
 */
internal class SahabSystemAccessCoordinator(
    private val activity: Activity,
    private val onStatus: (String) -> Unit
) {

    fun requestAssistantRole(requestCode: Int) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            onStatus("تعيين المساعد الافتراضي يحتاج Android 10 أو أحدث.")
            return
        }
        val roleManager = activity.getSystemService(RoleManager::class.java)
        if (!roleManager.isRoleAvailable(RoleManager.ROLE_ASSISTANT)) {
            onStatus("ميزة المساعد الافتراضي غير متاحة من نظام Android على هذا الجهاز.")
            return
        }
        if (roleManager.isRoleHeld(RoleManager.ROLE_ASSISTANT)) {
            onStatus("سحاب معيّن بالفعل كمساعد Android الافتراضي.")
            return
        }
        try {
            activity.startActivityForResult(
                roleManager.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT),
                requestCode
            )
        } catch (error: Exception) {
            onStatus("تعذر طلب تعيين سحاب كمساعد افتراضي: ${error.message ?: "خطأ غير معروف"}")
        }
    }

    fun isAccessibilityEnabled(): Boolean {
        val enabled = Settings.Secure.getString(
            activity.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty()
        val component = ComponentName(
            activity,
            SahabAccessibilityService::class.java
        ).flattenToString()
        return enabled.split(':').any { it.equals(component, ignoreCase = true) }
    }

    fun continueFirstRunSpecialAccessSetup() {
        val prefs = activity.getSharedPreferences("sahab_first_run_setup", Activity.MODE_PRIVATE)
        if (!Settings.System.canWrite(activity) &&
            !prefs.getBoolean("brightness_settings_opened", false)
        ) {
            if (openSettingsSafe(
                    Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                        data = Uri.parse("package:${activity.packageName}")
                    },
                    "إعدادات تعديل إعدادات النظام"
                )
            ) {
                prefs.edit().putBoolean("brightness_settings_opened", true).apply()
            }
            return
        }
        if (!isAccessibilityEnabled() &&
            !prefs.getBoolean("accessibility_settings_opened", false)
        ) {
            if (openSettingsSafe(
                    Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
                    "إعدادات إمكانية الوصول"
                )
            ) {
                prefs.edit().putBoolean("accessibility_settings_opened", true).apply()
                onStatus(
                    "ابحث عن «سحاب لقراءة الشاشة والتحكم» وفعّله. " +
                        "إذا منع Android التفعيل، افتح معلومات التطبيق واسمح بإعدادات الوصول المحمية أولاً."
                )
            }
        }
    }

    fun openAccessibilitySettings() {
        if (isAccessibilityEnabled() && SahabAccessibilityService.isEnabled()) {
            onStatus("خدمة سحاب لقراءة الشاشة والتحكم مفعّلة ومتّصلة بنظام Android.")
            return
        }
        if (isAccessibilityEnabled() && !SahabAccessibilityService.isEnabled()) {
            onStatus(
                "إعداد إمكانية الوصول يظهر مفعّلاً، لكن خدمة سحاب لم تتصل بعملية التطبيق. " +
                    "افتح إعدادات الوصول، أوقف خدمة سحاب ثم فعّلها مجدداً. إذا استمر الانقطاع فأعد تشغيل الهاتف."
            )
        }
        if (openSettingsSafe(
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
                "إعدادات إمكانية الوصول"
            )
        ) {
            onStatus(
                "فعّل «سحاب لقراءة الشاشة والتحكم». " +
                    "إذا ظهر أن الإعداد محظور، ارجع وافتح معلومات تطبيق سحاب ثم اسمح بإعدادات الوصول المحمية."
            )
        }
    }

    fun openRestrictedSettingsHelp() {
        val opened = openSettingsSafe(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${activity.packageName}")
            },
            "معلومات تطبيق سحاب"
        )
        if (opened) {
            onStatus(
                "في معلومات التطبيق، افتح قائمة ⋮ واختر «السماح بالإعدادات المحمية» إن ظهر الخيار، " +
                    "ثم ارجع وافتح إعدادات إمكانية الوصول وفعّل خدمة سحاب."
            )
        }
    }

    fun openSettingsSafe(intent: Intent, label: String): Boolean {
        return try {
            if (intent.resolveActivity(activity.packageManager) == null) {
                onStatus("تعذر فتح $label على هذا الجهاز.")
                false
            } else {
                activity.startActivity(intent)
                true
            }
        } catch (error: Exception) {
            onStatus("تعذر فتح $label: ${error.message ?: "خطأ غير معروف"}")
            false
        }
    }
}
