# SAHAB Repository Working Instructions

## Main-only project workflow — mandatory

- All SAHAB repository edits for this project are made directly on the current `main` branch. Do not create feature, fix, phase, or batch branches; do not create pull requests or merge branches.
- Before every change, fetch and inspect the latest `main` head, confirm the target files and current content, and ensure the update is based on that exact head.
- Keep each change focused and reviewable. Prefer one file per commit; do not combine unrelated changes.
- Never force-push, reset, rewrite, or otherwise discard existing `main` history.
- Do not trigger GitHub Actions, builds, tests, lint, APK creation, installation, deployment, or device checks unless the project owner explicitly authorizes that specific validation.
- Do not enable automatic builds, workflows, deployments, or release automation.
- After each write, verify the resulting commit, current `main` head, and exact changed file. Never claim a change or validation succeeded without reading the resulting evidence.
- If the remote head changes during an operation, or a write conflicts with another update, stop and re-fetch/reconcile before retrying. Never overwrite an unseen concurrent change.

## Mandatory skill-instructions prerequisite

- Before starting any task that relates to an installed, available, or repository-provided agent skill, identify every relevant skill and read its complete `skill.md` instruction file using the available `skills__read` capability.
- Read all relevant skill instructions before using the skill's tools, conducting its specialized workflow, or making task changes. Do not rely on a skill name, summary, prior familiarity, or remembered instructions as a substitute for reading the current file.
- If a skill references supporting files or additional mandatory guidance, read those materials before proceeding.
- When multiple skills apply, read each relevant skill's instructions; do not select only one for convenience.
- Treat skill instructions as task prerequisites and follow them alongside this repository's rules. If no relevant skill exists or is available, proceed using the applicable repository and tool instructions without inventing a skill.

## Verification and reporting

- Do not claim a build, test, lint, APK installation, or device test succeeded unless it was actually run and its result inspected.
- State clearly which checks were run, which were not run, and any remaining risks.
- Make surgical changes; inspect the current implementation before editing and avoid unrelated modifications.

## SAHAB platform constraints

- Do not add external speech engines or speech SDKs. Use Android's built-in speech recognition APIs and system services.
- Network-assisted recognition through the Android system provider is permitted when needed.
- Do not store recordings, transcripts, message text, or screen text in diagnostics.
- Keep external-app control focused on Android applications; do not open browser tabs unless explicitly requested.
