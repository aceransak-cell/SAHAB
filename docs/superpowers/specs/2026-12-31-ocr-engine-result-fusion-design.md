# OCR Engine Result Fusion Design

## Intent
Harden the existing parallel ML Kit + Tesseract OCR merge so every retained word has finite confidence and geometry in one explicitly known screenshot coordinate frame. The current merge uses coarse 3-pixel coordinate buckets and independently takes the maximum width/height from either result; malformed confidence can pass into downstream line grouping.

## Goals
- Normalize each engine's word bounds into the actual input bitmap dimensions.
- Clip partially out-of-frame words and reject fully out-of-frame or invalid boxes.
- Reject non-finite/out-of-range confidence before results reach line grouping or target mapping.
- Deduplicate only same-normalized-text detections with substantial geometric overlap, preferring higher confidence.
- Preserve repeated labels at separate screen positions and different overlapping text.
- Bound output to OcrResult.MAX_WORDS and preserve successful-engine text fallback.
- Keep OCR descriptive only; no action authorization changes.

## Non-goals
- Change ML Kit or Tesseract engines, models, languages, or dependencies.
- Change Android bitmap ownership or recognition scheduling.
- Add paragraph/layout reconstruction or new OCR logging.
- Alter Accessibility target selection or action dispatch.

## Approaches
1. Keep the current 3-pixel quantized key: rejected because near-by but distinct words can collapse, while duplicate boxes with slightly different dimensions may survive.
2. Reject any result whose dimensions differ from the bitmap: rejected because minor preprocessing/resizing differences can be safely mapped when each engine reports its source dimensions.
3. Normalize each result into the actual bitmap frame, validate, then use confidence-aware overlap deduplication: selected because both engines already report image dimensions and this preserves geometry provenance without adding dependencies.

## Design
Introduce pure Kotlin `OcrEngineResultFusion.combine(multilingual, latin, imageWidth, imageHeight)`. Each successful engine contributes text even if it cannot contribute usable word geometry. Word bounds are clipped to that engine's declared frame, mapped with floor/ceil into the expected bitmap frame, and clipped again. Invalid dimensions, blank text, invalid boxes, and confidence outside finite 0..100 are excluded. Candidates are processed by descending confidence with multilingual-first stable tie-breaking. Duplicate suppression is restricted to identical Arabic-normalized text whose intersection covers at least 0.80 of the smaller box. The final words are deterministically geometry-sorted and capped at 2,000. Mean confidence is calculated from retained words including legitimate zero scores; if there are no words, it falls back to successful engines' valid mean-confidence values. Text merging continues to use ScreenTextFusion.

## Constraints
- Kotlin 2.0.21 compatibility; standard library only.
- No new dependencies, models, network calls, persistence, or diagnostic text logging.
- Keep existing ScreenOcrEngine public callback contract and bitmap lifecycle unchanged.
- OCR remains non-actionable evidence.
