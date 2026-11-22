# Sahab 300-Class Visual Recognition Plan

## Status and honesty boundary

The repository now contains a stable 300-class taxonomy and unit tests for its
integrity. This taxonomy is **not a trained 300-class detector**. A class is
considered supported for automatic recognition only after there are licensed
training/evaluation examples, a trained model artifact, per-class metrics,
and device validation. Until then, the existing Accessibility/OCR/GoClick
pipeline remains authoritative and must not pretend that the taxonomy itself
recognizes pixels.

## Taxonomy

There are 12 balanced groups, 25 classes each (300 total):

| Group | Count | Priority | Purpose |
|---|---:|---|---|
| Navigation | 25 | P0 | Back, close, home, menu, search, settings and app-shell controls |
| Communication | 25 | P0 | Calls, chats, contacts, call controls and presence |
| Media | 25 | P1 | Playback, recording, volume, captions and media controls |
| Content actions | 25 | P1 | Save, share, copy, delete, archive, sort and filter |
| Input/forms | 25 | P0 | Text/password fields, switches, checkboxes, pickers and keyboard controls |
| Layout controls | 25 | P1 | Buttons, tabs, cards, dialogs, sheets, lists and progress indicators |
| System/device | 25 | P0 | Connectivity, battery, device settings, permissions and hardware states |
| Browser/web | 25 | P1 | Browser chrome, links, page controls and web consent |
| Commerce/payments | 25 | P1 | Cart, checkout, payment, delivery, refunds and subscriptions |
| Productivity/files | 25 | P1 | Documents, folders, calendar, tasks, reminders and notes |
| Maps/travel | 25 | P1 | Maps, routes, transport, place markers and travel controls |
| Accessibility/feedback | 25 | P0 | Accessibility controls, permission decisions, errors and confirmation states |

P0 means a class is important to the first safe-control release. P1 means
useful breadth after the core control path is stable. Priority does not mean
that an untrained class is currently recognized.

## Recognition architecture

1. **Screen-state gate**
   - Capture one screen snapshot and a fingerprint of the active windows.
   - Stop if the screen changes during capture or inference.
   - Redact sensitive regions before any visual model sees the bitmap.

2. **Cheap semantic pass**
   - Reuse Accessibility nodes, content descriptions, roles, clickability,
     enabled/visible state, bounds and window ownership.
   - Reuse OCR text and text-to-node mapping.
   - This pass is the first choice because it avoids image-model latency.

3. **Visual detector**
   - A compact object detector proposes boxes and one of the 300 taxonomy IDs.
   - Use a small input resolution and quantized ONNX artifact; crop/inspect only
     relevant regions when the first pass is uncertain.
   - Run on-device, on a worker thread, with a bounded inference budget.
   - Do not run a large vision-language model for every ordinary tap.

4. **Semantic grounding fallback**
   - GoClick remains a natural-language point-grounding fallback. It is not
     counted as a 300-class classifier and does not enumerate every icon.
   - A detector class and GoClick point are separate evidence sources.

5. **Evidence fusion and action policy**
   - Match visual boxes against fresh Accessibility elements and current
     window identity.
   - Prefer an actionable Accessibility node over coordinate gestures.
   - Require agreement on target identity, bounds, foreground window and
     unchanged screen fingerprint before an action.
   - If multiple candidates are plausible, evidence conflicts, or the target
     has no safe actionable node, do not tap. Ask for clarification or report
     that the target could not be verified.
   - Never convert a weak visual similarity into a tap.

6. **Post-action verification**
   - Verify the expected state transition after the action.
   - A tap dispatch success is not proof that the intended action occurred.
   - If the expected transition does not happen, stop rather than retrying
     blindly.

## Training data and model policy

- Use only datasets and model weights whose licenses explicitly permit the
  intended training, redistribution and commercial use.
- Keep a provenance record for every source: URL, license, revision, download
  date, transformations and excluded fields.
- Do not assume that a dataset's annotation schema maps directly to these
  300 semantic classes. Build an explicit mapping and mark unmappable labels.
- Include native Android screenshots across vendors, Android versions,
  resolutions, themes, languages, font scales and app families.
- Include icon variants (filled/outlined, light/dark, different colors and
  shapes), but split train/validation/test by app family or source collection
  to reduce screenshot leakage.
- Add hard negatives: visually similar icons with different meanings, disabled
  controls, decorative icons, duplicate-looking controls, and non-clickable
  regions.
- Keep private user screenshots out of training unless the user separately
  gives explicit informed permission. Runtime screenshots remain on-device.

## Quality gates before enabling a class

A class is not marked production-ready merely because it appears in a model
label map. It must have:
- reviewed annotation guidelines and licensed examples;
- held-out evaluation from unseen app families;
- per-class precision, recall and confusion analysis;
- calibration checks for confidence thresholds;
- tests for theme, size, localization and icon variants;
- a safe Accessibility match and stale-screen rejection path;
- latency and memory measurements on representative low-, mid- and
  high-tier Android devices.

The action policy should optimize **precision over coverage**. A missed target
may be explained or retried with a different evidence source; a wrong tap can
send, delete, purchase or expose data. Classes that do not meet the release
gate stay observation-only.

## Speed strategy

- Accessibility/OCR first; detector second; GoClick only when needed.
- Cache model sessions and reusable preprocessing buffers.
- Avoid repeated full-screen inference when the screen fingerprint has not
  changed and the target region is unchanged.
- Use a bounded single-worker queue and cancel stale requests.
- Use quantized ONNX and benchmark actual device latency before selecting the
  final input size or model variant.
- Download model files on demand, verify hashes, install atomically and keep
  the existing non-visual control path available if download or inference fails.

## Metrics to report

Report separately:
- class coverage: number of the 300 classes passing the quality gate;
- per-class precision/recall and confusion pairs;
- target localization quality (IoU / point-in-target);
- false-action rate in end-to-end tests;
- p50/p95 inference latency and peak memory by device tier;
- cold-start download size/time and warm-start latency.

Do not report a single overall accuracy as proof that every class is safe.
Do not claim a zero false-tap rate outside the tested evaluation set.

## Rollout sequence

1. Validate taxonomy IDs, aliases and priority groups (implemented).
2. Add annotation schema, dataset provenance and class-mapping validation.
3. Build a representative pilot dataset for the P0 classes.
4. Train and quantize a compact detector; evaluate on held-out app families.
5. Add a detector adapter that returns typed boxes and class IDs without
   changing the existing safe-tap policy.
6. Run offline tests and device benchmarks; keep unqualified classes disabled.
7. Expand to P1 classes in measured batches until all 300 pass the same gates.
