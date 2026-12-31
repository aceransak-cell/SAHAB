# SAHAB Universal Agent Core — Phase 01, Batch 02

## Baseline

- Repository: `aceransak-cell/SAHAB`
- Branch: `main`
- Baseline: `c0f569bee238e379a43a0e12455bdf72ecd6d5fb`
- This batch extends the task envelope, registry, deterministic router and lifecycle foundation from Batch 01.

## External project research

### JetBrains Koog

- Repository: https://github.com/JetBrains/koog
- Documentation: https://docs.koog.ai/
- Used as an architecture reference for typed agent contracts, explicit tool/agent boundaries, structured execution, fault handling and observability.
- The current SAHAB project uses Kotlin 2.0.21. The current Koog repository README documents Kotlin 2.3.10 or higher for JVM usage and current dependency examples use Koog 1.5.0. Therefore this batch does not add Koog as a runtime dependency or force a Kotlin/AGP toolchain migration.
- No Koog source files were copied into SAHAB in this batch.

### Durable background-work candidates

- KMPWorker: https://github.com/neuralheads/kmpworker
- Evaluated as a future reference for WorkManager-backed retries, state flows, task chaining and persistent queue behavior.
- Not added as a dependency in this batch. The next durable workflow batch must compare it with AndroidX WorkManager and SAHAB's existing persistence approach before choosing an implementation.

## Delivered

- Extended `SahabAgent` with an executable contract while preserving source compatibility for descriptive-only agents. The default implementation reports `UNSUPPORTED` instead of pretending that a description is execution.
- Added cooperative `SahabAgentExecutionContext` with task/correlation identity, deadline, cancellation flag, interruption and deadline checks.
- Extended `SahabAgentRuntimeCore` with bounded execution through a caller-owned `ExecutorService`.
- Enforced execution-time task-envelope validation and expiry checks.
- Recomputed the deterministic route immediately before execution and rejected route/agent identity mismatch.
- Reapplied route-required approval and fresh-context requirements at execution time, so a forged or modified prepared-task value cannot downgrade those gates.
- Added bounded execution timeouts (100 ms–120 s), interruption/cancellation signaling, structured execution receipts, duration and normalized error codes.
- Added `SahabRssResearchAgent`, a real executable adapter over existing `RssResearchAgent` and `ResearchEvidenceLedger`. It accepts an HTTPS RSS/Atom feed URL in `SahabAgentTask.target`, fetches bounded feed data, validates source records and returns source-linked evidence.
- Added `SahabAgentRuntimeFactory` with the research adapter currently registered as the first executable specialist.
- Updated the capability catalog to distinguish the executable RSS adapter from other partial specialist capabilities.
- Added unit-test source for execution success, approval enforcement, fresh-context enforcement, forged prepared-task resistance, expiry after preparation, timeout cancellation, route anti-forgery, expiry-after-preparation, descriptive-only rejection, factory registration, missing RSS URL behavior and content-draft preconditions.

## Current execution coverage

| Specialist | State |
|---|---|
| Research via RSS/Atom | First executable adapter implemented |
| Device | Contract only; no action executor connected |
| Vision | Contract only; no execution adapter connected |
| Knowledge | Contract only; no execution adapter connected |
| Documents | Contract only; no execution adapter connected |
| Content production | Existing production components exist, but no end-to-end specialist adapter is connected |
| Coordinator | Routing and preparation only |

The research adapter requires a feed URL in `task.target`. General web search provider integration and automatic feed discovery are not added by this batch.

## Deliberate boundaries

- No Koog runtime dependency was added because of the Kotlin toolchain mismatch.
- No KMPWorker dependency was added; durable persistence/background execution remains a separate integration decision.
- The execution engine does not create its own thread pool. The caller owns and must shut down the supplied `ExecutorService`.
- A timeout interrupts the worker and signals cooperative cancellation. Existing Gemini/DeepSeek clients own their HTTP requests and expose global cancellation rather than a per-request cancellation token; this adapter deliberately does not cancel other concurrent searches. A timed-out provider request may therefore continue until its own connect/read timeout. Timeout bounds the runtime caller's wait, not necessarily immediate socket teardown.
- No automatic device action, publishing, file deletion, purchase, or other privileged side effect is authorized by an agent result.
- The runtime factory registers the research specialist and content-draft adapter by default. The research specialist uses automatic Gemini/DeepSeek web search when Context is available, or RSS when a feed URL is supplied. The factory registers local knowledge retrieval only when supplied an Android Context. It does not claim that every catalog agent is executable.

## Verification

- Current `AGENTS.md`, agent contracts, router, catalog, runtime core, existing RSS reader and evidence ledger were inspected before changes.
- Unit-test source was added/extended but not executed.
- Gradle build, tests, lint, APK creation, GitHub Actions and device tests were not run.
- Compile and runtime success are not claimed.
