# SAHAB Universal Agent Core — Phase 01 Batch 08

## Scope

This batch extends the existing DEVICE specialist with an explicit installed-app launch path. It reuses the repository's existing `AppCatalog` and launch implementation; it adds no app-discovery dependency and does not use a browser as a fallback.

## Request boundary

The agent recognizes only explicit, bounded phrases of the form:

- Arabic: `افتح تطبيق <name>`, `شغل التطبيق <name>`, and the corresponding program variants.
- English: `open app <name>` or `launch application <name>`.

The request is still routed as a DEVICE task and therefore inherits the runtime's explicit approval and fresh-context gates. This is intentionally narrower than treating every phrase beginning with "open" as an app launch.

## Execution and verification

1. Resolve the requested name through `AppCatalog.findMatches`.
2. Continue only when exactly one installed app is matched.
3. Reject ambiguous matches and ask the user to select an app.
4. Refuse when a modal/system state blocks automation.
5. Launch using the existing `AppCatalog.launch` path, including its supported profile handling.
6. Poll the foreground package for up to five seconds, bounded by the agent execution deadline.
7. Report success only when the resolved package is observed in the foreground.
8. If foreground evidence is missing, report an unverified outcome and do not retry.
9. Never open a browser as a substitute for an uninstalled app.

## Safety boundary

This adapter does not accept LLM-produced commands, does not turn app labels into generic screen taps, and does not perform text entry, message sending, or multi-step actions. Launch requests do not compare the destination app against the currently foreground package; the foreground package is used only as postcondition evidence after launch.

## Validation status

- Added routing coverage for explicit Arabic and English app-launch phrases.
- Source and documentation changes were committed directly to `main`.
- Gradle build, unit tests, lint, APK generation, GitHub Actions, and device validation were not run.
- Kotlin compilation and runtime behavior therefore remain unverified.
