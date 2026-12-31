# SAHAB Universal Agent Core — Phase 01, Batch 04

## Repository and baseline

- Repository: https://github.com/aceransak-cell/SAHAB
- Branch: `main`
- Baseline: `80d4ccc892ac93f31a14dfa80b81c01737961d01`
- Focus: typed multi-agent evidence handoff, explicit workflow stages, and encrypted durable task records.

## Delivered

### 1. Research → content collaboration

- Added bounded `upstreamEvidence` to `SahabAgentTask`.
- Added `ResearchEvidenceLedger.fromAgentEvidence`, which rebuilds source records from upstream results, rejects non-HTTPS/missing URLs, deduplicates sources and regenerates source IDs from canonical URLs.
- Updated `SahabContentDraftAgent` to consume typed evidence from the research agent directly. It no longer needs to fetch the same RSS feed again when upstream evidence is supplied.
- The script writer continues to quote only source titles/excerpts and preserves the exact source URL on every generated scene. It does not claim independent fact verification.

### 2. Research → local knowledge collaboration

- Updated `SahabKnowledgeAgent` to accept upstream research evidence and store bounded source descriptions and HTTPS URLs in a selected encrypted notebook.
- Evidence ingestion is a write operation and now requires an explicit approval gate in deterministic routing.
- Ordinary local notebook retrieval remains read-only and does not request write approval.
- The dashboard exposes a separate consent dialog before saving evidence. It does not transmit notebook contents to a network provider.

### 3. Multi-agent workflow engine

- Added `SahabAgentWorkflowEngine` with a staged research-to-content workflow:
  1. Execute the research specialist.
  2. Validate returned source evidence.
  3. Prepare the content specialist using that typed evidence.
  4. Pause for explicit user approval.
  5. Execute the content draft stage only after approval.
- Added a second handoff preparation method for saving research evidence into a selected local knowledge notebook, also approval-gated.
- The dashboard now exposes the research → content workflow and optional research → knowledge save path.

### 4. Encrypted durable task queue

- Added `SahabAgentTaskQueueStore`.
- Task objective, target, lifecycle state, identifiers, expiry and attempt count are encrypted and authenticated with the existing Android Keystore AES-GCM key.
- Each task is written to an app-private file using a temporary file and same-directory rename.
- Queue constraints:
  - maximum 48 active records;
  - retain up to 16 recent terminal records;
  - maximum 2,000 characters for objective and target;
  - 24-hour expiry after explicit queueing;
  - maximum 5 execution attempts;
  - opaque UUID filenames; task content is not stored in plaintext metadata.
- Added queue APIs to the coordinator: enqueue, list, execute a selected task, execute the next eligible non-approval task, and recover records left in RUNNING state.
- Approval-required tasks are excluded from unattended claims. The dashboard lists queued tasks and asks for explicit approval before running content-generation or knowledge-ingestion writes.
- The dashboard separates planning, immediate execution and queueing so a user can choose the desired action before execution.

## Security and lifecycle boundaries

- The durable queue does not persist upstream evidence payloads. The research → content/knowledge workflow currently runs in-process and is not resumable after process death.
- Queue persistence is durable, but automatic background scheduling is not implemented. Tasks run only when the user explicitly selects them in the dashboard or a caller explicitly claims them.
- AndroidX WorkManager is not integrated in this batch. If added later, its input should contain opaque task IDs only; private prompts and evidence must remain in the encrypted store.
- Interrupted RUNNING records are marked FAILED or EXPIRED on explicit recovery; automatic retries/backoff and retryable state are not implemented. The attempt counter prevents unbounded execution.
- A queue task stores only the original task kind/objective/target. Upstream evidence is deliberately excluded from durable payloads pending a separately versioned encrypted workflow-state format.
- No agent-generated text grants Accessibility or other Android action authority.
- Device, vision and document agents are still not registered as executable specialists. Existing Android subsystems remain separate until their concrete APIs are safely adapted.
- Content creation is still a draft workflow; no external publishing is performed.

## Dashboard behavior

- Plan a request and inspect the chosen specialist.
- Execute the plan; approval is requested when required.
- Save a task into the encrypted queue for up to 24 hours.
- Review queued task descriptions and explicitly execute a selected item.
- Run a research → content draft flow, then separately approve draft generation.
- Optionally save validated research evidence into a selected knowledge notebook after a separate approval dialog.

## Verification

- Added test source for typed upstream evidence validation and source-grounded draft generation.
- Added routing test source for approval-gated knowledge ingestion and normal read-only retrieval.
- Added task lifecycle test source for queue claim and approval transitions.
- Re-fetched changed source files from `main` and inspected structural balance and relevant call sites.
- Gradle build, unit tests, lint, APK generation, GitHub Actions and device tests were not run.
- No compile, runtime, encryption-on-device or process-recovery success is claimed.
