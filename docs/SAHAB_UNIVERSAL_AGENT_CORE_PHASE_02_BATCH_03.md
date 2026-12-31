# SAHAB Phase 02 — Batch 03: OCR / Visual Evidence Provenance

## Scope

Bind screen OCR word geometry to the exact live screenshot capture before it can be fused with visual-model candidates or the current Accessibility snapshot. Reject stale or cross-window OCR geometry even when the pixel dimensions happen to match.

This batch is a provenance and coordinate-integrity improvement. It does not introduce a new OCR model, visual model, Android action path, or dependency.

## External source files read

### PaddlePaddle/PaddleOCR

Repository: https://github.com/PaddlePaddle/PaddleOCR

- `deploy/ppocr-android/ppocr-sdk/src/main/java/com/paddle/ocr/engine/DetectionEngine.kt`
- `deploy/ppocr-android/ppocr-sdk/src/main/java/com/paddle/ocr/engine/RecognitionEngine.kt`
- `deploy/ppocr-android/ppocr-sdk/src/main/java/com/paddle/ocr/postprocess/DBPostProcessor.kt`
- `deploy/ppocr-android/ppocr-sdk/src/main/java/com/paddle/ocr/postprocess/CTCDecoder.kt`
- `deploy/ppocr-android/ppocr-sdk/src/main/java/com/paddle/ocr/preprocess/DetPreprocessor.kt`
- `deploy/ppocr-android/ppocr-sdk/src/main/java/com/paddle/ocr/model/OCRBox.kt`
- `LICENSE` (Apache-2.0)

Findings used:
- Detection postprocessing explicitly rescales detector-map coordinates back to the original input image dimensions.
- OCR boxes are represented as four image-space points; the implementation preserves original image dimensions through preprocessing/postprocessing.
- The Android sample has OpenCV and ONNX Runtime implementation dependencies that are not required for this narrow provenance correction.

### X-PLUG/MobileAgent

Repository: https://github.com/X-PLUG/MobileAgent

- `Mobile-Agent-v2/MobileAgent/text_localization.py`
- `Mobile-Agent-v2/MobileAgent/icon_localization.py`
- `Mobile-Agent-v2/MobileAgent/controller.py`
- `Mobile-Agent-v2/MobileAgent/crop.py`
- `LICENSE` (MIT)

Findings used:
- Text localization returns pixel coordinates associated with the source screenshot; polygon ordering and crop geometry are explicit.
- Icon localization normalizes detector output against the exact image width and height before converting boxes to pixels.
- The ADB controller is a separate device-control path and is not suitable for SAHAB's in-process, approval-gated Android execution model.

## SAHAB files inspected

- `AGENTS.md`
- `ScreenVisionGeometry.kt`
- `ScreenVisionPreprocessing.kt`
- `ScreenVisionDecoder.kt`
- `ScreenSemanticSnapshot.kt`
- `AccessibilityScreenSnapshotReader.kt`
- `ScreenPerceptionFusion.kt`
- `SahabVisionAgent.kt`
- `ScreenOcrEngine.kt`
- `ScreenMlKitLatinOcrEngine.kt`
- `ArabicOcrEngine.kt`
- `OcrRecognition.kt`
- `ScreenTextFusion.kt`
- `AccessibilityOcrTargetMapper.kt`
- `ScreenPerceptionFusionTest.kt`
- `ScreenVisionGeometryTest.kt`
- `build.gradle.kts`

## Migration map

| Source / concept | SAHAB decision |
|---|---|
| PaddleOCR original-image coordinate restoration | Preserve as a design constraint; validate every OCR result against the exact bitmap dimensions before geometry is accepted. |
| PaddleOCR quadrilateral boxes and image-space semantics | Retain SAHAB's existing axis-aligned `OcrBounds` / `OcrWord` contract; no PaddleOCR geometry or inference engine was copied. |
| MobileAgent source-image pixel coordinates | Adapted as a strict requirement that OCR coordinates remain tied to one immutable capture identity and image size. |
| MobileAgent ADB/controller and Python/OpenCV/CLIP execution | Excluded; not compatible with SAHAB's native Android service, Kotlin, privacy, and action-verification boundaries. |
| Existing SAHAB OCR and fusion | Retained; added a capture identity gate before OCR boxes participate in fusion. |

No upstream source code was copied into SAHAB. No new dependency was added.

## Implementation

Added:
- `ScreenOcrFramePolicy.kt`
- `ScreenOcrFramePolicyTest.kt`
- `ScreenOcrWordGeometryPolicy.kt`
- `ScreenOcrWordGeometryPolicyTest.kt`

Updated:
- `ScreenOcrEngine.kt`
- `SahabVisionAgent.kt`
- `ScreenPerceptionFusion.kt`
- `ScreenPerceptionFusionTest.kt`

The new `ScreenOcrFrameIdentity` binds OCR output to:
- package name,
- snapshot capture timestamp,
- Accessibility interaction generation,
- sorted application-window IDs,
- screenshot width and height.

The live vision agent creates the identity for the same screenshot bitmap passed to the OCR pipeline. The fusion layer now accepts a `ScreenOcrFrame`, not a detached `OcrResult`, and validates it against the current snapshot, generation and image geometry before reading word boxes.

The policy rejects:
- another package or capture timestamp,
- another interaction generation or window set,
- invalid identity metadata,
- screenshot/result dimension mismatch,
- failed OCR results.

Within an otherwise valid frame, malformed individual word boxes and non-finite/out-of-range confidence values are filtered rather than allowed to corrupt geometry. The word count remains bounded by `OcrResult.MAX_WORDS`.

The parallel OCR merger now reports the dimensions of the actual source bitmap, not the maximum dimensions claimed by its two OCR backends. A backend result contributes neither text nor coordinates unless its reported image dimensions match the source bitmap; individual boxes outside the image or with invalid confidence are filtered.

The existing safety boundary remains unchanged: OCR and visual evidence do not authorize actions; only a freshly matched, visible Accessibility node can provide actionable grounding.

## Verification

- TDD RED: compiled the new test fixture before the production policy existed. Compilation failed with the expected unresolved `ScreenOcrFrame`, `ScreenOcrFrameIdentity`, and `ScreenOcrFramePolicy` symbols.
- TDD GREEN: standalone Kotlin/JDK harnesses compiled the pure policies against local domain/JUnit stubs and mirrored the repository test cases: capture identity **6 passed, 0 failed**; backend source-image geometry **3 passed, 0 failed**. The repository's Gradle/JUnit test sources themselves were not executed.
- The harness used local lightweight JUnit/domain stubs. It is not the Android Gradle/JUnit project test task.
- Gradle unit tests were not run because Gradle and the Android SDK are unavailable in this execution environment.
- No build, lint, APK, GitHub Actions, install, or device check was run.

## Remaining verification / limitations

- Android/Gradle compilation and the complete project test suite still need to run in a Gradle- and Android-SDK-capable environment.
- Runtime screenshot/OCR callback timing and OEM Accessibility window-ID behavior have not been device-validated.
- The capture identity is process-local metadata; it is not persisted and is not intended as a globally stable window identifier.
- No claim is made that the NAV_001 model artifact is installed or available.
