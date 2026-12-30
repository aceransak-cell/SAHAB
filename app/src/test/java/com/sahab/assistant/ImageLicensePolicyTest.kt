package com.sahab.assistant

import org.json.JSONObject
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test

class ImageLicensePolicyTest {
    @Test fun ccByRequiresCreatorAndLicenseUrl() {
        val valid = ImageLicensePolicy.assess(
            ImageLicensePolicy.ImageAttribution("https://images.example/a.jpg", "Creator",
                "CC BY 4.0", "https://creativecommons.org/licenses/by/4.0/")
        )
        assertEquals(ImageLicensePolicy.Decision.ALLOW_WITH_ATTRIBUTION, valid.decision)
        assertTrue(valid.requiresAttribution)
    }

    @Test fun commonsLicenseSpellingIsNormalized() {
        assertEquals("cc-by-sa-4.0", ImageLicensePolicy.normalizeLicense("CC BY-SA 4.0"))
        val valid = ImageLicensePolicy.assess(
            ImageLicensePolicy.ImageAttribution("https://commons.wikimedia.org/wiki/File:Example.jpg",
                "Artist", "CC BY-SA 4.0", "https://creativecommons.org/licenses/by-sa/4.0/")
        )
        assertEquals(ImageLicensePolicy.Decision.ALLOW_WITH_ATTRIBUTION, valid.decision)
    }

    @Test fun nonCommercialAndNoDerivativesAreRejected() {
        listOf("CC BY-NC 4.0", "CC BY-ND 4.0").forEach { license ->
            val result = ImageLicensePolicy.assess(
                ImageLicensePolicy.ImageAttribution("https://images.example/a.jpg", "Creator", license,
                    "https://creativecommons.org/"))
            assertEquals(ImageLicensePolicy.Decision.REJECT, result.decision)
        }
    }

    @Test fun unknownLicenseRequiresReview() {
        val result = ImageLicensePolicy.assess(
            ImageLicensePolicy.ImageAttribution("https://images.example/a.jpg", "Creator", "UNKNOWN", null))
        assertEquals(ImageLicensePolicy.Decision.REVIEW_REQUIRED, result.decision)
    }

    @Test fun nonHttpsSourceIsRejected() {
        val result = ImageLicensePolicy.assess(
            ImageLicensePolicy.ImageAttribution("http://images.example/a.jpg", "Creator", "CC0", null))
        assertEquals(ImageLicensePolicy.Decision.REJECT, result.decision)
    }

    @Test fun commonsParserKeepsOnlyLicensedHttpsImages() {
        val metadata = JSONObject().put("LicenseShortName", JSONObject().put("value", "CC BY 4.0"))
            .put("LicenseUrl", JSONObject().put("value", "https://creativecommons.org/licenses/by/4.0/"))
            .put("Artist", JSONObject().put("value", "Example Artist"))
        val imageInfo = JSONObject().put("thumburl", "https://upload.wikimedia.org/example.jpg")
            .put("descriptionurl", "https://commons.wikimedia.org/wiki/File:Example.jpg")
            .put("extmetadata", metadata)
        val page = JSONObject().put("title", "File:Example.jpg").put("imageinfo", JSONArray().put(imageInfo))
        val root = JSONObject().put("query", JSONObject().put("pages", JSONObject().put("123", page)))
        val result = CommonsImageSearchAgent.parse("example", root.toString().toByteArray())
        assertEquals(1, result.images.size)
        assertEquals("Example Artist", result.images.single().creator)
        assertTrue(result.images.single().assessment.requiresAttribution)
    }
}
