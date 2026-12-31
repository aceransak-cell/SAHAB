# SAHAB — GitHub Project Catalog and Integration Plan

**Audit date:** 2026-12-30  
**Repository:** `aceransak-cell/SAHAB`  
**Branch:** `main`  
**Inspected baseline:** `db62a3506526f5b7f64c24c90307222597458c68`  
**Scope:** Android integration candidates for perception, image understanding, research, reading, speech, local AI, knowledge retrieval, media creation and mobile-agent engineering.

This is an evidence-based integration catalog, not a claim that every listed project has been imported, built or device-tested. GitHub popularity is a discovery signal only; it is not proof of quality, security, Android suitability or license compatibility.

## 1. Current SAHAB baseline — do not duplicate existing systems

The inspected repository contains 404 tracked paths and already has substantial implementations in these areas:

| Capability | Existing SAHAB implementation | Current boundary |
|---|---|---|
| Android text recognition | Tesseract4Android, ML Kit Latin OCR, fused screen OCR | Arabic/English/Russian OCR paths already exist; do not add another OCR engine without a held-out accuracy and latency comparison. |
| Visual UI perception | ONNX Runtime Android, screen preprocessing/decoder/geometry, 300-class taxonomy, model asset manifest, NAV-001 ONNX model | The taxonomy is not proof that all 300 classes are trained or production-ready. The model and each class still require provenance, per-class metrics and device qualification. |
| Image/document OCR | Camera OCR, question-image OCR, PDF page rendering plus OCR | Existing image-text extraction is not general-purpose image understanding or object recognition. |
| Article reading | WebView reader, DOM extraction, JSON-LD article-body fallback, stable-content checks | Prefer extending this reader over adding a second browser or scraper. |
| Research | Gemini and DeepSeek provider selection and source-grounding architecture | Existing adapters and their live behavior must be audited before adding more providers. |
| Knowledge | Encrypted notebook, PDF vault/OCR, learning policy and bounded skill memory | Learning is evidence-backed and privacy-minimized; it is not automatic fine-tuning on private user content. |
| Speech | Android SpeechRecognizer/system services and Android TextToSpeech | Repository rules explicitly prohibit adding third-party speech engines/SDKs. |
| Safety and execution | Accessibility, typed task execution, verification, privacy and learning policies | A model or imported project must never gain direct authority to tap, type, send, purchase or delete. |

### Files supplied in the content-agent proposal

The current SAHAB tree does **not** contain the Python package `agent/` or the supplied `main.py`, `config.json`, `requirements.txt`, `voice.py`, `research.py`, `images.py`, `video.py` and `publish.py` as same-name Android project files. They cannot be safely overwritten in place because their Python implementations are not part of this Android source tree.

Their responsibilities should be migrated to Android-owned modules:

| Supplied Python responsibility | SAHAB destination | Integration decision |
|---|---|---|
| `agent/research.py` (Google/Chrome and RSS alternatives) | Research provider layer + RSS source adapter + existing article reader | Combine RSS and supported web research as separate providers; never use Chrome remote-debugging as an app runtime dependency. |
| `agent/llm.py`, `agent/writer.py` | Provider-neutral prompt/structured-output layer | Reuse current Gemini/DeepSeek adapters; validate output schemas and citations; add local inference only as an optional provider. |
| `agent/voice.py` (XTTS/Piper) | Existing Android TTS system service | Keep system TTS under the repository guardrail. Do not bundle XTTS-v2 CPML or Piper in this integration. |
| `agent/images.py` (Wikimedia Commons) | Image-source/asset registry in a future Content Studio | Preserve source URL, author, license, attribution and download provenance. A public image URL is not permission to redistribute it. |
| `agent/video.py` | Android media composition pipeline | Prefer AndroidX Media3 Transformer; retain a deterministic fallback and explicit export/review. |
| `agent/publish.py` | Optional YouTube Data API connector | Use official OAuth/API flows only; private upload by default, explicit user review and publish confirmation. |
| `agent/browser.py` (Playwright + Chrome CDP) | Existing WebView reader and supported Android intents | Do not embed remote debugging or automate private YouTube UI endpoints. |

The supplied Python versions also conflict with each other: two different research implementations, two voice engines and two video renderers were supplied. The architecture must unify their responsibilities rather than choose one duplicate file by accident.

## 2. GitHub project catalog

The repository metadata and license fields below were checked through GitHub on the audit date where available. Model weights, datasets, voice packs, fonts, bundled native binaries and transitive dependencies have their own rights and must be audited independently of the source-code repository.

### A. Vision, image understanding and OCR

| Project | Declared code/data license | SAHAB fit | Decision |
|---|---|---|---|
| [Google MediaPipe](https://github.com/google-ai-edge/mediapipe) | Apache-2.0 | Android Tasks for image classification, object detection, segmentation and landmarks; useful for general photos and camera understanding. | **High-priority evaluation.** Add only a focused Tasks Vision capability and a separately licensed model asset; avoid duplicating the current ONNX screen detector. |
| [OpenCV](https://github.com/opencv/opencv) | Apache-2.0 for 4.5+ | Perspective correction, deskew, denoise, thresholding, crop and image preprocessing before OCR/vision. | **High-priority evaluation.** Add only if it measurably improves Arabic OCR or camera/document inputs over current Bitmap processing. |
| [PaddleOCR](https://github.com/PaddlePaddle/PaddleOCR) | Apache-2.0 | Strong multilingual document OCR and structured document parsing; the full toolkit is Python/Paddle-oriented and can be large. | **Research candidate, not direct Android dependency.** Select a supported exported model/runtime and verify Arabic accuracy, binary size and model rights first. |
| [PaddleOCR Android sample](https://github.com/equationl/paddleocr4android) | License metadata was not available in the repository response; verify the exact LICENSE before reuse. | Android wrapper/sample based on Paddle Lite. | **Do not import yet.** Inspect native binaries, model versions, ABI coverage, maintenance and license manually. |
| [Tesseract OCR](https://github.com/tesseract-ocr/tesseract) | Apache-2.0; Leptonica dependency has its own license | Mature OCR engine already wrapped in SAHAB. | **Already present.** Improve model selection and evaluation instead of adding a second Tesseract wrapper. |
| [Tesseract fast language data](https://github.com/tesseract-ocr/tessdata_fast) | Apache-2.0 | Existing Arabic/English/Russian model download source. | **Already used by the current OCR path.** Pin revisions and verify model size/hash before activation. |
| [ONNX Runtime](https://github.com/microsoft/onnxruntime) | MIT | Existing inference backend for SAHAB visual models. | **Already present.** Keep as the first model runtime unless a benchmark demonstrates a clear advantage elsewhere. |
| [MediaPipe model examples](https://github.com/google-ai-edge/mediapipe) | Repository Apache-2.0; individual model cards/weights may differ | Reference pipelines for classification and detection. | **Evaluate individual models separately.** Never infer model-weight rights from the framework license. |

### B. On-device language models, embeddings and learning

| Project | Declared code license | SAHAB fit | Decision |
|---|---|---|---|
| [llama.cpp](https://github.com/ggml-org/llama.cpp) | MIT | C/C++ GGUF inference, quantized local language models, Android NDK integration. | **High-priority optional provider.** Requires device RAM/thermal benchmarks, model-pack manifests and separate model-license review. It must not replace deterministic execution or source verification. |
| [MNN](https://github.com/alibaba/MNN) | Apache-2.0 | Mobile/edge inference, including vision and language models. | **Alternative runtime only.** Do not add beside ONNX Runtime and llama.cpp without an explicit model/runtime benchmark. |
| [ExecuTorch](https://github.com/pytorch/executorch) | GitHub API returned NOASSERTION; audit exact license files and third-party components before use. | PyTorch edge/mobile inference. | **Hold.** Strong technical candidate, but license and Android packaging need a separate audit. |
| [sqlite-vec](https://github.com/asg017/sqlite-vec) | Apache-2.0 | SQLite vector similarity for local semantic retrieval. | **Prototype candidate.** Current SQLite FTS/hybrid retrieval remains the fallback; verify Android NDK/ABI and database migration safety before adoption. |
| [Sentence Transformers](https://github.com/UKPLab/sentence-transformers) | Apache-2.0 | Embedding model training/export and evaluation. | **Research/tooling candidate.** Python package is not an Android runtime; export a compatible model and separately audit its model card/license. |
| [Kiwix Android](https://github.com/kiwix/kiwix-android) | GPL-3.0 | Offline encyclopedias and large ZIM knowledge packs. | **Standalone/reference only.** GPL-3.0 and large content assets require a deliberate distribution decision; do not embed source or bundles casually. |

### C. Speech recognition and speech generation

| Project | Declared code license | SAHAB fit | Decision |
|---|---|---|---|
| [whisper.cpp](https://github.com/ggml-org/whisper.cpp) | MIT | Optional offline speech-to-text through native C/C++ and quantized Whisper models. | **Conditional evaluation.** Only if Android system recognition fails the Arabic/English offline quality gate; measure latency, battery, RAM and model size. |
| Android SpeechRecognizer / TextToSpeech | Android platform APIs | Current recognition and speech-output path. | **Keep as default.** Provider offline behavior must be reported honestly; the system may use a network provider. |
| [Piper](https://github.com/OHF-Voice/piper1-gpl) | GPL-family project; inspect exact version and each voice license | Offline neural TTS. | **Not integrated.** SAHAB repository guardrails prohibit third-party speech engines/SDKs. Voice model licenses are separate. |
| Coqui XTTS-v2 | CPML model license in the supplied setup | Voice cloning and multilingual TTS. | **Not integrated.** CPML non-commercial restriction and external engine conflict make it unsuitable for the current SAHAB integration. |

### D. Article reading, document parsing and content rendering

| Project | Declared code license | SAHAB fit | Decision |
|---|---|---|---|
| [Mozilla Readability](https://github.com/mozilla/readability) | Apache-2.0 | Main-content extraction for article pages; DOM-based JavaScript library. | **High-priority comparison.** Compare against SAHAB's current DOM/JSON-LD extractor on a held-out Arabic/English article corpus before replacing anything. Sanitize output; Readability itself is not an HTML sanitizer. |
| [Markwon](https://github.com/noties/Markwon) | Apache-2.0 | Native Android Markdown rendering without WebView. | **Optional UI candidate.** Useful for notebook notes and grounded research answers; repository's last push in the audit metadata was 2024-04-17, so maintenance and compatibility need checking. |
| [Apache Tika](https://github.com/apache/tika) | Apache-2.0 | Broad file type detection, metadata and text extraction. | **Server/desktop reference, not default Android dependency.** Heavy dependency footprint; prefer bounded Android-native/PDF-specific parsers and format-specific adapters. |
| [Android PdfRenderer](https://developer.android.com/reference/android/graphics/pdf/PdfRenderer) | Android platform API | Existing local PDF rendering/OCR path. | **Already used.** Keep page/time/size bounds. |
| [Coil](https://github.com/coil-kt/coil) | Apache-2.0 | Android image loading and caching. | **Optional only if current image loading is inadequate.** Not an image-recognition engine. |

### E. Video composition and media

| Project | Declared code license | SAHAB fit | Decision |
|---|---|---|---|
| [AndroidX Media3](https://github.com/androidx/media) | Apache-2.0 | Android-native media playback, editing and Transformer export APIs. | **Preferred video foundation.** Prototype still-image + voice + captions + transitions using Media3 Transformer before adding native codecs or external binaries. |
| [FFmpegKit](https://github.com/arthenica/ffmpeg-kit) | LGPL-3.0 in repository metadata; archived | FFmpeg wrapper for Android and other platforms. | **Do not adopt.** Repository is archived; native binary provenance, LGPL/GPL configuration and maintenance are unacceptable for a new default dependency. |
| Android MediaCodec / MediaMuxer | Android platform APIs | Lower-level encode/mux path if Media3 cannot satisfy a specific effect. | **Fallback.** More engineering and device-specific validation required. |

### F. Mobile-agent and benchmark projects

These are valuable for design comparison and controlled evaluation, not libraries to copy wholesale into SAHAB's production APK.

| Project | License / repository state | Useful ideas | Decision |
|---|---|---|---|
| [DroidRun / Mobilerun](https://github.com/droidrun/mobilerun) | MIT; active repository | UI-tree + screenshot workflows, device automation and trace/benchmark tooling. | Benchmark/reference; its Python/CLI/MCP runtime is not an Android app dependency. |
| [Mobile-Agent](https://github.com/X-PLUG/MobileAgent) | MIT; active repository | GUI grounding, multimodal planning and action history. | Research/evaluation only; preserve SAHAB's own safety and verification executor. |
| [Open-AutoGLM](https://github.com/zai-org/Open-AutoGLM) | Apache-2.0; active repository | Visual phone-agent planning and model-driven interaction. | Benchmark/reference; model weights, hardware requirements and runtime must be audited separately. |
| [AppAgent](https://github.com/TencentQQGYLab/AppAgent) | MIT; repository activity older than current agent frameworks | App exploration, demonstrations and reusable app knowledge. | Historical design reference; not a production dependency. |
| [AutoDroid](https://github.com/MobileLLM/AutoDroid) | MIT; last repository push 2024-03-22 in audit metadata | Task automation and app-specific traces. | Historical benchmark only; stale relative to current Android and model runtimes. |
| [scrcpy](https://github.com/Genymobile/scrcpy) | Apache-2.0 | Development-time device mirroring and manual validation. | Developer tool only; never bundle it into the app. |
| [Appium](https://github.com/appium/appium) | Apache-2.0 | Optional external UI automation for repeatable QA. | Test infrastructure only; no runtime app dependency. |

### G. UI datasets and model-training projects

| Project/dataset | Declared terms / caveat | SAHAB decision |
|---|---|---|
| [Screen Annotation](https://github.com/google-research-datasets/screen_annotation) | CC-BY-4.0 annotation declaration; referenced RICO screenshot rights are separate. | Use only after image-rights review and source revision pinning. |
| [RICO Semantics](https://github.com/google-research-datasets/rico_semantics) | CC-BY-SA-4.0; repository archived; underlying RICO screenshots have separate terms. | Do not ingest into a commercial model pipeline until share-alike and screenshot rights are explicitly reviewed. |
| [ScreenParse](https://huggingface.co/datasets/docling-project/screenparse) | Dataset card declares CC-BY-4.0; crawled page-image rights still need review; reported dataset is extremely large. | Existing conservative mapping is a candidate only; do not treat machine-proposed annotations as ground truth. |
| [ScreenQA](https://github.com/google-research-datasets/screen_qa) | RICO-derived screen QA; underlying screenshot terms remain relevant. | Screen-level QA research, not a substitute for object-detection boxes. |
| [MoCon](https://github.com/) | Published CC-BY-NC-SA-4.0 terms in current SAHAB data-source review. | Exclude from commercial training unless an explicit legal exception is approved. |

## 3. Recommended integration order

### Phase 0 — Source migration and responsibility consolidation
1. Keep the current Android project as the single product; do not add a parallel Python agent runtime to the APK.
2. Map the supplied research, writing, voice, image and video responsibilities to the existing SAHAB modules listed above.
3. Add an RSS source adapter and provenance-preserving image-asset registry only after their callers and user-facing flows are defined.
4. Keep YouTube publishing behind official OAuth/API and explicit final confirmation.

### Phase 1 — General image understanding
1. Benchmark current ONNX screen detector and OCR independently.
2. Evaluate MediaPipe Tasks Vision with one small, permissively licensed image-classification model.
3. Evaluate OpenCV only for measurable camera/document preprocessing gains.
4. Keep photo/object labels separate from UI-action labels. A recognized object must never become an Android tap target.
5. Keep every model as a versioned optional asset with license, SHA-256, byte length, runtime, ABI and memory metadata.

**Implementation status (Phase 01 / Batch 06):** the live foreground-screen path now has an executable read-only agent composed from the existing Accessibility snapshot, Android screenshot API, fused OCR, and optional NAV_001 ONNX candidate classifier. This is screen understanding only; general gallery-photo/object understanding remains a separate pending capability. See `docs/SAHAB_UNIVERSAL_AGENT_CORE_PHASE_01_BATCH_06.md`.

**Implementation status (Phase 01 / Batch 07):** the Device Agent is now registered and can execute one explicitly parsed, user-approved, low-risk named-target/scroll/navigation action through the existing verified Accessibility entry points. Sensitive target labels, ordinal/reference taps, text entry, message sending, app launching, and multi-step plans remain outside its allowlist. See `docs/SAHAB_UNIVERSAL_AGENT_CORE_PHASE_01_BATCH_07.md`.

### Phase 2 — Reading and research
1. Compare the current article extractor with Mozilla Readability on Arabic and English pages.
2. Add source-grounded RSS and web-source adapters without trusting model-created citations.
3. Add bounded importers for common document formats; preserve page/paragraph provenance.
4. Keep FTS lexical retrieval as a working fallback before adding vector search.

### Phase 3 — Local intelligence and retrieval
1. Prototype llama.cpp as an optional offline provider on the actual OnePlus device.
2. Benchmark one quantized Arabic-capable model for RAM, thermal behavior, latency and answer quality.
3. Evaluate sqlite-vec only if lexical/hybrid retrieval is demonstrably insufficient.
4. Never fine-tune on private messages, transcripts, screenshots or app content by default.

### Phase 4 — Audio
1. Keep Android SpeechRecognizer and TextToSpeech as the default.
2. Evaluate whisper.cpp only for a documented offline-recognition gap.
3. Do not add Piper/XTTS unless the repository speech-engine restriction is explicitly revised and all engine/voice licenses are reviewed.

### Phase 5 — Video and content production
1. Create a Content Studio workflow: research → sourced outline → script → storyboard → licensed images → voice track → captions → video composition → review → export.
2. Use Media3 Transformer as the first Android-native composition candidate.
3. Keep all image attribution and synthetic-media metadata with the exported project.
4. Do not upload or publish automatically; default to private/draft and require user approval.
5. Do not use archived FFmpegKit as the foundation.

## 4. Third-party integration acceptance gate

A project cannot be marked integrated until all applicable checks pass:

- Exact repository URL, pinned commit/tag and source-code license are recorded.
- Native dependencies, transitive licenses and binary redistribution rights are inspected.
- Model weights, voice packs, datasets, fonts and sample media are audited separately.
- Android support, minSdk 26, targetSdk 35, Kotlin/AGP compatibility, ABI coverage and NDK requirements are verified.
- APK size, peak RAM, CPU/GPU usage, thermal behavior, battery use and cold-start cost are measured on supported devices.
- Inputs are bounded; downloaded assets use temporary files, exact length/hash verification and atomic promotion.
- Network providers are opt-in and receive only the minimum task data.
- Tests cover success, failure, empty results, malformed data, timeout, cancellation, lifecycle changes and ambiguous evidence.
- Device behavior is validated on real Android hardware.
- The previous working path remains available until the new path has passed the acceptance gate.

## 5. Current audit outcome

**No new third-party runtime dependency was added in this audit.** This is intentional: SAHAB already contains OCR, ONNX, reading, notebook and learning foundations, while some attractive projects duplicate those systems or carry unresolved model/data/native-binary costs.

The first candidates to prototype are:
1. Media3 Transformer — native video composition.
2. MediaPipe Tasks Vision — general image classification/object understanding, separate from UI-control detection.
3. OpenCV — targeted image preprocessing only.
4. Mozilla Readability — article extraction comparison.
5. llama.cpp — optional local language-model provider.
6. whisper.cpp — optional offline ASR only if the Android system provider fails the required quality gate.

The supplied XTTS/Piper voice engines and archived FFmpegKit are not selected for integration under the current repository rules.

**Verification status:** GitHub metadata, repository tree, existing source paths, selected architecture documents and dependency declarations were inspected. No Gradle build, unit tests, GitHub Actions, APK generation or device validation was run as part of this catalog.
