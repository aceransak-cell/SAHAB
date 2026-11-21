package com.sahab.assistant

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build
import android.os.Process
import android.os.UserHandle
import android.os.UserManager

data class InstalledSahabApp(
    val label: String,
    val packageName: String,
    val launchIntent: Intent,
    val userHandle: UserHandle? = null,
    val profileLabel: String = "الشخصي"
)

/**
 * Discovers launchable apps in profiles Android exposes to LauncherApps.
 * It never requests QUERY_ALL_PACKAGES and never substitutes a browser for an app.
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
        "الملفات" to "files",
        "فايبر" to "viber", "فايرفوكس" to "firefox", "ايدج" to "edge",
        "برايفت" to "brave", "كاميرا" to "camera", "الاستديو" to "gallery",
        "معرض الصور" to "gallery", "صور جوجل" to "photos",
        "جوجل درايف" to "drive", "قوقل درايف" to "drive", "درايف" to "drive",
        "ون درايف" to "onedrive", "دروب بوكس" to "dropbox",
        "مستندات جوجل" to "docs", "جوجل دوكس" to "docs", "دوكس" to "docs",
        "جداول جوجل" to "sheets", "شيتس" to "sheets", "العروض" to "slides",
        "جوجل كيب" to "keep", "كييب" to "keep", "خرائط" to "maps", "مابس" to "maps",
        "قوقل بلاي" to "play store", "جوجل بلاي" to "play store", "بلاي ستور" to "play store",
        "يوتيوب ميوزك" to "youtube music", "ميوزك" to "music", "الموسيقى" to "music",
        "رسائل جوجل" to "messages", "الرسائل" to "messages", "مسجات" to "messages",
        "الهاتف" to "phone", "الاتصال" to "phone", "جهات الاتصال" to "contacts", "الاسماء" to "contacts",
        "التقويم" to "calendar", "جوجل كالندر" to "calendar", "المنبه" to "clock",
        "الحاسبة" to "calculator", "الآلة الحاسبة" to "calculator", "مسجل الصوت" to "recorder",
        "واتس" to "whatsapp", "فيس" to "facebook", "فيس بوك" to "facebook", "انستا" to "instagram",
        "تكتوك" to "tiktok", "اكس تويتر" to "twitter", "مايكروسوفت تيمز" to "teams",
        "مايكروسوفت وورد" to "word", "وورد" to "word", "اكسل" to "excel",
        "باوربوينت" to "powerpoint", "اوتلوك" to "outlook",
        "كانفا" to "canva", "بينانس" to "binance", "امازون" to "amazon",
        "علي اكسبرس" to "aliexpress", "شي ان" to "shein", "نون" to "noon",
        "اوبر" to "uber", "كريم" to "careem", "بولت" to "bolt",
        "سبوتفاي" to "spotify", "ديزر" to "deezer", "انغامي" to "anghami",
        "شاهد في اي بي" to "shahid", "ديزني بلس" to "disney", "برايم فيديو" to "prime video",
        "كاب كت" to "capcut", "لايت روم" to "lightroom", "فوتوشوب" to "photoshop",
        "سيجنال" to "signal", "وي تشات" to "wechat", "سكايب" to "skype",
        "سلاك" to "slack", "تريلو" to "trello", "نوشن" to "notion",
        "جيتهب" to "github", "جيت هب" to "github",
        "github" to "github", "com.github.android" to "github",
        "ترمكس" to "termux", "تيرمكس" to "termux", "termux" to "termux",
        "com.termux" to "termux",
        "لادب" to "ladb", "ladb" to "ladb", "com.draco.ladb" to "ladb",
        "com.whatsapp" to "whatsapp",
        "org.telegram.messenger" to "telegram",
        "com.instagram.android" to "instagram",
        "com.zhiliaoapp.musically" to "tiktok",
        "com.facebook.katana" to "facebook",
        "com.facebook.orca" to "messenger",
        "com.snapchat.android" to "snapchat",
        "com.twitter.android" to "twitter",
        "com.google.android.youtube" to "youtube",
        "com.android.chrome" to "chrome",
        "com.google.android.gm" to "gmail",
        "com.google.android.apps.maps" to "maps",
        "com.android.vending" to "play store",
        "com.spotify.music" to "spotify",
        "com.netflix.mediaclient" to "netflix",
        "com.openai.chatgpt" to "chatgpt",
        "com.discord" to "discord",
        "com.reddit.frontpage" to "reddit",
        "com.linkedin.android" to "linkedin",
        "us.zoom.videomeetings" to "zoom",
        "com.microsoft.teams" to "teams",
        "com.microsoft.office.outlook" to "outlook",
        "com.google.android.apps.docs" to "drive",
        "com.google.android.apps.photos" to "photos",
        "com.android.settings" to "settings",
        "com.google.android.dialer" to "phone",
        "com.google.android.contacts" to "contacts",
        "com.google.android.calendar" to "calendar",
        "com.google.android.calculator" to "calculator",
        // Common Arabic and English names for apps currently found on the device.
        "كلود" to "claude", "كلود اي اي" to "claude", "claude" to "claude", "com.anthropic.claude" to "claude",
        "بيربلكسيتي" to "perplexity", "perplexity" to "perplexity", "ai.perplexity.app.android" to "perplexity",
        "كوين" to "qwen", "كيوين" to "qwen", "qwen" to "qwen", "tongyi" to "qwen", "com.tongyi.intl" to "qwen",
        "ديب سيك" to "deepseek", "ديبسيك" to "deepseek", "deepseek" to "deepseek",
        "خرائط ياندكس" to "yandex maps", "ياندكس مابس" to "yandex maps", "yandex maps" to "yandex maps",
        "ياندكس" to "yandex", "yandex" to "yandex", "تاكسي ياندكس" to "yandex taxi", "ياندكس تاكسي" to "yandex taxi",
        "فكونتاكتي" to "vk", "في كي" to "vk", "vk" to "vk", "فايبر" to "viber",
        "بينتريست" to "pinterest", "pinterest" to "pinterest", "سناب تيوب" to "snaptube", "snaptube" to "snaptube",
        "ون مي" to "one me", "وان مي" to "one me", "one me" to "one me",
        "او زون" to "ozon", "اوزون" to "ozon", "ozon" to "ozon", "وايلد بيريز" to "wildberries", "wildberries" to "wildberries",
        "علي بابا" to "alibaba", "علي بابا انترناشيونال" to "alibaba", "علي اكسبرس" to "aliexpress",
        "مايكروسوفت وورد" to "word", "كانفا" to "canva", "ريبلت" to "replit", "replit" to "replit",
        "اي كود" to "acode", "اكود" to "acode", "acode" to "acode", "ترجمة ياندكس" to "yandex translate",
        "مترجم ياندكس" to "yandex translate", "ياندكس ترجمة" to "yandex translate",
        "مشغل لارك" to "lark player", "لارك بلاير" to "lark player", "lark player" to "lark player",
        "سناب تيوب" to "snaptube", "مشغل ام اكس" to "mx player", "mx player" to "mx player",
        "قارئ pdf" to "pdf reader", "قارئ بي دي اف" to "pdf reader", "بي دي اف" to "pdf reader",
        "wps" to "wps office", "دبليو بي اس" to "wps office", "wps office" to "wps office",
        "فايتبيت" to "fitbit", "fitbit" to "fitbit", "سبورتس تايمر" to "sports timer",
        "اوتو كليكر" to "auto clicker", "النقر التلقائي" to "auto clicker",
        "كيو ار" to "qr scanner", "قارئ الباركود" to "barcode scanner",
        "وان درايف" to "onedrive", "تيليجرام" to "telegram", "انستجرام" to "instagram",
        "com.instagram.barcelona" to "threads", "com.instagram.android" to "instagram",
        "com.google.android.apps.youtube.music" to "youtube music",
        "com.snapchat.android" to "snapchat", "com.pinterest" to "pinterest",
        "com.vkontakte.android" to "vk", "ru.oneme.app" to "one me",
        "ru.ozon.app.android" to "ozon", "ru.wildberries.ru" to "wildberries",
        "com.dywx.larkplayer" to "lark player", "com.flightina.flights" to "flightina",
        "com.snaptube.premium" to "snaptube", "com.sec.android.app.sbrowser" to "samsung internet",
        "com.alibaba.intl.android.apps.poseidon" to "alibaba", "com.wolf.bot" to "wolf",
        "com.vanta.guess" to "vanta", "com.vexor.app" to "vexor",
        "com.openai.chatgpt" to "chatgpt", "com.anthropic.claude" to "claude",
        "ai.qwenlm.chat.android" to "qwen", "com.deepseek.chat" to "deepseek",
        "ru.yandex.yandexmaps" to "yandex maps", "ru.yandex.translate" to "yandex translate",
        "ru.yandex.taxi" to "yandex taxi", "com.github.android" to "github",
        "com.replit.app" to "replit", "com.whatsapp.w4b" to "whatsapp business",
        "com.whatsapp" to "whatsapp", "org.telegram.messenger" to "telegram",
        "com.facebook.katana" to "facebook", "com.facebook.orca" to "messenger",
        "com.twitter.android" to "twitter", "com.zhiliaoapp.musically" to "tiktok",
        "com.spotify.music" to "spotify", "com.netflix.mediaclient" to "netflix",
        "com.canva.editor" to "canva", "com.binance.dev" to "binance",
        "com.bybit.app" to "bybit", "com.termux" to "termux", "app.ladb.connect" to "ladb"
    )

    fun installedApps(context: Context): List<InstalledSahabApp> {
        val launcherApps = context.getSystemService(LauncherApps::class.java)
        if (launcherApps != null) {
            val discovered = mutableListOf<InstalledSahabApp>()
            val currentUser = Process.myUserHandle()
            launcherApps.profiles.forEachIndexed { index, user ->
                val activities = try {
                    launcherApps.getActivityList(null, user)
                } catch (_: Exception) {
                    emptyList()
                }
                val userType = if (Build.VERSION.SDK_INT >= 35) {
                    try { launcherApps.getLauncherUserInfo(user)?.userType } catch (_: Exception) { null }
                } else null
                val profileLabel = ProfileLabelPolicy.label(userType, user == currentUser, index)
                activities.forEach { activity ->
                    val packageName = activity.applicationInfo?.packageName ?: return@forEach
                    val component = activity.componentName
                    // LauncherApps may synthesize a Settings details entry for an app
                    // without a launcher activity. Keep only real app launcher components.
                    if (component.packageName != packageName || packageName == context.packageName) return@forEach
                    val label = try { activity.label?.toString()?.takeIf { it.isNotBlank() } ?: packageName }
                        catch (_: Exception) { packageName }
                    val launch = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).apply {
                        this.component = component
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    discovered.add(InstalledSahabApp(label, packageName, launch, user, profileLabel))
                }
            }
            if (discovered.isNotEmpty()) {
                return discovered.distinctBy { app ->
                    app.packageName + "|" + app.launchIntent.component?.className + "|" +
                        profileIdentity(context, app.userHandle)
                }.sortedWith(compareBy<InstalledSahabApp> { it.label.lowercase() }.thenBy { it.profileLabel })
            }
        }

        // Conservative fallback for devices where LauncherApps is unavailable.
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
            if (activity.packageName == context.packageName) return@mapNotNull null
            val label = try { info.loadLabel(context.packageManager).toString() } catch (_: Exception) { activity.packageName }
            val launch = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).apply {
                component = ComponentName(activity.packageName, activity.name)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            InstalledSahabApp(label, activity.packageName, launch, Process.myUserHandle(), "الشخصي")
        }.distinctBy { it.launchIntent.component }.sortedBy { it.label.lowercase() }
    }

    fun findMatches(
        context: Context,
        spokenName: String,
        honorSavedChoice: Boolean = true
    ): List<InstalledSahabApp> {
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
            val compactQuery = query.replace(" ", "")
            val compactLabel = label.replace(" ", "")
            val compactPackage = packageName.replace(" ", "")
            val queryTokens = query.split(" ").filter { it.isNotBlank() }
            val labelTokens = label.split(" ").filter { it.isNotBlank() }
            val packageTokens = packageName.split(" ").filter { it.isNotBlank() }
            return when {
                label == query || packageName == query -> 120
                aliasEntry != null && label == normalize(aliasEntry.key) -> 118
                compactLabel == compactQuery || compactPackage.endsWith(compactQuery) -> 112
                label.startsWith(query) -> 100
                queryTokens.size > 1 && queryTokens.all { it in labelTokens } -> 96
                queryTokens.size > 1 && queryTokens.all { it in packageTokens } -> 90
                label.contains(query) -> 82
                packageName.endsWith(" $query") -> 78
                packageName.contains(query) -> if (query.length >= 4) 68 else 0
                query.length >= 4 && compactLabel.contains(compactQuery) -> 62
                else -> 0
            }
        }
        val ranked = apps.map { it to score(it) }.filter { it.second > 0 }
        val best = ranked.maxOfOrNull { it.second } ?: return emptyList()
        val bestMatches = ranked.filter { it.second == best }.map { it.first }
        val prefs = context.getSharedPreferences("sahab_app_choices", Context.MODE_PRIVATE)
        val preferred = if (honorSavedChoice) {
            prefs.getString("choice_$wanted", null) ?: prefs.getString("choice_$query", null)
        } else null
        if (preferred != null) {
            val selected = bestMatches.filter { app ->
                val currentKey = componentChoiceKey(context, app)
                val legacyKey = app.packageName + "|" + app.launchIntent.component?.className
                preferred == currentKey || preferred == legacyKey
            }
            if (selected.size == 1) return selected
        }
        return bestMatches
    }

    fun rememberChoice(context: Context, app: InstalledSahabApp) {
        val componentKey = componentChoiceKey(context, app)
        val prefs = context.getSharedPreferences("sahab_app_choices", Context.MODE_PRIVATE).edit()
        val keys = linkedSetOf(normalize(app.label), normalize(app.packageName.substringAfterLast('.')))
        aliases.forEach { (arabic, english) ->
            if (normalize(english) == normalize(app.packageName.substringAfterLast('.'))) keys.add(normalize(arabic))
        }
        keys.filter { it.isNotBlank() }.forEach { key -> prefs.putString("choice_$key", componentKey) }
        prefs.apply()
    }

    private fun componentChoiceKey(context: Context, app: InstalledSahabApp): String =
        app.packageName + "|" + app.launchIntent.component?.className + "|" +
            profileIdentity(context, app.userHandle)

    /**
     * UserHandle.identifier is hidden from the public SDK. Use Android's
     * public, profile-scoped serial API and keep a runtime-safe fallback.
     */
    private fun profileIdentity(context: Context, userHandle: UserHandle?): String {
        val user = userHandle ?: Process.myUserHandle()
        val serial = try {
            context.getSystemService(UserManager::class.java)?.getSerialNumberForUser(user) ?: -1L
        } catch (_: Exception) {
            -1L
        }
        return if (serial >= 0L) "serial:$serial" else "handle:${user.hashCode()}"
    }

    fun find(context: Context, spokenName: String): InstalledSahabApp? =
        findMatches(context, spokenName).singleOrNull()

    fun launch(context: Context, spokenName: String): InstalledSahabApp? =
        find(context, spokenName)?.let { launch(context, it) }

    fun launch(context: Context, app: InstalledSahabApp): InstalledSahabApp? {
        val component = app.launchIntent.component ?: return null
        val currentUser = Process.myUserHandle()
        val user = app.userHandle ?: currentUser

        // Match VEXOR's proven launch path for the personal profile:
        // resolve the package's launcher intent at execution time, then start it
        // from the connected AccessibilityService with FLAG_ACTIVITY_NEW_TASK.
        if (user == currentUser) {
            try {
                if (SahabAccessibilityService.launchApp(app.packageName)) return app
            } catch (_: Exception) {
                // Continue with the already-resolved launcher component below.
            }
            try {
                if (SahabAccessibilityService.launchIntent(app.launchIntent)) return app
            } catch (_: Exception) {
                // Continue with Android's launcher API fallback.
            }
        }

        // LauncherApps remains the supported path for managed/work profiles and
        // a fallback when the AccessibilityService cannot launch the personal app.
        val launcherApps = context.getSystemService(LauncherApps::class.java)
        if (launcherApps != null) {
            try {
                launcherApps.startMainActivity(component, user, null, null)
                return app
            } catch (_: Exception) {
                // Continue with the personal-profile Context fallback below.
            }
        }

        if (user != currentUser) return null
        return try {
            context.startActivity(app.launchIntent)
            app
        } catch (_: Exception) {
            null
        }
    }

    fun normalize(value: String): String = value.lowercase()
        .replace(Regex("[\u064B-\u065F\u0670]"), "")
        .replace("أ", "ا").replace("إ", "ا").replace("آ", "ا")
        .replace("ى", "ي").replace("ـ", "")
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
        .replace(Regex("\\s+"), " ")
}
