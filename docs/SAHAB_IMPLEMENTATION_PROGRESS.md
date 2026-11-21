## 0.43.11 — Android 16 Accessibility binding and scrolling correction

- Set `SahabAccessibilityService` to `android:exported="true"` while retaining `BIND_ACCESSIBILITY_SERVICE`; the system can bind after the user enables the service in Settings.
- Honor partial scroll fractions with touch gestures; retain native Accessibility scroll actions for full-page movement and add a bounded gesture fallback when native scrolling is rejected or does not change the screen.
- Repository history identifies version 4 as 0.2.0/versionCode 4 (commit `c9a8d210`) and version 5 as 0.3.0/versionCode 5 (commit `f15c21fa`). Version 4 kept SpeechRecognizer in MainActivity; version 5 moved it to a foreground microphone service and initially added `EXTRA_PREFER_OFFLINE=true` without the later watchdog/generation guards or wake-prefix gate. Both used the same Android Accessibility scroll actions; version 4/5 did not include the later generic installed-app resolver.
- Device report showed SAHAB Accessibility was not enabled/bound. User action in Android Accessibility settings remains required after installation.
- MainActivity now refreshes the Accessibility button on resume to show whether the service is connected; the user still enables it manually in Android Settings.
- No build, tests, lint, Actions run, APK install, or device verification has been performed.

## Build 11 correction baseline (0.43.2)

- Build 11 ran on commit 5bc898f34df67c67c0ae011bc23ee3fce1b7f373. Kotlin compilation, APK assembly and lint succeeded; unit tests completed 155 with 9 failures.
- Brightness: corrected 1..100 ↔ 1..255 conversion with endpoint-preserving integer arithmetic and full percentage round-trip tests.
- Voice parser: corrected the normalized preposition mismatch (على → علي) for long-press, reference tap, ordinal tap and generic tap; expanded feminine ordinal recognition.
- Text edit tests: fixed erroneous expected strings for half-open selection offsets and corrected newline fixtures while keeping literal \\n as literal user content.
- This is a source correction only; build 12 and device verification are still required.

## Build 10 correction in 0.43.1

- The 0.43.0 / versionCode 47 build-10 run reached Kotlin compilation and failed in AppCatalog.kt and SahabVoiceService.kt.
- Replaced inaccessible UserHandle.identifier reads with the public UserManager.getSerialNumberForUser API, retaining a defensive fallback and the previous legacy preference-key match.
- Corrected Kotlin string escaping for Java-regex character classes and whitespace.
- Routed browser-tab clicks through the existing public clickScreenElement bridge and made the nullable screen signature check safe.
- Added a regression test for Arabic punctuation, Unicode character classes and repeated whitespace.
- These changes are source corrections only; a new Gradle build and full unit-test/lint result are still required.

# SAHAB Implementation Progress

**Current source version:** 0.43.11  
**versionCode:** 58  
**Branch:** `fix/accessibility-binding-android16`  
**Package:** `com.sahab.assistant`

## Phase A–H review

The eight phases are present in source and have dedicated pure/unit-test coverage where applicable. They are source-complete, not build- or device-verified.

1. **A — Arabic normalization and architecture audit:** shared Arabic matching normalization; original dictated payload remains separate; typed interpretation boundary retains deterministic parser/planner backends.
2. **B — Intent and context:** intent domains, clarification state, short-lived metadata-only dialogue context, same-app and same-screen reference checks.
3. **C — Speech lifecycle:** explicit recognition states, recognizer generation guards, watchdog/backoff, Arabic provider request, optional strict on-device recognizer path when Android reports one.
4. **D — Screen intelligence:** ambiguity-aware live target matching, Accessibility/OCR text fusion, fresh package/screen-scoped result and target references.
5. **E — Dictation and text editing:** literal-first dictation, explicit wake phrase for commands during dictation, verified edits, unique phrase replacement, exact-field undo, explicit send only.
6. **F — Adaptive control:** bounded one-step-at-a-time scrolling, live fingerprint progress checks, stop after one no-progress step.
7. **G — Learning:** local action-shape counters only, freshness window, evidence-based reliability, bounded retries, no learning from cancellation/ambiguity/unverified outcomes.
8. **H — Privacy and hardening:** privacy-filtered bounded diagnostics, no persistent screen labels/transcripts/OCR text, temporary context lifetimes, duplicate-send guard, permission/modal pause behavior.

## Browser navigation and interruption recovery in 0.43.0

- Added Arabic and English next/previous browser-tab commands.
- Kept actions restricted to the fixed browser allowlist and explicit localized/accessibility labels; there is no generic arrow or tab-card fallback.
- Added a durable interruption marker with step counts, timestamp and foreground package metadata only.
- Process recovery reports the interrupted step but does not replay any action. The user must issue the task again because task text and payloads are intentionally not persisted.
- Added in-process SHA-256 duplicate-action guards for every non-send task step; send retains its separate payload-aware duplicate guard. Retries inside the same task step remain possible.
- Task completion, explicit cancellation and stop-listening clear the marker.

## Integration review and correction in 0.42.0

- A source-level compile defect was found in `SahabVoiceService.searchCurrentApp`: it referenced `adaptiveRetryBudget`, which was local to `executePlan` and therefore out of scope.
- Fixed by passing the already-calculated bounded retry budget as an explicit parameter and using that parameter inside the helper.
- Retry semantics and bounds were not changed.
- Incremented versionName/versionCode to 0.42.0 / 46.
- Updated the source audit and roadmap baseline so they no longer report 0.23.0 or 0.37.0 as current.

## Remaining verification boundary

- No Gradle build, unit tests, lint, GitHub Actions, APK installation, or physical-device test was run. This is intentional; the user performs builds.
- The compile-scope defect is corrected in source but only a user-run build can confirm the complete project compiles.
- Unit tests exist for Arabic normalization, intent/context, recognition lifecycle, screen target matching/fusion/result memory, text editing, adaptive scrolling, task state and skill learning. Their current pass/fail state is unknown until run.
- Android provider behavior, Arabic dialect/noise recognition, work/cloned profiles, TTS/audio focus, OCR redaction, Accessibility behavior and cross-app task execution remain device-dependent.
- Android's normal SpeechRecognizer provider may process audio remotely. `EXTRA_PREFER_OFFLINE` is only a hint; strict local-only recognition depends on a compatible on-device recognizer.
- Tesseract language models are downloaded to app-private storage on first OCR use; recognition is local after setup. ChatGPT handoff requires network access and is user-directed.

## Next work

- Continue deeper browser navigation only where browser-specific accessibility controls can be identified uniquely and safely.
- True continuation after process death remains intentionally unsupported: storing task text would violate the privacy contract, while replaying an unknown in-flight action could duplicate an irreversible effect.
- Remaining platform-dependent and physical-device validation items are listed in `DEVELOPMENT_ROADMAP.md`.
- Do not mark release-ready until the user-run build/tests and the Android 16 / OxygenOS device matrix pass.
