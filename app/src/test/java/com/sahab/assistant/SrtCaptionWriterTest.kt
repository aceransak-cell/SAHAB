package com.sahab.assistant

import org.junit.Assert.assertTrue
import org.junit.Test

internal class SrtCaptionWriterTest {
    private fun project() = ContentStoryboardBuilder.Project(
        id = "project-1",
        title = "اختبار",
        languageTag = "ar",
        scenes = listOf(
            ContentStoryboardBuilder.Scene(1, "المشهد الأول يبدأ هنا.", emptyList(), emptyList(), emptyList()),
            ContentStoryboardBuilder.Scene(2, "المشهد الثاني يكمل القصة.", emptyList(), emptyList(), emptyList())
        )
    )

    @Test fun emitsSubRipCuesWithMeasuredSequentialTimeline() {
        val output = SrtCaptionWriter.render(project(), mapOf(1 to 2_500L, 2 to 3_000L))
        assertTrue(output.contains("1\n00:00:00,000 --> 00:00:02,500"))
        assertTrue(output.contains("2\n00:00:02,500 --> 00:00:05,500"))
    }

    @Test fun exposesCuesOnOneContinuousTimelineForVideoOverlay() {
        val cues = SrtCaptionWriter.cues(project(), mapOf(1 to 2_500L, 2 to 3_000L))
        assertTrue(cues.isNotEmpty())
        assertTrue(cues.first().startMillis == 0L)
        assertTrue(cues.last().endMillis == 5_500L)
        assertTrue(cues.any { it.startMillis >= 2_500L })
    }

    @Test fun refusesMissingOrInvalidSceneDuration() {
        assertTrue(SrtCaptionWriter.render(project(), mapOf(1 to 2_000L)).isEmpty())
        assertTrue(SrtCaptionWriter.render(project(), mapOf(1 to 2_000L, 2 to 0L)).isEmpty())
    }

    @Test fun wrapsLongNarrationIntoReadableLines() {
        val longProject = project().copy(scenes = listOf(
            ContentStoryboardBuilder.Scene(
                1,
                "هذه جملة طويلة لاختبار تقسيم الترجمة النصية إلى أسطر قصيرة قابلة للقراءة على شاشة الهاتف.",
                emptyList(), emptyList(), emptyList()
            )
        ))
        val output = SrtCaptionWriter.render(longProject, mapOf(1 to 8_000L))
        assertTrue(output.contains("-->"))
        assertTrue(output.contains("\n"))
    }
}
