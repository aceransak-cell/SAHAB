# SAHAB — External Accessibility Interaction Research and Implementation

Date: 2026-11-26
Repository: aceransak-cell/SAHAB
Branch: main
Status: source review and bounded traversal improvement committed; build/device validation not run.

## Decision

The Termux-based external-search collector is discontinued. Research and implementation are performed directly against primary public documentation, upstream open-source projects, and SAHAB's current `main` source. No research file is automatically injected into runtime memory.

The objective is a universal Android interaction engine: understand the live screen, resolve a unique target, perform one bounded action, and verify the resulting state. External projects are architectural references, not code to copy wholesale.

## Primary-source findings

### Android Accessibility framework

Official Android documentation establishes these platform contracts:

- An AccessibilityService receives events and can inspect a live hierarchy through AccessibilityNodeInfo when the service declares window-content retrieval.
- Interactive-window enumeration requires `FLAG_RETRIEVE_INTERACTIVE_WINDOWS` together with `canRetrieveWindowContent=true`; otherwise `getWindows()` may be empty.
- Android warns that the hierarchy may change at any time and node information can be stale. A target therefore must be re-resolved against fresh evidence before mutation.
- `AccessibilityNodeInfo.performAction()` returning true means the platform accepted/performed the requested node action; it is not proof that the intended higher-level task (for example, a message delivery) completed.
- `ACTION_SET_TEXT` uses `ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE`; the node should be editable and should emit a text-changed event when updated.
- `dispatchGesture()` can cancel gestures already in progress, including gestures from the user or another accessibility service. Its Boolean return reports dispatch acceptance, while the callback reports gesture completion. Completion still does not prove a semantic postcondition.

Official references:
- https://developer.android.com/guide/topics/ui/accessibility/service
- https://developer.android.com/reference/android/accessibilityservice/AccessibilityService
- https://developer.android.com/reference/android/accessibilityservice/AccessibilityServiceInfo
- https://developer.android.com/reference/android/view/accessibility/AccessibilityNodeInfo
- https://developer.android.com/reference/android/view/accessibility/AccessibilityNodeInfo.AccessibilityAction

### Open-source automation systems

**OpenATX uiautomator2**
- Public selectors support resource IDs, text, descriptions and XPath predicates.
- The API distinguishes waiting for an element, waiting for disappearance, existence checks, click, and text setting.
- This is useful evidence for a selector contract with explicit timeout and postcondition semantics, not a reason to import Python/ADB runtime infrastructure into SAHAB.
- Sources:
  - https://github.com/openatx/uiautomator2
  - https://github.com/openatx/uiautomator2/blob/master/XPATH.md

**DroidBot**
- The research describes generating UI-guided inputs from an on-the-fly state-transition model.
- SAHAB can borrow the idea of learning observed screen transitions, but should not adopt random autonomous tapping. The existing graph remains advisory and does not authorize actions.
- Paper: https://yuanchun-li.github.io/static/files/ICSE2017_DroidBot.pdf
- Project: https://github.com/honeynet/droidbot

**AutoX / Auto.js family**
- SAHAB's existing research checkpoint inspected the public AutoX accessibility bridge, selector and activity-information sources.
- Relevant architectural lessons are separation between bridge, selector and foreground-app context; bounded hierarchy search; and explicit thread ownership.
- Upstream source references:
  - https://github.com/automan-bot/AutoX
  - https://github.com/automan-bot/AutoX/blob/dev-test/autojs/src/main/java/com/stardust/autojs/core/accessibility/AccessibilityBridge.java
  - https://github.com/automan-bot/AutoX/blob/dev-test/autojs/src/main/java/com/stardust/autojs/core/accessibility/UiSelector.java
  - https://github.com/automan-bot/AutoX/blob/dev-test/autojs/src/main/java/com/stardust/autojs/core/activity/ActivityInfoProvider.kt
- No proprietary Huawei, ColorOS or OxygenOS implementation is claimed or inferred from these public sources.

## Current SAHAB implementation map

The current `main` branch already contains substantial parts of the target architecture:

| Responsibility | Existing SAHAB implementation | Current boundary |
|---|---|---|
| Accessibility ownership | `SahabAccessibilityService` | Android permission and OEM lifecycle remain device-dependent |
| Live screen map | `AccessibilityScreenSnapshotReader`, `ScreenSemanticSnapshot` | Snapshot is bounded and transient; content handling remains privacy-filtered |
| Spoken target resolution | `AccessibilityTargetResolver`, `ScreenTargetMatcher` | Unique candidate required; traversal now has an explicit node budget |
| Ordinal targets | `AccessibilityOrdinalTargetResolver` | Contextual result memory is short-lived and screen-bound |
| Field resolution | `InteractionFieldResolver`, `NavigationKnowledgeStore` | Prior field role is advisory; live identity and sensitivity checks remain mandatory |
| Mutation routes | Accessibility controller and input-method service | Shared editor-target coordination prevents conflicting writes |
| Gesture dispatch | `AccessibilityGestureCoordinator` | Serializes SAHAB gestures only; cannot lock out the user or another service |
| Verification | `AccessibilityActionVerifier`, `VoiceTaskActionVerifier` | Distinguishes accepted, completed, verified, failed and ambiguous outcomes |
| Learning | `SkillMemory`, `ScreenTransitionGraphMemory` | Learns only from explicit verified outcomes; transition graph is advisory |
| Diagnostics | `AccessibilityTreeDiagnostics`, report analyzer | Explicit user-initiated export; bounded and privacy-redacted |

## Direct implementation in this checkpoint

### Bounded target-tree traversal

A source audit of `AccessibilityTargetResolver.resolveUnique()` found that its previous stopping condition bounded the number of accepted candidates but did not bound the number of visited nodes. A large tree containing mostly unlabeled or non-actionable nodes could therefore cause excessive recursive traversal even when the candidate list remained empty.

Changes committed directly to `main`:

1. Added `AccessibilityTargetTraversalPolicy` with explicit limits:
   - maximum depth: 30;
   - maximum visited nodes: 1,500;
   - maximum ranked candidates: 180.
2. Count every reached node, not only nodes that become candidates. Hidden and password nodes are rejected; traversal stops at the fixed budget.
3. Added pure unit tests for normal admission, depth exhaustion, node-budget exhaustion, candidate-budget exhaustion, hidden nodes and password nodes.

Commits:
- Resolver hardening: `57e4d34f3a0d059c620585241715983af8bedfee`
- Policy tests: `62f86c16d66c4f67881fa9f016b41f5829426058`

This is a bounded-search correction, not proof of runtime performance or complete app compatibility.

## Next implementation sequence

1. **One selector contract:** unify label, resource-ID, role, state, window, package and freshness evidence without keeping framework nodes beyond the current interaction.
2. **Wait and re-resolve (partially implemented):** bounded `waitFor` and fresh re-resolution are implemented for label-based click routes in planned tasks and direct Tap commands. `waitGone` and `waitForStableState`, plus broader selector types, remain outstanding.
3. **Postcondition registry:** each action type defines a task-specific postcondition (field text/cursor, selected state, dialog appearance, scroll movement, app foreground, etc.). A changed screen signature alone must not verify unrelated actions.
4. **Multi-window arbitration:** prioritize the correct application window, explicitly classify IME/system overlays, and retain an OEM fallback only when window enumeration is genuinely unavailable.
5. **Thread and lifecycle ownership:** document which operations run on the service main thread and which use workers; complete all callbacks on unbind/destroy.
6. **App compatibility evidence:** collect privacy-safe structural reports only with explicit user initiation; do not persist text, labels, screenshots, messages, credentials or clipboard content.
7. **Learning gate:** promote a reusable recipe only after repeated verified outcomes for the exact app version and screen structure; ambiguous outcomes never train success/failure.
8. **Validation:** unit tests, Android build, instrumentation, then OnePlus 13 / Android 16 tests across dialogs, IME, nested lists, WebView, Compose, RTL and app overlays. Do not mark the engine complete before these gates pass.

## Validation status

- Repository source was inspected on `main`.
- Android platform documentation and public upstream project documentation/paper were reviewed.
- Resolver and unit-test source changes were committed and re-read from GitHub.
- No Gradle build, unit tests, lint, GitHub Actions, APK generation, installation or OnePlus 13 runtime test was run.
- External app compatibility and OEM-specific behavior remain unverified.


## Bounded wait and fresh target re-resolution

A follow-up source review found that SAHAB already had completion-aware gesture dispatch and delayed action verification, but it did not expose a reusable bounded wait for a target that appears after navigation, loading, or an app transition.

Changes committed directly to `main`:

1. Added `AccessibilityTargetWaitPolicy` to clamp waits to 250–10,000 ms and polling intervals to 50–500 ms (defaults: 3,000 ms and 120 ms).
2. Added `SahabAccessibilityService.clickLabelWhenAvailableVerifiedResult()`. It polls on the existing main-thread handler, obtains a new application root on every poll, and runs the bounded unique-target resolver only as a readiness probe.
3. The wait loop never stores an `AccessibilityNodeInfo` between polls. Once a target is observed, it hands off to the existing `clickLabelVerifiedResult()` transaction, which takes a new baseline and resolves the target again immediately before dispatch.
4. Timeout, invalid query, unbind, and service destruction return typed non-success outcomes; pending waits are cancelled during teardown. A readiness match itself is not reported as a successful click.
5. Added pure policy tests for timeout and polling clamps.

Commits:
- Wait bounds and policy tests: `2a3b78ef74ca5405c007a69f2290104438834da4`, `c4c954e3a7f07d5c125914a642b2fbc6c0e8e2c1`
- Service wait/re-resolve flow: `137e1d55d8d1538cf78771895c282e57823fa41c`
- Single-callback handoff correction: `2ebf6dc0bb130f3b9923e18e3efa29434e7e8a18`
- Teardown callback completion: `287189a89c37417d077a65537ce50490143b6e31`
- Thread-safe cancellation registration: `497cf78aefea6a7f0d4483f9d34ad3591431ad34`
- Lifecycle guarantee documentation: `7ef943db604fcd704219312da2a9b6e90966eff2`

The new service entry point is additive; existing immediate click behavior is unchanged. This checkpoint does not yet wire wait mode into every voice-command route, and it does not claim that a screen change proves the intended task postcondition.


## Wiring bounded wait into real voice-command paths

The wait API is now connected to two actual command routes rather than remaining a service-only helper:

1. `SahabTaskAction.ClickScreenElement` in `VoiceTaskActionExecutor` now waits up to the policy timeout for the requested visible target before dispatch. It keeps the task's expected package pinned, so a foreground-app switch cannot redirect the click into another application.
2. Direct `SahabCommand.Tap` in `VoiceCommandScreenInteractionExecutor` now uses the same wait/re-resolve path and reports timeout or app change without trying a substitute target.
3. The service facade exposes `clickScreenElementWhenAvailableVerifiedResult`, returning a typed unavailable-service result if Accessibility is disconnected.
4. If a caller cannot provide an initial package snapshot, the wait pins itself to the first live application root it observes and will not follow a later app switch.
5. Added a pure policy test for package pinning in addition to the timeout and polling-bound tests.

This intentionally does not route ordinal taps, long-press, drag, text entry, or send through label waiting: those actions need their own target and postcondition contracts, and blindly reusing a label-click wait would be unsafe.

Commits:
- Package pinning in service and facade: `70c885ba72be026497c52c3aff4c44e67fc4ec08`
- Planned task click integration: `3294a18206b28142c8e2202b6d8588abfcd7bb1e`
- Remove obsolete pre-wait screen gate: `2739c00a3b21c3ee4f028f4127bd45ace4f0c0a9`
- Direct voice Tap integration: `68241ebb5fd6fdb809a29eea3ea52a3598cb2b23`
- Extract and test package pinning: `8889316a062a1c074ee78f1c373657e81c0b0ae2`, `8931a49e836f906a0fa4c89fe604584bb5ed35df`, `d5c0648c345c3f3d1cf1de43590f5ef5a73f688f`
- Pin first observed app when no package was supplied: `d172a9e6b6cecaacef94fbae589bba8d6254c1bd`

No build, test execution, lint, Actions run, or device validation was performed for this checkpoint. The tests were added as source only.


## Action-specific postcondition evidence contracts

A source audit confirmed that the shared verifier could accept `postconditionVerified=true` for any evidence category, even when that category did not establish the requested action (for example, a screen signature alone could be passed for a text write).

Changes committed directly to `main`:

1. Added `ActionPostconditionContractPolicy`, a content-free mapping from each interaction action to the evidence category capable of supporting its success claim:
   - text mutations require focused-editor evidence;
   - copy requires clipboard evidence;
   - search requires changed search-result evidence;
   - app launch requires foreground-package evidence;
   - URL navigation requires URL evidence;
   - send/submit require visible-screen evidence (this is not a claim of server delivery);
   - element and navigation actions require screen-transition evidence.
2. Enforced this contract centrally in `VoiceTaskActionVerifier.classify()`. If a caller claims success using an incompatible evidence source, the result is downgraded to `AMBIGUOUS`, its evidence source is cleared, and the reason code becomes `ACTION_POSTCONDITION_EVIDENCE_MISMATCH`.
3. Rejected dispatch-only acknowledgements remain ambiguous; action rejection remains a failure.
4. Added policy matrix tests and integration tests proving a screen change cannot verify a text write, while matching focused-text and foreground-package evidence can verify their respective actions.

Files:
- `app/src/main/java/com/sahab/assistant/ActionPostconditionContractPolicy.kt`
- `app/src/main/java/com/sahab/assistant/VoiceTaskActionVerifier.kt`
- `app/src/test/java/com/sahab/assistant/ActionPostconditionContractPolicyTest.kt`
- `app/src/test/java/com/sahab/assistant/VoiceTaskActionVerifierTest.kt`

Commits:
- Evidence contract and policy tests: `38ae7a622e2b6d70218ecb5a302258f0263475ff`, `89739154245a280807d2de1a142a5772982e1cd7`
- Central enforcement: `83fbf5a77b11fcbdbc2a3028be7701132b416545`
- Enforcement tests: `30de07afea697596e37b580ebb87c0a02de5bf37`

The contract validates evidence *type*, not the semantic truth of an observation. Callers must still collect fresh, action-specific postconditions; in particular, visible UI evidence after Send does not prove remote delivery. No build, test execution, lint, Actions run, or device validation was performed for this checkpoint.
