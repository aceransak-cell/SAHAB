# OCR Reading Order Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox syntax for tracking.

**Goal:** Make OCR line grouping deterministic, script-aware, duplicate-resistant, and bounded.

**Architecture:** Add a pure Kotlin policy and keep OcrLineGrouper as the existing entry point. The policy handles validation, deduplication, line clustering, and reading order without Android APIs.

**Tech Stack:** Kotlin standard library; existing OcrWord/OcrLine models and unit tests.

**Spec:** docs/superpowers/specs/2026-12-31-ocr-reading-order-design.md

## Global Constraints
- Preserve the existing OcrLineGrouper API.
- Keep processing bounded by OcrResult.MAX_WORDS (2,000).
- Do not add dependencies or action authorization.
- Test each behavior before implementation.

## Review Focus
- Mixed Arabic and Latin words in one line must use deterministic first-strong/dominant direction behavior.
- Repeated identical words in separate locations must not be deduplicated.
- A tall OCR box must not bridge two nearby rows.
- Dense UI labels in separate columns must not be merged into one line.
- NaN, infinity, and out-of-range confidence must not contaminate line confidence.

---

### Task 1: Reading-order policy

**Files:**
- Create: app/src/main/java/com/sahab/assistant/OcrReadingOrderPolicy.kt
- Modify: app/src/main/java/com/sahab/assistant/OcrRecognition.kt
- Test: app/src/test/java/com/sahab/assistant/OcrReadingOrderPolicyTest.kt

**Interfaces:**
- Consumes: OcrWord, OcrBounds, OcrLine, OcrResult.MAX_WORDS.
- Produces: OcrReadingOrderPolicy.group(words: List<OcrWord>): List<OcrLine>; OcrLineGrouper.group remains unchanged for callers.

- [x] Step 1: Add focused failing tests for Arabic RTL, Latin LTR, row order, duplicate handling, disjoint repeated words, column separation, tall-box isolation, invalid confidence, and deterministic bounded input.
- [x] Step 2: Run the tests and confirm unresolved OcrReadingOrderPolicy references.
- [ ] Step 3: Implement the pure policy and delegate OcrLineGrouper.group to it.
- [ ] Step 4: Run the focused Kotlin harness and inspect all results.
- [ ] Step 5: Review complete diff and document external-source adaptation and verification limits.
- [ ] Step 6: Commit and open a PR against main.

## Expected verification
- Targeted standalone Kotlin/JDK harness passes all 9 behavior tests.
- No claim of Android compilation or official Gradle test execution unless those commands are actually available and run.
