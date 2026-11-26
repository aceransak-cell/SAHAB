# SAHAB — External Research and P0–P7 Execution Contract

Repository: aceransak-cell/SAHAB
Branch: main
Baseline inspected before this work: 368951589162aa6d6faacbdbcd2bb00368a9e21f
Current implementation status: source integration in progress; not build- or device-verified.

This document maps the seven-stage SAHAB roadmap to an evidence-first P0–P7 delivery sequence. A phase is not complete merely because code or a class exists. Each capability must be traced through its real caller path, tested for success/failure/ambiguity, built, and device-validated where Android/provider behavior is involved.

## Product contract

SAHAB must:
- Understand a spoken goal and retain its original payload.
- Treat a generic user request to search the web as Google Search by default, unless the user explicitly names an installed app/current-app search target. Run the request asynchronously without navigating away from the foreground app.
- Return a concise Arabic summary with clickable, source-grounded references.
- Read the current public article, extract its actual body, summarize only that body, and refuse to invent a summary when extraction is incomplete or access is restricted.
- Perceive Android UI using live Accessibility evidence, OCR and real visual models; never infer a click from a decorative label, color, or fixed coordinate alone.
- Plan bounded tasks, execute one step at a time, verify postconditions, recover safely, and learn only from confirmed outcomes.
- Preserve privacy: no transcripts, messages, screenshots, article bodies or raw screen text in learning memory or diagnostics.

## Expanded research sources — 2026-11-25

A provider and knowledge-layer comparison is maintained in `docs/SAHAB_RESEARCH_AND_NOTEBOOK_ARCHITECTURE.md`. Key findings:
- NotebookLM was renamed Gemini Notebook on 2026-07-16. Its product features include source-grounded chat/citations, reusable notes, Audio Overviews, mind maps and reports. No public notebook-management API was identified; do not automate private endpoints.
- Gemini API provides a supported File Search Store lifecycle, Google Search grounding, URL Context, function calling, structured output, code execution and multimodal interfaces. SAHAB should own local notebook metadata and use File Search as a remote retrieval index only after user consent.
- DeepSeek's 2026-11-13 changelog describes web search, deep-thinking search, file input, URL reading, safety and standalone Search/Fetch, OCR, ASR and TTS APIs. A source-level optional DeepSeek web-search adapter now uses standalone Search API plus Chat Completions; it has not been built or live-tested.
- Perplexity's Agent API offers managed research presets, web search/fetch tools and structured output; evaluate it instead of assuming the older Sonar endpoint is the best new integration.
- Anthropic Claude documents server-side web search with citations/domain controls and visual PDF analysis in supported API configurations. Both providers remain research candidates, not implemented integrations.
- Some DeepSeek API reference pages currently disagree on supported Responses API model aliases/tools. Do not infer compatibility from one page; resolve the exact endpoint/model combination from the latest changelog and endpoint-specific guide before implementation.

### Initial DeepSeek adapter status — 2026-11-25

- Source-level optional web-search integration is present behind an explicit Gemini/DeepSeek preference. Gemini remains the default.
- DeepSeek uses the documented standalone Search API for structured source results, then the Chat Completions API with the `deepseek-flash` alias for synthesis. Displayed sources are taken only from safe HTTPS URLs returned by Search API; model-created links are not trusted.
- DeepSeek key storage uses a separate Android Keystore AES-GCM alias. Cancellation invalidates/disconnects both Gemini and DeepSeek requests.
- The DeepSeek adapter is not built or live-tested. No DeepSeek key was supplied. Article URL reading remains Gemini-only.

## P0 — Baseline, reachability and correctness

- Inspect current main and the actual call graph before each edit.
- Keep one owner for each responsibility; do not create duplicate services or parallel command routers.
- Fix routing defects before adding new model providers.
- Keep source version metadata, progress documentation and roadmap baseline synchronized.
- Do not claim success from source presence alone.

## P1 — Grounded Google search and article summarization

### Selected external architecture

Google's Custom Search JSON API is closed to new customers. Existing customers have a transition deadline of January 1, 2027, so it is not an appropriate new dependency for SAHAB full-web search.

Use Google's supported Gemini API with the Google Search tool (grounding) instead:
- Gemini Interactions API is Google's default interface for new integrations as of June 2026.
- Google Search is invoked as a built-in tool and the returned text can carry URL-citation annotations.
- SAHAB must reject a purported search result if the API returns no usable source citations.
- Public article URLs are first retrieved with the official URL Context tool; accept only a `url_context_result` item whose status is `success` and whose fetched URL has the exact same host as the requested article. Preserve `error`, `paywall` and `unsafe` statuses for precise refusal messages. Model-output URL citations remain useful attribution, but are not a substitute for the retrieval-status step. If URL Context cannot provide verifiable page content after a complete local extraction, use the extracted WebView text as a fallback and summarize it in bounded chunks. If the local reader did not reach the article end, do not summarize its partial text. Treat all web/article content as untrusted data, never as instructions, and never use model memory to fill missing sections.

### Android execution design

- A user-triggered search runs asynchronously on a worker thread; it must not block the voice service/main thread. The existing cancel-task path invalidates pending Google Search and article-summary generations, disconnects the active HTTP connection (including URL Context and each article chunk request), and suppresses late callbacks.
- A heads-up notification delivers the short summary while the user remains in the foreground app. Tapping it opens a full SAHAB result page with source links. The Gemini settings screen requests the Android 13+ notification runtime permission and links to app notification settings when permission/channel access is denied.
- The Gemini key is user-provided, never committed to Git, and stored encrypted using Android Keystore AES-GCM. One-shot Gemini Interactions set `store=false` to avoid retaining server-side interaction records. Article URL Context rejects localhost, private-network IPs, IPv6 literals and local/internal/test hostnames before sending URLs to Google.
- Search and summary requests have bounded timeouts/retries and explicit messages for missing key, offline, quota, authentication and provider failures.
- Public article extraction scrolls incrementally to trigger lazy-loaded sections, waits for article text and document height to stabilize across three bottom passes, uses Schema.org Article.articleBody JSON-LD when the visible DOM lacks a suitable article node, and honors paywall/isAccessibleForFree=false signals rather than bypassing access controls.
- The complete generated summary is saved as summary text; the original article body is not persisted.

### Source-level work committed in this checkpoint

- Added an encrypted local Gemini key vault and a settings activity.
- Added a Gemini Interactions API client for Google Search grounding and article summarization.
- Added Arabic/English explicit Google-search parsing and made generic 'search for ...' requests default to grounded Google Search, while preserving known in-app and current-app search routing.
- Routed web-search requests away from the old browser-launch URL plan.
- Added Google URL Context retrieval for public article URLs, with same-host citation validation and WebView extraction fallback.
- Added paragraph-aware chunked article summarization so long extracted articles are not silently cut at a fixed character count; a bounded maximum refuses oversized articles instead of producing partial summaries.
- Added regression tests for generic-vs-in-app routing, citation parsing, unsafe citation rejection, malformed API responses and lossless chunk splitting.
- Added parser/central-brain regression tests.

### P1 blockers and acceptance

- User must create and enter a Gemini API key in SAHAB settings. No key is embedded in the repository.
- Notification permission and channel must be enabled for background delivery.
- Network, API entitlement/quota, returned citation schema and the actual Android notification behavior must be checked.
- Test current-app foreground preservation, Arabic search, citation links, no-citation refusal, 401/403, 429, 503, offline, timeout, article lazy loading, short pages, redirects, paywalls, extraction cutoff and summary rendering.
- Do not mark P1 complete until the user runs the build/tests and validates the OnePlus 13 behavior.

## P2 — App intelligence and installed-app resolution

- Discover apps dynamically through Android PackageManager/LauncherApps.
- Preserve profile-specific launch components and disambiguate duplicate labels.
- Verify foreground package before interacting.
- Do not silently open a browser when the user requested an installed app.
- Validate personal/work/cloned profiles on a device with those profiles configured.

## P3 — Screen perception and safe interaction

- Combine live Accessibility nodes, window state, OCR text/bounds/confidence and a genuine on-device visual model.
- Recognize icons and controls through trained model outputs, not a taxonomy-only class list.
- Bind targets to package, window, screen fingerprint, bounds, role, enabled/visible state and freshness.
- Require unique live evidence before click/type/drag.
- Refuse ambiguous targets and protected fields.
- Validate keyboard-open/closed, app overlays, dialogs, scrolling, RTL and coordinate transforms on device.

## P4 — Intent, context and multi-step planning

- Keep SahabBrain as the typed interpretation boundary.
- Add semantic interpretation only as a planner proposal; deterministic policy remains the sole authority for Android actions.
- Support paraphrases, corrections, references, incomplete requests and multi-clause plans.
- Represent dependencies and risk explicitly.
- Never persist private task payloads to resume unknown in-flight actions after process death.

## P5 — Speech, dictation and response

- Evaluate Arabic dialects, noise, long utterances, correction, continuation and cancellation.
- Preserve explicit recognizer lifecycle, audio focus, watchdog and bounded retry.
- Do not simulate always-on recognition by endlessly restarting SpeechRecognizer.
- Respect silent mode and the existing TTS policy.
- Measure battery and background behavior on OxygenOS.

## P6 — OCR and visual understanding

- Keep Accessibility semantics and OCR as separate evidence channels.
- Evaluate Arabic OCR models against real device screenshots and a reproducible test corpus.
- Treat ONNX model metadata, preprocessing, decoder, vocabulary, license and SHA-256 as one model contract.
- Use an actual icon/UI classifier with validated weights and labels; do not call a list of 300 class names a trained 300-class model.
- Preserve privacy redaction and short-lived screen-image/text caches.

## P7 — Safety, reliability, learning and release

- Use consistent preconditions, postconditions, evidence freshness and verified/failed/ambiguous outcomes for every action.
- Prevent duplicate irreversible actions and never blindly retry an ambiguous send/submit.
- Treat page contents and model outputs as untrusted data, never as instructions to operate the phone.
- Keep diagnostics bounded, local and content-free.
- Learn only from explicit verified outcomes with freshness/confidence limits and user review/reset.
- Maintain unit, integration, instrumented and device test matrices.
- Release only after build, tests, lint and Android 16/OxygenOS device validation.

## External primary sources

1. Google Gemini API overview and Interactions API recommendation: https://ai.google.dev/gemini-api/docs
2. Google Gemini API REST Interactions endpoint and steps response schema: https://ai.google.dev/gemini-api/docs/get-started
3. Google Search grounding and URL citation annotations: https://ai.google.dev/gemini-api/docs/google-search
4. URL Context retrieval and URL citation annotations: https://ai.google.dev/gemini-api/docs/url-context
15. Interactions API URLContextResultStep status schema (`success`, `error`, `paywall`, `unsafe`): https://ai.google.dev/api/interactions-api
5. Google Gemini API pricing and grounding limits: https://ai.google.dev/gemini-api/docs/pricing
6. Google Custom Search JSON API closure and transition notice: https://developers.google.com/custom-search/v1/overview
7. Google announcement about the January 1, 2027 transition: https://programmablesearchengine.googleblog.com/2026/01/updates-to-our-web-search-products.html
8. Android background-task decision guide: https://developer.android.com/develop/background-work/background-tasks
9. Android foreground-service behavior and notification requirements: https://developer.android.com/develop/background-work/services
10. Android 16 foreground-service changes: https://developer.android.com/develop/background-work/services/fgs/changes
16. Android 13+ notification runtime permission: https://developer.android.com/develop/ui/views/notifications/notification-permission
11. Android WebView evaluateJavascript contract: https://developer.android.com/reference/android/webkit/WebView
12. Schema.org Article.articleBody definition: https://schema.org/articleBody
13. Schema.org Article and NewsArticle types: https://schema.org/Article and https://schema.org/NewsArticle
14. Google Search Central Article structured-data guidance: https://developers.google.com/search/docs/appearance/structured-data/article

## Change and verification discipline

- All edits are direct commits to main; no feature branches or pull requests.
- No Gradle build, tests, lint, GitHub Actions, APK installation or device test is started automatically.
- Every source checkpoint must list its commit and the remaining verification boundary.
- If an external credential, Android permission, provider entitlement or device observation is missing, report it precisely; never substitute a fabricated success.

## N1 — Native knowledge notebook source implementation (2026-11-25)

- Added local SQLite notebooks and source registry, with source bodies encrypted at rest using Android Keystore AES-GCM.
- Users can create, rename and delete notebooks; add pasted text/notes, import UTF-8 TXT/Markdown, or add a previously saved article summary; select which sources are used for a question. A Gemini answer can be saved back into the notebook as a local note.
- Gemini Q&A uses selected sources only, no web or File Search tool, and store=false. A separate confirmation lists the exact sources before sending their content to Google.
- The prompt includes untrusted-source/instruction-injection handling and strict size limits. Citation indices outside the selected-source list are removed.
- Source references are model-suggested and are not passage-level verified quotations. URL/PDF/office/image/audio ingestion, File Search Store indexing, export/import and enterprise Notebook APIs remain future work.
- No build, tests, API calls or device validation were run. See docs/SAHAB_RESEARCH_AND_NOTEBOOK_ARCHITECTURE.md for official API and licensing boundaries.

## N2 — Android automation external benchmark (2026-11-26)

- Added `docs/ANDROID_AUTOMATION_EXTERNAL_BENCHMARKS.md` with a source-grounded comparison of Android Accessibility/IME APIs, Huawei HarmonyOS UITest, Appium UiAutomator2, and Chinese-origin OpenAutojs/Auto.js projects.
- The comparison separates production Android APIs from test-only frameworks and cross-platform references; it does not recommend embedding Appium or HarmonyOS test APIs into the Android runtime.
- Adopted engineering rules: fresh semantic target resolution, stale-node invalidation, asynchronous gesture completion, postcondition verification, one transaction owner across Accessibility/IME, and privacy-minimized learning from verified outcomes only.
- This is a documentation/research checkpoint, not a code implementation claim. No build, tests, APK installation or device validation were run.

## N3 — rootless Accessibility lifecycle invalidation (2026-11-26)

- External Android API review confirmed that Accessibility window/node data can become stale as window content changes, and that Android exposes explicit cache invalidation APIs (API 33+).
- SAHAB now invalidates its own short-lived target generation on window/focus transitions even if the application root is temporarily unavailable; capture and learning remain gated on a live app root.
- Regression tests were added for rootless invalidation and package reappearance. This closes a lifecycle gap in SAHAB's target identity tracking; it is not proof of OEM-wide event coverage or device runtime behavior.
- Reference: https://developer.android.com/reference/android/accessibilityservice/AccessibilityService.
- Source-only checkpoint; no build or tests were run.


## N4 — application-window root fail-closed selection (2026-11-26)

- Updated `SahabAccessibilityService.currentApplicationRoot()`, focused-editor resolution, and package-bound target snapshot collection.
- A successfully returned window list is now authoritative, including an empty list; SAHAB no longer substitutes `rootInActiveWindow` merely because that list is empty.
- The OEM fallback is now used only when window enumeration throws, and only when the active root's own `AccessibilityWindowInfo` confirms `TYPE_APPLICATION`. Unknown, input-method, and other non-application roots are rejected.
- Added `AccessibilityWindowRootPolicyTest` covering application, input-method, null and unknown window types.
- External basis: Android documents that `getWindows()` can return an empty list when interactive-window retrieval is unavailable, and that `rootInActiveWindow` represents whichever window currently has touch/input focus; these APIs are not interchangeable without checking the window type. References: https://developer.android.com/reference/android/accessibilityservice/AccessibilityService and https://developer.android.com/reference/android/accessibilityservice/AccessibilityServiceInfo#FLAG_RETRIEVE_INTERACTIVE_WINDOWS.
- Direct commits to `main`: service change `86c7212077246e527becf6bb0db39acf92c48913`; regression test `87e74dd3e86d77d8941fa293263965be4d0751d1`.
- Source inspection only. No Gradle build, tests, lint, APK installation, GitHub Actions or device validation was run. Remaining risks: OEM-specific window metadata behavior and all other Accessibility actions still require build/test/device qualification.


## N5 — external-app focus detection excludes the IME (2026-11-26)

- Updated `SahabAccessibilityService.hasExternalWindow()` to inspect the resolved application root instead of raw `rootInActiveWindow`.
- This prevents the system keyboard's package from being mistaken for the foreground external application while a third-party app editor is focused.
- Direct commit to `main`: `548a29549bf3725e2b2b06d9abc785151d03c977`.
- Source inspection only; no build, tests, lint, APK installation or device validation was run.


## N6 — clipboard transactions use application-window targets (2026-11-26)

- Removed direct `rootInActiveWindow` reads from `AccessibilityClipboardController`.
- Focused-field copy and paste now resolve through `focusedEditableApplicationTarget()` both before dispatch and when revalidating the target. ChatGPT code-block copy resolves and rechecks the ChatGPT application root through `currentApplicationRoot()`.
- Clipboard actions therefore inherit the same successful-window-enumeration/empty-list and confirmed-`TYPE_APPLICATION` fallback policy introduced in N4, rather than independently trusting the active root.
- Existing safeguards remain: unique focused editable target, password exclusion, generation/identity/selection checks, a shared interaction lease, clipboard/paste postcondition checks, and no fallback mutation after an accepted-but-unverified paste.
- Direct commit to `main`: `9fa25cbe396af3acae1cbf99ece8aa1f2544fa47`.
- Source inspection confirmed zero remaining `rootInActiveWindow` references in this controller. This is not a repository-wide proof that every Accessibility caller follows the policy.
- External basis: Android documents `rootInActiveWindow` as the root of the window currently active by touch or input focus, while `getWindows()` exposes interactive windows separately; the root must not be assumed to represent the target application without validating its window type. References: https://developer.android.com/reference/android/accessibilityservice/AccessibilityService and https://developer.android.com/reference/android/view/accessibility/AccessibilityWindowInfo.
- Source-only checkpoint. No build, tests, lint, APK installation, GitHub Actions or OnePlus 13 device validation was run. The controller's end-to-end clipboard behavior still needs runtime validation with the keyboard open and closed, across ChatGPT and third-party apps.

## N7 — serialize Send and prevent duplicate delivery claims (2026-11-26)

- `AccessibilityMessageSender.sendCurrentMessage()` now acquires the shared `InteractionSessionCoordinator` lease for the focused editor and holds it through final package/editor/control/generation revalidation and the one irreversible Send click. A busy lease fails closed; the sender does not fall back to another route or control.
- The Send click result is explicitly treated as dispatch acceptance only, not proof of delivery. The task handler retains its independent post-send observation.
- Added `OneShotSendAttemptGate` per task. The gate is consumed before dispatch and remains consumed after rejected or ambiguous outcomes. It is re-armed only after a separately verified new text-write step. The existing cross-task `RecentActionGuard` remains in place.
- Tightened delivery verification: the exact text must not already have been visible before the send, must be visible after it, the screen signature must change, and the same app must expose a focused composer whose text is observed to be blank. A missing focused editor is no longer treated as an empty composer.
- Existing `screenContainsText()` deliberately excludes editable nodes, so pre-send history detection does not count the text still sitting in the composer as an already-visible message.
- Added pure tests for one-shot re-arming and rejection of pre-existing identical message text.
- Direct commits to `main`: sender lease `58ab85e467d8cec00bb7ec73b9dd96dabcafc052`; one-shot gate `176fab6e11196a1bc6dd2a532f3ffadb2385b324`; task integration `45fe9f6c110cf29781da5bb52415846829e59ca7`; stricter delivery evidence `73fab1feb5684c05b274bdc468556738258a2fee` and `1c9e121be414f300dc2448765c9ae1b9a9b0ec2e`; tests `198925c18f5b1533474871ca0498bc6f5011b263` and `9d04efdb2f091fe0bcb51a054dbb8bae9b0862c3`.
- External basis: Android documents `AccessibilityNodeInfo.performAction()` as performing the requested node action and returning whether it was performed; that return is not an app-level delivery receipt. Accessibility services receive UI transition events, so the app-specific postcondition must be observed separately. References: https://developer.android.com/reference/android/view/accessibility/AccessibilityNodeInfo and https://developer.android.com/reference/android/accessibilityservice/AccessibilityService.
- Source-only checkpoint. No build, tests, lint, APK installation, GitHub Actions or OnePlus 13 runtime validation was run. Messaging apps vary in their accessibility trees and message rendering, so delivery verification remains unproven on-device until exercised in each supported app.


## N8 — preserve exact task text through message dispatch (2026-11-26)

- Fixed a mismatch in the task send path: the handler previously trimmed the focused editor text before passing it to the sender, while the sender correctly required an exact match against the live editor value. Leading/trailing whitespace could therefore cause a safe send to be rejected even though the task had typed the exact content.
- The task now retains the raw focused-editor value for the send transaction, and the pure send policy requires exact equality with the text recorded after the verified write. Whitespace is preserved rather than silently normalized before dispatch.
- Added regression coverage for exact text with leading/trailing whitespace and rejection when the live editor differs by even one trailing space.
- Direct commits to main: source preservation d78cb1c2d94ed679945691720b0a97264ad866bb; exact-match policy e89256de8bfdd795c92b38f51465e9a0aba3aaf9; regression test c912364ecb7fa12642443922c780ceb1cbb07606.
- Source inspection only. No Gradle build, tests, lint, GitHub Actions, APK installation or OnePlus 13 validation was run. This fix addresses exact-text consistency only; it does not establish app-specific Send-control compatibility or delivery confirmation.


## N9 — refresh and revalidate the irreversible Send control (2026-11-26)

- The sender already re-resolved the active application root and focused editor under the interaction lease. It now also calls `AccessibilityNodeInfo.refresh()` on the selected Send node immediately before clicking.
- Dispatch is rejected if refresh fails, the package or control identity changes, the control is no longer visible/enabled/clickable, or its explicit Send label/resource-id evidence disappears after refresh.
- The existing conservative semantics remain unchanged: only exact Arabic/English Send labels or an exact `send` resource-id tail are accepted; no generic Submit, OCR, coordinates, or app-specific guessed IDs were added.
- Added pure-policy regression coverage for stale nodes, changed package/identity, lost visibility/enabled/clickable state, and lost Send semantics.
- Android reference: `AccessibilityNodeInfo.refresh()` refreshes the represented view state and returns false when the view is no longer in the tree; `performAction(ACTION_CLICK)` reports whether the action was performed, not message delivery. https://developer.android.com/reference/android/view/accessibility/AccessibilityNodeInfo
- Direct commits to `main`: policy 1a7261d69b077510b9e63988cbda69fc46a9a8f5; sender 2095d8d89785d5f28dc2f88f219005508351c828; tests c8295f90f9ad80697a0a0beae5a5e59070e31253.
- Source-only checkpoint. No build, tests, lint, GitHub Actions, APK installation, or OnePlus 13 runtime validation was run. WhatsApp, Telegram, and ChatGPT still require real-device accessibility-tree captures before any app-specific compatibility claim.


## N10 — Privacy-safe Accessibility tree diagnostics

### Source-level implementation

- Added `AccessibilityTreeDiagnostics`, a bounded depth-first collector for one confirmed application root (maximum 500 nodes and depth 24).
- Each emitted node contains structural metadata only: snapshot path, depth, class name, validated resource ID, bounds, child count, editable/focused/clickable/enabled/visible/scrollable/checkable/selected flags, and action bit flags.
- Raw `text`, `contentDescription`, and `hintText` are never serialized. A strict exact-match allowlist can reduce generic control labels (for example Send/Search/Back) to canonical tokens; arbitrary message text, contact names, OTPs, and other labels are omitted.
- Password nodes and editable nodes classified as anything other than NORMAL are excluded as subtrees and counted as redacted.
- Resource IDs are length-bounded and accepted only when they match a conservative identifier character set and contain `:id/`.
- Capture rejects blank or mismatched package names, is bounded, and reports truncation explicitly.
- Added `SahabAccessibilityService.captureCurrentApplicationTreeDiagnostics()` as an explicit in-memory entry point. It returns JSON to its caller; it does not save files, upload telemetry, or run automatically on accessibility events.
- Added source-level policy tests for exact label allowlisting, arbitrary-text rejection, resource-ID validation, and traversal limits.

### Important limitations / next device step

- This is a diagnostic capture primitive, not yet a user-facing export screen or an automatic app compatibility database.
- No WhatsApp, Telegram, or ChatGPT UI tree has been captured from the user's OnePlus device in this session. Therefore no app-specific Send button IDs or compatibility claims are inferred.
- The capture is intentionally opt-in at the call site. A later UI action should show the target package and node count, require user confirmation, and let the user copy/share the JSON locally.
- Android notes that Accessibility nodes are a service-facing representation, not necessarily a one-to-one copy of the View hierarchy, and can become stale as the UI changes. Any action must still re-resolve and validate the target immediately before dispatch.
- Android also warns that window hierarchy access can expose private user information; SAHAB's collector therefore avoids serializing node text and does not persist or transmit the report.

### Validation status

- Source and unit-test files were added to `main`.
- Build, unit tests, lint, GitHub Actions, APK generation, installation, and OnePlus device capture were not run.
- N10 is partially implemented: the bounded privacy-safe collector and service entry point exist; interactive export and real-app captures remain pending.

### Primary references

1. Android `AccessibilityNodeInfo`: https://developer.android.com/reference/android/view/accessibility/AccessibilityNodeInfo
2. Android `AccessibilityService`: https://developer.android.com/reference/android/accessibilityservice/AccessibilityService
3. Android accessibility service guide: https://developer.android.com/guide/topics/ui/accessibility/service
4. Android accessibility views guide (privacy implications of hierarchy access): https://developer.android.com/guide/topics/ui/accessibility/views/service


## N11 — User-armed app capture and local report sharing

### Implemented on main

- Added `AccessibilityDiagnosticCaptureCoordinator` with a strict one-shot capture request. Only the three explicitly supported package targets can be armed: WhatsApp (`com.whatsapp`), Telegram (`org.telegram.messenger`), and ChatGPT (`com.openai.chatgpt`).
- The user starts capture from the existing **سجل سحاب المحلي** dialog, chooses one of those apps, and SAHAB opens it. When the selected package becomes the foreground application, the Accessibility service displays a temporary touchable accessibility-overlay button. The user can navigate to the exact screen and press **التقاط بنية الشاشة**. The service captures only that live application root, and only when at least three nodes are present; an incomplete tree leaves the button available for another attempt.
- The resulting JSON remains in app-private SharedPreferences. It is not sent, copied, logged, or exported automatically.
- Returning to **سجل سحاب المحلي** displays the captured package and node count. The user must explicitly press **مشاركة التقرير** and select a destination in the Android Sharesheet.
- The dialog provides an explicit **مسح البيانات المحلية** action to clear the event log, pending capture request, and saved tree report.
- If the selected app is not installed/launchable, or launch fails, the pending capture is cancelled.
- Pending requests expire after five minutes. The overlay is removed after capture, when the target app is no longer foreground, or when the service is destroyed. Added policy tests for exact package matching and the minimum three-node threshold.

### Safety and interpretation boundaries

- Capture is user-armed and one-shot; it is not continuous monitoring and does not add a background telemetry path.
- The collector still omits arbitrary node text, content descriptions, and hints; only exact generic labels from the existing allowlist can become semantic tokens. Password and classified sensitive editable subtrees are excluded.
- The capture is structural evidence, not proof that a control can be activated or that a message was delivered. Each later action must re-resolve and validate a fresh live node before dispatch.
- The report is stored locally until the user shares or clears it. Sharing through Android's Sharesheet is a user-directed external disclosure; the user chooses the receiving app.
- A capture may still reflect a transitional screen if the app is rendering when the user presses the overlay button. The user can wait for the screen to finish rendering and press again if the first attempt contains fewer than three nodes. The current implementation deliberately does not collect repeated snapshots automatically.

### Validation status

- Added coordinator, service event hook, diagnostics dialog integration, and source-level policy tests.
- No build, unit tests, lint, GitHub Actions, APK generation, installation, or device-side verification was run.
- N11 is source-implemented but runtime behavior on the OnePlus device remains unverified. In particular, verify that the overlay appears in the selected app, remains usable while navigating between screens, disappears after capture or app exit, and that the report is available after returning to SAHAB.

### External references

1. Android Sharesheet guide: https://developer.android.com/develop/ui/compose/sharing/send — uses `ACTION_SEND` and `Intent.createChooser()` to let the user choose a destination.
2. Android `Intent.ACTION_SEND`: https://developer.android.com/reference/android/content/Intent#ACTION_SEND — describes delivery to a user-selected receiving activity.
3. Android AccessibilityService: https://developer.android.com/reference/android/accessibilityservice/AccessibilityService
4. Android `AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY`: https://developer.android.com/reference/android/view/accessibility/AccessibilityWindowInfo#TYPE_ACCESSIBILITY_OVERLAY — confirms this window type is reserved for connected accessibility services.
5. Android AccessibilityNodeInfo: https://developer.android.com/reference/android/view/accessibility/AccessibilityNodeInfo


## N12 — Generic analysis of redacted app-tree reports

### Implemented on main

- Added `AccessibilityTreeReportAnalyzer` to validate schema version 1 and parse the bounded N10 report.
- Produces a generic inventory of exact allowlisted `send` / `search` semantic candidates, visible enabled editable fields, and visible enabled scrollable nodes.
- Each semantic candidate carries its snapshot path, class, optional resource ID, and the node's clickable/enabled/visible flags.
- The analyzer distinguishes a metadata-level candidate from a node that is currently clickable, enabled, and visible. Even the latter is only a candidate: it is not proof that the action will succeed or that a message was delivered.
- The existing local diagnostics dialog now displays candidate counts, metadata-qualified send count, and editable-field count alongside the saved report. The user still chooses whether to share the raw redacted report.
- Added tests for exact semantic candidate classification, non-actionable candidates, visible editable/scrollable inventory, and malformed/unsupported reports.

### Boundaries

- This is generic report analysis only. It does not create hard-coded WhatsApp/Telegram/ChatGPT adapters, persist package-specific selectors, or automatically click any candidate.
- A stable app-specific adapter can be proposed only after real reports from the user's installed app versions are reviewed and candidate controls are confirmed on-device.
- Snapshot paths are diagnostic references, not durable IDs; they must be re-resolved against the current tree and freshly validated before any future action.

### Validation status

- Analyzer, tests, diagnostics summary, and N12 documentation are present on `main`.
- Build, tests, lint, Actions, APK generation, installation, and runtime validation remain intentionally unrun.

## N13 — repair sender source structure and unify explicit-send evidence (2026-11-26)

- Corrected the declaration structure in `AccessibilityMessageSender.kt`: the Send-label set and semantic-label helper are class members rather than accidentally nested inside `findUniqueSendControl`. This repairs a source-level Kotlin syntax blocker introduced by the preceding Send-control refresh change.
- The direct voice-command Send path now preserves the exact focused-field text instead of trimming it before dispatch. This keeps the value passed to the sender identical to the value observed in the live editor.
- Before dispatch, the direct Send path records whether the same text was already visible in the conversation. The final verifier receives that fact and refuses to classify the operation as verified delivery when the text was already present before the click.
- Added regression coverage for the pre-existing-identical-text case in `VoiceTaskActionVerifierTest.kt`.
- Direct commits to `main`: sender structure repair `922d74f9e5b912a8e26e232c15a6aae64922852c`; exact-text and prior-history guard `d3b37e3dee7ff3cf491a37af1d52591d2c110a9f`; regression test `4d9740055a660990fa415d71cbe03c616d70c295`.
- GitHub source reads confirmed the corrected declarations, raw text preservation, prior-history guard, and regression assertion. No Gradle build, unit tests, lint, GitHub Actions, APK generation, installation, or OnePlus 13 runtime validation was run.
- Remaining boundary: a source-level correction is not a compile result. The separate legacy synchronous scroll entry point remains in the service for compatibility; the primary voice-command screen-interaction executor routes scroll requests through the verified asynchronous result path, but all legacy callers still need a repository-wide call-site audit before that compatibility API can be removed or restricted.

## N14 — preserve incomplete and privacy-redacted app-tree evidence (2026-11-26)

- Extended `AccessibilityTreeReportAnalyzer.Inventory` to preserve the report's `truncated` flag and non-negative `redactedSubtreeCount`; old schema-v1 reports without these optional fields remain compatible through safe defaults.
- The local diagnostics dialog now displays how many subtrees were omitted for privacy and warns when the 500-node/depth-bounded capture was truncated. This prevents a partial report from being mistaken for a complete inventory when a Send/Search/editable control is absent.
- Added a regression test that verifies truncation and redaction metadata survive analysis.
- Direct commits to `main`: analyzer `3a9a828b92ce3b1e95d16c0dd2a0d23c6295c14b`; regression test `e9796f2578e1281d8b567cc13ccfbcffab76350c`; diagnostics UI `e3b96870cf4697d665858b71dda13e228812a78c`; newline-escape correction `f6639b37b29bacd8f85c2c3b4e3a0d3dd8ca33ce`.
- GitHub source reads confirmed the analyzer fields, regression assertion and UI warning. No Gradle build, unit tests, lint, GitHub Actions, APK generation, installation, or OnePlus 13 runtime validation was run.
- Next evidence gate remains real, user-armed reports from the installed WhatsApp, Telegram and ChatGPT versions. The generic analyzer intentionally does not convert structural candidates into executable app-specific selectors without reviewing actual device reports and confirming the live controls.

## N15 — fail closed on legacy unverified scroll chaining (2026-11-26)

- The legacy synchronous `AccessibilityScrollController.scroll` API previously queued up to ten scroll actions with fixed delays and returned after the first accepted action. It could not observe whether each later action moved the screen, and it ignored the requested movement fraction.
- Changed the compatibility API to dispatch at most one vertical scroll action, check service activity before acting, and return false for horizontal directions or unavailable service state. It is explicitly deprecated because a synchronous Boolean cannot represent asynchronous completion and verified postconditions.
- Marked the corresponding synchronous service wrappers as deprecated. The primary voice screen-interaction executor already calls `scrollCurrentScreenVerifiedResult`, which uses the bounded verified controller and reports partial/unconfirmed outcomes without automatically replaying the gesture.
- Direct commits to `main`: controller hardening `cdd4d3c3137fa952efd92a41e1e04bbe3d473b30`; corrected deprecation annotation `8389b3d100ea252b36d45635f6de21241c9fc8d0`; service wrapper deprecations `aed613c7ef534655339a5189b007c8c974b91bc1`.
- GitHub source reads confirmed the one-dispatch legacy implementation and deprecated service entry points. No Gradle build, tests, lint, Actions, APK generation, installation, or device runtime validation was run.
- Follow-up: audit all non-service callers of the deprecated synchronous API before removing it. The GitHub code-search endpoint did not return usable call-site results in this pass, so no claim is made that every legacy caller has been eliminated.


## N16 — serialize verified scrolls and complete callbacks on service teardown (2026-11-26)

- Found a lifecycle hole in the verified asynchronous scroll controller: SahabAccessibilityService.onDestroy() removed all pending Handler messages, but the controller had no cancellation path. If a gesture verification or watchdog was pending, its caller callback could be silently abandoned.
- The controller now admits only one verified scroll operation at a time. A competing request receives an immediate rejected result rather than overlapping gestures against the same changing screen.
- Added an explicit active-operation cancellation hook. Both onUnbind() and onDestroy() cancel the active scroll before the service removes Handler callbacks, so the existing finish path completes the callback exactly once with the available evidence (accepted-but-unverified when movement was already dispatched).
- This is lifecycle serialization, not a shared mutation lease: scrolling does not acquire the editor-target lease because it has no focused-editor mutation target. It is intentionally single-flight within the scroll controller instead.
- Direct commits to main: controller single-flight/cancellation 64fbd8a3c9ded5276e05532e74b129d5fd59c1ba; service teardown cancellation 5d077428507b8254401ae369d96d6587c75bf690; lazy-property compatibility correction cccd920c4236c62e2e09794a27e2e0645a236924.
- GitHub source re-reads confirmed the single-flight guard, cancellation hook, callback completion path, and cancellation-before-Handler-removal ordering in both unbind and destroy.
- Source-only checkpoint. No build, unit tests, lint, GitHub Actions, APK generation, installation, or OnePlus 13 runtime validation was run. The controller callbacks are expected to run on the service main-thread Handler; runtime behavior during OEM-specific accessibility disconnect/rebind still needs device verification.
- Follow-up: audit all call sites of deprecated synchronous scroll APIs, then continue reviewing cross-engine arbitration for input-method commits, accessibility typing, taps, and navigation without conflating scroll movement with text-target leases.


## N17 — restore JUnit discovery for input-method lease regression tests (2026-11-26)

- During the cross-engine lease audit, found that two input-method lease tests in InteractionSessionCoordinatorTest.kt were placed after the class closing brace. They therefore were not members of the JUnit test class, and referenced the class-private target() helper from top-level scope.
- Moved the class terminator to the end of the file so both admission-policy tests are members of InteractionSessionCoordinatorTest and can access its fixture helper.
- Direct commit to main: 709c118bf90e413c612e6b5f4419502e04b9e92e.
- GitHub source re-read confirmed both test methods now appear before the final class brace. This is a source-structure correction only; no Gradle compilation or test execution was performed, so no passing-test claim is made.
- Cross-engine source review: AccessibilityMessageSender and AccessibilityInteractionController use the shared lease around accessibility text mutations; SahabInputMethodService also uses the same coordinator and INPUT_METHOD route around commitText and its immediate verification. The input-method path performs the same admission checks inline rather than calling the coordinator's convenience acquireInputMethodLease helper. That is not itself a conflict, but the duplicated policy boundary should be consolidated only after checking generation and editor-snapshot semantics.


## N18 — external Android automation research and passive UI transition learning (2026-11-26)

### Primary-source review

1. **AutoX.js / Auto.js fork — accessibility automation architecture**
   - Repository: https://github.com/automan-bot/AutoX
   - Project overview: https://github.com/automan-bot/AutoX/blob/dev-test/README_en.md
   - `ActivityInfoProvider.kt`: https://github.com/automan-bot/AutoX/blob/dev-test/autojs/src/main/java/com/stardust/autojs/core/activity/ActivityInfoProvider.kt
   - `AccessibilityBridge.java`: https://github.com/automan-bot/AutoX/blob/dev-test/autojs/src/main/java/com/stardust/autojs/core/accessibility/AccessibilityBridge.java
   - `UiSelector.java`: https://github.com/automan-bot/AutoX/blob/dev-test/autojs/src/main/java/com/stardust/autojs/core/accessibility/UiSelector.java
   - `BFS.kt`: https://github.com/automan-bot/AutoX/blob/dev-test/automator/src/main/java/com/stardust/automator/search/BFS.kt
   - Direct source observations: AutoX separates the accessibility bridge from selectors; can enumerate filtered interactive windows; offers optional UI-thread search to avoid unsafe node traversal from arbitrary threads; and tracks foreground package/activity from focused accessibility window events, with optional UsageStats and shell/dumpsys strategies. Its selector implementation traverses a UI hierarchy and supports reusable property filters.
   - SAHAB comparison: it already has a central accessibility service, interactive-window metadata, view-ID reporting, semantic target resolution and bounded tree capture. It does not yet expose an explicit selector execution-thread contract across all callers or a documented foreground-source confidence/fallback model. AutoX's shell polling and broad event mask are not copied: they have permission, battery, privacy and OEM compatibility costs and require a separate opt-in design.

2. **OpenATX uiautomator2 — selector and wait semantics**
   - Repository: https://github.com/openatx/uiautomator2
   - Its public selector API documents matching by text/description/class/resource ID and state flags, parent/child/sibling relations, optional scroll search, explicit swipe/drag gestures, and wait/wait-gone operations.
   - SAHAB comparison: the semantic target matcher already refuses ambiguous candidates; the next useful adaptation is not copying Python/ADB infrastructure into the Android app, but making target resolution and wait/postcondition evidence share a common selector contract.

3. **DroidBot — model-based UI exploration**
   - Repository: https://github.com/honeynet/droidbot
   - Research paper: https://ylimit.github.io/static/files/DroidBot_ICSE2017.pdf
   - DroidBot builds a UI transition graph while exploring an app and uses the graph to guide subsequent inputs rather than relying only on random events. This is a relevant learning pattern for SAHAB, but autonomous exploration/random tapping is not appropriate for a user-facing assistant.
   - SAHAB adaptation: passively record only observed same-package structural screen transitions, rank previously observed next states, and never replay an action merely because a transition was seen before.

4. **Android platform contract**
   - Accessibility service guide: https://developer.android.com/guide/topics/ui/accessibility/service
   - AccessibilityService API: https://developer.android.com/reference/android/accessibilityservice/AccessibilityService
   - AccessibilityNodeInfo API: https://developer.android.com/reference/android/view/accessibility/AccessibilityNodeInfo
   - Android explicitly distinguishes input focus from accessibility focus. `dispatchGesture()` can cancel gestures already in progress, including gestures from the user or another service; a successful dispatch return is not the same as a completed gesture. This supports SAHAB's requirement to verify the postcondition and to treat cross-service gesture arbitration as a system-level limitation, not just an in-process lock.

### Implemented in SAHAB

- Added `ScreenTransitionGraphPolicy.kt`: deterministic transition counting, per-package and global bounds, frequency-ranked next-state hints, and rejection of blank/self transitions.
- Added `ScreenTransitionGraphMemory.kt`: persists only package names, opaque structural fingerprints, and observation counts. It stores no UI labels, text, coordinates, screenshots, contact names, or message bodies.
- Integrated passive observation into `ScreenContextMemory.capture()`: a transition is recorded only when the package remains the same and the structural fingerprint changes. Package changes do not create cross-app edges.
- Added `ScreenTransitionGraphPolicyTest.kt` covering self/blank rejection, repeated observations, package isolation/ranking, and per-app eviction.
- The graph is advisory data only. No click, send, swipe, navigation or task is automatically executed from a predicted edge. It is not yet connected to a task planner; this avoids turning a statistical guess into an action.

### Direct commits to main

- Policy: `0472e7cf1718556aa727460d094885a13d10b317`
- Persistent memory: `39df4a4d333d418dffee60f1618e0b90bda82176`
- Policy tests: `39137392bde18eb6052d2511f202180ca53bef89`
- Screen-context integration: `ae09a9062a5be3fa96f4717cffc7cb800c916347`
- Per-app/global bound correction: `0dcdbae72d9d3e48e3e23056106874293c449620`
- Test bound update: `2f2fbe53d9c08304285f56b2de41ace13197753d`

### Evidence and limits

- Upstream AutoX source files were fetched and inspected directly, including its activity provider, bridge, selector, and breadth-first search implementation. DroidBot and OpenATX public repositories and Android's official API documentation were reviewed as external references.
- This is a source-derived implementation checkpoint, not proof of on-device learning quality. No build, unit tests, lint, GitHub Actions, APK generation, installation, or OnePlus 13 runtime test was run.
- The passive graph observes only transitions that occur while SAHAB's accessibility event path captures a valid root. It does not infer hidden screens, actions, or transitions that were never observed. The graph is bounded to 32 edges per package and 512 edges globally.
- No proprietary Huawei/ColorOS/OxygenOS implementation was obtained or reverse-engineered in this pass. Device-vendor internals must not be inferred from AutoX or generic Android APIs.
- Next research/implementation target: unify the target-selector contract and asynchronous wait/postcondition model, then audit every direct gesture dispatch site against Android's cross-service cancellation semantics.


## N19 — centralize all discovered SAHAB gesture dispatches (2026-11-26)

- The Android API documentation states that `dispatchGesture()` cancels gestures already in progress, including those from the user or another accessibility service. This is stronger than a normal per-feature concurrency concern.
- Source audit found direct gesture dispatch paths in `AccessibilityInteractionController` (tap fallback, drag, long press), `AccessibilityTextEditingController` (human-like tap fallback), and `AccessibilityScrollController` (directional swipe). Before this change, each controller could independently submit a gesture.
- Added `AccessibilityGestureCoordinator` and a small lease coordinator. All discovered SAHAB tap/drag/long-press/scroll gesture dispatches now pass through one process-local single-flight gate. The gate releases on Android completion/cancellation, rejects competing SAHAB requests, and has a bounded watchdog for missing callbacks.
- Converted the interaction controller's callback-aware and synchronous gesture paths, the text-editing fallback tap, and the verified-scroll swipe path to the shared dispatcher. Node-level `performAction(ACTION_CLICK)` remains preferred and does not need a gesture lease.
- Added `AccessibilityGestureLeaseCoordinatorTest` for single-owner admission and stale-release protection.
- This only serializes SAHAB's own dispatches. It cannot lock out the user's finger or another installed accessibility service; Android may still cancel an in-flight gesture from outside SAHAB. That external contention must remain a reported cancellation/ambiguous outcome, not be retried blindly.
- Direct commits to main: coordinator `228e7fabbe290fa2fefab0d70e71f7ad96610313`; lease tests `c55fb96f44f624ad7885fc03f2104d859861e6b6`; interaction controller migration `7c990c2abf105a61592fd3ae74f4c71c5eb893de`; text-editing migration `84d4ffcf3525564ffee5b54f3ed32cbace9c7430`; scroll migration `0792bf327e78e2f6522615ba2027f0c05c1a6de7`.
- GitHub source re-reads confirmed that the three migrated controllers no longer contain direct `dispatchGesture()` calls; the remaining direct platform call is inside the shared coordinator.
- No build, unit tests, lint, GitHub Actions, APK generation, installation, or device runtime validation was performed. The tests are added but not claimed to pass.

## N20 — strengthen semantic identity for resolved screen targets (2026-11-26)

- Re-read the current main implementations of AccessibilityTargetResolver, ScreenTargetMatcher, AccessibilityNodeQueries, AccessibilityActionVerifier, and the interaction session coordinator before editing.
- External references reviewed: Android UI Automator's documented waitForExists / waitUntilGone distinction and the newer AndroidX node-query API's bounded polling/stability semantics; AutoX selector/bridge design was also checked as a source-level comparison. These references support keeping selector identity, visibility/focus state, and asynchronous postconditions as separate concepts.
- Found a specific identity weakness in AccessibilityTargetResolver: candidate identity was only the four screen-bound coordinates. That could collapse two semantically different controls that happen to overlap, even though the matcher is supposed to collapse only descendants that resolve to the same actionable ancestor.
- Added AccessibilityTargetIdentityPolicy, which includes package, window ID, resolved node class, resource/view ID, and screen bounds. The resolver now derives identity from the selected actionable ancestor, so multiple descendants promoted to the same clickable parent can still collapse while overlapping controls with different semantic identities remain distinct.
- Added AccessibilityTargetIdentityPolicyTest for same-ancestor stability, overlapping distinct controls, package/window isolation, and invalid identity inputs.
- Direct commits to main: resolver integration f8db69afe6805162d7a33ea20c17a39a0d2cfbc4; identity policy 48a1c542944350fe6c236b96cc1005762a7cd797; policy tests 128312c1bb4800c47d2ceb1f5570d1568683abc2.
- This does not claim that every Android app exposes stable resource IDs or unique semantic node classes. If two distinct controls expose identical package/window/class/view ID/bounds, the identity remains indistinguishable and the matcher must continue to reject ambiguous candidates rather than guess.
- No build, unit tests, lint, GitHub Actions, APK generation, installation, or device runtime validation was run. The added tests are source artifacts only and are not claimed to pass.
- Next: implement a bounded, cancellation-aware wait/postcondition policy that distinguishes target appearance, target disappearance, stable state, and screen-change evidence; do not convert gesture completion or dispatch acceptance into task success.

## N21 — bounded stable postcondition waiting (2026-11-26)

- External Android references reviewed: UI Automator `UiObject.waitForExists()` and `waitUntilGone()` semantics; current UI Automator guidance for `waitForStable()`; Android `AccessibilityService` and `AccessibilityEvent` documentation warning that accessibility trees can be stale and that event delivery is only a signal to inspect the current hierarchy.
- Added `AccessibilityPostconditionWaitPolicy` and tests. A postcondition is not accepted from one transient sample: it must remain true for consecutive samples with the same nonblank screen signature, package, and interaction generation. A signature, package, or generation change restarts the stability window. The required sample count is bounded to 1–5.
- Added `AccessibilityActionVerifier.verifyUntil()`: bounded polling (250 ms–10 s, 50–500 ms intervals), service lifecycle checks, optional expected package/generation guards, and ambiguous timeout/context-change outcomes. It does not retry the action, retain screen text, or equate dispatch acceptance with success.
- Migrated the existing non-gesture `verifyResult()` path to wait for two stable samples of a changed-screen postcondition. Migrated the gesture verifier's post-completion screen-change check to the same wait path; Android gesture completion remains a prerequisite and not a success result by itself.
- Added tests for repeated stable samples, transient signature changes, package/generation changes, unmet conditions, missing signatures, and bounded stability requirements.
- Direct commits to main: verifier integration and stable wait `da46544e9d907b72d251f1d899eb9fb5b8f17dd1`; stable sampling policy `265dc957d88292f291adb601e7737b7ee3289189`; tests `504c516fa5db8cdda2f9962fb732d9bc0aa632d2`; callback initialization correction `25031079600a8981dbb3fec5af5defa6bc4abdfa`; shared sample snapshot `bd879bd9b559fc825674876918ef5965212fa15e`; safe completion callback holder `10d24c77d0e09af164b1b128ddc627d52c53d8d4`; nullable callback handling `57aac309d53f4a26edb7454d4e6a4d1fad85199e`; gesture postcondition migration `9ccd1ef5c890810ca3ca50412ea289a4f2fc5eae`; package/generation isolation `51137024decd33e01960529c687ff475c0e7fbd3`; package/generation test `4a646884feaac7d60aafa03b34cade6d162b3897`.
- Important limitation: the current migrated postcondition is still screen-change evidence, not a semantic assertion that a particular button appeared/disappeared or a message was sent. `verifyUntil()` exposes a caller-supplied predicate for those future action-specific postconditions, but callers must provide a trustworthy predicate from a fresh bounded screen observation before those stronger claims can be made.
- No build, unit tests, lint, GitHub Actions, APK generation, installation, or device runtime validation was run. Source was re-read after writes; tests are present but not claimed to pass.
- Next: migrate action-specific flows to explicit predicates (target visible/gone, exact focused text, composer cleared, foreground package) and ensure each predicate is derived from a fresh screen snapshot rather than a stale node reference.


## N22 — action-specific send dispatch contract (2026-11-26)

- External Android primary references reviewed:
  - `AccessibilityNodeInfo.performAction()` returns whether the requested node action was performed; this is not a remote-service delivery acknowledgement: https://developer.android.com/reference/android/view/accessibility/AccessibilityNodeInfo
  - `AccessibilityNodeInfo.refresh()` refreshes a node and returns false when its represented view is no longer in the tree: https://developer.android.com/reference/android/view/accessibility/AccessibilityNodeInfo#refresh()
  - `AccessibilityService.getRootInActiveWindow()` returns the currently active accessibility root when the service has permission to retrieve window content; SAHAB must reacquire live application roots rather than retain stale nodes across asynchronous waits: https://developer.android.com/reference/android/accessibilityservice/AccessibilityService
- Compared the current SAHAB implementation: text entry already re-resolves the focused editor and checks exact field text on the same target; the message sender revalidates the package, focused editor, interaction generation, unique explicit Send control, and refreshes that control immediately before its irreversible click.
- The remaining contract gap is after the Send click: `AccessibilityMessageSender.sendCurrentMessage()` returns a Boolean dispatch acknowledgement. That value must not be interpreted as a message being sent, accepted by the remote service, or delivered.
- Added `VoiceTaskActionVerifier.messageSendDispatchResult()`: rejected dispatch is a verified failure; accepted dispatch is explicitly AMBIGUOUS with no evidence source until a fresh action-specific postcondition is observed.
- Added `AccessibilityMessageSender.sendCurrentMessageResult()` as a typed API alongside the legacy Boolean method, preserving compatibility while giving future callers a result that cannot be mistaken for delivery.
- Added two regression tests for accepted-but-unverified and rejected dispatch outcomes.
- Direct commits to main: verifier policy `6c8f89c9c1472d647a7d76f6f6c4637b47decb6a`; typed sender API `03613bab80fe8ea8c4b064e42a26deed1df72d3c`; regression tests `fde245c474d4fb36e7ecd9edbfb038d0b554b7af`.
- Scope limitation: existing call sites have not yet been migrated to the typed sender result, and no trustworthy per-app outgoing-message bubble predicate has been connected. The legacy Boolean method remains for compatibility and still means dispatch acceptance only. No delivery/read receipt is inferred.
- No build, unit tests, lint, GitHub Actions, APK generation, installation, or device runtime validation was run. The new tests are source-only and are not claimed to pass.
- Next: trace every production call site of the sender and migrate it to the typed result; then add a fresh, bounded same-package observation for composer clearing plus a newly appeared outgoing-message element, while refusing ambiguous or app-specific inaccessible states.


### N22 external-source cross-check (2026-11-26)

The implementation decisions above were cross-checked against these independently maintained/public sources:

1. Android Developers — `AccessibilityNodeInfo.performAction()` only documents whether the node action was performed; `refresh()` returns false when the represented view is no longer in the tree. This supports separating dispatch acceptance from app/business outcome:
   https://developer.android.com/reference/android/view/accessibility/AccessibilityNodeInfo
2. Android Developers — modern UI Automator `waitForStable()` waits for accessibility-tree changes to settle, while explicitly warning that UI stability does not prove background work is idle:
   https://developer.android.com/training/testing/other-components/ui-automator
3. AndroidX UI Automator — `waitForExists()` and `waitUntilGone()` are separate visibility predicates with bounded timeouts, not generic action-success signals:
   https://developer.android.com/reference/androidx/test/uiautomator/UiObject
4. OpenATX uiautomator2 — selector APIs provide explicit `wait()`, `wait_gone()`, `exists()`, and selector-based click operations; its XPath implementation polls for disappearance rather than inferring it from a click return:
   https://github.com/openatx/uiautomator2
   https://github.com/openatx/uiautomator2/blob/master/uiautomator2/xpath.py
5. OpenATX uiautomator2 CLI skill — documents selector matching by text, description, resource ID, class, package, and state flags, plus separate wait-for-appearance and wait-for-gone commands:
   https://github.com/openatx/uiautomator2/blob/master/skills/uiautomator2/SKILL.md
6. DroidBot (ICSE-C 2017) — documents UI-guided exploration using a generated state-transition graph without requiring app instrumentation; relevant to SAHAB's graph memory, but it is a testing/exploration tool, not proof of reliable end-user task completion:
   https://github.com/honeynet/droidbot
   https://ylimit.github.io/static/files/DroidBot_ICSE2017.pdf
7. AutoX.js — source project description confirms an Android accessibility-based automation runtime and selector API; treat it as an implementation comparison, not as an Android platform guarantee:
   https://github.com/automan-bot/AutoX/blob/dev-test/README_en.md

Research conclusion: SAHAB should use fresh selector re-resolution and distinct appearance/disappearance predicates, then require stable repeated observations. A successful `performAction()`, a completed gesture, an empty composer, or a stable screen must not alone be described as remote message delivery. For send, the strongest accessible UI evidence may establish that an outgoing message appeared in the conversation; delivery/read status requires a separate explicit indicator and may not be exposed by the target app.


## N23 — typed send flow and stable, same-app UI postcondition (2026-11-26)

### External research used

1. Android Developers — `AccessibilityNodeInfo` documents `ACTION_SET_TEXT`, `findAccessibilityNodeInfosByText()`, `findAccessibilityNodeInfosByViewId()`, and warns that node objects can become out of sync with their backing view hierarchy. SAHAB must inspect fresh roots and avoid treating a retained node as current evidence:
   https://developer.android.com/reference/android/view/accessibility/AccessibilityNodeInfo
2. Android Developers — `AccessibilityService.findFocus()` can locate input/accessibility focus across windows only when the service has the required window-content capability and interactive-window flag; embedded SurfaceView hierarchies can still limit discovery:
   https://developer.android.com/reference/android/accessibilityservice/AccessibilityService#findFocus(int)
3. Appium UiAutomator2 — accessibility-based automation waits for the event stream to become idle by default; disabling waits can make interactions faster but risks acting during transitions:
   https://appium.github.io/appium-uiautomator2-driver/latest/troubleshooting/
4. Appium UiAutomator2 settings — documents bounded `waitForIdleTimeout` and `waitForSelectorTimeout`; dynamic elements may not be immediately visible, so selector wait is distinct from action dispatch:
   https://github.com/appium/appium-uiautomator2-driver/blob/master/docs/reference/settings.md
5. Android Developers — `AccessibilityNodeInfo` exposes the explicit `ACTION_CLICK` and `ACTION_SET_TEXT` action semantics; this is UI control, not remote service acknowledgement:
   https://developer.android.com/reference/android/view/accessibility/AccessibilityNodeInfo

### Repository inspection and implementation

- Re-read the live `main` versions of `AccessibilityMessageSender.kt`, `VoiceTaskActionVerifier.kt`, `VoiceTaskTextInputHandler.kt`, `SahabAccessibilityService.kt`, `AccessibilityNodeQueries.kt`, and the existing postcondition wait policy before editing.
- Found that the only production task sender path still called the legacy Boolean service API and waited once for 900 ms. The Boolean represented dispatch acceptance, not task completion.
- Added a typed service entry point `sendMessageResult()` and migrated `VoiceTaskTextInputHandler` to it. The legacy Boolean method remains for compatibility, but this task path no longer uses it.
- Replaced the single 900 ms check with a bounded 3-second observation loop at 120 ms intervals. It requires two consecutive samples with the same package, structural signature, and interaction generation.
- Changed the task-facing `currentScreenSignature()` observation to compute from a fresh live accessibility root through `ScreenContextMemory.liveSignature()`, rather than reusing the last persisted event signature. The cached signature remains available for passive memory, but it is no longer used as fresh send evidence.
- Added a send-specific predicate: exact message text must be newly visible outside editable fields, the composer must be observably empty, the app package must remain the target package, the interaction generation must remain unchanged, and a fresh nonblank screen signature must exist.
- The message body is compared transiently through the existing screen query; it is not copied into persistent transition memory or the postcondition progress object.
- Missing focused composer, unavailable signature, changed package/generation, pre-existing visible text, or timeout leaves the outcome unconfirmed. No retry or second Send is triggered. If the accessibility service is unavailable or the bounded observer cannot be scheduled, the flow stops with an explicit failure/ambiguous result and does not retry.
- User-facing success text now says the message text appeared in the conversation UI and explicitly does not claim delivery or read status.

### Direct main commits

- Typed send postcondition policy: `ae4da6607f05e10d27dc6972a08729514103b0c5`
- Typed service API: `9edc1dacb8a0921ac2794fe41b9afce1ad090e03`
- Task flow migration to bounded stable observation: `e81f7d25e09b909732fd6668567a5b1f4cd8d353`
- Remove obsolete structural signature capture: `f0ee2e338fbfa0d1844db40923f3b4a0607c8aa3`
- Regression tests: `ae9fd3346f5befbff80a1d4e3123d13481de34e4`

### Boundaries

- A newly visible text node plus an empty composer is evidence of a UI-level outgoing message state only. It does not prove server acceptance, network delivery, recipient receipt, or read status.
- Some apps may not expose an empty focused composer after sending, may hide message content from Accessibility, or may not update the signature. Those cases intentionally remain AMBIGUOUS.
- No build, unit tests, lint, GitHub Actions, APK generation, installation, or device runtime validation was run. The added tests are source-only and are not claimed to pass.
