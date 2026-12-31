# SAHAB Phase 02 Batch 05 — OCR reading order

## Scope
Replaced backend-iterator-dependent OCR line grouping with deterministic geometry-based grouping for mixed RTL/LTR screen text. The change remains read-only and descriptive; it does not create Accessibility identities or authorize actions.

## External source files read
**PaddlePaddle/PaddleOCR**
- `deploy/ppocr-android/ppocr-sdk/src/main/java/com/paddle/ocr/postprocess/BoxSorter.kt`
- `deploy/ppocr-android/ppocr-sdk/src/main/java/com/paddle/ocr/model/OCRBox.kt`
- `deploy/ppocr-android/ppocr-sdk/src/main/java/com/paddle/ocr/postprocess/DBPostProcessor.kt`
- `LICENSE` (Apache-2.0)

The Paddle sorter provides geometry-based row ordering, but its fixed left-to-right policy is not suitable for Arabic. SAHAB uses its own script-aware ordering. Paddle's OpenCV DB post-processing and Android SDK were not ported.

## SAHAB files read
- `AGENTS.md`
- `app/src/main/java/com/sahab/assistant/OcrRecognition.kt`
- `app/src/main/java/com/sahab/assistant/ScreenOcrEngine.kt`
- `app/src/main/java/com/sahab/assistant/ScreenPerceptionFusion.kt`
- `app/src/main/java/com/sahab/assistant/ScreenSemanticSnapshot.kt`
- `app/src/test/java/com/sahab/assistant/OcrGeometryTest.kt`
- `app/src/test/java/com/sahab/assistant/ScreenPerceptionFusionTest.kt`

## Migration and implementation
- Added pure Kotlin `OcrReadingOrderPolicy`; existing `OcrLineGrouper.group` delegates to it.
- Sorts before applying the 2,000-word bound, so output is independent of OCR backend iteration order.
- Uses Unicode bidi directionality: dominant RTL text (including Arabic) is ordered right-to-left; LTR text is ordered left-to-right.
- Groups words using vertical overlap, center alignment, and a maximum horizontal gap; distant columns remain separate lines.
- Isolates unusually tall word boxes so they cannot bridge neighboring rows.
- Removes only same-normalized-text boxes with at least 0.80 coverage of the smaller box, preferring higher confidence. Repeated words at disjoint positions remain.
- Rejects blank text, invalid/overflowing geometry, non-finite confidence, and confidence outside 0..100.
- Uses running row aggregates and a text-keyed duplicate index to avoid repeatedly sorting every row and scanning unrelated words.
- No upstream code was copied; no dependencies, models, OCR engines, network calls, persistence, or diagnostic logging were added.

## Tests and verification
- TDD RED: compiled the focused test source before adding the policy; compilation failed on the expected unresolved `OcrReadingOrderPolicy` symbols.
- TDD GREEN: standalone Kotlin 1.9.0/JDK 21 harness: **9 passed, 0 failed**.
- Existing OCR integration tests compiled against the changed `OcrLineGrouper` entry point: **4 passed, 0 failed**.
- The standalone harness uses lightweight local JUnit/domain stubs. It is not the Android Gradle/JUnit project suite.
- Gradle and Android SDK are unavailable in this environment; official Gradle tests and Android compilation were not run.
- No build, lint, APK, GitHub Actions, installation, or device checks were run.
- Source-level self-review only; no independent reviewer/subagent capability is available.

## Limitations
- This is line grouping, not paragraph/table/document reconstruction.
- Horizontal-gap and tall-box thresholds are conservative heuristics and may need calibration against real Arabic/English app screenshots.
- Mixed-script line direction uses dominant Unicode bidi direction, with first-strong fallback on ties.
- Android runtime/API compatibility and end-to-end screenshot OCR remain unverified until the official Android build and device checks are run.
