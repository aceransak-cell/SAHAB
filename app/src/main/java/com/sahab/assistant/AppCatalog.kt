package com.sahab.assistant

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build

data class InstalledSahabApp(
    val label: String,
    val packageName: String,
    val launchIntent: Intent
)

/**
 * Discovers launcher apps visible to Android's package-visibility rules.
 * It deliberately never substitutes a browser URL for an app launch.
 */
object AppCatalog {
    private val aliases = mapOf(
        "يوتيوب" to "youtube", "يوتوب" to "youtube",
        "واتساب" to "whatsapp", "واتس اب" to "whatsapp",
        "تيليجرام" to "telegram", "تلغرام" to "telegram",
        "انستغرام" to "instagram", "انستجرام" to "instagram",
        "تيك توك" to "tiktok",
        "سبوتيفاي" to "spotify",
        "خرائط قوقل" to "maps", "خرائط جوجل" to "maps",
        "جيميل" to "gmail", "جي ميل" to "gmail",
        "فيسبوك" to "facebook",
        "اكس" to "twitter", "تويتر" to "twitter",
        "نتفلكس" to "netflix", "نتفليكس" to "netflix",
        "شاهد" to "shahid",
        "ويكيبيديا" to "wikipedia",
        "قوقل" to "google", "جوجل" to "google",
        "شات جي بي تي" to "chatgpt", "شات جيبتي" to "chatgpt",
        "شات جيب تي" to "chatgpt", "جي بي تي" to "chatgpt",
        "شات" to "chatgpt", "الشات" to "chatgpt",
        "جيبتي" to "chatgpt", "جيبيتي" to "chatgpt",
        "يا سمسم" to "chatgpt", "ياسمسم" to "chatgpt",
        "كروم" to "chrome",
        "سناب" to "snapchat", "سناب شات" to "snapchat",
        "ماسنجر" to "messenger",
        "ثريدز" to "threads",
        "لينكد ان" to "linkedin", "لينكدإن" to "linkedin",
        "ديسكورد" to "discord",
        "ريديت" to "reddit",
        "بينترست" to "pinterest",
        "زوم" to "zoom",
        "تيمز" to "teams",
        "متجر بلاي" to "play store", "متجر جوجل" to "play store",
        "الاعدادات" to "settings", "الإعدادات" to "settings",
        "الملفات" to "files"
    )

    fun installedApps(context: Context): List<InstalledSahabApp> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val matches = try {
            if (Build.VERSION.SDK_INT >= 33) {
                context.packageManager.queryIntentActivities(
                    intent, PackageManager.ResolveInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.queryIntentActivities(intent, 0)
            }
        } catch (_: Exception) {
            emptyList<ResolveInfo>()
        }
        return matches.mapNotNull { info ->
            val activity = info.activityInfo ?: return@mapNotNull null
            val label = try { info.loadLabel(context.packageManager).toString() } catch (_: Exception) { activity.packageName }
            val launch = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).apply {
                component = ComponentName(activity.packageName, activity.name)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            InstalledSahabApp(label, activity.packageName, launch)
        }.distinctBy { it.packageName }.sortedBy { it.label.lowercase() }
    }

    fun find(context: Context, spokenName: String): InstalledSahabApp? {
        val cleanedName = spokenName.trim().removePrefix("تطبيق ").removePrefix("التطبيق ").removePrefix("برنامج ").removePrefix("البرنامج ")
        val wanted = normalize(cleanedName)
        if (wanted.isBlank()) return null
        val apps = installedApps(context)
        val alias = aliases.entries.firstOrNull { normalize(it.key) == wanted }?.value
        val query = alias ?: wanted
        return apps.firstOrNull { normalize(it.label) == query }
            ?: apps.firstOrNull { app -> aliases.any { (arabic, english) ->
                english == query && normalize(app.label) == normalize(arabic)
            } }
            ?: apps.firstOrNull { normalize(it.label).contains(query) || query.contains(normalize(it.label)) }
            ?: apps.firstOrNull { normalize(it.packageName).contains(query) }
    }

    fun launch(context: Context, spokenName: String): InstalledSahabApp? {
        val app = find(context, spokenName) ?: return null
        val launchedByAccessibility = SahabAccessibilityService.launchIntent(app.launchIntent)
        if (launchedByAccessibility) return app
        return try {
            context.startActivity(app.launchIntent)
            app
        } catch (_: Exception) {
            null
        }
    }

    fun normalize(value: String): String = value.lowercase()
        .replace(Regex("[\\u064B-\\u065F\\u0670]"), "")
        .replace("أ", "ا").replace("إ", "ا").replace("آ", "ا")
        .replace("ى", "ي").replace("ـ", "")
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
        .replace(Regex("\\s+"), " ")
}
