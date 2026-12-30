package com.sahab.assistant

import java.util.Locale

/** Produces SubRip captions aligned to measured per-scene WAV durations. */
internal object SrtCaptionWriter {
    fun render(
        project: ContentStoryboardBuilder.Project,
        durationByScene: Map<Int, Long>
    ): String {
        if (project.scenes.isEmpty() || project.scenes.any { (durationByScene[it.number] ?: 0L) <= 0L }) return ""
        val output = StringBuilder()
        var cueNumber = 1
        var timeline = 0L
        project.scenes.forEach { scene ->
            val duration = durationByScene.getValue(scene.number)
            val chunks = captionChunks(scene.narration)
            if (chunks.isEmpty()) return ""
            val totalWeight = chunks.sumOf { it.length.coerceAtLeast(1) }.toLong()
            var localStart = 0L
            chunks.forEachIndexed { index, chunk ->
                val allocated = if (index == chunks.lastIndex) duration - localStart
                    else (duration * chunk.length.coerceAtLeast(1) / totalWeight).coerceAtLeast(1L)
                val localEnd = (localStart + allocated).coerceAtMost(duration)
                if (localEnd <= localStart) return ""
                output.append(cueNumber++).append('\n')
                output.append(timestamp(timeline + localStart)).append(" --> ")
                    .append(timestamp(timeline + localEnd)).append('\n')
                output.append(chunk).append("\n\n")
                localStart = localEnd
            }
            timeline += duration
        }
        return output.toString()
    }

    private fun captionChunks(value: String): List<String> {
        val words = value.trim().replace(Regex("\\s+"), " ").split(' ').filter(String::isNotBlank)
        if (words.isEmpty()) return emptyList()
        val lines = mutableListOf<String>()
        var line = StringBuilder()
        words.forEach { word ->
            if (line.isNotEmpty() && line.length + 1 + word.length > 42) {
                lines += line.toString()
                line = StringBuilder()
            }
            if (line.isNotEmpty()) line.append(' ')
            line.append(word)
        }
        if (line.isNotEmpty()) lines += line.toString()
        return lines.chunked(2).map { it.joinToString("\n") }
    }

    private fun timestamp(milliseconds: Long): String {
        val safe = milliseconds.coerceAtLeast(0L)
        val hours = safe / 3_600_000L
        val minutes = (safe % 3_600_000L) / 60_000L
        val seconds = (safe % 60_000L) / 1_000L
        val millis = safe % 1_000L
        return String.format(Locale.ROOT, "%02d:%02d:%02d,%03d", hours, minutes, seconds, millis)
    }
}
