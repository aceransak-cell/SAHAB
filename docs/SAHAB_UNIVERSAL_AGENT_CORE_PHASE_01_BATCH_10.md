# SAHAB Universal Agent Core — Phase 01 Batch 10

## Scope

This batch closes the device-agent lifecycle gap between cancellation and an already-dispatched Android side effect. It does not add new device commands or change the approval policy.

## Dispatch boundary

- `SahabAgentExecutionContext` now uses an atomic phase transition: ACTIVE, CANCELLED_BEFORE_DISPATCH, or DISPATCHED.
- Cancellation and dispatch compete through compare-and-set. If cancellation wins, the action cannot cross the dispatch boundary. If dispatch wins, cancellation no longer interrupts the bounded postcondition collection.
- `SahabDeviceAgent` marks the boundary immediately before the unique installed-app launch request or the allowlisted Accessibility action call.
- The main-thread runnable rechecks the context before running preflight/dispatch work, preventing a queued runnable from acting after pre-dispatch cancellation.
- A dispatch exception after the boundary is classified as outcome-unknown/ambiguous; it is not represented as a proven non-execution.

## Runtime and Activity lifecycle

- If the runtime caller is interrupted or its outer timeout fires before dispatch, it cancels the context and interrupts the agent future as before.
- If interruption/timeout occurs after dispatch, the runtime does not cancel the agent future. It waits up to 15 seconds for the bounded device result and returns the verified receipt when it arrives.
- If no receipt arrives within that settlement window, the runtime reports a specific `DEVICE_ACTION_OUTCOME_UNKNOWN_*` error. It does not retry the action.
- The device agent continues its bounded Accessibility callback wait after dispatch interruption; app-launch verification likewise continues within its own deadline.
- `AgentDashboardActivity.onDestroy()` keeps `shutdownNow()` to drop queued work and interrupt pre-dispatch work. Device-agent waits after dispatch now absorb interruption and continue only for their bounded verification window, allowing the active task to return a receipt without allowing queued tasks to run.

## Tests added

- Cancellation wins before dispatch and prevents the dispatch transition.
- Dispatch wins atomically; later cancellation does not invalidate the postcondition phase.
- A runtime timeout after dispatch waits for and returns the final agent receipt.
- Caller interruption after dispatch still returns the final receipt and preserves the caller thread's interrupt status.

These are source-level unit tests only; they have not been executed.

## Limitations and safety notes

- The atomic phase boundary means SAHAB can reliably distinguish cancellation before its dispatch call from cancellation after entering that call. It cannot prove that Android performed the external action merely because the call was entered.
- A missing callback or postcondition remains outcome-unknown. The user must inspect the current screen before issuing another command.
- Executor shutdown interrupts running work and drops queued tasks. The atomic dispatch phase and interruption-tolerant bounded waits preserve only an already-started device action's opportunity to return its result.
- No action is rolled back, replayed, or automatically retried.
- The 15-second runtime settlement window is bounded and intentionally separate from the device agent's own action/foreground verification deadlines.

## Validation status

- Repository sources and call paths were inspected before changes.
- Unit-test source was added but not run.
- No Gradle build, tests, lint, APK, GitHub Actions, installation, or device validation was run.
- Kotlin compilation and runtime behavior remain unverified.
