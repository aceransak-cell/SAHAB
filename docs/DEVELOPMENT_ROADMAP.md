# SAHAB Intelligence Roadmap

**Current source baseline:** 0.43.10 (versionCode 57), branch main.

This roadmap is the persistent implementation contract for the full seven-stage SAHAB upgrade. Keep existing working behavior unless a change is required to fix a documented defect. A checked source item does not imply a successful build or device validation.

## Release 0.15.0 — Automatic interaction and academic foundations

- [x] Add voice commands for battery percentage/charging state and current time, with optional TTS response.
- [x] Suppress TTS whenever ringer mode is silent/vibrate or media volume is below 10; keep command execution active.
- [x] Select TTS pitch and rate automatically from request context; no manual persona controls or extra buttons.
- [x] Add bounded offline arithmetic with precedence, parentheses, Arabic-Indic digits, percentages, and invalid/division-by-zero rejection.
- [x] Add curated safe chemistry and physics knowledge, including saponification and speed of light.
- [x] Add a small mathematics formula set and refuse dangerous chemistry/weapon/poison preparation requests.
- [x] Add unit tests for parsing, arithmetic, academic answers, and voice-style policy.
- [x] Expand the curated scientific corpus with cited academic references and unit-aware calculations (length, mass, volume, time, speed, temperature, pressure and energy).
- [x] Add a chemistry equation-balancing engine limited to ten benign classroom reaction patterns and a reviewed allowlist; unsupported reactions are refused.
- [ ] Verify voice gating, battery/time readings, and Arabic TTS on the physical device.
- [x] Keep builds, tests, and GitHub Actions manual.

## Release 0.11.0 — Verified interaction and contextual results

- [x] Read visible labeled interactive results aloud on request.
- [x] Keep a short-lived in-memory result list scoped to the current package and screen fingerprint.
- [x] Resolve ordinal selection against the freshly read result list; discard stale context after screen/app changes.
- [x] Verify screen changes after named clicks, ordinal clicks, and scroll gestures; do not blindly repeat an unverified action.
- [x] Require foreground-app verification before interacting with in-app search.
- [x] Mask password and sensitive verification-code fields before local OCR.
- [x] Add tests for candidate ranking, ephemeral result context, and Arabic app-name normalization.
- [x] Add a manual Android/OxygenOS device test matrix.
- [x] Keep builds, tests, and GitHub Actions manual.

## Release 0.10.0 — Additional roadmap foundations committed

- [x] Add a visible installed-app index in the app UI.
- [x] Disambiguate matching installed-app names instead of selecting the first fuzzy match.
- [x] Retain multiple launcher activities for the same package where Android exposes them.
- [x] Add offline search-label profiles for common apps.
- [x] Add calibrated quarter-, half-, and full-screen swipe commands.
- [x] Add named long-press and focused-keyboard dismissal commands.
- [x] Add a local-only speech recognition preference with an explicit system-provider fallback option.
- [x] Add a bounded privacy-filtered local diagnostics log and UI to view/clear it.
- [x] Add initial unit tests for voice command parsing.
- [x] Keep builds, tests, and GitHub Actions manual.

## Release 0.9.0 — Core foundation committed

- [x] Discover launcher applications through Android PackageManager and MAIN/LAUNCHER package visibility.
- [x] Resolve common Arabic aliases and installed launcher labels.
- [x] Never silently fall back to a browser when an app launch was requested.
- [x] Open a website only when the user explicitly asks for a site or supplies a direct domain.
- [x] Prefer Android on-device speech recognition when available; use the system recognizer otherwise.
- [x] Add Home, Back, and Recents global accessibility actions.
- [x] Add visible-node gesture fallback when an app exposes no clickable ancestor.
- [x] Add ordinal selection for visible interactive results.
- [x] Add YouTube and generic named-app search flows using the app's own search UI.
- [x] Add explicit search in the current app.
- [x] Store structural screen context locally without persisting visible text or screenshots.
- [x] Support spoken ordinal choice for multiple contact numbers; keep the final call confirmation with the user.
- [x] Preserve the existing speech watchdog, OCR, dictation, brightness, media, and explicit-send behavior.
- [x] Keep builds and GitHub Actions manual.

## Stage 1 — App intelligence

- [x] Dynamic launcher discovery without QUERY_ALL_PACKAGES.
- [x] Arabic aliases for common apps.
- [x] Add a user-visible installed-app index and disambiguation when multiple labels match.
- [x] Retain multiple launcher activities for the same package when Android exposes them.
- [x] Discover launchable apps across profiles returned by LauncherApps and launch the selected profile-specific component when Android exposes it.
- [ ] Validate work-profile and cloned-app discovery/launch on a device that actually has those profiles configured.
- [x] Verify foreground package after app launch and before in-app search interaction; expose a clear failure status.

## Stage 2 — Screen interaction and navigation

- [x] Home, Back, Recents.
- [x] Label-based click and gesture fallback.
- [x] Search-field typing and IME submit.
- [x] First-to-fourth visible interactive result selection.
- [x] Filter candidate controls by visibility, enabled state, label, minimum touch bounds, and basic accessibility role.
- [x] Refuse named-label clicks when multiple equally matching visible targets make the request ambiguous.
- [x] Complete source-side app-aware ranking for grouped result containers, generic result rows, and known app profiles; real-app ordering remains device-validation work.
- [x] Verify screen fingerprint changes after named clicks, ordinal clicks, and scrolls; never repeat these actions automatically when verification is inconclusive.
- [x] Add post-action screen-fingerprint checks for long press, drag, and Home/Back/Recents navigation; report inconclusive changes without automatic repeats.
- [x] Require explicit verified outcomes for skill learning; guard delayed task callbacks with a generation token so cancelled/stale tasks cannot continue after a new task starts.
- [x] Add long press, calibrated swipe gestures, and keyboard dismissal.
- [x] Add select-all, copy, and paste for focused editable fields.
- [x] Add drag gestures between two named visible elements.
- [x] Add text-range selection between two spoken anchor phrases in a focused editable field.
- [x] Replace coarse scroll steps with calibrated quarter/half/full-screen movement using bounded gesture distances.
- [x] Prefer native Accessibility scroll actions before a correctly directed touch-gesture fallback, preserving v5 scroll semantics.
- [x] Add conservative modal and Android permission-prompt detection; automation pauses and leaves all permission/dialog choices to the user.

## Stage 3 — App adapters and browsing

- [x] Generic app launch and generic app-search task skeleton.
- [x] YouTube in-app search path.
- [ ] Validate YouTube UI labels and keyboard behavior on real devices and app versions.
- [x] Add offline search-label profiles for WhatsApp, Telegram, Chrome, Instagram, Gmail, Maps, YouTube, Facebook, X, TikTok, Spotify, Reddit, LinkedIn, and Discord.
- [ ] Add deeper app-specific flows beyond search-label discovery; current adapters rank and locate results but do not yet implement full app-specific workflows.
- [x] Read visible labeled interactive candidates and resolve ordinal selection against a fresh in-memory list for the same screen.
- [x] Group descendant Accessibility text under its clickable result-row/card ancestor and expose each grouped row as one result candidate; ordinal clicks resolve the grouped label against a unique visible primary label and refuse ambiguity. Real-app ordering still requires device validation.
- [x] Add package-aware candidate ranking using positive result evidence and negative navigation/search-chrome evidence plus Accessibility roles/IDs; this remains ranking, not full container extraction.
- [x] Add explicit previous-app recovery using a short-lived package-only foreground history and profile-aware app launch.
- [x] Add safe explicit new-tab and close-current-tab actions for a fixed browser allowlist, with unique accessible targets and screen-change verification.
- [x] Add next/previous tab commands that act only on explicit accessible labels in the supported browser allowlist; unsupported or ambiguous browser layouts stop without substitute taps.
- [ ] Add deeper browser navigation; exact tab ordering and browser-specific controls differ across versions.

## Stage 4 — Intent, context, and task planning

- [x] Local rule-based task planner for ChatGPT, app opening, and app search.
- [x] Consolidate voice interpretation behind the typed `SahabBrain` boundary while keeping Android actions outside the interpretation layer.
- [x] Separate compound task models/planning from the central brain and remove the superseded intent interpreter.
- [x] Route the voice service through the central brain and keep original transcript payloads separate from normalized matching text.
- [x] Isolate skill-evaluation thresholds, evidence freshness and retry-budget policy from Android persistence.
- [ ] Expand central-brain tests to cover every intent domain, incomplete commands, mixed compound intents and confidence semantics.
- [x] Structural screen context (package, window class, structural signature).
- [x] Resolve ordinal references against the most recently read results while the same screen fingerprint remains active; refuse geometric fallback if the remembered semantic target is ambiguous or missing.
- [x] Parse «هذا/هذه/ذلك/تلك» as contextual references and resolve only the last verified target on the identical package and screen fingerprint; refuse stale or missing context.
- [x] Add an in-memory task state machine with step checkpoints, cancellation, and bounded retry tracking.
- [x] Resolve same-app contextual references only against fresh verified targets and identical screen signatures.
- [x] Add previous-app package recovery and verify the target package returns to the foreground.
- [x] Persist privacy-minimized interruption checkpoints across process death (step counts, timestamp and foreground package only); after recovery, require the user to repeat the task because task content is intentionally not persisted and unknown in-flight actions must never be replayed.
- [ ] Add true user-confirmed task continuation only if it can be implemented without persisting private task content or replaying non-idempotent actions.
- [x] Expand rule-based Arabic paraphrases for current-app search, app search, and writing to ChatGPT; open-ended language understanding and ambiguity clarification remain future work.
- [ ] Add on-device semantic model evaluation; no model artifact is bundled yet. Any optional network model must remain opt-in and never receive screenshots or private text by default.
- [x] Add privacy-minimized local skill outcome memory with success/failure counts and smoothed confidence estimates.
- [x] Adapt bounded task retry budget from previously observed skill outcomes, recording success only when the task's external effect is explicitly verified.

## Stage 5 — Speech and dictation

- [x] Continuous speech loop with watchdog, backoff, partial transcript display, and duplicate-result guard.
- [x] Prefer on-device Android recognizer when available.
- [x] Read results aloud only after the explicit «اقرأ النتائج» command; pause recognition during narration to prevent feedback.
- [x] Add explicit local-only / system-provider preference in settings.
- [ ] Add Arabic dialect and noisy-environment evaluation on representative device recordings.
- [x] Make dictation literal-first and require the explicit «يا سحاب» prefix before executing ordinary recognized commands during dictation.
- [ ] Add robust segmentation and recovery for very long multi-clause utterances across recognizer providers.
- [x] Request and release transient Android audio focus around spoken responses; stop narration and resume listening on external focus loss.
- [ ] Add device-specific battery/background diagnostics and validate focus behavior across TTS providers.

## Stage 6 — OCR and visual understanding

- [x] Local Tesseract Arabic OCR path.
- [x] Combine OCR output with Accessibility text on explicit screen-read request.
- [x] Preserve per-word OCR bounding boxes and confidence scores in a 30-second, process-memory-only cache.
- [x] Use Arabic + English Tesseract models for screen OCR and preserve iterator reading order for RTL text; first-use model downloads require internet.
- [x] Normalize Arabic-Indic and Persian digits in OCR output.
- [x] Mask password and sensitive verification-code fields before local OCR.
- [x] Map high-confidence OCR text lines to live clickable Accessibility containers, with coordinate scaling, uniqueness checks, and sensitive-region redaction.
- [ ] Add icon and visual-layout classification; OCR alone is not visual understanding.

## Stage 7 — Safety, reliability, and verification

- [x] Explicit send behavior and ACTION_DIAL call confirmation.
- [x] No automatic browser fallback for app requests.
- [x] No screen upload or screenshot persistence.
- [x] Verify named clicks, ordinal clicks, and scroll movement with fresh screen fingerprints; never blindly retry when verification is inconclusive.
- [x] Add verification callbacks for long press, drag, and Home/Back/Recents navigation.
- [x] Add a short-lived, memory-only SHA-256 duplicate-send guard across recognition sessions and remove automatic retries for compound sends.
- [ ] Complete per-action verified-outcome modeling for every task action and cross-app transition; duplicate-action fingerprints now guard each non-send task step in-process, while SendMessage retains its dedicated payload-aware guard.
- [x] Add local diagnostic log with privacy filtering and bounded retention.
- [x] Add unit tests for Arabic app-name normalization and screen candidate ranking.
- [ ] Add instrumented tests for installed-app ambiguity, managed-profile discovery, and actual Android launcher resolution.
- [x] Add task state-machine tests for checkpoints, cancellation, and bounded retries.
- [x] Add initial parser tests for scrolling, navigation, ordinal selection, explicit send, and contact commands.
- [x] Create the manual device test matrix for Android 16 / OxygenOS.
- [ ] Execute and pass the full manual device test matrix before claiming release readiness.
- [x] Record aggregate task outcomes without persisting transcripts, queries, messages, screen text, screenshots, or contact data.

## Voice-first holographic interface — unreleased source work

- [x] Replace the button-heavy home dashboard with a dark, voice-first holographic home surface.
- [x] Keep one explicit microphone start/stop fallback visible; hide secondary controls by default.
- [x] Reveal only the requested tools, settings, learning, or diagnostics panel after a matching spoken command.
- [x] Keep voice-UI shortcuts isolated from ordinary phone commands and do not intercept commands while dictation is active.
- [x] Drive hologram motion from the speech recognizer's RMS callback and assistant lifecycle state; throttle UI animation and level persistence.
- [x] Add unit coverage for Arabic show/hide/settings/learning/diagnostics aliases and ordinary-command pass-through.
- [ ] Run the manual debug build, unit tests, and lint; verify microphone animation and voice panel transitions on Android 16 / OxygenOS.
- [ ] Add a true spoken-output animation state only when the current TTS/audio-output lifecycle can report it reliably; do not infer speech output from text status alone.

## Release discipline

- Increment versionCode and versionName for each meaningful release.
- Read current files before every edit and preserve existing working features.
- Never run Gradle build, tests, or GitHub Actions automatically.
- Report unverified behavior as unverified until the user tests the APK.
