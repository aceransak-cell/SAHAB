# OCR Clickable Target Ambiguity Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Prevent OCR lines from being mapped to the wrong clickable Accessibility node when bounds overlap or candidate traversal is incomplete.

**Architecture:** Add a pure Kotlin candidate-selection policy and integrate it into the existing Android mapper. Node paths distinguish candidates; the policy chooses a unique smallest containing rectangle or rejects ambiguity.

**Tech Stack:** Kotlin standard library; existing `OcrBounds`, `DisplayMetrics`, `AccessibilityNodeInfo`, `ScreenTargetMatcher`.

**Spec:** docs/superpowers/specs/2026-12-31-ocr-clickable-target-ambiguity-design.md

## Global Constraints
- No direct OCR-coordinate tapping.
- Preserve the existing ScreenTargetMatcher and live-node revalidation.
- Candidate cap is 400; tree depth cap remains 30.
- Density must be finite and in 0.5..10; OCR mean confidence 35..100; line confidence 72..100.
- No new dependencies, permissions, persistence, or diagnostic text logging.

## Review Focus
- Two equal-area overlapping clickable nodes must be rejected.
- Nested parent/child nodes with distinct bounds must select only the unique smallest container.
- Identical bounds with distinct node identities must remain ambiguous.
- A truncated candidate collection must not silently produce a selection.
- Invalid metrics or non-finite confidence must fail closed.

---

### Task 1: Pure clickable-candidate policy

**Files:**
- Create: `app/src/main/java/com/sahab/assistant/OcrClickableTargetPolicy.kt`
- Test: `app/src/test/java/com/sahab/assistant/OcrClickableTargetPolicyTest.kt`

**Interface:**
- `OcrClickableTargetPolicy.selectContainingCenter(candidates: List<OcrClickableTargetCandidate>, x: Int, y: Int): String?`

- [ ] Step 1: Add failing tests for unique smallest container, equal-area ambiguity, same-bounds distinct identities, hidden/disabled/password rejection, invalid geometry, blank identity, candidate cap, and conflicting duplicate identities.
- [ ] Step 2: Run tests and confirm they fail because the policy is absent.
- [ ] Step 3: Implement the pure policy.
- [ ] Step 4: Run focused Kotlin/JDK harness.

### Task 2: Integrate with AccessibilityOcrTargetMapper

**Files:**
- Modify: `app/src/main/java/com/sahab/assistant/AccessibilityOcrTargetMapper.kt`
- Test: `app/src/test/java/com/sahab/assistant/OcrClickableTargetPolicyTest.kt`

**Interfaces:**
- The mapper assigns a unique root-to-child-index path to every collected clickable node.
- The policy receives candidate paths, copied bounds, and live visible/enabled/password state.

- [ ] Step 1: Add failing policy tests for ambiguous equal-area targets and cap overflow.
- [ ] Step 2: Integrate metrics validation, finite confidence checks, overflow-safe center mapping, path identity, and fail-closed traversal truncation.
- [ ] Step 3: Run focused Kotlin/JDK harness and compile mapper with Android stubs if feasible.
- [ ] Step 4: Review full diff and document external-source migration.
- [ ] Step 5: Open PR against main.

## Verification
- Standalone Kotlin/JDK harness covers all policy cases.
- Android mapper compilation may be checked with local Android stubs, but is not equivalent to Android Gradle compilation.
- Do not claim official Android tests/build without running them.
