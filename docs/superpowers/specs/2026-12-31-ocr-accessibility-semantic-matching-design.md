# OCR-to-Accessibility Semantic Matching — Design

## Intent

Improve SAHAB screen understanding so OCR text is associated with an Accessibility element only when the text, pixel geometry, and owning application window agree. This prevents a spatial overlap alone from attaching the wrong text to a control or crossing application-window boundaries.

## Goals

- Normalize Arabic/Unicode text for matching while retaining original OCR text for display.
- Require both text similarity and geometric overlap.
- Require a known, active or focused application window belonging to the snapshot's primary package.
- Reject password, invisible, unknown-window, foreign-package, low-confidence, and ambiguous matches.
- Preserve unmatched OCR as non-actionable text evidence.
- Preserve distinct OCR lines inside a large Accessibility container.
- Keep OCR and visual evidence descriptive only; no new action authorization.

## Non-goals

- No OCR engine/model replacement.
- No new dependencies or external inference runtime.
- No direct gesture/click execution.
- No persistent screen text, OCR cache, or window identity storage.
- No cross-package matching or inferred ownership of OCR pixels.

## Approaches considered

1. **Geometry-only matching:** low cost, but identical or nearby controls can receive the wrong OCR text. Rejected.
2. **Text-only matching:** ignores position and can match repeated labels elsewhere on the screen. Rejected.
3. **Combined text, geometry, and window identity:** uses normalized text similarity plus overlap coverage, then rejects near-ties across windows. Selected because it addresses all three sources of false association while retaining SAHAB's existing OCR and Accessibility data models.

## Design

A pure Kotlin matcher evaluates OCR lines against bounded visible Accessibility elements. Element identity is window-qualified (`<windowId>/<elementId>`) because Accessibility IDs are local to each captured window. Visual-region grounding uses IoU >= 0.35 and rejects close alternatives across windows or indistinguishable controls within one window. Invalid OCR boxes and non-finite confidence values are filtered before line grouping. It requires OCR confidence of at least 65, normalized text similarity of at least 0.78, and geometry coverage of at least 0.55. Candidate score weights text similarity at 0.65 and geometry coverage at 0.35. Only elements whose window ID belongs to an active/focused window of the snapshot's primary package are eligible. Cross-window near-ties are rejected with a 0.12 score margin; near-identical same-window candidates are rejected when their score gap is below 0.025 and their areas differ by less than 15%.

The fusion layer attaches OCR to an Accessibility-backed region only when the matcher returns that exact element ID. Unmatched OCR remains a separate OCR-only region. When a snapshot has no window descriptors (OEM fallback), legacy Accessibility evidence remains available but OCR-to-Accessibility matching fails closed.

## Constraints

- Kotlin/Android implementation; no dependency changes.
- Preserve the existing action safety boundary.
- Keep all matching in-memory and bounded.
- Test first; official Gradle suite is the acceptance gate.
