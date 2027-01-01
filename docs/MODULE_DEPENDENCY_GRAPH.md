# SAHAB Module and Dependency Graph

**Baseline date:** 2027-01-01  
**Gradle modules observed:** one (`:app`).

## Current Gradle graph

```mermaid
flowchart TB
    APP[":app — Android application"]
    CORE["Core Kotlin packages"]
    PLATFORM["Android platform adapters"]
    ENGINES["Planning / perception / execution / verification"]
    INTEGRATIONS["OCR / inference / retrieval adapters"]
    APP --> CORE
    APP --> PLATFORM
    APP --> ENGINES
    APP --> INTEGRATIONS
```

This diagram represents logical package groupings inside the existing app module, not separately compiled Gradle modules. The current settings file includes only `:app`.

## Proposed logical dependency direction

```mermaid
flowchart TB
    UI["App entry points / UI"]
    CORE["Core contracts, identity, context, policy, routing"]
    PLAN["Planning and orchestration"]
    EXEC["Execution contracts"]
    PLATFORM["Android platform implementations"]
    ADAPTER["External integration adapters"]
    PERCEPTION["Perception engines"]
    VERIFY["Verification and recovery"]
    INFRA["Infrastructure primitives"]
    SOURCES["third_party source snapshots"]
    UI --> CORE
    CORE --> PLAN
    PLAN --> EXEC
    EXEC --> PLATFORM
    ADAPTER --> CORE
    PERCEPTION --> CORE
    VERIFY --> CORE
    VERIFY --> INFRA
    PLATFORM --> CORE
    SOURCES -. "source evidence only; no runtime dependency" .-> ADAPTER
```

## Enforced direction rules

- Core contracts do not import Android framework, UI or provider-specific classes.
- Platform implementations depend on core contracts; core never imports platform implementations.
- Adapters implement core contracts and cannot dispatch Android actions directly.
- Planning does not import Accessibility dispatch or UI classes.
- Perception emits immutable evidence and candidates, not executable commands.
- Verification consumes typed receipts/evidence and does not depend on planners or dispatchers.
- Recovery consumes journal and verification outcomes and cannot blindly replay unknown side effects.
- `third_party/` is not a production dependency source. Only explicitly adapted, licensed and tested code may enter the runtime.
- Cycles are forbidden. If a cycle is discovered, define a narrow owner-side interface and document the migration.

## Known evidence and gaps

- `settings.gradle.kts` currently includes only `:app`.
- 236 Kotlin files were observed under `app/src/main/java`.
- The app subtree has 383 tree entries; its source and test ownership needs a complete component map.
- No full import graph or resolved Gradle dependency graph has been generated in this pass.
- The generic device sequence planner/runner and the voice task executor are separate owners today. Their relationship must be established by a complete call-site scan, not by class names.

**Status:** Initial logical graph only; no Gradle module extraction is approved.