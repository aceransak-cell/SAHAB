# Durable Agent Execution Status Implementation Plan

> **For agentic workers:** Execute this plan task-by-task in the current session. All changes remain directly on the repository `main` branch as required by `AGENTS.md`. Steps use checkbox syntax.

**Goal:** Retain recent agent outcomes across process death without replaying interrupted side effects.

**Architecture:** Add a bounded encrypted metadata journal using the existing Android Keystore AES-GCM key. Record a durable RUNNING marker before agent execution, recover abandoned entries conservatively, and publish recovered queue outcomes through the existing dashboard status view.

**Tech Stack:** Kotlin, Android app-private files, Java AES/GCM, Android Keystore, existing JUnit 4 tests.

**Spec:** `docs/SAHAB_AGENT_DURABLE_EXECUTION_STATUS_DESIGN.md`

## Global Constraints

- Direct edits to `main` only; no branches or pull requests.
- Read `AGENTS.md` before edits.
- Do not add a database, WorkManager, scheduler, external dependency, or new Android service.
- Do not persist task objectives, targets, screen/message text, summaries, evidence, URLs, exception messages, or model output in the status journal.
- Keep the journal bounded to 12 entries and 24 KiB encrypted file size.
- Reuse `KnowledgeNotebookCrypto.getBinaryKey()`; do not create another key alias.
- Device execution must fail closed if its RUNNING marker cannot be durably committed.
- An abandoned device task/sequence becomes OUTCOME_UNKNOWN and is never retried.
- No build, test, lint, APK, Actions, installation, or device validation without explicit user authorization.

## Review Focus

- Process death after a device dispatch but before its final receipt must recover as OUTCOME_UNKNOWN.
- Corrupt or unauthenticated status data must not be partially accepted or silently overwritten.
- Storage failure before dispatch must prevent the agent from being invoked.
- Sequence execution IDs must remain stable from RUNNING marker through final receipt.
- Queue recovery must not replay RUNNING records and must surface its terminal result.

---

### Task 1: Encrypted metadata persistence

**Files:**
- Create: `app/src/main/java/com/sahab/assistant/SahabAgentExecutionStatusPersistence.kt`
- Modify: `app/src/main/java/com/sahab/assistant/SahabAgentExecutionStatusStore.kt`
- Create: `app/src/test/java/com/sahab/assistant/SahabAgentExecutionStatusPersistenceTest.kt`
- Modify: `app/src/test/java/com/sahab/assistant/SahabAgentExecutionStatusStoreTest.kt`

**Interfaces:**
- Persistence constructor: `SahabAgentExecutionStatusPersistence(file: File, keyProvider: () -> SecretKey)`.
- Persistence methods: `load(): List<SahabAgentExecutionStatusStore.Entry>`, `save(entries: List<Entry>): Boolean`.
- Store initialization: `initialize(context: Context): Boolean`.
- Store marker API: `recordStarted(executionId: String, kind: String, startedAtMillis: Long, sideEffectRisk: Boolean): Boolean`.
- Recovery transform: `recoverAbandonedEntries(entries, nowMillis): List<Entry>`.

- [x] Write tests first for encrypted round-trip, plaintext absence, tamper rejection, bounded record count, safe metadata validation, and abandoned device/non-device state mapping.
- [x] Implement versioned bounded binary serialization and AES-GCM persistence using an injectable key provider.
- [x] Integrate persistence into the existing process-wide status store; do not silently reset an unreadable existing file.
- [x] Keep the existing in-memory observer API and publish only committed or current-process receipt snapshots.
- [x] Inspect changed files and diffs; do not run tests/build.

### Task 2: Durable execution boundaries

**Files:**
- Modify: `app/src/main/java/com/sahab/assistant/SahabAgentCoordinator.kt`
- Modify: `app/src/main/java/com/sahab/assistant/SahabAgentExecutionStatusStore.kt`
- Modify: `app/src/test/java/com/sahab/assistant/SahabAgentExecutionStatusStoreTest.kt`
- Modify: `app/src/test/java/com/sahab/assistant/SahabAgentRuntimeCoreTest.kt` only if a coordinator boundary test can be added without Android runtime dependencies.

**Interfaces:**
- `SequenceReceipt` gains `executionId: String`.
- Direct and queued executions persist RUNNING before `runtime.execute`.
- Sequence execution persists one parent RUNNING marker before the first step; final receipt updates that same ID.
- Storage failure returns REJECTED/`EXECUTION_STATUS_PERSIST_FAILED` without invoking the agent.

- [x] Add tests for stable sequence IDs, encrypted RUNNING-marker round-trip, and OUTCOME_UNKNOWN recovery.
- [x] Add durable RUNNING markers and final receipt updates in coordinator paths, including queued task execution.
- [x] Publish recovered queue RUNNING records as terminal interrupted statuses.
- [x] Preserve no-retry behavior and existing approval/fresh-context gates.
- [x] Add an Android-context-free execution-start gate and tests proving a failed/throwing marker callback prevents the execution callback from being invoked. The coordinator uses this gate for direct and queued tasks.
- [x] Inspect changed files and diffs; do not run tests/build.

### Task 3: Dashboard startup recovery and documentation

**Files:**
- Modify: `app/src/main/java/com/sahab/assistant/AgentDashboardActivity.kt`
- Modify: `docs/SAHAB_AGENT_DURABLE_EXECUTION_STATUS_DESIGN.md`
- Create: `docs/SAHAB_UNIVERSAL_AGENT_CORE_PHASE_01_BATCH_12.md`

- [x] Initialize the status store with application context before observing statuses.
- [x] Run queue recovery on the existing worker thread after dashboard creation.
- [x] Surface OUTCOME_UNKNOWN and INTERRUPTED distinctly in the existing status panel.
- [x] Ensure observers are detached on stop/destroy and no detached Activity receives UI writes.
- [x] Document persistence format, recovery semantics, fail-closed behavior, and unverified checks.
- [x] Fetch final files and current main HEAD; inspect the full compare against the pre-batch HEAD.

## Verification status

Test source was added before the production implementation. Test execution is intentionally withheld because the repository instructions require explicit user authorization to run tests/builds. The TDD RED/GREEN execution gates therefore remain unverified; do not mark the test suite or build as passing.


### Follow-up: Phase 01 Batch 13

- Added `SahabAgentExecutionStartGate` to centralize the durable-marker-before-execution rule.
- Routed direct and queued task execution through the gate.
- Added tests for false marker writes, marker callback exceptions, and the successful marker path.
- Test/build execution remains withheld pending explicit user authorization; RED/GREEN is not verified.
