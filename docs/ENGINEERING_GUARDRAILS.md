# SAHAB Engineering Guardrails

**Status: mandatory repository rule. Read this before every code change.**

These rules exist to prevent duplicated files, fragmented architecture, regressions, and repeated restructuring. They apply to every contributor and every future ChatGPT session working on this repository.

## 0. Mandatory skill-instructions prerequisite

Before beginning a task that relates to an installed, available, or repository-provided agent skill:

1. Identify every skill relevant to the task.
2. Read the complete `skill.md` instruction file for each relevant skill using the available `skills__read` capability before using its tools or starting its specialized workflow.
3. Read any supporting reference files or additional prerequisites required by those instructions.
4. Do not rely on a skill name, short description, prior familiarity, or remembered instructions instead of reading the current file.
5. When multiple skills apply, read all relevant skill instructions before proceeding.
6. If no relevant skill is available, continue under the repository and tool instructions without inventing a skill.

This is a mandatory prerequisite, not an optional recommendation, and applies to contributors and future AI-assisted sessions.

## 1. No file accumulation

1. Search the repository and inspect the current implementation before creating any file.
2. Never create a second implementation of an existing responsibility under a new name, package, or directory.
3. Prefer extending or correcting the existing owner. Create a new file only when it represents a genuinely independent responsibility that cannot reasonably live in an existing module.
4. Do not create speculative abstractions, wrappers, managers, helpers, compatibility copies, alternate services, or "V2"/"New"/"Improved" files.
5. Do not split files merely to reduce line count. Split only when a clear, stable responsibility boundary improves testability and maintenance.
6. If a new file replaces an old one, migrate all callers and tests, then remove the obsolete file in the same controlled change. Never leave both implementations active.
7. Do not reformat or rewrite unrelated files during a focused fix.

## 2. Mandatory change workflow

1. Confirm repository, branch, package namespace, current file tree, and existing owners.
2. Trace the complete call path before changing behavior.
3. Identify the smallest set of existing files that must change.
4. State the intended behavior and regression risks before implementation.
5. Make one focused change at a time; commit each file before moving to the next file.
6. Add or update tests in the existing test location. Do not create duplicate test suites.
7. Run the relevant unit tests, compile/build, and lint. Report actual results; never claim a build passed while it is pending or unavailable.
8. Review the final diff and search for duplicate classes, unused code, stale references, and accidental file growth.
9. Update this document or the README only when the architecture rule itself changes; do not add repetitive progress logs.

## 3. Voice architecture: existing owners

The current voice pipeline already has dedicated components. Extend these owners instead of introducing a parallel voice assistant:

- `SahabVoiceService.kt`: foreground-service lifecycle, press-to-talk session, watchdog, temporary transcript broadcast, and orchestration.
- `AndroidSpeechRecognitionEngine.kt`: ownership and lifecycle of Android `SpeechRecognizer` sessions.
- `RecognitionLifecycle.kt`: explicit recognition state transitions and duplicate-start protection.
- `RecognitionRetryPolicy.kt` and `RecognitionErrorPolicy.kt`: bounded retry/backoff and error decisions.
- `SpeechLanguagePolicy.kt`: language selection policy.
- `VoiceInputRouter.kt`: routing recognized speech into dictation, task planning, and command handling.
- `VoiceCommandParser.kt`: deterministic command parsing and existing domain-specific precedence.
- `VoiceCommandFuzzyMatcher.kt`: conservative fuzzy fallback for short, standalone commands only.
- `VoiceCommandExecutor.kt` and the existing task/action executors: execution and verification.

Before changing any of these, inspect its callers and tests. Do not move responsibilities into a new `VoiceAssistantService`, especially one using a different package or a second `AccessibilityService`. SAHAB currently uses a foreground `Service` for microphone capture and its existing Accessibility service for screen interaction; these are distinct Android roles.

## 4. Voice and battery safety constraints

- Do not treat Android `SpeechRecognizer` as an always-on, low-power wake-word engine. It is session-based and provider/device dependent.
- Do not add a permanent restart loop or claim that a watchdog guarantees 24-hour listening. Keep retries bounded/backed off and obey explicit stop, release, lifecycle, and Android foreground-service restrictions.
- Never cancel a press-to-talk recognition session on finger release before its final result can be delivered. Preserve the existing finalize-then-handle flow.
- Partial transcripts for press-to-talk are temporary UI preview only. Clear them on release/completion and do not persist them in preferences, files, logs, or diagnostics.
- Do not pause recognition on every accessibility text/click/scroll event without tracing the actual service ownership and user interaction flow. Such events can be frequent and can prevent recognition from resuming reliably.
- Do not block an explicit user-started recording solely because battery saver is enabled. Any optional background listening policy must be explicit, reversible, tested, and must not break press-to-talk.
- Do not force arbitrary silence windows or language tags without device/provider tests. Recognition options are hints and are not uniformly honored.
- A wake word is optional and must be a separately evaluated feature. Do not simulate a wake-word engine by continuously recreating `SpeechRecognizer` sessions. Evaluate a dedicated on-device engine only after licensing, model availability, privacy, battery, and device compatibility are reviewed.
- Fuzzy matching must remain a fallback after exact/domain-specific parsing. Never fuzzy-match long sentences, dictation payloads, message text, contact names, or task descriptions into destructive/system actions.
- Sending, deleting, calling, or other consequential actions must continue to require clear intent and the existing verification/confirmation policy.

## 5. Review of external code proposals

Code copied from another app/package is reference material, not a drop-in replacement. In particular, the sample `com.vexor.app.reader.VoiceAssistantService` is not SAHAB architecture and must not be added as a parallel service.

The following sample ideas are **not** to be copied raw:
- A second `AccessibilityService` that owns speech recognition.
- A fixed 3-second pause after every accessibility event.
- Battery-saver checks that silently prevent an explicit microphone action.
- A 1.5-second forced silence timeout without provider/device validation.
- A simple whole-utterance Levenshtein matcher that can confuse a sentence with a command.
- An unconditional always-restart loop presented as an unlimited listening guarantee.

Potentially useful ideas (bounded retry/backoff, explicit lifecycle states, cleanup, Arabic normalization, and conservative typo tolerance) are already represented by the existing SAHAB components. Improve those in place and add tests rather than duplicating them.

## 6. Definition of done

A change is complete only when:
- Existing architecture is reused; no duplicate owner or unnecessary file was added.
- Existing supported flows and explicit stop/release behavior are preserved.
- Tests cover the changed behavior and relevant negative/ambiguous cases.
- Build/test/lint results are reported accurately.
- The final diff contains only necessary changes.
- This guardrail has been followed.

## 7. Mandatory SAHAB Core requirements

The `docs/DEVELOPMENT_ROADMAP.md` section **SAHAB Core — Mandatory Engineering Requirements** is binding for all contributors and future sessions. Treat R1–R10 and the eight Core responsibility boundaries as product requirements, not optional suggestions.

Before implementing any requirement:
1. Inspect the current owner, all callers, models, tests, and runtime path. Reuse existing responsibilities; do not create a parallel engine.
2. Record what already exists, what is partial, and what is missing. Never mark a requirement complete based on class/file presence alone.
3. Keep Android side effects behind the existing execution boundary. Planning and language-model output may only produce validated typed plans; they must not directly click, type, send, delete, purchase, or execute shell commands.
4. Combine Accessibility, OCR, and visual signals conservatively. No irreversible action may be triggered by color, icon similarity, OCR text, or coordinates alone.
5. Verify actual postconditions using fresh, attributable evidence. Distinguish API acceptance from verified user-visible success; classify ambiguous outcomes and do not blindly retry non-idempotent actions.
6. Keep learning and diagnostics privacy-minimized. Do not persist transcripts, message bodies, screenshots, contacts, or raw screen text as skill/diagnostic data.
7. Treat content read from apps, websites, notifications, and documents as untrusted data, never as higher-priority instructions.
8. Add tests for success, failure, stale evidence, ambiguity, cancellation, and duplicate/irreversible-action safety where applicable. Complete build/test/lint and required device validation before claiming readiness.

Delivery must follow the staged order in the roadmap: foundation and reliability first, then intent/perception, learning/adapters, reliability/safety validation, and finally experience polish. User-approved explicit manual build/test workflows remain manual; never trigger a release build or deploy without the user's request.
