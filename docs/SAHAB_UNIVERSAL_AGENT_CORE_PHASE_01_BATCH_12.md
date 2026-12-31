# SAHAB Universal Agent Core — Phase 01 Batch 12

Date: 2026-12-31
Branch: `main`

## Goal

Retain execution status across Android process death without persisting result
payloads or replaying a possibly dispatched device action.

## Implementation

### Encrypted status journal

- Added `SahabAgentExecutionStatusPersistence.kt`.
- Uses the existing `KnowledgeNotebookCrypto.getBinaryKey()` Android Keystore
  AES-GCM key; no new key alias or dependency was added.
- Stores a versioned binary journal under app-private
  `filesDir/agent-execution-status/status.bin`.
- Encrypted journal size is capped at 24 KiB; the journal retains at most 12
  entries and at most five bounded step-state labels per entry.
- Authenticated decryption, magic/version checks, strict state/kind/error/step
  validation, duplicate-ID rejection, trailing-data rejection, temporary-file
  write, file-descriptor sync, and atomic rename are applied.
- The journal stores only opaque execution IDs, task/sequence kind, state,
  allowlisted error code, timestamps, side-effect-risk flag, and step states.
  It never stores task objectives, targets, screen/message text, summaries,
  evidence, URLs, exception messages, or model output.
- Existing journal corruption, key loss, or authentication failure makes the
  store unavailable. It is not silently deleted or overwritten. Agent starts
  fail closed until the storage problem is resolved.

### Execution boundary and recovery

- `SahabAgentCoordinator` initializes the store with application context.
- Direct tasks and queued tasks persist a RUNNING marker before invoking the
  runtime. A marker-write failure returns REJECTED /
  `EXECUTION_STATUS_PERSIST_FAILED` and does not invoke the agent.
- Device task markers are tagged as side-effect-risk before runtime invocation.
- A device sequence persists a parent RUNNING marker before entering the runner.
  The parent is initially marked as not yet side-effect-risk while it waits for
  step approval and fresh-context checks. Immediately before a step can invoke
  the device agent, the parent marker is durably upgraded to side-effect-risk.
  Each step also receives its own RUNNING marker.
- If the sequence marker upgrade cannot be persisted, that step is rejected
  without dispatch.
- On process initialization, abandoned RUNNING markers with side-effect-risk
  become `OUTCOME_UNKNOWN`; other abandoned work becomes `INTERRUPTED`.
- Device sequence exceptions before the side-effect boundary are reported as
  `INTERRUPTED`; exceptions after the boundary are reported as
  `OUTCOME_UNKNOWN`, not as a confirmed failure.
- Unexpected runtime exceptions update the in-memory/durable status immediately:
  non-device work becomes INTERRUPTED; device work becomes OUTCOME_UNKNOWN.
  Queued work is terminally failed in the queue, with no retry.
- Existing encrypted queue RUNNING records are recovered on dashboard startup
  from the existing worker thread. Recovery remains terminal and never retries.
  A previously committed final receipt is not overwritten by queue recovery.
- No WorkManager, service, scheduler, or automatic task execution was added.

### Dashboard

- Initializes the status journal before registering its observer.
- Recovers interrupted queue records on its worker thread after view creation.
- Displays explicit Arabic labels for OUTCOME_UNKNOWN and INTERRUPTED.
- Continues to reject detached Activity/view UI updates.
- Removes duplicate result writes from the dashboard; the coordinator is the
  authoritative receipt recorder.

## Files changed

- Modified `AgentDashboardActivity.kt`.
- Modified `SahabAgentCoordinator.kt`.
- Modified `SahabAgentExecutionStatusStore.kt`.
- Added `SahabAgentExecutionStatusPersistence.kt`.
- Added `SahabAgentExecutionStatusPersistenceTest.kt`.
- Extended `SahabAgentExecutionStatusStoreTest.kt`.
- Added design and implementation-plan documents.

## Tests authored

- Encrypted round-trip and absence of plaintext execution IDs.
- GCM tamper rejection without partial recovery.
- 12-entry bound and unsafe metadata rejection.
- Device abandonment maps to OUTCOME_UNKNOWN; non-device abandonment maps to
  INTERRUPTED.
- A sequence awaiting its first approval/fresh-context gate maps to INTERRUPTED;
  once its side-effect-risk marker is committed it maps to OUTCOME_UNKNOWN.
- Recovered OUTCOME_UNKNOWN state survives a subsequent load.
- Stable sequence status identity.
- Queue recovery does not overwrite a previously persisted final receipt.

## Verification and limitations

- Re-read `AGENTS.md` and inspected current `main` before editing.
- Fetched the final changed source and test files and inspected the GitHub
  compare from the Batch 11 HEAD.
- No coordinator-level test directly asserts that a failed marker write prevents
  agent invocation; the coordinator currently depends on Android Context and no
  Android-context-free test seam was present in the inspected unit-test setup.
- No Gradle build, unit tests, lint, APK build, GitHub Actions, installation,
  or device validation was run; explicit user authorization is required.
- Kotlin compilation, Android Keystore behavior on-device, atomic replacement
  behavior on supported devices, and process-death integration remain
  unverified.
- The status journal is process-independent and survives process death, but
  it does not resume work. An interrupted action remains terminal and requires
  a fresh user request if the user wants it attempted again.
