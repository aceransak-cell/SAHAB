# OCR Reading Order and Line Isolation Design

## Intent
Make screen OCR text deterministic and readable across Arabic RTL and Latin/Cyrillic LTR content while preventing duplicate backend boxes, distant columns, and unusually tall boxes from corrupting line grouping.

## Goals
- Sort words by screen geometry, not OCR backend iteration order.
- Use Unicode script evidence to choose RTL or LTR order.
- Group words only when vertical alignment and horizontal proximity support one line.
- Suppress near-identical, highly overlapping duplicate boxes while preserving repeated words at distinct locations.
- Reject invalid confidence values and bound work by the existing 2,000-word limit.
- Keep OCR descriptive only; this does not authorize or dispatch actions.

## Non-goals
- Paragraph, table, or multi-column document reconstruction.
- Semantic merging of separate screen labels or controls.
- Changing OCR engines, models, or dependencies.
- Changing accessibility identity or action safety policies.

## Approaches
1. Keep iterator order and only sort final lines: rejected because words within a line remain backend-dependent and duplicate detections survive.
2. Adopt PaddleOCR's fixed top-left/left-to-right sort: rejected as-is because SAHAB must preserve Arabic RTL order and mixed-script content.
3. Use bounded geometry clustering, confidence-aware duplicate suppression, and script-aware ordering: selected because it fits the existing OcrWord/OcrLine models without adding dependencies or importing Paddle's OpenCV inference stack.

## Design
A pure Kotlin policy receives at most OcrResult.MAX_WORDS candidate words. It rejects blank/invalid geometry and confidence outside finite 0..100. It deterministically sorts before applying the cap, collapses only same-normalized-text boxes whose intersection covers at least 0.80 of the smaller box (keeping the highest-confidence representative), and groups words using vertical overlap, center alignment, and a bounded horizontal gap. Unusually tall boxes are isolated so they cannot bridge neighboring rows. Words inside each line are ordered using dominant Unicode direction (Arabic RTL; otherwise LTR); lines are ordered top-to-bottom with deterministic horizontal tie-breaking. Existing OcrLineGrouper remains the public call site and delegates to the policy.

## Constraints
- Kotlin 2.0.21 project compatibility; implementation uses Kotlin/JDK standard library only.
- No new dependencies, model files, network access, persistence, or diagnostic text logging.
- OCR output remains non-actionable evidence.
