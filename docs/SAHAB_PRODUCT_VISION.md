# SAHAB — Product Vision and Engineering Blueprint

**Status:** Living product specification  
**Current source baseline inspected:** versionName 0.23.0, versionCode 27  
**Package:** `com.sahab.assistant`  
**Platform:** Android, Kotlin, minSdk 26, targetSdk 35, Java 17  
**Core principle:** Local-first, privacy-preserving, voice-driven assistance with verified actions.

---

## 1. Product definition

SAHAB is not a collection of voice-command shortcuts. It is an Arabic-first, context-aware personal interaction layer for Android. The user speaks naturally; SAHAB interprets intent, understands the current screen and task context, chooses the safest available interaction method, performs the action, checks the result, and communicates the outcome.

The user should not need to memorize rigid command syntax. Short commands, colloquial Arabic, connected speech, corrections, follow-up references, and multi-step requests should be handled as naturally as the available on-device capabilities permit.

The system must distinguish:
- understanding a request;
- planning an action;
- Android accepting an action;
- the requested result actually occurring.

It must never report the last state merely because the previous state succeeded.

## 2. User requirements recovered from prior discussions

### 2.1 Voice interaction
- Arabic-first recognition with support for colloquial phrasing and natural variation.
- Continuous listening while enabled, with reliable session recovery and no repeated manual restart.
- Understand the end of a spoken phrase without prematurely executing partial hypotheses.
- No routine start/end listening sounds.
- If the phone is silent/vibrate or media volume is below 10%, do not speak; continue executing permitted commands silently.
- No unnecessary spoken feedback during scrolling or other repeated actions.
- Support a wake phrase such as «يا سحاب» as a future opt-in mode, without making it a prerequisite for core use.
- Keep listening lifecycle, microphone state, recognition callbacks, retries, and cancellation deterministic.

### 2.2 Natural command execution
Examples of user intent include:
- open an app or website;
- open ChatGPT, including aliases such as «شات» and «يا سمسم»;
- ask ChatGPT a question, dictate the exact question, and hand it off;
- search within the current app or a named app;
- scroll up/down by a little, more, or a specified amount;
- adjust brightness and media volume;
- navigate Home, Back, and Recents;
- tap a named visible control, select an ordinal result, long-press, or drag;
- read visible screen content and results;
- ask for battery/time status;
- play, pause, mute, and unmute media;
- call a named contact where permission and a reliable match exist;
- cancel or stop the current task.

Commands should be composable: «افتح التطبيق وابحث عن…»، «اكتب… ثم أرسل»، «افتح شات واسأله…». The planner must preserve the exact dictated payload, including Arabic punctuation and diacritics, except for explicitly requested transformations and removal of unwanted emoji.

### 2.3 Dictation and text editing
Support a real editing interaction model, not just typing:
- start/stop dictation;
- literal transcription and normal dictated text;
- send/submit when explicitly requested;
- delete the previous word, selected text, or all text;
- insert a new line;
- correct or replace a phrase;
- select all, select a range, copy, paste, undo/back where supported;
- distinguish «انسخ النص» from image OCR/import operations;
- verify that the target field actually contains the requested text before reporting success.

SAHAB must not silently send a message when the user only asked it to write a draft. Explicit send intent is required.

### 2.4 Screen understanding, camera, and OCR
- Read accessible UI text and controls.
- Use local OCR when accessibility text is absent or incomplete.
- Camera capture and importing a saved image should remain available through voice workflows even though camera/app-catalog buttons are hidden from the main interface.
- Process question images locally and provide the extracted text to the intended destination.
- Avoid uploading screenshots, OCR images, or extracted private text to an external service without explicit user consent.
- Redact password, PIN, OTP, payment, and other sensitive fields before any image analysis or retention.
- Preserve source boundaries: accessibility text and OCR text should be distinguishable and deduplicated carefully.

### 2.5 Device control and setup
- Brightness control, including direct percentage and relative increase/decrease.
- Scrolling with natural increments and adjustable speed/amount.
- Media control and volume-aware speech policy.
- Initial setup should guide the user to grant microphone, Accessibility, and modify-system-settings permissions only when needed.
- Android-protected permissions/settings must be confirmed by the user; SAHAB cannot silently grant them.
- Keep the main interface uncluttered: camera and installed-app catalog controls remain hidden unless there is a strong product reason to expose them.

### 2.6 Output and learning
- Use installed Android TTS, with correct Arabic voice/language selection; clearly explain missing voice data rather than silently switching to an unrelated language.
- No spoken feedback when silent/vibrate or media volume is below the user's threshold.
- Learn only from repeated, trustworthy success/failure evidence; one success must never teach a permanent rule.
- Store learning locally, make it explainable and reversible, and never learn from an ambiguous or unverified action.

## 3. Product expansion: capabilities implied by the goal

These are engineering expansions of the user's intent, not claims that they already exist.

### 3.1 Context and dialogue memory
Build a short-lived task context that can resolve references such as «هذا»، «هناك»، «النتيجة الثانية»، «نفس المكان»، «اكتبها»، and «أرسلها» using recent screen and conversation state. Context must expire or reset on app/screen changes where references become unsafe. If a reference cannot be resolved confidently, ask a concise clarification instead of guessing.

### 3.2 Intent understanding pipeline
Replace reliance on a growing pile of regular expressions with a layered pipeline:
1. Arabic text normalization for intent matching only.
2. Preserve the untouched original transcript as the payload.
3. Detect command intent and entities.
4. Resolve context and references.
5. Build a typed action plan.
6. Check permissions, target availability, and risk.
7. Execute through a capability-specific adapter.
8. Verify observable postconditions.
9. Report success, partial success, or a useful failure.
10. Record a privacy-safe learning event.

Rules remain valuable for deterministic local commands. A small local intent model may be considered only if it is genuinely on-device, size/performance measured, optional, and never required for core operation. No cloud LLM dependency is part of the baseline.

### 3.3 Screen model
Represent the current screen as a bounded, short-lived structure containing package, visible labels, roles, bounds, clickability, editable fields, scroll containers, and capture time. Avoid storing full screenshots by default. Rank candidate targets by semantic label, role, proximity, visibility, enabled state, and recency. Never tap a guessed target when multiple candidates are similarly plausible.

### 3.4 Action transaction and verification
Every action should have:
- unique task/action identity;
- preconditions;
- execution method;
- timeout/cancellation policy;
- observable postcondition;
- retry policy that cannot duplicate irreversible actions;
- result classification: succeeded, accepted-but-unverified, failed, cancelled, or needs-clarification.

For sending messages, calling contacts, or other externally consequential actions, require clear user intent and stronger verification. Do not blindly retry a send after an uncertain result.

### 3.5 Adaptive scrolling
Interpret «شوي»، «أكثر»، «أقل»، «بسرعة»، and repeated scroll commands using measured movement and recent screen fingerprints. Detect no-progress scrolling and stop rather than endlessly repeating. Distinguish a scroll gesture being dispatched from new content actually appearing. Avoid unnecessary speech while scrolling.

### 3.6 Robust dictation
Separate command recognition from dictated payload handling. Support a clear dictation mode, interim transcript display where useful, finalization, punctuation, Arabic/English mixed text, editing commands, and explicit send. Never let a partial recognition hypothesis trigger destructive or external actions.

### 3.7 Accessibility and OCR fusion
Use Accessibility as the primary structured source and local OCR as a fallback/complement. Merge by text similarity and spatial overlap while retaining source confidence. Avoid duplicate reading. Treat password and sensitive fields as excluded. Provide a clear explanation when an app blocks screen extraction or uses inaccessible custom rendering.

### 3.8 Resilience and observability
Add structured local diagnostics for recognition lifecycle, action plans, execution outcomes, permission state, and verification. Do not log raw dictated content, passwords, screenshots, or clipboard contents by default. Provide an exportable diagnostic report with private content excluded and user-controlled sharing.

## 4. Target architecture

Keep the Android app modular by responsibility, even if the current repository is a compact single-module project.

- **VoiceInput:** SpeechRecognizer adapter, lifecycle state machine, partial/final result handling, language policy, recovery.
- **SpeechOutput:** TTS provider, Arabic voice selection, silent-mode policy, output queue.
- **ArabicUnderstanding:** normalization, intent classification, entity extraction, colloquial aliases, ambiguity scoring.
- **DialogueContext:** current task, references, recent screen snapshot, cancellation and clarification.
- **TaskPlanner:** typed multi-step plans and precondition checks.
- **ActionRuntime:** sequential execution, timeout, cancellation, idempotency, and action status.
- **AndroidCapabilities:** Accessibility, navigation, gestures, brightness, media, apps, contacts, camera and document picker.
- **ScreenIntelligence:** Accessibility tree extraction, candidate ranking, local OCR fusion, sensitive-region exclusion.
- **Verification:** per-action postconditions and confidence classification.
- **LocalLearning:** evidence-based skill reliability, bounded history, correction and reset.
- **PrivacyStore:** local preferences and task metadata; no silent external transmission.
- **Diagnostics:** redacted structured events and user-controlled report export.

Typed domain models should separate user intent from Android implementation. The parser must not directly perform device actions.

## 5. Safety, privacy, and trust rules

1. Local-first is the default.
2. No external AI/OCR endpoint or telemetry upload without explicit opt-in.
3. No silent sending, calling, purchasing, deleting, or sharing.
4. Destructive actions require explicit intent and, where appropriate, confirmation.
5. Never infer a sensitive value from OCR or screen text for later use.
6. Do not store raw audio or screenshots by default.
7. Provide immediate «ألغِ» / «توقف» cancellation.
8. Do not claim success based only on an API return value when an observable result can be checked.
9. Ask one short clarification when ambiguity could cause a wrong action.
10. Preserve the user's original text; normalize only a separate copy used for matching.

## 6. Delivery roadmap

### Phase A — Baseline and reliability
- Inspect all current source files, manifest, service configuration, permissions, tests, and version history.
- Map existing behavior to this specification.
- Reproduce known parser and learning-policy failures with focused tests.
- Establish a capability and verification matrix.
- No automatic Gradle build, tests, lint, or GitHub Actions.

### Phase B — Core intent and task runtime
- Introduce typed intents, entities, plans, and action outcomes.
- Add task context and safe reference resolution.
- Separate parsing, planning, execution, and verification.
- Keep existing working commands compatible during migration.

### Phase C — Speech reliability
- Formalize recognizer states and legal transitions.
- Ensure a new recognition session starts only after the prior session has delivered its final result or error.
- Handle timeout, provider disconnect, permission loss, audio focus, and lifecycle recreation.
- Preserve Arabic recognition behavior known to work; do not regress to an unverified provider configuration.

### Phase D — Screen intelligence and interaction
- Build a bounded screen snapshot and semantic target ranker.
- Improve tap, long-press, drag, ordinal selection, and reference actions.
- Add post-action screen-diff and target-state verification.
- Fuse local OCR with Accessibility safely.

### Phase E — Dictation and ChatGPT handoff
- Complete editing commands and exact payload preservation.
- Separate draft from explicit send.
- Verify typed text and submission outcomes.
- Support current-app text fields where Android exposes safe Accessibility actions.

### Phase F — Adaptive device controls
- Add measured scrolling and no-progress detection.
- Improve brightness and media controls.
- Enforce silent-mode / volume speech policy consistently.
- Keep repeated actions cancellable and quiet.

### Phase G — Local learning and diagnostics
- Evidence-based learning with minimum sample size and confidence thresholds.
- Track corrections and failed actions without retaining private payloads.
- Provide reset/forget controls and redacted diagnostics.

### Phase H — Product hardening
- Permission onboarding, lifecycle, battery and OEM behavior.
- Accessibility service compatibility and failure explanations.
- Performance, memory, and local OCR model footprint.
- Regression matrix across Arabic dialects, mixed language, apps, and Android versions.
- Only the user runs builds and tests unless they explicitly change this rule.

## 7. Engineering acceptance criteria

A capability is not complete merely because code compiles or an Android API returns true.

- **Recognition:** no duplicate recognizer sessions; no lost final result; recoverable errors; no unintended partial-result execution.
- **Understanding:** equivalent natural phrasings resolve to the same intent; ambiguous references do not guess.
- **Typing:** exact requested text appears in the intended field; punctuation and Arabic diacritics are preserved.
- **Sending:** only explicit send intent triggers submission; uncertain sends are not blindly repeated.
- **Scrolling:** movement is measured; no-progress stops; user can cancel immediately.
- **Screen actions:** target selection is confidence-ranked and verified where possible.
- **OCR:** local processing; sensitive fields excluded; source and uncertainty are visible in diagnostics.
- **Speech output:** correct Arabic voice or a clear missing-data explanation; silent policy respected.
- **Learning:** no permanent rule from one success; failure evidence lowers trust.
- **Privacy:** no raw content sent externally by default.
- **Release:** version increment and changelog entry; no claim of build/device success without actual evidence.

## 8. Current baseline and known limitations

The inspected repository reports version 0.23.0 / versionCode 27. Existing code already includes a command parser, a compound task planner, Accessibility-based screen reading and gestures, local OCR integration, text injection/copy/paste workflows, and evidence-based skill reliability.

The current planner and parser still rely substantially on ordered phrase/regular-expression matching. This is a known scaling limit: new commands can collide with generic patterns, context is limited, and intent, plan, execution, and verification are not yet consistently represented as one task lifecycle.

The current speech service uses Android SpeechRecognizer and explicitly requests Arabic. Its lifecycle must be reviewed against the platform callback contract before redesign; do not replace the known-working recognition path casually.

The current OCR path is local. Keep it local unless the user explicitly approves a different data flow.

## 9. Change discipline

- Inspect the latest branch and relevant files before every code change.
- Make focused changes; do not rewrite stable components without evidence.
- Add regression tests for each discovered failure and important behavior.
- Do not run Gradle builds, tests, lint, or GitHub Actions automatically.
- Do not claim that code is verified on-device until the user tests it.
- Increment versionCode/versionName and update CHANGELOG for app releases.
- Report exact changed files, commit SHA, remaining risks, and what the user should test.
