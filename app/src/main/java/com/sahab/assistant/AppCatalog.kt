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
import android.provider.Settings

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
        val aliasEntry = AppAliasCatalog.aliases.entries.firstOrNull { normalize(it.key) == wanted }
        val query = aliasEntry?.value ?: wanted

        // SAHAB is intentionally omitted from the general installed-app list to
        // avoid showing itself as an ordinary destination. Resolve it explicitly
        // when the user asks to reopen the assistant.
        if (query == "sahab" || wanted == normalize(context.packageName)) {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
                ?: return emptyList()
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val label = try {
                context.applicationInfo.loadLabel(context.packageManager).toString()
            } catch (_: Exception) {
                "سحاب"
            }
            return listOf(
                InstalledSahabApp(
                    label = label,
                    packageName = context.packageName,
                    launchIntent = launchIntent,
                    userHandle = Process.myUserHandle(),
                    profileLabel = "الشخصي"
                )
            )
        }

        // Open Android's public Settings entry point directly. This avoids
        // depending on whether the OEM exposes the Settings app as a launcher
        // activity in LauncherApps.
        if (query == "settings") {
            val settingsIntent = Intent(Settings.ACTION_SETTINGS)
            val component = settingsIntent.resolveActivity(context.packageManager)
            if (component != null) {
                val launchIntent = Intent(Settings.ACTION_SETTINGS).apply {
                    this.component = component
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                return listOf(
                    InstalledSahabApp(
                        label = "إعدادات Android",
                        packageName = component.packageName,
                        launchIntent = launchIntent,
                        userHandle = Process.myUserHandle(),
                        profileLabel = "الشخصي"
                    )
                )
            }
        }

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
        AppAliasCatalog.aliases.forEach { (arabic, english) ->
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
