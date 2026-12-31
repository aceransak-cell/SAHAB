# SAHAB Universal Agent Core — Phase 01, Batch 01

## Baseline

- Repository: `aceransak-cell/SAHAB`
- Target branch: `main`
- Baseline commit: `9825863eb9595e536ff16f8f0b7f58b9faff5664`
- Existing agent contracts, deterministic orchestrator and capability catalog were retained and extended through additive runtime components.

## Delivered

- Added a versioned task-envelope contract (`schemaVersion = 1`) with task identity, correlation identity, optional idempotency key, priority, approval intent, creation time, expiry and source.
- Added bounded envelope validation for identifiers, objective and source fields, invalid timestamps, expiry ordering and expired tasks.
- Added a specialist registry that rejects duplicate agent identities, exposes registered identities and returns deterministic capability matches.
- Added a runtime core that validates envelopes, reuses the existing deterministic `SahabAgentOrchestrator` route, resolves the registered specialist and checks the specialist's declared support before preparing work.
- Route-required approval cannot be downgraded by a caller-provided `NOT_REQUIRED` value.
- Added an explicitly side-effect-free description path. It validates specialist identity and non-empty output and does not execute Android actions, publish content or perform network operations.
- Added a deterministic task lifecycle policy covering queueing, planning, approval, execution, user-input pauses, terminal outcomes, cancellation and expiry.
- Added unit-test source for task preparation, expiry, duplicate registration, unsupported specialists, approval enforcement and lifecycle transitions.

## Deliberate boundaries

- This batch does not add a second orchestrator or replace the existing one.
- It does not claim that specialist implementations are fully executable agents; the current `SahabAgent.describe` contract remains descriptive.
- It does not add durable storage, background scheduling, parallel execution, network tools, model calls or Android side effects. These are separate follow-on capabilities built on this core.
- No third-party runtime dependency was added.
- No existing device, speech, OCR, vision, research or content engine was duplicated.

## Verification

- Repository baseline and current `AGENTS.md` were inspected before changes.
- Unit-test source was added but not executed.
- Gradle build, lint, APK creation, GitHub Actions and device tests were not run.
- Compile and runtime success are not claimed.
