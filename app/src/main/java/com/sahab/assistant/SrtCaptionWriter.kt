package com.sahab.assistant

import java.util.Locale

/** Generates SRT cues from measured WAV durations and exposes the same cues for burned-in video captions. */
internal object SrtCaptionWriter {
    data class Cue(val startMillis: Long, val endMillis: Long, val text: String)

    fun cues(project: ContentStoryboardBuilder.Project, durationByScene: Map<Int, Long>): List<Cue> {
        if (project.scenes.isEmpty() || project.scenes.any { (durationByScene[it.number] ?: 0L) <= 0L }) return emptyList()
        val output = mutableListOf<Cue>()
        var timeline = 0L
        project.scenes.forEach { scene ->
            val duration = durationByScene.getValue(scene.number)
            val chunks = captionChunks(scene.narration)
            if (chunks.isEmpty()) return emptyList()
            val totalWeight = chunks.sumOf { it.length.coerceAtLeast(1) }.toLong()
            var localStart = 0L
            chunks.forEachIndexed { index, chunk ->
                val allocated = if (index == chunks.lastIndex) duration - localStart
                    else (duration * chunk.length.coerceAtLeast(1) / totalWeight).coerceAtLeast(1L)
                val localEnd = (localStart + allocated).coerceAtMost(duration)
                if (localEnd <= localStart) return emptyList()
                output += Cue(timeline + localStart, timeline + localEnd, chunk)
                localStart = localEnd
            }
            timeline += duration
        }
        return output
    }

    fun render(project: ContentStoryboardBuilder.Project, durationByScene: Map<Int, Long>): String {
        val cues = cues(project, durationByScene)
        if (cues.isEmpty()) return ""
        return cues.mapIndexed { index, cue ->
            (index + 1).toString() + "\n" +
                timestamp(cue.startMillis) + " --> " + timestamp(cue.endMillis) + "\n" +
                cue.text + "\n"
        }.joinToString("\n")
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
