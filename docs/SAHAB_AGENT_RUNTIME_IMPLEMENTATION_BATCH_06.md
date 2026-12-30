# SAHAB Agent Runtime — Batch 06: Approved Local Assets and Media3 MP4 Export

## Scope

This batch implements the next two content-production gates: explicit per-scene image approval/acquisition and local MP4 composition/export with burned-in Arabic captions.

## 1. Explicit image selection and local acquisition

- The dashboard exposes the latest Commons search candidates by index and asks the user to enter matching scene numbers.
- The download action is explicit; search results are never downloaded automatically.
- A batch accepts 1–12 images, each mapped to a distinct scene number in 1–120.
- Downloads are HTTPS-only and restricted to the exact `upload.wikimedia.org` host on the default HTTPS port. Redirect following is disabled.
- Accepted media are JPEG, PNG and WebP only. Each file is capped at 8,000,000 bytes; the private asset store is capped at 40,000,000 bytes; decoded image dimensions are capped at 20,000 × 20,000 and 8 million pixels.
- Downloads use bounded connect/read timeouts, streaming byte limits, temporary files, image-header decoding checks and app-private storage.
- The registry revalidates the license metadata and stores the local filename together with the original URL, source page, creator, license and attribution.
- Existing downloaded files are reused without deleting them on a later batch failure.
- The storyboard refreshes its asset references at export time, so images can be approved after narration generation.

## 2. Media3 composition and MP4 export

- Added `media3-transformer`, `media3-effect` and `media3-common`, all pinned to version `1.10.1`.
- Version choice: the app currently uses Kotlin Android plugin 2.0.21. AndroidX Media3 release notes state that 1.11.0 upgraded its Kotlin toolchain from 2.0.20 to 2.2.0; 1.10.1 predates that upgrade. This avoids silently forcing a Kotlin/AGP toolchain migration as part of this feature. The app uses compileSdk 35 and AGP 8.7.3; Android's compatibility table lists AGP 8.6.0 as the minimum for API 35.
- Each approved local still image becomes a 1280×720 (16:9), 30 fps image segment; each image is fit inside the fixed canvas with letterboxing rather than changing output dimensions between scenes whose duration matches that scene's measured WAV duration.
- The WAV segments are composed as the audio sequence and the still images as the video sequence. Output is H.264 video + AAC audio in MP4.
- Arabic captions are rendered into the video as timed lower-third overlays. The same timing data is also exported as an SRT sidecar.
- Export preflight requires one valid local image per scene, consistent scene-duration keys, and a total duration no longer than 15 minutes. Completed MP4 files above 512 MB are rejected and deleted.
- The output is stored in app-private `files/content-output/<projectId>/final-video.mp4`. FileProvider exposes controlled share intents for MP4, SRT and the source/license manifest.
- The final manifest is refreshed after local image validation and records the selected image actually used per scene, its source, creator, license, attribution and local filename.
- The dashboard provides separate MP4, SRT and manifest share actions plus an export cancellation action.

## 3. Correctness and safety details

- WAV parsing now requires RIFF/WAVE PCM 16-bit, 1–2 channels and a consistent sample rate/channel format across all scenes before composition. The duration is measured from the WAV data chunk.
- Completed narration files are preserved when the Activity closes; cancellation cleanup only applies while narration is still running.
- Export preflight failures are returned through the dashboard rather than thrown from the click handler.
- A fixed 1280×720 presentation canvas keeps mixed portrait/landscape source images on a consistent output frame size.
- Cancelling an active export removes its incomplete MP4 output; Activity destruction requests cancellation.
- The workflow does not use external TTS services, third-party speech engines, automatic image downloads, browser automation or YouTube publishing.
- Media3 composition is sequential; this batch does not add crossfades or transition effects.
- Image-license screening is not a legal guarantee. The user must review source terms and attribution requirements before publishing.

## Tests and verification

- Added `LocalContentAssetStoreTest.kt` for strict HTTPS host validation and unique bounded scene mappings.
- Extended `SrtCaptionWriterTest.kt` for the continuous cue timeline shared by SRT and burned-in overlays.
- Tests were authored but not executed.
- No Gradle build, lint, GitHub Actions run, APK build, install or device test was run.
- Therefore Media3 artifact resolution, Kotlin/AGP binary compatibility, Android TTS WAV characteristics, GL overlay rendering, device codec availability, MP4 muxing, playback, sharing and storage behavior remain unverified at runtime.

## Official technical references

- Media3 release notes: https://developer.android.com/jetpack/androidx/releases/media3
- Media3 Transformer getting started: https://developer.android.com/media/media3/transformer/getting-started
- Media3 multi-asset composition: https://developer.android.com/media/media3/transformer/composition
- Media3 transformations and image input: https://developer.android.com/media/media3/transformer/transformations
- Android Gradle Plugin / API-level compatibility: https://developer.android.com/build/releases/about-agp
