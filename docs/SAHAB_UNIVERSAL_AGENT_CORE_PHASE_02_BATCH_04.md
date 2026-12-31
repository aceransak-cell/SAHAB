# SAHAB Phase 02 — Batch 04: OCR / Accessibility Semantic Matching

## Scope

Associate OCR lines with the correct live Accessibility element only when text similarity, geometry and application-window identity agree. Prevent spatial overlap alone from attaching text to the wrong control or window. Preserve unmatched OCR as non-actionable evidence and retain distinct lines inside large Accessibility containers.

## External source files actually read

### PaddlePaddle/PaddleOCR

Repository: https://github.com/PaddlePaddle/PaddleOCR

- `deploy/ppocr-android/ppocr-sdk/src/main/java/com/paddle/ocr/engine/DetectionEngine.kt`
- `deploy/ppocr-android/ppocr-sdk/src/main/java/com/paddle/ocr/postprocess/DBPostProcessor.kt`
- `deploy/ppocr-android/ppocr-sdk/src/main/java/com/paddle/ocr/model/OCRBox.kt`
- `LICENSE` (Apache License 2.0)

Findings used:
- Detection postprocessing scales candidate geometry back to original input image dimensions.
- OCR boxes preserve four-point image-space geometry.
- These source files demonstrate original-image coordinate restoration, but SAHAB retains its existing OCR engine and axis-aligned `OcrBounds` model.

### X-PLUG/MobileAgent

Repository: https://github.com/X-PLUG/MobileAgent

- `Mobile-Agent-v2/MobileAgent/text_localization.py`
- `Mobile-Agent-v2/MobileAgent/icon_localization.py`
- `Mobile-Agent-v2/MobileAgent/controller.py`
- `LICENSE` (MIT)

Findings used:
- Text localization associates recognized text with screenshot-space polygons and coordinates.
- Icon localization explicitly converts normalized boxes using the source image width and height.
- The ADB controller performs device actions through shell commands; it is not suitable for SAHAB's in-process, approval-gated Android execution model and was excluded.

No upstream code was copied into SAHAB. No dependency was added.

## SAHAB files inspected

- `AGENTS.md`
- `ScreenPerceptionFusion.kt`
- `ScreenSemanticSnapshot.kt`
- `AccessibilityScreenSnapshotReader.kt`
- `ScreenVisionGeometry.kt`
- `OcrRecognition.kt`
- `ArabicTextNormalizer.kt`
- `ScreenTextFusion.kt`
- `AccessibilityOcrTargetMapper.kt`
- `ScreenVisionInterpretation.kt`
- `ScreenPerceptionFusionTest.kt`
- `ScreenTextFusionTest.kt`
- `ScreenSemanticSnapshotTest.kt`
- `AccessibilityWindowRootPolicyTest.kt`

## Migration map

| External concept | SAHAB decision |
|---|---|
| PaddleOCR restoration to original image dimensions | Retain as a coordinate-integrity invariant; fusion requires OCR image dimensions to equal the screenshot geometry. |
| PaddleOCR quadrilateral OCR boxes | Excluded from this batch; keep the existing `OcrBounds` and `OcrLine` contracts. |
| MobileAgent screenshot-space text and icon localization | Adapt the source-image coordinate principle and combine it with SAHAB's normalized display geometry. |
| MobileAgent Python/ADB controller | Excluded; SAHAB continues using its existing native Accessibility execution and verification path. |
| Existing ArabicTextNormalizer | Reused for matching only; original OCR text remains unchanged for captions. |
| Existing Accessibility window descriptors and element window IDs | Reused to require a known active/focused application window belonging to the snapshot's primary package. |

## Implementation

Added:
- `app/src/main/java/com/sahab/assistant/OcrAccessibilityEvidenceMatcher.kt`
- `app/src/test/java/com/sahab/assistant/OcrAccessibilityEvidenceMatcherTest.kt`

Updated:
- `app/src/main/java/com/sahab/assistant/ScreenPerceptionFusion.kt`
- `app/src/test/java/com/sahab/assistant/ScreenPerceptionFusionTest.kt`

Added design/plan records:
- `docs/superpowers/specs/2026-12-31-ocr-accessibility-semantic-matching-design.md`
- `docs/superpowers/plans/2026-12-31-ocr-accessibility-semantic-matching.md`

The matcher:
- Requires OCR confidence >= 65.
- Requires normalized text similarity >= 0.78.
- Requires intersection coverage of at least 0.55 relative to the smaller region.
- Scores candidates as 0.65 × text similarity + 0.35 × geometry coverage.
- Considers only visible, non-password elements with a known window ID in an active/focused window whose package matches the snapshot's primary package.
- Rejects near-tied candidates across different windows (score margin < 0.12).
- Rejects near-identical same-window candidates when score margin < 0.025 and area ratio >= 0.85.
- Checks the best alternative from another window independently of same-window ranking, so a same-window second-place candidate cannot hide a close alternative in a third window.
- Returns both element ID and window ID. Fused Accessibility identities are namespaced as `<windowId>/<elementId>`, because each separately captured window may reuse local IDs such as `n0.1`. Visual-to-Accessibility grounding uses IoU >= 0.35, not smaller-box coverage, so a broad detector region cannot arbitrarily select one of several contained controls.
- Bounds examined Accessibility elements to 2,500 and rejects raw OCR/Accessibility labels longer than 128 characters before similarity matching; edit-distance comparisons are also capped at 128 characters.

Fusion:
- Requires OCR image dimensions to equal the screenshot geometry dimensions.
- Attaches OCR to an Accessibility-backed region only when the matcher identifies that exact element ID.
- Keeps a spatially overlapping but textually mismatched OCR line separate.
- Filters Accessibility elements to active/focused windows from the primary package when window descriptors exist.
- Uses IoU >= 0.35 for visual-region-to-Accessibility grounding, and rejects close same-window or cross-window alternatives. This prevents a large visual region containing multiple controls from grounding to whichever control happens to appear first.
- Keeps legacy Accessibility evidence when the OEM fallback provides no window descriptors, but the OCR-to-Accessibility matcher fails closed in that case.
- Preserves additional OCR lines in a large container as separate OCR-only regions when they were not selected as the container's primary OCR match.
- Filters non-finite confidence, invalid/out-of-image word boxes, and excessive OCR word counts before line grouping.
- Does not change the action-authority boundary: OCR/visual evidence alone cannot authorize an Accessibility action.

## Verification

- Matcher TDD RED: the new tests first failed with unresolved matcher symbols. A later regression test for a near-tied third-window candidate failed against the earlier matcher.
- Matcher TDD GREEN: standalone Kotlin/JDK harness mirrored **9 focused cases: 9 passed, 0 failed**.
- Fusion TDD RED: the initial **4 focused integration cases failed** against the prior fusion behavior. Additional regressions for window-qualified identity, visual ambiguity, broad regions, malformed OCR, missing window descriptors, and multi-line containers also exposed failures before their fixes.
- Fusion TDD GREEN: standalone Kotlin/JDK harness mirrored **11 focused cases: 11 passed, 0 failed**.
- Harnesses use lightweight local domain/JUnit stubs; they are not the repository's Gradle/JUnit test suite.
- Gradle is unavailable and `ANDROID_HOME` / `ANDROID_SDK_ROOT` are unset, so official Gradle unit tests could not run.
- No build, lint, APK, GitHub Actions, installation, or device check was run.

## Remaining verification / limitations

- Official Gradle/JUnit tests and Android compilation remain required before merge.
- OEM multi-window ordering and runtime screenshot/OCR synchronization have not been device-validated.
- The matcher uses the snapshot's current Accessibility window descriptors; it does not persist or infer window ownership for OCR-only text.
- The source-level review is self-review only; no independent reviewer/subagent tool was available.
