# GoClick model removal notice

The heavyweight GoClick / Florence-2 visual-grounding integration has been removed from SAHAB.

## Reason

- Its three INT8 ONNX weight files required approximately 303 MB of model downloads.
- Its DJL and Hugging Face tokenizer dependencies added runtime and packaging complexity.
- The project is prioritizing compact on-device perception components.

## Current behavior

- Accessibility remains the primary source for actionable UI elements.
- Existing OCR and screen-perception fusion components remain in place.
- If Accessibility cannot identify a requested target, SAHAB now fails safely instead of downloading a large model or guessing screen coordinates.
- ONNX Runtime remains a dependency for future compact, validated detector models; it is not removed by this change.

## Future replacement policy

Any replacement visual model must be compact, have documented licensing and provenance, include verified model integrity checks, run within measured Android memory and latency budgets, and pass held-out evaluation before it can authorize any action. Visual detections remain hypotheses and must be revalidated against a fresh Accessibility snapshot before interaction.
