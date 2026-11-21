# Termux + Wireless ADB workflow for SAHAB

**Status:** Development and device-diagnostics reference  
**Target repository:** `aceransak-cell/SAHAB`  
**Branch:** `main`

## Purpose

Termux on the development phone is used to run Android Platform Tools (ADB), inspect the active screen's exposed UI hierarchy when necessary, and export temporary diagnostic reports. This is a developer workflow; it is not a runtime dependency of the SAHAB Android application.

Future external-app text entry must continue to use SAHAB's native Android Accessibility integration. Do not make production text injection depend on a Termux process, an ADB pairing session, a shell command, or a hard-coded device address.

## Observed Termux environment

The user's successful Termux session reported:

- `android-tools 37.0.0p1-3`
- `python 3.14.10`
- Android storage access initialized with `termux-setup-storage`
- ADB wireless pairing succeeded, followed by a separate ADB connect operation.
- `adb devices -l` initially showed no connected devices before pairing and connecting.

These are observed session details, not fixed minimum versions.

## Initial Termux setup

Run in Termux:

```bash
pkg update -y
pkg install android-tools python -y
termux-setup-storage
```

Approve Android's storage permission prompt. Termux's shared Downloads directory is normally available at:

```text
~/storage/downloads
```

## Wireless ADB pairing and connection

1. On the Android device, enable **Developer options → Wireless debugging**.
2. Open **Pair device with pairing code**. Read the IP address, pairing port, and temporary pairing code from that dialog.
3. In Termux, pair using the values currently shown by Android:

   ```bash
   adb pair <IP_ADDRESS>:<PAIRING_PORT>
   ```

4. Return to the main **Wireless debugging** screen. Read the current **IP address & Port**. This is the connect port, not the pairing port.
5. Connect:

   ```bash
   adb connect <IP_ADDRESS>:<CONNECT_PORT>
   ```

6. Verify:

   ```bash
   adb devices -l
   ```

A device listed with state `device` is connected and authorized. `unauthorized`, `offline`, or an empty device list means the workflow is not ready. Android may change ports after wireless debugging is restarted; always read the current values from Settings.

### Credential handling

Never commit or log the temporary pairing code, ADB private keys, device-specific pairing files, or live connection credentials. Do not hard-code the user's IP address or ports in SAHAB source, documentation examples, scripts, or tests. Use placeholders as shown above. Revoke wireless debugging authorizations in Android Developer options when no longer needed.

## Read-only UI hierarchy diagnostics

With the target app already open and ADB connected:

```bash
adb shell uiautomator dump /sdcard/sahab-ui.xml
adb pull /sdcard/sahab-ui.xml ~/storage/downloads/sahab-ui.xml
```

The resulting XML may contain private on-screen text, account identifiers, or other sensitive content. Treat it as sensitive diagnostic data:

- Inspect only screens and apps the device owner intends to examine.
- Do not commit raw XML, screenshots, exported screen text, or unredacted reports.
- Do not send screen text to logs, analytics, crash reports, or remote services.
- Delete temporary dumps after the investigation.
- Record only the minimum structural facts needed to debug a UI interaction.

UIAutomator output is a snapshot of the currently exposed screen, not the app's source code and not a complete inventory of all screens. Some apps hide nodes or expose incomplete metadata.

## SAHAB native text-injection architecture

The production path is the existing Android Accessibility service, not Termux/ADB.

Current owners inspected on `main`:

- `SahabAccessibilityService.kt` — registered accessibility service and public interaction facade.
- `AccessibilityTextEditingController.kt` — focused-field editing, `ACTION_SET_TEXT`, append/replace/clear operations, and read-back verification for supported edits.
- `AccessibilityNodeQueries.kt` — focused editable-field lookup and editable candidate collection; password nodes are excluded from these queries.
- `AccessibilityClipboardController.kt` — guarded clipboard paste, with a verified `ACTION_SET_TEXT` fallback where applicable.
- `AccessibilityInteractionController.kt` — UI target resolution and search-field entry.
- `AccessibilityMessageSender.kt` — separate, guarded send-button resolution; it requires one unambiguous visible/enabled Send target and a non-empty focused non-password field.
- `app/src/main/res/xml/accessibility_service_config.xml` — declares interactive-window and view-ID retrieval capabilities.
- `app/src/main/AndroidManifest.xml` — registers `SahabAccessibilityService` with `BIND_ACCESSIBILITY_SERVICE`.

### Required behavior for future text injection work

1. Reuse the existing `SahabAccessibilityService` and its controllers. Do not add a second AccessibilityService or a parallel Termux-based production engine.
2. Resolve one visible, enabled, editable, focused target. Reject ambiguous targets and password fields.
3. Prefer `AccessibilityNodeInfo.ACTION_SET_TEXT` when the target exposes and accepts it.
4. Verify the resulting field value after the action; an accepted action alone is not proof that the intended text was inserted.
5. Use the existing clipboard controller only as a guarded fallback, and verify the resulting field state.
6. Keep text insertion separate from message submission. Never press Send automatically unless the user's command clearly requests sending and the existing unique-target and confirmation rules are satisfied.
7. Do not persist dictated text or screen contents in diagnostics. Keep temporary data in memory and clear it according to the existing privacy rules.
8. If a target app does not expose a usable editable node, report the limitation instead of silently typing into a guessed coordinate or unrelated field.

## Verification checklist

- [ ] Termux packages install successfully.
- [ ] `adb pair` succeeds using the current pairing dialog values.
- [ ] `adb connect` succeeds using the separate current connect port.
- [ ] `adb devices -l` lists the phone with state `device`.
- [ ] UIAutomator dump and pull work on a permitted test screen.
- [ ] Diagnostic output is reviewed for private text and redacted before sharing.
- [ ] SAHAB text insertion is tested through the native Accessibility service, with read-back verification.
- [ ] Text insertion and message submission are tested as separate actions.

This document records the setup and architecture boundary. It does not claim that a new build or device-side injection test was performed.
