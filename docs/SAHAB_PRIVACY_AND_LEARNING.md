# SAHAB Privacy, Learning and Diagnostics Contract

## Data handling

- Raw speech transcripts are used in memory for intent parsing and are not written to the diagnostics store.
- Partial recognition text is not persisted as application status.
- Screen-reading and OCR results are spoken or shown in the active UI flow; the service status store receives only a generic completion message, not extracted screen text.
- Accessibility target labels are resolved from the live screen. SAHAB no longer stores other apps' interactive labels across sessions. On service startup, the legacy `app_learning_memory` label cache is cleared.
- `ScreenContextMemory` persists only package/window metadata and a SHA-256 hash of a structural signature; it does not persist screen labels, messages or screenshots.
- `ScreenResultMemory` is process-memory-only and expires result/target labels after 30 seconds or on package/screen mismatch.
- `DialogueContextMemory` stores intent category and app/screen metadata only; it does not store transcripts or text payloads.
- Text undo stores one previous field value in process memory for at most 60 seconds. It is bound to the exact app/field identity and only restores when the current field still equals the exact post-edit value.
- Contact disambiguation choices are held in process memory for at most five minutes. A contact name may be temporarily held in private preferences only when the user requested a call but has not yet granted Contacts permission; it is consumed by the setup flow.
- `SkillMemory` persists only action-shape success/failure counters and timestamps. Evidence older than 90 days is treated as stale and reset on the next observation.
- `SahabDiagnostics` stores at most 100 event names, timestamps and optional Boolean outcomes. It never stores transcripts, screen text, screenshots, contact data, URLs or message bodies.
- `TaskCheckpointStore` persists only an interruption marker: current/total step numbers, start timestamp and foreground package name. It does not store a task plan, transcript, query, URL, message body, screen labels or screenshots. After process death, SAHAB reports the interrupted step but never resumes or replays automatically; the user must reissue the task.

## Learning rules

- Only an explicit verified task outcome updates skill counters.
- Cancellation, ambiguity, missing permission, unattempted actions and uncertain completion are not treated as failures.
- Reliability requires at least five observations and a smoothed success estimate of at least 70%.
- Retry budgets are derived only from fresh evidence and remain bounded between one and three retries.
- Users can inspect or clear learning statistics and inspect or clear diagnostics using voice commands:
  - «اعرض ذاكرة التعلم»
  - «امسح ذاكرة التعلم»
  - «اعرض سجل التشخيص»
  - «امسح سجل التشخيص»

## Important platform limitation

Android's selected SpeechRecognizer provider may process audio remotely. Requesting offline recognition is a provider hint, not a guarantee. Strict local-only recognition is available only when Android reports a compatible on-device recognizer. The user-facing local-only option must remain explicit; do not claim that the normal system provider is guaranteed offline.

## Verification boundary

These are source-level privacy and learning controls. They have not been verified by a Gradle build or device test in this release. The user must validate microphone/provider behavior, screen reading, text editing, contact selection and scrolling on the target Android device.


## OCR geometry retention

- Detailed OCR output (word text, word bounding boxes and confidence values) is retained only in process memory for up to 30 seconds.
- The cache is bound to the exact foreground package and structural screen signature and is cleared when the app changes.
- OCR data is not written to SharedPreferences, diagnostics, files, or a remote service. It is currently exposed to the immediate interaction layer only; any future coordinate-based action must still require a unique target and fresh-screen verification.


## OCR language models

- Screen OCR recognizes Arabic and English together using local Tesseract models.
- Missing language models are downloaded to app-private storage only when OCR is invoked; subsequent recognition runs locally. This first-use model download requires internet access.
- Captured screenshots and recognized text are not uploaded. The short-lived OCR result cache remains memory-only and screen-scoped.

## App- and screen-scoped learning freshness

- App-specific recipe timestamps are accepted only when they parse as ISO-8601, are not in the future, and are no older than 90 days.
- Stale, malformed, or future-dated recipe counters are reset when a new verified outcome is recorded. A stale recipe is not counted or displayed as verified and cannot supply an adaptive retry budget.
- When an exact external-app package, action-shape skill ID, and structural starting-screen fingerprint are available, retry adaptation uses only that matching recipe. Missing/stale evidence starts with the neutral bounded budget rather than borrowing another app's aggregate success rate.
- The aggregate action-shape counters remain a fallback only when app/screen context is unavailable. Recipe identities are hashes of package + action-shape ID + structural screen fingerprint; no field values or screen text are included.
- Dictation recognition binds one route and one target at recognition start. A changed app, window, editor, generation, or input route discards the transcript. The Accessibility append transaction receives and checks the original target again before mutation.


## Local diagnostics recovery and synchronization boundary

- Diagnostics accept only fixed uppercase event codes, positive timestamps, and optional Boolean outcomes. Invalid stored entries are ignored during recovery and display; new valid events can still be appended.
- The event history is capped at 100 entries and display requests are clamped to 1–100. The store contains no free-form event payload.
- Repository audit found no Google Drive or other cloud-sync implementation. Learning, diagnostics, and app preferences are local; do not assume they are synchronized or recoverable from another device.
- Android application backup is disabled in the manifest. This is a separate platform backup setting, not a substitute for an explicit export/sync design.

## Runtime field-observation catalog (2026-11-26)

- `NavigationKnowledgeStore` contains a bounded SQLite table of unique live field observations. It is populated only during explicit screen reads (`readCurrentScreen` / the user-requested screen OCR entry point). Internal OCR used only as a click-target fallback does not write field observations.
- Only visible, enabled, editable, non-sensitive elements in the primary application window are eligible. Password, recognized OTP/verification, PIN, payment-card, CVV/CVC and IBAN fields are excluded using the shared transient sensitivity policy.
- Persisted columns are package name, app version code, hashes of structural screen/field identity, a small semantic role enum, observation count, and first/last-seen timestamps. Display geometry is included in the screen hash so observations do not silently transfer across different screen sizes.
- Field labels, hints, content descriptions, editor values, typed text, transcripts, OCR text, screenshots, clipboard contents and message bodies are not persisted in this table. Transient hint strings are used only to assign a coarse role enum and to reject sensitive fields.
- The table is capped at 5,000 unique records and new screen reads are queued with a bounded in-memory queue. Observations are discovery evidence only; they do not prove that an app accepts `ACTION_SET_TEXT`, and they never authorize a stale or ambiguous target.
- This catalog is separate from `SkillMemory` aggregate counters and from verified app/screen task recipes. It is local-only; no Drive sync or cross-device recovery is implemented.


### Reusing field-role observations (2026-11-26)

- A prior field role can be consulted only for the exact package name, installed app version, structural screen signature, and field signature.
- The lookup requires at least two explicit observations and expires evidence after 90 days. Future-dated records, stale records, missing app versions, ambiguous live-node mappings, and sensitive fields are rejected.
- The only current execution integration is search-field discovery when the app no longer exposes a readable search label. The hint does not authorize a write; the live editor must still pass all current Accessibility, focus, sensitivity, generation, and target-identity checks.
- No labels, hints, field values, or text are returned from the database lookup. The result is a fixed role enum only.


### Search transaction binding (2026-11-26)

- Search field discovery uses transient hint, description and resource-ID metadata; entered field text is not used to decide whether an editor is a search field.
- Search writes and submissions are constrained to the expected foreground package. Submission rechecks the exact query in one unique focused safe editor and requires the same target snapshot/generation captured by the write transaction.
- Search result lists are compared in memory before/after submit and are not persisted as learning data. Ambiguous accepted writes are never automatically repeated.

- Send dispatch rechecks package, exact composer payload, focused-editor identity/generation, and the unique Send control's content-free identity immediately before the click. No message content is added to the learning store; payload equality is transient authorization evidence only.

- The active task keeps an expected foreground package in memory to prevent cross-app step drift; that in-memory binding is cleared at completion/cancellation and is not stored as a learning observation or command payload. The separate interruption checkpoint may retain only the package name as progress metadata, alongside step counts and a timestamp; it never stores task text or URLs.

 
### Fail-closed app-scope recipe promotion (2026-11-27)

- The executor records the foreground package at each step boundary. If the package cannot be observed at a boundary, it records an empty sentinel in the in-memory trace rather than omitting the observation.
- App-scoped recipe promotion requires the starting package, every observed step-boundary package, and the final foreground package to match. An unknown observation therefore blocks app-scoped learning.
- This is a conservative source-level guard. It does not create cross-app per-step recipes and does not prove runtime behavior until tests and target-device checks are run.
