package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

internal class ContentStoryboardBuilderTest {
    private fun draft(
        scenes: List<SourceGroundedScriptAgent.Scene> = listOf(
            SourceGroundedScriptAgent.Scene(
                1, "مقدمة عن الموضوع.", listOf("source-1"), listOf("https://example.org/a")
            ),
            SourceGroundedScriptAgent.Scene(
                2, "تفاصيل إضافية.", listOf("source-2"), listOf("https://example.org/b")
            )
        )
    ) = SourceGroundedScriptAgent.Draft("موضوع تجريبي", "ar", scenes, emptyList())

    @Test fun buildsOrderedScenesWithoutUnreviewedAssets() {
        val project = ContentStoryboardBuilder.build(draft(), emptyList())
        assertNotNull(project)
        assertEquals(listOf(1, 2), requireNotNull(project).scenes.map { it.number })
        assertEquals(emptyList<ContentAssetRegistry.AssetRecord>(), project.scenes.first().assets)
    }

    @Test fun rejectsNonSequentialSceneNumbers() {
        val invalid = draft(listOf(
            SourceGroundedScriptAgent.Scene(2, "نص", listOf("source"), listOf("https://example.org/a"))
        ))
        assertNull(ContentStoryboardBuilder.build(invalid, emptyList()))
    }

    @Test fun rejectsNonHttpsSourceUrls() {
        val invalid = draft(listOf(
            SourceGroundedScriptAgent.Scene(1, "نص", listOf("source"), listOf("http://example.org/a"))
        ))
        assertNull(ContentStoryboardBuilder.build(invalid, emptyList()))
    }
}
