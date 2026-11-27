package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSearchRankingPolicyTest {
    @Test
    fun exactLabelOutranksFuzzyTypo() {
        val exact = AppSearchRankingPolicy.score("WhatsApp", "com.whatsapp", "whatsapp")
        val fuzzy = AppSearchRankingPolicy.score("WhatsApp", "com.whatsapp", "whatsapx")
        assertEquals(120, exact)
        assertTrue(fuzzy in 70..77)
        assertTrue(exact > fuzzy)
    }

    @Test
    fun fuzzyMatchCanRecoverSmallSpeechTranscriptionTypo() {
        val score = AppSearchRankingPolicy.score("Telegram", "org.telegram.messenger", "telegrm")
        assertTrue(score >= 70)
    }

    @Test
    fun fuzzyMatchDoesNotAcceptShortOrMultiWordQueries() {
        assertEquals(0, AppSearchRankingPolicy.score("Maps", "com.google.android.apps.maps", "mps"))
        assertEquals(0, AppSearchRankingPolicy.score("WhatsApp", "com.whatsapp", "what sap"))
    }

    @Test
    fun orderedSubsequenceIsLowConfidenceFallback() {
        val subsequence = AppSearchRankingPolicy.score("YouTube", "com.google.android.youtube", "yotbe")
        val typo = AppSearchRankingPolicy.score("YouTube", "com.google.android.youtube", "youtubx")
        assertTrue(subsequence in 54..61)
        assertTrue(typo in 70..77)
        assertTrue(typo > subsequence)
    }

    @Test
    fun unrelatedNamesDoNotFuzzyMatch() {
        assertEquals(0, AppSearchRankingPolicy.score("Instagram", "com.instagram.android", "calculator"))
    }

    @Test
    fun deterministicSubstringStillOutranksFuzzyMatching() {
        val contains = AppSearchRankingPolicy.score("YouTube Music", "com.google.android.apps.youtube.music", "youtube")
        assertEquals(100, contains)
    }
}
