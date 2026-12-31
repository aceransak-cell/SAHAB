# SAHAB — Phase 02, Batch 02: NAV_001 Candidate Gating

Date: 2026-12-31  
Branch: `phase-02/batch-02-nav001-candidate-gating`  
Base: `194b0accb213becdbac4076550dde26747442453`

## Scope

Hardens candidate generation for SAHAB's existing optional NAV_001 MobileNetV3-Small INT8 ONNX crop classifier. This batch does not add a full-screen detector or claim general icon recognition.

## Findings from the existing runtime

- The NAV_001 model is optional and is inactive until a qualified ONNX model and metadata are installed.
- The 300-class taxonomy and Faster R-CNN training pipeline are not a trained/qualified 300-class Android detector.
- The candidate crop classifier already relies on Accessibility geometry and limits inference to small top-bar controls.
- `ScreenElementSnapshot.actionable` already includes the enabled state. The new policy repeats the explicit `enabled` check as a defensive invariant rather than claiming the previous implementation admitted disabled nodes.
- The previous private selector did not reject a truncated snapshot as a whole and did not require candidate bounds to be fully contained in the captured display. Those are now fail-closed conditions.
- The NAV_001 contract documentation incorrectly described unnormalized [0,1] inputs and center-cropping. The exporter and Android runtime actually use ImageNet mean/std normalization and aspect-preserving padded resize. The contract now matches the implementation.

## Files added

- `app/src/main/java/com/sahab/assistant/ScreenOnnxCandidatePolicy.kt`
- `app/src/test/java/com/sahab/assistant/ScreenOnnxCandidatePolicyTest.kt`
- `docs/SAHAB_UNIVERSAL_AGENT_CORE_PHASE_02_BATCH_02.md`
- `docs/superpowers/plans/2026-12-31-nav001-candidate-gating.md`

## Files modified

- `app/src/main/java/com/sahab/assistant/ScreenOnnxUiClassifier.kt`: delegates candidate selection to the pure policy and removes the duplicated candidate cap.
- `docs/vision/SCREEN_ONNX_MODEL_CONTRACT.md`: corrects model input range and preprocessing to match the exporter/runtime.

## Policy behavior

- Rejects truncated snapshots and invalid display dimensions.
- Rejects non-finite or unsupported density values.
- Requires visible, enabled, actionable controls.
- Excludes password, editable and scrollable elements.
- Requires positive bounds fully contained within the display.
- Preserves the existing top 35% region and 12–128 dp candidate size range.
- Orders candidates deterministically by vertical position, nearest horizontal edge, then left coordinate.
- Returns at most eight candidate crops.
- Does not dispatch actions or grant permission to interact.

## External source files actually read

### Microsoft ONNX Runtime

- `java/src/main/java/ai/onnxruntime/OrtSession.java`: session input/output metadata inspection, inference run contract, result/resource ownership.
- `java/src/main/java/ai/onnxruntime/OnnxTensor.java`: tensor and backing-buffer ownership behavior.
- `LICENSE`: MIT license.

### Google MediaPipe

- `mediapipe/tasks/java/com/google/mediapipe/tasks/vision/objectdetector/ObjectDetector.java`
- `mediapipe/tasks/java/com/google/mediapipe/tasks/vision/objectdetector/ObjectDetectorResult.java`

MediaPipe's ObjectDetector expects a TFLite model with a specific four-output DetectionPostProcess contract. It was not added because it is not a direct replacement for the existing ONNX Runtime model path; adding a second inference stack without a compatible model would increase APK/RAM cost without providing usable detections.

## Verification

- TDD RED: standalone Kotlin compilation failed before the production policy existed, with the expected unresolved `ScreenOnnxCandidatePolicy` symbols. A first harness setup also exposed a local fixture-constructor mismatch; that was corrected before the RED result was accepted.
- TDD GREEN: standalone Kotlin/JDK harness compiled the policy and exercised all nine test behaviors: **9 passed, 0 failed**.
- The standalone harness uses minimal local JUnit and snapshot type stubs; it is not the Android Gradle/JUnit project suite.
- Gradle unit tests were not run because Gradle and Android SDK are unavailable in this environment.
- No build, lint, APK, GitHub Actions, installation, or device validation was run.
- No trained NAV_001 or 300-class detector artifact was present or evaluated.
- No independent reviewer/subagent tool was available; source-level self-review only.
- Keep the PR unmerged until the project Gradle test suite can run in an Android/Gradle-capable environment.

## Next visual batches

- Batch 03: OCR-to-visual-region geometry fusion and stable coordinate provenance.
- Batch 04: evaluate general image/object understanding separately from live-screen interaction.
- Batch 05: dataset/model qualification, per-class metrics and device benchmarking before enabling more classes.
