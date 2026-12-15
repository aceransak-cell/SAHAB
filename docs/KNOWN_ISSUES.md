# SAHAB — Known Problems and Unresolved Limitations

**Document type:** User-observed problems and repository-known gaps  
**Baseline reviewed:** `main`, source version `0.43.11`, versionCode `58`  
**Status:** Open — this document records problems; it does not claim they are fixed.  
**Primary purpose:** Give maintainers and contributors a concrete, testable list of failures to reproduce, diagnose, and resolve.

> Important distinction: a capability being present in source code, a roadmap checkbox, or a passing unit test does not prove that it works reliably on a real Android device or across third-party apps. The issues below must remain open until their acceptance criteria are demonstrated.

## Priority summary

| ID | Priority | Problem | Current status |
|---|---|---|---|
| UI-001 | Critical | Screen reading is incomplete or inaccurate | Open; user-observed |
| UI-002 | Critical | Images, icons, and visual controls are not understood reliably | Open; user-observed |
| INPUT-001 | Critical | Text injection often works only after the user taps the input field | Open; user-observed |
| UI-003 | High | Accessibility structure is incomplete or inconsistent between apps | Open; documented platform limitation; needs app matrix |
| INPUT-002 | High | Focus, target identity, and text-entry route are not reliable across app/editor changes | Open; architecture work exists, device qualification outstanding |
| TASK-001 | High | Natural-language task understanding is still constrained by local patterns and known phrases | Open; roadmap gap |
| VERIFY-001 | High | Not every action path has end-to-end, real-device verified outcomes | Open; roadmap gap |
| SPEECH-001 | Medium | Speech recognition quality and offline behavior depend on Android's installed provider | Open; provider/device dependent |
| COMPAT-001 | Medium | App-specific UI changes can break labels, search fields, and media controls | Open; compatibility qualification incomplete |

---

## UI-001 — Screen reading is incomplete or inaccurate

**Priority:** Critical  
**Reported by:** Project owner  
**Status:** Open — user reports that SAHAB does not read the screen well enough.

### User-visible symptoms

- SAHAB may omit visible text or controls.
- The spoken/read result may not represent the whole screen or the correct reading order.
- Text inside cards, custom views, WebViews, Compose layouts, or dynamically rendered components may be missing or fragmented.
- Arabic and mixed Arabic/English layouts may be read in an incorrect order.
- Reading a screen is not consistently equivalent to understanding what the user is currently looking at.

### What the repository currently provides

- Accessibility-tree inspection and screen-context helpers.
- A local Arabic OCR path that can extract visible text from a screenshot when explicitly requested.
- A screen-reading command and privacy filtering for sensitive fields.
- A manual test matrix for Arabic OCR, mixed scripts, digits, dark mode, small fonts, rotation, and keyboard-visible cases.

These are foundations, not proof of complete screen understanding. OCR text extraction is not the same as understanding the screen's structure, relationships, meaning, or interactive behavior.

### Likely investigation areas — not yet confirmed root causes

- Accessibility nodes missing text, content descriptions, bounds, or click actions.
- Incorrect merging, filtering, sorting, or spatial ordering of nodes.
- OCR crop/scale/rotation/contrast and confidence-threshold problems.
- Arabic bidirectional text, punctuation, columns, and mixed-script ordering.
- Stale screen snapshots after scrolling, animation, dialogs, keyboard changes, or app transitions.
- WebView, Jetpack Compose, Canvas, and custom-rendered content that expose incomplete accessibility semantics.

### Required outcome

SAHAB should produce a structured screen representation, not just a flat OCR string:

- visible text with bounding boxes, language/script hints, and confidence;
- accessibility labels, roles, actions, enabled/visible state, and bounds;
- grouping into cards, rows, toolbars, dialogs, lists, and input regions where evidence permits;
- reading order that handles Arabic RTL, English LTR, mixed text, columns, and scrolling;
- explicit indication of missing or uncertain content instead of silently inventing it.

### Acceptance tests

- Read Arabic-only, English-only, and mixed RTL/LTR screens and compare the extracted order with a manually annotated reference.
- Test small text, dark mode, low contrast, rotation, scrolling, dialogs, overlays, and visible keyboard.
- Test at least one native View screen, Jetpack Compose screen, WebView screen, and custom/canvas-rendered screen.
- Report text coverage, ordering errors, false detections, and omitted elements separately.
- Never announce that the entire screen was read if only part of it was available.

---

## UI-002 — Images, icons, and visual controls are not understood reliably

**Priority:** Critical  
**Reported by:** Project owner  
**Status:** Open — user specifically reports poor recognition of screen elements, especially images.

### The problem

Current OCR can recognize text that appears in an image or screenshot. It does not, by itself, explain what a photograph depicts, identify an icon's meaning, understand a diagram, distinguish a thumbnail from a button, or infer the purpose of an unlabeled visual control.

The user expects SAHAB to understand visual content and interface elements, not merely extract nearby text.

### Required distinction

This issue contains two separate capabilities:

1. **Visual content understanding:** describe and classify meaningful image content such as photographs, diagrams, charts, screenshots, and document illustrations.
2. **Visual UI-element grounding:** detect an icon, image button, thumbnail, card, or other visible control, determine whether it is interactive, and map it to a unique live Android target before acting.

A visual model detecting an object or icon is not enough to authorize a click. Coordinates, color, shape, or visual similarity alone must never trigger a consequential action.

### Likely investigation areas — not yet confirmed root causes

- No complete on-device visual perception pipeline connected to the live screen task path.
- OCR and Accessibility are used as primary evidence while unlabeled visual content has no reliable semantic description.
- Icon recognition may produce a label without proving that the icon belongs to a clickable control.
- Visual candidates may not be grounded to a unique Accessibility node/window and current screen generation.
- App themes, icon variants, scaling, animations, and image loading can change appearance.

### Required outcome

- Detect image regions and distinguish photographs, diagrams, charts, thumbnails, icons, and UI controls where confidence permits.
- Describe image content only when the model has sufficient evidence; otherwise say it is uncertain.
- Combine visual evidence with Accessibility metadata and screen geometry.
- Map an actionable visual candidate to one unique, current, visible, enabled target.
- Refuse ambiguous clicks and ask for clarification rather than guessing.
- Keep screenshot processing privacy-safe and local unless the user explicitly approves a separately disclosed external processing route.

### Acceptance tests

- Test photographs, icons, thumbnails, diagrams, charts, image-only buttons, and decorative images.
- Include visually similar icons with different actions and identical icons in different regions.
- Verify that a detected image is not automatically treated as a clickable control.
- Change theme, scale, app version, and screen state; stale visual targets must be rejected.
- Confirm that no click is dispatched from visual similarity or coordinates alone.

---

## INPUT-001 — Text injection often works only after the user taps the target field

**Priority:** Critical  
**Reported by:** Project owner  
**Status:** Open — user-observed behavior.

### User-visible symptom

The user asks SAHAB to write or insert text, but insertion does not happen reliably until the user manually taps the destination text field. The intended experience is for SAHAB to identify the correct field, focus it safely when permitted, insert the text, and verify the result without requiring an unnecessary manual tap.

### Why this matters

This is a central failure of a universal interaction assistant. If the user must locate and tap the field first, SAHAB is still relying on the user to perform a key part of the interaction.

### What the repository currently provides

- An existing Accessibility text-editing path.
- A registered SAHAB Input Method Editor (IME) and one-shot InputConnection-based text insertion path in source.
- Target identity, field capability, sensitivity, transaction, and verification work in progress.
- A documented manual qualification checklist for ordinary editors, multiple editors, password/OTP fields, Compose, WebView, app switching, and stale targets.

The architecture document explicitly records that the IME is source-implemented but not yet device-qualified, and that multiple legacy mutation callers still need migration. Therefore, the existence of an IME does not establish that automatic field discovery and focus work reliably.

### Likely investigation areas — hypotheses only

- SAHAB can find a field but cannot safely obtain input focus for it.
- Accessibility focus and keyboard/input focus are being treated as if they were the same state.
- The target editor is not exposed as an editable Accessibility node or does not support the expected action.
- InputConnection is unavailable, detached, or belongs to a different editor/window when insertion is attempted.
- The Accessibility and IME routes disagree about the current target or transaction generation.
- Some applications require a user gesture before allowing an editor to receive focus.
- The selected field is stale after a screen transition, scroll, modal, keyboard change, or app switch.
- The current policy may stop safely when it cannot prove the target, but the user experiences that safe stop as failed automatic typing.

### Required outcome

For an explicit write request, SAHAB should:

1. Identify the foreground app and current window.
2. Discover visible, enabled, editable candidates.
3. Exclude password, PIN, OTP, payment-card, and other sensitive or ambiguous fields.
4. Select a target only when its identity and role are unique and supported by fresh evidence.
5. Acquire focus through a supported, app-compatible route only when safe and permitted.
6. Re-resolve the same target immediately before mutation.
7. Insert the text exactly once.
8. Verify the expected text in the same editor and current target generation.
9. Report verified success, verified failure, or ambiguous outcome distinctly.
10. If Android or the app requires a user gesture, explain that limitation and request the minimum necessary interaction instead of pretending insertion succeeded.

Never steal focus from an unrelated app, type into the first editor found, or retry a non-idempotent insertion blindly.

### Acceptance tests

- Request text insertion into an unfocused but visible ordinary search field and message composer.
- Test a screen with multiple visible editors and confirm SAHAB selects only a unique intended field or asks.
- Test native Android Views, Compose, WebView, and third-party editors.
- Test an editor that requires a user gesture and record the platform limitation.
- Switch app/window/editor after target resolution but before insertion; stale writes must be refused.
- Confirm exact same-target postcondition verification after insertion.
- Test empty, long, multiline, Arabic RTL, mixed-script, and selected-text replacement cases.
- Confirm password, OTP, PIN, and payment fields are never auto-targeted.
- Record whether the user had to tap the field, whether SAHAB acquired focus, which route was used, and the final outcome.

---

## UI-003 — Accessibility does not expose every screen element

**Priority:** High  
**Status:** Open; partly an Android/app limitation documented in the README.

Some applications do not expose all text, icons, controls, or relationships through the Accessibility tree. Custom views, WebViews, Compose, games, canvas-rendered interfaces, and image-based controls can expose incomplete or generic nodes.

### Required outcome

- Combine Accessibility, OCR, and visual analysis conservatively.
- Track the evidence source and freshness for every target.
- Never assume that a missing Accessibility node means an element is absent.
- Never use OCR or vision alone to authorize a high-risk action.
- Maintain a compatibility matrix by app package, app version, Android version, and screen type.

---

## INPUT-002 — Focus, target identity, and text-entry route are not yet qualified across apps

**Priority:** High  
**Status:** Open; source-level architecture exists, device qualification remains.

The project has Accessibility and IME mutation paths, transaction models, a shared lease, and target-generation concepts. The remaining risk is inconsistent behavior between apps and between different text-entry routes.

### Required outcome

Every write operation must have one explicit target identity, one selected route, one bounded mutation, and same-target postcondition evidence. Accessibility focus, input focus, editor identity, window identity, and task identity must not be conflated.

---

## TASK-001 — Natural-language task understanding is not yet a general assistant

**Priority:** High  
**Status:** Open; roadmap requirement R1.

The current local planner handles known command patterns and selected compound tasks. It is not yet a general semantic planner that reliably interprets arbitrary Arabic dialects, paraphrases, corrections, references, incomplete requests, and long multi-step goals.

### Required outcome

A provider-neutral intent/planning layer may propose typed, bounded plans, but all Android actions must remain behind the existing validated execution and safety boundaries. Model-generated text must never directly click, type, send, delete, purchase, or execute shell commands.

---

## VERIFY-001 — End-to-end verification is not complete for every action path

**Priority:** High  
**Status:** Open; roadmap requirement R3.

Some migrated paths have typed outcomes and postcondition checks, but the presence of a verifier does not prove every caller uses it correctly.

### Required outcome

Every action must distinguish:

- verified success;
- verified failure;
- ambiguous result;
- not applicable.

An accepted Android API call is not proof of the user's intended result. Ambiguous writes, sends, or other non-idempotent actions must not be repeated automatically.

---

## SPEECH-001 — Speech recognition quality and offline behavior vary by provider

**Priority:** Medium  
**Status:** Open; Android provider/device dependent.

SAHAB uses Android's installed speech-recognition provider. Arabic dialect quality, noise handling, language switching, network dependence, and offline support vary by provider and device. The project must not claim offline recognition or unlimited listening without device evidence.

---

## COMPAT-001 — Third-party app UI changes can break workflows

**Priority:** Medium  
**Status:** Open; compatibility qualification incomplete.

Labels, resource IDs, input fields, search controls, and media actions may change between app versions. Package-specific vocabulary is only a ranking aid; it must not replace live target resolution.

### Required outcome

Maintain reproducible app/version test cases, detect stale recipes, and fail closed when a workflow no longer matches the live interface.

---

## Contributor bug-report template

Please use this template when reproducing or investigating an issue:

~~~text
Issue ID:
SAHAB version / commit:
Device model:
Android version / build:
Target app and version:
Screen / workflow:
Was the Accessibility service enabled?
Was SAHAB IME enabled or selected?
Exact steps to reproduce:
Expected behavior:
Actual behavior:
Did the user need to tap/focus the field manually?
Evidence source (Accessibility / OCR / vision / IME / other):
Relevant sanitized logs:
Reproduction rate:
Proposed root cause (mark as hypothesis if unconfirmed):
Suggested minimal fix:
Tests run and exact results:
What remains unverified:
~~~

## Definition of resolved

An issue may be closed only when:

1. The root cause is supported by evidence, not guessed.
2. A focused fix is implemented in the existing responsible component.
3. Regression tests cover success, failure, ambiguity, stale targets, and relevant safety cases.
4. The relevant build and test workflow is run manually and its actual output is recorded.
5. Real-device tests pass on the affected device/app combination.
6. The original reporter's reproduction steps no longer reproduce the problem.
7. No privacy or safety boundary has been weakened to make the test pass.

**Do not close an issue because a class was added, a roadmap checkbox was checked, or a unit test passed in isolation.**
