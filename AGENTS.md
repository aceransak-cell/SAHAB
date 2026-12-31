# SAHAB Repository Working Instructions

## Main branch only — mandatory

- All implementation, fixes, refactoring, documentation, and integration work must be performed directly on the `main` branch.
- Do not create, switch to, push, or work on feature, fix, temporary, or other working branches.
- Do not create pull requests for routine project work.
- Before editing, inspect the current files on `main` and preserve unrelated changes.
- Commit requested changes directly to `main` with a clear, focused commit message.
- Never force-push or rewrite `main` history.
- If an existing pull request or non-main branch contains needed work, do not continue development there. Integrate the required changes into `main` directly and verify the resulting files.
- If GitHub permissions or branch protection prevent direct updates to `main`, stop and explain the blocker. Do not silently fall back to a branch or pull request.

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
