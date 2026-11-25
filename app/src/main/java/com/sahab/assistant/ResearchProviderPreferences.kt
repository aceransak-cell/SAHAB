package com.sahab.assistant

import android.content.Context

internal enum class ResearchProvider {
    GEMINI,
    DEEPSEEK
}

/** User-selected web research provider. Article reading remains on the verified Gemini path for now. */
internal object ResearchProviderPreferences {
    private const val PREFS = "sahab_research_provider"
    private const val PROVIDER_KEY = "web_search_provider"

    fun current(context: Context): ResearchProvider {
        val value = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(PROVIDER_KEY, ResearchProvider.GEMINI.name)
        return runCatching { ResearchProvider.valueOf(value.orEmpty()) }
            .getOrDefault(ResearchProvider.GEMINI)
    }

    fun set(context: Context, provider: ResearchProvider) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(PROVIDER_KEY, provider.name)
            .apply()
    }
}
