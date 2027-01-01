# SAHAB Sequence Planning and Execution Ownership Review

**Review date:** 2027-01-01  
**Reviewed branch/head:** `main` / `f347ba661706750812f68de500d68ac0aa6a9c5c`  
**Scope:** Exact implementations and tests for the generic sequence helpers and current voice task executor.

## Files read

- `app/src/main/java/com/sahab/assistant/SahabDeviceSequencePlanner.kt`
- `app/src/main/java/com/sahab/assistant/SahabDeviceSequenceRunner.kt`
- `app/src/main/java/com/sahab/assistant/SahabAgentSequencePolicy.kt`
- `app/src/test/java/com/sahab/assistant/SahabAgentSequencePolicyTest.kt`
- `app/src/main/java/com/sahab/assistant/VoiceTaskPlanExecutor.kt`
- `app/src/main/java/com/sahab/assistant/VoiceTaskStepRunner.kt`

## Findings

### A. Generic preflight planner

`SahabDeviceSequencePlanner.prepareAll` prepares all steps before returning a plan and discards partial results if cancellation, a rejected step or a planning exception occurs. Its cancellation probe fails closed when the probe throws.

**Concern:** the prepare callback exception is caught and converted to the generic `STEP_PLAN_EXCEPTION` result without a structured diagnostic or preserved cause. This is inconsistent with the architecture rule that component-boundary failures must be classified and observable, not silently hidden. Because the helper's production call sites have not been proven, do not change this behavior in isolation yet; first establish whether it is part of a live execution path and define the caller's error-reporting contract.

### B. Generic sequence runner

`SahabDeviceSequenceRunner.run` owns sequencing only. It delegates approval, fresh-context verification, dispatch and receipt interpretation to callbacks. It correctly stops on declined approval, failed required freshness, unsuccessful receipt, cancellation and dispatch exceptions. An execution exception is labelled as an unknown outcome and prevents later steps from starting.

**Uncontained callback exceptions:** `requiresApproval`, `requiresFreshContext`, `isSuccessful` and `failureReason` are invoked outside a protective result boundary. An exception from these callbacks can escape the runner rather than produce a typed stopped result. Before reuse, the callback contract must be made explicit and exception behavior made consistent. Any exception after dispatch must preserve UNKNOWN outcome semantics; it must never invite an automatic replay.

### C. Current live multi-step executor

`VoiceTaskPlanExecutor` is a distinct action-oriented asynchronous task executor. It validates/normalizes the task graph, starts a generation-scoped lifecycle, records observed foreground packages, creates specialized search/text/action handlers, and advances steps through callbacks. `VoiceTaskStepRunner` guards duplicate actions and persists a privacy-minimized checkpoint before dispatch.

This executor is not a thin wrapper around `SahabDeviceSequenceRunner`. It owns app-specific task semantics and asynchronous action dispatch. Consolidating the two without a complete migration design would risk breaking search, text input, app observation, checkpointing and generation ownership.

### D. Test coverage observed in source

The current sequence test file covers:
- 2–5 explicit device-step validation and rejection of invalid input.
- Approval decline and fresh-context rejection.
- Failed receipt and callback exception cases for approval/freshness.
- Cancellation before the sequence and after a dispatch receipt.
- Unknown outcome after an execute exception.
- Successful ordered execution.
- Planner cancellation, rejected plan, planning exception and cancellation-probe exception.

No test execution is claimed; this is source inspection only.

## Call-site scan result and limitation

- The GitHub code-search connector returned no indexed matches for `SahabDeviceSequencePlanner`, `SahabDeviceSequenceRunner`, `SahabDeviceSequencePlan` or `prepareAll(`.
- These empty search results are not proof that no production call sites exist. The connector may not have indexed the current source, and the previous attempt to fetch all 236 source files exceeded the tool-call budget before completing.
- Therefore, the only defensible state is **CALL-SITE INVENTORY INCOMPLETE**. Do not mark the helpers unused, delete them, or migrate their tests on the basis of empty search results.

## Decision

1. Keep both generic helpers and their tests unchanged.
2. Keep `VoiceTaskPlanExecutor` as the currently observed live task owner.
3. Before any consolidation, complete a source-level reference scan over the exact 236 Kotlin production files, relevant Java/XML entry points and tests.
4. If the generic runner has production consumers, identify each callback implementation and define exception-to-result semantics before refactoring.
5. If no production consumers are found, document the proof and evaluate removal only after checking test intent, historical context and all indirect references.
6. No build or test was run as part of this review.

**Review state:** ANALYZED for the six listed files; NOT VERIFIED at runtime; call-site inventory remains incomplete.
