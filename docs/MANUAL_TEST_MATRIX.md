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
