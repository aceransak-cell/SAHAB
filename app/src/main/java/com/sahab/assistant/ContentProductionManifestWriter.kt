package com.sahab.assistant

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Rewrites the final provenance manifest after approved image acquisition and before video export. */
internal object ContentProductionManifestWriter {
    fun write(
        project: ContentStoryboardBuilder.Project,
        directory: File,
        audioFiles: List<File>,
        durationByScene: Map<Int, Long>,
        captionsFile: File,
        manifestFile: File
    ): File {
        require(project.scenes.isNotEmpty() && project.scenes.size <= 12)
        require(audioFiles.size == project.scenes.size)
        require(durationByScene.keys == project.scenes.map { it.number }.toSet())
        val manifest = JSONObject()
            .put("schema", "sahab.content-production-manifest.v2")
            .put("projectId", project.id)
            .put("title", project.title)
            .put("languageTag", project.languageTag)
            .put("totalDurationMillis", durationByScene.values.sum())
            .put("captionsFile", captionsFile.name)
            .put("scenes", JSONArray().apply {
                project.scenes.forEachIndexed { index, scene ->
                    put(JSONObject()
                        .put("number", scene.number)
                        .put("narration", scene.narration)
                        .put("audioFile", audioFiles[index].name)
                        .put("durationMillis", durationByScene.getValue(scene.number))
                        .put("sources", JSONArray().apply {
                            scene.sourceUrls.forEachIndexed { sourceIndex, url ->
                                put(JSONObject()
                                    .put("id", scene.sourceIds.getOrNull(sourceIndex) ?: JSONObject.NULL)
                                    .put("url", url))
                            }
                        })
                        .put("assets", JSONArray().apply {
                            scene.assets.filter { it.localFileName != null && ContentAssetRegistry.validate(it) }
                                .maxByOrNull { it.capturedAtMillis }?.let { asset ->
                                    put(JSONObject()
                                        .put("id", asset.id)
                                        .put("title", asset.title)
                                        .put("assetUrl", asset.assetUrl)
                                        .put("sourcePageUrl", asset.sourcePageUrl)
                                        .put("creator", asset.creator ?: JSONObject.NULL)
                                        .put("licenseId", asset.licenseId)
                                        .put("licenseUrl", asset.licenseUrl ?: JSONObject.NULL)
                                        .put("attributionRequired", asset.attributionRequired)
                                        .put("attributionText", asset.attributionText)
                                        .put("localFileName", asset.localFileName)
                                        .put("usedInVideo", true))
                                }
                        }))
                }
            })
        val file = manifestFile.canonicalFile
        require(file.parentFile == directory.canonicalFile)
        file.writeText(manifest.toString(2), Charsets.UTF_8)
        return file
    }
}
