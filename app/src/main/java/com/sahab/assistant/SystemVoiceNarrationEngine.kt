package com.sahab.assistant

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.io.File
import java.io.RandomAccessFile
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

/** Creates per-scene WAV narration and duration-aligned SRT using Android's local system TTS only. */
internal class SystemVoiceNarrationEngine(
    context: Context,
    private val languageTag: String = "ar-SA"
) {
    data class GeneratedPackage(
        val directory: File,
        val audioFiles: List<File>,
        val captionsFile: File,
        val manifestFile: File,
        val totalDurationMillis: Long,
        val sceneDurationsMillis: Map<Int, Long>
    )

    private val appContext = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())
    private var engine: TextToSpeech? = null
    private var initialized = false
    private var cancelled = false
    private var activeProject: ContentStoryboardBuilder.Project? = null
    private var activeDirectory: File? = null
    private var sceneIndex = 0
    private val audioFiles = mutableListOf<File>()
    private val durations = linkedMapOf<Int, Long>()
    private var expectedWavFormat: String? = null
    private var completion: ((Result<GeneratedPackage>) -> Unit)? = null

    fun generate(
        project: ContentStoryboardBuilder.Project,
        callback: (Result<GeneratedPackage>) -> Unit
    ) {
        handler.post {
            if (activeProject != null) {
                callback(Result.failure(IllegalStateException("يوجد توليد صوت قيد التنفيذ.")))
                return@post
            }
            if (project.scenes.isEmpty() || project.scenes.size > 12 ||
                project.scenes.any { it.narration.isBlank() || it.narration.length > 4_000 }) {
                callback(Result.failure(IllegalArgumentException("مخطط المشاهد غير صالح.")))
                return@post
            }
            val root = File(appContext.filesDir, "content-output").canonicalFile
            val directory = File(root, project.id).canonicalFile
            if (!directory.path.startsWith(root.path + File.separator)) {
                callback(Result.failure(SecurityException("مسار إخراج غير صالح.")))
                return@post
            }
            if (!directory.exists() && !directory.mkdirs()) {
                callback(Result.failure(IllegalStateException("تعذر إنشاء مجلد الإخراج.")))
                return@post
            }
            activeProject = project
            activeDirectory = directory
            completion = callback
            sceneIndex = 0
            audioFiles.clear()
            durations.clear()
            expectedWavFormat = null
            cancelled = false
            initializeEngine()
        }
    }

    private fun initializeEngine() {
        if (engine != null) {
            startNextScene()
            return
        }
        try {
            engine = TextToSpeech(appContext) { status ->
                handler.post {
                    if (cancelled) return@post
                    val tts = engine
                    if (status != TextToSpeech.SUCCESS || tts == null) {
                        finish(Result.failure(IllegalStateException("تعذر تهيئة Android TextToSpeech.")))
                        return@post
                    }
                    val locale = Locale.forLanguageTag(languageTag)
                    val localVoice = tts.voices.orEmpty()
                        .filter { it.locale.language == locale.language && !it.isNetworkConnectionRequired }
                        .sortedWith(
                            compareByDescending<android.speech.tts.Voice> { it.locale.country == locale.country }
                                .thenByDescending { it.quality }
                                .thenBy { it.name }
                        ).firstOrNull()
                    if (localVoice == null || tts.setVoice(localVoice) != TextToSpeech.SUCCESS) {
                        finish(Result.failure(IllegalStateException("لا يوجد صوت محلي مثبت للغة $languageTag.")))
                        return@post
                    }
                    val languageStatus = tts.setLanguage(locale)
                    if (languageStatus < TextToSpeech.LANG_AVAILABLE || tts.setVoice(localVoice) != TextToSpeech.SUCCESS) {
                        finish(Result.failure(IllegalStateException("بيانات أو صوت النطق المحلي غير متاح للغة $languageTag.")))
                        return@post
                    }
                    initialized = true
                    tts.setSpeechRate(1.0f)
                    tts.setPitch(1.0f)
                    tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) = Unit

                        override fun onDone(utteranceId: String?) {
                            handler.post {
                                if (cancelled) return@post
                                val index = utteranceId?.substringAfterLast('-')?.toIntOrNull()
                                if (index == null || index != sceneIndex) {
                                    finish(Result.failure(IllegalStateException("معرّف مقطع صوتي غير متوقع.")))
                                    return@post
                                }
                                val file = audioFiles.getOrNull(index)
                                val wavInfo = file?.let(WavDuration::readInfo)
                                if (file == null || !file.exists() || file.length() !in 44L..30_000_000L ||
                                    audioFiles.sumOf { it.length() } > 120_000_000L ||
                                    wavInfo == null || wavInfo.durationMillis <= 0L ||
                                    (expectedWavFormat != null && expectedWavFormat != wavInfo.formatSignature)) {
                                    finish(Result.failure(IllegalStateException(
                                        "ملف WAV للمشهد ${index + 1} غير صالح؛ يتطلب PCM 16-bit موحد القنوات ومعدل العينة."
                                    )))
                                    return@post
                                }
                                expectedWavFormat = wavInfo.formatSignature
                                durations[index + 1] = wavInfo.durationMillis
                                sceneIndex++
                                startNextScene()
                            }
                        }

                        override fun onError(utteranceId: String?) {
                            handler.post {
                                if (!cancelled) finish(Result.failure(
                                    IllegalStateException("فشل Android TTS في توليد المشهد ${sceneIndex + 1}.")
                                ))
                            }
                        }
                    })
                    startNextScene()
                }
            }
        } catch (error: Exception) {
            finish(Result.failure(error))
        }
    }

    private fun startNextScene() {
        if (cancelled) return
        val project = activeProject ?: return
        val directory = activeDirectory ?: return
        if (sceneIndex >= project.scenes.size) {
            val captions = File(directory, "captions.srt")
            val srt = SrtCaptionWriter.render(project, durations)
            if (srt.isBlank()) {
                finish(Result.failure(IllegalStateException("تعذر إنشاء ملف الترجمة.")))
                return
            }
            runCatching { captions.writeText(srt, Charsets.UTF_8) }
                .onFailure { finish(Result.failure(it)); return }
            val manifest = buildManifest(project)
            val manifestFile = File(directory, "project-manifest.json")
            runCatching { manifestFile.writeText(manifest.toString(2), Charsets.UTF_8) }
                .onFailure { finish(Result.failure(it)); return }
            val total = durations.values.sum()
            finish(Result.success(GeneratedPackage(directory, audioFiles.toList(), captions, manifestFile, total, durations.toMap())))
            return
        }
        val scene = project.scenes[sceneIndex]
        val output = File(directory, "scene-%02d.wav".format(Locale.ROOT, scene.number))
        runCatching { if (output.exists() && !output.delete()) error("تعذر استبدال ملف صوت سابق.") }
            .onFailure { finish(Result.failure(it)); return }
        audioFiles.add(output)
        val utteranceId = "sahab-scene-$sceneIndex"
        val result = engine?.synthesizeToFile(scene.narration, Bundle(), output, utteranceId)
            ?: TextToSpeech.ERROR
        if (result != TextToSpeech.SUCCESS) {
            finish(Result.failure(IllegalStateException("تعذر بدء توليد صوت المشهد ${scene.number}.")))
        }
    }

    private fun buildManifest(project: ContentStoryboardBuilder.Project): JSONObject =
        JSONObject().put("schema", "sahab.content-production-manifest.v1")
            .put("projectId", project.id)
            .put("title", project.title)
            .put("languageTag", project.languageTag)
            .put("totalDurationMillis", durations.values.sum())
            .put("scenes", JSONArray().apply {
                project.scenes.forEach { scene ->
                    put(JSONObject()
                        .put("number", scene.number)
                        .put("narration", scene.narration)
                        .put("audioFile", audioFiles.getOrNull(scene.number - 1)?.name ?: JSONObject.NULL)
                        .put("durationMillis", durations[scene.number] ?: 0L)
                        .put("sources", JSONArray().apply {
                            scene.sourceUrls.forEachIndexed { index, url ->
                                put(JSONObject()
                                    .put("id", scene.sourceIds.getOrNull(index) ?: JSONObject.NULL)
                                    .put("url", url))
                            }
                        })
                        .put("assets", JSONArray().apply {
                            scene.assets.forEach { asset ->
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

    fun cancel() {
        handler.post {
            if (activeProject == null) return@post
            cancelled = true
            engine?.stop()
            engine?.shutdown()
            engine = null
            initialized = false
            audioFiles.forEach { file -> if (file.exists()) file.delete() }
            activeDirectory?.let { directory ->
                File(directory, "captions.srt").delete()
                File(directory, "project-manifest.json").delete()
            }
            activeProject = null
            activeDirectory = null
            completion = null
            audioFiles.clear()
            durations.clear()
        }
    }

    private fun finish(result: Result<GeneratedPackage>) {
        val callback = completion
        val outputDirectory = activeDirectory
        completion = null
        activeProject = null
        activeDirectory = null
        engine?.stop()
        engine?.shutdown()
        engine = null
        initialized = false
        if (!cancelled && result.isFailure) {
            audioFiles.forEach { file -> if (file.exists()) file.delete() }
            outputDirectory?.let { directory ->
                File(directory, "captions.srt").delete()
                File(directory, "project-manifest.json").delete()
            }
        }
        if (!cancelled) callback?.invoke(result)
    }

    private object WavDuration {
        data class Info(val durationMillis: Long, val formatSignature: String)

        fun readInfo(file: File): Info? = runCatching {
            RandomAccessFile(file, "r").use { raf ->
                if (raf.length() < 44L) return null
                val header = ByteArray(12)
                raf.readFully(header)
                if (String(header, 0, 4, Charsets.US_ASCII) != "RIFF" ||
                    String(header, 8, 4, Charsets.US_ASCII) != "WAVE") return null
                var audioFormat = -1
                var channels = -1
                var sampleRate = 0L
                var byteRate = 0L
                var bitsPerSample = -1
                var dataSize = -1L
                while (raf.filePointer + 8L <= raf.length()) {
                    val chunkHeader = ByteArray(8)
                    raf.readFully(chunkHeader)
                    val chunkId = String(chunkHeader, 0, 4, Charsets.US_ASCII)
                    val chunkSize = uint32(chunkHeader, 4)
                    val dataStart = raf.filePointer
                    if (chunkSize < 0L || dataStart + chunkSize > raf.length()) return null
                    if (chunkId == "fmt " && chunkSize >= 16L) {
                        val fmt = ByteArray(16)
                        raf.readFully(fmt)
                        audioFormat = uint16(fmt, 0)
                        channels = uint16(fmt, 2)
                        sampleRate = uint32(fmt, 4)
                        byteRate = uint32(fmt, 8)
                        bitsPerSample = uint16(fmt, 14)
                    } else if (chunkId == "data") {
                        dataSize = chunkSize
                    }
                    raf.seek(dataStart + chunkSize + (chunkSize and 1L))
                    if (audioFormat >= 0 && dataSize >= 0L) break
                }
                val expectedByteRate = sampleRate * channels.coerceAtLeast(0) * bitsPerSample.coerceAtLeast(0) / 8L
                if (audioFormat != 1 || channels !in 1..2 || sampleRate !in 8_000L..48_000L ||
                    bitsPerSample != 16 || byteRate != expectedByteRate ||
                    dataSize <= 0L || dataSize % (channels * 2L) != 0L) return null
                Info(dataSize * 1000L / byteRate, "$audioFormat:$channels:$sampleRate:$bitsPerSample")
            }
        }.getOrNull()

        private fun uint16(bytes: ByteArray, offset: Int): Int =
            (bytes[offset].toInt() and 0xff) or ((bytes[offset + 1].toInt() and 0xff) shl 8)

        private fun uint32(bytes: ByteArray, offset: Int): Long =
            (bytes[offset].toLong() and 0xffL) or
                ((bytes[offset + 1].toLong() and 0xffL) shl 8) or
                ((bytes[offset + 2].toLong() and 0xffL) shl 16) or
                ((bytes[offset + 3].toLong() and 0xffL) shl 24)
    }
}
