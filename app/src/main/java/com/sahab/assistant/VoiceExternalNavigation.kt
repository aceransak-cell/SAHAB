package com.sahab.assistant

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Resolves web links and music searches to installed Android applications.
 * Launch success means only that an intent was accepted, never that media played.
 */
internal class VoiceExternalNavigation(
    private val context: Context
) {

    fun openWebUrl(url: String): Boolean {
        return try {
            val uri = Uri.parse(url)
            val catalogPackages = AppNavigationCatalog.packagesFor(uri)
            if (catalogPackages.isNotEmpty()) {
                val installedPackages = AppCatalog.installedApps(context)
                    .asSequence()
                    .map { it.packageName }
                    .filter { it in catalogPackages }
                    .distinct()
                    .toList()
                if (installedPackages.size == 1) {
                    val appIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                        setPackage(installedPackages.single())
                        addCategory(Intent.CATEGORY_BROWSABLE)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    try {
                        context.startActivity(appIntent)
                        return true
                    } catch (_: Exception) {
                        // Package metadata is a hint; Android still gets the final resolution attempt.
                    }
                }
            }

            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            SahabAccessibilityService.launchIntent(intent)
        } catch (_: Exception) {
            false
        }
    }

    fun launchMusicSearch(command: SahabCommand.PlayMusic): Boolean {
        val encoded = Uri.encode(command.query)
        val youtubeUri = Uri.parse("https://music.youtube.com/search?q=$encoded")
        val youtubeVideoSearchUri = Uri.parse("https://www.youtube.com/results?search_query=$encoded")
        val spotifyUri = Uri.parse("spotify:search:$encoded")
        val candidates = when (command.provider) {
            SahabCommand.MusicProvider.SPOTIFY -> listOf("com.spotify.music" to spotifyUri)
            SahabCommand.MusicProvider.YOUTUBE -> listOf("com.google.android.youtube" to youtubeVideoSearchUri)
            SahabCommand.MusicProvider.YOUTUBE_MUSIC ->
                listOf("com.google.android.apps.youtube.music" to youtubeUri)
            SahabCommand.MusicProvider.AUTO -> listOf(
                "com.google.android.apps.youtube.music" to youtubeUri,
                "com.spotify.music" to spotifyUri
            )
        }

        for ((packageName, uri) in candidates) {
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage(packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(intent)
                SahabDiagnostics.record(context, "MUSIC_SEARCH_LAUNCHED", true)
                return true
            } catch (_: Exception) {
                // Try the next provider; do not claim playback started.
            }
        }
        SahabDiagnostics.record(context, "MUSIC_SEARCH_LAUNCHED", false)
        return false
    }
}
