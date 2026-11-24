# SAHAB Input Method — Manual Device Validation

Status: test plan only. No build, install, or device test has been performed.

## Preconditions

1. Build and install the current SAHAB APK through the project's normal, explicitly requested release/test workflow.
2. Open SAHAB → Tools → Settings → “تفعيل لوحة سحاب الصوتية”.
3. In Android's keyboard settings, enable “سحاب — الإملاء الصوتي” only after reviewing the system warning.
4. Select SAHAB from Android's keyboard picker in a disposable test field. Do not make it the default keyboard unless the tester explicitly chooses to.
5. Grant microphone permission and confirm the existing SAHAB voice service can start and display its foreground notification.

## Required checks

| Case | Procedure | Expected result |
|---|---|---|
| Ordinary text | Focus a disposable multiline text field, select SAHAB, tap “ابدأ الإملاء الصوتي”, dictate a short phrase | Text appears once in the focused field; SAHAB reports verification only if same-target postconditions match |
| Selected range | Select a short portion of disposable text, dictate replacement | Selected range is replaced once; cursor and resulting text are checked |
| Focus lost before dictation | Start with a field focused, then switch away before speech completes | No text is inserted into another app or field |
| App/window switch | Change app while dictation is active | Old target is rejected; no stale InputConnection write |
| Password | Focus a password field and attempt the voice path | IME transaction is rejected; no password content is read or stored |
| OTP/verification | Use a labelled disposable verification-code field | Semantic field resolver rejects the target |
| Unsupported editor | Use a non-text editor or an editor that does not expose selection/extracted text | Fail closed without mutation |
| InputConnection rejection | Exercise a test editor that returns false from commitText | Report rejection; do not fall through to Accessibility or clipboard |
| Ambiguous postcondition | Use a test editor that accepts commitText but withholds/changes verification data | Report ambiguity; never repeat the insertion |
| Explicit send | Dictate text in a messaging composer | Text is entered only; Send is not activated |
| IME disabled | Select another keyboard and use SAHAB's existing dictation path | Existing Accessibility route remains available |
| Settings shortcut | Tap the SAHAB keyboard settings button | Android input-method settings open; SAHAB is not enabled or selected automatically |

## Privacy and safety checks

- Use synthetic text and disposable fields only.
- Never use real passwords, OTP values, payment data, private messages, or personal records in this test.
- Verify logs, diagnostics, and learning memory contain no dictated text, surrounding editor text, selection payload, or clipboard contents.
- Confirm each dispatched mutation happens once. An AMBIGUOUS result must stop without fallback or retry.

## Evidence to record

Record Android version, device model, app package/version, target app and editor type, selected IME, expected result, observed result, and a redacted logcat excerpt containing reason codes only. Do not capture field contents or credentials.

## Completion gate

Do not mark IME as device-verified until all required cases pass on the target device and at least one independent third-party editor. A source review or successful API return is not device verification.
