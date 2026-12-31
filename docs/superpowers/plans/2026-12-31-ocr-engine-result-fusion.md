# OCR Engine Result Fusion Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Normalize and validate dual-engine OCR words in the actual bitmap coordinate frame before deduplication and downstream use.

**Architecture:** Add a pure Kotlin fusion policy; keep `ScreenOcrEngine` responsible for running the recognizers and delegating their results. The policy owns geometry normalization, confidence validation, duplicate suppression, text merging, and bounded output.

**Tech Stack:** Kotlin standard library; existing `OcrResult`, `OcrWord`, `OcrBounds`, `ScreenTextFusion`.

**Spec:** docs/superpowers/specs/2026-12-31-ocr-engine-result-fusion-design.md

## Global Constraints
- Keep the existing public `ScreenOcrEngine.recognize` callback contract.
- Output no more than `OcrResult.MAX_WORDS` words.
- Use the actual source bitmap width and height as the canonical coordinate frame.
- No new dependencies, models, network calls, persistence, or diagnostics.
- OCR evidence never authorizes or dispatches an action.

## Review Focus
- A recognizer returning zero dimensions must not contribute ungrounded geometry.
- Negative or overflowing bounds must not wrap into valid coordinates.
- A zero confidence word is valid data; NaN and infinity are not.
- Same labels at distinct positions must survive deduplication.
- One failed engine must not erase the other engine's successful text or words.

---

### Task 1: Pure dual-engine fusion policy

**Files:**
- Create: `app/src/main/java/com/sahab/assistant/OcrEngineResultFusion.kt`
- Modify: `app/src/main/java/com/sahab/assistant/ScreenOcrEngine.kt`
- Test: `app/src/test/java/com/sahab/assistant/OcrEngineResultFusionTest.kt`

**Interfaces:**
- `OcrEngineResultFusion.combine(multilingual: OcrResult, latin: OcrResult, imageWidth: Int, imageHeight: Int): OcrResult`
- `ScreenOcrEngine` captures the bitmap dimensions before dispatch and delegates the two completed results to this policy.

- [x] Step 1: Add focused tests for dimension scaling, clipping, invalid confidence, duplicate overlap, repeated distinct labels, different overlapping text, output cap, successful fallback, both-engine failure, and confidence fallback when geometry is absent.
- [x] Step 2: Run tests and confirm they fail because the policy is absent.
- [x] Step 3: Implement the pure fusion policy and wire `ScreenOcrEngine` to it.
- [x] Step 4: Run focused Kotlin/JDK harness and compile the ScreenOcrEngine wiring with stubs.
- [x] Step 5: Review complete diff and document external-source adaptation and verification limits.
- [x] Step 6: Commit and open a PR against main (PR #13).

## Verification
- Focused standalone Kotlin/JDK harness: all named behaviors pass.
- Existing OCR tests are run where the environment permits.
- Do not claim Android Gradle/JUnit or Android compilation unless run.
