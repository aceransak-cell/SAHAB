# SAHAB Source Code Mapping — Initial Critical-Path Map

**Updated:** 2027-01-01  
**Scope:** Critical architecture owners inspected during the initial baseline pass. This is not yet a complete map of all 236 main Kotlin files.

## Mapping rules

- The current implementation is the source of truth; future folder names do not justify moving code by themselves.
- Each row identifies the current file, responsibility evidenced by its implementation, intended logical destination and migration state.
- A mapping remains provisional until callers, tests, imports and lifecycle ownership have been traced.
- No source file is marked as replaced, and no external source is marked as integrated by this map.

## Current SAHAB files → target responsibility

| Current file | Observed responsibility | Target logical area | State / decision |
|---|---|---|---|
| `SahabBrain.kt` | Typed intent interpretation and goal/risk/evidence description; does not execute Android actions | `core/intent` | KEEP / ANALYZED |
| `ArabicTextNormalizer.kt` | Deterministic Arabic/multilingual matching normalization | `core/intent` | KEEP / call-site inventory pending |
| `SahabAgentContracts.kt` | Agent IDs, task/result/evidence contracts and cancellation/dispatch context | `core/contracts`, `core/lifecycle` | KEEP / ANALYZED |
| `SahabAgentOrchestrator.kt` | Deterministic task-kind to specialist routing and request classification | `core/routing` | KEEP / ANALYZED |
| `SahabAgentRuntimeCore.kt` | Versioned task envelope, registry and side-effect-free task preparation | `core/routing`, `core/contracts` | KEEP / ANALYZED |
| `SahabTaskModels.kt` | Task/action/graph data structures | `core/contracts` | KEEP / caller scan pending |
| `SahabTaskPlanner.kt` | Deterministic task action planning and graph construction/validation | `engines/planning` | KEEP / tests exist |
| `SahabDeviceSequencePlanner.kt` | Generic preflight preparation of all sequence steps; rejects partial plans on cancellation/failure | `engines/planning` | KEEP / production caller scan incomplete |
| `SahabDeviceSequenceRunner.kt` | Generic ordered step runner with approval, fresh-context, cancellation and receipt checks | `engines/execution` or planning orchestration boundary | KEEP / production caller scan incomplete |
| `SahabDeviceAgent.kt` | One explicit user-approved Accessibility action with package/window/generation/screen-signature preflight | `engines/execution` + `platform/android/accessibility` | KEEP / ANALYZED |
| `VoiceTaskPlanExecutor.kt` | Multi-action task lifecycle, step orchestration, app observation and specialized handlers | `engines/execution` | KEEP / ANALYZED |
| `VoiceTaskStepRunner.kt` | Per-step duplicate-action guard and durable progress checkpoint | `engines/execution` + `infrastructure/persistence` | KEEP / ANALYZED |
| `ScreenSemanticSnapshot.kt` | Immutable process-local semantic representation of one app window; no AccessibilityNodeInfo escapes | `core/contracts` + `engines/perception` | KEEP / ANALYZED |
| `ScreenPerceptionFusion.kt` | Fusion of visual candidate regions, OCR geometry and fresh Accessibility elements; visual/OCR alone cannot authorize targets | `engines/perception` | KEEP / ANALYZED |
| `VoiceTaskActionVerifier.kt` | Typed action outcome classification and learning eligibility based on evidence | `engines/verification` | KEEP / ANALYZED |
| `ActionPostconditionContractPolicy.kt` | Action-specific required evidence categories | `engines/verification` | KEEP / ANALYZED |
| `AccessibilityActionVerifier.kt` | Asynchronous Accessibility action completion and postcondition evidence collection | `platform/android/accessibility` + verification adapter | KEEP / ANALYZED |
| `AccessibilityGestureCoordinator.kt` | Process-local single-owner gesture lease and bounded dispatch completion | `infrastructure/concurrency` + Android adapter | KEEP / ANALYZED |
| `SkillLearningPolicy.kt` | Pure freshness, reliability, confidence and bounded retry policy | `engines/knowledge` / learning policy | KEEP / ANALYZED |

## High-priority unresolved references

### Device sequence planner and runner

Current evidence:

- Both helper classes exist in production source.
- Their direct tests are colocated in `SahabAgentSequencePolicyTest.kt`.
- The current source inspection shows a separate live task path through `VoiceTaskPlanExecutor` and `VoiceTaskStepRunner`.
- GitHub code search for `SahabDeviceSequencePlanner`, `SahabDeviceSequenceRunner` and `prepareAll` returned no indexed results.

Decision: do not claim the helpers are unused yet. The code-search index did not return matches and is not sufficient proof of absence. A complete source-level search of the 236 Kotlin files and relevant Java/XML entry points is still required. Do not remove, consolidate or wire these helpers until all callers and tests are identified.

### Intent owner naming

The proposed plan names `SahabIntentInterpreter`; the current source tree does not contain a file with that name. `SahabBrain.kt` is the current typed interpretation owner. Keep this existing owner unless a documented capability gap justifies a deliberate refactor.

## Mapping completion requirements

To complete the all-file map:

1. Enumerate all app main/test source files and resources from the exact current `main` tree.
2. Read each Kotlin/Java implementation that participates in the critical task, perception, Android dispatch, verification, persistence or provider paths.
3. Record callers and tests for each owner, not just class names.
4. Map all remaining source files to a logical future package/module or mark them `APP-LOCAL / NO-MOVE` with a reason.
5. Record exact import edges and detect cycles before any physical move.
6. Reconcile this map with `MODULE_DEPENDENCY_GRAPH.md` and `CODE_COLLISION_REGISTER.md`.

**Mapping state: PARTIAL.** The critical-path owners listed above have been inspected; the complete 236-file component map has not been completed.
