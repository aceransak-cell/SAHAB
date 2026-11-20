import java.net.URL
import java.net.URLConnection
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipFile

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val voskAssetsDir = layout.buildDirectory.dir("generated/assets/voskArabic")
val prepareArabicVoskModel by tasks.registering {
    outputs.file(layout.buildDirectory.file("generated/assets/voskArabic/vosk-model-ar-mgb2-0.4/.complete"))
    doLast {
        val assetsRoot = voskAssetsDir.get().asFile
        val modelDir = File(assetsRoot, "vosk-model-ar-mgb2-0.4")
        val modelComplete = File(modelDir, ".complete")
        if (modelComplete.exists()) return@doLast

        assetsRoot.deleteRecursively()
        assetsRoot.mkdirs()
        val archive = File(temporaryDir, "vosk-model-ar-mgb2-0.4.zip")
        val modelUrl = "https://huggingface.co/rhasspy/vosk-models/resolve/main/ar/vosk-model-ar-mgb2-0.4.zip"
        val expectedSha256 = "357469ae1bb4d7a3810c9cd6b86d33bc135898dfc134e6df8bc2ddd28c5fe77a"
        logger.lifecycle("Downloading the verified Arabic Vosk model for offline APK packaging...")
        val connection: URLConnection = URL(modelUrl).openConnection()
        connection.connectTimeout = 30_000
        connection.readTimeout = 180_000
        connection.setRequestProperty("User-Agent", "SAHAB-Android-Build/1.0")
        val digest = MessageDigest.getInstance("SHA-256")
        connection.getInputStream().use { input ->
            archive.outputStream().buffered().use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                    output.write(buffer, 0, count)
                }
            }
        }

        require(archive.isFile && archive.length() >= 300_000_000L) {
            "The Vosk model download is incomplete (${archive.length()} bytes)."
        }
        val actualSha256 = digest.digest().joinToString("") { byte ->
            "%02x".format(byte.toInt() and 0xff)
        }
        require(actualSha256 == expectedSha256) {
            "Vosk model checksum mismatch. Expected $expectedSha256 but received $actualSha256."
        }

        ZipFile(archive).use { zip ->
            val modelEntries = zip.entries().asSequence().filter {
                !it.isDirectory && it.name.endsWith("am/final.mdl")
            }.toList()
            require(modelEntries.size == 1) {
                "Verified Vosk archive has ${modelEntries.size} acoustic model files; expected exactly one."
            }
            val modelPrefix = modelEntries.single().name.removeSuffix("am/final.mdl")
            val archiveModelName = modelPrefix.trimEnd('/').substringAfterLast('/')
            require(archiveModelName.isBlank() || archiveModelName == "vosk-model-ar-mgb2-0.4") {
                "Unexpected Vosk model directory in archive: $modelPrefix"
            }

            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (!entry.name.startsWith(modelPrefix)) continue
                val relativePath = entry.name.removePrefix(modelPrefix)
                if (relativePath.isBlank()) continue
                val destination = File(modelDir, relativePath).canonicalFile
                require(destination.path.startsWith(modelDir.canonicalFile.path + File.separator)) {
                    "Unsafe path in Vosk model archive: ${entry.name}"
                }
                if (entry.isDirectory) {
                    destination.mkdirs()
                } else {
                    destination.parentFile?.mkdirs()
                    zip.getInputStream(entry).use { input ->
                        destination.outputStream().buffered().use { output -> input.copyTo(output) }
                    }
                }
            }
        }

        // The official Arabic MGB-2 model uses a single HCLG graph.
        // HCLr.fst + Gr.fst belong to other Vosk model layouts and are not present here.
        val requiredModelFiles = listOf(
            "am/final.mdl",
            "conf/model.conf",
            "conf/mfcc.conf",
            "graph/HCLG.fst",
            "graph/words.txt",
            "graph/phones/word_boundary.int"
        )
        val missingModelFiles = requiredModelFiles.filterNot { File(modelDir, it).isFile }
        require(missingModelFiles.isEmpty()) {
            "The extracted Arabic MGB-2 model is incomplete. Missing: ${missingModelFiles.joinToString()}"
        }

        // StorageService.unpack requires this marker even though the upstream model ZIP omits it.
        // Tie it to the verified archive so it changes only when the model changes.
        val modelUuid = UUID.nameUUIDFromBytes(actualSha256.toByteArray(Charsets.UTF_8)).toString()
        File(modelDir, "uuid").writeText("$modelUuid\n")

        modelComplete.writeText("vosk-model-ar-mgb2-0.4 sha256=$actualSha256 uuid=$modelUuid")
        archive.delete()
        logger.lifecycle("Verified Arabic Vosk model is ready and will be embedded in the APK.")
    }
}

android {
    namespace = "com.sahab.assistant"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.sahab.assistant"
        minSdk = 26
        targetSdk = 35
        versionCode = 51
        versionName = "0.43.4"
    }

    sourceSets.getByName("main").assets.srcDir(voskAssetsDir)

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

tasks.named("preBuild").configure {
    dependsOn(prepareArabicVoskModel)
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("net.java.dev.jna:jna:5.18.1@aar")
    implementation("com.alphacephei:vosk-android:0.3.75@aar")
    implementation("cz.adaptech.tesseract4android:tesseract4android:4.9.0")
    testImplementation("junit:junit:4.13.2")
}
