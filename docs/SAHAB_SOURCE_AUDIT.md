# SAHAB Source Audit — Phase A

**Audited baseline:** `main` at `1d1cd6eb25b5c6c9eb44a6ccfc29eac1f39597fe`  
**App version at audit start:** 0.23.0 (versionCode 27)  
**Package:** `com.sahab.assistant`

## Scope inspected

- `SahabVoiceService.kt`: recognition lifecycle, final/partial result dispatch, task sequencing, cancellation, TTS, output-volume policy, retry and status handling.
- `SahabBrain.kt`: compound ChatGPT, app launch, app search, web search, and write-then-send planning.
- `VoiceCommandParser.kt`: deterministic single-command grammar and Arabic matching normalization.
- `SahabAccessibilityService.kt`: screen reading, screen fingerprinting, gestures, target selection, text injection and verification.
- `ScreenContextMemory.kt` and `ScreenResultMemory.kt`: structural screen context and short-lived result/target references.
- `TaskExecutionState.kt` and `SkillMemory.kt`: task lifecycle and evidence-based local learning.
- `MainActivity.kt`, manifest and Accessibility service metadata: setup, permissions, camera/import flow and platform declarations.
- Existing parser, brain and learning-policy unit tests; Gradle configuration and changelog.

## Findings

### Strengths retained

1. The Android SpeechRecognizer path explicitly requests Arabic and supports the configured provider plus an opt-in local-only mode.
2. Partial results are displayed as status; command execution occurs from final results.
3. Compound task execution already uses checkpoints, cancellation generation, bounded retries and several observable postconditions.
4. Accessibility is the primary interaction mechanism; OCR is integrated locally.
5. Typed text payload extraction already preserves the original Arabic punctuation/diacritics in the tested compound flows.
6. Local learning stores action-shape counters rather than transcripts or message bodies.
7. The manifest declares the microphone foreground service and Accessibility capabilities needed by the current design.

### Architectural constraints

1. Speech interpretation is split between two ordered rule engines: `SahabBrain` for compound tasks and `VoiceCommandParser` for individual commands. The service coordinates both directly.
2. Arabic normalization was duplicated between those engines, creating drift risk.
3. The service is a large orchestration class combining recognition, task execution, device actions, speech output and retry policy.
4. Intent, command, task plan, action execution and outcome are not yet represented by one explicit interpretation boundary.
5. Screen structural context and result-target memory are separate stores with different fingerprints; references must continue to fail closed when their target snapshot is stale or mismatched.
6. The existing task executor has action-specific verification but no common typed result contract for succeeded, accepted-but-unverified, failed, cancelled and clarification-required outcomes.
7. The current rule-based parser is deterministic and should remain the compatibility fallback during migration; replacing it wholesale with an unmeasured model would be a regression risk.

### Known verification state

- The last reported CI run for 0.22.0 compiled/assembled and completed lint, but 4 of 55 unit tests failed. The failures were concentrated in long-press/ordinal/reference precedence and learning reliability.
- The 0.23.0 changes target those failures, but no subsequent build/test run has been reported.
- No new build, test, lint, or GitHub Actions run was started during this audit.

## Phase A outcome

The audit supports an incremental architecture migration rather than a rewrite. The first implementation introduces one shared Arabic matching normalizer and a typed interpretation boundary while retaining the existing parser and planner as deterministic backends. This reduces duplicated normalization and gives later speech, screen, and dictation phases a stable contract without changing the Android execution adapters.

## Risk controls

- Keep the original transcript separate from normalized matching text.
- Do not execute from partial speech hypotheses.
- Keep external services out of the default path.
- Do not infer that an Accessibility API return value proves the user-visible postcondition.
- Keep irreversible actions non-retryable after uncertain submission.
- Continue to require the user to run builds and tests.
