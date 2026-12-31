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

## Advanced mathematical specification — 10/10 target standard

This section raises the skill from a broad capability map to a rigorous mathematical engineering standard. It is a target specification, not a claim that SAHAB already implements or validates every method below. A domain is considered mature only when its model, assumptions, derivations, implementation, and empirical evidence are all reviewable.

### A. Mathematical foundations and proof discipline

For every non-trivial mathematical component:

- Define the objects, domains, codomains, units, parameter ranges, and admissible inputs before defining an algorithm.
- State assumptions explicitly and distinguish axioms, environmental assumptions, empirical estimates, and implementation approximations.
- State the proposition or property being relied upon. Supply a proof, a proof sketch with clearly bounded scope, or an executable proof obligation appropriate to the risk.
- Identify counterexamples and boundary cases; do not generalize a result beyond its hypotheses.
- Distinguish soundness (no invalid result is accepted under stated assumptions), completeness (all valid cases in scope are found), and termination. Do not claim all three without evidence.
- For randomized algorithms, state the probability space, source of randomness, success/failure probability, and reproducibility strategy.
- For learned models, distinguish statistical generalization evidence from mathematical guarantees; empirical accuracy is not a proof of correctness.

Use the lightest rigorous method that fits the risk: algebraic derivation, invariant proof, interval bound, property-based testing, model checking, theorem prover, or independent differential oracle. Avoid decorative formalism.

### B. Core mathematical disciplines to cover

1. **Real analysis and calculus:** limits, continuity, differentiability, integration, convergence, approximation, sensitivity, gradients, Jacobians, Hessians, constrained extrema, and conditions under which local approximations are valid.
2. **Discrete mathematics and logic:** propositional/first-order logic, relations, induction, recurrence relations, combinatorics, graph invariants, automata, and temporal properties.
3. **Linear and multilinear algebra:** vector spaces, rank, conditioning, decompositions, least squares, projections, eigenstructure, singular values, tensor representations where justified, and stable matrix algorithms.
4. **Abstract algebra and number theory:** groups, rings, fields, modular arithmetic, divisibility, exact integer reasoning, and algebraic structures only where they support parsing, symbolic computation, identifiers, or secure protocols.
5. **Probability and measure-aware statistics:** random variables, distributions, conditional probability, dependence, expectation, variance, concentration, estimation, hypothesis testing, Bayesian inference, multiple comparisons, and uncertainty intervals.
6. **Numerical analysis:** floating-point models, forward/backward error, conditioning versus stability, cancellation, truncation/discretization error, iterative convergence, compensated arithmetic, interval arithmetic, and validated numerical results.
7. **Optimization and operations research:** linear, integer, nonlinear, convex, robust, stochastic, and multi-objective optimization; duality, constraint qualification, feasibility, optimality gaps, and termination criteria.
8. **Information theory and signal processing:** entropy, mutual information, coding, sampling, aliasing, filtering, spectral analysis, noise models, and information-loss bounds.
9. **Graph algorithms and planning theory:** shortest paths, flow, matching, scheduling, dependency resolution, heuristic search, admissibility/consistency, and online replanning.
10. **Control and dynamical systems:** state-space models, stability, observability, controllability, feedback, discrete-time systems, bounded disturbances, and safe stopping.
11. **Causal inference and decision science:** causal graphs, confounding, interventions, counterfactual limits, expected utility, value of information, and risk-sensitive decisions. Correlation must never be presented as causation.
12. **Machine learning mathematics:** empirical risk, regularization, generalization, calibration, distribution shift, ranking losses, representation geometry, uncertainty estimation, and evaluation leakage.
13. **Reliability and queueing mathematics:** failure probabilities, fault trees, series/parallel reliability, retry amplification, queue stability, service-time distributions, tail latency, and capacity bounds.
14. **Formal verification and semantics:** contracts, refinement, invariants, temporal logic, state-space exploration, abstraction, equivalence, and proof-carrying evidence where proportionate.

These disciplines are a coverage framework, not a mandate to add all of them to the Android runtime. Use domain-specific modules only where a demonstrated SAHAB requirement benefits from them.

### C. Required model forms for high-impact SAHAB decisions

**1. Evidence and target selection**

Represent each observation as a typed record with source, timestamp, coordinate frame if applicable, provenance, validity interval, and uncertainty. A candidate target score may be used for ordering only; eligibility must be a separate Boolean policy predicate:

`eligible(a,s) = identityVerified(a,s) \land preconditions(a,s) \land policyAllows(a,s) \land approvalSatisfied(a,s)`

If any required term is unknown, stale, or contradictory, eligibility is false. Do not turn a weighted score into authorization.

**2. Numerical computation**

For a computed quantity `y = f(x)`, document the input domain, exact or floating representation, rounding mode, overflow behavior, and an error bound or explicit reason why a bound is unavailable. Where possible, distinguish:
- conditioning of the mathematical problem;
- stability of the chosen algorithm;
- accumulated implementation/rounding error.

Use exact integer/rational/decimal arithmetic when the domain requires exactness. Use interval bounds or conservative tolerances when uncertainty must be propagated. Never hide a failed bound behind a formatted decimal.

**3. Probabilistic confidence**

For every confidence-producing model, define the event being estimated, reference population, label policy, calibration split, and operational threshold. Report calibration and discrimination separately. Include reliability diagrams or equivalent calibration summaries, Brier score/log loss, confidence intervals, subgroup results, and shift/abstention behavior where sample size permits. Do not compare confidence values from different models unless they are calibrated to a compatible event and population.

**4. Planning and optimization**

Formulate a planner as a constrained problem, for example:

`minimize  J(trajectory) = Σ_t [taskCost_t + resourceCost_t + riskCost_t]`

subject to state-transition constraints, hard policy constraints, user-intent constraints, resource/time bounds, and required terminal conditions. Safety and authorization constraints are hard constraints, never finite penalty terms. State whether the solver returns a feasible solution, an optimum, an approximation, or no result; expose optimality gaps and timeout outcomes where available.

**5. Feedback and control**

Use an explicit state-transition model:

`x_(t+1) = F(x_t, u_t, w_t)`

where `x_t` is the estimated state, `u_t` the proposed action, and `w_t` bounded/unmodeled disturbance. Specify observation function, freshness, action delay, uncertainty, invariants, and safe terminal states. A controller must stop when the state is not sufficiently observable or its safety envelope cannot be established.

**6. Causal claims and learning**

Before attributing an outcome to an intervention, specify the causal question, treatment, outcome, confounders, selection mechanism, and identification assumptions. If those assumptions are not defensible, report association only. Prevent train/test contamination by separating users, sessions, devices, or time windows as appropriate; never train on private screen/message content.

### D. Numerical and algorithmic assurance checklist

For every critical calculation or algorithm, review:

- Input validity, dimensional consistency, and domain boundaries.
- Integer overflow, floating overflow/underflow, NaN/infinity, cancellation, and precision loss.
- Worst-case and amortized time/space complexity, recursion depth, and allocation pressure.
- Convergence criteria, termination proof or timeout, and behavior on non-convergence.
- Sensitivity to input perturbation and uncertainty propagation.
- Determinism, reproducibility, concurrency assumptions, and cancellation behavior.
- Adversarial/pathological inputs, malformed structures, and resource-exhaustion limits.
- Independent oracle, reference implementation, or analytically derived expected values.
- Graceful abstention/error semantics; no silent coercion to a plausible answer.

### E. Evidence ladder and validation protocol

Classify every claim with one of these evidence levels:

- **E0 — Concept:** idea or proposed equation only.
- **E1 — Derived:** assumptions and derivation reviewed; no implementation claim.
- **E2 — Implemented:** source implementation exists and has been statically inspected.
- **E3 — Unit/property verified:** specified tests were executed and results inspected.
- **E4 — Comparative:** independent oracle/baseline and representative datasets were used.
- **E5 — Operational:** representative device/workload evaluation, failure analysis, and regression evidence exist.

Never promote an item to a higher level based on documentation alone. Record environment, versions, dataset provenance, sample counts, confidence intervals, exclusions, and known gaps. If a check was not run, say so explicitly.

For evaluation:
- Pre-register the target metric, denominator, success condition, and failure categories.
- Separate development, calibration, validation, and final test data.
- Use paired comparisons where possible and report effect sizes, not only p-values.
- Include baseline algorithms and ablations to show which component contributes value.
- Use confidence intervals and adequate sample sizes; disclose low-powered results.
- Test edge cases, distribution shifts, adversarial inputs, timeouts, and resource pressure.
- Report false-success and unsafe-action rates separately; aggregate success must not conceal safety failures.
- Preserve privacy through synthetic, public, consented, or irreversibly redacted fixtures.

### F. Mathematical component design record

Every significant component must have a concise design record containing:

1. Problem statement and non-goals.
2. Mathematical definitions, assumptions, units, and domain.
3. Derivation, theorem/property, and proof obligation.
4. Algorithm and data structures.
5. Complexity, numerical stability, and error/uncertainty bounds.
6. Preconditions, postconditions, invariants, and failure/abstention behavior.
7. Safety and authorization boundary, if actions are involved.
8. Baselines, datasets, metrics, and evaluation protocol.
9. Evidence level (E0–E5), observed results, and limitations.
10. Versioning and compatibility impact.

### G. 10/10 acceptance rubric

A mathematical capability may be called **10/10 mature** only when all applicable gates pass:

- **Model rigor:** definitions, assumptions, derivations, and validity conditions are explicit.
- **Correctness:** proof obligations or strong independent verification cover the critical properties.
- **Numerical reliability:** conditioning, stability, precision, and error behavior are understood.
- **Algorithmic quality:** complexity and worst-case/resource behavior are bounded and appropriate.
- **Uncertainty quality:** calibration, dependence, shift, and abstention are addressed where relevant.
- **Decision quality:** constraints and objective functions are justified; hard safety constraints are never traded away.
- **Implementation quality:** integrated with existing SAHAB responsibilities without duplicate engines or hidden coupling.
- **Evaluation quality:** representative, reproducible, comparative evidence with disclosed uncertainty and failure modes.
- **Operational quality:** cancellation, timeouts, stale evidence, concurrency, and recovery are handled safely.
- **Scientific honesty:** claims never exceed the evidence level; unknowns and limitations remain visible.

A failed applicable gate means the capability is not 10/10, regardless of how sophisticated the mathematics appears. The rubric rates demonstrated capability, not ambition or document length.

### H. Scope and implementation discipline

- Do not implement advanced mathematics solely to satisfy this document. First establish a real use case and compare against a simpler baseline.
- Do not introduce a general-purpose symbolic algebra, theorem-proving, optimization, or ML dependency without a documented capability gap, platform/resource analysis, license review, and maintenance plan.
- Keep heavyweight experimentation offline or in development tooling when on-device execution is unnecessary.
- Keep runtime decisions deterministic where possible and bounded under Android resource constraints.
- Maintain a clear separation between mathematical recommendation, policy authorization, user confirmation, Android execution, and postcondition verification.
- The skill's 10/10 target does not imply that SAHAB's current mathematical implementation is 10/10. Current implementation maturity must be assessed separately with evidence.
