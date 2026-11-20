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
        }.distinctBy { it.launchIntent.component }.sortedBy { it.label.lowercase() }
    }

    fun findMatches(context: Context, spokenName: String): List<InstalledSahabApp> {
        val cleanedName = spokenName.trim().removePrefix("تطبيق ").removePrefix("التطبيق ")
            .removePrefix("برنامج ").removePrefix("البرنامج ")
        val wanted = normalize(cleanedName)
        if (wanted.isBlank()) return emptyList()
        val aliasEntry = aliases.entries.firstOrNull { normalize(it.key) == wanted }
        val query = aliasEntry?.value ?: wanted
        val apps = installedApps(context)
        fun score(app: InstalledSahabApp): Int {
            val label = normalize(app.label)
            val packageName = normalize(app.packageName)
            return when {
                label == query || packageName == query -> 100
                aliasEntry != null && label == normalize(aliasEntry.key) -> 100
                packageName.substringAfterLast(' ') == query -> 90
                label.startsWith(query) || query.startsWith(label) -> 75
                label.contains(query) || query.contains(label) -> 60
                packageName.contains(query) -> 45
                else -> 0
            }
        }
        val ranked = apps.map { it to score(it) }.filter { it.second > 0 }
        val best = ranked.maxOfOrNull { it.second } ?: return emptyList()
        val bestMatches = ranked.filter { it.second == best }.map { it.first }
        val prefs = context.getSharedPreferences("sahab_app_choices", Context.MODE_PRIVATE)
        val preferred = prefs.getString("choice_$wanted", null)
            ?: prefs.getString("choice_$query", null)
        if (preferred != null) {
            val selected = bestMatches.filter { app ->
                preferred == app.packageName + "|" + app.launchIntent.component?.className
            }
            if (selected.isNotEmpty()) return selected
        }
        return bestMatches
    }

    fun rememberChoice(context: Context, app: InstalledSahabApp) {
        val componentKey = app.packageName + "|" + app.launchIntent.component?.className
        val prefs = context.getSharedPreferences("sahab_app_choices", Context.MODE_PRIVATE).edit()
        val keys = linkedSetOf(normalize(app.label), normalize(app.packageName.substringAfterLast('.')))
        aliases.forEach { (arabic, english) ->
            if (normalize(english) == normalize(app.packageName.substringAfterLast('.'))) keys.add(normalize(arabic))
        }
        keys.filter { it.isNotBlank() }.forEach { key -> prefs.putString("choice_$key", componentKey) }
        prefs.apply()
    }

    fun find(context: Context, spokenName: String): InstalledSahabApp? =
        findMatches(context, spokenName).singleOrNull()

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
