# SAHAB Agent Runtime — Batch 05: Storyboard, Local Voice and Captions

## Scope

This batch advances the native content-production path from licensed asset metadata to a source-linked storyboard and locally generated narration package.

## Implemented

- `ContentStoryboardBuilder.kt` projects source-grounded script scenes into ordered storyboard scenes. It attaches only asset records that pass the current license validator and preserves source-ID/source-URL pairing.
- `SystemVoiceNarrationEngine.kt` uses Android's built-in `TextToSpeech` API. It selects a voice that is not marked as network-required, fails closed if a matching local voice is unavailable, and synthesizes one WAV per scene sequentially.
- WAV output is validated by parsing RIFF/WAVE chunks and measuring the actual PCM data duration. The pipeline does not estimate speech duration for caption timing.
- The narration output is bounded to 12 scenes, 4,000 characters per scene, 30 MB per WAV, and 120 MB total WAV output. Cancel/failure paths remove incomplete audio, caption and manifest outputs.
- `SrtCaptionWriter.kt` generates SubRip captions on a continuous timeline using measured scene WAV durations, wraps text for mobile readability, and emits locale-independent timestamp digits.
- Each completed package includes `project-manifest.json` with scene narration, source IDs/URLs, measured durations, local audio filenames, asset source URLs, license identifiers, license URLs, creator and attribution text.
- `AgentDashboardActivity.kt` adds an explicit workflow button to build the storyboard from the supplied RSS feed and topic, then generate local narration, SRT and manifest files.
- `ContentProductionPlanner.kt` and `SahabAgentCatalog.kt` now distinguish implemented local voice/captions from the still-unimplemented video composition/export.
- Added tests for storyboard source validation and SRT timing/wrapping.

## Media3 assessment (not yet integrated)

The Android Developers documentation currently shows Media3 Transformer 1.11.2 and documents compositions of image, video and audio sequences. It also documents that crossfading tracks is not currently supported in Composition workflows.

Project facts inspected on `main`:
- Android Gradle Plugin: 8.7.3
- Kotlin Android plugin: 2.0.21
- compileSdk: 35
- minSdk: 26
- Java source/target: 17

Java 17 satisfies the documented minimum Java 8 language compatibility requirement. The app minSdk is above the general AndroidX library baseline. However, the current project compileSdk is 35 and the dependency's exact compile SDK / AGP / Kotlin / device compatibility has not been proven by a build. Therefore no Media3 dependency was added in this batch.

Before video composition is enabled, the next gate is to add an explicit user-approved local image selection/download flow, then verify the exact Media3 artifacts and build compatibility. Candidate images must not be silently selected or downloaded merely because they passed metadata license screening.

## Boundaries

- No third-party speech engine or speech SDK was added.
- No remote TTS service is used by this workflow.
- No automatic image download, video rendering, upload, or YouTube publishing was added.
- YouTube publishing remains blocked pending official API/OAuth integration and explicit user approval.
- Local voice availability and actual WAV output depend on the Android device's installed TTS engine and Arabic voice data.

## Verification

- Source files and current branch state were inspected on `main`.
- Tests were authored but not executed.
- No Gradle build, lint, GitHub Actions run, APK build, install, or device test was run.
- Android TTS callbacks, WAV container output, storage behavior and SRT playback synchronization therefore remain unverified on hardware.
