# OCR-to-Accessibility Semantic Matching Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Associate OCR lines with the correct live Accessibility element only when text, geometry, and application-window identity agree.

**Architecture:** Add a pure Kotlin evidence matcher and make screen perception fusion consume its exact element/window association. Keep ambiguous or unmatched OCR separate and non-actionable.

**Tech Stack:** Kotlin, existing SAHAB OCR/Accessibility models, JUnit 4 test source, standalone Kotlin/JDK harness where Gradle/Android SDK are unavailable.

**Spec:** `docs/superpowers/specs/2026-12-31-ocr-accessibility-semantic-matching-design.md`

## Global Constraints

- No new dependencies.
- No external speech or inference SDK.
- OCR/visual evidence never authorizes Android actions.
- Do not persist screen text or OCR evidence.
- No build, lint, APK, Actions, installation, or device checks without separate authorization.
- Official Gradle tests are required before merge; if unavailable, keep PR open.

## Review Focus

- Repeated labels across multiple active application windows must not be assigned to an arbitrary window.
- A spatially overlapping but textually different OCR line must remain separate.
- A near-tied alternative in a third window must be detected even when a same-window candidate ranks second.
- Multiple OCR lines inside one large container must not silently disappear after one line is matched.
- Missing window descriptors must fail closed for OCR-to-Accessibility association without removing existing non-OCR Accessibility evidence.
- Reused local element IDs across windows must be namespaced; broad visual regions containing several controls must not ground to the first element.
- Invalid/out-of-frame OCR boxes and non-finite confidence must not create screen evidence.

---

### Task 1: Add the OCR-to-Accessibility matcher

**Files:**
- Create: `app/src/main/java/com/sahab/assistant/OcrAccessibilityEvidenceMatcher.kt`
- Test: `app/src/test/java/com/sahab/assistant/OcrAccessibilityEvidenceMatcherTest.kt`

**Interfaces:**
- Consumes: `OcrLine`, `NormalizedScreenRect`, `ScreenSemanticSnapshot`, `ScreenImageGeometry`.
- Produces: `OcrAccessibilityEvidenceMatcher.Match(elementId, windowId, score, textSimilarity, geometryCoverage)` or null.

- [x] Write tests for Arabic normalization, text mismatch, distant geometry, foreign/inactive windows, cross-window ambiguity, password/invisible/unknown-window nodes, confidence/invalid geometry, and a near-tied third-window candidate.
- [x] Verify RED before implementation (unresolved matcher; later ambiguity regression failed against the earlier matcher).
- [x] Implement bounded candidate filtering, normalized text similarity, geometry coverage, and ambiguity rejection.
- [x] Verify GREEN with the standalone Kotlin/JDK harness: 9/9 mirrored cases.

### Task 2: Integrate matching into perception fusion

**Files:**
- Modify: `app/src/main/java/com/sahab/assistant/ScreenPerceptionFusion.kt`
- Test: `app/src/test/java/com/sahab/assistant/ScreenPerceptionFusionTest.kt`

**Interfaces:**
- Consumes: Task 1 matcher.
- Produces: OCR evidence attached only to the same matched Accessibility element; unmatched OCR remains an OCR-only region.

- [x] Write integration tests for matching text, mismatched text, foreign/inactive windows, indistinguishable active windows, same-window ambiguity, broad visual regions, window-qualified IDs, malformed OCR geometry, missing window descriptors, and preserving additional OCR lines in one container.
- [x] Verify RED against the prior fusion implementation: the initial 4/4 integration cases failed; subsequent regressions for additional lines, window identity, broad regions, and malformed OCR also failed before their respective fixes.
- [x] Integrate strict window filtering and exact element-ID association.
- [x] Verify GREEN with standalone Kotlin/JDK harness: 11/11 mirrored cases.

### Task 3: Document and review

**Files:**
- Create: `docs/SAHAB_UNIVERSAL_AGENT_CORE_PHASE_02_BATCH_04.md`
- Create: this implementation plan and the design document.

- [x] Record exact external files read and migration decisions.
- [x] Inspect the complete branch diff and all changed source/test files (self-review; no independent reviewer tool available).
- [x] Create PR; keep it open because official Gradle tests cannot run.

## Verification Record

- Local compiler: Kotlin 1.9.0, JRE 21.
- Gradle and Android SDK are unavailable in this environment.
- Standalone matcher harness: 9 passed, 0 failed.
- Standalone fusion harness: 11 passed, 0 failed.
- These harnesses use lightweight local domain/JUnit stubs and mirror the focused test cases; they are not the repository's Gradle/JUnit suite.
- No Android build, lint, APK, GitHub Actions, installation, or device validation.
