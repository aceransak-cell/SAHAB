# SAHAB Manual Device Test Matrix

This checklist is intentionally manual. Do not run Gradle, tests, or GitHub Actions automatically.

## Device and service lifecycle
- [ ] Install the APK on Android 16 / OxygenOS.
- [ ] Grant microphone permission and enable the Accessibility service.
- [ ] Start continuous listening from the app.
- [ ] Lock and unlock the device; confirm the foreground-service notification remains accurate.
- [ ] Switch between three apps; confirm listening recovers without duplicate command execution.
- [ ] Test battery saver, background restrictions, and a device restart.
- [ ] Revoke microphone permission while listening; confirm SAHAB stops safely and explains why.

## Arabic speech and command/dictation separation
- [ ] Test Modern Standard Arabic and colloquial variants for open, back, home, scroll, type, and search.
- [ ] Test commands in a noisy room and with media playing.
- [ ] Start dictation, speak ordinary sentences containing command-like words, and confirm they are typed rather than executed.
- [ ] Say an explicit control command during dictation and confirm the documented dictation behavior.
- [ ] Test long utterances and pauses; confirm no truncation or duplicate execution.
- [ ] Start recognition through the Android default speech provider; confirm the Arabic language is selected and partial/final callbacks arrive.
- [ ] Disable network access and test recognition; record whether the installed provider and Arabic pack actually work offline.
- [ ] Repeatedly speak short commands; confirm each recognition session is destroyed and restarted without a busy-recognizer error.
- [ ] Test provider unavailable, Arabic unavailable, microphone denied, no-match, timeout, and recognizer-busy errors; confirm visible status and safe recovery.

## App discovery and launch
- [ ] Open each installed app by Arabic alias and visible launcher name.
- [ ] Test two apps with similar labels; confirm SAHAB asks for a choice rather than guessing.
- [ ] Choose an app from the installed-app index; confirm the choice is remembered locally.
- [ ] Test an app that is not installed; confirm no browser fallback.
- [ ] Test a cloned app or work-profile app if the device exposes one; document Android visibility limitations.
- [ ] Confirm foreground-package verification before SAHAB interacts with a newly opened app.

## Search, result reading, and navigation
- [ ] Search inside YouTube, WhatsApp, Telegram, Chrome, Instagram, Gmail, and Maps.
- [ ] Confirm results are displayed as text only; SAHAB must not speak them aloud.
- [ ] Say "افتح النتيجة الثانية" immediately after reading; confirm it selects the matching item on the same screen.
- [ ] Change apps or navigate to another screen, then repeat the ordinal command; confirm stale result context is not reused.
- [ ] Test keyboard submit and search fields with more than one editable field visible.
- [ ] Test Back, Home, and Recents while a keyboard or modal is open.
- [ ] Test search screens with ads, suggested content, and sticky toolbars; record any ordinal mismatch.

## Screen interaction and OCR
- [ ] Test named click, long press, drag, quarter/half/full swipe, copy, paste, select-all, and text-range selection.
- [ ] Confirm each click and scroll reports whether a screen change was observed.
- [ ] Confirm SAHAB does not automatically repeat an unverified click or swipe.
- [ ] Run local Arabic OCR on Arabic text, mixed Arabic-English text, and Arabic-Indic/Persian digits.
- [ ] Verify password and sensitive verification fields are masked before OCR.
- [ ] Test OCR with dark mode, small fonts, rotated screens, and keyboard visible.
- [ ] Confirm no screenshot or OCR text is uploaded or persisted by the diagnostics log.

## Safety and recovery
- [ ] Say "send" only after composing a test message; confirm sending happens only after the explicit command.
- [ ] Test contact selection with multiple numbers; confirm the dialer opens without placing a call.
- [ ] Cancel a multi-step task during each step; confirm no later step runs.
- [ ] Cause an app launch/search failure; confirm retries are bounded and the task stops with a clear reason.
- [ ] Repeat the same recognized utterance; confirm the duplicate-result guard prevents a second action.
- [ ] Inspect and clear the local diagnostics log; confirm it contains event names/status only, not transcripts or private content.

## Release gate
- [ ] All critical safety checks pass.
- [ ] No unexplained crash or ANR during a 30-minute listening session.
- [ ] Search and ordinal-selection behavior is correct in every supported app/version tested.
- [ ] Android provider offline behavior has been tested without network access and documented; do not claim offline support unless it passed.
- [ ] Record device model, Android build, app versions, failures, and reproduction steps before release.

## Universal interaction engine qualification (added 2026-11-26)
- [ ] Enable SAHAB IME manually in Android Settings, select it for a test editor, then restore the user's preferred keyboard; confirm SAHAB never changes the default keyboard without the user's action.
- [ ] With an ordinary non-sensitive editor focused, verify the Accessibility route writes once and reports success only after exact same-target postcondition evidence.
- [ ] Repeat with two focused editors, a hidden/disabled editor, password field, OTP field, and protected field; confirm SAHAB refuses ambiguous or sensitive targets.
- [ ] Start a write transaction, scroll the application screen, then attempt to reuse the earlier target snapshot; confirm generation invalidation rejects it.
- [ ] Start IME dictation, switch app or editor before recognition completes, then deliver a test result; confirm the stale route/target is rejected and no alternate editor receives text.
- [ ] Exercise IME commit with text, number, phone, date/time, password, numeric-password, empty, oversized, changed-selection, and detached-editor cases; record actual InputConnection behavior by app.
- [ ] Open a Compose-backed and a WebView-backed app; record whether Accessibility exposes editors, whether OCR is available, and whether vision candidates can be mapped to live unique Accessibility elements.
- [ ] Confirm accepted-but-unverified WRITE/PASTE/SELECT/SEARCH mutations are not automatically repeated and do not proceed to SEND/SUBMIT.
- [ ] Verify learning records contain only app/action/screen fingerprints and aggregate outcomes; no hint text, labels, message payload, transcript, screenshot, or OCR text is persisted.
- [ ] Record app package/version, Android build, route, evidence source, outcome reason code, and reproduction steps for each failure.
- [ ] Request «اقرأ الشاشة» and explicit screen OCR in several apps; confirm visible/enabled/non-sensitive editable field candidates are counted in NavigationKnowledgeStore by app version and structural signature.
- [ ] Confirm the field catalog excludes password, OTP, PIN, and payment-card fields and stores no labels, hints, typed values, OCR text, screenshots, transcripts, or message bodies.
- [ ] Confirm automatic OCR used only as a click-resolution fallback does not write field observations; catalog writes occur only for explicit screen read/OCR requests.

## Sensitive editor and IME lifecycle checks (added 2026-11-26)
- [ ] Verify Accessibility refuses focus/write for password, OTP/verification, passcode/PIN, payment-card, CVV/CVC and IBAN editors when Android exposes semantic hints or password flags.
- [ ] Verify the registered IME applies the same shared sensitivity policy using EditorInfo inputType, hintText, label and privateImeOptions; ordinary search/message/email fields remain eligible when otherwise safe.
- [ ] Switch apps, editors, or keyboards while IME dictation is active; confirm `onStartInput`, `onFinishInput`, and `onDestroy` stop the bound dictation session and no transcript is redirected to a different editor.
- [ ] Confirm an app that exposes no sensitivity hint for an OTP field is documented as an Android metadata limitation; do not infer safety from the absence of a hint.
- [ ] Trigger OCR only as an internal fallback for a click target; confirm it does not persist field observations. Trigger explicit screen read/OCR; confirm only the bounded privacy-minimized catalog is updated.


## Learned field-role and task postcondition regression (added 2026-11-26)
- [ ] Read the same app screen explicitly at least twice, then remove/lose the search label while preserving the same structural screen and field identity; confirm the prior `search` role can help discovery only for that exact app version and screen.
- [ ] Confirm one observation, observations older than 90 days, future-dated records, changed app versions, changed screen geometry, and ambiguous field-to-snapshot mappings do not supply a search-role hint.
- [ ] Confirm a learned role never bypasses live unique-target resolution, visibility/enabled checks, shared sensitivity filtering, focus validation, interaction generation, or same-target post-write verification.
- [ ] Search for a query while old results remain visible; confirm unchanged old results are reported as unconfirmed rather than success. Confirm changed non-empty results can satisfy the result postcondition.
- [ ] Send a message once; confirm success requires a changed screen signature, visible message text, and a cleared focused composer. If the composer remains populated or cannot be read, confirm SAHAB reports an unconfirmed outcome and never retries.

- [ ] Keep the system IME visible while invoking Send; confirm the sender resolves the foreground application window rather than the IME window and refuses if the app editor is unavailable.
- [ ] Present multiple focused editable candidates in the app window; confirm Send refuses instead of selecting the first editor.
- [ ] Switch to a different app between the task's send precheck and dispatch; confirm the expected-package guard refuses to send into the newly foregrounded app.
- [ ] Change the focused editor text after the Send precheck but before dispatch; confirm the sender refuses unless the live text exactly matches the expected payload.
- [ ] Switch apps or focus another editor between verified search typing and submission; confirm search submission refuses unless package, target generation, unique focused field, and exact query still match.
- [ ] Force an accepted-but-unverified search text mutation; confirm neither current-app search nor named-app search retries the write or submits it.
- [ ] Keep a browser open on an unrelated URL, request a different site, and confirm the task is not reported successful unless the foreground browser exposes a changed or already-matching requested URL.
- [ ] During long-press or drag verification, switch to another app before the postcondition is read; confirm a screen change in the new app is not mistaken for success. Global Back/Home/Recents may legitimately change packages.
- [ ] Change the focused composer, switch application windows, or replace the Send control between the initial Send precheck and dispatch; confirm the final gate refuses unless exact package, payload, editor generation/identity and Send-control identity still match.
- [ ] Exercise Home/Back/Recents, long-press and drag through typed-result APIs; verify rejected dispatch is a failure, accepted-but-unchanged or stale evidence is ambiguous, and same-app requirements are enforced for element-local gestures.
- [ ] Unbind or destroy the Accessibility service after a tap is accepted but before its delayed screen check; confirm the callback reports ambiguous rather than success and does not remember a stale target.
- [ ] Force a label/ordinal/OCR-mapped tap to use GestureDescription rather than ACTION_CLICK; verify callback completion is required before the same-app screen check and that cancellation is reported as failure.
- [ ] Exercise click-by-view-ID, grounded-bounds click, and app-defined custom Accessibility actions after changing the foreground app or screen between target resolution and dispatch; confirm stale identities are refused and same-app postconditions are required.
- [ ] Switch foreground apps between a task's TypeText precheck, editor re-resolution, and post-write verification; confirm writes are refused before mutation or reported ambiguous after accepted mutation, never redirected to the new app.
- [ ] Switch away from a named app after its search submission but before results are read; confirm results from the new foreground app cannot verify the original search.
- [ ] Start a multi-step plan that opens an app then types/searches/clicks; manually switch to another app between steps and confirm the task aborts instead of continuing in the new app. Verify a new task starts with no inherited package binding.
