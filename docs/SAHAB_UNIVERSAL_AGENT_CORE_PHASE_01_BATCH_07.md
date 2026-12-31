# SAHAB Universal Agent Core — Phase 01, Batch 07

## Repository baseline and target

- Repository: https://github.com/aceransak-cell/SAHAB
- Branch: `main`
- Baseline: `471542e28764ece8dc5e7e4cceda8848dee5c560`
- Scope: first executable, approval-gated Device Agent using SAHAB's existing Accessibility action and verification systems.
- No new Gradle dependencies or external runtime services were added.

## Ready-made project references reviewed

1. Appium UiAutomator2 driver overview:
   https://github.com/appium/appium-uiautomator2-driver/blob/master/docs/overview.md
   The project documents a layered Android automation architecture built around UiAutomator2, session management, explicit device-side commands, and separate execution/transport layers. SAHAB already has an on-device Accessibility service and typed action contracts, so Appium was used as an architecture reference only, not embedded as an in-app dependency.
2. Appium UiAutomator2 server:
   https://github.com/appium/appium-uiautomator2-server
   Its server/client split and command execution model were reviewed. SAHAB keeps its existing native Android service boundary instead of adding a second device server.
3. openatx/uiautomator2:
   https://github.com/openatx/uiautomator2
   Its examples reinforce explicit selectors, bounded waits, current-package checks, and separating action dispatch from result observation. SAHAB uses its own stricter typed postcondition verifier and does not add the Python client or companion APK.

## Delivered

### 1. Executable Device Agent

Added `SahabDeviceAgent`, registered in `SahabAgentRuntimeFactory`.

The agent currently accepts one explicit, high-confidence rule-based command from this bounded allowlist:

- Tap a uniquely named visible target.
- Long-press a uniquely named visible target.
- Drag between two named visible targets.
- Scroll the current screen.
- Navigate to Home, Back, or Recents.

It rejects low-confidence and LLM-originated parser results. It also rejects ordinal and implicit-reference taps because the dashboard approval text cannot identify their exact target, and rejects target labels associated with sending, deletion, payment/purchase, transfer, calls, permissions, credentials, logout, uninstall, reset, and similar sensitive actions.

Text entry, message sending, app launching, media actions, clipboard operations, and multi-step plans are deliberately not included in this first Device Agent slice.

### 2. Existing SAHAB execution stack reused

No parallel click/gesture engine was created. The agent dispatches through the existing verified entry points in `SahabAccessibilityService`:

- `clickScreenElementVerifiedResult`
- `longPressScreenElementVerifiedResult`
- `dragScreenElementsVerifiedResult`
- `scrollCurrentScreenVerifiedResult`
- `navigateVerifiedResult`

Those entry points use the existing target resolver, interaction controller, action verifier, and action-specific postcondition evidence contracts.

The agent captures its preflight snapshot and dispatches through the Android main thread, with bounded waits. Immediately before dispatch it rechecks the exact package, window ID, interaction generation, and screen signature. It waits for the typed callback with a bounded 12-second deadline. It does not retry if the callback is missing or the result is ambiguous. The result reports the evidence category and reason code, not screen text or private field contents.

### 3. Approval and freshness gates

- `DEVICE_TASK` already requires both user approval and fresh context at the deterministic router/runtime layer; the dashboard now supplies the fresh-context flag only when Accessibility is enabled and a current package/generation is available.
- The agent independently captures a fresh semantic screen snapshot before dispatch.
- An optional target is treated strictly as an exact Android package name.
- It checks package identity, active window ID, and interaction generation before dispatch.
- It blocks while the service reports a modal state that prevents automation.
- The runtime re-derives approval/freshness requirements from the task route; callers cannot downgrade them by editing a prepared task.
- No durable queue or automatic background execution is introduced for device actions.

### 4. Tests added

`SahabDeviceAgentTest` covers:

- Allowlisted rule-based command types.
- Rejection of text entry, message sending, deletion, app launching, and diagnostics mutation.
- Rejection of low-confidence and LLM-originated command results.
- Rejection of ordinal/reference and sensitive target labels.
- Exact package matching.
- Stable generation/package/window lease checks.

Existing `SahabAgentRuntimeCoreTest` and `SahabAgentOrchestratorTest` already cover the device task's mandatory approval and fresh-context gates.

## Known limitations and next work

- This is a deliberately bounded first Device Agent, not yet a universal phone operator.
- Open-app actions and navigation into named installed apps still need a separately verified adapter over the existing `AppCatalog` / `VoiceTaskActionExecutor` flow.
- Typing, editing, clipboard, and message sending require dedicated action-specific approval previews and postcondition handling; they are not routed through generic taps.
- Multi-step device plans are not yet delegated to this agent. Each current agent execution performs at most one action.
- Target-label risk filtering is a conservative keyword guard, not a semantic safety classifier; the exact action is also shown in the approval description and the target is re-resolved by the existing Accessibility engine.
- Android/OEM accessibility behavior can still cause ambiguous postconditions; ambiguous results are not retried.

## Verification status

- Repository `AGENTS.md` and current main-branch implementation were reviewed before changes.
- Existing Android Accessibility, action verification, target freshness, and UiAutomator2/Appium reference implementations were reviewed.
- Test source was added but not executed.
- No Gradle build, unit tests, lint, APK build, GitHub Actions run, or device test was started.
- Compile-time and runtime behavior remain unverified.
