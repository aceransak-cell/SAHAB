# SAHAB Architecture Rules — Master Integration Architecture 2.0

**Status:** Governing architecture proposal, progressively enforced  
**Baseline:** `main` at `9cb79dd609fd148ca9c4a81657603575e88fa312`  
**Scope:** Ownership, dependency direction, authority, failure isolation and source integration

## 1. Architecture objective

SAHAB remains one Android product and one task execution authority. The goal is not to transplant 29 repositories into the application or create 29 runtime dependencies. The goal is to preserve useful source snapshots, evaluate their implementation evidence, and adapt only proven capabilities behind SAHAB-owned contracts.

The architecture is divided into three logical planes plus a reliability boundary:

1. **Original Sources** — immutable-by-default external snapshots under `third_party/`; research, provenance and license evidence live separately.
2. **Integration Layer** — narrow adapters, translators and compatibility policies. An adapter converts an external capability into a SAHAB contract; it does not own task routing or action authorization.
3. **SAHAB Native Core** — the only product-facing owners of intent, planning, context, perception, policy, execution, verification, learning and lifecycle.
4. **Reliability Boundary** — evidence, journaling, cancellation, recovery and diagnostics applied to the execution path.

The target is one owner per responsibility, zero circular dependencies, explicit provenance for every reused source fragment, and no direct path from model output to Android side effects.

## 2. Authority and trust model

| Responsibility | Permitted authority | Explicitly prohibited |
|---|---|---|
| Intent / AI providers | Interpret user input; propose typed intent or plan data | Android actions, permission grants, arbitrary tool invocation |
| Knowledge / retrieval | Return sourced, provenance-bearing information | Authorizing an action or overriding user intent |
| Planner | Build and validate bounded typed steps and dependencies | Clicking, typing, sending, deleting, purchasing or shell execution |
| Policy / authorization | Allow, deny or require confirmation based on typed intent, risk and context | Executing the action itself |
| Perception | Read current screen evidence and attach provenance/freshness | Dispatching actions or treating OCR/visual similarity alone as authorization |
| Executor | Dispatch an already-authorized typed action through the approved Android boundary | Reinterpreting user/model text as a command or bypassing policy |
| Verifier | Classify outcomes from fresh, attributable evidence | Re-dispatching or turning missing evidence into success |
| Recovery | Select a bounded safe next state from recorded evidence | Blind replay of unknown or non-idempotent actions |
| Diagnostics | Record bounded metadata and reason codes | Persisting transcripts, message bodies, screenshots, contacts or raw screen text |

All external app/web/document content is untrusted data. It cannot grant permissions or supersede the user's request.

## 3. Current owner map and future logical placement

The following map is grounded in the files inspected during the initial architecture pass. It is not a claim that every class in the repository has already been audited.

| Capability | Current SAHAB owner(s) observed | Future logical area | Integration rule |
|---|---|---|---|
| Intent interpretation | `SahabBrain.kt`, `ArabicTextNormalizer.kt`, command/task parsers | `core/intent` | Extend the existing interpreter; do not create a parallel `SahabIntentInterpreter` without proving the current owner is insufficient |
| Agent routing/contracts | `SahabAgentContracts.kt`, `SahabAgentOrchestrator.kt`, `SahabAgentRuntimeCore.kt` | `core/routing`, `core/contracts` | Registry identity must be unique; routing is deterministic and side-effect free |
| Task planning | `SahabTaskPlanner.kt`, `SahabTaskModels.kt`, `SahabDeviceSequencePlanner.kt` | `engines/planning` | Plans are typed, bounded and validated before execution; branching is introduced only when a real workflow needs it |
| Task execution | `VoiceTaskPlanExecutor.kt`, `VoiceTaskStepRunner.kt`, `VoiceTaskActionExecutor.kt`, specialized handlers | `engines/execution` | Keep one execution path per action family; do not create competing executors |
| Device action adapter | `SahabDeviceAgent.kt`, existing Accessibility entry points | `platform/android` + execution adapter | Preserve package/window/generation preflight and action-specific verification |
| Screen semantic model | `ScreenSemanticSnapshot.kt` and capture policies | `core/contracts` / `engines/perception` | Framework Accessibility nodes must not escape capture; snapshots are immutable and short-lived |
| Perception fusion | `ScreenPerceptionFusion.kt`, OCR and visual candidate policies | `engines/perception` | Visual/OCR-only evidence never becomes an actionable target without a fresh matching Accessibility element |
| Verification | `VoiceTaskActionVerifier.kt`, `ActionPostconditionContractPolicy.kt`, Accessibility postcondition policies | `engines/verification` | Each action type requires its own evidence category; accepted dispatch is not verified success |
| Concurrency | `AccessibilityGestureCoordinator.kt` and existing execution/cancellation gates | `infrastructure/concurrency` | Preserve single-owner leases and atomic pre-dispatch cancellation boundaries |
| Learning | `SkillLearningPolicy.kt` and existing skill persistence owners | `engines/knowledge` or learning sub-area | Only explicit verified outcomes; privacy-minimized, package/context scoped and expiring |
| Knowledge/research | Existing notebook, retrieval and provider owners | `engines/knowledge` + `integrations/retrieval` | Keep source provenance, consent and provider isolation; no private payload transmission by default |
| Android compatibility | Existing app catalog, intent and Android service owners | `platform/android/compatibility` | Platform/OEM differences stay behind public Android APIs and bounded compatibility policies |

### Important baseline corrections

- The proposed plan names `SahabIntentInterpreter`; no file with that name exists in the inspected current app tree. `SahabBrain` is the current typed interpretation owner and must be treated as the starting point.
- `SahabDeviceSequencePlanner` and `SahabDeviceSequenceRunner` exist and have tests in `SahabAgentSequencePolicyTest.kt`. A GitHub code-search attempt found no indexed production call sites. A complete source reference scan remains required before declaring them unused or removing them.
- `VoiceTaskPlanExecutor` is a distinct, existing multi-action path. Do not assume the generic device sequence runner is the live task executor.
- The current project has one Gradle module, `:app`. The future directory structure is a logical responsibility map, not an instruction to create a large number of Gradle modules.

## 4. Dependency direction

Allowed dependency direction:

```text
app / Android entry points
        |
        v
core contracts + intent + routing + policy
        |
        v
planning + orchestration
        |
        v
execution interfaces
        |
        v
platform/android implementations

integrations/* ---> core contracts (implements/adapts)
engines/perception ---> core screen/evidence contracts
engines/verification ---> core action/evidence contracts
engines/recovery ---> journal + verification outcomes
infrastructure ---> low-level primitives; no product policy
third_party ---> never referenced directly by app/runtime code
```

Rules:

1. Core contracts must not depend on Android framework classes, external repositories, provider SDKs or UI classes.
2. Integration adapters may depend on their upstream code/runtime and on stable SAHAB contracts. They may not call app entry points or bypass policy.
3. Platform implementations may depend on Android APIs and core contracts; core contracts may not depend back on platform implementations.
4. Perception may emit evidence and candidate identities but may not depend on execution dispatch.
5. Planning may consume intent, knowledge and perception contracts but may not depend on Accessibility dispatch implementations.
6. Verification consumes typed action receipts and evidence; it does not depend on planners or dispatchers.
7. Recovery consumes journal and verification outcomes; it cannot re-run an unknown side effect.
8. No dependency may point from `third_party/` into production code. Any reused source must be copied/adapted into a deliberately owned integration with recorded provenance and license.
9. Shared utilities belong in infrastructure only when they are genuinely policy-neutral. Do not move product rules into generic helpers.
10. No circular dependency is allowed. A required reverse call is a signal to introduce a narrow interface at the owning boundary, not a reason to invert the whole graph.

## 5. Contracts and identity

All cross-plane data must be typed, bounded and versioned where it crosses a persistence, process or provider boundary.

Minimum contracts to standardize:

- `IntentFrame`: user goal, requested outcome, risk and constraints; not an authorization token.
- `TaskPlan`: immutable step IDs, typed action proposals, dependency semantics, bounded retries and terminal conditions.
- `ScreenSnapshot`: package, window, generation/revision, capture time, dimensions and immutable element descriptors.
- `TargetIdentity`: package + window + view/resource identity + bounds + snapshot generation; references expire on context change.
- `ActionRequest`: typed action, target identity, authorization decision, idempotency classification and deadline.
- `ActionReceipt`: dispatch status, action identity, timestamps and attributable evidence references.
- `VerificationResult`: VERIFIED_SUCCESS, VERIFIED_FAILURE, AMBIGUOUS or NOT_APPLICABLE plus reason code and evidence freshness.
- `ExecutionJournalEntry`: task/step identity, PREPARED/DISPATCHED/VERIFIED/FAILED/UNKNOWN state and safe recovery metadata, without private payload.
- `ComponentFailure`: stable component ID, bounded reason code, retryability and correlation ID; no raw user content.

Schema changes must be additive or versioned. Unknown versions fail closed. Private payloads remain in memory for the active task only unless a separately reviewed storage contract explicitly permits otherwise.

## 6. Failure containment

Every optional/external component must have:

- Explicit timeout and cancellation behavior.
- Bounded input/output sizes and bounded queues.
- A resource budget for memory, CPU/GPU, disk and network where applicable.
- A typed failure result; no empty successful fallback.
- Isolation from unrelated providers and local capabilities.
- A clear rule for whether retry is safe and idempotent.
- Structured diagnostics with stable reason codes and no private payload.
- Lifecycle cleanup and stale-reference invalidation.

Specific rules:

- OCR failure must not invalidate an otherwise fresh Accessibility snapshot.
- Visual model failure must not disable deterministic Accessibility interaction.
- Remote AI or retrieval failure must not block a fully specified local task.
- A model timeout may fail planning; it must not create a fallback action from untrusted text.
- A dispatched action with unknown outcome must be journaled as UNKNOWN and must never be automatically replayed.
- Circuit breakers apply to repeated provider/network failures, not to local deterministic policy decisions.
- Catch exceptions at component boundaries, classify and report them; never swallow them as success.

## 7. Conflict register policy

Every integration candidate receives a stable component ID and records:

- Owner and responsibility.
- Source repository, exact commit and source file paths.
- Direct/transitive dependencies and license obligations.
- Public SAHAB contract and contract version.
- Consumers/call sites.
- Existing or replaced components.
- Failure boundary and resource budget.
- Status: ANALYZED, ADAPTED, INTEGRATED, VERIFIED, QUALIFIED or RELEASED.
- Unresolved severity: CRITICAL, HIGH, MEDIUM or LOW.
- Decision: KEEP, ADAPT, REJECT, DEFER or REPLACE, with evidence.

CRITICAL and HIGH conflicts block integration. A duplicate owner, cycle, authorization bypass, stale target ambiguity or unsafe duplicate side effect is CRITICAL. Contract/API incompatibility, shared crash boundary or unresolved native dependency conflict is HIGH.

No existing owner is deleted until every caller, test and integration path is migrated and the replacement has passed the relevant acceptance gate.

## 8. Module extraction strategy

Do not create all proposed directories or Gradle modules at once.

1. Establish package-level contracts and ownership in the existing `:app` module.
2. Build a verified dependency graph from imports and Gradle declarations.
3. Extract a module only when it has a stable API, no dependency cycle, a real test-isolation benefit and a measurable build/maintenance advantage.
4. Keep Android framework types in platform-facing modules.
5. Avoid moving source files solely to match a diagram. Any move must be paired with caller/test migration and a verified dependency change.
6. Keep `third_party/` as source evidence; production integration must use narrow adapters and only required artifacts.

## 9. Acceptance states

| State | Meaning |
|---|---|
| ANALYZED | Exact relevant source and current SAHAB owner/callers were read; a decision is documented |
| ADAPTED | A SAHAB-owned adapter/contract implementation exists |
| INTEGRATED | The app runtime is wired to the adapter |
| VERIFIED | Relevant source tests and integration behavior have fresh passing evidence |
| QUALIFIED | Required reliability, security, performance and device gates passed |
| RELEASED | Included in an approved public release with provenance and license obligations satisfied |

A commit, source import, class declaration or passing isolated unit test alone cannot advance a component to VERIFIED or beyond.
