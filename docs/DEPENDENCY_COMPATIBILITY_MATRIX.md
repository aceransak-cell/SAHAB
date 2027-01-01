# SAHAB Dependency Compatibility Matrix

**Baseline:** 2027-01-01  
**Gradle module structure:** `:app` only  
**Evidence:** root and app Gradle files inspected at baseline; no dependency-resolution task was run.

## Build toolchain declarations

| Component | Declared value | Evidence file | Status |
|---|---|---|---|
| Android Gradle Plugin | 8.7.3 | `build.gradle.kts` | DECLARED; runtime resolution/build not checked |
| Kotlin Android plugin | 2.0.21 | `build.gradle.kts` | DECLARED; compiler execution not checked |
| compileSdk | 35 | `app/build.gradle.kts` | DECLARED |
| minSdk | 26 | `app/build.gradle.kts` | DECLARED |
| targetSdk | 35 | `app/build.gradle.kts` | DECLARED |
| Java source/target | 17 | `app/build.gradle.kts` | DECLARED |
| Kotlin JVM target | 17 | `app/build.gradle.kts` | DECLARED |
| Gradle wrapper | No `gradlew` or wrapper directory was present in the inspected root tree | Repository tree | VERIFIED BY TREE INSPECTION |
| Gradle module | `:app` | `settings.gradle.kts` | DECLARED |

## Direct application dependencies

| Coordinate | Version | Area | Compatibility status |
|---|---:|---|---|
| `androidx.core:core-ktx` | 1.15.0 | Android core | DECLARED; transitive graph not resolved |
| `cz.adaptech.tesseract4android:tesseract4android` | 4.9.0 | OCR | DECLARED; native ABI and packaged size not checked |
| `com.google.android.gms:play-services-mlkit-text-recognition` | 19.0.2 | OCR | DECLARED; runtime/Play Services requirements not checked |
| `com.microsoft.onnxruntime:onnxruntime-android` | 1.19.2 | On-device inference | DECLARED; native ABI and model compatibility not checked |
| `androidx.media3:media3-transformer` | 1.10.1 | Media composition | DECLARED; API/extension compatibility not checked |
| `androidx.media3:media3-effect` | 1.10.1 | Media effects | DECLARED; version alignment is explicit |
| `androidx.media3:media3-common` | 1.10.1 | Media common APIs | DECLARED; version alignment is explicit |
| `junit:junit` | 4.13.2 | JVM tests | DECLARED; tests not run |
| `org.json:json` | 20240303 | JVM tests | DECLARED; tests not run |

## Repository and resolution settings

- Plugin repositories: Google, Maven Central, Gradle Plugin Portal.
- Dependency repositories: Google, Maven Central and JitPack.
- `FAIL_ON_PROJECT_REPOS` is enabled.
- No version catalog was observed in the root files listed in the baseline.
- No dependency lockfile or verification metadata was confirmed during this pass.
- Imported repositories under `third_party/` are not Gradle modules in `settings.gradle.kts`.

## Conflict candidates — not yet confirmed

| Candidate | Why it needs inspection | Current decision |
|---|---|---|
| Tesseract4Android vs ML Kit | Overlapping OCR capability; different execution/runtime and language characteristics | Keep existing paths until held-out accuracy, latency, memory and privacy comparison |
| ONNX Runtime vs llama.cpp vs MLC-LLM | Multiple inference ecosystems may duplicate model serving and native packaging | ONNX remains current declared runtime; evaluate alternatives independently, never enable all by default |
| Imported PaddleOCR / OpenCV / light-ocr | Potential overlap with current OCR and image preprocessing | Source review and Android-export/runtime assessment required |
| Media3 components | Same release version is declared across modules | Keep aligned; resolved dependency graph not checked |
| JitPack repository | External artifact provenance and availability | Review only if a real dependency resolves from it |

## Required next checks

1. Obtain a resolved Gradle dependency report only after explicit user authorization to run Gradle.
2. Inspect dependencyInsight for duplicate classes, version evictions and transitive conflicts.
3. Inspect native AAR contents, ABI coverage, minimum Android API, licenses and packaged size.
4. Record dependency checksums/provenance where supported.
5. Compare model runtime requirements separately from source-library compatibility.
6. Do not add any imported source as a Gradle dependency without a documented adapter and acceptance decision.

**G3 status: NOT QUALIFIED.** Direct declarations are recorded; no resolved graph, native packaging audit or build verification has been performed.