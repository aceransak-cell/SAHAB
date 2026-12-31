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
- This API is not yet wired to the dashboard UI. It is a coordinator-level integration point; the dashboard still offers its existing single-task flow.
- Each step's approval callback must present that exact step's description to the user. Each fresh-context callback must capture current Android context at the time it is invoked, not reuse a snapshot from an earlier step.
- Existing device-agent policy remains authoritative for supported gestures, app launches, sensitive targets, and postcondition evidence.
- The sequence API does not convert an agent result or model output into Android authorization.

## Validation status

- Added source-level unit tests for step count, length, blank text, deterministic device-only routing, and trimming.
- Tests and Gradle build were not run. No lint, APK, GitHub Actions, or device validation was run.
- Kotlin compilation and runtime behavior remain unverified.
