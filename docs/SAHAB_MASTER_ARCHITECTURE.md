# SAHAB — Master Integration Architecture 2.0

**Status:** Active architecture baseline; implementation is gated by source evidence and acceptance checks.  
**Branch:** `main` only.  
**Current baseline before this document set:** `03b37cc977fceb5c0628d94e02b417fd4c7a1d11`.

## Mission

Build one reliable, privacy-preserving Android interaction engine from the existing SAHAB product and selected capabilities from 29 preserved source repositories. The target is not a pile of imported libraries: SAHAB owns task semantics, authority, lifecycle, evidence and user-visible outcomes.

## Three-layer source model

1. **Original Sources:** preserved under `third_party/`; never treated as runtime dependencies merely because they are present.
2. **Integration Layer:** SAHAB-owned adapters and compatibility policies implementing stable contracts. Upstream code must be read, pinned, licensed and justified before adaptation.
3. **SAHAB Native Core:** one owner per responsibility, with no direct dependency on source repositories or provider-specific types.

## Runtime planes

- **Control plane:** intent interpretation, task routing, policy, session, planning and dependency graph validation.
- **Perception and knowledge plane:** immutable screen snapshots, Accessibility/OCR/visual fusion, retrieval and optional local/remote AI proposals.
- **Execution plane:** one authorized Android dispatch boundary, mutation lease and platform adapters.
- **Reliability plane:** evidence collection, action-specific postcondition verification, durable status/journal, bounded recovery and privacy-safe diagnostics.

## Authority invariant

AI and retrieval can propose or explain. Planner can produce typed plans. Policy authorizes. Perception supplies evidence. Executor dispatches only approved typed actions. Verifier classifies fresh evidence. Recovery never blindly replays an unknown or non-idempotent side effect.

## Current implementation anchors

- Intent: `SahabBrain.kt` (not a separate `SahabIntentInterpreter` file in the current tree).
- Agent contracts/routing: `SahabAgentContracts.kt`, `SahabAgentOrchestrator.kt`, `SahabAgentRuntimeCore.kt`.
- Task planning/execution: `SahabTaskPlanner.kt`, `VoiceTaskPlanExecutor.kt`, `VoiceTaskStepRunner.kt`.
- Device execution: `SahabDeviceAgent.kt` and the existing Accessibility service.
- Perception: `ScreenSemanticSnapshot.kt`, `ScreenPerceptionFusion.kt` and existing OCR/visual policies.
- Verification: `VoiceTaskActionVerifier.kt`, `ActionPostconditionContractPolicy.kt` and action-specific Accessibility policies.
- Learning: `SkillLearningPolicy.kt` and existing persistence owners.

See `ARCHITECTURE_RULES.md` for ownership, dependency direction, authority, failure containment and extraction rules. See `BASELINE_SNAPSHOT.md` for the verified repository/configuration baseline and `SOURCE_INVENTORY.md` for the 29 imported sources.

## Delivery sequence

00 Baseline & Repository Integrity → 01 Source Intelligence → 02 Architecture Governance → 03 Dependency & Conflict Engineering → 04 Unified Contracts → 05 Perception → 06 Planning → 07 Execution → 08 Verification & Recovery → 09 AI Runtime → 10 Knowledge & Memory → 11 Android Compatibility → 12 Integration & Optimization → 13 Stability Qualification → 14 Legal & Public Release.

Each phase must pass its gate before dependent implementation advances. The repository currently has one Gradle module, `:app`; proposed folders are logical boundaries and are not an instruction to create modules prematurely.

## Initial decisions

- Preserve the existing Android application; no parallel agent runtime is introduced.
- Do not transplant external action loops or give model output execution authority.
- Do not introduce multiple implementations of OCR, inference, planning or execution without evidence and a single-owner migration decision.
- Do not remove existing owners before caller/test migration and replacement qualification.
- Keep external integrations optional and failure-isolated.
- All changes go directly to `main`; no feature branches or PRs.
- Builds, tests, lint, APK creation, Actions, device checks and release activity remain manual and require explicit authorization.

## Current qualification status

The architecture and source inventory documents are being established. No build, test, lint, APK, Actions or device validation is claimed. No component is marked VERIFIED, QUALIFIED or RELEASED by this architecture document.