# Plan: NAV_001 candidate gating hardening

- Date: 2026-12-31
- Branch: `phase-02/batch-02-nav001-candidate-gating`
- Base: `194b0accb213becdbac4076550dde26747442453`

## Goal

Harden the existing optional NAV_001 crop-classifier candidate selection without adding a detector dependency or changing the model's authority. Candidate crops must come only from a complete, geometrically valid screen snapshot and safe small controls in the top bar.

## Scope

- Extract the current private candidate selection into a pure Kotlin policy.
- Fail closed on truncated snapshots, invalid screen dimensions, unsupported density, partially/out-of-display bounds, and invalid candidate geometry.
- Explicitly require visible, enabled, actionable, non-password, non-editable, non-scrollable nodes.
- Preserve the existing top-bar region, size bounds, deterministic reading order, and maximum of eight candidates.
- Wire the classifier to the policy.
- Correct the NAV_001 model contract documentation to match the actual exporter and Android preprocessing (ImageNet normalization and aspect-preserving padded resize).
- Do not add MediaPipe or another inference dependency. Existing runtime is ONNX Runtime; MediaPipe ObjectDetector's Java API requires a TFLite model with DetectionPostProcess outputs and is not a drop-in replacement for this ONNX classifier.
- Do not claim a trained model exists; the repository currently has no qualified NAV_001 ONNX artifact.

## External source files actually read

- Microsoft ONNX Runtime: `java/src/main/java/ai/onnxruntime/OrtSession.java` (input/output metadata, run and resource ownership sections), `OnnxTensor.java` (tensor/buffer ownership and creation), and `LICENSE`.
- Google MediaPipe: `mediapipe/tasks/java/com/google/mediapipe/tasks/vision/objectdetector/ObjectDetector.java` and `ObjectDetectorResult.java`. ObjectDetector's source documents the required TFLite model and DetectionPostProcess outputs; this confirms it is not directly compatible with the current ONNX NAV_001 artifact contract. No MediaPipe runtime code or dependency is ported.

## SAHAB files reviewed

- `AGENTS.md`
- `docs/vision/SCREEN_ONNX_MODEL_CONTRACT.md`
- `docs/vision/SAHAB_300_CLASS_VISION_PLAN.md`
- `docs/vision/SAHAB_300_CLASS_TRAINING_AND_DATA_POLICY.md`
- `docs/vision/NAV001_PILOT_DATASET_GUIDE.md`
- `app/src/main/java/com/sahab/assistant/ScreenOnnxUiClassifier.kt`
- `app/src/main/java/com/sahab/assistant/ScreenSemanticSnapshot.kt`
- `app/src/main/java/com/sahab/assistant/SahabVisionAgent.kt`
- `app/src/main/java/com/sahab/assistant/ScreenVisionDecoder.kt`
- `app/src/main/java/com/sahab/assistant/ScreenVisionGeometry.kt`
- `app/src/main/java/com/sahab/assistant/ScreenVisionInterpretation.kt`
- `app/src/main/java/com/sahab/assistant/ScreenVisionPreprocessing.kt`
- Relevant vision and model manifest unit tests
- `tools/vision/train_nav001_classifier.py`
- `tools/vision/export_nav001_onnx.py`

## TDD steps

1. Add policy tests first for disabled, truncated, invalid geometry/density, off-display, sensitive/non-control, top-bar/size, ordering, and candidate cap behavior.
2. Run targeted Kotlin compilation before production policy and verify expected unresolved-policy failure.
3. Add pure `ScreenOnnxCandidatePolicy`.
4. Route the existing classifier candidate selection through the policy.
5. Run the targeted tests again; inspect and document any failing expectation.
6. Align the model contract documentation with the exporter and runtime preprocessing.

## Verification

- Targeted unit tests are authorized per branch.
- Standalone Kotlin/JDK is available; Gradle and Android SDK are not.
- Standalone harness uses the pure policy and local test/model stubs. It is not the Android Gradle/JUnit project suite.
- Do not run build, lint, APK, Actions, installation, or device checks without separate authorization.
- Keep the PR open if the full Gradle test suite cannot be run.

## Review focus

- A truncated snapshot must produce no NAV_001 candidates.
- A disabled, password, editable, scrollable, partially off-display, or out-of-display element must never be scored.
- Invalid display dimensions or density must not crash candidate selection.
- Preserve deterministic top-bar ordering and the eight-candidate cap.
- The policy must remain descriptive-only and must not authorize or dispatch actions.
