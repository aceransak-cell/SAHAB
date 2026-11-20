import java.net.URL
import java.net.URLConnection
import java.security.MessageDigest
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
        val modelComplete = File(assetsRoot, "vosk-model-ar-mgb2-0.4/.complete")
        if (modelComplete.exists()) return@doLast

        assetsRoot.deleteRecursively()
        assetsRoot.mkdirs()
        val archive = File(temporaryDir, "vosk-model-ar-mgb2-0.4.zip")
        val modelUrl = "https://alphacephei.com/vosk/models/vosk-model-ar-mgb2-0.4.zip"
        logger.lifecycle("Downloading the Arabic Vosk model (about 318 MB) for offline APK packaging...")
        val connection: URLConnection = URL(modelUrl).openConnection()
        connection.connectTimeout = 30_000
        connection.readTimeout = 180_000
        connection.getInputStream().use { input ->
            archive.outputStream().buffered().use { output -> input.copyTo(output) }
        }

        val canonicalRoot = assetsRoot.canonicalFile
        ZipInputStream(archive.inputStream().buffered()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                val destination = File(canonicalRoot, entry.name).canonicalFile
                require(destination.path.startsWith(canonicalRoot.path + File.separator)) {
                    "Unsafe path in Vosk model archive: ${entry.name}"
                }
                if (entry.isDirectory) {
                    destination.mkdirs()
                } else {
                    destination.parentFile?.mkdirs()
                    destination.outputStream().buffered().use { output -> zip.copyTo(output) }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }

        require(File(assetsRoot, "vosk-model-ar-mgb2-0.4/uuid").isFile) {
            "The downloaded Vosk archive does not contain the required model uuid file."
        }

        File(assetsRoot, "vosk-model-ar-mgb2-0.4/.complete").apply {
            parentFile?.mkdirs()
            writeText("vosk-model-ar-mgb2-0.4")
        }
        archive.delete()
        logger.lifecycle("Arabic Vosk model is ready and will be embedded in the APK.")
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
