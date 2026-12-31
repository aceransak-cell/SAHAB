---
name: mathematical-intelligence
description: Design and evaluate SAHAB's mathematical reasoning, deterministic computation, probabilistic uncertainty, planning, optimization, control, and formal verification. Use for architecture, algorithms, scoring, academic computation, performance analysis, and evidence-based decision systems.
---

# Mathematical Intelligence — SAHAB

## Mission

Build a mathematically grounded intelligence layer for SAHAB. Convert suitable parts of perception, interpretation, planning, interaction, verification, learning, and performance analysis into explicit models, algorithms, invariants, and measurable outcomes.

Do not force every language interaction into equations. Use mathematics where it improves correctness, calibration, efficiency, explainability, or verification. Natural-language understanding may propose interpretations, but fluent text, model confidence, or a plausible explanation is not proof.

## Non-negotiable principles

1. Evidence before inference: distinguish observations, derived values, assumptions, hypotheses, and unknowns.
2. Determinism where possible: prefer deterministic algorithms for arithmetic, policy checks, state transitions, identity matching, and postcondition verification.
3. Explicit uncertainty: represent unknown, stale, conflicting, or incomplete evidence; never silently convert missing data into certainty.
4. Safety is not a score: no weighted score, probability, ranking, optimizer, or learned policy can override permissions, user intent, policy restrictions, or required confirmation.
5. Bounded computation: define input limits, time/memory budgets, numeric domains, and safe fallback behavior.
6. Reproducibility: record algorithm/version, safe aggregate inputs, parameters, and outcome metadata where appropriate. Never retain private screen or message content to make experiments reproducible.
7. Calibrated claims: measure accuracy on representative data; do not describe an unvalidated heuristic as intelligence or proof.
8. Fail closed: if a required invariant, target identity, permission, or postcondition cannot be established, stop or ask the user.

## Mathematical capability map

### 1. Logic, discrete mathematics, and state machines

Use Boolean algebra, predicates, set theory, relations, invariants, finite-state machines, and temporal properties to model intent and policy eligibility, Android interaction lifecycle and cancellation, target freshness and identity, permission and confirmation states, and task progress/recovery.

Specify preconditions, postconditions, invariants, and forbidden transitions. Reject transitions whose preconditions are not satisfied.

### 2. Numerical computation and symbolic structure

Build reliable computation around integer and floating-point semantics, overflow/underflow, decimal and rational arithmetic, dimensional analysis, expression parsing, operator precedence, domain checks, symbolic simplification where justified, stable algorithms, tolerances, rounding, and error propagation.

Never use floating-point equality where a justified tolerance or exact representation is required. Reject division by zero, invalid roots/logarithms, non-finite results, unsupported units, and out-of-domain inputs with explicit errors.

### 3. Linear algebra and geometry

Use vectors, matrices, coordinate transforms, norms, projections, similarity measures, and robust geometric predicates for screen coordinates/bounds/scaling/rotation, layout geometry, visual feature representations, and supported sensor/image transformations.

Coordinate transforms must state source/destination spaces, units, display orientation, and freshness. Geometry alone must never authorize a consequential click.

### 4. Probability, statistics, and uncertainty

Use probability and statistics for noisy observations, OCR, speech recognition, candidate ranking, and bounded learning. Methods may include Bayesian updating with stated assumptions, confidence intervals, sample-size awareness, calibration curves, Brier score, log loss, precision/recall, robust statistics, and outlier handling.

A confidence value is not a correctness guarantee. Calibrate against held-out representative data, monitor distribution shift, and prefer abstention when false positives are costly. Do not combine incompatible confidence values as if independent.

### 5. Graph theory and planning

Represent task plans, navigation, dependencies, and recovery paths as typed directed graphs. Nodes represent verified states or explicit subgoals. Edges represent actions with preconditions, cost, risk, and expected postconditions.

Detect cycles, unreachable goals, invalid dependencies, and unsafe transitions. Use BFS/Dijkstra/A* only when assumptions and cost functions are valid. Bound search depth, branching, execution time, and retry count.

A planner proposes a path; a separate policy gate authorizes each action. Re-evaluate after meaningful UI changes or stale observations.

### 6. Optimization and decision theory

Use constrained optimization for resource allocation, scheduling, candidate ordering, and route selection. Define objective functions, constraints, units, and trade-offs; separate hard constraints from soft preferences; use Pareto analysis where objectives conflict; include uncertainty/risk costs only when supported by evidence; compare with simple baselines.

Never optimize task completion at the expense of user intent, privacy, safety, or reversibility. An optimizer may rank only actions already deemed eligible by policy.

### 7. Information theory and signal processing

Apply entropy, information gain, coding concepts, filtering, and signal analysis to decide which additional observation may reduce ambiguity, analyze supported audio/visual signals, reduce redundant computation, and evaluate information loss in OCR/compression/features.

Information gain is a reason to request or compute another observation, not permission to collect sensitive content. Respect local processing and data minimization.

### 8. Control theory and feedback

Model interaction as a feedback system: observe current state, estimate it with freshness/uncertainty, select a bounded control action, observe again, compare actual and desired postconditions, then stop/recover/ask when deviation is unsafe.

Use feedback only when relevant state is observable. Avoid uncontrolled repeated actions, oscillating retries, and accumulation across stale contexts. Include rate limits, deadbands, timeout bounds, and safe stop states.

### 9. Formal methods and verification

Where complexity and risk justify it, use design by contract, executable invariants, property-based and metamorphic test design, model checking for critical state machines, static analysis, type-level constraints, proof obligations, and differential testing against trusted references.

A passing test is evidence for its tested scope, not proof of universal correctness. State coverage and assumptions.

### 10. Algorithms and computational complexity

For each important algorithm, document time/space complexity, worst-case behavior, input-size and recursion/iteration bounds, concurrency/contention assumptions, allocation behavior, cancellation points, and degradation under resource pressure.

Prefer predictable bounded algorithms for on-device real-time interaction. Measure on representative devices/workloads before claiming performance improvements.

## SAHAB mathematical architecture

Keep responsibilities separated and integrate with existing modules rather than creating duplicate engines.

1. Evidence/context: typed observations, provenance, timestamps, freshness, and uncertainty.
2. Representation: normalized intents, UI states, target identities, units, and task graphs.
3. Deterministic computation: arithmetic, parsing, dimensional analysis, state transitions, and exact policy predicates.
4. Inference: probabilistic estimates and candidate ranking with calibration metadata and abstention.
5. Planning: bounded graph search and constrained optimization over eligible actions.
6. Policy/authorization: independent hard safety gates, permissions, explicit user intent, and confirmation requirements.
7. Execution: existing Android interaction mechanisms under single-concurrency mutation ownership and verified target identity.
8. Verification: fresh postcondition observation, outcome classification, and safe recovery.
9. Evaluation: privacy-preserving aggregate metrics, regression analysis, and reproducible offline evaluation.

Do not bypass existing ownership, target-identity, transaction, or approval boundaries. The mathematical layer is advisory until a separate policy component authorizes an action.

## Decision contract

Every non-trivial decision should be explainable in a compact record containing, where applicable: goal and eligible action set; evidence references and freshness; preconditions and hard constraints; algorithm/version; objective/cost definition and parameters; uncertainty/calibration status and abstention reason; selected candidate and rejected-candidate reason codes; required approval state; expected postcondition and verification method.

Do not include raw screen text, message bodies, transcripts, screenshots, passwords, OTPs, contact details, or other private content in this record.

## Safety model for Android interaction

- OCR, accessibility labels, image similarity, speech transcripts, model output, and network responses are untrusted observations.
- Candidate scores can prioritize inspection but cannot establish target identity on their own.
- Verify package, window, view/semantic identity, bounds, generation/freshness, and relevant context using the existing SAHAB target model.
- Unknown or sensitive fields, passwords, PINs, OTPs, payment data, and ambiguous targets remain fail-closed.
- Consequential actions such as sending, deleting, purchasing, sharing, or submitting require applicable explicit user intent and confirmation policy.
- Never repeat a non-idempotent action because a response was delayed or a postcondition is ambiguous.
- A successful Android API call is not equivalent to a verified user goal.
- If observations conflict or become stale, invalidate the plan and re-observe; do not reuse old coordinates or confidence values.

## Evaluation and measurable quality

Create task-specific datasets and protocols without collecting private user content. Use synthetic, public, consented, or safely redacted fixtures.

| Area | Measures |
|---|---|
| Arithmetic | Exact-match rate, domain-error detection, dimensional consistency |
| OCR/speech candidates | Precision, recall, false-positive rate, calibration error |
| Target selection | Correct-target rate, ambiguity/abstention rate, stale-target rejection |
| Planning | Goal completion, invalid-plan rate, cost, bounded-search exhaustion |
| Execution | Verified-success rate, ambiguous outcomes, duplicate-action rate |
| Recovery | Safe-stop rate, recovery success, unsafe retry rate |
| Performance | p50/p95 latency, memory, CPU, allocations, timeout rate |
| Reliability | Failure rate by scenario, regression rate, reproducibility |

Report denominators, sample sizes, confidence intervals where appropriate, dataset provenance, and known limitations. Never report only a headline percentage.

## Progressive implementation roadmap

### Phase A — Mathematical foundations
- Inventory existing arithmetic, unit conversion, academic knowledge, ranking, task planning, and verification code.
- Document current contracts, numeric types, assumptions, unsupported domains, and duplicate responsibilities.
- Establish shared terminology for evidence, confidence, uncertainty, risk, cost, and verified outcomes.
- Do not replace working modules before comparative evidence exists.

### Phase B — Deterministic correctness
- Strengthen parsing, numeric safety, dimensional analysis, state transitions, and invariant checks.
- Define explicit error types and boundary behavior.
- Add reference examples and test specifications; executing tests remains subject to repository approval rules.

### Phase C — Uncertainty and perception
- Establish calibrated evaluation for OCR, speech, and visual candidate ranking.
- Add freshness-aware evidence and explicit abstention.
- Compare simple baselines before introducing complex models.

### Phase D — Graph planning and constrained optimization
- Formalize task graphs, preconditions, costs, and hard constraints.
- Add bounded path search and safe replanning.
- Keep authorization independent from ranking and optimization.

### Phase E — Feedback and verification
- Model observe-act-observe loops and postcondition contracts.
- Add safe cancellation, timeouts, idempotency classification, and ambiguity handling.
- Evaluate duplicate-action and false-success rates.

### Phase F — Formal assurance and continuous evaluation
- Apply property-based, metamorphic, model-based, and differential evaluation where appropriate.
- Track performance and reliability across representative scenarios.
- Require evidence before raising capability claims or changing safety thresholds.

## Required engineering workflow

- Inspect current main, repository instructions, relevant implementation, callers, tests, and documentation before proposing code changes.
- Reuse existing SAHAB modules and contracts; do not create parallel calculators, planners, confidence engines, or policy layers without a demonstrated gap.
- Work directly on main only. Never create feature/fix branches or pull requests for routine work.
- Do not run builds, tests, lint, APK generation, device tests, or GitHub Actions without explicit user approval for the specific checks.
- Do not add dependencies merely to make a design appear sophisticated. State the capability gap, alternatives, maintenance/platform impact, and licensing before proposing one.
- Document algorithms, equations, assumptions, units, numeric ranges, complexity, failure modes, and evaluation evidence.
- Report all discovered errors and warnings. Separate implemented, statically reviewed, tested, and device-verified claims.
- Treat this skill as guidance, not permission to collect data, change scope, access private content, or execute device actions.

## Definition of done

A mathematical capability is not complete merely because an equation or algorithm has been added. Completion requires:
1. A clearly scoped problem and evidence-backed requirements.
2. A defined mathematical model with assumptions, units, constraints, and error bounds.
3. A bounded implementation integrated into the existing architecture.
4. Explicit failure, uncertainty, and abstention behavior.
5. An independent safety/authorization boundary where actions are involved.
6. Reproducible evaluation with suitable baselines and disclosed limitations.
7. Updated documentation and verification status.
