# SAHAB — Phase 02, Batch 01: Semantic Screen Candidate Resolution

Date: 2026-12-31  
Branch: `phase-01/batch-15-semantic-screen-candidates`  
Base: `194b0accb213becdbac4076550dde26747442453`

## Scope

This is the first bounded increment of Phase 02 (advanced visual understanding). It adds a deterministic semantic candidate-ranking layer over SAHAB's existing immutable Accessibility screen snapshot. It does **not** claim general image recognition or pixel-level icon detection; those are separate follow-up batches requiring model/data evaluation.

## External source files actually read

### X-PLUG/MobileAgent

- `Mobile-Agent-v2/MobileAgent/icon_localization.py`
- `Mobile-Agent-v2/MobileAgent/text_localization.py`
- `Mobile-Agent-v2/MobileAgent/controller.py`
- `Mobile-Agent-v2/MobileAgent/crop.py`
- `LICENSE`

The inspected code uses GroundingDINO box proposals and IoU filtering for icon grounding, OCR polygon localization for text, and an ADB shell controller. The MIT license was read. No Python implementation or ADB controller was copied into SAHAB.

### openatx/uiautomator2

- `server/app/src/main/java/com/github/uiautomator2/stub/AccessibilityNodeInfoHelper.java`
- `server/app/src/main/java/com/github/uiautomator2/stub/AccessibilityNodeInfoDumper.java`
- `server/app/src/main/java/com/github/uiautomator2/stub/Selector.java`
- `LICENSE`

The inspected code provides multi-attribute selectors, visible-bounds clipping, window metadata, and handling for unlabeled clickable controls. The MIT license was read. The instrumentation server and device-control stack were not copied.

## SAHAB files read and compared

- `AGENTS.md`
- `ScreenSemanticSnapshot.kt`
- `AccessibilityScreenSnapshotReader.kt`
- `ScreenBoundsClipper.kt`
- `ArabicTextNormalizer.kt`
- `AccessibilityNodeQueries.kt`
- `SahabDeviceAgent.kt`
- `ScreenSemanticSnapshotTest.kt`
- `ScreenBoundsClipperTest.kt`
- `SahabDeviceAgentTest.kt`
- `app/build.gradle.kts`

## Implementation

Added:

- `app/src/main/java/com/sahab/assistant/ScreenElementCandidateResolver.kt`
- `app/src/test/java/com/sahab/assistant/ScreenElementCandidateResolverTest.kt`

The resolver:

- Scores exact/partial evidence from label, hint, state description, resource ID, role, and class name.
- Uses SAHAB's Arabic matching normalization; original text is not rewritten or persisted.
- Considers only visible, enabled, actionable elements with valid clipped bounds.
- Excludes password elements.
- Rejects incomplete/truncated snapshots as `INCOMPLETE`.
- Returns up to five deterministically ordered candidates.
- Returns `AMBIGUOUS` when the two leading scores are less than 12 points apart.
- Exposes a selected element only for `MATCHED`; it never dispatches an action.

Scoring thresholds: minimum candidate score 70; minimum winner margin 12; maximum candidates 5.

## Migration map

- **Adapted:** uiautomator2's multi-attribute selector principle into pure Kotlin weighted matching over SAHAB snapshot fields.
- **Adapted as design reference:** MobileAgent's separation of text localization and icon proposals. Resource IDs and existing semantic metadata can identify some unlabelled controls.
- **Not ported:** GroundingDINO, CLIP, PyTorch, OpenCV/Python runtime, ADB shell controller, uiautomator2 instrumentation server, or external action dispatch.
- **Preserved:** SAHAB's explicit user approval, fresh screen/package/window identity checks, live-node re-resolution, and verified postconditions. A ranked candidate is descriptive evidence only and cannot authorize a click or any other action.
- **No new dependencies** and no screen-text persistence.

## Tests

Eleven tests were added for:

1. Exact label outranks broader partial label.
2. Arabic diacritics and alef forms normalize for matching.
3. Equal top candidates are ambiguous.
4. Disabled and password elements are excluded.
5. Truncated snapshots cannot claim uniqueness.
6. Resource ID can identify an unlabelled actionable control.
7. Unlabelled controls without semantic evidence are not guessed.
8. Candidate output is capped at five and ordered by score.
9. Near-equal label/hint evidence remains ambiguous.
10. Hidden, non-actionable, invalid-bounds, and off-display elements are excluded.
11. Blank queries return no candidates.

## Verification status

- TDD RED: the targeted Kotlin compile failed as expected before the resolver existed, with unresolved `ScreenElementCandidateResolver` and status symbols.
- TDD GREEN: a standalone Kotlin harness compiled the pure resolver logic and ran the eleven targeted test methods: **11 passed, 0 failed**.\n- A regression case for a valid-looking rectangle outside the captured display failed before the display-intersection guard was added, then passed after the guard (RED → GREEN).
- This is not a Gradle/Android unit-test run. The current environment has no Gradle installation or Android SDK; therefore the full project test suite remains unverified.
- No build, lint, APK, GitHub Actions, installation, or device test was run.
- No independent reviewer/subagent was available; final review is a source-level self-review only.
- The branch must remain unmerged until the project Gradle test suite is run in an environment with the Android toolchain.

## Next Phase 02 increments

- Batch 02: evaluate and integrate visual-region proposals using the existing ONNX model path where possible; first inspect model manifests, labels, and per-class evidence.
- Batch 03: fuse OCR text boxes with Accessibility geometry, retaining coordinate and window identity.
- Batch 04: evaluate general photo/object understanding separately from live-screen interaction.
- Batch 05: benchmark accuracy, latency, memory, and thermal impact on supported devices before enabling additional models.
