# SAHAB Phase 02 Batch 06 — OCR engine result fusion

## Scope
Hardened the existing parallel ML Kit + Tesseract merge so all retained OCR word geometry is mapped into the actual source bitmap coordinate frame and confidence values are validated before downstream line grouping or target mapping.

## External source files read in full
**PaddlePaddle/PaddleOCR**
- `deploy/ppocr-android/ppocr-sdk/src/main/java/com/paddle/ocr/engine/DetectionEngine.kt`
- `deploy/ppocr-android/ppocr-sdk/src/main/java/com/paddle/ocr/postprocess/BoxSorter.kt`
- `deploy/ppocr-android/ppocr-sdk/src/main/java/com/paddle/ocr/model/OCRBox.kt`
- `LICENSE` (Apache-2.0)

**tesseract-ocr/tesseract**
- `include/tesseract/resultiterator.h`
- `include/tesseract/baseapi.h`
- `LICENSE` (Apache-2.0)

**X-PLUG/MobileAgent**
- `Mobile-Agent-v2/MobileAgent/text_localization.py`
- `LICENSE` (MIT)

### External migration decisions
- Tesseract's ResultIterator documents reading-order iteration for bidirectional scripts; SAHAB continues using its existing Tesseract API and does not add another engine or native bridge.
- PaddleOCR's Android BoxSorter demonstrates geometry-based ordering but hardcodes left-to-right ordering; that behavior is not copied because SAHAB supports Arabic RTL.
- MobileAgent's localization code demonstrates retaining geometry alongside recognized text, but its Python/OpenCV pipeline is not suitable for this Android Kotlin path.
- No upstream code was copied. Only general geometry/provenance principles were adapted. No third-party dependency, model, or runtime was added.

## SAHAB files read
- `AGENTS.md`
- `app/src/main/java/com/sahab/assistant/ScreenOcrEngine.kt`
- `app/src/main/java/com/sahab/assistant/ArabicOcrEngine.kt`
- `app/src/main/java/com/sahab/assistant/ScreenMlKitLatinOcrEngine.kt`
- `app/src/main/java/com/sahab/assistant/OcrRecognition.kt`
- `app/src/main/java/com/sahab/assistant/ScreenTextFusion.kt`
- `app/src/main/java/com/sahab/assistant/ScreenPerceptionFusion.kt`
- `app/src/main/java/com/sahab/assistant/AccessibilityOcrTargetMapper.kt`
- `app/src/main/java/com/sahab/assistant/ScreenTargetMatcher.kt`
- `app/src/main/java/com/sahab/assistant/ScreenVisionGeometry.kt`
- `app/src/test/java/com/sahab/assistant/OcrGeometryTest.kt`

## Files changed
- Added `app/src/main/java/com/sahab/assistant/OcrEngineResultFusion.kt`.
- Updated `app/src/main/java/com/sahab/assistant/ScreenOcrEngine.kt` to capture the bitmap dimensions before the Tesseract path consumes/recycles the bitmap, and delegate all dual-engine and single-engine fallback results to the pure fusion policy.
- Added `app/src/test/java/com/sahab/assistant/OcrEngineResultFusionTest.kt`.
- Added this report, the design spec, and the implementation plan.

## Behavior
- Every word's source dimensions must be positive; words with unknown coordinate frames contribute text but not geometry.
- Partially out-of-frame boxes are clipped; fully out-of-frame or invalid boxes are rejected.
- Bounds are mapped using floor/ceil into the actual input bitmap dimensions; output dimensions are always the canonical bitmap dimensions.
- Non-finite confidence and values outside 0..100 are rejected; a legitimate 0 confidence remains valid.
- Duplicate suppression requires normalized text equality and at least 0.80 coverage of the smaller box. The higher-confidence observation wins; equal-confidence ties are deterministic and multilingual-first.
- Different labels in overlapping boxes and identical labels at separate screen positions are preserved.
- Output is capped at `OcrResult.MAX_WORDS` (2,000).
- Mean confidence includes all retained word scores; without geometry it falls back to positive valid engine means.
- One successful engine remains usable if the other fails. If both fail with blank error messages, a generic failure is returned.
- No changes to Accessibility authorization, target resolution, action dispatch, bitmap ownership, or engine scheduling.

## TDD and verification
- Initial RED: before the fusion policy existed, the focused compile probe failed on the expected unresolved `OcrEngineResultFusion` symbol.
- Additional regression RED: a pre-fix local policy variant failed the deterministic equal-confidence tie-break, empty-engine-confidence fallback, and blank-failure-message cases (3 expected failures).
- Final GREEN: standalone Kotlin 1.9.0/JDK 21 harness **16 passed, 0 failed**.
- The harness compiled the policy against local domain/JUnit-compatible stubs and the actual `ArabicTextNormalizer` and `ScreenTextFusion` implementations.
- `ScreenOcrEngine` syntax was separately compiled against lightweight Android/engine stubs: exit 0. Warnings were limited to unused parameters in those stubs.
- This is not the Android Gradle/JUnit project suite. Gradle is unavailable and `ANDROID_HOME`/`ANDROID_SDK_ROOT` are unset.
- No official Gradle tests, Android build, lint, APK, GitHub Actions, installation, or device checks were run.
- Source-level self-review only; no independent reviewer/subagent capability is available.

## Remaining limitations
- Runtime coordinate behavior still needs validation with real ML Kit and Tesseract outputs on devices, including resized/rotated screenshots.
- Duplicate overlap threshold is a conservative heuristic; real screenshots may justify calibration.
- The existing text-only merge remains capped at 200 lines and retains its prior normalization behavior.
