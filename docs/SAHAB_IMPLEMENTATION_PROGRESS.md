# SAHAB Implementation Progress

**Current source version:** 0.41.0  
**versionCode:** 45  
**Branch:** `main`  
**Package:** `com.sahab.assistant`

## Four implementation executions

### Execution 1 — Phases A and B: audit and intent foundation
- Audited speech service, parser/planner, Accessibility/OCR, screen context, task state, learning, manifest, setup and tests.
- Added `SAHAB_SOURCE_AUDIT.md`.
- Added a shared Arabic matching normalizer while preserving original dictated payloads.
- Added typed intent domains and an analysis boundary; the existing deterministic parser/planner remain the compatibility backend.
- Added metadata-only short-lived dialogue context and same-app gating for demonstrative screen references.

### Execution 2 — Phase C: speech reliability
- Added a recognition lifecycle state machine.
- Added recognizer-instance generation guards to ignore callbacks from destroyed recognizers.
- Recreate the recognizer before resuming after spoken output.
- Declared SpeechRecognizer service package visibility for Android 11+.
- Preserved the known-working Arabic provider path and local-only option.

### Execution 3 — Phases D and E: screen intelligence and dictation
- Added ambiguity-aware target matching for tap, long-press and drag.
- Added Accessibility/OCR line fusion and stale screen-reference expiry.
- Added verified text-edit commands: delete previous word, delete selection, clear field, insert newline in multiline fields, replace one unique phrase, and undo the last verified edit.
- Undo is process-memory-only, exact-field-bound and expires after 60 seconds.
- Kept sending as a separate explicit command.

### Execution 4 — Phases F, G and H: adaptive control, learning and hardening
- Added step-by-step scrolling with live progress checks and stop-on-no-progress behavior.
- Added more natural short-scroll phrases.
- Applied fresh evidence-derived retry budgets; cancellation and ambiguous/unattempted work no longer count as skill failures.
- Added learning/diagnostics inspect and clear commands.
- Removed persistent interactive labels from other apps and purged the legacy cache.
- Kept contact choices in memory with a five-minute expiry.
- Stopped persisting partial transcripts, screen OCR text, result labels, academic answers and named screen targets in service status.
- Added `SAHAB_PRIVACY_AND_LEARNING.md`.

## Verification status

- Source files and tests have been committed to `main`.
- No Gradle build, unit tests, lint, GitHub Actions, APK installation or device test was run, by design.
- The code is therefore **not yet build-verified**. The next step is for the user to build the current version 0.37.0 and provide the complete build/test output.
- SpeechRecognizer's configured provider may still process audio remotely. `EXTRA_PREFER_OFFLINE` is a hint; strict local-only recognition depends on Android exposing a compatible on-device recognizer.
- Camera/OCR remains local; ChatGPT handoff requires network access and is user-directed.

## User verification checklist

1. Continuous Arabic recognition, including recovery after a long pause and after TTS.
2. Silent/vibrate and media volume below 10: no spoken output, but permitted commands still execute.
3. «ارفع شوي» / «نزل شوي»: small movement; repeated no-progress stops after one unchanged step.
4. «اضغط هذا» after reading/selecting a visible result; stale or cross-app references must not trigger a tap.
5. Duplicate visible labels: SAHAB must ask or fail safely instead of choosing the first.
6. OCR reads screen text locally without persisting extracted content.
7. Dictation: insert newline only in multiline fields; delete previous word; replace a unique phrase; undo only SAHAB's last unchanged edit.
8. Sending remains explicit; writing alone never sends.
9. Contact disambiguation choices expire and do not remain in persistent preferences.
10. Inspect and clear local learning/diagnostics using the new voice commands.


## Source extensions after 0.28.0

### Releases 0.29.0–0.30.0 — Reliability and guarded interaction
- Corrected the brightness percentage conversion from an accidental 1–10% cap to the full 1–100% range.
- Removed automatic retry of compound sends and added a short-lived SHA-256 duplicate-send guard across recognition sessions.
- Added conservative detection of Android permission prompts and app dialogs; automation pauses without selecting the prompt.
- Added detailed Tesseract word geometry and confidence scores, scoped to a 30-second in-memory cache tied to package and screen signature.

### Releases 0.31.0–0.34.0 — Visual targeting and dictation safety
- Grouped OCR words into RTL-preserving lines and mapped high-confidence OCR lines only to live clickable Accessibility containers.
- Kept Accessibility tree matching as the primary path; OCR is a fallback only after an explicit screen-read request and never taps an arbitrary image coordinate.
- Made dictation literal-first; command-like speech is typed unless prefixed with «يا سحاب». Stop/cancel controls remain available.
- Added transient duplicate-send suppression; no message body is persisted in the guard.

### Releases 0.35.0–0.37.0 — Academic and speech reliability
- Added offline dimension-safe unit conversion for eight common measurement dimensions.
- Added a formula parser and coefficient solver for ten reviewed classroom reaction patterns; unsupported reactions are refused.
- Added source-checked academic references in SAHAB_ACADEMIC_REFERENCES.md.
- Expanded generic and app-specific result ranking for additional social, media, and community apps.
- Added transient Android audio focus around TTS, interruption recovery, and longer silence windows for Arabic recognition.

## Current verification boundary

- Current source baseline is 0.37.0 / versionCode 41.
- Source edits and regression tests are committed, but no Gradle build, unit tests, lint, GitHub Actions, APK installation, or physical-device test has been run.
- The next release gate is a user-run build and complete test report. Device-only items in DEVELOPMENT_ROADMAP.md remain open until the APK is installed and exercised.
- Arabic + English Tesseract models are downloaded to app-private storage on first screen-OCR use; recognition is local after model setup. Screenshot and OCR text are not uploaded.
- The system speech-recognition provider may process audio remotely. EXTRA_PREFER_OFFLINE remains a hint; strict local-only recognition depends on a compatible on-device provider.


### Release 0.41.0 — Work and cloned profile discovery
- Switched launcher discovery to Android LauncherApps for all profiles exposed to the calling user.
- Added profile-specific labels for personal, managed/work, cloned, private, and otherwise exposed profiles.
- Profile identity is included in app-choice memory so matching package names across profiles remain distinct.
- Launches a selected non-current profile through LauncherApps.startMainActivity; does not fall back to the personal profile if that launch fails.
- The installed-app picker shows profile labels and preserves older unambiguous app-choice preferences.
- Updated the stale brightness note in the app UI to the corrected 1–100% range.
- Profile behavior remains unverified until tested on a device with a work or cloned profile configured.


### Release 0.41.0 — Previous-app recovery
- Added a process-memory-only history of the last two external foreground app package names.
- Excluded SAHAB, Android System UI, launchers, keyboards, and permission controllers.
- Added the natural Arabic command «ارجع للتطبيق السابق».
- The target is resolved through profile-aware AppCatalog matching. If multiple personal/work/clone copies exist, SAHAB asks for a choice rather than guessing.
- Home/SAHAB foreground returns the most recently observed external app; a command spoken inside an app resolves the app before it.
- Context expires after 30 minutes and stores package names only, not screen contents.


### Release 0.41.0 — Browser tab controls
- Added explicit new-tab and close-current-tab commands for Chrome, Samsung Internet, Firefox, Brave, and Edge.
- Restricts actions to an explicit browser package allowlist and accessible localized labels.
- Requires a unique clickable target and checks the screen signature after the action; if ambiguous or unverified, it does not report success.
- Next/previous tab selection remains open because browser tab ordering and active-tab semantics vary by version.
