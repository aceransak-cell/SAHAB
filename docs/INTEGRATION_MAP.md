# Integration Map — third_party repositories to SAHAB owners

Status legend: `OWNED` = SAHAB already implements the capability, `GAP` = capability is
absent, `OUT_OF_PROCESS` = cannot run inside the Android app process, `UNVERIFIED` =
initial triage only, source not yet read.

This document records triage based on reading each repository's README and file
layout. It is not a claim that any capability has been integrated. No production
code imports anything from `third_party/`, and `settings.gradle.kts` includes only
`:app`.

## Verified facts about the current SAHAB baseline

- 236 Kotlin files in `app/src/main/java/com/sahab/assistant/`.
- Runtime dependencies (`app/build.gradle.kts`): `tesseract4android`, ML Kit text
  recognition, `onnxruntime-android:1.19.2`, media3 `1.6.1`.
- No MediaPipe, no ObjectBox, no sentence-embedding library.
- `NotebookQuestionComposer.kt` states in a comment that its ranking "is not a
  learned embedding model; expanded terms receive a lower ranking weight", so
  knowledge retrieval is lexical, not semantic.

## Capability triage

### Speech recognition and synthesis

| Repository | Capability | SAHAB owner | Triage |
| --- | --- | --- | --- |
| `sherpa-onnx` | Offline ASR/TTS/diarization via ONNX | `AndroidSpeechRecognitionEngine`, `SystemVoiceNarrationEngine` | GAP for fully offline ASR; ONNX runtime already present. UNVERIFIED for API surface |
| `takeout-assistant` | Vosk offline ASR | same | GAP, but Vosk is a second offline ASR stack; prefer one |
| `local-assistant` | On-device voice assistant app | `SahabVoiceService` | UNVERIFIED |
| `jarvis` | Android voice assistant | `SahabVoiceService` | UNVERIFIED |

### Retrieval, knowledge and memory

| Repository | Capability | SAHAB owner | Triage |
| --- | --- | --- | --- |
| `langindex` | On-device embedding index, cosine similarity, MediaPipe TextEmbedder | `NotebookQuestionComposer`, `KnowledgeNotebookStore` | GAP: no learned embeddings. Ships `mobile_bert.tflite` (25M) and `average_word.tflite` (757K) |
| `offline-rag-android` | Offline RAG pipeline | `SahabKnowledgeAgent` | GAP, overlaps `langindex` |
| `semantic-search-app` | Android semantic search | `SemanticLabelFolder` | UNVERIFIED |

### Screen understanding and OCR

| Repository | Capability | SAHAB owner | Triage |
| --- | --- | --- | --- |
| `paddleocr` | OCR models/training | `ArabicOcrEngine`, `ScreenOcrEngine` | OUT_OF_PROCESS: training stack; SAHAB uses Tesseract + ML Kit |
| `light-ocr` | Flutter + PaddleOCR app | `CameraOcrEngine` | OUT_OF_PROCESS: Flutter app, not a Kotlin library |
| `smartscan-android-lib` | Document scanning SDK | `KnowledgeNotebookPdfOcr` | UNVERIFIED: possible GAP for capture, not for recognition |
| `aperture` | Camera app with on-device vision | `QuestionImageOcrWorkflow` | UNVERIFIED |
| `android-ui-analyser` | UI analysis for agent testing | `ScreenSemanticSnapshot`, `ScreenFingerprint` | OUT_OF_PROCESS: host-side Python tooling |

### Agent execution and reliability

| Repository | Capability | SAHAB owner | Triage |
| --- | --- | --- | --- |
| `suspendo` | Durable Kotlin execution that survives crash | `SahabAgentRuntimeCore`, `SahabAgentTaskQueueStore` | UNVERIFIED: possible GAP in crash durability, possible duplicate of existing queue persistence |
| `orion` | Rust agent execution SDK with SDK bindings | `SahabAgentRuntimeCore` | OUT_OF_PROCESS: Rust core |
| `dapr-agents`, `openwop`, `conductor` | Multi-agent orchestration frameworks | `SahabAgentOrchestrator`, `SahabAgentCoordinator` | OUT_OF_PROCESS for the app process; protocol ideas only |
| `droidagent`, `droidbot`, `droidline`, `mobi-agent`, `mobile-agent`, `mobile-use`, `android-world`, `appium-uiautomator2-driver` | Host-side GUI testing agents | `SahabDeviceAgent`, `SahabAccessibilityService` | OUT_OF_PROCESS: Python/host automation, drives the device from outside |

### Models and inference

| Repository | Capability | SAHAB owner | Triage |
| --- | --- | --- | --- |
| `llama.cpp`, `mlc-llm` | Native on-device LLM inference | none; SAHAB uses `GeminiScreenVisionClient`, `DeepSeekSearchClient` | GAP: fully offline inference, but native build cost is large |
| `android-llm-standalone` | Kotlin app running Gemma via llama.cpp | none | Depends on `llama.cpp`; same cost |
| `opencv` | Computer vision | `ScreenVisionPreprocessing` | OUT_OF_PROCESS unless a specific operator is needed |

## Ordered integration targets

1. Semantic evidence retrieval for the knowledge notebook, sourced from `langindex`,
   because it is Kotlin, its algorithm is small and testable, and the gap is
   documented in SAHAB's own comment. Requires one decision: an embedding provider
   (MediaPipe TextEmbedder with the shipped tflite models, or an ONNX model run on
   the existing `onnxruntime-android`). This must not replace the lexical ranking;
   it adds a semantic signal beside it.
2. Offline speech recognition, choosing exactly one of `sherpa-onnx` or Vosk via
   `takeout-assistant`, so two offline ASR stacks are not introduced.
3. Crash-durable agent execution from `suspendo`, only after confirming that
   `SahabAgentTaskQueueStore` does not already provide the needed durability.

Everything else is either already owned by SAHAB or cannot run in the app process.
