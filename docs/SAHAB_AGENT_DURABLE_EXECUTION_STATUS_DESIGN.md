# Durable Agent Execution Status — Design

Date: 2026-12-31
Repository: `aceransak-cell/SAHAB`
Target branch: `main`

## Intent

Preserve recent agent execution outcomes across Android process death while ensuring
that a device action interrupted after dispatch is never automatically repeated and
is never presented as a confirmed failure or success.

## Current behavior

- `SahabAgentExecutionStatusStore` retains up to 12 status-only entries in memory.
- `SahabAgentTaskQueueStore` already persists queued task records with AES-GCM using
  the Android Keystore key, and can convert persisted RUNNING records to FAILED or
  EXPIRED after restart.
- Directly executed tasks and device sequences have no durable RUNNING marker or
  durable receipt. Their outcomes disappear when the process dies.
- Device queueing is already rejected for tasks requiring fresh live context.

## Goals

- Persist at most 12 status entries in an app-private file encrypted with the
  existing Android Keystore AES-GCM key.
- Persist a RUNNING marker before invoking an executable agent or dispatching a
  device sequence step.
- On process initialization, convert abandoned RUNNING entries with a persisted
  side-effect-risk marker to `OUTCOME_UNKNOWN`; convert other abandoned work to
  `INTERRUPTED`. A device sequence starts with risk=false while awaiting its
  per-step approval/fresh-context gates, then durably flips risk=true immediately
  before the first step can enter its execution boundary. An exception before
  that boundary is INTERRUPTED; an exception after it is OUTCOME_UNKNOWN.
- Never automatically retry any recovered execution.
- Keep the persisted status payload limited to opaque ID, kind, state, allowlisted
  error code, timestamps, side-effect-risk bit, and at most five bounded step labels.
- Fail closed before agent invocation if the status marker cannot be durably written.
- Recover existing encrypted queue RUNNING records on dashboard startup and surface
  their terminal recovery status.

## Non-goals

- No WorkManager, foreground service, scheduler, or automatic background execution.
- No persistence of task objectives, targets, screen text, message text, result
  summaries, evidence, URLs, exception messages, or model output.
- No attempt to infer whether a device action succeeded after process death.
- No retry or replay of an interrupted action.
- No migration of the existing encrypted queue format.

## Approaches considered

1. **Extend queue records with generic result fields.** Rejected because direct
   non-queued tasks and sequences are not represented by queue records, and it
   would couple generic result history to queued task payloads.
2. **Add a separate encrypted metadata-only status journal.** Chosen because it
   covers queued and direct execution uniformly, retains no user payloads, and
   reuses the existing Android Keystore AES-GCM key without a new dependency.
3. **Use an external database or background-work framework.** Rejected because
   this is a small bounded history, no scheduler is wanted, and introducing a
   database or worker framework adds lifecycle and migration surface without
   improving the no-retry safety boundary.

## Design

- Keep the existing process-wide status store API and add explicit initialization
  with application context.
- Add a small persistence component with a versioned binary format, AES-GCM
  authenticated encryption, bounded file size, strict decoding, and atomic temp
  file replacement.
- Store only allowlisted metadata; reject unsafe state/kind/error/step values.
- A failed/corrupt existing status file marks persistence unavailable. Do not
  silently erase it or authorize execution without a durable RUNNING marker.
- Add `recordStarted` before agent invocation. If it fails, return REJECTED with
  `EXECUTION_STATUS_PERSIST_FAILED` and do not call the agent.
- Preserve the execution ID from a sequence's RUNNING marker through its final
  receipt.
- Recover abandoned RUNNING entries once per process initialization:
  - device task or device sequence → `OUTCOME_UNKNOWN`;
  - other task → `INTERRUPTED`.
- Keep queue recovery terminal and non-retrying; publish recovered queue outcomes
  into the same status history.
- Initialize the store from the dashboard and coordinator with application context.
  Dashboard observers continue to receive snapshots and late updates.
- Trigger queue recovery from the dashboard's worker thread, never the UI thread.

## Security and failure rules

- The durable marker must be committed before the agent can be invoked.
- A sequence's parent marker remains INTERRUPTED if process death occurs while
  waiting for its first approval/fresh-context gate; once the first step crosses
  the side-effect-risk marker, recovery becomes OUTCOME_UNKNOWN. Each device step
  also has its own durable RUNNING marker.
- A marker write failure blocks execution rather than permitting an untracked side effect.
- A final receipt write failure leaves the prior RUNNING marker on disk; next startup
  conservatively reports OUTCOME_UNKNOWN/INTERRUPTED.
- Authentication or format failure does not return partial records and does not
  overwrite the unreadable file automatically.
- Device actions that may have crossed dispatch are never retried.

## Acceptance criteria

- Status entries survive Activity recreation and process restart.
- The file contents do not expose status strings or IDs in plaintext.
- Tampering/authentication failure is rejected without partial recovery.
- Abandoned device work becomes OUTCOME_UNKNOWN, not SUCCEEDED/FAILED.
- Abandoned non-device work becomes INTERRUPTED.
- A failed RUNNING-marker write prevents agent invocation.
- Existing queue recovery remains bounded and does not retry.
- No build, tests, lint, APK, Actions, or device validation is run without explicit
  user authorization.
