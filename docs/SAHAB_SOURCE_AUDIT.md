# SAHAB Source Audit — A–H Integration Review

**Current audited source baseline:** 0.43.11 (versionCode 58), branch `fix/accessibility-binding-android16`  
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


## Reference source comparison — versions 4 and 5

- The uploaded `SAHAB-debug-4.zip` and `SAHAB-debug-5.zip` contain APKs only. The repository history provides matching source checkpoints: version 4 is `0.2.0 / versionCode 4` at `c9a8d2109ad9734d9b6f691629dc36f4bdb2b52f`; version 5 is `0.3.0 / versionCode 5` at `f15c21fa2b16c0f9f057e6bfff5262b72594b0b4`.
- Binary comparison agrees that the APKs are not identical: `classes.dex` and `classes2.dex` match byte-for-byte, while `classes3.dex` differs. Source-level comparison below is based on the corresponding repository checkpoints, not on guessed decompilation of the APK payload.
- **Version 4 recognition:** the `SpeechRecognizer` lifecycle and command execution live in `MainActivity`. It requests Arabic (`EXTRA_LANGUAGE="ar"`) and recreates the recognizer after each result/error. It does not request offline-only recognition.
- **Version 5 recognition:** command listening moved from `MainActivity` into the foreground microphone service `SahabVoiceService`. The first implementation added `EXTRA_PREFER_OFFLINE=true`, uses a simple delayed restart on errors, and has no recognizer-generation/watchdog guards or `سحاب` wake-prefix gate. The later current branch has removed the offline preference and added lifecycle guards, bounded backoff and wake-session gating.
- **Version 4/5 navigation behavior:** both source checkpoints use Android Accessibility `ACTION_SCROLL_FORWARD` for DOWN and `ACTION_SCROLL_BACKWARD` for UP, locate a scrollable node, and use label-based Accessibility clicks. Neither checkpoint has a general installed-app catalog/launcher resolver; their parser only includes the limited built-in ChatGPT launch action. General app discovery/launch was added in later source, so it must be preserved rather than replaced with the early parser.
- Version 4 scroll loops through steps synchronously. Version 5 refreshes the active root for each step but still runs the sequence synchronously and has no screen-change verification. The current source adds delayed step sequencing and fingerprint verification; 0.43.11 now also honors partial fractions with gestures and a bounded fallback.
- Version 5's initial text-entry helper could fall back from a focused editable to the first editable node on screen. This can target the wrong field. A later source correction removed that fallback; the current implementation requires the focused editable field.
- Both historical manifests declare the Accessibility service with `android:exported="false"`. This was not a version-5-only regression. The current Android 16 correction sets it to `true` while retaining `BIND_ACCESSIBILITY_SERVICE`, as shown in Android's official service declaration example.
- The device report showed VEXOR as the enabled Accessibility service; it did not show SAHAB as enabled/bound. The user must enable SAHAB in Android Accessibility settings after installing the corrected APK. A manifest fix alone cannot turn on a protected Accessibility service.
- The device report showed Google's recognition service and a Google hotword model labelled `X Google`, not a system-enrolled `سحاب` model. SAHAB's current wake phrase is transcript-matched by its running SpeechRecognizer session; the report does not establish DSP-level always-on wake-word support for `سحاب`.

## Android 16 binding correction — 0.43.11

- The manifest previously declared `SahabAccessibilityService` with `android:exported="false"`. Android's official AccessibilityService example declares the protected service exported so the system can bind it; the service retains `android.permission.BIND_ACCESSIBILITY_SERVICE` to restrict binding to the system.
- 0.43.11 changes that declaration to `android:exported="true"`, preserves the binding permission, and does not attempt to enable Accessibility without the user's explicit action in Settings.
- The same release restores meaningful partial scrolling and bounded gesture fallback. Screen-fingerprint checks still stop repeated movement after a no-progress result.
- Source changes only. Build, unit tests, lint, Actions, APK installation and physical-device verification remain pending.
