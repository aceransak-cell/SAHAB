# SAHAB Phase 02 Batch 07 — OCR clickable target ambiguity

## Scope
Hardened the final OCR-to-Accessibility mapping boundary so an OCR line is associated only with one uniquely selected live clickable node. The mapper no longer uses screen bounds alone as node identity or silently chooses the first equal-area container.

## External source files read
**openatx/uiautomator2**
- `server/app/src/main/java/com/github/uiautomator2/stub/AccessibilityNodeInfoHelper.java`
- `server/app/src/main/java/com/github/uiautomator2/stub/AccessibilityNodeInfoDumper.java`
- `LICENSE` (MIT)

The helper documents clipping Accessibility bounds to display/window/scrollable ancestors; the dumper documents window-root traversal and child-index hierarchy. SAHAB already has its own screen/window clipping policy, so no upstream geometry helper or instrumentation server was copied. The child-index path is used only as a per-traversal identity, not as a persistent identifier. No upstream code was copied and no dependency was added.

## SAHAB files read
- `AGENTS.md`
- `app/src/main/java/com/sahab/assistant/AccessibilityOcrTargetMapper.kt`
- `app/src/main/java/com/sahab/assistant/ScreenTargetMatcher.kt`
- `app/src/main/java/com/sahab/assistant/OcrRecognition.kt`
- `app/src/test/java/com/sahab/assistant/ScreenTargetMatcherTest.kt`

## Files changed
- Added `app/src/main/java/com/sahab/assistant/OcrClickableTargetPolicy.kt`.
- Updated `app/src/main/java/com/sahab/assistant/AccessibilityOcrTargetMapper.kt`.
- Added `app/src/test/java/com/sahab/assistant/OcrClickableTargetPolicyTest.kt`.
- Added this report, design spec, and implementation plan.

## Behavior
- Every clickable node gets a unique root-to-child-index path for the current tree traversal; bounds are no longer treated as node identity.
- A pure policy selects the unique smallest clickable rectangle containing the OCR line center. Equal-area ambiguity and distinct nodes with identical bounds return null.
- Hidden, disabled, password, invalid-bound, blank-identity, and conflicting duplicate-identity candidates are rejected.
- Candidate sets larger than 400 fail closed; candidate selection uses one bounded pass rather than repeatedly sorting or grouping the candidates.
- The mapper fails closed if traversal exceeds 400 clickable candidates, 2,000 visited nodes, or depth 30.
- Display width/height must be positive and density finite within 0.5..10.
- OCR mean confidence must be 35..100; each line confidence must be finite and 72..100.
- OCR line bounds must be inside the declared image frame; center mapping uses overflow-safe long/double arithmetic and rejects out-of-display centers.
- Existing ScreenTargetMatcher, live package/visibility/enabled/password checks, exact current-bounds revalidation, and gesture dispatch paths remain in place.
- No direct OCR-coordinate tapping, action authorization, new dependencies, permissions, persistence, network calls, or diagnostics.

## TDD and verification
- RED: focused compile probe before the pure policy existed failed on the expected unresolved `OcrClickableTargetPolicy` symbol.
- The additional display-metric/center-mapping tests were added before those policy methods and the compile probe failed on their unresolved API.
- GREEN: standalone Kotlin 1.9.0/JDK 21 harness **13 passed, 0 failed**.
- Android mapper syntax compiled against lightweight Android/domain stubs: exit 0. Warnings were limited to unused parameters in those stubs.
- The harness exercises the policy's actual decision rules using local domain stubs. It is not the Android Gradle/JUnit project suite.
- Gradle is unavailable and `ANDROID_HOME`/`ANDROID_SDK_ROOT` are unset. Official Gradle tests and Android compilation were not run.
- No Build, Lint, APK, GitHub Actions, installation, or device checks.
- Source-level self-review only; no independent reviewer/subagent capability is available.

## Remaining limitations
- The traversal limits deliberately reject unusually deep/large Accessibility trees; availability may be lower on complex apps.
- Tree paths are ephemeral identities for one resolution only and must never be persisted or reused after a fresh snapshot.
- Device testing is required for OEM-specific Accessibility tree shapes and real OCR-to-node coordinate alignment.
