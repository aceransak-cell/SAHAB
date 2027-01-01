# SAHAB Third-Party Source Provenance Register

**Audit date:** 2027-01-01  
**Branch:** `main`  
**Scope:** 29 imported first-level source snapshots and their recorded upstream revisions.  
**Primary evidence:** one per-source note under `metadata/imported-sources/`; aggregate manifest `metadata/imported-sources.csv`.

## Provenance rules

- The source commit listed here is the upstream revision recorded by the import note, not the current upstream HEAD.
- The aggregate CSV uses the exact source IDs and repository strings expected by the manually dispatched import workflow. Four workflow IDs differ from the directory/note basename: `android-llm`, `appium-uiautomator2`, `offline-rag`, `semantic-search`, and `smartscan-android` are normalized to workflow IDs in the CSV. (Five aliases; their source-note filenames and imported directory names remain unchanged.)
- A source snapshot is not an approved runtime dependency.
- Source code, nested dependencies, models, model weights, APKs, media and other binary assets may have separate rights. The top-level license alone is not sufficient.
- Exact nested source pins must be retained for sources that materialize submodules.

## First-level source register

| Workflow ID | Upstream repository | Recorded upstream commit | SAHAB directory | Provenance note |
|---|---|---|---|---|
| android-llm | Antonius74/android-llm-standalone | `52c69f6cdf1fc73447553bb74f6cc4ee17e813f2` | `third_party/android-llm-standalone` | `metadata/imported-sources/android-llm-standalone.md` |
| android-ui-analyser | The-Wordlab/Android-UI-Analyser | `ad5b6f436ce2964b0ef71fd2bda3b3c7001d1853` | `third_party/android-ui-analyser` | `metadata/imported-sources/android-ui-analyser.md` |
| android-world | google-research/android_world | `2482603679e6e0f021b71885a39cd22fb4676550` | `third_party/android-world` | `metadata/imported-sources/android-world.md` |
| aperture | agentsmith-lab/aperture | `3fc8652e5b4aa65ed7b4e9c9144683ff8c06b353` | `third_party/aperture` | `metadata/imported-sources/aperture.md` |
| appium-uiautomator2 | appium/appium-uiautomator2-driver | `fb6a73686e9fb38a3cc00ce74359250ef2e37db6` | `third_party/appium-uiautomator2-driver` | `metadata/imported-sources/appium-uiautomator2-driver.md` |
| conductor | conductor-oss/conductor | `67aad074bde7159e3d668a609d30258cb6a55029` | `third_party/conductor` | `metadata/imported-sources/conductor.md` |
| dapr-agents | dapr/dapr-agents | `30c5b60e6f8424be2ae6f87a601afe67474b1902` | `third_party/dapr-agents` | `metadata/imported-sources/dapr-agents.md` |
| droidagent | coinse/droidagent | `d893fe6e1eaaf410eade8ed2ab1f829a6f162e0e` | `third_party/droidagent` | `metadata/imported-sources/droidagent.md` |
| droidbot | honeynet/DroidBot | `cc4cc93cc53941ccc188c59ef45ab173e2347113` | `third_party/droidbot` | `metadata/imported-sources/droidbot.md` |
| droidline | KnifeLemon/Droidline | `ef3e66a2cafddfef7dc749c3585a9227ea7c29c5` | `third_party/droidline` | `metadata/imported-sources/droidline.md` |
| jarvis | judejulius/jarvis | `855bdd08be349218248a878b9124d2a02f5cbc4e` | `third_party/jarvis` | `metadata/imported-sources/jarvis.md` |
| langindex | vishalcs106/langindex | `29780b972b3482863b4739a1cd4ca0186c2313e5` | `third_party/langindex` | `metadata/imported-sources/langindex.md` |
| light-ocr | Magnificent-steiner0/light-ocr | `446c76a17cbaca2982782985a2a903e6739551f1` | `third_party/light-ocr` | `metadata/imported-sources/light-ocr.md` |
| llama-cpp | ggml-org/llama.cpp | `9965d267ddb48a24f3031691528c0a02b622bd99` | `third_party/llama.cpp` | `metadata/imported-sources/llama-cpp.md` |
| local-assistant | smoluu/LocalAssistant | `5f918d19c58c88ab5a1bb5159db2d2e9ac3a9da2` | `third_party/local-assistant` | `metadata/imported-sources/local-assistant.md` |
| mlc-llm | mlc-ai/mlc-llm | `f84d991c7da97a210af740e670f451b01662f5e1` | `third_party/mlc-llm` | `metadata/imported-sources/mlc-llm.md` |
| mobi-agent | IPADS-SAI/MobiAgent | `4ee794021bb34a8de4d00c52ca8fa6f0065a45ff` | `third_party/mobi-agent` | `metadata/imported-sources/mobi-agent.md` |
| mobile-agent | X-PLUG/MobileAgent | `89f32f36745ec3cb2d5b9ad85d617060d4343c41` | `third_party/mobile-agent` | `metadata/imported-sources/mobile-agent.md` |
| mobile-use | MadeAgents/mobile-use | `f3e6cd29cb4d7a77369ecc689e294d687810fe92` | `third_party/mobile-use` | `metadata/imported-sources/mobile-use.md` |
| offline-rag | nicolas-raoul/offline-rag-android | `6fe856f9fe290ef92698c2ff07a89766e5f57592` | `third_party/offline-rag-android` | `metadata/imported-sources/offline-rag-android.md` |
| opencv | opencv/opencv | `1f6d728c70116fd181857fcab515979436826a22` | `third_party/opencv` | `metadata/imported-sources/opencv.md` |
| openwop | openwop/openwop | `1b26f8773b798fe599850fd874909bbbef177b8d` | `third_party/openwop` | `metadata/imported-sources/openwop.md` |
| orion | GtechGovind/orion | `2be2a5cabe6c77f3f0091f326dab0ad248cb3ceb` | `third_party/orion` | `metadata/imported-sources/orion.md` |
| paddleocr | PaddlePaddle/PaddleOCR | `5cf92330404ea5860077b488557bdce2268e980e` | `third_party/paddleocr` | `metadata/imported-sources/paddleocr.md` |
| semantic-search | joker4002/SemanticSearchAPP | `f58baf432640b7184de664dec573aec669d62078` | `third_party/semantic-search-app` | `metadata/imported-sources/semantic-search-app.md` |
| sherpa-onnx | k2-fsa/sherpa-onnx | `9a1404d82aa71f807ca61a2a20225bb9081ca014` | `third_party/sherpa-onnx` | `metadata/imported-sources/sherpa-onnx.md` |
| smartscan-android | smartscanapp/smartscan-android-lib | `c396a64a6d29cecac8291f8db4aaa78e81414705` | `third_party/smartscan-android-lib` | `metadata/imported-sources/smartscan-android-lib.md` |
| suspendo | suspendo-dev/suspendo | `0db3740dc9022066e108d3f3000f87d84a6800e7` | `third_party/suspendo` | `metadata/imported-sources/suspendo.md` |
| takeout-assistant | takeoutfm/takeout_assistant | `56e8e28eddd10e16eff2d1094d3e59d31ec8ffa7` | `third_party/takeout-assistant` | `metadata/imported-sources/takeout-assistant.md` |

## Nested source pins

### MobileUse

- `google-deepmind/android_env`: `c16c209fb09b4082b0d28b2f84de8b1693a870cb`
- `MadeAgents/Android-Lab`: `373fc1d86617a5958a0ad768b1fc388e8722ba91`
- `MadeAgents/android_world`: `9a207d1a378bacbef0dbf3b81b79c63369e11f7e`

### MLC LLM

The MLC provenance note records the root commit plus recursive submodule pins for argparse, googletest, stb, tokenizers-cpp, msgpack, sentencepiece, TVM/Relax, CUTLASS variants, libflash-attn, TVM-TIRx, TVM-FFI, DLPack, libbacktrace and xgrammar. The complete pin table is retained in `metadata/imported-sources/mlc-llm.md`; do not replace it with a root-only pin.

### DroidAgent

The DroidAgent note records the pinned nested DroidBot repository `coinse/droidbot` at `20bca911ac05d6e354f9638292ea23f9f9b3dfda`.

## Manifest / workflow reconciliation

The aggregate manifest was created from the 29 per-source notes. Its source IDs and repository strings were compared with the 29 configured entries in `.github/workflows/import-external-sources.yml`; the comparison found 29 configured entries, 29 manifest entries and zero mismatches after normalization.

This repairs a repository-state gap: the workflow previously had no `metadata/imported-sources.csv` in the checked main tree. Its fallback would create an empty manifest, fail to recognize already imported source snapshots, then treat existing destination directories as import failures. The new manifest records the existing snapshots so a future manually authorized workflow run can skip them by exact workflow ID and repository.

**Important:** this is a metadata reconciliation only. The workflow was not run, no source was re-imported, and no GitHub Actions job was triggered.
