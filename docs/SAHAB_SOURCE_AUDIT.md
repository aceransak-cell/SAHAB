# SAHAB Source Audit — A–H Integration Review

**Current audited source baseline:** 0.43.3 (versionCode 50), branch `main`  
**Previous review correction:** 0.42.0 (versionCode 46)  
**Package:** `com.sahab.assistant`

## Scope

Reviewed the current source and tests for:
- Arabic normalization and intent interpretation.
- Recognition lifecycle, final/partial result handling, watchdog and retry transitions.
- Dialogue context, screen fingerprints, result memory and ambiguity-aware targeting.
- OCR/Accessibility fusion, sensitive-region masking and live clickable-container mapping.
- Dictation, text mutation, verification and undo.
- Adaptive scrolling and progress monitoring.
- Skill outcome memory, retry policy and diagnostic event storage.
- Task sequencing, cancellation generation, explicit send behavior and Android manifest declarations.
- Roadmap, implementation-progress, privacy and changelog consistency.
- Browser tab action allowlist, parser routing and interruption checkpoint lifecycle.

## Phase A–H source findings

### A — Arabic normalization and migration boundary
- `ArabicTextNormalizer` centralizes matching normalization while the original transcript remains available for dictated payloads.
- `SahabIntentInterpreter` classifies intents but delegates execution to existing deterministic command/task paths.
- Limitation: this is not open-ended semantic language understanding or a bundled local language model.

### B — Intent and dialogue context
- Dialogue context is metadata-only and short-lived; screen references are scoped to package and current screen identity.
- Ambiguous or stale references are rejected.
- Limitation: context is in-memory and does not resume a task after process death.

### C — Recognition lifecycle
- Recognition uses lifecycle states, recognizer-generation checks, a watchdog and bounded backoff. Each listening cycle now recreates the Android SpeechRecognizer to match the user-supplied v5 reference behavior.
- Final results drive commands; partial results update only a generic status.
- Arabic is explicitly requested. The default system provider may be network-backed; offline preference is not a guarantee.
- Limitation: provider segmentation, dialect quality, background restrictions and audio focus require device validation.

### D — Screen intelligence
- Accessibility remains the primary source; OCR is a local fallback after explicit screen reading.
- OCR lines map only to current visible/enabled clickable Accessibility containers, with confidence and uniqueness checks.
- Screen/result references are short-lived and package/screen scoped.
- Limitation: OCR is not icon recognition or general visual-layout understanding.

### E — Dictation and editing
- Dictation is literal-first; commands during dictation require the wake phrase, with stop/cancel safety exceptions.
- Text edits are verified against the focused field; phrase replacement requires a unique match; undo is exact-field-bound and memory-only.
- Sending remains explicit and the compound send path is not automatically retried.
- Limitation: support depends on target app Accessibility implementation and must be tested per app.

### F — Adaptive control
- Scroll requests are bounded and executed stepwise; the progress monitor stops after one unchanged step.
- Native Accessibility scroll actions are primary; corrected-direction touch gestures are fallback only. Gesture acceptance is distinguished from observed screen change.
- Limitation: a screen fingerprint can miss visual-only movement or change because of unrelated UI updates; device testing is required.

### G — Learning and diagnostics
- Skill memory stores action-shape counters and timestamps, not user transcripts or screen contents.
- Only explicitly verified outcomes update learning; retry budgets are bounded.
- Diagnostics accept only constrained event names and optional Boolean outcomes, with a 100-event cap.
- Task plans now apply short-lived SHA-256 duplicate-action guards to each non-send step; the send action retains its separate payload-aware guard.
- Limitation: learning is statistical bookkeeping, not model training or autonomous skill discovery. Per-action verification is not yet uniform across every action type.

### H — Privacy and hardening
- Partial transcripts are not written to persistent status; screen text and OCR are delivered through the active interaction path.
- Interactive labels and OCR snapshots are not persisted across sessions; short-lived caches are scoped to package/screen identity.
- Sensitive fields are masked before OCR where Accessibility exposes the relevant metadata.
- Limitation: redaction cannot guarantee detection of every custom sensitive field; users should avoid requesting OCR of highly sensitive screens.

## 0.43.0 additions

- Next/previous tab selection is exposed only through explicit labels for the fixed supported-browser list. A missing or ambiguous target stops without a substitute tap. Actual labels and behavior remain unverified across browser versions.
- `TaskCheckpointStore` records only step/total counts, a timestamp and foreground package. It does not store plans, text payloads, URLs, screen labels or screenshots.
- After process recovery, SAHAB reports the interrupted step and requires the user to repeat the request. It never replays an unknown in-flight action, including potentially irreversible actions.
- Completion, explicit cancellation and stop-listening clear the marker.

## Defect found and fixed in 0.42.0

The 0.41.0 source contained a compile-time scope defect:
- `searchCurrentApp` referenced `adaptiveRetryBudget`, a local variable declared inside `executePlan`.
- The helper was outside that lexical scope, so the reference could not resolve.
- 0.42.0 passes the already-computed retry budget into the helper explicitly and uses it for the same bounded retry checks.
- This preserves policy behavior; it does not claim a successful build.

## Verification status

- Source inspection only. No Gradle build, unit tests, lint, Actions, APK installation or physical-device test was run for 0.43.0.
- Parser and policy regression tests were added for next/previous tab commands, but their current pass/fail status is unknown.
- Existing unit-test files cover the pure policy/state components, but current pass/fail status is unknown.
- The previous known CI report belongs to older source and must not be represented as verification of 0.42.0.
- Release readiness remains blocked on the user's build/test report and the manual Android 16 / OxygenOS matrix.

## Documentation integrity

- Current source version, versionCode, branch and package are aligned in `app/build.gradle.kts`, `DEVELOPMENT_ROADMAP.md`, `SAHAB_IMPLEMENTATION_PROGRESS.md` and `CHANGELOG.md`.
- The privacy contract remains in `SAHAB_PRIVACY_AND_LEARNING.md`; this audit does not claim runtime privacy verification.


## Build 10 findings and 0.43.1 correction

- GitHub Actions run 44808565876 (run number 10), commit 064d765edb48a2201bb72d5703c18c555fd75fdb, failed at `:app:compileDebugKotlin`; the dependency report succeeded.
- Compiler diagnostics: two unresolved `UserHandle.identifier` references; three unsupported Kotlin escape sequences in regex literals; one unresolved static `clickByLabel` call; and one unsafe nullable screen-signature call.
- 0.43.1 replaces profile identity reads with public `UserManager.getSerialNumberForUser` plus fallback, doubles regex backslashes for Kotlin string literals, uses the existing `clickScreenElement` bridge, and performs a null-safe signature check.
- Added a normalization regression test for Arabic punctuation and repeated spaces.
- No claim of successful build is made until a new CI run completes. The container used for this source review has JDK 21 and Kotlin CLI but no Gradle installation or Android SDK; GitHub Actions remains the available full Android build environment.


## Build 11 failure analysis and 0.43.2 changes

- Source commit under test: 5bc898f34df67c67c0ae011bc23ee3fce1b7f373; Actions run 44809384590.
- CI log recorded 155 unit tests with 9 failures while :app:compileDebugKotlin, :app:assembleDebug and :app:lintDebug succeeded.
- Brightness: corrected 1..100 ↔ 1..255 conversion with endpoint-preserving integer arithmetic and added full percentage round-trip tests.
- Voice parser: corrected the normalized preposition mismatch (على → علي) for long-press, reference tap, ordinal tap and generic tap; added feminine ordinal variants.
- Text-edit tests: fixed incorrect expected values for the selected range [start, end), and corrected the newline fixture while preserving literal backslash-n content.
- The new source has not yet passed a full Android Gradle build; do not mark this baseline build-verified until a new CI run completes.


## Reference APK comparison — 0.43.3

- The supplied archive contained only `app-debug.apk`; it did not include logcat, recognition transcripts, or source files. The repository's v0.3.0 / versionCode 5 source checkpoint was used as the matching known-good implementation reference.
- Reference speech path: instantiate a fresh `SpeechRecognizer`, request `EXTRA_LANGUAGE=ar`, start listening, then cancel/destroy and recreate the provider on the next recognition cycle. It did not impose custom silence-window durations.
- Prior current-source path: reused one recognizer instance between recognition cycles and added short complete/possible/minimum-silence overrides. 0.43.3 restores per-cycle provider recreation, removes those timing overrides, and keeps the newer listener guards, bounded backoff, watchdog, interpretation, dictation and task execution.
- Reference scroll path: find the active scrollable Accessibility node and invoke `ACTION_SCROLL_FORWARD` for DOWN or `ACTION_SCROLL_BACKWARD` for UP. 0.43.3 restores this as the primary path. The gesture fallback now moves the finger opposite to content movement.
- Home, Back and Recents are newer global Accessibility actions and remain available; they were not replaced by the v5 scroll implementation.
- Regression tests were added for legacy scroll phrases and newer system-navigation commands. They have not been executed in this session. The new source has not been built or device-tested.


## User-extracted legacy APK comparison — voice and task execution

The user supplied JADX output from `decoded_v5` for `com.sahab.assistant.SahabVoiceService` and `SahabAccessibilityService`. This is treated as observed behavior from that extracted APK, not as proof of a particular published versionCode.

- Recognition requested Android free-form speech with Arabic language and language preference (`ar`), partial results enabled, up to three alternatives, and no offline-only requirement. A 45-second watchdog and delayed recognizer restart were present. The error path used bounded delays, including an approximately 500 ms initial retry progressing to a 4-second ceiling for the inspected path.
- Final results were guarded against duplicate handling, parsed as a direct command, then offered to `SahabBrain.plan`; a non-null plan used the multi-step executor, otherwise the direct command executor ran. Partial hypotheses were retained in memory as `lastPartialTranscript`.
- Multi-step execution checked that the service remained active, opened apps or URLs, verified foreground/window evidence, and bounded retries for locating a message field and send control. It deliberately stopped rather than typing when the target field was ambiguous, and it did not claim a message was sent without checking visible evidence.
- Direct commands included scrolling, screen reading/OCR, ChatGPT launch, dictation, contact calls, and brightness control. Contact permission and ambiguous contact matches were handled without silently selecting a person.
- The extracted Accessibility service exposed `performNavigation`/global actions in the current repository, but the supplied grep output did not show corresponding `GLOBAL_ACTION_*` calls in the extracted v5 service. Therefore no claim is made that the old APK supported Home/Back/Recents by voice.

### Current-source comparison and decision

- The current source already has an Arabic-first Android recognition engine, partial-result handling, watchdog/retry policies, a press-to-talk release/finalization path, and an in-memory transcript preview broadcast that is cleared at release.
- The current source already routes final speech through `VoiceInputRouter`, which delegates interpretation to `SahabBrain`, then uses the existing command and task executors. It has dedicated task-step execution, action verification, bounded retries, and guarded message sending.
- The current Accessibility service already implements Home, Back and Recents through Android global actions. The command parser contains corresponding Arabic and English navigation phrases.
- Consequently, the extracted v5 behavior does not justify replacing the current service or creating parallel executors. The current implementation is structurally more separated and includes additional safeguards. Remaining verification is to inspect the complete extracted v5 accessibility method index and compare the exact recognition intent/error branches and task action models against the current source. No application code was changed on the basis of incomplete decompiler excerpts.


## Complete JADX report follow-up — extracted APK behavior

The user subsequently supplied the consolidated Termux/JADX report for the extracted APK. This closes the previously listed inspection gap for the files and symbols included in that report, with the following qualifications:

- `SahabCommand` is a sealed command model with scroll, brightness, tap, type, send, screen-read, ChatGPT, media, contact, dictation, cancel and stop-listening variants. `SahabTaskAction` contains five plan action types: open ChatGPT, type text, send message, open app/web and open URL. `SahabTaskPlan` carries a description and ordered actions.
- The extracted `MainActivity` starts and stops the voice service through a toggle button and checks microphone permission and recognizer availability. The report does not show the current app's press-and-hold interaction in that APK activity. Therefore the legacy APK is a reference for recognition/execution behavior, not a reason to regress the current press-to-talk UI to a toggle.
- The extracted Accessibility implementation confirms bounded scrolling (1–10 steps, 450 ms between steps), active-window text collection, OCR fallback, label-based click, learned view-ID matching only when exactly one learned ID match exists, focused-field text entry, message-field targeting, visible-text checks, media controls and app/intent launch. Learned interactive IDs are stored per package in local preferences.
- The supplied search output did not identify `performGlobalAction` or `GLOBAL_ACTION_*` in the extracted Accessibility source. Treat Home/Back/Recents as newer current-source capabilities; do not attribute them to this extracted APK on the available evidence.
- The extracted service's recognition intent explicitly sets Arabic (`ar`), free-form model, partial results, three alternatives and `PREFER_OFFLINE=false`. It uses a 45-second initial watchdog, a 60-second watchdog after speech begins, duplicate-final-result protection, and bounded retry delays. These settings are reference observations, not values to copy blindly into the current press-to-talk lifecycle.
- The extracted plan executor's safeguards are confirmed: it stops if the service is no longer active, checks app/window evidence, retries field discovery a bounded number of times, and does not send if a unique send control cannot be located. After a send attempt it checks whether the text is visible; it distinguishes a click from verified delivery.
- The report's grep excerpts do not include the full bodies of `SahabBrain` and `VoiceCommandParser`. Exact phrase coverage and all parser branch semantics therefore remain unverified. Decompiled Java is evidence for behavior, not source to paste into the Kotlin project.

### Engineering decision after the complete report

No application-code patch is justified by this report alone: the current repository already has the equivalent recognition/router/task responsibilities, and it adds the requested press-to-talk transient transcript behavior plus newer guarded navigation and editing features. Replacing these with the extracted APK's toggle UI or creating duplicate services/executors would be a regression. The next code change should be driven by a reproducible current-source defect or a device test result, not by a speculative port of decompiled code.

**Verification boundary:** this update is a source-comparison record only. No build, unit tests, lint, APK installation or device test was run.
