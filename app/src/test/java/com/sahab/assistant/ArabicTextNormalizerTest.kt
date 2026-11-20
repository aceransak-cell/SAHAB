package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Test

class ArabicTextNormalizerTest {
    @Test
    fun normalizesArabicOrthographicVariantsForMatching() {
        assertEquals(
            "افتح يوتيوب",
            ArabicTextNormalizer.forMatching("إفتح يُوتُيوب")
        )
    }

    @Test
    fun normalizesArabicAndPersianDigits() {
        assertEquals("ارفع 25", ArabicTextNormalizer.forMatching("ارفع ٢۵"))
    }

    @Test
    fun doesNotRewriteOriginalPayload() {
        val original = "السَّلَامُ، كيف حالك؟"
        assertEquals(original, ArabicTextNormalizer.preservePayload(original))
    }

    @Test
    fun doesNotCollapseArabicTaMarbutaIntoHa() {
        assertEquals("مدرسة", ArabicTextNormalizer.forMatching("مَدْرَسَة"))
    }

    @Test
    fun preservesDomainAndUrlSeparatorsForWebsiteMatching() {
        assertEquals(
            "افتح https://example.com/path",
            ArabicTextNormalizer.forMatching("افتح https://example.com/path")
        )
        assertEquals("افتح example.com", ArabicTextNormalizer.forMatching("افتح example.com"))
        assertEquals("افتح example.com", ArabicTextNormalizer.forMatching("افتح example.com."))
    }
}
