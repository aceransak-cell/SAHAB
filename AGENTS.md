# SAHAB Repository Working Instructions

## Branch-based phase workflow — mandatory

- `main` is the protected integration branch. Do not implement routine phase or batch work directly on `main`.
- Before each phase or independently reviewable batch, fetch and inspect the current `main` head and create a dedicated working branch from that exact current head.
- Use descriptive branch names such as `phase-01/batch-15-screen-understanding` or `fix/accessibility-window-clipping`. Keep unrelated work out of the same branch.
- Keep one active branch per coherent phase/batch. Separate genuinely independent work into separate branches only when their file ownership and dependencies do not conflict.
- Commit focused, reviewable changes to the working branch. Do not force-push or rewrite shared branch history.
- Open a pull request from the working branch into `main` after implementation and source-level review. The pull request must describe scope, files changed, external source files actually read, migration decisions, verification performed, and known limitations.
- Merge only after the branch meets its acceptance criteria: inspect the complete diff, resolve all identified defects and conflicts, and confirm every required and authorized verification check passed. The project owner has authorized merging successful phase branches; do not request redundant approval for an ordinary merge that satisfies this gate.
- Do not merge when required checks failed, relevant tests could not be run, the diff is incomplete, conflicts remain, or material risks are unresolved. Keep the branch/PR open and report the blocker instead.
- Tests, builds, lint, APK creation, GitHub Actions execution, installation, and device checks still require explicit user authorization. A branch or pull request is not permission to run them. If a relevant test is not authorized or the environment cannot run it, do not claim success or merge a branch whose acceptance depends on that test.
- Never enable automatic builds, workflows, deployments, or release automation. Do not trigger GitHub Actions.
- After a successful merge, verify the resulting `main` head and changed files, then close/delete the completed working branch when safe. Start the next phase from the updated `main` head.
- If branch creation, pull-request creation, required checks, or merging is blocked by repository permissions or branch protection, stop and report the exact blocker. Do not silently fall back to direct edits on `main`.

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
