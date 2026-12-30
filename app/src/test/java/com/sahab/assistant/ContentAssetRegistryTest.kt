package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

internal class ContentAssetRegistryTest {
    private fun image(
        license: String = "CC BY 4.0",
        creator: String? = "Example Creator",
        licenseUrl: String? = "https://creativecommons.org/licenses/by/4.0/"
    ) = CommonsImageSearchAgent.LicensedImage(
        title = "Example image",
        imageUrl = "https://upload.wikimedia.org/example.jpg",
        sourcePageUrl = "https://commons.wikimedia.org/wiki/File:Example.jpg",
        creator = creator,
        licenseId = license,
        licenseUrl = licenseUrl,
        assessment = ImageLicensePolicy.assess(
            ImageLicensePolicy.ImageAttribution(
                "https://commons.wikimedia.org/wiki/File:Example.jpg", creator, license, licenseUrl
            )
        )
    )

    @Test fun acceptedImageRetainsProvenanceAndSceneLink() {
        val record = ContentAssetRegistry.fromLicensedImage(image(), sceneNumber = 3, nowMillis = 1234)
        assertNotNull(record)
        requireNotNull(record)
        assertEquals(3, record.sceneNumber)
        assertEquals("https://commons.wikimedia.org/wiki/File:Example.jpg", record.sourcePageUrl)
        assertEquals("CC BY 4.0", record.licenseId)
        assertTrue(record.attributionRequired)
        assertTrue(record.attributionText.contains("Example Creator"))
        assertTrue(ContentAssetRegistry.validate(record))
    }

    @Test fun publicDomainDoesNotRequireCreatorAttribution() {
        val record = ContentAssetRegistry.fromLicensedImage(
            image(license = "CC0", creator = null, licenseUrl = null), sceneNumber = 1
        )
        assertNotNull(record)
        assertFalse(requireNotNull(record).attributionRequired)
    }

    @Test fun rejectedLicenseAndInvalidSceneAreNotRegistered() {
        assertNull(ContentAssetRegistry.fromLicensedImage(
            image(license = "CC BY-NC 4.0"), sceneNumber = 1
        ))
        assertNull(ContentAssetRegistry.fromLicensedImage(image(), sceneNumber = 0))
    }

    @Test fun invalidSourceUrlFailsClosed() {
        val invalid = image().copy(sourcePageUrl = "http://commons.wikimedia.org/wiki/File:Example.jpg")
        assertNull(ContentAssetRegistry.fromLicensedImage(invalid, sceneNumber = 1))
    }

    @Test fun attributionReportIsGroupedByScene() {
        val first = requireNotNull(ContentAssetRegistry.fromLicensedImage(image(), 2))
        val second = requireNotNull(ContentAssetRegistry.fromLicensedImage(
            image(license = "CC0", creator = null, licenseUrl = null), 1
        ))
        val rendered = ContentAssetRegistry.renderAttribution(listOf(first, second))
        assertTrue(rendered.indexOf("المشهد 1") < rendered.indexOf("المشهد 2"))
    }
}
