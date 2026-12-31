# Plan: Semantic screen candidate resolution

- Date: 2026-12-31
- Branch: `phase-01/batch-15-semantic-screen-candidates`
- Base: `194b0accb213becdbac4076550dde26747442453`

## Goal

Add a bounded, deterministic, read-only resolver that ranks actionable elements in a fresh SAHAB screen snapshot against an explicit user-supplied target. It must fail closed on incomplete snapshots, sensitive password nodes, disabled/hidden/non-actionable elements, and close competing candidates.

## Scope and constraints

- Reuse the existing `ScreenSemanticSnapshot` and `ArabicTextNormalizer`; do not add dependencies.
- Candidate scoring may inspect label, hint, state description, resource ID, role, and class name.
- A candidate is not an authorization to act. Existing approval, fresh-context, live-node resolution, and postcondition verification remain mandatory.
- Do not persist screen text, candidate labels, or target text.
- Do not add a vision model or claim pixel-level icon recognition in this batch. This batch is the semantic candidate-resolution layer preceding visual proposal/fusion work.

## External source review

- `X-PLUG/MobileAgent`: `icon_localization.py`, `text_localization.py`, `controller.py`, `crop.py`, and `LICENSE`.
- `openatx/uiautomator2`: `AccessibilityNodeInfoHelper.java`, `AccessibilityNodeInfoDumper.java`, `Selector.java`, and `LICENSE`.

## Migration decisions

- Adapt the multi-attribute selector concept from uiautomator2 into a small Kotlin scorer over SAHAB's immutable snapshot fields.
- Adapt the MobileAgent distinction between OCR/text evidence and icon/geometry proposals as a design reference; this batch uses existing semantic metadata only.
- Exclude Python/PyTorch/GroundingDINO/CLIP/OpenCV runtime, ADB shell controller, instrumentation server, and external device dispatch code.
- Preserve SAHAB's own window identity, privacy, explicit approval, and verified action boundaries.

## Tasks

1. Add tests first for exact-vs-partial ranking, Arabic normalization, equal-score ambiguity, disabled/password exclusion, truncated-snapshot rejection, resource-ID matching, unknown icon rejection, near-score ambiguity, hidden/non-actionable/invalid/off-display exclusion, blank-query rejection, and bounded output.
2. Run the tests before production code and confirm the expected missing-resolver failure.
3. Add `ScreenElementCandidateResolver.kt` with score threshold 70, minimum winner margin 12, and maximum 5 candidates.
4. Run the targeted tests again; then inspect the full branch diff and update batch documentation.

## Verification

- Targeted unit tests are authorized per branch.
- The current environment has Kotlin/JDK but no Gradle or Android SDK. A standalone Kotlin harness can verify pure logic, but it is not the Android Gradle test suite.
- Do not run build, lint, APK, Actions, installation, or device checks without separate authorization.
- If the required Gradle suite cannot run, keep the PR open and do not merge.

## Review focus

- A truncated snapshot must never produce a unique match.
- Two near-equal candidates must not expose a selected element.
- Password, disabled, hidden, invalid-bounds, and non-actionable elements must never become candidates.
- The resolver must never invoke Android actions or persist target/screen text.
