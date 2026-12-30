package com.sahab.assistant

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Rewrites the final provenance manifest after approved image acquisition and before video export. */
internal object ContentProductionManifestWriter {
    fun write(
        project: ContentStoryboardBuilder.Project,
        narration: SystemVoiceNarrationEngine.GeneratedPackage
    ): File {
        require(project.scenes.isNotEmpty() && project.scenes.size <= 12)
        require(narration.audioFiles.size == project.scenes.size)
        require(narration.sceneDurationsMillis.keys == project.scenes.map { it.number }.toSet())
        val manifest = JSONObject()
            .put("schema", "sahab.content-production-manifest.v2")
            .put("projectId", project.id)
            .put("title", project.title)
            .put("languageTag", project.languageTag)
            .put("totalDurationMillis", narration.totalDurationMillis)
            .put("captionsFile", narration.captionsFile.name)
            .put("scenes", JSONArray().apply {
                project.scenes.forEachIndexed { index, scene ->
                    put(JSONObject()
                        .put("number", scene.number)
                        .put("narration", scene.narration)
                        .put("audioFile", narration.audioFiles[index].name)
                        .put("durationMillis", narration.sceneDurationsMillis.getValue(scene.number))
                        .put("sources", JSONArray().apply {
                            scene.sourceUrls.forEachIndexed { sourceIndex, url ->
                                put(JSONObject()
                                    .put("id", scene.sourceIds.getOrNull(sourceIndex) ?: JSONObject.NULL)
                                    .put("url", url))
                            }
                        })
                        .put("assets", JSONArray().apply {
                            scene.assets.filter(ContentAssetRegistry::validate).forEach { asset ->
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
                                    .put("localFileName", asset.localFileName ?: JSONObject.NULL))
                            }
                        }))
                }
            })
        val file = narration.manifestFile.canonicalFile
        require(file.parentFile == narration.directory.canonicalFile)
        file.writeText(manifest.toString(2), Charsets.UTF_8)
        return file
    }
}
