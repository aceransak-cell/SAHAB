# SAHAB model-asset transfer execution owner

Date: 2026-11-28
Status: design decision recorded; Android runtime owner not implemented

## Current verified baseline

- `minSdk = 26`, `compileSdk = 35`, `targetSdk = 35` in `app/build.gradle.kts`.
- The manifest currently declares the microphone foreground-service permissions and microphone service type for voice listening. It does not declare a model-download `dataSync` service or a `JobService`.
- WorkManager is not currently a dependency.
- The existing transfer stack is deliberately separated: SQLite metadata store, private partial/final file store, HTTPS transport, cancellation token and sequential coordinator.
- The transfer record/database intentionally excludes source URLs, query strings, cookies, authorization headers and response bodies.
- `ModelAssetManifest.verifyAndParse` now verifies the exact catalog bytes against an externally supplied trusted SHA-256 and returns a typed `VerifiedCatalog`.
- `ModelAssetSourceResolver` now requires that verified catalog plus an exact host allowlist, and matches `assetId + version + byteLength + SHA-256` against the durable transfer record.
- The preferred coordinator overload accepts the typed resolved source; the HTTPS transport enforces the same allowlist across every redirect hop. The URL is held in memory only for the active call.
- The coordinator still only reaches `READY_TO_INSTALL`; it does not activate the model.

## Platform direction

For an explicit, user-started large model download on API 34+, evaluate Android's User-Initiated Data Transfer (UIDT) JobScheduler API first. The scheduling call must originate while the app is visible or satisfy a documented platform exception. A UIDT job has a user-visible notification and remains subject to system health and scheduling constraints.

For API 26–33, evaluate a foreground `dataSync` service only when the user explicitly starts the transfer from a visible UI. If this fallback is implemented, persist each checkpoint before yielding, stop promptly on timeout/interruption, and never auto-start a new transfer from boot.

Do not add WorkManager merely as a generic long-running downloader. Android documents that long-running WorkManager workers still use JobScheduler/foreground-service machinery, and Android 16 can count them against job quota. A worker is not a quota bypass.

## Credential and source-resolution invariant

A scheduler payload must contain only a random/stable transfer ID and non-secret bounded metadata. It must not contain:

- full source URL, query string or fragment;
- signed URL or expiring download token;
- cookies, bearer tokens, Authorization or proxy credentials;
- model bytes or response content.

The runtime owner must resolve `transferId + assetId + version` through a trusted manifest/source provider when the job actually starts. The resulting HTTPS URL is held in memory only for that execution and passed to the existing coordinator. If the resolver requires a credential, it must obtain it just-in-time from the authenticated source and never persist it in JobScheduler extras, notifications, logs or SQLite transfer metadata.

## Why runtime wiring is still deferred

The typed resolver and coordinator overload now exist, but the repository still has no actual model catalog JSON in `app/src/main/assets` and no configured trusted digest/pinned signing key or catalog acquisition provider. The assets directory currently contains only the navigation memory database. A resolver cannot recreate a source after process death until the app has a stable, trusted catalog provider and a non-self-authenticating trust root.

The source URL must not be added to SQLite or `JobInfo` extras. The eventual job should persist only a transfer ID and resolve the asset again from the trusted catalog at execution time. Do not invent a URL or accept a digest supplied by the same untrusted catalog.

This increment closes the typed validation seam without adding a dead JobService, unused permission, WorkManager dependency or false end-to-end claim.

## Required implementation sequence

1. Supply an actual catalog acquisition provider and a trusted out-of-band digest/signature trust root with rotation policy.
2. Define an application-scoped transfer runtime factory that reconstructs store, file store, transport, verified catalog and coordinator without UI references.
3. Implement UIDT JobService and a visible-Activity-only scheduler for API 34+.
4. Add API 26–33 foreground fallback only if product UX needs it; handle API 35 dataSync timeout correctly.
5. Wire notification pause/cancel to the same cancellation token and durable coordinator transitions.
6. Add scheduler/service instrumentation for process death, system stop, duplicate work, resolver errors, redirect allowlist enforcement, cancellation and stale SQLite revisions.
7. Keep digest verification and model activation separate; activation must have its own explicit policy and evidence.

## Acceptance boundaries

- A scheduled job never contains a URL, cookie or token.
- No transfer begins without an explicit user action and valid source resolution.
- A system stop leaves file bytes reconciled to the latest SQLite checkpoint.
- Pause is recoverable; explicit cancel is terminal and removes the partial file or reports cleanup failure.
- A valid completed transfer is `READY_TO_INSTALL`, never implicitly `INSTALLED`.
- No build, test, lint, GitHub Actions or device validation is claimed unless explicitly run and authorized.

## External comparisons

See `docs/EXTERNAL_MOBILE_AGENT_RESEARCH.md` references 294–308 for download engines, 309–323 for transfer/lifecycle implementations, and 329–343 for local-model catalog/runtime projects. These are comparison references, not adopted dependencies.
