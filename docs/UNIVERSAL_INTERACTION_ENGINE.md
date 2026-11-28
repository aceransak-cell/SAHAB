# SAHAB Universal Interaction Engine 2.0

**Status:** Architecture implemented across substantial source slices; caller migration, tests, and device qualification remain incomplete  
**Repository:** `aceransak-cell/SAHAB`  
**Implementation branch:** `main` only  
**Source reconciliation:** `d70b52b8fe2be702fa3990819516321916b986d3`  
**Application baseline in Gradle:** `0.43.11` / versionCode `58`  
**Package:** `com.sahab.assistant`  
**Target qualification device:** OnePlus 13, Android 16

This document is the implementation contract and progress ledger for the Universal Interaction Engine. It supplements the existing engineering guardrails, privacy contract, source audit, roadmap, and manual test matrix. It does not replace them.

## 1. Approved product and architecture decisions

1. Build a unified interaction engine, not a voice-only keyboard and not a collection of per-app typing patches.
2. Use the integrated voice + Accessibility + input-method architecture, with a standalone SAHAB IME as an independent fallback/alternative input route.
3. The IME must not need to remain visibly open for the voice/Accessibility interaction path to operate. Android focus and InputConnection lifecycle constraints still apply.
4. Use capability-based field detection and runtime evidence, not application-name assumptions, to select an input route.
5. Keep typing, editing, search, selection, delete, form fill, send, and submit as distinct typed task actions.
6. Never infer permission to send or submit from permission to type. Irreversible actions require explicit user intent and their own verification.
7. Use a single session/orchestration owner so two input engines cannot mutate the same target concurrently.
8. Verify postconditions. An accepted Android API call is not by itself proof that the requested text appeared.
9. Learn locally first. Keep the local store operational offline; synchronize compatible knowledge changes with Drive in both directions when connected.
10. Do not persist passwords, OTPs, protected-field values, message bodies, transcripts, screenshots, or raw screen text as learning or diagnostics.
11. Preserve the current speech, navigation, OCR, Accessibility, and task-execution paths. Extend existing owners and avoid parallel services or duplicate classes.
12. All changes go directly to `main`. Builds, tests, lint, APK installation, and GitHub Actions remain manual; do not trigger them automatically.

## 2. Target architecture

The ten logical responsibilities are boundaries, not a requirement to create ten new classes or files. Each responsibility must be assigned to an existing owner where possible.

| Responsibility | Contract |
|---|---|
| Intelligence / intent | Convert speech or text into a typed goal; retain original payload separately from normalized matching text; ask when ambiguity is material. |
| Context and perception | Resolve foreground package, active window, focused target, field metadata, Accessibility evidence, and optional OCR evidence with freshness and privacy boundaries. |
| Task planner | Produce ordered, typed, bounded actions with dependencies and explicit confirmation requirements. |
| Field capability engine | Describe what the current target supports: editability, focus, text actions, selection, multiline, input type, sensitivity, and evidence availability. |
| Input orchestrator | Negotiate eligible input routes from current capabilities and policy; select one route for the current operation. |
| Input adapters | Existing Accessibility editing/clipboard paths and a future Android `InputMethodService` adapter. ADB is for authorized diagnostics/tests, not a general production typing path. |
| Session and transaction manager | Serialize mutations, bind them to a target/session identity, prevent stale callbacks and duplicate writes, and release ownership deterministically. |
| Verification and recovery | Classify verified success, verified failure, or ambiguous outcome; recover only after re-reading current state and checking whether the effect already occurred. |
| Learning and knowledge | Store privacy-minimized capability/strategy outcomes with evidence counts, freshness, confidence, schema version, and provenance. |
| Safety and observability | Enforce permissions, sensitivity, confirmation and bounded privacy-safe reason codes; never log user content. |

### 2.1 Input route policy

- **Accessibility `ACTION_SET_TEXT`:** use only when the target is unique, visible, enabled, editable, non-sensitive, and supports the action. Verify the actual focused/target value afterward.
- **SAHAB IME / `InputConnection`:** use only while Android has established a valid input session for the intended focused editor. Respect connection invalidation, selection/composition, editor input type, and lifecycle callbacks.
- **Clipboard:** explicit, policy-gated fallback only. Preserve/restore clipboard where appropriate and never paste into a target whose identity or focus has changed.
- **ADB/Input:** authorized development diagnostics and reproducible test support only. Do not treat shell input as a universal end-user fallback.
- **Protected or unsupported fields:** fail closed and request user intervention; never bypass password, OTP, secure, or app-protected field behavior.

The route selector must use live field capability and session evidence. It must not rely on a fixed global preference such as “always Accessibility first” when that route is unsupported.

### 2.2 Typed action vocabulary

At minimum: `WRITE`, `SEARCH`, `REPLACE`, `APPEND`, `INSERT`, `SELECT`, `DELETE`, `FORMAT`, `SEND`, `SUBMIT`, `STRUCTURED_INPUT`, and `NAVIGATE`.

Each action carries a task/session identifier, target identity, payload reference (not a persisted copy), preconditions, risk/confirmation policy, timeout/retry budget, and verification policy. The send/submit actions must not be implicit side effects of write/search.

### 2.3 Transaction lifecycle

`PREPARE → RESOLVE_TARGET → VALIDATE → ACQUIRE_SESSION → EXECUTE_ONCE → VERIFY → COMMIT_OR_MARK_AMBIGUOUS → RELEASE`

If execution was accepted but verification is inconclusive, do not blindly execute the same mutation again. Re-read the target and determine whether the requested effect already exists. Recovery is bounded and idempotency-aware.

## 3. Initial source inventory on main

The following owners already exist and must be reused rather than duplicated:

| Existing source owner | Observed responsibility | Initial disposition |
|---|---|---|
| `SahabBrain`, `SahabCommand`, `SahabTaskModels`, `SahabTaskPlanner` | Typed interpretation and task/action planning | Trace end-to-end call path; extend existing models/planner. |
| `VoiceInputRouter`, `VoiceTaskPlanExecutor`, `VoiceTaskStepRunner`, `VoiceTaskTextInputHandler` | Speech-to-task routing and task text entry | Trace payload, focus, cancellation, retry, and send separation. |
| `SahabAccessibilityService` | Existing Android Accessibility interaction service | Preserve as the sole Accessibility service; do not add a parallel service. |
| `AccessibilityNodeQueries`, `AccessibilityWindowStateReader`, `ScreenContextMemory` | Node discovery and screen context | Candidate foundation for live field/context evidence. |
| `AccessibilityTextEditingController`, `TextEditingPolicy`, `TextEditHistory` | Text mutation, edit operations, short-lived undo | Reuse and close verification/target-binding gaps. |
| `AccessibilityClipboardController` | Guarded clipboard copy/paste | Reuse; review clipboard lifecycle and focus races. |
| `VoiceTaskActionVerifier` | Shared verified/failure/ambiguous outcomes | Extend to text/edit/search/form actions consistently. |
| `SkillMemory`, `SkillLearningPolicy` | Local aggregate outcomes and confidence/retry policy | Migration candidate; current persistence is SharedPreferences, not SQLite. |
| `SahabDiagnostics`, `SAHAB_PRIVACY_AND_LEARNING.md` | Bounded privacy-filtered diagnostics and privacy rules | Preserve and extend only with non-content reason codes. |

### Confirmed initial gaps / cautions (historical snapshot: 2026-11-24; superseded where noted by the 2026-11-26 reconciliation)

- At the 2026-11-24 initial snapshot, `AndroidManifest.xml` did not yet register an IME. This was superseded: `SahabInputMethodService` is now registered and source-implemented; device qualification remains outstanding.
- The legacy `typeIntoFocusedField` facade still returns a Boolean, but planned-task typing now uses `typeIntoFocusedFieldTransaction`, which re-resolves the same target and verifies the exact postcondition. Other legacy callers still need migration.
- Other edit operations already contain useful protections: password exclusion, length bounds, exact/unique replacement, package/field-bound short-lived undo, and post-edit value comparison.
- Clipboard paste already computes an expected result from the current selection and verifies the resulting field text; it must still be audited for target/session races and clipboard restoration policy.
- `VoiceTaskActionVerifier` already distinguishes verified success, verified failure, and ambiguous outcomes. This is a foundation, not proof that every write/edit path uses it.
- `SkillMemory` still stores aggregate counters in SharedPreferences. Separately, `NavigationKnowledgeStore` now uses SQLite for app/navigation seeds, verified app/screen recipes, and privacy-minimized live field observations. It is not yet a comprehensive field-capability/route-evidence database.
- Drive synchronization remains absent; the registered IME is a later source addition.
- Existing tests include `TextEditingPolicyTest`, `VoiceTaskActionVerifierTest`, task-planner tests, and learning-policy tests. Their current pass/fail status is unknown because tests were not run.

This is an initial repository inventory, not a completed end-to-end audit. Callers, task lifecycle interactions, and all mutation paths remain to be traced in Phase A.

## 4. Delivery phases and status

Status meanings: **Not started**, **In progress**, **Blocked**, **Implemented (source)**, **Verified (tests)**, **Device qualified**. A source implementation is never device-qualified merely because it compiles.

| Phase | Scope | Current status | Exit evidence |
|---|---|---|---|
| A | Audit current input/task owners, callers, field targeting, verification, privacy, tests, and compatibility gaps | **Implemented (audit)** | Call-path/facade map, retry/cancellation review, risk list, test-gap map, and file-by-file implementation sequence recorded below. |
| B | Universal Action Protocol and shared action contracts | **In progress (source)** | Typed contracts and legacy adapters exist; full caller convergence and release evidence remain. |
| C | Field Capability Detection | **In progress (source)** | Unique focused-field policy, sensitivity gates, target snapshots and generation tracking exist; full all-field capability inventory and app-wide discovery remain. |
| D | SAHAB IME | **Implemented (source), unverified on device** | Manifest/service/config and one-shot InputConnection dictation transaction exist; enablement and lifecycle/device matrix remain. |
| E | Input Orchestration and Session Manager | **In progress (source)** | Shared process-local lease and multiple migrated transaction paths exist; audit every mutation caller and route boundary. |
| F | Transaction, Verification, and Recovery | **In progress (source)** | Typed outcomes and no-duplicate handling exist in migrated paths; remaining actions and recovery evidence need coverage. |
| G | SQLite Learning Database and Drive sync | **In progress / incomplete** | NavigationKnowledgeStore now persists verified app/screen recipes and bounded field observations in SQLite; comprehensive capability evidence, review/reset UX, and Drive two-way sync remain absent. |
| H | Compatibility and device qualification | **Not started** | Reproducible app/field matrix and documented OnePlus 13 / Android 16 evidence. |

## 5. Phase A audit checklist

- [x] Trace voice command → intent → plan → task step → target resolution → text mutation → postcondition verification.
- [x] Trace dictation separately from explicit WRITE, SEARCH, REPLACE, APPEND, SELECT, DELETE, SEND, and SUBMIT.
- [x] Identify every path that writes text, including direct Accessibility actions, clipboard, keyboard actions, and task helpers.
- [x] Identify all field discovery algorithms and determine whether they agree on focus, uniqueness, visibility, enabled state, input type, and sensitivity.
- [x] Audit stale AccessibilityNodeInfo references, focus changes, app/window switches, delayed callbacks, and cancellation races.
- [x] Audit every accepted action for actual postcondition evidence and ambiguous outcomes.
- [x] Audit retry safety for partial writes and irreversible send/submit operations.
- [x] Map existing tests to positive, negative, ambiguous, privacy, and race conditions; add no duplicate test suite.
- [x] Confirm Android manifest/service declarations and later register the optional voice-first IME; detailed Android 16/OxygenOS qualification remains Phase H work.
- [x] Audit current skill-memory schema, migration needs, and privacy boundaries.
- [x] Audit current tree for Drive sync; implementation prerequisites and conflict design remain Phase G work.
- [x] Produce a minimal file-by-file implementation sequence and record known limitations.

## 6. Required acceptance and test strategy

The target device qualification is OnePlus 13 on Android 16. Tests must cover at least:

- Five messaging apps, three browsers/search apps, three notes apps, and three form apps.
- Eight field categories: ordinary text, search, message composer, multiline, phone, email, password, and protected/non-editable.
- Arabic and English, mixed direction text, punctuation, emoji, long input, selection/replacement, append/insert, and partial insertion.
- Focus loss/restoration, app switch, screen change, keyboard show/hide, process/service lifecycle, and concurrent request attempts.
- Rejected actions, stale evidence, inaccessible text, partial success, uncertain send/submit state, and recovery without duplicate content.
- Offline local learning, schema migration, interrupted sync, two-device conflict, deletion/tombstone propagation, and Drive unavailable/error cases.

Acceptance rules:

1. Every declared successful write/edit must have fresh evidence appropriate to that action.
2. A write command never sends or submits.
3. No text is entered into a different or ambiguous field.
4. No password/OTP/protected-field contents are learned or logged.
5. Uncertain mutation results are re-observed before any retry.
6. No concurrent engines mutate one target at once.
7. Learning requires repeated, fresh, verified evidence; one success is insufficient.
8. Device-dependent behavior remains unqualified until actually exercised on the target device.
9. Report actual test counts and outcomes; do not use aspirational targets as test results.

## 7. Repository workflow and verification boundary

- Work directly on `main` only, as required by `AGENTS.md` and the user's standing instruction.
- Inspect current files before every edit; preserve unrelated changes and avoid speculative files.
- Do not create feature/fix branches or routine pull requests.
- Do not merge unrelated outstanding pull requests as part of this initiative.
- Do not run Gradle, tests, lint, APK installation, or GitHub Actions automatically. The user controls build/test execution.
- After each focused change, update this progress ledger with the exact files, commit, verification performed, and remaining risks.
- Never describe a planned component as implemented or a source-level check as a successful build/device test.

## 8. Current session log

### 2026-11-24 — architecture approved; Phase A opened

- Confirmed repository: `aceransak-cell/SAHAB`, private repository, default branch `main`; connected GitHub permissions report push/admin access and main is not protected at inspection time.
- Inspected main HEAD: `294e9f3c1af318cf9c92733392ddc0fb4d0417b4`.
- Read `AGENTS.md` and `docs/ENGINEERING_GUARDRAILS.md`; this initiative follows direct-main-only and manual-build/test rules.
- Enumerated the recursive main tree and inspected the manifest, Gradle configuration, current text-editing/clipboard/query owners, shared action verifier, skill memory/policy, implementation progress, and source audit.
- Confirmed the existing implementation foundations and the initial gaps listed in Section 3.
- No application source code changed in this initial audit checkpoint. No build, tests, lint, Actions, APK installation, or device test was run.
- Next: complete the Phase A call-path and field-capability audit, then define the smallest source changes before implementing Phase B/C. Preserve the current speech/navigation pipeline.


### Initial call-path trace (continued)

Observed planned-task text path:

`VoiceInputRouter.handle` → `SahabBrain.interpret` → `SahabTaskPlan` → `VoiceTaskPlanExecutor` → `VoiceTaskStepRunner.prepare` → `VoiceTaskTextInputHandler.executeTypeText` → `SahabAccessibilityService.typeText` → `AccessibilityTextEditingController.typeIntoFocusedField`.

The task handler then waits 300 ms, reads the currently focused field, and checks exact text plus foreground package before advancing. Send is a separate `SahabTaskAction.SendMessage` step; it checks the in-memory typed text/package, uses a duplicate-send guard, and never automatically retries after the send action. This preserves the important write/send separation for this task path.

Observed dictation path:

`VoiceInputRouter.handle` → dictation policy → `SahabAccessibilityService.appendText` → `AccessibilityTextEditingController.appendToFocusedField` → `applyVerifiedTextEdit`. The append helper computes the expected text and uses the shared verified-edit helper.

Observed direct edit path:

The Accessibility service exposes focused-field operations for deleting, clearing, newline insertion, unique phrase replacement, selection, and undo. These are separate from the planned-task `TypeText` action model and need a complete parser/executor/caller map before consolidation.

### Additional risks found during the call-path trace (2026-11-24 baseline; later source changes supersede several items)

1. The planned-task typing verification binds the post-write observation to the same foreground package and exact focused text, but does not retain/compare a stable field identity or screen/window generation. A focus change to another field in the same app could make the observation insufficiently specific.
2. `AccessibilityNodeQueries.findFocusedEditable` currently selects the first focused editable node found by depth-first traversal and excludes password nodes, but does not itself require `isVisibleToUser` and `isEnabled`. Some callers add these checks; others rely on the query result directly.
3. `typeIntoFocusedFieldVerified` does check enabled/visible and compares the post-action focused text, but it also does not bind the pre- and post-action observations to a stable field identity.
4. The shared edit helper verifies exact resulting text, but its target checks should be reviewed for visibility/enabled state, focus stability, and stale-node behavior before it is used as the universal mutation primitive.
5. Clipboard paste verifies expected resulting text, but the same target identity/focus generation and clipboard lifecycle questions remain open.
6. Current task planning models `TypeText` and `SendMessage` as distinct actions, but do not yet model the full proposed edit/search/selection/structured-input vocabulary as first-class typed actions.
7. These are audit findings and risks, not yet patched defects. Do not change runtime code until the full caller map and regression tests are ready.


### Direct command and edit call-path map (2026-11-24)

- Explicit voice command path: `VoiceInputRouter` → `SahabBrain.interpret` / `VoiceCommandParser` → `VoiceTextEditingCommandParser` → typed `SahabCommand` → `VoiceCommandExecutor` → `VoiceTextEditingCommandExecutor` → `SahabAccessibilityService` facade → editing/clipboard controller.
- The parser already recognizes distinct commands for select-all, delete-previous-word, delete-selection, delete-all, newline, undo, replace-unique-text, select-range, copy, paste, and type. These are not yet a single versioned Universal Action Protocol; they are legacy typed commands with a dedicated executor.
- `VoiceTextEditingCommandExecutor.reportVerified` correctly keeps a false result from legacy Boolean APIs **ambiguous** because the Boolean does not identify whether precondition, dispatch, or postcondition failed. However, the diagnostic action/reason currently records only a generic verified/unconfirmed outcome; richer bounded reason codes are needed.
- Explicit `SendMessage` is dispatched separately in `VoiceCommandExecutor`; it reads the focused field, applies a duplicate-send guard, clicks once, then checks screen signature and visible text. It does not automatically resend when verification is missing.
- Search entry has a separate `AccessibilityInteractionController.typeIntoSearchField` path. It ranks visible editable candidates by search-like labels/focus and rejects ties, but currently performs focus/click and `ACTION_SET_TEXT` without verifying the resulting text or binding pre/post observations to the same target.
- Search submission is separate from search text entry: it attempts the focused editor's IME-enter action and then a visible Search/Go label fallback. Its result is currently an accepted-action Boolean, not proof that results changed.
- Clipboard paste computes an expected result from the selected range and current text. It verifies after `ACTION_PASTE`; it uses `ACTION_SET_TEXT` only if Android explicitly rejects paste, and does not issue a second mutation after an accepted-but-unverified paste. Stable target identity and clipboard restore/expiry policy remain open audit items.
- The focused-field query is shared by multiple operations but returns the first focused editable node in depth-first order. It excludes password nodes, but does not universally enforce visibility, enabled state, uniqueness, or stable window/field identity. Callers must not treat this query alone as sufficient target authorization.
- The legacy `typeIntoFocusedField` method sends the raw value with `ACTION_SET_TEXT` and returns only the platform Boolean; the separate `typeIntoFocusedFieldVerified` method strips emoji, checks enabled/visible, and compares a subsequent focused-field read. Callers must be consolidated carefully so behavior changes are intentional and covered.
- The planned task path's type operation and the direct command path therefore have different verification and retry behavior. The Universal Action Protocol must unify policy/outcomes without collapsing their distinct user intents or changing current behavior accidentally.

### Phase A implementation risks ranked for remediation

**P0 — correctness / wrong-target protection (remaining gaps at 2026-11-26)**
1. Stable target identity and generation now protect focused WRITE/APPEND/edit/paste/selection paths and the voice-first IME; click, long-press, gesture, and some legacy facades still lack one uniform transaction/result contract.
2. The primary focused-editor resolver now requires a unique visible, enabled, NORMAL-sensitivity target. Legacy compatibility helpers remain and need a caller-by-caller audit.
3. Search-field text entry has a target-bound transaction and same-target text verification; search submission still reports accepted IME-enter/click rather than confirmed changed results.
4. Planned-task typing uses the one-shot target-bound write transaction. Accepted-but-unverified writes stop without retry; remaining legacy write callers still need migration.

**P1 — behavior / observability**
5. Direct command, planned-task, dictation, search, and clipboard routes still expose different result semantics and diagnostic detail.
6. Search submission does not yet verify that the result set changed.
7. Legacy Boolean facades still blur target-not-found, unsupported-action, action-rejected, and postcondition-unavailable cases.
8. Clipboard paste now uses target/session-bound mutation checks; clipboard restore/expiry policy and full lifecycle qualification remain open.

**P2 — platform and extensibility**
9. The optional voice-first IME is registered and source-implemented, but not device-qualified across apps/OEM keyboards.
10. SQLite now stores app/screen recipes and bounded field observations; comprehensive route/field capability evidence, user review/reset controls, and Drive two-way sync remain absent.

No finding above is permission to patch broadly. The remediation plan must preserve all existing voice/navigation paths and isolate changes behind compatibility adapters with regression tests.


### Existing test coverage map (source inspection only; tests not executed)

| Existing test source | Coverage visible in source | Important gaps for this initiative |
|---|---|---|
| `VoiceCommandParserTest` | Explicit send remains distinct; range selection; copy/paste/select-all; type-text parsing; Arabic normalization and emoji handling | No unified typed action contract, task sequencing for replace/append/insert/search/structured input, or ambiguity policy matrix for every new action. |
| `TextEditingPolicyTest` | Pure text transformations, Arabic word deletion, selection range validation, insertion, unique replacement, append spacing, short-lived undo rules | No Android target identity/focus/session lifecycle tests; no route selection or stale target tests. |
| `VoiceTaskActionVerifierTest` | Verified success/failure/ambiguous classification, exact typed text/package checks, send evidence, search-result count helper | No proof that every real mutation caller uses the verifier; no stable target/window identity binding. |
| `SkillLearningPolicyTest` | Smoothed confidence, retry budget, repeated success requirement, stale evidence, overflow/future timestamp handling | Field-observation policy tests were added 2026-11-26; end-to-end SQLite migration/retention, route-specific capability evidence, and Drive sync tests remain absent. |

A repository path lookup for some anticipated executor/interaction test filenames returned 404; those test files are not assumed to exist. The existing unit-test sources above were inspected, but no test suite was run.

### Phase A audit disposition (initial call-path review)

The source-level call-path map now covers the main user-facing paths discovered in the tree: planned task typing/send, dictation append, direct text-edit commands, clipboard copy/paste, search-field entry/submission, and the shared Accessibility service/controller facade. Existing parser and pure-policy tests were mapped to their current coverage.

Phase A is still open for a final targeted audit of the exact service facade methods, lifecycle/event generation signals, and the full retry/cancellation behavior around task typing. This remaining work is required before declaring the audit complete or changing runtime behavior.


### Task retry, cancellation, and service facade review (historical 2026-11-24 baseline)

- The task typing facade `SahabAccessibilityService.typeText` delegates to `AccessibilityTextEditingController.typeIntoFocusedField`, which returns the raw `ACTION_SET_TEXT` accepted Boolean. The task handler then waits 300 ms and verifies exact focused text plus same package before advancing.
- Task retry occurs only when the initial Boolean is false, with a retry budget and a 700 ms delay. An accepted action with a mismatching/unavailable postcondition does **not** retry; the task stops and does not send. This is safer than retrying after every verification failure, but the Boolean still cannot explain why dispatch failed.
- The delayed typing retry callback itself calls `runStep(index)`; generation/current-task protection is expected in the executor path and must be verified at that call boundary. The post-write verification callback explicitly checks `isCurrentTask(generation)`.
- The message-composer-specific path delegates to `AccessibilityTextEditingController.typeIntoMessageField`; its full targeting logic remains a separate target-selection path and must be normalized under the same capability/identity policy.
- At the 2026-11-24 baseline, the Accessibility service had no interaction generation token. This was superseded by `InteractionGenerationTracker`, now connected to package/window/focus and scroll invalidation events.
- The service facade exposes both raw Boolean and verified-pair text entry methods. Consolidation must preserve compatibility for existing callers while routing new orchestration through a richer result type.


### Phase A — final source audit disposition (2026-11-24)

**Audit scope completed against main HEAD `41873a38256e46de8b715aadb02bf6c8f65eece7`.** This closes the source-inventory phase only; it does not mean the Universal Interaction Engine has been implemented or verified.

#### Final findings

1. **Task cancellation/retry boundary:** `VoiceTaskPlanExecutor.runStep` checks `isCurrentTask(generation)` before resuming task state or dispatching any action. The delayed text retry calls `runStep(index)`, so it passes through that guard. The delayed post-write and send-verification callbacks independently check the same generation. Retry occurs only after a rejected initial dispatch; accepted-but-unverified text is not repeated. Send remains a separate, guarded, non-retried action.
2. **Composer path:** `AccessibilityTextEditingController.typeIntoMessageField` ranks ChatGPT-specific editable candidates, checks visibility/enabled/password state, then focuses/clicks and issues `ACTION_SET_TEXT`. It does not re-resolve the same target after focus/click or verify the written value. Gesture dispatch acceptance is not proof that the tap completed.
3. **Search path:** `AccessibilityInteractionController.typeIntoSearchField` ranks candidate fields but does not enforce visibility/enabled/non-sensitive checks before mutation and does not verify the same target's resulting value. `submitSearch` returns accepted IME-enter/click action, not evidence that results changed.
4. **Generic focused field resolver:** `AccessibilityNodeQueries.findFocusedEditable` returns the first focused editable node in depth-first order and excludes password nodes, but does not require uniqueness, visibility, or enabled state. Several callers add local checks inconsistently.
5. **Text editing facade:** `typeIntoFocusedField` exposes raw `ACTION_SET_TEXT` acceptance. A separate verified method exists, but it still observes the currently focused field rather than a stable pre/post target identity. Other edit operations share `applyVerifiedTextEdit`; this verifies expected text but does not bind the postcondition to the same node/window generation.
6. **Clipboard path:** paste computes an expected selection replacement and checks resulting focused text; after an accepted paste it correctly avoids a second mutation. It still lacks stable target identity/window-generation binding and an explicit clipboard lifecycle policy.
7. **Lifecycle:** the Accessibility service records package/screen context and clears selected caches on package change/service destruction. No monotonic window/focus/interaction generation is exposed for transaction binding.
8. **IME:** the manifest declares the voice and Accessibility services only. No `InputMethodService` or IME metadata is registered.
9. **Persistence:** current skill counters remain SharedPreferences-backed; no dedicated SQLite capability store or Drive two-way synchronization exists in the inspected tree.

#### Smallest safe implementation sequence

| Step | Files / existing owners | Change boundary |
|---|---|---|
| B1 | `SahabTaskModels.kt`, new pure interaction-contract model only if no existing equivalent | Add typed action/result/evidence contracts without replacing legacy command models; compatibility mapping tests first. |
| C1 | `AccessibilityNodeQueries.kt`, new pure field-capability policy and tests | Introduce unique, visible, enabled, non-sensitive target eligibility; preserve legacy resolver behind compatibility adapters until callers migrate. |
| C2 | `SahabAccessibilityService.kt`, `ScreenContextMemory.kt` or existing event owner | Add monotonic interaction/window generation and immutable target snapshot; increment only on relevant package/window/focus/tree invalidation events. |
| E1 | `AccessibilityTextEditingController.kt`, `AccessibilityInteractionController.kt`, `AccessibilityClipboardController.kt` | Route write/search/edit/paste through one target snapshot check; re-resolve and verify the same target; no retry after accepted-but-ambiguous mutation. |
| E2 | `VoiceTaskTextInputHandler.kt`, existing command executor adapters | Carry target/session identity through delayed verification; keep current generation guard and explicit SEND separate. |
| F1 | `VoiceTaskActionVerifier.kt` and focused unit tests | Standardize verified success / verified failure / ambiguous outcomes with evidence freshness and target binding. |
| D1 | `AndroidManifest.xml`, dedicated IME service/config, input adapter and lifecycle tests | Only after B/C/E contracts stabilize; user explicitly enables IME in Android settings; never required for Accessibility route. |
| G1 | Existing skill-memory owner, Room/SQLite schema and Drive connector/auth owner | Migrate only privacy-minimized strategy evidence; offline-first, conflict-safe two-way sync; no message text/transcripts. |

**No broad rewrite is authorized by this audit.** Implement one step at a time, inspect all callers before changing signatures, add pure tests for each contract, and keep direct voice/navigation behavior intact.

#### Audit verification boundary

- Source inspected through GitHub file reads and recursive tree at the stated main HEAD.
- No source code was changed in this audit.
- No Gradle build, unit tests, lint, GitHub Actions, APK install, or physical-device test was run.


### Phase B1 — pure interaction contract foundation (2026-11-24)

Added `app/src/main/java/com/sahab/assistant/UniversalInteractionContract.kt` without replacing `SahabCommand`, `SahabTaskAction`, or their current callers.

- Added the universal action vocabulary: WRITE, SEARCH, REPLACE, APPEND, INSERT, SELECT, DELETE, FORMAT, SEND, SUBMIT, STRUCTURED_INPUT, NAVIGATE.
- Added route and field-sensitivity enums. Unknown sensitivity fails closed.
- Added immutable bounds and a target snapshot carrying package, window, view ID/class, bounds, and generation. Identity equality requires every component to match; a stale generation cannot be treated as the same target.
- Added live field-capability gating requiring editable + focused + visible + enabled + NORMAL sensitivity + explicit support for the requested non-irreversible field action.
- Added result metadata reusing the existing verified/failure/ambiguous outcome and evidence-source vocabulary. The result carries no user text or field content.
- Added `UniversalInteractionContractTest.kt` for target identity, generation changes, invalid targets, normal write eligibility, and fail-closed sensitivity/visibility/focus/send checks.
- These contracts are not yet wired into Android service callers. The generation field is a contract requirement; the service has not yet implemented its generation counter.
- No Gradle build or unit tests were run. No lint, Actions, APK install, or device test was run.


### Phase B2 — legacy command compatibility adapter (2026-11-24)

- Extended the universal action vocabulary with explicit `COPY` and `UNDO` actions rather than misclassifying copy or undo as selection/formatting.
- Added `UniversalInteractionActionMapper.kt` as a pure adapter from existing `SahabTaskAction` and `SahabCommand` models.
- Existing task actions map to WRITE, SEARCH, SEND, or NAVIGATE without altering the planner or task executor.
- Existing text-edit commands map to WRITE, COPY, SELECT, DELETE, INSERT, REPLACE, UNDO, SEND, or NAVIGATE.
- Unrelated system, media, brightness, diagnostics, and reading commands return null and remain owned by their existing subsystems.
- Added mapper unit tests covering every current task action, the supported text-edit command family, unrelated commands, and the strict WRITE/SEND distinction.
- The adapter is not yet connected to execution dispatch; this step changes no runtime behavior.


### Phase C1/C2 — unique field resolution and target-generation capture (2026-11-24)

**C1 — candidate eligibility**
- Added `InteractionFieldResolver.kt`, a pure policy that returns a target only when exactly one candidate is editable, focused, visible, enabled, and NORMAL sensitivity. Zero or multiple eligible candidates return null.
- Added unit coverage for unique selection, no eligible candidate, multiple eligible candidates, one-time-code, protected, password, and unknown sensitivity cases.
- Added `AccessibilityNodeQueries.findUniqueFocusedEditable` as a new opt-in resolver. It evaluates the active tree and excludes password fields plus fields whose Android autofill hints indicate OTP/verification. The legacy first-match API remains untouched for compatibility; existing callers are not silently changed.

**C2 — lifecycle generation**
- Added `InteractionGenerationTracker.kt`, a synchronized, monotonic, content-free counter. Package changes, window-state/windows changes, and input focus changes advance the generation; service connect/destroy invalidates it.
- Integrated the tracker into `SahabAccessibilityService`.
- Added `focusedInteractionTargetSnapshot()`, which returns an immutable snapshot only for one uniquely eligible focused editor. It includes package, window ID, view ID/class, screen bounds, and generation; it does not read or retain field text.
- Added service accessors for current generation and current target snapshot.
- Added unit tests for package, window/focus, and service-lifecycle invalidation.

**Migration boundary:** no existing write/search/edit caller has yet been switched to the new resolver or snapshot. This is deliberate: each path needs a same-target postcondition and a no-duplicate retry contract before changing its dispatch behavior. C1/C2 foundations are implemented, not yet end-to-end transaction enforcement.


### Phase E1 — first target-bound Accessibility WRITE transaction (2026-11-24)

- Added `AccessibilityTextEditingController.typeIntoFocusedFieldTransaction` and exposed it through the Accessibility service as a new opt-in API.
- The transaction requires exactly one eligible focused field and a valid pre-action target snapshot. It checks the generation before mutation, dispatches `ACTION_SET_TEXT` exactly once, then re-resolves one eligible field and captures a fresh snapshot.
- VERIFIED_SUCCESS requires the exact requested text on the identical package/window/view/class/bounds/generation target.
- If the action is accepted but the window/target disappears or identity/generation changes, the result is AMBIGUOUS with no second mutation. A same-target exact mismatch is VERIFIED_FAILURE.
- The new API returns privacy-minimized `UniversalInteractionResult`; it does not return or store field text. Existing Boolean and Pair facades remain unchanged and are not yet redirected to the new API.
- The controller now depends on the concrete `SahabAccessibilityService` owner because the transaction needs its generation and snapshot lifecycle APIs; the only inspected construction site is that service's own lazy controller.
- This is the first vertical slice of E1, not a completed universal session manager. Search, clipboard, append, selection, send, and IME remain unmigrated.
- No build, unit tests, lint, Actions, APK install, or device test was run.


**Identity refinement:** when a stable resource view ID exists, target matching uses package + window + view ID + class + generation and tolerates editor bounds changing as text expands. Bounds are used as the node-identity fallback only when both snapshots lack a resource view ID. Generation and window changes always invalidate the target.


### Phase E1/F1 — planned-task WRITE migration (2026-11-24)

- `VoiceTaskTextInputHandler.executeTypeText` now routes non-composer task typing through `SahabAccessibilityService.typeTextTransaction`.
- The handler checks task-generation ownership before dispatch, then advances only on VERIFIED_SUCCESS.
- VERIFIED_FAILURE and AMBIGUOUS both stop the task. In particular, an accepted-but-unverified write never enters the old retry loop and never proceeds to SendMessage.
- On verified success, the package used for the later SendMessage guard comes from the verified target snapshot, not a separately sampled foreground package.
- The ChatGPT-specific composer path remains on its existing specialized resolver until it can expose the same pre/post target identity transaction. This is an explicit compatibility boundary, not a claim that it is migrated.
- The generic legacy API remains available to other callers; this change migrates only planned task WRITE.
- No build, tests, lint, Actions, APK install, or device test was run.


### Phase E2 — ChatGPT composer transaction (2026-11-24)

- Added `typeIntoMessageFieldTransaction` while retaining the existing ChatGPT-specific contextual labels and composer geometry ranking.
- The transaction is fail-closed: it only considers enabled, visible, non-password, editable, currently focused candidates; it rejects missing or tied candidates instead of focusing/clicking an arbitrary field.
- It snapshots the selected composer before the one-shot `ACTION_SET_TEXT`, then re-reads the Accessibility tree and requires exactly one focused editable field containing the requested value and the same target identity/generation.
- Accepted-but-unverifiable writes return AMBIGUOUS; callers must not retry.
- Planned task typing now routes both ordinary fields and ChatGPT composer fields through transaction APIs. The old Boolean/retry fallback was removed from this task path.
- This is still Accessibility-only; it does not claim an InputMethodService/IME route has been implemented.


### Phase E3 — in-app search field transaction (2026-11-24)

- Added `AccessibilityInteractionController.typeIntoSearchFieldTransaction` with a SEARCH result contract.
- Search discovery now requires exactly one enabled, visible, editable, non-password candidate with explicit search semantics; it no longer picks an arbitrary editable field or clicks/focuses a ranked winner and writes blindly.
- After requesting focus, it re-reads the active tree, requires one focused search candidate, snapshots its identity/generation, writes once, and verifies the exact query on the same target.
- Planned in-app search now consumes the transaction result. Only pre-mutation discovery/focus failures are eligible for bounded waiting; AMBIGUOUS or post-dispatch failures stop without repeating the query.
- Search submission remains a separate action and is attempted only after verified query entry. A successful submission is not itself treated as verified results; the existing visible-results evidence gate remains.


### Search result freshness refinement (2026-11-24)

- Search submission is followed by a bounded 700 ms wait before reading interactive results, with task-generation ownership checked again at the callback boundary.
- A rejected submit is reported immediately and is never automatically repeated. An accepted submit with no readable results remains AMBIGUOUS, not success.


### Clipboard paste transaction — 2026-11-24

- Replaced the legacy paste decision with a typed INSERT transaction on the CLIPBOARD route. It requires one unique focused, visible, enabled, non-sensitive editable target and captures its content-free target/window/generation snapshot before mutation.
- Computes the expected postcondition from the current selection range and clipboard payload in memory. Clipboard text is not included in result metadata, diagnostics, learning, or progress documentation.
- Dispatches ACTION_PASTE once. If Android accepts it, the transaction only verifies the exact expected text on the same target; missing or changed target yields AMBIGUOUS and never triggers a fallback mutation.
- ACTION_SET_TEXT fallback is allowed only after an explicit ACTION_PASTE rejection, and only after re-resolving the same target and confirming the generation is unchanged. The fallback itself is dispatched once and verified against the same target.
- The command executor now consumes the typed outcome and distinguishes definite failure from accepted-but-unverifiable ambiguity. No automatic retry is introduced.
- Existing copy and ChatGPT code-block copy behavior is unchanged. Clipboard contents are neither cleared nor overwritten by the paste transaction.


### Direct text-edit target binding — 2026-11-24

- Upgraded the shared edit mutation helper used by delete-previous-word, delete-selection, clear, newline insertion, unique replacement, append, and undo.
- Each edit now re-resolves exactly one focused visible enabled non-sensitive editable field, confirms the caller's original node identifies that same target, checks the pre-edit text and generation, dispatches ACTION_SET_TEXT once, then requires the exact postcondition on the same target snapshot.
- The direct type-text compatibility methods now delegate to the target-bound write transaction instead of issuing a raw ACTION_SET_TEXT.
- Legacy Boolean signatures are retained for compatibility; their callers continue to fail closed and do not gain a retry path. Ambiguous failures remain unconfirmed rather than being reported as successful.
- Selection-only operations (select-all and range selection) are a separate next migration because they use ACTION_SET_SELECTION and must verify selection offsets on the same target without mutating text.


### Selection target transaction — 2026-11-24

- Added typed SELECT transactions for select-all and anchored range selection.
- Selection requires one unique focused, visible, enabled, non-sensitive editable target, validates the requested UTF-16 offsets, captures target identity/generation, performs ACTION_SET_SELECTION once, and verifies the exact selection offsets on the same target.
- Accepted selection with a missing or changed target returns AMBIGUOUS; no second selection action is issued.
- Existing Boolean service facades remain compatible but now delegate to the typed transaction.


### Shared interaction session lease — 2026-11-24

- Added a process-local, synchronized, single-owner mutation lease that stores only target identity/generation and route metadata.
- Lease acquisition fails closed for non-identifiable targets and while another route owns a lease. Lease release is owner-ID checked, so a stale owner cannot release a newer session.
- The lease is held across dispatch and immediate postcondition verification for generic typing, ChatGPT composer typing, search-field typing, clipboard paste/fallback, text edits, and selection actions.
- Each transaction re-resolves the current target and checks identity/generation after acquiring the lease and before dispatch. A busy session returns a typed failure; no mutation is attempted.
- The coordinator guarantees release in a finally block, including exceptional exits. Its pure policy has unit tests for exclusivity, stale release, invalid targets, busy behavior, and exception cleanup; tests are authored but not run.
- The current policy serializes all editor mutations within the SAHAB process, not merely operations on the same target. This conservative global lease is intentional until measured contention justifies finer-grained locking.
- The registered voice-first IME now acquires this same process-local lease before mutating its bound editor; any future in-process input adapter must do likewise.


### Mutation call-site audit — 2026-11-24

- Re-read the primary mutation owners and command entry points after the transaction migrations: AccessibilityTextEditingController, AccessibilityClipboardController, AccessibilityInteractionController, SahabAccessibilityService, VoiceTaskTextInputHandler, VoiceTaskSearchHandler, VoiceTextEditingCommandExecutor, VoiceCommandExecutor, and the task execution adapters.
- The remaining raw ACTION_SET_TEXT, ACTION_PASTE, and ACTION_SET_SELECTION calls in the inspected editor owners are inside the target-bound transaction paths and are covered by the shared session lease. The clipboard fallback remains reachable only after explicit paste rejection.
- Explicit message sending and search submission remain separate user-intent actions; they are not routed through the editor mutation lease or treated as typing.
- This was a source-level call-site review only. It does not establish build correctness, provider behavior, or device-level reliability.


### Input method admission contract — 2026-11-24

- Added a content-free InputMethodEditorSnapshot contract carrying the editor package, optional field ID, input type, selection offsets, sensitivity classification, Accessibility target identity/generation, and InputConnection availability. It deliberately excludes editor hint text, surrounding text, and typed payload.
- InputMethodRoutePolicy permits only supported ordinary editor classes (text, number, phone, date/time), a live matching package/target/generation, valid selection offsets, an available InputConnection, NORMAL sensitivity, and a bounded non-empty payload length.
- Password variations (text password, visible password, web password, and numeric password), OTP/unknown/protected sensitivity, unsupported input classes, stale targets, unavailable connections, and invalid lengths are rejected.
- InteractionSessionCoordinator now exposes acquireInputMethodLease(), which applies the policy and acquires the same global lease with INPUT_METHOD route ownership. A future InputMethodService must revalidate the same target/generation after acquisition, mutate once, verify via fresh InputConnection evidence, and release in finally.
- This is policy/contract groundwork only. No InputMethodService, keyboard UI, manifest service declaration, IME settings flow, or InputConnection mutation has been added or enabled.
- Unit tests were added for admission, protected/stale rejection, and route lease ownership; they have not been executed.


### Voice-first InputMethodService adapter — 2026-11-24

- Added the optional SahabInputMethodService and registered it with Android's protected BIND_INPUT_METHOD permission and Arabic subtype metadata.
- The IME view is intentionally voice-first rather than a second speech engine: its user action starts the existing SahabVoiceService in explicit dictation mode. No new recognizer, microphone owner, or speech SDK was introduced.
- The dictation router uses the IME's InputConnection transaction only while the SAHAB IME has an active editor session. If the IME is not active, the existing Accessibility append path remains available. If an IME transaction starts and then fails or becomes ambiguous, the router does not duplicate the text through Accessibility.
- The IME transaction requires EditorInfo package/input type/field ID, a matching focused Accessibility target snapshot, current selection offsets, NORMAL sensitivity, and a live InputConnection. It acquires the shared INPUT_METHOD lease, revalidates the editor/target/selection, calls commitText once, and verifies the inserted text immediately before the cursor plus the expected collapsed selection on the same target.
- Accepted-but-unverifiable commits return AMBIGUOUS. There is no retry, ACTION_SET_TEXT fallback, clipboard fallback, or implicit send.
- The Accessibility service can now resolve a focused editor in an application window by package while the IME window is displayed; this avoids assuming rootInActiveWindow always refers to the application window.
- The IME does not persist EditorInfo, selection, surrounding text, dictated text, or clipboard contents. The current transaction keeps text only in the call stack for immediate verification.
- The IME is visible in Android's available input-method settings, but the user must explicitly enable/select it. The app does not silently switch the system's default keyboard.
- Source and manifest wiring were reviewed, but no build, tests, lint, device validation, or keyboard-selection flow was run. InputConnection postconditions remain device/app dependent and require real-device validation.


### IME sensitivity and commit-postcondition hardening — 2026-11-24

- Extended the existing unique focused-editor resolver to classify OTP/verification fields from transient autofill hints, hint text, content descriptions, and resource identifiers. These labels are inspected in memory only and are not retained in target snapshots or diagnostics.
- The InputMethod adapter uses that resolver before accepting a target, so password/OTP candidates do not become NORMAL merely because EditorInfo reports an ordinary text class.
- Extracted the InputConnection postcondition into InputMethodRoutePolicy.isCommitVerified. It requires exact text immediately before the cursor and the exact expected collapsed UTF-16 selection after commit, including overflow protection.
- Added pure tests for exact match, extra/mismatched text, incorrect cursor, non-collapsed selection, and integer overflow. Tests remain unexecuted.
- Limitation: an OTP field that exposes no password input type, autofill hint, semantic hint, content description, or identifiable resource name cannot be reliably distinguished from ordinary numeric/text input by Android's editor metadata alone. Device/app-specific validation remains necessary.


### IME multi-window ambiguity guard — 2026-11-24

- The package-bound focused-editor resolver now gathers candidates across application windows and returns a target only when exactly one safe focused editor exists across the matching package's windows.
- It no longer returns the first match from the active window when another application window exposes a second focused editable candidate. Multiple matches fail closed.


### User-controlled IME settings entry — 2026-11-24

- Added a dedicated “تفعيل لوحة سحاب الصوتية” entry to the existing home-screen settings group.
- The entry opens Android's ACTION_INPUT_METHOD_SETTINGS through the existing safe settings launcher. It does not enable SAHAB, select it as the default keyboard, or change system settings on the user's behalf.
- The user must explicitly enable SAHAB in Android's keyboard list and then select it using the system keyboard picker.


### Recognition-start target binding — 2026-11-24

- Dictation recognition cycles capture the current safe editor target before speech recognition begins. The final transcript is discarded unless the same package/window/view/class/generation remains focused at callback time.
- The policy fails closed when no target existed at recognition start or when the editor changes. The guard runs before VoiceInputRouter, preventing both IME and Accessibility routes from mutating a later field.
- Accessibility and IME still retain their own immediate transaction preconditions/postconditions; this session guard does not replace them.


### Clipboard paste postcondition hardening — 2026-11-24

- Clipboard paste success now requires exact full-field text plus a collapsed selection at the expected post-insert cursor. Missing selection evidence is not treated as success.
- Once ACTION_PASTE or the explicit-rejection fallback ACTION_SET_TEXT is accepted, a failed postcondition returns AMBIGUOUS. Callers must not retry another mutation after that outcome.
- Clipboard data remains transient and is not included in result metadata or logs.


### Accepted Accessibility mutation outcomes — 2026-11-24

- The existence of a same-target observation is not sufficient to label an accepted mutation as a verified failure when the requested postcondition is absent or mismatched. The operation may have produced a different or partial effect.
- For accepted generic WRITE and SELECT dispatches, VERIFIED_SUCCESS now requires the same target plus the exact expected text or selection offsets. Any accepted dispatch without that proof is AMBIGUOUS.
- Pre-dispatch rejection or stale-target detection remains a definite failure because no mutation was accepted. Loss/change of target after acceptance remains AMBIGUOUS.
- The pure AcceptedMutationPostconditionPolicy centralizes this rule and is covered by deterministic success and ambiguity tests.
- Direct delete/replace/append/newline/undo still use the existing shared target-bound helper and compatibility Boolean surface. The executor treats a false result as unconfirmed and does not retry; migrating those paths to typed transaction results with explicit postcondition reason codes remains outstanding.


### Typed delete/replace/undo and cursor postconditions — 2026-11-24

- Direct edit commands now expose typed UniversalInteractionResult transactions while retaining Boolean compatibility wrappers for existing internal callers.
- Delete-previous-word and delete-selection require valid, current selection offsets. Newline insertion uses the selected range; replacement requires one unique text match; append and clear retain their explicit transformation rules.
- Every edit binds to one unique focused NORMAL editor, captures its original text/selection, acquires the global interaction lease, and revalidates package/window/view identity, generation, text, and original selection immediately before the text mutation.
- After ACTION_SET_TEXT is accepted, the controller verifies the exact full text, checks that the generation is still current, applies one explicit ACTION_SET_SELECTION to the planned UTF-16 cursor, and re-resolves the target. VERIFIED_SUCCESS requires exact text plus a collapsed cursor at that exact offset on the same target.
- Accepted text mutation followed by target loss/change, cursor-action rejection, or any unverified/mismatched postcondition is AMBIGUOUS. Voice command execution reports typed outcomes and does not retry an ambiguous edit.
- The cursor policy explicitly uses UTF-16 offsets to match Android Accessibility APIs and includes supplementary-character coverage. Undo restores the prior text and currently places the cursor at the end; the history record does not yet retain the previous selection range.
- No build, tests, lint, Actions, APK installation, or device test was run. Accessibility implementations vary by app; cursor behavior must be verified on Android 16 and representative target apps before runtime reliability is claimed.

### Single-route dictation ownership guard — 2026-11-24

- VoiceInputRouter now chooses the dictation input route once per recognized transcript. If the SAHAB IME owns the active editor at routing time, only its InputConnection transaction may receive that transcript.
- If the IME becomes unavailable or returns a non-success result, the router stops dictation and does not retry or fall through to Accessibility. Accessibility append is used only when the IME did not own the editor when the route was selected.
- This closes the race where an IME session could disappear between the initial availability check and commit, after which a null IME result previously triggered an Accessibility append against whichever field was currently focused.
- The change retains one-shot commit semantics, accepted-but-unverifiable ambiguity, recognition-start target binding, and the shared mutation lease. It does not send or submit the field.
- No build, tests, lint, Actions, APK install, or device validation was run.

### Focused-field clipboard copy boundary — 2026-11-24

- Ordinary copy now resolves exactly one focused safe editable target through the shared field resolver; password/OTP-sensitive or ambiguous editors are rejected.
- A valid selection is copied as the selected range. If no valid selection exists, an explicit copy request may copy the full value of that same focused editor only. The prior arbitrary visible-page-text and first-match fallback paths were removed.
- Copy acquires the shared CLIPBOARD lease and revalidates target identity, generation, text, and selection immediately before updating the clipboard. VERIFIED success requires reading back the exact expected clipboard value.
- ClipboardCopyPolicy provides deterministic range/size validation tests. Tests are authored but not executed.
- This does not alter the separate ChatGPT code-block copy control flow and does not send, submit, or mutate editor text.
- Formatting audit: the current command model/executor contains no explicit bold, italic, underline, or strikethrough operation. These are unsupported today; no generic click or accepted Accessibility action may be presented as successful formatting without an explicit capability contract and verifiable postcondition.

### Typed clipboard copy transaction — 2026-11-24

- Ordinary copy now exposes a typed UniversalInteractionResult while retaining Boolean compatibility facades. It uses the same global lease as Accessibility editing, IME commits, and paste.
- The transaction revalidates unique safe editor identity, generation, exact field text, and selection metadata before writing to the clipboard. Success requires exact clipboard readback; an attempted but unverifiable clipboard update is AMBIGUOUS and terminal.
- ClipboardCopyPolicy accepts only the `(-1, -1)` no-selection sentinel or valid in-bounds selection/caret offsets. Invalid or partially missing selection metadata fails closed; it cannot accidentally expand a requested selection into a full-field copy.
- The voice command executor consumes typed outcomes and never retries an ambiguous copy. Content remains transient and is not logged or persisted.
- Added pure policy coverage; tests are authored but not executed. No build or runtime validation was performed.

### ChatGPT code-block copy

The dedicated code-copy control is a typed CLIPBOARD transaction, not a generic screen-text copy. SAHAB must resolve exactly one explicit code-copy button inside the ChatGPT app, bind it to package/window/node identity and the current interaction generation, acquire the global interaction lease, re-resolve the same unique control, then click once. A rejected click is a definite failure. After an accepted click, clipboard change is only a limited postcondition: nonblank bounded content differing from the prior clipboard can verify an update, while unchanged/unreadable content is AMBIGUOUS. Identical-to-previous code cannot be proven as a successful update with the current Accessibility evidence and must not trigger a retry. Clipboard payload is transient and excluded from logs, learning, and transaction metadata.


### Clipboard pre-dispatch consistency

A paste transaction snapshots the focused editor text/selection and clipboard payload before entering the shared lease, then re-reads all three under the lease immediately before ACTION_PASTE. It must prove exact equality of field text, selection endpoints, and clipboard payload as well as target identity and generation. Any difference is a pre-mutation failure and the paste action is not dispatched. For the dedicated ChatGPT code-copy click, the previous clipboard snapshot is taken only after lease acquisition; after an accepted click the ChatGPT window and interaction generation must still be current before a clipboard change can be treated as evidence. Loss of that window after acceptance is ambiguous, not a retry condition.


### Undo selection restoration and formatting boundary

Undo history remains a single short-lived process-memory entry. Each successful edit now records the exact pre-edit UTF-16 selection range alongside the before/after text and field identity. Undo is allowed only when that saved range is valid for the restored text. It restores that range through one ACTION_SET_SELECTION and verifies exact text plus exact selection on the same target before consuming history. Unknown or invalid historical offsets fail closed; the engine does not guess a cursor position.

Generic rich-text formatting is still explicitly unsupported. A formatting command may be added only when the target app exposes an identifiable formatting control/state and SAHAB can verify the resulting format on the same target. An accepted click alone is not proof of formatting.


### Explicit formatting intent and capability boundary

The command model distinguishes BOLD, ITALIC, UNDERLINE, and STRIKETHROUGH as FORMAT actions. Voice phrases may identify the requested style, but the generic executor currently performs no mutation and reports that formatting is unavailable. It must not infer a formatting toolbar from screen geometry, click an ambiguous control, simulate formatting by inserting markup characters, or claim success from an accepted click. A future app-specific adapter may execute a style only when it resolves one unambiguous formatting control/state on the same target and verifies the resulting format state. Formatting is separate from text insertion and message sending.


### E28 — app-specific formatting capability gate

The generic Android Accessibility editing path does not provide a portable, attributable rich-text formatting operation or a universal style-state postcondition. SAHAB therefore keeps the four FORMAT intents non-mutating until an app-specific adapter can prove both control identity and the resulting style.

A future adapter is admissible only when all of the following hold:

1. The adapter is scoped to a known target application and a reviewed UI profile/version; package-name matching alone is insufficient.
2. Exactly one visible, enabled formatting control is resolved from semantic/accessibility evidence. Geometry-only guesses and ambiguous labels are rejected.
3. The control is bound to the same editor target, window, and interaction generation as the selected text or insertion scope.
4. The selected range (or typing-style scope) and the pre-action style state are known without retaining message content.
5. One action is dispatched under the shared interaction lease.
6. A fresh observation proves the requested style on the same target and range. A click acceptance, toolbar highlight without target attribution, or stale screen snapshot is not success.
7. Rejected preconditions cause no mutation. Accepted but unverified actions are AMBIGUOUS and are never blindly retried.

No adapter currently satisfies this contract. BOLD, ITALIC, UNDERLINE, and STRIKETHROUGH remain recognized intents only. Formatting does not imply text insertion, clipboard mutation, or message submission.


### E29–E34 — selection, edit, and undo safety

- **E29:** No app-specific rich-text adapter with attributable style verification exists in the inspected owners, and no target app/version was selected for integration. Do not guess a toolbar control. The E28 adapter admission gate remains mandatory.
- **E30:** Text-anchor range selection is accepted only when the start and end anchors each occur exactly once and in the requested order. Repeated anchors are ambiguous; no first-match fallback is permitted.
- **E31:** Insertion at a selection now rejects invalid selection offsets. Invalid metadata is never reinterpreted as an append-at-end request. The newline controller fails before dispatch if the selection snapshot is invalid.
- **E32:** Undo identity contains structural metadata only (window, resource view ID, class, bounds, generation). Hint and content-description strings are excluded because they may contain user-provided or sensitive content. A generation change invalidates the prior undo target.
- **E33:** Pure tests cover unique ordered anchors, repeated/missing anchors, reversed ranges, and invalid insertion offsets. Tests are authored, not executed.
- **E34:** Source review confirmed the changed policies are wired into their existing owners and no duplicate service/controller or alternate mutation route was introduced. No build/test/lint/device validation was run.

Selection offsets remain Android UTF-16 indices. All edit operations continue to use the existing global interaction lease, same-target/generation revalidation, one-shot mutation, and exact postcondition checks. Accepted-but-unverified operations remain AMBIGUOUS and must not be retried automatically.

### E35–E36 — route-bound dictation across applications

A recognition cycle must capture both the selected route and the exact editor target. Route precedence is: a live user-started SAHAB IME dictation session first; otherwise one safe focused Accessibility editor; otherwise no binding. A missing binding is a hard failure, not permission to use whichever editor appears later.

The final recognition callback re-resolves only the captured route and requires the original package/window/view/class/generation. The router receives the original binding object. For Accessibility dictation, the append transaction compares the expected recognition-start target before mutation and then performs the existing lease-protected revalidation and exact postcondition. For IME dictation, the service exposes a target only while its user-started editor binding remains current; commitText remains one-shot and verified. A lost IME route must never fall through to Accessibility, and an Accessibility target change must never be treated as a new valid editor.

### E37–E38 — fresh app/screen-scoped learning

App-specific navigation recipe evidence is valid for at most 90 days and only when its ISO timestamp is parseable and not in the future. A stale or malformed record is reset on the next verified outcome. Promotion, the displayed verified-recipe count, and adaptive retry lookup all require fresh evidence.

When a task starts with a valid external-app package and structural screen fingerprint, its adaptive retry budget is looked up using the exact package + action-shape skill ID + screen fingerprint recipe identity. If no fresh matching recipe exists, the engine uses a neutral budget of two; it does not borrow aggregate statistics from another application. Aggregate skill memory remains a fallback only when a reliable app/screen context is unavailable. These learning records contain action categories and counters only, never dictated text, message bodies, raw screen content, or screenshots.

### Source reconciliation — 2026-11-26

A fresh recursive main tree and source reads supersede several stale statements in the earlier inventory and phase notes above:

- The Gradle baseline is 0.43.11 / versionCode 58.
- SahabInputMethodService is registered in AndroidManifest.xml with BIND_INPUT_METHOD and @xml/sahab_input_method; the IME has a voice-first view and a one-shot InputConnection.commitText transaction. It is source-implemented but not device-qualified.
- InteractionGenerationTracker is wired into SahabAccessibilityService; the service advances generation on package/window/focus changes and now also on TYPE_VIEW_SCROLLED. It intentionally does not invalidate on every text/tree-content event, because those may be part of the current edit/verification lifecycle.
- The scroll invalidation change is covered by InteractionGenerationTrackerTest.scrollChangesInvalidateExistingTargetGeneration.
- The app includes ScreenPerceptionFusion, OCR engines, screen-vision interpretation/memory, and a visual class catalog. Fusion does not authorize OCR/model-only coordinates: actionable identity must map to live Accessibility evidence.
- The manifest and service configuration are source facts only. No Gradle build, unit tests, lint, APK install, or OnePlus 13 runtime validation was performed for this reconciliation.
- This note corrects stale inventory claims; it does not mark R1–R10, the complete engine, or device qualification as finished.

### Live field observation catalog — 2026-11-26

- Added a bounded field-observation table to the existing NavigationKnowledgeStore SQLite database. It is populated asynchronously only when the user explicitly requests screen reading or screen OCR; Accessibility events do not trigger database writes.
- Eligible observations are visible, enabled, editable, non-password and non-OTP/payment-sensitive fields. A transient semantic classifier maps them to a small role enum (search/message/email/phone/address/name/general).
- Persistence contains package + app version, a structural screen signature, a one-way field signature, role enum, observation count, and timestamps. It does not persist field labels, hints, values, transcripts, screenshots, OCR text, or message bodies.
- The field and screen signatures exclude labels/hints and entered text. Sensitive candidates are excluded rather than catalogued.
- The summary reports the number of unique observed field records separately from app package seed records and verified navigation recipes.
- Added pure tests for role classification, sensitive-field exclusion, summary reporting, and ensuring signatures do not depend on transient labels/hints. Tests have not been executed.
- This is a runtime observation catalog, not proof that ACTION_SET_TEXT works in every app. It does not import the Termux APK Inspector JSON, scan unopened apps, or replace live target resolution. Verified write capability counts and device qualification remain future work.

### IME sensitive-field admission — 2026-11-26

- The registered IME now derives a transient sensitivity classification from `EditorInfo.inputType`, `hintText`, `label`, and `privateImeOptions` before starting or committing dictation.
- Password input variations remain rejected by input-type flags. Password hints, OTP/verification/security-code hints, and payment-card/CVV/IBAN/PIN hints map to protected sensitivity classes and are rejected by `canCommitText`.
- These metadata strings are used only for the in-memory admission decision; they are not added to `InputMethodEditorSnapshot`, diagnostics, or the field-observation database.
- Tests were added for Arabic and English sensitive labels and ordinary search fields. They are authored but not executed in this session.

### Shared Accessibility/IME sensitive-field gate — 2026-11-26

- `InteractionFieldSensitivityPolicy` is now the shared classifier used by the Accessibility focused-editor resolver, automatic field-focus path, legacy focused-editor query, field-observation filter, and IME EditorInfo admission.
- It rejects recognized password, OTP/verification, payment-card, CVV/CVC, IBAN, and PIN metadata before a field is selected for typing. Password input-type flags are independently rejected in the IME route.
- The policy inspects hint/description/resource identifiers only transiently. It does not persist or log them. Unknown labels cannot guarantee detection of an OTP field if the target app exposes no semantic signal; this remains a documented platform limitation.


### Field-role reuse and postcondition hardening — 2026-11-26

- Added a read-only lookup for field roles previously observed during explicit screen reads. A hint is usable only after at least two observations within 90 days and only for the exact package, installed app version, structural screen signature, and field signature.
- The search-field resolver may use a matching prior `search` role when the live field no longer exposes a search label. It still requires a unique live Accessibility editor, visible/enabled/non-sensitive state, current focus, matching target identity, and unchanged interaction generation before writing.
- Learned role evidence is a discovery hint only. It never authorizes typing by itself, is not transferred between apps or app versions, and is not used when the field-to-snapshot mapping is ambiguous.
- Search verification now compares the visible result list immediately before submission with the list after submission. A non-empty but unchanged old result list is no longer treated as proof that the new search ran.
- Message-send verification now additionally requires the focused composer to be cleared, alongside a changed screen signature and visible message text. If the composer cannot be inspected or remains populated, the outcome stays unconfirmed and SAHAB does not retry the send.
- Added pure policy tests for observation freshness/repetition and send/search postconditions. These tests are authored but have not been executed.


### Same-target search transaction — 2026-11-26

- Search typing now accepts an expected foreground package and rejects a package change before field discovery.
- Submission receives the exact query, expected package, and target snapshot returned by the verified write transaction. It re-resolves one focused, visible, enabled, non-sensitive editor and checks both target generation/identity and exact query text before IME Enter or the explicit search-button fallback.
- Both named-app and current-app search use this bound path. Current-app search also refuses to migrate to a different foreground app during retries.
- Retry is limited to pre-mutation field-discovery/focus failures. An accepted-but-unverified search write, stale target, package mismatch, or uncertain submission is not repeated.
- Result verification compares the visible candidate list before and after submission; unchanged prior results remain ambiguous.

- The message sender API now requires both the expected foreground package and exact prechecked message text; there is no unbound/default send entry point. The live editor is re-resolved as a unique safe field in that same application window immediately before the click.

- Explicit web navigation now requires the browser's visible URL to change from the prior URL or already equal the requested URL, as well as an external window. Merely opening or finding any external window is no longer treated as proof that the requested page loaded.
- URL verification is constrained to the requested host (allowing the common `www` alias) and requires a changed screen signature for a newly navigated URL; an already-open exact destination is accepted as the existing desired state.
- The URL postcondition also checks the requested path and, when supplied, the exact query string; a different page on the same host is not accepted as success.

- Verified label and ordinal taps now require a fresh screen-signature change in the same foreground application package. A switch to Settings, a system prompt, or another app cannot by itself prove the requested in-app tap succeeded; unchanged same-app screens remain ambiguous and may only refresh a short-lived target reference.
- URL matching is strict on scheme, effective port, host, path, query and fragment. This intentionally prefers an inconclusive result over treating a different destination as success.

- The irreversible Send path now re-resolves the foreground application, exact focused editor, and unique Send control immediately before dispatch. A pure `SendDispatchPolicy` gate requires the exact package and payload, same editor generation/identity, and same Send-control identity (window, class, view ID and bounds); stale nodes are never reused for the final click.

- `ActionVerificationResult` now carries a typed action kind in addition to outcome, evidence source and reason code. App launch, in-app tap, explicit URL open, named-app search, and both task/direct Send paths populate it; the legacy Boolean compatibility APIs remain and are still part of the migration audit.

- The delayed accessibility verifier now returns the shared typed result for global navigation, long-press and drag. Compatibility callbacks still exist, while new companion APIs expose action kind, dispatch acceptance, outcome, evidence source and reason code to callers that need structured handling.

- `UniversalInteractionActionMapper` now preserves the actual task/command kind for app launch, URL open, click, long-press, drag, scroll, media control, search, write and Send instead of collapsing screen operations into generic navigation. Field capability admission explicitly rejects these non-editor actions.
- Delayed tap, navigation and gesture verification is bound to the exact live Accessibility service instance. If the service is unbound or destroyed before evidence collection, the result is ambiguous and cannot report success.

- Direct voice commands for scroll, label/ordinal/reference taps, long-press, drag and Home/Back/Recents now consume `ActionVerificationResult` directly. They no longer reconstruct success from separate Boolean callback values in the command executor.

- Both named-app and current-app search completion now classify through the shared typed result with `SEARCH` identity; current-app success still requires changed non-empty results in the same foreground package.

- Long-press and drag now wait for Android's actual `GestureResultCallback` completion before reading the post-action screen. Cancellation is a verified failure; a missing callback times out as ambiguous; a completed gesture still needs a same-package screen postcondition to count as success. Both source and destination/target identities are re-resolved against the same unchanged screen before dispatch.

- Label, ordinal and reference taps now use completion-aware dispatch too. If Android falls back from `ACTION_CLICK` to a touch gesture, SAHAB waits for the gesture callback; OCR-mapped taps still require a unique live Accessibility clickable container. Only then does the same-package screen postcondition run.

- Planned `ClickScreenElement` tasks now use the same completion-aware typed tap path as direct voice commands; stale task generations discard callbacks and do not advance the plan.

- A multi-step scroll is no longer reported as fully verified after only partial movement: all requested steps must complete with observed movement. Partial progress remains accepted-but-ambiguous and is not automatically repeated.

- View-ID and visually grounded bounds clicks now have completion-aware typed APIs. Both re-resolve one unique live clickable node in the same app/screen before dispatch; raw coordinates alone remain insufficient.

- App-defined custom Accessibility actions also have a typed verified API. The action label and node identity are re-resolved immediately before invocation, and the postcondition must be a same-package screen change; the legacy Boolean entry point remains compatibility-only.

- The asynchronous verifier now passes its original foreground package and screen signature into the target resolver. The resolver refuses to act if either changed between evidence capture and target discovery, closing the verifier-to-dispatch race rather than merely checking the screen afterward.

- Search submission no longer exposes an unbound/default API. Every submit call must supply the non-empty exact query, expected foreground package, and same target snapshot captured by the verified write transaction; the controller rejects a missing, ambiguous or stale editor.

- If IME Enter is rejected, the visible Search-button fallback rechecks the same focused editor, exact query, package and target generation before attempting the button. The search result postcondition is still required; an accepted button click alone is not success.

- Transactional search typing also requires the intended foreground package; no default/unbound route remains. The package constraint is enforced before editor discovery, then the returned target snapshot is mandatory for submission.

- Generic task text entry now captures the foreground package before dispatch and requires that exact package at initial target discovery, pre-write re-resolution and post-write verification. ChatGPT composer transactions additionally require the ChatGPT package; a task cannot drift into another app after a foreground switch.

- Verified scrolling captures the initial app package and screen fingerprint before entering the scroll controller. The controller rejects any mismatch before the first gesture, then keeps every step in that same package and requires all requested steps to complete.
- Scroll discovery and per-step postconditions now read the primary application window rather than `rootInActiveWindow`, preventing the keyboard/IME window from being mistaken for the app's scroll target.

- A multi-step task now retains the last verified foreground package after OpenChatGPT/OpenInstalledApp/OpenUrl. Later `ClickScreenElement` steps must match that package and the screen signature captured at dispatch entry; they stop rather than following an unexpected user/app switch.

- `TaskExecutionState` now owns a content-free, in-memory expected foreground package for the active plan. Verified app-open/URL-open steps update it; text entry, current-app search and screen clicks must remain in that package. It resets on completion/cancellation and is not stored as task content or a learning observation. The separate interruption checkpoint may retain a package name only as progress metadata.

### Verification evidence generation — 2026-11-28

- The shared `AccessibilityActionVerifier` now samples the service's monotonic interaction generation alongside each screen-signature/package sample. Consecutive postcondition evidence must belong to the same generation; a focus/window/scroll invalidation restarts the stability window instead of allowing evidence from two UI generations to be combined.
- An explicitly supplied `expectedGeneration` remains a strict lease and still terminates verification when it changes. Unpinned verification can observe a legitimate post-action transition and then require fresh stable samples in the new generation.
- `SahabAccessibilityService.actionVerifier()` supplies the existing `InteractionGenerationTracker`; no second tracker, verifier, service, or persistence layer was introduced.
- Added a regression test proving that a generation change resets the sample count and that two subsequent samples in the new generation can satisfy the stability requirement.
- This change narrows the evidence window; it does not prove all click/navigation flows are correctly wired or device-qualified. Unit tests, build, lint, and OnePlus 13 validation were not run in this source-only update.
### Learned message-composer discovery — 2026-11-28

- Connected the existing privacy-minimized `field_observations` learning store to ChatGPT composer resolution in `AccessibilityTextEditingController.typeIntoMessageFieldTransaction`.
- The runtime now consults a learned `message` role only when a freshly captured screen snapshot maps to exactly one live editable node with the same package, window, class, resource ID and bounds. `NavigationKnowledgeStore.observedFieldRole` additionally enforces installed app version, structural screen signature, at least two explicit observations and the 90-day freshness window.
- A learned role contributes a bounded ranking hint; it does not bypass the existing requirements that the target be focused, visible, enabled, editable and non-password. Equal top scores remain ambiguous and stop the operation.
- Added a pure ranking/unique-best policy and regression cases for learned-only ranking, no-role rejection, unique winner, tied candidates and empty candidate lists.
- This is a real source call-path integration, but it is not yet device-qualified. It currently benefits the existing ChatGPT-specific composer path; it does not generalize composer discovery to every messaging app. The learning signal is available only after an explicit screen read has recorded safe field metadata. No message content, labels, screenshots or transcripts are persisted.
- Build, JVM tests, lint and OnePlus 13 validation were not run in this increment.
