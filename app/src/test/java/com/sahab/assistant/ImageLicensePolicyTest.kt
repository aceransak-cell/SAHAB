package com.sahab.assistant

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
}
