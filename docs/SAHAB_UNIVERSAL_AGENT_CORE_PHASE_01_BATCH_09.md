# SAHAB Universal Agent Core — Phase 01 Batch 09

## Scope

This batch adds a bounded sequential-execution API for explicit device actions. It composes the existing single-task planner/runtime instead of introducing a second Accessibility dispatcher.

## Sequence contract

- Accepts 2–5 separately supplied step requests, each nonblank and at most 2,000 characters.
- Every step must independently classify as a deterministic DEVICE_TASK; research, content, vision, and unknown requests are rejected.
- All steps are planned and described before the first side effect. If any plan is rejected, no step is executed.
- Each step receives its own approval callback and fresh-context callback immediately before execution.
- Each step is executed through the existing runtime, which revalidates the envelope and agent contract.
- The next step is dispatched only after the previous receipt reaches SUCCEEDED.
- Approval decline, stale context, timeout, ambiguity, failure, cancellation, or any other non-success state stops the sequence. No automatic retry or continuation occurs.

## Safety and limitations

- The sequence API does not parse conjunctions or infer steps from an LLM response. Callers must provide an explicit ordered list.
- The dashboard now accepts 2–5 newline-separated device requests and invokes this coordinator API. It displays a separate approval dialog for each step and checks Accessibility availability, foreground package presence, and interaction generation on the UI thread before each step.
- Each step's approval callback presents that exact step's description and explicit request. Approval waits are bounded to 45 seconds; a timed-out dialog is dismissed and its late positive action cannot approve the step. Fresh-context waits are bounded to 10 seconds. The dashboard re-reads Accessibility availability, foreground package, and interaction generation on the UI thread immediately before each step; the device agent still performs its own semantic preflight and dispatch-boundary checks.
- The dashboard cancels pending approval/freshness waits when its Activity stops or is destroyed. This prevents subsequent steps from starting; it cannot roll back an Accessibility action already dispatched to Android.
- Existing device-agent policy remains authoritative for supported gestures, app launches, sensitive targets, and postcondition evidence.
- The sequence API does not convert an agent result or model output into Android authorization.
- The step-by-step approval/freshness/dispatch loop is isolated in `SahabDeviceSequenceRunner`; the coordinator still constructs and validates every plan before calling the runner, so a planning rejection cannot dispatch a partial sequence.
- Deterministic unit-test source covers approval decline, freshness rejection, callback exceptions, a non-success execution receipt, and full ordered completion. These tests are added but have not been executed.

## Validation status

- Added source-level unit tests for step count, length, blank text, deterministic device-only routing, and trimming. Dashboard integration uses bounded waits for approval and UI-thread freshness checks.
- Tests and Gradle build were not run. No lint, APK, GitHub Actions, or device validation was run. Cancellation/timeout behavior was source-reviewed but has no executed instrumentation test.
- Kotlin compilation and runtime behavior remain unverified.
