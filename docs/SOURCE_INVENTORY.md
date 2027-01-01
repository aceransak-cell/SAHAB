# SAHAB Source Inventory

**Snapshot date:** 2027-01-01  
**Repository baseline:** `03b37cc977fceb5c0628d94e02b417fd4c7a1d11`  
**Integration branch:** `main`  
**Configured upstream sources:** 29  
**Observed first-level `third_party/` trees:** 29

## Inventory rules

- An imported directory is a preserved source snapshot, not an approved runtime dependency.
- `IMPORTED` means the source directory is present in SAHAB; it does not mean the code has been reviewed, built, tested, licensed for redistribution, or integrated.
- `SOURCE_REVIEWED` is assigned only when the exact relevant implementation files have been read and a decision is documented.
- `ADAPTED`, `INTEGRATED`, `VERIFIED`, `QUALIFIED` and `RELEASED` are separate states and must never be inferred from import status.
- Before adapting a source, record its exact upstream URL, pinned commit, license files, relevant source paths, transitive/native dependencies, data/model rights, SAHAB counterpart, proposed adapter boundary and rejection rationale for unsafe or redundant code.
- The authoritative import configuration lives in `.github/workflows/import-external-sources.yml` and defines 29 upstream repositories. All 29 per-source provenance notes are present under `metadata/imported-sources/`. The aggregate `metadata/imported-sources.csv` has now been created from those notes and reconciled against the workflow's 29 source IDs and repository strings; the comparison reports zero mismatches. See `THIRD_PARTY_PROVENANCE.md` and `THIRD_PARTY_LICENSES.md`.

## Configured source repositories

| # | SAHAB path | Upstream repository | Main evaluation area | Current status |
|---:|---|---|---|---|
| 1 | `third_party/mobile-use` | `MadeAgents/mobile-use` | Mobile agent planning, ReAct loop, environment/action boundary | SOURCE_REVIEWED — selected agent, base, hierarchical and environment implementation files compared with SAHAB; do not transplant unsafe action execution |
| 2 | `third_party/mobile-agent` | `X-PLUG/MobileAgent` | Multimodal mobile-agent planning and interaction research | IMPORTED — source review pending |
| 3 | `third_party/mobi-agent` | `IPADS-SAI/MobiAgent` | Mobile UI agent, AV-DAG and verification concepts | SOURCE_REVIEWED — selected AV-DAG and Android Accessibility files compared with SAHAB; no service transplant |
| 4 | `third_party/android-ui-analyser` | `The-Wordlab/Android-UI-Analyser` | Android UI hierarchy and visual analysis | IMPORTED — source review pending |
| 5 | `third_party/droidbot` | `honeynet/DroidBot` | Android UI exploration and test generation | IMPORTED — source review pending |
| 6 | `third_party/droidline` | `KnifeLemon/Droidline` | Android interaction automation | IMPORTED — source review pending |
| 7 | `third_party/paddleocr` | `PaddlePaddle/PaddleOCR` | OCR, document parsing, model/runtime options | IMPORTED — source review pending; framework presence is not an Android integration decision |
| 8 | `third_party/light-ocr` | `Magnificent-steiner0/light-ocr` | OCR implementation and lightweight inference | IMPORTED — source review pending |
| 9 | `third_party/aperture` | `agentsmith-lab/aperture` | Agent perception/automation research | IMPORTED — source review pending |
| 10 | `third_party/opencv` | `opencv/opencv` | Image preprocessing and computer vision | IMPORTED — source review pending; no dependency approval |
| 11 | `third_party/sherpa-onnx` | `k2-fsa/sherpa-onnx` | Speech/audio inference runtime | IMPORTED — source review pending; current SAHAB speech guardrail prohibits adding a third-party speech engine |
| 12 | `third_party/jarvis` | `judejulius/jarvis` | Assistant architecture and agent workflows | IMPORTED — source review pending |
| 13 | `third_party/local-assistant` | `smoluu/LocalAssistant` | Local assistant and inference integration | IMPORTED — source review pending |
| 14 | `third_party/takeout-assistant` | `takeoutfm/takeout_assistant` | Assistant/task workflows | IMPORTED — source review pending |
| 15 | `third_party/smartscan-android-lib` | `smartscanapp/smartscan-android-lib` | Android scanning/OCR integration | IMPORTED — source review pending |
| 16 | `third_party/langindex` | `vishalcs106/langindex` | Language indexing and retrieval | IMPORTED — source review pending |
| 17 | `third_party/semantic-search-app` | `joker4002/SemanticSearchAPP` | Semantic retrieval and search | IMPORTED — source review pending |
| 18 | `third_party/offline-rag-android` | `nicolas-raoul/offline-rag-android` | Offline retrieval-augmented generation | IMPORTED — source review pending |
| 19 | `third_party/conductor` | `conductor-oss/conductor` | Workflow orchestration and task state | IMPORTED — source review pending |
| 20 | `third_party/suspendo` | `suspendo-dev/suspendo` | Agent/workflow infrastructure | IMPORTED — source review pending |
| 21 | `third_party/openwop` | `openwop/openwop` | Agent/tool orchestration | IMPORTED — source review pending |
| 22 | `third_party/orion` | `GtechGovind/orion` | Assistant/agent runtime | IMPORTED — source review pending |
| 23 | `third_party/dapr-agents` | `dapr/dapr-agents` | Distributed agent/workflow patterns | IMPORTED — source review pending |
| 24 | `third_party/llama.cpp` | `ggml-org/llama.cpp` | Optional local LLM inference runtime | IMPORTED — source review pending; model/runtime compatibility and resource budgets required |
| 25 | `third_party/mlc-llm` | `mlc-ai/mlc-llm` | Optional local LLM inference runtime | IMPORTED — source review pending; do not combine runtimes without a measured decision |
| 26 | `third_party/android-llm-standalone` | `Antonius74/android-llm-standalone` | Android local LLM application patterns | IMPORTED — source review pending |
| 27 | `third_party/android-world` | `google-research/android_world` | Android agent evaluation and benchmark harness | IMPORTED — source review pending; evaluation-only unless a specific safe adapter is justified |
| 28 | `third_party/appium-uiautomator2-driver` | `appium/appium-uiautomator2-driver` | External Android UI test infrastructure | IMPORTED — source review pending; not an app runtime dependency |
| 29 | `third_party/droidagent` | `coinse/droidagent` | Mobile agent research and automation | IMPORTED — source review pending |

## Initial source decisions

### Reviewed implementation evidence

The 2027-01-01 external-agent evaluation read and compared these upstream implementation files:

- mobile-use: `mobile_use/agents/agent_react.py`, `mobile_use/agents/base.py`, `mobile_use/agents/hierarchical_agent.py`, `mobile_use/environment/mobile_environ.py`, `mobile_use/schema/schema.py`.
- mobi-agent: `MobiFlow/avdag/verifier.py`, `MobiFlow/avdag/dag.py`, `MobiFlow/avdag/conditions.py`, `MobiFlow/avdag/types.py`, and the Android `MyAccessibilityService.java`.

The resulting decisions are recorded in `docs/EXTERNAL_AGENT_SOURCE_EVALUATION_2027-01-01.md`. These decisions are narrow: they apply to the inspected files and do not claim that every file in either repository was reviewed.

### Existing SAHAB responsibilities that must be checked before importing more code

- OCR: existing Tesseract4Android, ML Kit and fused OCR path.
- Screen perception: existing Accessibility snapshot, semantic screen model, OCR fusion, ONNX model and target ranking policies.
- Device execution: existing Accessibility service and `SahabDeviceAgent`.
- Task planning/execution: existing `SahabTaskPlanner`, `VoiceTaskPlanExecutor`, `VoiceTaskStepRunner`, and device-sequence helper classes.
- Verification: existing action-specific postcondition contracts and `VoiceTaskActionVerifier`.
- Local inference: existing ONNX Runtime; llama.cpp and MLC-LLM remain competing optional runtime candidates, not simultaneous defaults.
- Speech: Android system SpeechRecognizer/TextToSpeech remain the current default under repository guardrails.
- Test automation: Appium/UIAutomator2 and AndroidWorld are evaluation infrastructure, not production APK dependencies.

## Work remaining to close Source Intelligence (G1)

1. Read each per-source provenance note and reconcile all 29 upstream URLs, exact source commits, import methods and license declarations.
2. Inspect each upstream root license and all relevant nested/native/model/data license files. Do not rely on GitHub repository metadata alone.
3. For each of the 29 sources, select representative implementation files that overlap a real SAHAB responsibility and read their actual contents; record source file paths and findings.
4. Compare those source files with the current SAHAB owner and callers. Record keep/adapt/reject decisions and why.
5. Identify duplicate responsibilities, unsafe execution patterns, Android/Gradle/Kotlin/API incompatibilities and transitive/native dependency risks.
6. Generate `SOURCE_CODE_MAPPING.md`, `THIRD_PARTY_PROVENANCE.md`, and the first version of `THIRD_PARTY_LICENSES.md` from evidence, not guesses.

**G1 status: PARTIAL — all 29 configured source roots are inventoried; only the selected mobile-use and mobi-agent implementation files listed above have an explicit completed source comparison in the current architecture pass.**
