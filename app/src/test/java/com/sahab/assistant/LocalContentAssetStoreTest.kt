package com.sahab.assistant

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

internal class LocalContentAssetStoreTest {
    @Test fun permitsOnlyHttpsWikimediaUploadHost() {
        assertTrue(LocalContentAssetStore.isAllowedMediaUrl(
            "https://upload.wikimedia.org/wikipedia/commons/a/a1/image.jpg"
        ))
        assertTrue(LocalContentAssetStore.isAllowedMediaUrl(
            "https://UPLOAD.WIKIMEDIA.ORG:443/wikipedia/commons/image.png"
        ))
        assertFalse(LocalContentAssetStore.isAllowedMediaUrl(
            "http://upload.wikimedia.org/wikipedia/commons/image.jpg"
        ))
        assertFalse(LocalContentAssetStore.isAllowedMediaUrl(
            "https://upload.wikimedia.org.attacker.example/image.jpg"
        ))
        assertFalse(LocalContentAssetStore.isAllowedMediaUrl(
            "https://attacker.example@upload.wikimedia.org/image.jpg"
        ))
        assertFalse(LocalContentAssetStore.isAllowedMediaUrl(
            "https://upload.wikimedia.org:8443/image.jpg"
        ))
    }

    @Test fun sceneMappingRequiresUniqueBoundedSceneNumbers() {
        assertTrue(LocalContentAssetStore.validSceneMapping(listOf(1, 2, 3)))
        assertFalse(LocalContentAssetStore.validSceneMapping(emptyList()))
        assertFalse(LocalContentAssetStore.validSceneMapping(listOf(1, 1)))
        assertFalse(LocalContentAssetStore.validSceneMapping(listOf(0)))
        assertFalse(LocalContentAssetStore.validSceneMapping(listOf(121)))
        assertFalse(LocalContentAssetStore.validSceneMapping((1..13).toList()))
    }
}
