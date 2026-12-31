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
- Used as an architecture reference for typed agent contracts, explicit tool/agent boundaries, structured execution, fault handling, persistence and observability.
- SAHAB currently uses Kotlin 2.0.21. The current Koog repository README documents Kotlin 2.3.10 or higher for JVM usage and current dependency examples use Koog 1.5.0. This batch therefore does not add Koog as a runtime dependency or force a Kotlin/AGP toolchain migration.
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
- Extended `SahabRssResearchAgent` to use the user's selected existing Gemini or DeepSeek web-search provider automatically when an Android Context is supplied and no RSS target is given. Returned URLs are revalidated as HTTPS and evidence is bounded. Supplying an RSS/Atom URL in `SahabAgentTask.target` continues to use the existing bounded RSS reader and evidence ledger.
- Added `SahabContentDraftAgent`, composing the existing RSS reader, evidence ledger and source-grounded script writer into an executable source-linked Arabic draft workflow. It currently requires an RSS/Atom URL in `task.target`; it does not render or publish a video.
- Added `SahabKnowledgeAgent` for bounded, local-only keyword retrieval from the encrypted notebook store. Notebook excerpts remain local and are returned as bounded evidence.
- Added `SahabAgentRuntimeFactory`: research and content-draft adapters are registered by default; local knowledge retrieval is registered when an Android Context is supplied.
- Updated the capability catalog to reflect the new executable adapters.
- Added/extended unit-test source for execution success, approval enforcement, fresh-context enforcement, forged prepared-task resistance, expiry after preparation, timeout cancellation, descriptive-only rejection, factory registration, missing RSS URL behavior and content-draft preconditions.

## Current execution coverage

| Specialist | State |
|---|---|
| Research via web | Uses selected Gemini or DeepSeek provider automatically when runtime is created with Android Context |
| Research via RSS/Atom | Executable adapter; feed URL supplied in task target |
| Content draft | Executable RSS → evidence ledger → source-grounded script workflow; no video render or publish |
| Knowledge | Executable local keyword retrieval when Android Context is supplied |
| Device | Contract only; no action executor connected |
| Vision | Contract only; no execution adapter connected |
| Documents | Contract only; PDF OCR and vault are not yet exposed through an agent adapter |
| Coordinator | Routing and preparation only |

Automatic web research requires the selected provider to be configured. Automatic RSS feed discovery is not included. The content-draft adapter currently consumes RSS/Atom feeds rather than arbitrary web-search results.

## Deliberate boundaries

- No Koog runtime dependency was added because of the Kotlin toolchain mismatch.
- No KMPWorker dependency was added; durable persistence/background execution remains a separate integration decision.
- The execution engine does not create its own thread pool. The caller owns and must shut down the supplied `ExecutorService`.
- The caller must pass `approvalGranted = true` only after a real explicit user approval flow; this batch does not yet add that UI approval flow.
- A timeout interrupts the worker and signals cooperative cancellation. Existing Gemini/DeepSeek clients own their HTTP requests and expose global cancellation rather than a per-request cancellation token; this adapter deliberately does not cancel other concurrent searches. A timed-out provider request may therefore continue until its own connect/read timeout. Timeout bounds the runtime caller's wait, not necessarily immediate socket teardown.
- No automatic device action, publishing, file deletion, purchase, or other privileged side effect is authorized by an agent result.
- The runtime factory does not claim that every catalog agent is executable.

## Verification

- Current `AGENTS.md`, agent contracts, router, catalog, runtime core, existing RSS reader, evidence ledger, Gemini/DeepSeek clients, provider preferences and encrypted notebook store were inspected before changes.
- Unit-test source was added/extended but not executed.
- Gradle build, tests, lint, APK creation, GitHub Actions and device tests were not run.
- Compile and runtime success are not claimed.
