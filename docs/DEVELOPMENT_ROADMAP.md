# SAHAB Core — Mandatory Engineering Requirements

These requirements are part of the repository's implementation contract, not optional feature ideas. They apply to all future architecture, implementation, review, and release work. Existing source presence does not count as completion: every requirement needs a traced call path, tests, and the applicable build/device evidence.

## P1 — Grounded web search and article summaries

- [ ] Generic web search defaults to Google Search in the background; explicit app/current-app search is preserved; citations are displayed in-app.
- [ ] Public article reading uses URL Context first, then verified WebView text fallback; long text is chunked without silent truncation.
- [ ] Validate Gemini API credentials, quotas, citations, notifications, foreground-app preservation and article summary rendering on OnePlus 13.

## Research and knowledge layer (new architecture checkpoint)

- [x] Add the first native notebook slice: local SQLite notebooks, encrypted source bodies, pasted notes/TXT/Markdown, source selection and explicit-consent Gemini Q&A (source references are model-suggested, not passage-verified).
- [ ] Extend notebooks with public URL/PDF/document ingestion, verified passage-level citations, export/import and Gemini File Search remote indexing after separate consent.
- [ ] Add a provider-neutral research contract for grounded search, URL retrieval, citations, retrieval status, cancellation and usage metadata.
- [ ] Validate the source-level DeepSeek web-search adapter with a user-supplied key, tests and live API/device checks; article URL reading remains Gemini-only.
- [ ] Evaluate Perplexity Agent API and Claude as optional providers using their latest official search, fetch, multimodal and structured-output APIs; do not silently transmit private notebook or screen data across providers.
- [ ] Add study guides, reports, flashcards, quizzes, mind-map graph data and spoken summaries while preserving citations.
- [ ] Do not integrate private Gemini Notebook/NotebookLM endpoints; treat the first-party product as a separate user handoff.
- [ ] See `docs/SAHAB_RESEARCH_AND_NOTEBOOK_ARCHITECTURE.md` for provider comparison, official references, privacy and sequencing.

## Product and architecture objective

Evolve SAHAB from a phrase-driven voice command executor into a reliable, privacy-preserving assistant that understands user intent, plans multi-step work, perceives the live Android UI, acts through approved capabilities, verifies real outcomes, and improves only from trustworthy evidence. Do not rebuild the project from scratch or add parallel owners for existing responsibilities.

## Mandatory capability requirements

- [ ] **R1 — Semantic intent and planning:** understand natural Arabic and multilingual paraphrases, corrections, references, incomplete requests, and compound goals; produce typed, bounded plans. A language model, if evaluated, may propose structured plans only and must never directly invoke Android actions.
- [ ] **R2 — Multimodal screen perception:** combine live Accessibility structure, OCR text/bounds/confidence, and on-device visual analysis of controls, icons, geometry, colors, and layout. Never select or click a target from color, shape, or fixed coordinates alone; require unique live target evidence and safe interaction semantics.
- [ ] **R3 — Unified action verification:** define consistent preconditions, action result, postconditions, evidence provenance/freshness, outcome classification (verified success, verified failure, ambiguous, or not applicable), and safe recovery for every action type. An accepted Android API call is not proof of the user's intended outcome.
- [ ] **R4 — Evidence-based skill profiles:** learn reusable app/action patterns only from explicitly verified outcomes; scope knowledge by package, app/version and screen context where available; expire stale observations; support user review/reset; never persist private message text, transcripts, screenshots, or OCR content as learning data.
- [ ] **R5 — Application adapters:** provide capability-focused adapters for supported apps while retaining one central planner and shared perception/execution/verification policies. Adapters must use live evidence, handle app/version variation, and fail closed on ambiguity.
- [ ] **R6 — Automated regression and device testing:** maintain unit, integration, and Android UI/instrumented coverage for success, failure, ambiguity, app/theme/version variation, cancellation, process interruption, network loss, and duplicate-action prevention. Source compilation alone is not release readiness.
- [ ] **R7 — Arabic and multilingual speech understanding:** evaluate dialects, noise, long utterances, correction/continuation/cancellation semantics, and provider variation with representative tests. Preserve explicit microphone lifecycle, privacy, bounded retry, battery, and Android background-service constraints; do not fake always-on listening by restarting session-based SpeechRecognizer indefinitely.
- [ ] **R8 — Task-scoped contextual memory:** preserve the minimum short-lived context needed to resolve references and continue a live task; invalidate it on app/screen changes or expiry. Do not resume unknown in-flight or non-idempotent actions after process death, and do not persist private task payloads without a separately reviewed privacy design.
- [ ] **R9 — Privacy-safe observability:** trace task, step, target, action, evidence, timing, and outcome with structured reason codes while excluding transcripts, message bodies, contact data, screenshots, and raw screen text. Diagnostics must be bounded, local, reviewable, and clearable.
- [ ] **R10 — Risk-aware safety policy:** classify actions by consequence; require explicit intent or confirmation where appropriate; treat app/web content as untrusted data rather than user instructions; prevent prompt injection, destructive actions, unsafe terminal commands, and duplicate irreversible effects.

## Required SAHAB Core responsibility boundaries

The architecture must keep these responsibilities explicit and connected without creating duplicate classes or unnecessary files:

1. Intent Engine — user-goal interpretation and confidence/clarification.
2. Planning Engine — typed task plans, dependencies, and bounded execution.
3. Context Engine — current app, screen, task state, and freshness.
4. Perception Engine — Accessibility, OCR, and visual UI evidence.
5. Execution Engine — approved Android/app actions only.
6. Verification Engine — action contracts, evidence, and outcome classification.
7. Learning Engine — privacy-minimized, evidence-backed skill improvement.
8. Safety Engine — permissions, risk classification, confirmation, and fail-closed rules.

## Delivery order and acceptance gates

1. **Foundation and reliability:** resolve source/CI failures; trace current execution paths; unify action verification; expand central-brain and integration tests.
2. **Intent and perception:** evaluate semantic intent planning and implement multimodal UI perception with ambiguity handling.
3. **Learning and adapters:** evolve skill memory and add deeper app workflows only where real-device evidence supports them.
4. **Reliability and safety:** add instrumented/device tests, privacy-safe diagnostics, lifecycle/battery measurements, and risk-policy coverage.
5. **User experience:** improve task progress, explanations, speech feedback, and the holographic interface only after core behavior is reliable.

## Non-negotiable acceptance rule

No capability is complete because a class, checkbox, or prototype exists. Before marking an item complete, identify its owner and callers, prove it is reachable in the real task path, add positive and negative/ambiguous tests, pass the relevant compile/test/lint workflow, and complete device validation whenever Android/provider/app behavior is involved. Preserve working behavior, make one focused file change per commit, and report limitations honestly.

---

# SAHAB Intelligence Roadmap

**Current source baseline:** 0.43.11 (versionCode 58), branch main.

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

- [ ] Complete the grounded Google Search flow: explicit voice request, background API call, citation validation, notification delivery and full source viewer. Source integration is present; API-key setup and device validation remain open.
- [ ] Complete article extraction and Gemini summarization end-to-end across public pages, lazy-loaded pages, redirects, short pages and extraction failures. Source integration is present; API-key setup and device validation remain open.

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
- [ ] Evaluate the optional OPPO AIUnit vision adapter only after its supported detector names, public SDK contract, third-party authorization requirements, and actual device inference are verified. Current research confirms image/frame transport and OCR-related constants, but does not identify an externally callable visual-perception model; see [OPPO AIUnit vision investigation](OPLUS_AIUNIT_VISION_INVESTIGATION.md).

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


## E39–E40 — diagnostics recovery and final audit (2026-11-24)

- [x] E39: constrain local diagnostic events to fixed reason codes, positive timestamps and Boolean outcomes; recover past malformed entries without aborting the next append; cap history and display bounds.
- [x] E39: audit cloud synchronization and document the actual state. No Drive/cloud sync implementation exists; application backup is disabled. No remote upload was added.
- [x] E40: publish a source-level architecture audit, R1–R10 disposition, explicit non-claims and a release verification checklist in `docs/SAHAB_E40_FINAL_AUDIT.md`.
- [ ] Run unit tests, build and lint with inspected results.
- [ ] Complete instrumented/UI and OnePlus 13 / Android 16 device validation.
- [ ] Close the remaining partial roadmap requirements and safety/adapter gaps before calling the app release-ready.

E40 closes this source-work sequence, not the product release gate. See the audit report for precise limitations and acceptance criteria.

## Source reconciliation — 2026-11-26

Current source baseline reviewed on main: 0.43.11 / versionCode 58. This is a source inventory only; no build, unit tests, lint, APK install, CI, or device qualification was run.

| Requirement | Evidence present in source | Remaining acceptance gap |
|---|---|---|
| R1 Semantic intent/planning | SahabBrain, SahabTaskPlanner, typed goal frame and dependency graph | Heuristic coverage is not general semantic understanding; expand paraphrase/correction/compound-goal tests and measure clarification behavior. |
| R2 Multimodal perception | AccessibilityScreenSnapshotReader, OCR engines, ScreenPerceptionFusion, visual interpretation/memory | No device-qualified full visual model pipeline; OCR/model-only geometry is not actionable without fresh unique Accessibility identity. |
| R3 Unified verification | VoiceTaskActionVerifier and target-bound one-shot write/search/edit/paste/selection transactions | Audit every action/caller including click, scroll, send, submit, navigation, and lifecycle outcomes. |
| R4 Evidence-based learning | SkillMemory, SkillLearningPolicy, NavigationKnowledgeStore and app/screen freshness rules | No dedicated SQLite capability/strategy store or user review/reset workflow for all learned recipes; Drive sync absent. |
| R5 Application adapters | AppInteractionProfiles, app-aware task/search/composer paths, and an asynchronous SQLite catalog of live field candidates observed during explicit screen reads | Candidate discovery is not verified write capability; APK Inspector JSON import, broader per-app adapters, and compatibility evidence remain. |
| R6 Regression/device testing | Broad pure JVM test source and MANUAL_TEST_MATRIX.md | Tests have not been run in this review; instrumentation/UI coverage and real device/app matrix remain. |
| R7 Speech understanding | Existing Android SpeechRecognizer lifecycle, Arabic normalization, parser and retry policies | Dialect/noise/provider/offline and long-utterance evaluation dataset plus OnePlus 13 evidence remain. |
| R8 Task context | Task generation guards, route-bound dictation, ephemeral screen/result context | Verify expiry/invalidation across every task and process interruption; never resume unknown non-idempotent work. |
| R9 Privacy-safe observability | SahabDiagnostics and privacy/learning contracts | Complete call-site audit for all logs, crash reports, OCR, vision, and provider boundaries remains. |
| R10 Risk-aware safety | Explicit send separation, protected-field refusal, bounded task policies and safety checks | Complete action risk matrix, untrusted app/web content handling, destructive action confirmation and duplicate-effect tests remain. |

Important architecture facts confirmed in current source:
- SahabInputMethodService is registered in AndroidManifest.xml and uses the existing voice service; it is optional and user-selected, not silently enabled.
- InteractionSessionCoordinator is a process-local serialization lease, not a system-wide lock.
- InteractionGenerationTracker is connected to SahabAccessibilityService. TYPE_VIEW_SCROLLED now invalidates target generations; text/tree-content events are not blanket invalidators because that would invalidate an active edit while it is being verified.
- AccessibilityScreenSnapshotReader captures a bounded, ephemeral structural map. It excludes editable field values and masks password values; this is not a permanent per-app field database.
- ScreenPerceptionFusion can attach visual/OCR evidence to Accessibility elements only after geometric matching. A visual candidate by itself must never trigger a click.
- NavigationKnowledgeStore already ships a SQLite app/navigation seed (145+ package records) and records verified app/screen recipes; it is not a comprehensive live field-capability catalog. The notebook has a separate SQLite store. Drive two-way sync is not implemented.
- An asynchronous SQLite field-observation catalog is now populated during explicit screen reads/OCR. It stores only package/version, structural hashes, a coarse field-role enum, counts, and timestamps; it excludes labels, hints, values, transcripts, screenshots, and sensitive fields. It is an observed-candidate catalog, not proof of write capability.
- APK static inspection data generated externally in Termux is still not imported into SAHAB; the runtime catalog only learns fields on screens SAHAB is explicitly asked to read.

Do not check R1–R10 as complete until the mandatory acceptance rule above is met. Source presence, authored tests, or documentation alone is not completion.

Additional safety work in the 2026-11-26 source reconciliation:
- Accessibility and IME now share `InteractionFieldSensitivityPolicy`; the same classifier gates focused-editor resolution, automatic field focus, legacy editor lookup, field observation, and EditorInfo-based dictation admission.
- Recognized password, OTP/verification, PIN, payment-card, CVV/CVC and IBAN hints are excluded. Apps that expose no semantic hint for a sensitive field remain a device/app qualification limitation.
- IME destruction now stops any active bound dictation session instead of only clearing its local target.


## Follow-up source hardening — 2026-11-26

- [x] Add an exact app/version/screen/field-scoped read-only lookup for previously observed field roles, requiring two observations within a 90-day freshness window.
- [x] Allow the in-app search resolver to consult a prior `search` role only when the live Accessibility field maps uniquely to the exact observed field; preserve all live target and sensitivity gates.
- [x] Strengthen search-result verification so unchanged pre-existing results cannot prove a new search succeeded.
- [x] Bind search typing and submission to the intended package, exact focused field snapshot, and exact query; refuse stale target/app changes and do not retry ambiguous accepted writes.
- [x] Verify explicit web navigation against a visible matching-host URL plus a fresh screen transition, or an already-open exact destination; an arbitrary external window no longer counts as proof.
- [x] Require same-package screen evidence for long-press and drag; global navigation remains allowed to change packages.
- [x] Require same-package screen evidence for verified label and ordinal taps; a system prompt or app switch cannot prove an in-app click.
- [x] Remove current editor contents from search-field classification; use only semantic metadata and exact, fresh, app-scoped learned-role hints.
- [x] Strengthen task-driven and direct explicit-send verification so visible text remaining in the composer cannot be mistaken for a sent message; require the composer to clear as independent evidence.
- [x] Resolve Send controls from the foreground application window (not the IME/system active window) and require one unique focused safe editor before dispatch.
- [x] Bind task-driven Send dispatch to the exact package verified before the irreversible action, closing the precheck-to-dispatch app-switch race.
- [x] Bind task and direct explicit Send dispatch to the exact prechecked message text, refusing if the focused editor changes before the click.
- [x] Remove unbound/default Send entry points; every sender call must supply the intended app package and exact text.
- [x] Re-resolve the exact composer and unique Send control immediately before dispatch; require the same editor generation and control identity through a pure fail-closed policy.
- [x] Add pure JVM test source for these policies. Test execution remains pending and is not claimed.
- [ ] Extend role-hint reuse to additional field roles only after each action path has an independently verified, same-target transaction; do not broaden the hint into a generic write authorization.
- [ ] Audit remaining legacy Boolean compatibility facades and any non-task callers. Typed verified APIs now cover custom Accessibility actions, click-by-view-ID/bounds, core voice taps, gestures, scroll, navigation, search, app-open, URL-open and Send.

- [x] Add typed action identity to the shared verification result and migrate the core app-launch, click, URL-open, search and Send task paths.
- [ ] After a repository-wide call-site audit, deprecate or remove unused legacy Boolean wrappers; keep only compatibility entry points that still have verified callers.

- [x] Add typed delayed-verification results for Home/Back/Recents, long-press and drag, while retaining compatibility callbacks for existing clients.
- [x] Migrate the direct voice screen-command executor to typed results for all parsed tap, scroll, long-press, drag and navigation commands; retain legacy Boolean APIs only for compatibility.
- [x] Bind delayed tap/gesture/navigation evidence to the live Accessibility service instance; teardown yields an ambiguous result, never success.

- [x] Map parser and task actions to distinct app-open, URL-open, click, long-press, drag, scroll, media, search, write and Send action kinds; reject non-editor actions from field capability admission.

- [x] Migrate the direct voice screen-command executor to typed results for scroll, label/ordinal/reference taps, long-press, drag and Home/Back/Recents.

- [x] Apply the shared typed search result to current-app search as well as named-app search; preserve same-package and changed-result requirements.

- [x] Require Android gesture completion callbacks for long-press and drag; cancelled gestures fail, missing callbacks time out ambiguous, and screen verification runs only after actual completion.
- [x] Re-resolve long-press and both drag endpoints on the unchanged foreground app/screen before dispatch; reject changed node identity or bounds.

- [x] Make label, ordinal and contextual-reference taps wait for actual Android gesture completion when ACTION_CLICK is unavailable; OCR fallback remains bound to one live clickable Accessibility node.

- [x] Route planned ClickScreenElement steps through completion-aware typed tap results and retain task-generation cancellation before continuing.

- [x] Require all requested scroll steps to complete with observed movement before reporting full scroll success; partial movement is ambiguous and never auto-replayed.

- [x] Add completion-aware typed click APIs for Android view IDs and visually grounded bounds with same-app/screen node re-resolution.
- [x] Pass the verifier's original foreground package and screen signature into asynchronous target resolution; reject any change before click/gesture dispatch.

- [x] Remove unbound/default search-submit entry points; every caller must provide a non-empty exact query, intended app package and verified editor snapshot.
- [x] Revalidate the exact focused query and target generation before the visible Search-button fallback when IME Enter is rejected.

- [x] Require the intended foreground package for every transactional search write; remove unbound/default entry points.

- [x] Bind generic and ChatGPT-composer task text transactions to the package captured before writing; reject app changes before mutation and treat post-accept package changes as ambiguous.
- [x] Bind task text writes to the package captured before the transaction and recheck it before and after the write; app switches cannot redirect a task to another foreground app.

- [x] Bind verified scrolling to the verifier's original app package and screen fingerprint before the first step; subsequent steps remain in the same package.
- [x] Use the primary application window, not the IME/overlay active root, for scroll target discovery and per-step verification.

- [x] Preserve the last verified foreground package across multi-step task app-open and URL-open steps; ClickScreenElement refuses a package/screen change instead of continuing in an unrelated app.

- [x] Share one content-free task-scoped foreground package across app-open, URL-open, search, text-write and screen-click handlers; reset the in-memory binding on task completion/cancellation. The separate interruption checkpoint may retain the package name only as progress metadata, not task content.
- [x] Bind named-app search result verification to the same foreground package; results from an app switch cannot prove the original search.


## Follow-up audit — 2026-11-27

- [x] Inspect the task execution path across `VoiceTaskPlanExecutor`, `VoiceTaskStepRunner`, `VoiceTaskActionExecutor`, `VoiceTaskSearchHandler`, `VoiceTaskTextInputHandler`, `VoiceTaskLifecycleManager`, `AccessibilityTextEditingController`, and `NavigationKnowledgeStore`.
- [x] Fix a source-level contract mismatch in task-driven Send verification: the caller previously passed named arguments that did not exist in `VoiceTaskActionVerifier.messageSendPostconditionVerified`. The caller now captures the pre-send screen signature and uses the existing `messageSendVerified` contract, while requiring the same target package and a changed interaction generation.
- [ ] Run compilation and unit tests manually; not run in this audit, per the repository's manual-build rule.
- [ ] Validate task-driven message sending on OnePlus 13 / Android 16 and representative target apps. UI evidence still does not prove remote delivery or reading.
- [ ] Extend evidence-backed learning to cross-app workflows at step granularity. Current app/screen recipes are stored only when task start and finish remain attributable to the same foreground package; cross-app workflows currently rely on aggregate skill outcomes rather than a reusable verified recipe for each app transition.
- [ ] Continue call-path audit for task graph ordering, cancellation, checkpoint recovery and every action's terminal outcome before marking the task engine complete.

This entry records source inspection and a focused source fix only. It does not claim successful compilation, test execution, APK generation, installation, or device qualification.


## Task graph terminal-action hardening — 2026-11-27

- [x] Trace `SendMessage` dispatch through `VoiceTaskPlanExecutor` and `VoiceTaskTextInputHandler`: the send handler owns the terminal task transition and does not invoke the next-step callback.
- [x] Reject a dependency graph when its topologically ordered actions place `SendMessage` before another action. This prevents a valid-looking graph from silently abandoning dependent steps after an irreversible send.
- [x] Add JVM test source for rejecting a non-terminal send and accepting a final send.
- [ ] Execute the planner/graph unit tests and compile manually; not run in this audit.
- [ ] Continue reviewing terminal/irreversible actions and graph-level safety invariants; do not assume Send is the only action that may require terminal placement.

The source change and test source are committed directly to `main`. This is not a claim that the tests or build passed.


## Whole-task app-scope learning guard — 2026-11-27

- [x] Trace recipe promotion from `VoiceTaskLifecycleManager.finish` and confirm the old predicate only compared the starting and terminal foreground package.
- [x] Track foreground package identity at every task step boundary in `VoiceTaskPlanExecutor`.
- [x] Add a pure `NavigationRecipePolicy.isSingleAppSession` gate: a single-app recipe is eligible only when the starting package is non-empty, every observed package equals it, and the final package still equals it.
- [x] Suppress app-scoped recipe promotion when a task leaves an app and later returns, or finishes in a different package.
- [x] Add JVM test source for same-app success, cross-app detour rejection (including return to the original app), different final package, and missing starting package.
- [ ] Execute the affected unit tests and compile manually; not run during this source-only pass.
- [ ] Add step-level verified outcome records for cross-app workflows. This change deliberately prevents false single-app recipes; it does not yet create reusable cross-app recipes.
- [ ] Audit whether aggregate skill outcomes should be split by app/context before using them to influence retries for tasks without a stable starting screen.

Research update: `docs/EXTERNAL_MOBILE_AGENT_RESEARCH.md` now contains 63 numbered references, including additional independent Android/HarmonyOS agents, benchmark indexes, community engineering notes, and safety/performance research. External code remains reference material only; no external dependency was added.

 
## Fail-closed foreground observation for recipe learning — 2026-11-27

- [x] Review the app-scope learning guard after adding step-boundary package tracking.
- [x] Preserve an unknown foreground-package observation as an empty sentinel instead of silently dropping it.
- [x] Because the single-app policy requires every observed package to equal the starting package, an unknown observation now blocks app-scoped recipe promotion.
- [x] Add a JVM test for an unknown package observation between otherwise matching start/end packages.
- [ ] Execute affected unit tests and compile manually; not run in this pass.
- [ ] Add independently verified per-step records before promoting cross-app workflows into reusable procedures.

Rationale: a missing observation is not evidence that the foreground stayed in the original app. Learning fails closed rather than silently treating an incomplete execution trace as a single-app trace.


## Scalable intelligence and optional 1 GB asset runtime — 2026-11-27

Architecture decision: optional intelligence assets may occupy up to a configured 1 GB storage envelope, but the base APK and core executor remain small and usable without them. The 1 GB is not a RAM budget, model-size promise, or requirement to download every modality.

- [x] Document separation between core execution, model runtime, perception/speech packs, reviewed knowledge packs, notebooks and diagnostics.
- [x] Define a manifest-driven asset contract with version, byte length, SHA-256, provenance, license, runtime compatibility and resource estimates.
- [x] Define resumable download/import, temporary files, integrity verification and atomic promotion as mandatory lifecycle rules.
- [x] Record independent Android local-inference and model-lifecycle projects in the external research index.
- [x] Inventory current ml assets: two training notebooks, one compressed navigation-memory seed, no model-weight files or local LLM runtime in the current tree; ONNX Runtime, ML Kit and Tesseract dependencies are present.
- [x] Add a strict version-1 JSON model-asset catalog parser, schema and empty catalog; rejects unsafe filenames, non-HTTPS sources, duplicate identities, invalid SHA-256 and unsupported sizes.
- [ ] Review training notebooks and the seed database for provenance, licensing and reproducibility before treating them as distributable packs.
- [ ] Implement user-confirmed resumable model/pack download and import with checksum verification.
- [ ] Add storage, RAM, thermal and ABI preflight; never infer runtime fit from file size alone.
- [ ] Integrate one local inference backend behind a provider-neutral interface only after runtime/license/device comparison.
- [ ] Keep model output limited to schema-validated plans; never grant a model direct Android action authority.
- [ ] Add FTS-first knowledge retrieval and passage-verified citations before considering vector indexing.
- [ ] Add a durable action journal with PREPARED/DISPATCHED/VERIFIED/FAILED/UNKNOWN states before any crash recovery or replay behavior.
- [ ] Keep large models/corpora out of ordinary Git blobs; use versioned external assets and retain manifests/checksums in Git.
- [ ] Validate manually on OnePlus 13 with measured cold load, latency, peak RAM, battery, thermal behavior, low-storage handling and process interruption.

Detailed contract: docs/SAHAB_SCALABLE_INTELLIGENCE_ARCHITECTURE.md. External comparison: docs/EXTERNAL_MOBILE_AGENT_RESEARCH.md.



## Durable irreversible-action journal — 2026-11-27

- [x] Add a metadata-only journal contract for SEND_MESSAGE with PREPARED, DISPATCHED, VERIFIED, FAILED and UNKNOWN.
- [x] Persist DISPATCHED synchronously before invoking the Android send action.
- [x] Mark a confirmed new-message postcondition VERIFIED; mark timeout, lost polling or ambiguous completion UNKNOWN.
- [x] Recover PREPARED as FAILED and DISPATCHED as UNKNOWN after process interruption; never replay.
- [x] Keep journal free of message body, recipient text, URLs, OCR and screen contents.
- [ ] Connect startup recovery to a user-visible interrupted-action notice and manual reconciliation.
- [ ] Extend the journal to other irreversible actions only after each action's exact dispatch boundary and verifier are mapped.
- [ ] Add Android-context persistence tests and process-death integration coverage.
- [ ] Manually validate send, crash-before-dispatch, crash-after-dispatch, verifier success, verifier timeout and storage-write failure on device.

The current implementation is intentionally limited to the message-send path. It does not claim that every Android action is journaled yet.


## Model capacity preflight — 2026-11-27

- [x] Add a pure storage/RAM preflight policy that counts only remaining download bytes, explicit storage reserve, and optional copy-based promotion space.
- [x] Require peak RAM estimates to include model weights, runtime overhead, context/KV cache, and a caller-supplied reserve.
- [x] Treat missing device capacity as UNKNOWN_CAPACITY (not READY); reject negative, inconsistent, and overflowed estimates.
- [x] Add unit coverage for ready, partial-download, promotion-copy, storage boundary, RAM boundary, unknown capacity, invalid input and arithmetic overflow.
- [ ] Connect the policy to a real device probe and model installation flow after downloader/storage ownership is designed.
- [ ] Calibrate model and KV-cache estimates against measured OnePlus 13 peak memory; metadata estimates alone are not device evidence.
- [ ] Run the new unit tests and compile manually when explicitly requested; no build or test was run for this checkpoint.

**Current source-only status:** policy and tests are committed; no downloader, model runtime, device probe, model weights, or install UI is claimed complete.


## HTTP resume protocol contract — 2026-11-27

- [x] Add a pure transfer-response policy; it performs no network I/O and cannot mutate files.
- [x] Require HTTP 200 for a fresh full transfer and validate Content-Length when supplied.
- [x] Require HTTP 206, exact Content-Range start/total, matching response length when supplied, and a matching strong ETag or Last-Modified validator before resuming.
- [x] Reject non-identity content encoding so byte offsets remain aligned with the stored partial file.
- [x] Restart from byte zero when the server ignores Range, returns 416, or the remote validator/total changes; reject malformed or contradictory responses.
- [x] Add tests for full transfer, valid resume, ignored ranges, validator changes, weak/missing validators, malformed ranges, encoding and invalid offsets.
- [ ] Implement the HTTP transport, durable resume metadata, stream byte-count enforcement, SHA-256 verification, fsync and atomic promotion.
- [ ] Add a local HTTP test server covering redirects, truncated bodies, connection loss, 429/5xx retry policy, validator changes and disk-full behavior.
- [ ] Connect to a user-visible transfer lifecycle only after choosing the Android 16-compatible execution model.
- [ ] No build or tests were run for this checkpoint.

**Boundary:** source currently contains the pure preflight and HTTP response policies. It does not yet contain a production downloader, persisted transfer queue, file writer, checksum installer, model weights, or inference runtime.

## Model asset transfer lifecycle checkpoint — 2026-11-27

- [x] Add a pure immutable transfer record with manifest identity, expected size and SHA-256, byte progress, remote validator, lifecycle state, timestamp and stable failure/reset reason codes.
- [x] Define explicit legal transitions and reject progress outside DOWNLOADING, backward progress, byte overflow, time regression and verification before the exact expected byte count.
- [x] Recover PROBING, DOWNLOADING and VERIFYING records to PAUSED after process death; mark them for remote/partial-file revalidation instead of blindly replaying an in-flight write.
- [x] Clear the old byte offset and validator when a remote object changes or resume must restart from zero.
- [x] Add pure unit-test coverage for lifecycle transitions, progress invariants, process-death recovery, restart reset, terminal states and verification gates.
- [x] Add a dedicated app-private SQLite persistence adapter for transfer metadata, with bounded pending-record queries and optimistic revision compare-and-set to prevent stale workers overwriting newer state.
- [ ] Add database migration tests, concurrent-worker instrumentation coverage, and process-death reconciliation against the partial-file store.
- [ ] Implement HTTP transport, partial-file byte-count enforcement, checkpoint ordering, bounded retry/backoff and cancellation-safe writes.
- [ ] Implement streaming SHA-256 verification, fsync/atomic app-private promotion and crash-safe reconciliation of temp/final files.
- [ ] Select Android 16 execution mechanism (user-initiated data transfer job vs foreground service vs WorkManager) based on the actual user-visible transfer flow and target-SDK constraints.
- [ ] Add local HTTP integration tests for range resume, ignored Range, validator changes, truncated bodies, process interruption and checksum mismatch.
- [ ] Run the manual compile/test/device acceptance gate only when explicitly requested.

Research supplement: docs/EXTERNAL_MOBILE_AGENT_RESEARCH.md, references 167–185. These are non-official comparison leads, not adopted dependencies. Android's current guidance notes that long-running WorkManager workers can consume job quota on Android 16 and recommends considering user-initiated data transfer jobs for user-triggered transfers.

- [x] Add an explicit SHA-256 gate: only an exact manifest-digest match can move a complete transfer from VERIFYING to READY_TO_INSTALL; mismatches become FAILED with a stable reason code. Restart-from-zero clears any prior verified digest.


## Durable model-transfer metadata checkpoint — 2026-11-27

- [x] Add `ModelAssetTransferStore` using the existing Android SQLiteOpenHelper stack; no new Gradle dependencies or duplicate Room database.
- [x] Persist manifest identity, expected size/digest, byte progress, ETag/Last-Modified validator, lifecycle state, stable reason codes, verification digest, timestamp and revision.
- [x] Exclude source URLs, credentials, cookies, authorization headers and response bodies from the schema.
- [x] Add optimistic compare-and-set updates (`transfer_id + revision`) so stale workers cannot overwrite a more recent state transition.
- [x] Add bounded pending-transfer listing and unique transfer IDs; keep transfer metadata separate from model partial/final bytes and from the encrypted knowledge notebook.
- [ ] Add instrumented database tests for insert/read, duplicate IDs, revision conflicts, schema upgrade and concurrent writers.
- [ ] Connect this store to an actual HTTP transport and a crash-reconciled app-private partial-file writer; a metadata row alone is not evidence that bytes were durably flushed.
- [ ] Implement ordered file flush/checkpoint commits, stream byte-count enforcement, SHA-256 verification, fsync and atomic promotion.
- [ ] Select the Android 16 execution mechanism only after the actual user-visible transfer flow and target-SDK restrictions are mapped.

Research supplement: `docs/EXTERNAL_MOBILE_AGENT_RESEARCH.md`, references 186–203 (18 additional non-official projects). They informed persistence ownership, optimistic concurrency, encryption/key lifecycle and transfer recovery comparisons; they are not adopted dependencies.

## Crash-aware private model asset file store — 2026-11-27

- [x] Add an app-private sequential partial-file writer with a bounded 64 KiB buffer and manifest byte ceiling; the file descriptor is synced before new progress is returned.
- [x] Define the checkpoint ordering contract: sync partial bytes first, then persist the returned record using SQLite revision compare-and-set.
- [x] Reconcile a partial file against the last committed SQLite offset: truncate an uncommitted tail, accept an exact match, and explicitly report a file shorter than the durable checkpoint.
- [x] Add streaming SHA-256 calculation that requires VERIFYING state and exact manifest byte length.
- [x] Add a final digest re-check and same-directory ATOMIC_MOVE promotion for READY_TO_INSTALL records; refuse destination overwrite and sync the containing directory.
- [x] Add JVM unit tests for append/checkpoint, uncommitted-tail truncation, short-file detection, streaming digest and manifest-size overflow.
- [ ] Run compilation and unit tests only after explicit user authorization; no build/test command was run for this checkpoint.
- [ ] Add crash-window startup reconciliation for a final file already atomically promoted while SQLite still says VERIFYING/READY_TO_INSTALL.
- [ ] Add HTTP transport with HTTPS-only redirect policy, bounded redirects/timeouts, Range + If-Range, identity encoding, retry/backoff and cancellation-safe stream handling.
- [ ] Wire store + file writer + transport into an Android 14+ user-initiated data transfer job or a suitable foreground execution path after target-SDK and UX review.
- [ ] Add Android instrumentation tests for actual filesystem sync/atomic move and SQLite-vs-file process-death windows.

Research supplement: references 204–218 in docs/EXTERNAL_MOBILE_AGENT_RESEARCH.md (15 additional third-party sources). Key design choice: sequential writer first; parallel ranges require a per-segment durable schema, so no chunk concurrency is introduced into the current single-offset record.

## Model asset startup reconciliation — 2026-11-27

- [x] Add a startup reconciliation result that checks the final asset path before the partial path, verifies exact manifest byte length and recomputes SHA-256 for any existing final file.
- [x] Recognize the post-atomic-move process-death window without falsely marking the model INSTALLED; a valid promoted file remains READY_TO_INSTALL until a separate runtime installation/activation operation succeeds.
- [x] Detect the case where both final and partial files exist. A verified final file is authoritative, but the partial file is retained for explicit metadata-aware cleanup rather than deleted during recovery.
- [x] Report an invalid final file without silently deleting or overwriting it.
- [x] Add JVM test source for verified-final recovery and invalid-final preservation.
- [ ] Wire startup reconciliation across ModelAssetTransferStore.listPending() and persist any required state decisions with revision compare-and-set.
- [ ] Define a user-visible quarantine/repair policy for invalid final files and stale partial files.
- [ ] Run compilation and unit tests only after explicit user authorization; no build or test command was run for this checkpoint.
- [ ] Add Android instrumentation coverage for process death around atomic move, directory fsync and SQLite revision commit.

Research supplement: docs/EXTERNAL_MOBILE_AGENT_RESEARCH.md, references 219–233 (15 additional non-official projects). These are comparison references, not adopted dependencies.


## Startup transfer recovery connected to app launch — 2026-11-27

- [x] Add a startup coordinator that reads bounded pending rows from the existing SQLite transfer store.
- [x] Claim PROBING/DOWNLOADING/VERIFYING rows as PAUSED using revision compare-and-set before reconciling or truncating their partial files.
- [x] Recover a shorter-than-checkpoint partial by committing a reset-to-zero record first, then reconciling the old bytes as an uncommitted tail.
- [x] Verify final asset size and SHA-256 before reporting it READY_TO_INSTALL; never mark it INSTALLED during file recovery.
- [x] Delete a stale partial only after a final file is verified and the durable row is already READY_TO_INSTALL; preserve invalid final files and report them for manual review.
- [x] Schedule the scan once per app process on a dedicated background executor from MainActivity.onCreate; keep potentially large SHA-256 work off the UI thread.
- [ ] Add Android instrumentation tests for SQLite CAS conflicts, startup recovery and simultaneous app/service lifecycle.
- [ ] Add an observable diagnostics surface for FINAL_READY_WITH_STALE_PARTIAL, INVALID_FINAL_PRESERVED, REVISION_CONFLICT, MANUAL_REVIEW and ERROR outcomes.
- [ ] Implement the HTTPS transport only after the recovery contract is covered by local HTTP integration tests.
- [ ] Do not run Gradle/build/tests/GitHub Actions/device tests unless explicitly requested.

Research supplement: references 234–248 in docs/EXTERNAL_MOBILE_AGENT_RESEARCH.md (15 additional non-official projects). These are comparison references, not adopted dependencies.


## Model asset transfer — bounded durable write checkpoint

- [x] Add a maximum byte count to each file-store append so callers can commit bounded slices from one response stream.
- [x] Sync each bounded slice before returning its next byte offset; preserve the existing exact manifest-size guard.
- [x] Add unit-test cases for successive bounded appends and for not consuming bytes beyond a checkpoint.
- [x] Integrate the bounded append with SQLite compare-and-set; on CAS conflict, reconcile the partial file to the winning persisted offset before any further write (implemented in the 2026-11-28 checkpoint writer).
- [x] Implement HTTPS-only transport with bounded manual redirects, reject HTTPS-to-HTTP downgrade, disable automatic redirects, send no caller-supplied credentials or arbitrary headers, force identity encoding and apply explicit timeouts.
- [x] Bind HTTP 200/206 response metadata, Range/If-Range, Content-Range start/total, strong ETag or Last-Modified and Content-Length checks to ModelAssetTransferPolicy before reading response bytes.
- [ ] Add bounded retry/backoff, Retry-After handling, cancellation and stable privacy-safe failure codes.
- [ ] Complete deterministic transport tests for redirect limits, cross-origin behavior, interrupted chunks, HTTP 416, all validator variants and disk/stream failures. Source tests currently cover full 200, exact 206 resume, HTTPS downgrade, redirect without credentials, malformed Content-Length, validator change, short body and overlong body; not yet executed.
- [ ] Only after the above gates, connect transfer execution to a lifecycle owner and model-asset activation flow.
- [x] Keep builds, tests, lint, GitHub Actions and device validation manual; none were run for this checkpoint.


## SQLite-CAS bounded model-transfer checkpoint writer — 2026-11-28

- [x] Add a sequential checkpoint coordinator between the response stream, app-private partial-file store and SQLite transfer metadata.
- [x] Re-read and compare the caller's versioned transfer snapshot before touching the partial file; stale snapshots fail closed.
- [x] Serialize transfer writes with bounded per-transfer process-local locks and reconcile any uncommitted tail to the authoritative SQLite offset before appending.
- [x] Limit each append to a bounded slice (default 8 MiB, configurable within 64 KiB–32 MiB), sync the file, then CAS the next SQLite progress revision before reading the next slice.
- [x] If CAS loses to pause/cancel/recovery, stop and reconcile the partial file to the winning database checkpoint; distinguish safe rollback from manual review.
- [x] Add deterministic JVM test source for three committed slices and for pause winning the CAS race, including rollback of the uncommitted file tail.
- [ ] Connect this writer to the future HTTPS response stream and enforce exact response-body byte counts from ModelAssetTransferPolicy.
- [ ] Add Android instrumentation coverage for simultaneous lifecycle actors, process interruption between fsync and CAS, and multi-instance/multi-process limitations.
- [ ] Implement and test HTTPS-only redirects, cross-origin credential stripping, Range/If-Range, retry/backoff, cancellation and stable failure codes.
- [ ] Select the Android 16 user-visible transfer execution owner and connect it to model activation only after transport integration tests pass.
- [ ] Run compile/unit/instrumentation/device validation only when explicitly requested.

Research supplement: references 264–278 in `docs/EXTERNAL_MOBILE_AGENT_RESEARCH.md` (15 additional independent repositories). These are comparison references, not adopted dependencies.


## HTTPS model-asset transport — 2026-11-28

- [x] Add `ModelAssetHttpTransport` using platform `HttpsURLConnection`; no new network dependency.
- [x] Require absolute HTTPS URLs with host; reject embedded user-info and fragments.
- [x] Disable automatic redirects and manually follow a bounded chain (default 5, maximum 10); reject missing/invalid Location, HTTPS downgrade, user-info and fragment targets.
- [x] Apply explicit connect/read timeouts, disable caches, force `Accept-Encoding: identity`, and restrict requests to internally generated GET, Range and If-Range headers; do not accept caller credentials or arbitrary headers.
- [x] Explicitly clear Cookie and never set Authorization or Proxy-Authorization.
- [x] Validate strong ETag / Last-Modified header values against CR/LF injection before using them as If-Range.
- [x] Evaluate status, Content-Length, Content-Range, validator and content-encoding through ModelAssetTransferPolicy before opening the response body.
- [x] Bound the response stream to the declared full/range byte count; separately report short and overlong bodies with stable reason codes.
- [x] Persist a valid strong ETag or Last-Modified from the first accepted full response with SQLite CAS before writing the first body byte; reject a changed validator before appending.
- [x] Pass response bytes through the fsync-then-SQLite-CAS checkpoint writer; return the latest versioned row for the next range request.
- [x] Add JVM test source for exact 200, exact 206 resume, HTTPS downgrade rejection, bounded HTTPS redirect, malformed Content-Length, validator change, truncated response and overlong response.
- [x] Add a thread-safe cancellation token; cancellation disconnects the active HTTPS connection, and the coordinator reconciles any uncommitted file tail to the last SQLite CAS checkpoint.
- [x] Implement bounded retry/backoff for 408, 429, 5xx, network interruptions and short response bodies; parse Retry-After delta-seconds and RFC-1123 dates, with bounded exponential fallback. Permanent policy rejections are not retried.
- [x] Add a higher-level sequential transfer loop that reloads the latest CAS revision between requests, follows partial 206 responses, and restarts safely from byte zero after 416, ignored ranges, validator changes or remote-size changes.
- [x] Gate READY_TO_INSTALL on the complete expected byte count, a VERIFYING transition and a fresh SHA-256 calculation; this coordinator does not promote or activate the asset.
- [x] Add JVM test source for retry-after seconds/date, truncated-response resume, HTTP 416 reset/restart, explicit cancellation, active-connection disconnect and SHA-256 gating. Not executed.
- [ ] Add deterministic tests for redirect loops/limits, invalid redirect URI, network timeout, disk-full, CAS pause during a live multi-checkpoint HTTP response and process death between fsync and CAS.
- [ ] Connect the coordinator to Android 16 user-visible transfer scheduling/foreground execution and the model-asset lifecycle owner; validate process death, network change, cancellation and notification behavior on OnePlus 13.
- [ ] Execute build, JVM tests, instrumentation tests and device acceptance only when explicitly requested.

Research supplement: references 279–308 in `docs/EXTERNAL_MOBILE_AGENT_RESEARCH.md` (30 new repositories across the two latest increments). No external library was adopted.


## Resumable model-asset transfer coordinator — 2026-11-28

- [x] Add race-safe `ModelAssetCancellationToken` with exactly-once cancellation listeners.
- [x] Register active HTTPS connection disconnect on cancellation; preserve cancellation as a typed result even when the response-code/body read is interrupted.
- [x] Add `ModelAssetTransferCoordinator` as the sole sequential owner above the one-response HTTP transport.
- [x] Reload SQLite after each response and continue from the latest revision, never from a stale in-memory offset.
- [x] Retry HTTP 408/429/5xx, network interruptions and truncated bodies with bounded attempts and backoff; cap restart-from-zero attempts at two per run and total HTTP requests at 8,192 by default (configurable to 65,536).
- [x] Parse Retry-After integer seconds and RFC-1123 HTTP dates; cap parsed values and guard arithmetic overflow.
- [x] Reset to byte zero through CAS when Range is rejected (including 416), the validator changes, or the remote total changes; reconcile and remove the previous partial file before the fresh full GET.
- [x] Cooperative cancellation transitions DOWNLOADING to PAUSED and reconciles the partial file; explicit cancel commits CANCELLED and deletes partial bytes, reporting cleanup failure for manual review.
- [x] Reconcile a recoverable writer CAS conflict to the winning SQLite checkpoint and continue only when file/database reconciliation is safe; otherwise stop for manual review.
- [x] Recalculate SHA-256 only after the full byte count, transition to VERIFYING, and commit READY_TO_INSTALL only on digest match.
- [x] Add source tests for HTTP date Retry-After, truncated response continuation, 416 restart, explicit cancel cleanup, live connection disconnect and digest-gated readiness.
- [ ] Add tests for Retry-After overflow/malformed dates, retry exhaustion, HTTP 408, 5xx and 429 matrices, redirect cycles, read timeout, disk-full, process interruption and CAS races while bytes are arriving.
- [ ] Add a WorkManager or Android user-initiated data-transfer owner only after confirming current minSdk/targetSdk and Android 16 foreground-service restrictions in the app manifest.
- [ ] Integrate with model asset verification/activation owner without allowing download completion to imply model installation.
- [ ] Run the manual build and unit/instrumentation suite only after the user explicitly authorizes validation.

Research supplement: references 294–308 in `docs/EXTERNAL_MOBILE_AGENT_RESEARCH.md` add 15 newly inspected repositories; no dependency was introduced.


## Android 14–16 user-visible model-transfer execution owner — 2026-11-28

- [x] Re-check current `main`, manifest and Gradle configuration before selecting a platform scheduler. Current project baseline: minSdk 26, compileSdk 35, targetSdk 35; no WorkManager dependency is present.
- [x] Review current Android guidance and independent transfer implementations. For a transfer explicitly started by the user, Android 14+ User-Initiated Data Transfer (UIDT) JobScheduler jobs are the preferred direction to evaluate; they must be scheduled while the app is visible (or under an allowed condition) and require a user-visible notification.
- [x] Record the Android 15 dataSync foreground-service timeout and Android 16 JobScheduler quota considerations; do not assume a WorkManager long-running worker avoids those platform limits.
- [x] Preserve the current security invariant: source URLs, query strings, credentials and response bodies are not persisted in the transfer SQLite row.
- [ ] Implement the UIDT JobService and a visible-Activity-only scheduling entry point after a trusted source resolver exists. The JobInfo extras must carry only a non-secret transfer ID and bounded metadata, never a URL or token.
- [ ] Add a trusted catalog acquisition provider and out-of-band digest/signature trust root so the implemented `ModelAssetSourceResolver` can recreate the ephemeral HTTPS source from `transferId + assetId + version` after process death. No actual catalog JSON or configured trust root exists yet; never persist a signed URL in job extras.
- [ ] Add notification actions that route pause/cancel into the same cancellation token and coordinator, with progress sourced from the durable SQLite revision.
- [ ] Handle `onStopJob` / system interruption by cancelling the active request, pausing and reconciling to the last committed checkpoint, and returning a retry decision only for recoverable states.
- [ ] Add API 26–33 fallback behavior, API 34+ UIDT behavior, API 35 dataSync timeout handling if a foreground-service fallback is retained, and API 36 quota/interruption coverage.
- [ ] Add service/job manifest declarations and permissions only with the implementation; do not add unused permissions or components pre-emptively.
- [ ] Add instrumentation coverage for visible-app scheduling, notification cancel, scheduler stop, process death, duplicate jobs, stale revisions, source resolver failure and model activation separation.
- [ ] Keep READY_TO_INSTALL separate from model activation; no transfer completion may imply INSTALLED or load unverified model bytes.
- [ ] Build, tests, lint, GitHub Actions and device validation remain manual and were not run in this increment.

Research supplement: `docs/EXTERNAL_MOBILE_AGENT_RESEARCH.md`, references 309–323. Android guidance reviewed: User-Initiated Data Transfer Jobs, long-running WorkManager workers, foreground-service type requirements and Android 15/16 execution limits.


## Verified model catalog source resolution — 2026-11-28

- [x] Reuse the existing strict metadata-only `ModelAssetManifest` parser; do not create a second catalog schema.
- [x] Add `verifyAndParse`: the exact UTF-8 catalog bytes must match a 64-character SHA-256 supplied by trusted app configuration outside the catalog. A digest shipped inside the same untrusted response is explicitly not an authenticity root.
- [x] Add `ModelAssetSourceResolver` accepting only a `VerifiedCatalog`, an exact transfer record, and a non-empty exact-host allowlist.
- [x] Require exact `assetId + version + byteLength + SHA-256` agreement between catalog and SQLite transfer metadata before returning a source.
- [x] Reject non-HTTPS URLs, user-info, fragments, non-default ports and source hosts outside the allowlist. The returned URL is ephemeral and is not written to transfer persistence.
- [x] Add a preferred coordinator overload that consumes the typed resolved source rather than an arbitrary URL.
- [x] Deprecate the legacy raw-URL coordinator overload; production app wiring must use the verified `ResolvedSource` overload so redirect allowlisting cannot be accidentally skipped.
- [x] Thread the verified host allowlist through the HTTPS transport and enforce it on every redirect hop; reject off-list redirect hosts and non-default redirect ports.
- [x] Add source test cases for catalog digest mismatch, exact asset identity/size/digest, disallowed source host, invalid host configuration, transfer state, allowed CDN redirect and rejected redirect/port. Tests have not been run.
- [ ] Add the actual catalog acquisition source and a trust root for its digest (app-pinned release config or a separately verified signature/key rotation design). No catalog JSON currently exists in `app/src/main/assets`; that directory contains only the navigation memory database.
- [ ] Wire the verified catalog provider into an application-scoped transfer runtime factory and the Android UIDT JobService. Job extras must still contain only a transfer ID and non-secret bounded metadata.
- [ ] Decide how the pinned catalog trust root is updated/rotated without allowing an untrusted catalog to replace its own digest.
- [ ] Add tests for signed-query source handling, DNS/redirect edge cases, catalog rollback policy, malformed/oversized catalog inputs and process-death re-resolution.
- [ ] Build, tests, lint, GitHub Actions and device validation remain manual; none were run in this increment.

Research supplement: references 329–343 in `docs/EXTERNAL_MOBILE_AGENT_RESEARCH.md` (15 additional projects). No dependency was added.


## OEM-aware Android interaction research — 2026-11-28

- [x] Add an evidence-labeled review of OnePlus/OxygenOS community projects and independent Android automation repositories.
- [x] Document the portable patterns from Oxygen Customizer and OnePlusPlusLauncher: independent feature switches, exact OEM-version gating, additive fuzzy search, keyboard-focus handling, and safe fallback.
- [x] Record the privilege boundary: root/LSPosed/Xposed/SystemUI hooks are not SAHAB dependencies.
- [ ] Inspect the full current app-resolution and interaction call paths before adding an OEM fingerprint or search-ranking implementation.
- [ ] If no equivalent abstraction exists, implement a read-only OEM fingerprint through public Android APIs (manufacturer, model, API level, resolved HOME component and installed version); never infer hidden API availability from build properties alone.
- [ ] Add package/version-gated capability resolution with a generic Android fallback and tests for missing/updated launchers, multi-user labels, RTL labels, and unknown OEM versions.
- [ ] Compare the live OnePlus 13 behavior only after the user explicitly requests device testing; no device validation is claimed by this research pass.

Research index now includes references 85–101 in `docs/EXTERNAL_MOBILE_AGENT_RESEARCH.md`. Detailed analysis: `docs/ONEPLUS_OEM_INTEGRATION_REVIEW.md`.


## OEM-aware app discovery and resilient spoken app matching — 2026-11-28

- [x] Add read-only OEM fingerprint through public Android APIs: manufacturer, brand, model, device, SDK, resolved HOME component and HOME package version.
- [x] Classify OnePlus/OPPO/realme/other families without inferring private API support from the OEM name.
- [x] Keep OnePlus behavior on generic public Android APIs until an explicit, versioned and publicly supported capability is verified.
- [x] Extract app ranking into a pure policy and add bounded single-token typo tolerance below all deterministic exact/prefix/substring matches.
- [x] Add unit-test source for OEM classification and ranking behavior.
- [ ] Run JVM tests/build only when explicitly requested; tests have not been run in this pass.
- [ ] Add app-facing diagnostics UI for the OEM fingerprint after reviewing current settings/diagnostics UX and privacy requirements.
- [ ] Add real OnePlus 13 package/version observations only from an explicitly authorized device diagnostic capture; do not guess the installed launcher package or version.
- [ ] Validate search ranking with Arabic dialect speech transcripts from the user's actual installed app labels, including ambiguous matches and saved-choice behavior.

- [x] Compare SAHAB's local app resolver against the inspected OxygenOS 16 OnePlus Search Enhancer ranking pipeline; add ordered-subsequence fallback below bounded edit-distance matches.
- [x] Record source-level analysis of OnePlus Search Enhancer hooks and explicitly reject private launcher reflection/LSPosed integration for the non-root SAHAB path.
- [ ] Validate fuzzy and subsequence ranking on real Arabic voice transcripts and the user's actual installed app labels before enabling any broader matching.