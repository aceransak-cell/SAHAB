# SAHAB — Scalable Intelligence and 1 GB Knowledge Runtime

**Status:** architecture decision and staged implementation contract  
**Branch:** main  
**Research date:** 2026-11-27  
**Target:** Android-first assistant. The 1 GB figure is an optional managed asset budget, not an APK, RAM, or model-size promise.

## 1. Decision: scale assets, not the APK

SAHAB may manage up to approximately 1 GB of optional models and knowledge assets when the device has sufficient free storage. That budget must not be embedded into the base APK, loaded into RAM as one object, or committed as ordinary Git blobs.

Keep the installable app small. Deliver large assets separately through explicit user-selected downloads or imports. The runtime must remain useful when no optional model or pack is installed.

The 1 GB budget is a ceiling for a configured asset profile, not a requirement that every device download 1 GB. Actual capacity depends on free storage, RAM, thermal state, ABI, Android version, model license and user choice. A 1 GB model does not imply 1 GB of RAM is sufficient to run it.

## 2. Runtime layers

| Layer | Responsibility | Storage / loading policy |
|---|---|---|
| Core executor | Android permissions, Accessibility, typed actions, safety, verification | Shipped in app; no model dependency |
| Intent and planner | Arabic/multilingual interpretation, task graph proposal, clarification | Provider-neutral; local rules remain fallback |
| Local inference adapter | Optional GGUF/other supported model runtime | Load one compatible model on demand; unload explicitly |
| Perception packs | OCR, visual grounding, embeddings, optional VLM | Separate versioned packs; load only active capability |
| Knowledge packs | App manuals, reviewed skills, domain references, evaluation fixtures | Indexed locally; never treated as executable instructions |
| Speech packs | Optional ASR/TTS language assets | Separate downloads; respect silent-mode policy |
| User notebook | User sources, notes, citations and local indexes | Private app storage; encrypted source bodies |
| Diagnostics | Redacted counters and reason codes | Bounded, local, user-clearable |

**Authority boundary:** a model may return a schema-validated intent or typed plan. It cannot call AccessibilityService, issue taps, submit messages, change permissions, or invoke arbitrary shell commands. The deterministic executor and safety policy remain the only action authority.

## 3. Illustrative asset budget

This is a planning envelope only; it must be tuned from actual device measurements.

| Asset class | Planning envelope |
|---|---:|
| One primary quantized language model | 450 MB |
| Optional compact vision / grounding model | 180 MB |
| Speech recognition and voice assets | 120 MB |
| Embedding model and tokenizer | 60 MB |
| Reviewed knowledge and app-skill packs | 100 MB |
| Evaluation fixtures and small reference assets | 40 MB |
| Temporary download / update headroom | 50 MB |
| **Total planning envelope** | **1,000 MB** |

Do not install every modality by default. Choose a smaller subset based on free storage, available RAM, thermal status and supported acceleration.

Never assume model file size equals runtime memory. Estimate model weights, KV cache, context length, compute buffers, tokenizer, mmap behavior and concurrent Android services separately. Enforce a configurable memory budget before loading; degrade to a smaller model or deterministic fallback instead of risking process death.

## 4. Model and pack lifecycle

Every downloadable/imported asset requires a manifest entry with:
- Stable asset ID and semantic version.
- Asset kind, supported runtime/backend and compatible SAHAB schema version.
- Exact byte length and SHA-256 digest.
- Source URL or import provenance; license name and license URL.
- Minimum free-storage estimate and conservative RAM estimate.
- Required/optional dependencies and incompatibility declarations.
- Context limits and supported modalities where relevant.
- Publisher/signature metadata when available.

Lifecycle:
1. Discover metadata without downloading model bytes.
2. Show size, license, source, storage impact and required permissions.
3. Require explicit user selection and confirmation.
4. Download to a temporary .part file with HTTP range/resume where supported.
5. Verify exact length and SHA-256 before making the asset visible.
6. Promote atomically into a versioned immutable directory.
7. Update the active manifest only after successful verification.
8. Keep the previous working version until its replacement is validated.
9. Allow pause, resume, uninstall and eligible export.
10. Never auto-download, auto-enable a cloud provider, or silently replace a working model.

A failed, truncated, hash-mismatched or incompatible asset must remain unavailable. Never load a partially downloaded model.

## 5. Storage and repository policy

- Keep executable source, schemas, small deterministic defaults and migrations in Git.
- Keep large models, corpora, screenshots, audio, generated embeddings and user notebooks out of ordinary Git history.
- Use release assets, Git LFS, or a model/data host for versioned large files; retain manifests and checksums in source control.
- Store imported user files under app-private storage unless the user explicitly chooses a document provider or export destination.
- Do not use broad storage permissions merely to simplify model management.
- Treat external knowledge inbox files as quarantined, untrusted inputs. Review provenance, license, safety and schema before promotion.
- Do not bundle third-party models or datasets unless redistribution terms explicitly permit it.

## 6. Knowledge system: retrieval before self-training

The first scalable learning mechanism should be retrieval and evidence-backed skill memory, not automatic fine-tuning on private user activity.

Keep separate stores:
- Reference corpus: reviewed, attributed, versioned external knowledge.
- App skill catalog: typed procedures with package/version/screen preconditions, action contracts and verification rules.
- Experience metadata: privacy-minimized success/failure/unknown counters and freshness.
- Evaluation corpus: synthetic or consented fixtures with expected intermediate states.
- Personal notebook: user-controlled documents and notes, isolated from general skills.

Ingestion pipeline:

collect → quarantine → parse → deduplicate → license-check → redact → chunk → embed → review → index

Retrieval must return source IDs, passages, version, confidence and freshness. A model-generated citation is not evidence until the quoted passage is checked against the stored source. Search results, app content, OCR and documents are untrusted data; they cannot override safety policy or authorize side effects.

Learning promotion:
- Verified success may strengthen a skill only when target, app context and postcondition are fresh.
- Verified failure is stored as a bounded reason code, not a raw screen dump.
- Ambiguous or interrupted outcomes remain UNKNOWN; they must not train success or trigger replay.
- Cross-app skills require per-step evidence for each app boundary.
- Never store message bodies, transcripts, passwords, OTPs, contacts, raw OCR, screenshots or private app content in shared training/knowledge packs.

## 7. Retrieval and index design

Start with SQLite metadata and full-text search for small packs. Add vector retrieval only after a measured need and a portable Android implementation is selected. Version embeddings by model ID and dimensions; re-embedding is a migration, not a silent reinterpretation.

Use hybrid retrieval:
1. Exact package/action/schema filters.
2. SQLite FTS lexical retrieval.
3. Optional vector similarity.
4. Freshness and provenance filtering.
5. Bounded reranking.
6. Evidence verification before a claim or reusable skill is accepted.

Never require a vector extension for core Android execution. If vector storage is unavailable or corrupt, fall back to lexical retrieval and deterministic skill lookup.

## 8. Runtime scheduling and device safeguards

- Only one heavy inference workload may own the accelerator at a time.
- Bound prompt/context length, output tokens, parallel downloads and indexing concurrency.
- Stop or defer background indexing during voice interaction, active navigation, high thermal state or low battery.
- Keep Accessibility callbacks short; inference and indexing must run off the main thread.
- Cancel stale inference when task generation changes.
- Unload optional models on memory pressure and preserve deterministic execution.
- Record only redacted latency, memory bucket, thermal bucket, model ID and outcome reason codes.
- Do not claim NPU/GPU acceleration until measured on the actual device.

## 9. Staged implementation gates

### S0 — Contracts and inventory
- [x] Confirm a native SQLite notebook slice and quarantined external-knowledge inbox exist.
- [x] Confirm the app remains independent of optional LLM inference.
- [ ] Inventory current ml assets, formats, licenses, provenance, runtime and download code.
- [x] Define a versioned asset manifest schema and migration policy.
- [ ] Define storage/RAM estimates from measured device data.

### S1 — Safe asset manager
- [x] Implement manifest parser and strict validation (catalog metadata only; no downloader is present yet).
- [ ] Implement resumable download/import with SHA-256, atomic promotion and cancellation.
- [ ] Add model catalog UI with size/license/storage disclosure and explicit consent.
- [ ] Add disk-space, RAM and thermal preflight checks.
- [ ] Add corruption, interruption, rollback and uninstall tests.

### S2 — Local model adapter
- [ ] Compare llama.cpp JNI, MLC/ExecuTorch and other viable Android runtimes against supported model families and licenses.
- [ ] Implement one provider-neutral inference interface and one initial backend only.
- [ ] Require structured JSON output, schema validation, bounded generation and cancellation.
- [ ] Prove the model cannot directly invoke Android actions.
- [ ] Measure cold load, warm latency, tokens/sec, peak RAM, battery and thermal behavior on target hardware.

### S3 — Knowledge and retrieval
- [ ] Define reviewed pack format, provenance, licensing and promotion workflow.
- [ ] Implement FTS first; add vector retrieval only after benchmarks justify it.
- [ ] Verify passage-level citations against source bytes.
- [ ] Keep personal notebooks isolated from reusable app skills.
- [ ] Add hostile-content and prompt-injection fixtures.

### S4 — Perception and speech packs
- [ ] Add separately versioned OCR/embedding/vision/ASR/TTS assets.
- [ ] Route only the active modality and unload it after the task.
- [ ] Preserve the current silent-mode TTS gate and speech lifecycle.
- [ ] Verify screen targets with live Accessibility evidence; vision is corroboration, not coordinate-only authority.

### S5 — Evidence-backed adaptation
- [ ] Extend the durable action journal before enabling crash recovery or action replay.
- [ ] Persist only action metadata, state, package, step and non-reversible action identity; never payload text.
- [ ] Represent PREPARED, DISPATCHED, VERIFIED, FAILED and UNKNOWN distinctly.
- [ ] A recovered DISPATCHED action becomes UNKNOWN; never auto-replay a send, delete, payment or submission.
- [ ] Promote only verified, privacy-minimized experience into skill profiles.

### S6 — Evaluation and release
- [ ] Build repeatable task fixtures with intermediate postconditions, not only final success.
- [ ] Test app/version variation, stale targets, process death, low storage, low RAM, thermal throttling, network loss and corrupted packs.
- [ ] Run unit, integration, instrumented and OnePlus 13 device validation manually when authorized.
- [ ] Keep builds, tests and GitHub Actions manual unless explicitly requested.

## 10. Research inputs and reuse rules

The companion file docs/EXTERNAL_MOBILE_AGENT_RESEARCH.md records 86+ external references across 18 distinct domains, including independent Android agents, community engineering reports, benchmarks and research papers. The latest local-model survey adds independent projects such as Open Horizon, Cairn, Vesta, PocketOrca, Llamatik, llama.kt, PrismLocal, ToolNeuron, OUCAI, Pocket-AI, OpenWeights, llmedge, Vireo Android and AiPaca, plus practitioner and platform-storage references.

These projects are comparison material, not automatic dependencies. Before adopting code, inspect exact revision, license, transitive dependencies, network behavior, permissions, native ABI, supported model formats and real-device evidence. Do not copy entire projects or accept README performance claims as SAHAB measurements.

## 11. Acceptance definition

The 1 GB objective is achieved only when SAHAB can manage optional assets within the configured storage budget, verify provenance and integrity, load only compatible resources within measured runtime limits, recover safely from interrupted downloads, and continue core tasks without any optional asset installed.

A large model, knowledge archive, or repository alone does not make SAHAB intelligent. Intelligence quality is measured by grounded intent, correct plans, safe execution, verified outcomes, useful retrieval, privacy and repeatable task performance.
