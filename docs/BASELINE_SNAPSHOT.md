# SAHAB Baseline Snapshot

**Snapshot date:** 2027-01-01  
**Branch:** `main`  
**Baseline commit:** `03b37cc977fceb5c0628d94e02b417fd4c7a1d11`  
**Parent:** `7e721afdfb32d1d759b4b38b1751af04553e23ed`  
**Repository:** https://github.com/aceransak-cell/SAHAB

## 1. Repository integrity

- Default branch is `main`; the branch is currently unprotected according to the GitHub branch metadata observed for this snapshot.
- The baseline commit is the current branch head observed before this document was created.
- The repository is public and has no repository-level license declared in GitHub metadata. Do not infer permission to relicense or redistribute SAHAB code from public visibility.
- The root tree contains the Android application, documentation, ML assets, metadata, scripts/configuration and `third_party/` source snapshots.
- The `third_party/` directory currently contains 29 first-level source directories. Their presence does not mean they are runtime dependencies or approved for production reuse.
- The recursive repository tree endpoint reported truncation at 47,712 entries. The app subtree was separately enumerated without truncation.

## 2. Android project baseline

| Item | Observed value |
|---|---|
| Root project | `SAHAB` |
| Gradle modules | `:app` only |
| Android namespace / application ID | `com.sahab.assistant` |
| Kotlin package used by inspected core files | `com.sahab.assistant` |
| Android Gradle Plugin | `8.7.3` |
| Kotlin Android plugin | `2.0.21` |
| compileSdk | `35` |
| minSdk | `26` |
| targetSdk | `35` |
| versionName / versionCode | `0.43.11` / `58` |
| Java source/target and Kotlin JVM target | `17` |
| Gradle repositories | Google, Maven Central, JitPack (dependency resolution only) |

Declared app dependencies observed in `app/build.gradle.kts`:

- AndroidX Core KTX `1.15.0`
- Tesseract4Android `4.9.0`
- Google ML Kit text recognition `19.0.2`
- ONNX Runtime Android `1.19.2`
- AndroidX Media3 Transformer, Effect and Common `1.10.1`
- JUnit `4.13.2` and JSON `20240303` for tests

This is a declaration snapshot, not a resolved dependency graph. Transitive versions, duplicate classes, native ABI contents and runtime use remain to be audited.

## 3. Source-tree observations

- The app subtree contains 383 entries in the Git tree response.
- It contains 236 Kotlin source files under `app/src/main/java`.
- The app has an existing `src/test` suite with focused policies and component tests; the exact test count is to be generated and recorded during the dependency/source inventory pass.
- The existing project is a single Android application module. The proposed future architecture folders must not be converted into Gradle modules until dependency direction, Android framework coupling, build cost and test isolation justify that split.
- Existing owners already cover agent contracts/orchestration, device actions, sequence planning/running helpers, task planning/execution, screen perception, OCR, postcondition verification, execution status persistence, diagnostics and knowledge/research capabilities.

## 4. Initial execution-path inspection

The following files were read at this baseline:

- `SahabAgentContracts.kt`
- `SahabAgentOrchestrator.kt`
- `SahabDeviceAgent.kt`
- `SahabDeviceSequencePlanner.kt`
- `SahabDeviceSequenceRunner.kt`
- `SahabTaskPlanner.kt`
- `VoiceTaskPlanExecutor.kt`
- `VoiceTaskStepRunner.kt`
- `SahabDeviceAgentTest.kt`
- `SahabTaskPlannerTest.kt`
- `SahabAgentSequencePolicyTest.kt`

Initial findings:

1. `SahabDeviceAgent` owns one explicitly parsed device action and delegates dispatch to existing verified Accessibility entry points. It checks foreground package, modal state, screen signature, interaction generation and window identity before dispatch.
2. `VoiceTaskPlanExecutor` owns a separate multi-action task flow using `SahabTaskPlan`, graph validation, lifecycle management, step checkpoints, duplicate-action protection and specialized action handlers.
3. `SahabDeviceSequencePlanner` and `SahabDeviceSequenceRunner` are generic sequencing helpers with unit tests in `SahabAgentSequencePolicyTest.kt`. A repository code-search attempt returned no indexed production call sites. This is not yet a complete proof that no call sites exist; a source-level reference scan is required before any replacement or removal.
4. The recently inspected external-agent evaluation explicitly recommends retaining SAHAB's current authorization and postcondition boundaries and considering a declarative branching planner only if product workflows actually require branching. It rejects transplanting external autonomous action paths.
5. No production component is removed, renamed or replaced by this baseline document.

## 5. Existing repository guardrails and constraints

The following current documents were read:

- `AGENTS.md`
- `CONTRIBUTING.md`
- `docs/ENGINEERING_GUARDRAILS.md`
- `docs/DEVELOPMENT_ROADMAP.md`
- `docs/EXTERNAL_AGENT_SOURCE_EVALUATION_2027-01-01.md`

The roadmap already requires typed plans, separation of planning from Android side effects, fresh evidence, fail-closed behavior, privacy-minimized diagnostics, and evidence-based verification. These requirements remain binding.

The current `AGENTS.md` and `CONTRIBUTING.md` still contain branch/PR workflow text that conflicts with the project owner's explicit current instruction to make SAHAB changes directly on `main` only. This documentation inconsistency is recorded for correction in the Architecture Governance stage; no branch was created.

## 6. Verification limits

- No Gradle build, unit test, lint, APK generation, GitHub Actions workflow, installation or device test was run.
- GitHub repository metadata, branch/head, commit history, selected file contents and app/source directory trees were inspected remotely.
- The root recursive tree was truncated by GitHub; the app subtree and first-level `third_party/` listing were inspected separately.
- Dependency compatibility, full source references, external repository contents, license completeness and runtime behavior are not yet qualified.

## 7. Baseline acceptance

**G0 status: PARTIAL — repository identity and key project configuration are documented.**

G0 remains open until the complete current tree/file inventory, dependency resolution evidence, working-tree cleanliness where a local checkout is available, and complete critical execution call paths have been recorded. No build/test/device success is implied by this snapshot.
