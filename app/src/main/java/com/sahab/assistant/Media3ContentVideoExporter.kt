package com.sahab.assistant

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Effects
import androidx.media3.transformer.Transformer
import java.io.File

/** Sequential still-image + measured narration composition with burned-in Arabic captions and an SRT sidecar. */
@OptIn(UnstableApi::class)
internal class Media3ContentVideoExporter(context: Context) {
    data class ExportedVideo(
        val videoFile: File,
        val captionsFile: File,
        val manifestFile: File,
        val durationMillis: Long,
        val fileSizeBytes: Long
    )

    private data class PreparedExport(val composition: Composition, val output: File)

    private val appContext = context.applicationContext
    private var transformer: Transformer? = null
    private var activeOutput: File? = null
    private var exporting = false

    fun export(
        project: ContentStoryboardBuilder.Project,
        narration: SystemVoiceNarrationEngine.GeneratedPackage,
        callback: (Result<ExportedVideo>) -> Unit
    ) {
        if (exporting) {
            callback(Result.failure(IllegalStateException("A video export is already running")))
            return
        }
        val prepared = runCatching { prepare(project, narration) }.getOrElse {
            callback(Result.failure(it))
            return
        }

        exporting = true
        activeOutput = prepared.output
        try {
            transformer = Transformer.Builder(appContext)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        exporting = false
                        transformer = null
                        activeOutput = null
                        val output = prepared.output
                        val valid = output.isFile && output.length() in 1_024L..512_000_000L &&
                            narration.captionsFile.isFile && narration.manifestFile.isFile
                        if (!valid) {
                            output.delete()
                            callback(Result.failure(IllegalStateException(
                                "Media3 completed without a valid MP4 output or the export exceeded the 512 MB limit"
                            )))
                        } else {
                            callback(Result.success(ExportedVideo(
                                output, narration.captionsFile, narration.manifestFile,
                                narration.totalDurationMillis, output.length()
                            )))
                        }
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: androidx.media3.transformer.ExportException
                    ) {
                        exporting = false
                        transformer = null
                        activeOutput = null
                        prepared.output.delete()
                        callback(Result.failure(exportException))
                    }
                })
                .build()
            transformer?.start(prepared.composition, prepared.output.absolutePath)
        } catch (error: Exception) {
            exporting = false
            transformer = null
            activeOutput = null
            prepared.output.delete()
            callback(Result.failure(error))
        }
    }

    private fun prepare(
        project: ContentStoryboardBuilder.Project,
        narration: SystemVoiceNarrationEngine.GeneratedPackage
    ): PreparedExport {
        require(project.scenes.isNotEmpty() && project.scenes.size <= 12)
        require(narration.audioFiles.size == project.scenes.size)
        require(narration.sceneDurationsMillis.keys == project.scenes.map { it.number }.toSet())
        require(narration.totalDurationMillis in 1L..900_000L)
        require(narration.sceneDurationsMillis.values.sum() == narration.totalDurationMillis)
        require(narration.captionsFile.isFile && narration.manifestFile.isFile)
        require(narration.audioFiles.all { it.isFile && it.length() in 44L..30_000_000L })

        val globalCues = SrtCaptionWriter.cues(project, narration.sceneDurationsMillis)
        require(globalCues.isNotEmpty()) { "No valid caption cues are available" }
        var sceneStartMillis = 0L
        val imageItems = project.scenes.map { scene ->
            val selected = scene.assets.filter { it.localFileName != null }
                .maxByOrNull { it.capturedAtMillis }
                ?: error("No user-approved local image is assigned to scene ${scene.number}")
            val imageFile = LocalContentAssetStore.localFile(appContext, selected)
                ?: error("Local image for scene ${scene.number} is missing or invalid")
            val duration = narration.sceneDurationsMillis[scene.number]
                ?: error("Measured audio duration is missing for scene ${scene.number}")
            require(duration in 1L..600_000L)
            val sceneEndMillis = sceneStartMillis + duration
            val sceneCues = globalCues.filter {
                it.startMillis >= sceneStartMillis && it.startMillis < sceneEndMillis
            }.map { it.copy(
                startMillis = it.startMillis - sceneStartMillis,
                endMillis = (it.endMillis - sceneStartMillis).coerceAtMost(duration)
            ) }
            sceneStartMillis = sceneEndMillis
            val image = MediaItem.Builder()
                .setUri(Uri.fromFile(imageFile))
                .setImageDurationMs(duration)
                .build()
            val captionOverlay = TimedCaptionCanvasOverlay(sceneCues)
            val effects = Effects(
                emptyList(),
                listOf(
                    Presentation.createForWidthAndHeight(1280, 720, Presentation.LAYOUT_SCALE_TO_FIT),
                    OverlayEffect(listOf(captionOverlay))
                )
            )
            EditedMediaItem.Builder(image).setFrameRate(30).setEffects(effects).build()
        }
        ContentProductionManifestWriter.write(
            project, narration.directory, narration.audioFiles,
            narration.sceneDurationsMillis, narration.captionsFile, narration.manifestFile
        )

        val audioItems = narration.audioFiles.map { file ->
            EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(file))).build()
        }
        val videoSequence = EditedMediaItemSequence.withVideoFrom(imageItems)
        val audioSequence = EditedMediaItemSequence.withAudioFrom(audioItems)
        val composition = Composition.Builder(videoSequence, audioSequence).build()

        val output = File(narration.directory, "final-video.mp4").canonicalFile
        require(output.parentFile == narration.directory.canonicalFile)
        if (output.exists()) require(output.delete()) { "Cannot replace previous MP4 output" }
        return PreparedExport(composition, output)
    }

    fun cancel() {
        if (!exporting) return
        transformer?.cancel()
        transformer = null
        activeOutput?.delete()
        activeOutput = null
        exporting = false
    }
}
