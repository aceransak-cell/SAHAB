# External Agent Source Evaluation — 2027-01-01

## Scope and method

This review compares implementation source files in the imported `mobile-use` and `mobi-agent` snapshots with the current SAHAB device-agent, sequence-planning, and postcondition code. It is an engineering evaluation, not a claim that upstream projects were executed or benchmarked.

Reviewed upstream implementation files:

- `third_party/mobile-use/mobile_use/agents/agent_react.py`
- `third_party/mobile-use/mobile_use/agents/base.py`
- `third_party/mobile-use/mobile_use/agents/hierarchical_agent.py`
- `third_party/mobile-use/mobile_use/environment/mobile_environ.py`
- `third_party/mobile-use/mobile_use/schema/schema.py`
- `third_party/mobi-agent/MobiFlow/avdag/verifier.py`
- `third_party/mobi-agent/MobiFlow/avdag/dag.py`
- `third_party/mobi-agent/MobiFlow/avdag/conditions.py`
- `third_party/mobi-agent/MobiFlow/avdag/types.py`
- `third_party/mobi-agent/app/app/src/main/java/com/mobi/agent/MyAccessibilityService.java`

Compared against:

- `SahabDeviceAgent.kt`
- `SahabDeviceSequencePlanner.kt`
- `SahabDeviceSequenceRunner.kt`
- `AccessibilityPostconditionWaitPolicy.kt`
- `AccessibilityClickPostconditionPolicy.kt`
- `ActionPostconditionContractPolicy.kt`
- `SahabAgentExecutionContext` in `SahabAgentContracts.kt`

## Findings

### 1. mobile-use ReAct execution — do not transplant its action path

The upstream ReAct parser extracts a model-produced action string and evaluates its parameter expression using Python `eval`. It rescales model-provided screen coordinates and passes the resulting action to the environment. The environment implements direct coordinate clicks and swipes, shell-driven text input, IME switching, key events, and app launch through ADB. The ReAct loop retries malformed model output and then dispatches parsed actions without a typed, action-specific postcondition receipt.

This is not a suitable execution foundation for SAHAB. In particular:

- Model text must never become executable source or direct Android authorization.
- Coordinate-only dispatch must not bypass SAHAB's target identity and live-context checks.
- A successful dispatch return is not proof that the requested UI state was reached.
- Retrying a parse is different from retrying a side effect; the latter can duplicate an action.

SAHAB's current approach is safer: rule-parsed commands, an explicit allowlist, package/window/generation preflight, cancellation-aware dispatch boundary, bounded postcondition verification, and an ambiguous result that is not automatically replayed. Keep these controls; do not port the mobile-use execution loop.

### 2. MobiFlow AV-DAG — useful evaluation concept, not a live action engine

MobiFlow's AV-DAG code defines nodes with dependency and successor edges, validates graph references and cycles, topologically orders the graph, and checks recorded frames against node conditions. Its verifier supports path-aware reachability, temporal frame ordering, branch handling, and decision logs. Conditions include text, regex, UI flags, OCR, and optional LLM checks.

The important distinction is that this is a trace-verification layer. It consumes a sequence of recorded frames and determines whether a declared task path is evidenced. It does not itself provide SAHAB-grade live Android action authorization, current-window leases, cancellation boundaries, or durable side-effect recovery.

Potential future adaptation, if SAHAB needs branching workflows:

- Define a typed, immutable task graph with validated node IDs and edges.
- Reject cycles, dangling references, ambiguous dependency semantics, and unreachable success conditions before any action is prepared.
- Separate AND dependencies from OR alternatives explicitly.
- Require each executed node to carry its own approval and fresh-context contract.
- Verify each node using SAHAB's existing action-specific postcondition evidence rather than treating generic text/LLM matches as proof.
- Preserve the existing no-replay rule when a dispatched node has an ambiguous result.

Do not copy the upstream verifier wholesale. Its recorded-frame model, OCR/LLM checker callbacks, mutable frame dictionaries, and logging format need a privacy- and lifecycle-aware redesign before they can fit the Android runtime.

### 3. Mobi-agent AccessibilityService — no execution component to reuse

The inspected Android service exposes direct coordinate gesture helpers and logs event/application information. Gesture dispatch acceptance and callback completion are observable, but the inspected click flow's follow-up check primarily observes the foreground package rather than proving the semantic target-specific postcondition. SAHAB already has stronger target-aware and action-specific verification contracts.

No service code should be transplanted.

## Comparative decision

| Capability | Imported source | Current SAHAB | Decision |
|---|---|---|---|
| Model action parsing | ReAct string parsing with `eval` | Rule-based typed command parsing | Keep SAHAB |
| Device dispatch | ADB / coordinates / shell / IME | Accessibility with live context checks | Keep SAHAB |
| Cancellation | Agent loop/state-level handling | Atomic pre-dispatch cancellation boundary | Keep SAHAB |
| Postcondition | Environment state capture; not action-specific proof | Typed evidence contracts and stable repeated samples | Keep SAHAB |
| Multi-step structure | AV-DAG AND/OR graph over traces | Preplanned linear sequence | Consider a new typed graph planner only when required |
| Trace evaluation | AV-DAG recorded-frame verifier | Existing postcondition policies; no equivalent general trace DAG | Possible separate offline evaluator |

## Next engineering direction

The most defensible new capability suggested by this review is a **declarative branching workflow planner**, not another autonomous executor. It should first be designed as a pure Kotlin policy over typed nodes and dependencies. It must not dispatch actions, access Android framework objects, or accept model output as authorization. Runtime integration should happen only after its graph semantics, approval propagation, cancellation, and postcondition contracts are independently specified and reviewed.

Before implementing it, inspect the existing sequence call sites and tests to confirm that real SAHAB workflows require branching rather than merely a linear list. If the current product does not require branching, keep the simpler sequence planner.

## Validation status

- Repository source files were inspected directly at the current `main` revision.
- This review did not execute upstream projects or benchmark their performance.
- No application code, tests, APK, or workflows were changed or run as part of this evaluation.
