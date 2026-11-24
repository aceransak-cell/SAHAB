## Unreleased — Kotlin compilation repairs

- Remove the unsupported AccessibilityNodeInfo.autofillHints access while retaining password and semantic OTP-field protection through supported node metadata.
- Align Accessibility and InputMethod adapter visibility with the internal interaction contract, expose the missing append transaction adapter, and map FormatText to text editing.
- Correct diagnostics newline literals and dispatch voice-task text entry through its Handler with task-local early exits.
- Source-only repair. Gradle compilation, tests, lint, APK installation, and device behavior remain unverified until a manual build is run.

## Unreleased — full-screen premium palettes

- Apply each identity's palette to the complete native home screen: background, status, hologram card, contextual tools, buttons, and transcript.
- Apply palette updates from persisted voice state without restarting the activity or microphone service.
- Accept exact English names for all five visual identities, including requests without a change-design prefix.

## Unreleased — five premium voice-reactive identities

- Replace the former five generic hologram styles with Nebula Bloom, Quantum Lattice, Silk Vortex, Obsidian Echo, and Aurora Prism, rendered natively with Android Canvas.
- Keep all visual renderers independent from microphone capture, Android SpeechRecognizer, and command execution; the existing RMS-driven energy and listening/analysis modes remain the shared animation input.
- Add Arabic and English spoken aliases, persistent design selection, and explicit next/previous design cycling.
- Extend voice shortcuts to show or hide the interface and contextual tools while retaining settings, learning, diagnostics, dictation, and ordinary Android command routing.
- Add regression tests for premium design names, English aliases, cycling, and interface controls.
- Source-only update. No Gradle build, unit tests, lint, Actions run, APK installation, or device verification has been performed.

## Unreleased — post-0.43.10 architecture work

- Introduce `SahabBrain` as the single typed interpretation entry point used by the voice service; keep interpretation separate from Android-side execution.
- Extract task action/plan models and the compound task planner, then remove the superseded intent interpreter to avoid parallel intent authorities.
- Separate pure skill-evaluation policy (evidence freshness, smoothed confidence and bounded retry budget) from local Android persistence.
- Add regression tests targeting the consolidated brain, task planner and learning policy.
- Replace Android-only URI query escaping in search planning with JVM-safe UTF-8 percent encoding, and add an Arabic regression test for the generated Google-search URL.
- Replace the button-heavy home dashboard with a dark, voice-first holographic interface; keep the microphone start/stop fallback visible and move secondary controls into contextual panels.
- Add a lightweight animated hologram whose waveform and energy respond to Android SpeechRecognizer RMS input and whose visual state follows listening, processing, idle and error states.
- Add isolated Arabic voice shortcuts to show tools, open settings, show learning/diagnostics panels, and hide controls; ordinary phone commands and dictation remain routed through their existing paths.
- Add unit tests for contextual panel command aliases. The interface and speech-reactive animation remain source-only until the user runs the manual Android build and device checks.
- Version metadata remains 0.43.10 / versionCode 57; this source-only work is not yet a release and has not been built or device-verified.

## 0.43.10 (versionCode 57)

- Fix the build blocker in SahabIntentInterpreter.kt: remove the stale `SahabCommand.BrowserTab` branch left behind when 0.43.9 deleted that command class.
- Speech engine: stop forcing `EXTRA_PREFER_OFFLINE` and remove the complete/possibly-complete/minimum silence overrides, matching the documented 0.43.3 reference path (fresh recognizer per cycle, `EXTRA_LANGUAGE=ar`, provider-default segmentation). Online recognition remains allowed.
- Service lifecycle: a transient `ERROR_LANGUAGE_UNAVAILABLE` now retries with backoff and only stops listening after three consecutive failures; `ERROR_LANGUAGE_NOT_SUPPORTED` still stops with the existing message.
- Planner: the normalizer turns alef maqsura into ya, so «إلى/على» reached SahabBrain as «الي/علي». Open, current-app search, reverse app search, YouTube search and Google search patterns now accept both forms; «الأولى» is no longer treated as an app name or missed by ordinal tapping.
- Navigation: «انتقل إلى التطبيق السابق», «افتح التطبيق السابق», «عد إلى التطبيق السابق» and «اذهب للرئيسية» are routed to system navigation instead of being treated as installed-app names.
- Manifest: add a `tel:` DIAL `<queries>` entry so package visibility does not hide the dialer on Android 11+.
- Add regression tests in SahabBrainTest and VoiceCommandParserTest.
- Source change only; no Gradle build, unit tests, lint, Actions run, APK installation, or device verification has been performed.

## 0.43.9 (versionCode 56)

- Remove browser-tab-only commands and their browser package allowlist. Navigation commands now remain Android-wide system/app actions (Home, Back, Recents, previous app, scrolling, tapping and text interaction), not browser-tab controls.
- Keep explicit app launching routed through Android LauncherApps / PackageManager and live Accessibility interaction within the foreground app. Missing apps never fall back to a browser.
- Keep explicit user-requested web URL opening separate from app launching; it is not used as an app-discovery fallback.
- Remove obsolete browser-tab tests and retain regression coverage for app/system navigation and everyday Arabic commands.
- Source change only; no Gradle build, unit tests, lint, Actions run, APK installation, or device verification has been performed.

## 0.43.8 (versionCode 55)

- Add spoken aliases and Android package identifiers for Termux, LADB, and GitHub, which are part of the user's established phone/development workflow.
- Keep installed-app discovery dynamic through Android LauncherApps / PackageManager; the identifiers are matching hints, not a hard-coded list of apps that must be installed.
- Preserve the app-only launch rule: resolve a real installed launcher activity and never fall back to a browser for an app-launch command.
- Source change only; no Gradle build, unit tests, lint, Actions run, APK installation, or device verification has been performed.

## 0.43.7 (versionCode 54)

- Fix the missing closing parenthesis on the Android app-alias map in AppCatalog.kt. This parser error had caused cascading unresolved references for app discovery, app matching, remembered choices, and app launching in MainActivity and SahabVoiceService.
- Preserve Android-native launcher discovery through LauncherApps / PackageManager and launch only installed Android applications; do not substitute a browser when an app is missing.
- Increment version metadata to 0.43.7 / versionCode 54 for the next manual build.
- Source correction only. No Gradle build, unit tests, lint, GitHub Actions run, APK installation, or device verification has been performed.

## 0.43.3 (versionCode 50)

- Restore the proven v0.3.0 / versionCode 5 speech-provider lifecycle: create a fresh Android SpeechRecognizer for each listening cycle, explicitly request Arabic, and avoid aggressive silence-window overrides.
- Restore native Accessibility scrolling as the primary path using ACTION_SCROLL_FORWARD/BACKWARD; use touch gestures only as fallback and correct their direction relative to «اطلع» / «انزل».
- Preserve current intent interpretation, task planning, verified Home/Back/Recents navigation, dictation, OCR, and other newer capabilities.
- Add parser and intent-interpreter regression coverage for the version-5 scroll phrases and the newer system-navigation commands.
- Source change only; no Gradle build, unit tests, Actions run, APK install, or device verification has been performed.

## 0.43.2 (versionCode 49)

- Fix Arabic voice-command matching after normalization maps alef maqsura (ى) to ya (ي): long-press, demonstrative taps, ordinal taps, and generic taps now accept the normalized form.
- Recognize feminine ordinal forms including الثانية، الثالثة، والرابعة.
- Preserve Android brightness endpoints exactly: 1% maps to system value 1 and 100% maps to 255; add full-range round-trip coverage.
- Correct test expectations for Android text-selection ranges (end offset is exclusive) without changing production text-edit transformations.
- Correct append test fixtures to distinguish a real newline from a literal backslash-n sequence; preserve literal text rather than rewriting it.
- Build 11 baseline: Kotlin compilation, APK assembly, and lint passed; 9 of 155 unit tests failed. This source fix has not yet been built or device-verified.

## 0.43.1 (versionCode 48)

- Fix the build-10 Kotlin compilation errors in app-profile identity, regex escaping, and browser tab accessibility invocation/nullability.
- Replace hidden UserHandle.identifier access with the public UserManager.getSerialNumberForUser API, with a safe fallback when Android cannot provide a serial.
- Keep profile-aware app-choice disambiguation and legacy choice matching intact.
- Add an Arabic punctuation/Unicode normalization regression test.
- Build 10 was confirmed failed at :app:compileDebugKotlin; this source correction has not yet been built or device-verified.

## 0.43.0 (versionCode 47)

- Add explicit next-tab and previous-tab voice commands for supported browsers.
- Restrict navigation to explicit localized/accessibility labels and the existing fixed browser allowlist; no generic arrow or tab-card tapping.
- Add a durable interruption marker containing only step counts, timestamp and foreground package metadata; no task text, query, URL, message body, screen text or screenshot is stored.
- On process recovery, report the interrupted step and require the user to issue the task again. Unknown in-flight actions are never replayed automatically.
- Explicit task completion, cancellation and stop-listening clear the interruption marker.
- Add short-lived SHA-256 idempotency guards for every non-send task step; retain the dedicated payload-aware send guard and allow bounded retries within the same task step.
- No Gradle build, tests, lint, GitHub Actions, APK installation, or device verification were run.

## 0.42.0 (versionCode 46)

- Fix a source-level compile defect in the current-app search task: pass the bounded retry budget explicitly into the helper instead of referencing a local variable outside its scope.
- Keep the same retry policy and limits; this is a scope/compilation correction, not a behavior expansion.
- Source review of phases A–H and documentation consistency updated.
- No Gradle build, tests, lint, GitHub Actions, APK installation, or device verification were run.

## 0.41.0 (versionCode 45)

- Add explicit new-tab and close-current-tab commands for Chrome, Samsung Internet, Firefox, Brave, and Edge.
- Restrict browser tab actions to a fixed browser package allowlist; SAHAB will not search for a generic plus or close icon.
- Use localized accessible labels, require an unambiguous clickable target, and verify a screen-signature change before reporting success.
- If the target is missing or ambiguous, stop without pressing a substitute control.
- Add parser and browser-policy regression tests.
- Next/previous tab selection and full browser-specific navigation remain open because tab ordering and active-tab state differ across browser versions.
- No build, tests, lint, Actions, or device verification were run.

## 0.40.0 (versionCode 44)

- Track the last two external foreground app package names in process memory, excluding SAHAB, launchers, system UI, keyboards, and permission controllers.
- Add the explicit «ارجع للتطبيق السابق» command. It resolves the previous package through profile-aware AppCatalog matching, asks for a choice when multiple profile copies exist, and verifies the package returns to the foreground.
- Expire previous-app context after 30 minutes and never store screen text, app content, or user messages.
- Add tests for package transitions, ignored system packages, and context expiry, plus parser tests for natural Arabic phrases.
- The return action launches the app's main activity in the selected profile; exact in-app task restoration is Android/app-dependent and remains device validation.
- No build, tests, lint, Actions, or device verification were run.

## 0.39.0 (versionCode 43)

- Discover launchable apps across the user profiles Android exposes through LauncherApps, including managed/work and cloned profiles where supported by the OS.
- Label app instances as personal, work, cloned, private, or an additional profile when Android exposes the type.
- Include profile identity in remembered app choices so a personal and work copy of the same app are not conflated.
- Launch a selected non-current profile through LauncherApps.startMainActivity; never fall back to launching the same package in the wrong profile.
- Keep the existing PackageManager discovery as a conservative fallback and continue avoiding QUERY_ALL_PACKAGES.
- Update the installed-app picker to show the profile next to duplicate app names.
- Correct the stale UI note that still claimed brightness was capped at 10%; it now documents the full 1–100% range.
- Add profile-label policy tests. Actual profile discovery and launch still require a device with a configured work/clone profile.
- No build, tests, lint, Actions, or device verification were run.

## 0.38.0 (versionCode 42)

- Harden unit-conversion parsing for natural Arabic phrasing such as «حوّل لي ... بالمتر», including definite-article unit aliases.
- Reject temperatures below absolute zero rather than returning a physically invalid result.
- Accept polite equation-balancing prefixes, leading punctuation, Unicode subscripts/arrows, and the equals sign as a reaction separator.
- Expand duplicate-send protection from one last action to a bounded 16-entry fingerprint window, so an unrelated command cannot immediately erase a pending duplicate guard.
- Make permission-language detection independent of the number of visible accessibility labels.
- Add regression tests for natural conversion wording, absolute-zero rejection, and polite equation requests.
- No build, tests, lint, Actions, or device verification were run.

## 0.37.0 (versionCode 41)

- Add transient Android audio-focus handling around spoken responses; release focus on completion, TTS failure, interruption, or service shutdown.
- On external focus loss, stop narration and resume recognition safely without duplicate resume callbacks.
- Preserve the silent/vibrate and media-volume gate before requesting audio focus; denied focus suppresses speech but does not stop command execution.
- Increase recognizer end-of-speech tolerance for longer Arabic utterances while keeping provider control over the final segmentation.
- No build, tests, lint, Actions, or device verification were run. Audio-focus behavior and silence extras still require device/provider validation.

## 0.36.0 (versionCode 40)

- Expand offline app-aware result ranking for TikTok, Facebook, X, Spotify, Reddit, LinkedIn, Snapchat, Discord, and Pinterest.
- Add a generic semantic ranking profile for unknown apps so result rows/cards can outrank toolbars and navigation without relying only on screen position.
- Extend app-specific search labels and result-container hints while retaining ambiguity rejection.
- Add regression tests for generic result ranking and TikTok result prioritization.
- No build, tests, lint, Actions, or device verification were run.

## 0.35.0 (versionCode 39)

- Add offline unit-aware conversions for length, mass, volume, time, speed, temperature, pressure, and energy.
- Normalize Arabic/Persian digits and Arabic unit aliases; reject unknown units and incompatible dimensions instead of guessing.
- Add a classroom chemical-equation balancing engine that parses formulas, counts atoms, and finds minimum positive whole-number coefficients.
- Restrict balancing to a reviewed allowlist of ten classroom reaction patterns; unsupported reactions are explicitly refused.
- Add regression tests for metric conversion, temperature, speed, dimension mismatch, and allowlisted equation balancing.
- Scientific content remains a curated local reference set, not a complete chemistry or mathematics curriculum.
- No build, tests, lint, Actions, or device verification were run.

## 0.34.0 (versionCode 38)

- Add a process-memory duplicate-action guard for explicit sends and compound-task sends across recognition sessions.
- Store only a SHA-256 action fingerprint, never the message body; expire suppression after a short bounded window.
- Keep each compound send to one attempt and classify an unverified result as uncertain rather than success.
- Add deterministic tests for duplicate suppression, different payloads, expiry, and reset.
- No build, tests, lint, Actions, or device verification were run.

## 0.33.0 (versionCode 37)

- When an explicit «يا سحاب» command interrupts dictation, end dictation mode before carrying out the command so later speech cannot be appended to a newly focused field by accident.
- Keep ordinary speech literal during dictation, including phrases that resemble app commands, navigation, brightness, editing, and sending.
- Expand screen OCR from Arabic-only to Arabic + English recognition so mixed-language app screens and Latin labels can be read and mapped locally.
- Preserve the local-only processing path; language models are downloaded to app-private storage on first OCR use and screenshots/text remain on-device.
- No build, tests, lint, Actions, or device verification were run.

## 0.32.0 (versionCode 36)

- Make dictation literal-first: phrases that resemble app launches, navigation, screen controls, editing, or send commands are appended as dictated text instead of being executed.
- Allow a recognized command to interrupt dictation only when explicitly prefixed with «يا سحاب» / «سحاب».
- Keep «إنهاء الإملاء», «توقف عن الاستماع», and «ألغ المهمة» available as direct safety controls without a wake phrase.
- Strip the wake phrase only from the command-matching copy; preserve the original spoken text when appending literal dictation.
- Stop dictation safely when the focused editable field disappears, without executing the utterance that happened to arrive afterward.
- Add regression tests for command-like literal phrases, explicit wake phrases, and always-available stop/cancel controls.
- No build, unit tests, lint, Actions, or device verification were run.

## 0.31.0 (versionCode 35)

- Group OCR words into right-to-left-safe text lines while preserving Tesseract's iterator reading order.
- Map high-confidence OCR text lines to live clickable Accessibility containers by screen coordinates; use the OCR match only when it resolves uniquely.
- Never tap an arbitrary OCR coordinate: a matching line must fall inside a visible, enabled clickable node, and normal Accessibility matching remains the primary path.
- Scale OCR image coordinates to current display coordinates and require a fresh package/screen-scoped OCR snapshot.
- Capture package and screen identity before asynchronous screenshot processing to prevent associating an old screenshot with a newly opened app.
- Add line grouping regression tests; no build, tests, lint, Actions, or device verification were run.

## 0.30.0 (versionCode 34)

- Extend local Arabic OCR results with per-word bounding boxes and confidence scores using the Tesseract4Android result iterator API.
- Preserve the original plain-text OCR callback for existing flows while exposing a detailed result contract for future visual target mapping.
- Keep detailed OCR results only in process memory for up to 30 seconds, scoped to the exact app and screen signature; clear them when the foreground app changes.
- Stop compound app-search flows when Android permission prompts or recognized app dialogs block the active screen. SAHAB never chooses a permission button automatically.
- Add pure tests for OCR geometry validity and short-lived screen-scoped OCR memory.
- No Gradle build, unit tests, lint, GitHub Actions, or device tests were run. Verification remains pending the user's build.

## 0.29.0 (versionCode 33)

- Fix the screen-brightness percentage range: direct and relative commands now support 1–100% instead of incorrectly capping the display at 10%.
- Centralize Android 0–255 brightness conversion and percentage clamping in a pure policy with boundary and conversion tests.
- Remove automatic retries from the compound-task send step. Sending is performed at most once; an accepted-but-unverified send is reported as uncertain and is not counted as a successful learning outcome.
- No Gradle build, unit tests, lint, GitHub Actions, or device tests were run. Verification remains pending the user's build.

## 0.28.0 (versionCode 32)

- Make scrolling progress-aware: perform one gesture at a time, compare the live screen fingerprint after each step, and stop immediately when the screen no longer changes.
- Preserve the requested small/medium/full scroll distance while bounding requests to 1–10 steps; fall back to the Accessibility scroll action if gesture dispatch is cancelled or rejected.
- Recognize additional natural short-scroll phrases such as «ارفع شوي» and «نزل شوي».
- Apply skill-derived retry budgets only from evidence updated within 90 days; cap retries between one and three.
- Do not train skill failures from cancellation, ambiguity, missing permissions or unattempted steps. Only explicit verified outcomes update the counters.
- Mark old learning records as untrusted in summaries and reset their counters when new evidence arrives after the 90-day freshness window.
- Add voice commands to inspect/clear local learning statistics and inspect/clear the privacy-safe diagnostics log.
- Require a recent same-app dialogue context before acting on demonstrative screen references such as «اضغط هذا»; the target snapshot must still pass its own screen-fingerprint check.
- Remove persistent cross-session storage of interactive labels from other apps. The old label cache is purged on service startup; target selection now uses only the live Accessibility tree and ambiguity-aware matching.
- Keep contact disambiguation choices in process memory for five minutes instead of persisting contact names and phone numbers in SharedPreferences.
- Stop persisting partial/final transcripts, screen OCR text, read-result labels, academic answers and named screen targets in the service status store. Screen-reading and result text are delivered through the active speech/UI flow.
- Add privacy documentation describing stored metadata, temporary memory lifetimes, learning rules and the SpeechRecognizer offline limitation.
- No Gradle build, unit tests, lint, GitHub Actions, or device tests were run. Verification remains pending user build.

## 0.27.0 (versionCode 31)

- Add voice editing commands for deleting the previous word, deleting selected text, clearing the active field, inserting a newline in multiline fields, replacing a unique phrase, and undoing SAHAB's last verified edit.
- Implement text transformations as pure, testable operations using Android-compatible UTF-16 selection offsets and Unicode code-point boundaries.
- Verify every edit by reading the focused field after ACTION_SET_TEXT; do not report success based only on Accessibility accepting the action.
- Make phrase replacement fail closed when the requested source phrase is missing or appears more than once.
- Restrict newline insertion to fields exposed as multiline by Accessibility.
- Add one process-memory-only undo record, scoped to package, field identity/bounds, exact post-edit value and a 60-second lifetime. It is never persisted and cannot overwrite later manual edits.
- Prevent dictation append from truncating an existing field when the 10,000-character safety limit would be exceeded.
- Keep draft writing separate from explicit message submission; no new command sends automatically.
- Remove emoji from the main SAHAB logo text and ongoing notification title.
- Add parser, text transformation, undo-safety and typed-intent regression tests.
- No Gradle build, unit tests, lint, GitHub Actions, or device tests were run. Verification remains pending user build.

## 0.26.0 (versionCode 30)

- Add a shared ambiguity-aware screen target matcher for named tap, long-press and drag operations.
- Require a unique best visible, enabled target; ambiguous labels and equally plausible matches now fail closed instead of selecting the first tree node.
- Deduplicate descendants that share the same clickable bounds while preserving distinct on-screen targets as separate candidates.
- Reuse the same target resolver for drag source and destination, preventing first-match coordinate selection when labels are duplicated.
- Add local Accessibility/OCR text fusion that preserves Accessibility reading order and adds only OCR lines not already represented; short numeric lines remain distinct.
- Add regression tests for exact-versus-partial matches, ambiguous targets, duplicate clickable containers, disabled/hidden candidates, Arabic diacritics and OCR line fusion.
- Keep screen labels in short-lived in-memory result context only; result/target references expire after 30 seconds and are scoped to the same package and screen fingerprint.
- No Gradle build, unit tests, lint, GitHub Actions, or device tests were run. Verification remains pending user build.

## 0.25.0 (versionCode 29)

- Add an explicit recognition lifecycle state machine covering stopped, idle, starting, listening, finalizing, backoff and speech-output phases.
- Reject duplicate recognition starts while a session is active or while speech output is in progress.
- Bind RecognitionListener callbacks to the recognizer instance generation so callbacks from a cancelled/destroyed recognizer cannot mutate the new session.
- Recreate the recognizer before resuming after spoken feedback, preventing a cancelled recognizer instance from being reused.
- Keep retry/backoff and the Arabic recognition request/provider choice intact; do not force a different speech provider.
- Declare Android's SpeechRecognizer service intent in package visibility queries for Android 11+.
- Add pure unit tests for legal lifecycle transitions, duplicate-start rejection, backoff recovery, speech-output gating and terminal stop behavior.
- Android's SpeechRecognizer provider may stream audio to remote servers; EXTRA_PREFER_OFFLINE is a provider hint, not a guarantee of local-only processing. Strict local-only remains dependent on Android reporting an on-device recognizer as available.
- No Gradle build, unit tests, lint, GitHub Actions, or device tests were run. Verification remains pending user build.

## 0.24.0 (versionCode 28)

- Audit the current architecture and record the baseline findings in `docs/SAHAB_SOURCE_AUDIT.md`.
- Add a shared Arabic matching normalizer for Arabic/Persian digits, Arabic letter variants, diacritics, tatweel, compatibility forms and punctuation. Original dictated text remains separate and unchanged.
- Introduce a typed intent interpretation boundary that classifies compound plans and existing single commands into product-level intent domains without executing Android actions itself.
- Route final SpeechRecognizer results through the typed interpreter while preserving the deterministic parser/planner as compatibility backends.
- Add metadata-only short-lived dialogue context. It stores intent category and screen/app identity only, never transcripts, typed content, screenshots or clipboard contents.
- Expire screen result and last-target references after 30 seconds, and reject clock rollback, package mismatch and screen-fingerprint mismatch before reusing a reference.
- Add regression tests for Arabic normalization, original payload preservation, intent classification, incomplete commands, metadata context expiry, and stale screen references.
- No Gradle build, unit tests, lint, GitHub Actions, or device tests were run. Verification remains pending user build.

## 0.23.0 (versionCode 27)

- Fix command dispatch precedence: long-press, ordinal selection, and demonstrative-reference commands are now recognized before the generic tap matcher can consume them.
- Prevent «افتح هذا/هذه/ذلك/تلك» from being misclassified by the compound-task planner as an installed-app launch; unresolved references are routed to the screen-reference action instead of guessing an app.
- Make skill reliability evidence-based: a skill needs at least five observations and a smoothed success estimate of 70% or higher. A single lucky success can never mark a skill reliable; histories with materially more failures remain untrusted.
- Remove complete emoji sequences, including skin-tone and ZWJ family sequences and keycap digits, rather than leaving fragments such as a bare digit. Ordinary numeric text, Arabic, punctuation, and diacritics remain intact.
- Preserve the original dictated payload, including punctuation and Arabic diacritics, when the compound planner prepares ChatGPT questions and write-then-send tasks. Emoji filtering remains applied to the payload.
- Add regression tests for command precedence, reference routing, composite emoji removal, ordinary number preservation, reliability sample size, failure tolerance, and exact dictated-text preservation.
- Bump app version to 0.23.0 (versionCode 27).
- No Gradle build, unit tests, lint, or GitHub Actions were run for this change set. Source-level changes and regression tests are committed; build/test verification is still required.

## 0.21.0 (versionCode 25)

- Make voice copy distinguish clipboard copying («انسخ النص») from importing a question image («اختر صورة» / «انسخ نص الصورة»), preserving both workflows with unambiguous phrases.
- Verify copy by checking the actual clipboard content when Android exposes it; selected text from visible non-editable nodes is copied directly. A successful Accessibility action alone is no longer treated as proof.
- Verify paste by checking that the focused field changed; use a guarded text-replacement fallback only when selection offsets are available. This also avoids requiring background clipboard reads on Android versions that restrict them.
- Verify typed text after ACTION_SET_TEXT, including Arabic/English mixed text; preserve the exact ordinary Unicode string and report failure if the target field does not contain the requested text.
- Limit recognizer-chime suppression to short windows around recognition start/end instead of muting system and notification streams for the entire listening session. User audio levels are restored automatically; Android/OEM providers may still play chimes because SpeechRecognizer exposes no supported per-session mute API.
- Keep camera and installed-app catalog functions internal; no visible camera or installed-apps buttons are added to the main interface.
- TTS continues to use Android's installed text-to-speech engine and language data. If Arabic voice data is missing, SAHAB reports the exact setup requirement rather than silently speaking Arabic with an unrelated voice.
- Add parser regression tests for clipboard-copy versus image-import phrases.
- No Gradle build, tests, or GitHub Actions were run. Device verification is required, especially copy/paste and chime behavior on OnePlus 13 / Android 16.

## 0.20.0 (versionCode 24)

- Remove the visible camera and installed-apps buttons from the main screen while retaining the camera/OCR and app-catalog functions for internal and voice-command flows.
- Copy successful local OCR output to the device clipboard before continuing the existing ChatGPT handoff; no OCR image or text is uploaded to a SAHAB server.
- Extend voice copy to attempt copying selected text from visible, non-editable accessibility nodes as well as focused editable fields.
- Start the first-run special-access flow after microphone permission: guide the user to grant modify-system-settings access for brightness and enable SAHAB Accessibility for screen reading/control. Android still requires the user to confirm these protected settings manually; the camera app handles its own camera permission.
- Tighten TTS language selection so Arabic text is not silently spoken using an unrelated default voice when Arabic voice data is missing.
- Mute system and notification audio streams while the listening service is active to suppress common recognizer start/end chimes, then restore their previous levels on shutdown. Android/OEM speech providers may still emit sounds on other audio streams; this cannot be guaranteed away through the public SpeechRecognizer API.

## 0.19.0 (versionCode 23)

- Restore the proven version 5 speech-recognition path by using Android's configured speech provider by default instead of forcing the dedicated on-device recognizer whenever one is advertised.
- Explicitly request Arabic recognition with `EXTRA_LANGUAGE = "ar"`, as version 5 did; keep partial results and the persistent foreground listening service.
- Keep a strict local-only option: it uses the dedicated on-device recognizer only when Android reports it available. The normal provider is asked to prefer offline recognition and may use its configured fallback when permitted.
- Remove automatic multi-language switching from the live command-recognition request for now; it was not part of the known-working version 5 path and could select unsupported language models. Multilingual OCR and TTS are unchanged.
