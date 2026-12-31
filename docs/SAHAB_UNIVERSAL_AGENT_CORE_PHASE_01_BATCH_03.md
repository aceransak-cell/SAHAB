# SAHAB Universal Agent Core — Phase 01, Batch 03

## Baseline and delivery

- Repository: `aceransak-cell/SAHAB`
- Branch: `main`
- Baseline: `d2bc76df40c38eb757784915d7c144fc686af7a8`
- Focus: connect the executable agent runtime to the real voice entry point and the agent dashboard.

## External project and platform research

### AndroidX WorkManager

- Official documentation: https://developer.android.com/reference/androidx/work/WorkManager
- Official release notes: https://developer.android.com/jetpack/androidx/releases/work
- WorkManager is Android's recommended mechanism for persistent deferrable work, supports observable work status and task chains, and current stable release information lists 2.12.0.
- Not added in this batch. The current task envelope contains user request text and potentially private targets. WorkManager's input Data is not an encrypted application payload vault. Persisting prompts directly in its database would violate SAHAB's privacy boundary. A future durable queue must persist only opaque task IDs in WorkManager and store payloads in an encrypted, bounded app-owned store, with explicit expiry and deletion semantics.

### KMPWorker

- Repository: https://github.com/neuralheads/kmpworker
- Evaluated as an implementation/reference candidate for retry policies, task chains, DAG execution, Flow state observation and offline replay.
- Not added as a dependency in this batch. SAHAB remains a single-platform Android app; native AndroidX WorkManager is the baseline candidate once encrypted task-payload storage is implemented.

## Delivered

- Added `SahabAgentCoordinator` as an application-facing facade over natural-language classification, deterministic routing, runtime preparation, specialist description and bounded execution.
- The coordinator creates versioned task envelopes with unique task/correlation identifiers, a bounded lifetime and an idempotency token. Request text remains in memory; no transcript or prompt is written to diagnostics or persistent storage.
- Added an in-flight duplicate-execution guard for the same prepared task.
- Integrated the coordinator into `AgentDashboardActivity`. Users can enter a natural-language request, optionally provide an RSS URL or notebook ID, inspect the selected specialist and its plan, and run it. Content production displays an explicit confirmation dialog before execution.
- Connected ordinary spoken web-research requests in `VoiceInputRouter` to the shared research specialist runtime. Arabic and English research phrases are classified and routed to the configured Gemini or DeepSeek provider. Existing dictation and explicit device-action flows are not intercepted.
- Added separate dispatch and agent-worker executors in `SahabVoiceService` so the coordinator can wait for runtime execution without deadlocking a single-thread executor.
- Voice research reports a bounded summary and source links through the existing status surface. A second simultaneous voice research request is rejected with a clear busy message.
- Voice service stop/destroy cancels the dispatch future, interrupts the runtime worker and shuts down both owned executors. The existing voice Cancel Task command also cancels the active agent dispatch; the busy gate remains closed until the interrupted worker exits. The underlying Gemini/DeepSeek providers still own their HTTP request lifecycles; a provider operation may continue until its own timeout because their current cancellation API is global rather than per-request.
- Extended deterministic routing with common English search, content and device-intent phrases.
- Added routing test source for Arabic research, English research and content-production phrases. Incomplete search phrases are rejected for clarification rather than submitted as literal web queries.
- Updated the agent capability catalog to reflect the connected coordinator and voice route.

## Execution coverage after this batch

| Capability | State |
|---|---|
| Voice-triggered web research | Connected to Gemini/DeepSeek through the shared runtime |
| Dashboard web research | Connected; configured provider selected automatically |
| RSS research | Connected specialist adapter; explicit feed URL accepted |
| Source-grounded content draft | Connected in runtime/dashboard; RSS URL and explicit approval required |
| Local knowledge retrieval | Connected in dashboard runtime; notebook ID required |
| Device action agent | Not registered; existing verified VoiceTaskPlanExecutor remains the device-action path |
| Vision agent | Not registered; existing OCR/ONNX vision pipeline remains separate |
| Document agent | Not registered; existing PDF/OCR pipeline remains separate |
| Automatic multi-agent handoff | Not yet implemented; current adapters return structured evidence for the next orchestration layer |

## Important boundaries

- The new coordinator is currently an in-process runtime. It does not promise to survive process death or device restart.
- No raw prompt, transcript, screen text or private notebook content is persisted by this coordinator.
- No WorkManager dependency or clear-text WorkManager input payload was added.
- Agent results cannot authorize Android actions. Device actions remain behind the existing Accessibility/voice executor and its fresh-context/postcondition verification.
- Content production requires a user approval dialog in the dashboard. No publishing or external side effect is authorized by the generated draft.
- The voice path only redirects requests classified as web research. Other voice commands continue through their existing routes.
- A single research request is allowed at a time in the voice service; parallel research scheduling and persistent retry policies are future work.

## Verification

- Re-inspected `AGENTS.md`, the current main activity, voice service, voice router, agent dashboard, runtime core, research clients, task lifecycle and agent catalog before changes.
- Added unit-test source for new deterministic routing cases; tests were not run.
- Gradle build, unit tests, lint, APK generation, GitHub Actions and device tests were not run.
- No compile or runtime success is claimed.
