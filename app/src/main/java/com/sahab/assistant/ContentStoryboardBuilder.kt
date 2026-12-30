package com.sahab.assistant

import java.net.URI
import java.security.MessageDigest
import java.util.Locale

/** Deterministic storyboard projection joining source-grounded script scenes to reviewed asset metadata. */
internal object ContentStoryboardBuilder {
    data class Scene(
        val number: Int,
        val narration: String,
        val sourceIds: List<String>,
        val sourceUrls: List<String>,
        val assets: List<ContentAssetRegistry.AssetRecord>
    )

    data class Project(
        val id: String,
        val title: String,
        val languageTag: String,
        val scenes: List<Scene>
    )

    fun build(
        draft: SourceGroundedScriptAgent.Draft,
        assets: List<ContentAssetRegistry.AssetRecord>
    ): Project? {
        if (draft.title.isBlank() || draft.scenes.isEmpty() || draft.scenes.size > 12) return null
        val validAssets = assets.filter(ContentAssetRegistry::validate)
        val scenes = draft.scenes.mapIndexed { index, scene ->
            if (scene.number != index + 1 || scene.narration.isBlank() ||
                scene.narration.length > 4_000 || scene.sourceIds.isEmpty() ||
                scene.sourceIds.size != scene.sourceUrls.size ||
                scene.sourceUrls.any { !isHttps(it) }) return null
            Scene(
                number = scene.number,
                narration = scene.narration.trim(),
                sourceIds = scene.sourceIds,
                sourceUrls = scene.sourceUrls,
                assets = validAssets.filter { it.sceneNumber == scene.number }
            )
        }
        val identity = buildString {
            append(draft.title.trim()).append('\n').append(draft.languageTag)
            scenes.forEach { scene ->
                append('\n').append(scene.number).append('\n').append(scene.narration)
                scene.sourceIds.forEachIndexed { index, sourceId ->
                    append(sourceId).append(scene.sourceUrls[index])
                }
                scene.assets.forEach { append(it.id) }
            }
        }
        val id = MessageDigest.getInstance("SHA-256")
            .digest(identity.toByteArray(Charsets.UTF_8)).take(12)
            .joinToString("") { "%02x".format(Locale.ROOT, it) }
        return Project(id, draft.title.trim().take(240), draft.languageTag.take(20), scenes)
    }

    fun attachAssets(
        project: Project,
        assets: List<ContentAssetRegistry.AssetRecord>
    ): Project {
        val validAssets = assets.filter(ContentAssetRegistry::validate)
        return project.copy(scenes = project.scenes.map { scene ->
            scene.copy(assets = validAssets.filter { it.sceneNumber == scene.number })
        })
    }

    private fun isHttps(value: String): Boolean = runCatching {
        val uri = URI(value)
        uri.scheme.equals("https", true) && !uri.host.isNullOrBlank() && uri.userInfo == null
    }.getOrDefault(false)
}
