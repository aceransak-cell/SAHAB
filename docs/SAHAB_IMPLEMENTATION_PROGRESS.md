# SAHAB Implementation Progress

**Current source version:** 0.28.0  
**versionCode:** 32  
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
- The code is therefore **not yet build-verified**. The next step is for the user to build version 0.28.0 and provide the complete build/test output.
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
