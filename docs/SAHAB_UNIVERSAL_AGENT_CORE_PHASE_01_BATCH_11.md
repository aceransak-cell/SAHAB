# SAHAB Universal Agent Core — Phase 01 Batch 11

Date: 2026-12-31

## Goal

Prevent completed agent/device outcomes from becoming invisible when
`AgentDashboardActivity` is destroyed while a worker is waiting for execution
or post-dispatch verification.

## Changes

- Added `SahabAgentExecutionStatusStore`, a process-scoped, thread-safe,
  bounded handoff retaining at most 12 recent execution entries.
- The store retains lifecycle metadata only: opaque task/sequence identity,
  task kind, state, allowlisted error-code text, timestamps, and bounded
  per-step state labels. It does not retain objectives, screen contents,
  message text, result summaries, evidence, URLs, or other user payloads.
- Error metadata is restricted to uppercase ASCII status-code characters and
  a 96-character maximum. Sequence labels are capped at five steps and
  128 characters each.
- The dashboard records single-task, queued-task, and device-sequence outcomes
  before attempting UI delivery.
- UI delivery is routed through a lifecycle guard that rejects updates when
  the Activity is finishing/destroyed or its output view is detached.
- A dedicated status view observes the process-scoped store while the
  dashboard is started. A newly recreated dashboard receives the current
  snapshot immediately; a dashboard already open receives later outcomes.
- The observer is removed on stop and defensively again on destroy.
- A failed sequence handoff records a generic fixed failure code rather than
  persisting an exception message that could contain user data.
- Added unit-test source for metadata-only retention, bounded/newest-first
  history, sequence outcomes, and observer delivery/unsubscription.

## Lifecycle and privacy boundaries

- The status handoff is in-memory and process-scoped. It survives Activity
  recreation and Activity teardown while the app process remains alive.
- It is deliberately not a durable journal and does not survive process death.
  Durable persistence would require a separately reviewed encrypted schema,
  retention policy, and recovery semantics; this batch does not add one.
- It does not change dispatch, approval, fresh-context, timeout, or retry
  policies. In particular, an ambiguous device action is never retried.
- The dashboard does not write result text into a detached Activity or view.
- Already-dispatched device agents retain the existing bounded
  postcondition-verification behavior. Their returned status is recorded
  before the detached UI update is discarded.

## Verification

- Inspected the latest `main` sources and repository `AGENTS.md` before edits.
- Fetched the committed source and test files after updates for source-level
  inspection.
- No Gradle build, unit tests, lint, APK build, GitHub Actions, installation,
  or device validation was run.
- Kotlin compilation and Android lifecycle behavior remain unverified until
  an explicitly authorized verification pass.
