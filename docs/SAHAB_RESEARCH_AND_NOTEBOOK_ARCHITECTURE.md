# SAHAB — Research Provider and Knowledge Notebook Architecture

Repository: aceransak-cell/SAHAB
Branch: main
Research checkpoint: 2026-11-25
Status: architecture and source-level integration plan; provider and device behavior remain unverified.

## Purpose

Expand SAHAB into a voice-first research and knowledge assistant without coupling it to one model vendor or copying undocumented product interfaces. Keep Android perception, planning, safety, execution, and verification under SAHAB ownership. External models may retrieve, summarize, compare, transcribe, or propose typed plans; they never directly execute Android actions.

## Product research findings

### Google NotebookLM → Gemini Notebook

Google announced on 2026-07-16 that NotebookLM was renamed Gemini Notebook. It remains a standalone research notebook product, with deeper integration into Gemini and Search.

Official product capabilities documented in the current help center include:
- Source collections with source selection for each question.
- Source-grounded chat with inline citations that navigate to the quoted passage.
- Source inputs including public web URLs, public YouTube URLs, PDFs, DOCX, TXT, Markdown, CSV, PPTX, Google Docs/Slides/Sheets, images, audio, EPUB, pasted text and notes (availability and per-source limits depend on the product/plan).
- Notes that can themselves be selected as sources and cited in later answers.
- Audio Overviews, mind maps, study guides, briefing documents, reports, data tables, flashcards, quizzes, slide decks and infographics.
- Research/import workflows and source organization/labels.

**Integration boundary:** The personal Gemini Notebook product and Gemini Notebook for business expose different integration surfaces. Official Cloud documentation now describes business notebook and source-management APIs, but they require a Google Cloud project, authenticated user, IAM role and active business license; they are not a general consumer NotebookLM API and must not be assumed to work with a standard Gemini API key. SAHAB must not automate private app endpoints or scrape authenticated sessions. Build a native SAHAB notebook first, then offer the business API as an optional connector for eligible accounts.

### Gemini API

The Gemini Interactions API is Google's recommended interface for new integrations (documented as the default interface since June 2026). Relevant supported tools and capabilities include:
- Google Search grounding and URL Context for public web research and page reading.
- File Search Stores for reusable document collections and retrieval-grounded answers.
- Function calling and structured outputs for typed, validated proposals.
- Code execution for bounded calculations and data analysis.
- Multimodal input for supported image, audio, video and document tasks; Live API for real-time audio/video interaction where the platform and SDK support it.
- Embeddings for local or server-assisted semantic retrieval designs.

**Notebook design implication:** Use a stable local notebook ID and source registry, with File Search Store IDs as remote retrieval indexes. Keep source titles, canonical URLs, content hashes, timestamps, selected/not-selected state and provenance locally. Never claim a source was indexed until the API confirms its document/store state. Preserve citation metadata and require verifiable source evidence before answering factual notebook questions.

### Perplexity API
- Agent API quickstart: https://docs.perplexity.ai/docs/agent-api/quickstart
- Official Agent API announcement: https://community.perplexity.ai/t/introducing-the-agent-api-a-managed-runtime-for-agentic-workflows/4733

### Anthropic Claude API
- Web search tool: https://docs.anthropic.com/en/docs/agents-and-tools/tool-use/web-search-tool
- PDF support: https://docs.anthropic.com/en/docs/build-with-claude/pdf-support

### DeepSeek API

The official DeepSeek changelog dated 2026-11-13 describes the opening of application APIs for web search, file input, URL reading and related conversation features:
- The `deepseek-flash` alias supports web search, deep-thinking search, file input and URL reading across Messages, Responses and Chat Completions APIs, according to the changelog.
- Standalone Search and Fetch endpoints return structured search results/page Markdown. Search results can include title, URL, snippet, summary, publication date and authority score.
- Standalone OCR, ASR and TTS APIs are listed in the same changelog; the 2026-09-10 V4.1 Flash release describes native multimodal visual understanding.
- Function calling, thinking/tool-use flows and structured output are available, but model/tool compatibility must be verified per endpoint.
- **Reference mismatch to resolve before coding:** the 2026-11-13 changelog documents `deepseek-flash` on Responses, while the currently fetched Responses API reference still lists `deepseek-v4-flash` as its supported model. Use the standalone Search/Fetch API contracts for a first adapter or run an explicit authenticated endpoint smoke test before relying on the Responses tool schema. Do not guess the model alias.

**Integration boundary:** DeepSeek is an optional independent provider, not an automatic recipient of every user's screen, messages, contacts, voice transcript or notebook document. Send only the minimum content needed for the user's explicit task. Keep API keys encrypted locally and never commit them.

### Perplexity

Perplexity's official API platform announced the Agent API on 2026-03-11. It provides a managed Responses-style research endpoint, built-in web search and URL fetch tools, model routing across providers, structured output and presets such as fast-search, pro-search and deep-research. This is a candidate research provider, but it is a separate paid API product; the consumer app subscription does not imply API access.

**Integration boundary:** evaluate the current Agent API rather than assuming the older Sonar endpoint/model catalog is still the preferred path. Web search must be explicitly enabled in the Agent API request; capture and validate citation metadata and tool usage.

Official entry point: https://docs.perplexity.ai/docs/agent-api/quickstart
Official announcement: https://community.perplexity.ai/t/introducing-the-agent-api-a-managed-runtime-for-agentic-workflows/4733

### Anthropic Claude

Anthropic documents server-side web search tools that return citations, domain filters, search limits, dynamic filtering and usage metadata. The current tool versions include `web_search_20260318` for response-inclusion controls and `web_search_20260209` for dynamic filtering. Claude's PDF support can include visual page understanding for charts, diagrams and layouts when citations are enabled in the relevant API path.

**Integration boundary:** Claude is an optional reasoning/document provider, not a screen-control authority. Use its documented web-search citation structure; keep file/PDF sharing explicit and distinguish direct Anthropic API capabilities from AWS/Azure-hosted variants.

Official sources:
- Web search tool: https://docs.anthropic.com/en/docs/agents-and-tools/tool-use/web-search-tool
- PDF support: https://docs.anthropic.com/en/docs/build-with-claude/pdf-support

## Provider comparison and SAHAB ownership

| Capability | Gemini | DeepSeek | Perplexity | Claude | SAHAB decision |
|---|---|---|---|---|---|
| Web search | Google Search grounding | DeepSeek web search / Search API | Agent API web_search | Claude server-side web search | Provider selectable; normalize citations |
| Read public URL | URL Context | URL reading / Fetch API | Agent API fetch_url | Web search / supported document inputs | Verify exact URL/host and retrieval state |
| Notebook/RAG | File Search Stores | File input and Search/Fetch; verify persistent indexing separately | Search/Fetch tools; verify file-store semantics per API | Files/PDF inputs; no NotebookLM-equivalent notebook assumption | SAHAB owns notebook metadata, source selection and citations |
| Structured plans | Function calling / structured output | Function calling / JSON Schema | Agent API structured output / custom functions | Tool use / structured outputs | Models propose typed plans only |
| Calculations | Code execution tool | Tool/sandbox support varies by API | Agent sandbox tool | Code/tool capabilities depend on API | Deterministic local math first; remote sandbox only when asked |
| Image/audio/video | Gemini multimodal and Live API (model dependent) | V4.1 Flash visual understanding; OCR/ASR/TTS APIs listed in changelog | Media/tool support depends on Agent model | Vision and visual PDF support | On-device OCR/accessibility remains primary; cloud media only with consent |
| Audio summaries | Gemini Notebook product feature; API speech/audio are separate | TTS API; not a NotebookLM-style Audio Overview by itself | TTS not assumed | Speech generation not assumed | SAHAB may generate spoken summaries through an explicit TTS pipeline |
| Android control | No model gets direct control | No model gets direct control | No model gets direct control | No model gets direct control | Accessibility executor + verification + safety policy only |

## Proposed SAHAB feature slices

### N1 — Native research notebooks (first implementation slice committed)
- [x] Create, rename and delete notebooks in a private SQLite database.
- [x] Add pasted text and user-authored notes as first-class sources.
- [x] Import UTF-8 TXT and Markdown files through Android's document picker.
- [x] Add previously saved article summaries as notebook sources and save Gemini answers back as local notes.
- [x] Track source title, kind, creation/update timestamps, selected state and source counts.
- [x] Encrypt source bodies at rest with a dedicated Android Keystore AES-GCM key; API keys and notebook-source keys are separate.
- [x] Ask Gemini questions against selected sources only; no web-search or File Search tool is attached to the request.
- [x] Require a separate confirmation naming the selected sources before their contents are sent to Google Gemini.
- [x] Bound notebook count, source count, per-source size, total notebook size and prompt size; refuse over-limit input rather than silently truncate it.
- [x] Add prompt-injection boundaries and reject citation indices outside the selected-source list.
- [ ] Add public URL ingestion, PDF/DOCX/PPTX and image/audio sources with explicit extraction and consent flows.
- [ ] Add passage-level quotations/offsets and evidence checks; current numbered source references are model-suggested, not verified quotations.
- [ ] Add archive/export, import, backup and conflict handling; API keys must never be included.
- [ ] Add Gemini File Search Store create/upload/index/delete lifecycle after explicit remote-index consent and operation-state verification.

#### N1 implementation boundary and provider options

The first native notebook slice stores source bodies encrypted in the app's private SQLite database. The Gemini Q&A path sends only the selected source bodies after an explicit confirmation; it uses a normal Interactions request with no web or File Search tool and `store=false`. This is source-level implementation only and has not been built or device-tested.

Gemini File Search is a separate remote-index option: its documented REST surface includes File Search Store create/list/get/delete, document listing/get/delete, and long-running upload/import operations. Do not mark a source indexed until the operation and document state confirm success. Pricing documentation states that embeddings and retrieved document tokens can incur charges even where the File Search tool itself is not separately charged.

Gemini Notebook Enterprise exposes notebook and source-management APIs, but these are not the same API surface as the personal Gemini Notebook product. The business API requires a Google Cloud project, user authentication, IAM role and an active business license. Treat it as an optional enterprise connector, not a prerequisite for SAHAB's native notebooks. Official documentation pages currently expose differing launch-stage labels, so verify current project eligibility before implementing it.

## N2 — Multi-provider research routing
- Preserve Gemini as the current default.
- Source-level DeepSeek web-search adapter is now present: standalone Search API retrieval plus Chat Completions synthesis, with citations sourced only from structured search results. It has not been built or live-tested.
- Article URL reading remains on Gemini URL Context; DeepSeek article fetching is not yet wired into the article reader.
- Add Perplexity Agent API and Claude as optional providers with separate encrypted API keys and provider status indicators.
- User-selected provider first; optional fallback only after a clear provider error and only if the user has enabled fallback.
- Normalize answer text, source citations, retrieval status, errors, cancellation and usage metadata into one internal result type.
- Never silently send a private notebook or screen payload to a second provider.

### N3 — Notebook outputs
- Study guide, FAQ, briefing, comparison table, glossary, flashcards and quiz from selected sources.
- Mind-map data as a structured graph; render natively in SAHAB rather than using a static screenshot.
- Audio overview as a generated script plus Android TTS playback, with voice/silent-mode policy preserved.
- Preserve citations in every generated artifact and identify unsupported claims.

### N4 — Screen and app intelligence
- Combine Accessibility tree, OCR text/bounds/confidence and real on-device visual model outputs.
- Use Gemini/DeepSeek only for semantic interpretation of a bounded, privacy-filtered snapshot when local deterministic logic is insufficient and the user has enabled cloud analysis.
- Models return candidate targets or typed plans; SAHAB re-resolves each target against fresh live evidence before any action.
- No fixed-coordinate action, no blind retry, no execution of model-generated shell/code, and no bypass of Android restricted settings.

### N5 — Research quality and reliability
- Test citation integrity, URL redirects, inaccessible pages, paywalls, contradictory sources, stale sources, source deletion, cancellation, network loss, quota exhaustion and malformed model output.
- Distinguish provider claims from retrieved source evidence.
- Keep a reproducible source corpus with non-sensitive test fixtures.
- Record only privacy-safe diagnostics (provider, task type, duration, outcome code, citation count); never record keys, raw prompts, private text, screenshots or document bodies.

## Security, privacy and cost gates

- API keys remain in Android Keystore-backed encrypted storage; separate provider keys and aliases.
- Provider choice and upload consent must be explicit. No background upload of screen contents, contacts, private messages or documents.
- Validate HTTPS URLs, reject loopback/private/special-use addresses, and validate every returned citation before display/open.
- Treat source content and retrieved web pages as untrusted data (prompt-injection boundary).
- Apply bounded file sizes, source counts, chunk counts, timeouts, retries, cancellation and response sizes.
- Show provider usage/cost caveats before enabling paid tools. Google pricing distinguishes Search grounding, URL Context, File Search embeddings and retrieved-token costs; DeepSeek tool availability and pricing depend on model/API.
- Deletion must remove local source metadata and request remote store/document deletion when a remote index was created; report remote deletion failures honestly.

## Implementation sequence and gates

1. Fix existing P1 article/search correctness defects before introducing another provider.
2. Implement provider-neutral result/citation/status contracts and regression tests.
3. DeepSeek encrypted key storage, explicit provider selection and a source-level web-search adapter are present; test only after the user supplies a key and authorizes network validation.
4. Add native notebook metadata and notes locally before remote file indexing.
5. Add Gemini File Search Store lifecycle and source ingestion with explicit upload consent.
6. Add DeepSeek web research as an optional provider and normalize citations.
7. Add notebook Q&A, artifacts, audio and mind-map rendering.
8. Add multimodal screen interpretation only after existing local perception and action verification gates pass.

Do not mark a slice complete from source presence alone. Follow the existing roadmap: inspect call paths, add success/failure/ambiguity tests, compile/test/lint only when explicitly authorized, and validate Android/provider behavior on the OnePlus 13.

## Official sources

### Gemini Notebook / former NotebookLM
- Rename announcement (2026-07-16): https://blog.google/innovation-and-ai/products/gemini-notebook/notebooklm-gemini-notebook/
- Chat and source-grounded citations: https://support.google.com/gemininotebook/answer/16179559
- Source types and limits: https://support.google.com/gemininotebook/answer/16215270
- Mind maps: https://support.google.com/gemininotebook/answer/16212283
- Notes as sources: https://support.google.com/gemininotebook/answer/16262519
- Notebook Studio outputs: https://support.google.com/gemininotebook/answer/16206563
- Android app and Audio Overviews: https://support.google.com/gemininotebook/answer/16296687
- Gemini Notebook for business API — notebooks: https://docs.cloud.google.com/gemini/enterprise/notebooklm-enterprise/docs/api-notebooks
- Gemini Notebook for business API — sources: https://docs.cloud.google.com/gemini/enterprise/notebooklm-enterprise/docs/api-notebooks-sources
- Gemini Notebook for business overview, authentication and licensing: https://docs.cloud.google.com/gemini/enterprise/notebooklm-enterprise/docs/overview

### Gemini API
- API overview / Interactions API: https://ai.google.dev/gemini-api/docs
- File Search guide: https://ai.google.dev/gemini-api/docs/file-search
- File Search Stores REST API: https://ai.google.dev/api/file-search/file-search-stores
- File Search Documents REST API: https://ai.google.dev/api/file-search/documents
- Gemini API pricing: https://ai.google.dev/gemini-api/docs/pricing
- URL Context: https://ai.google.dev/gemini-api/docs/url-context
- Google Search grounding: https://ai.google.dev/gemini-api/docs/google-search
- Function calling: https://ai.google.dev/gemini-api/docs/function-calling
- Structured outputs: https://ai.google.dev/gemini-api/docs/structured-output
- Code execution: https://ai.google.dev/gemini-api/docs/code-execution
- Live API: https://ai.google.dev/gemini-api/docs/live
- Pricing: https://ai.google.dev/gemini-api/docs/pricing

### DeepSeek API
- 2026-11-13 application API update: https://api-docs.deepseek.com/updates/
- Responses API: https://api-docs.deepseek.com/api/create-response/
- Responses API guide: https://api-docs.deepseek.com/guides/responses_api/
- Web search and URL reading tools: https://api-docs.deepseek.com/guides/web_tools/
- Search and Fetch APIs: https://api-docs.deepseek.com/guides/search/
- Chat Completions API: https://api-docs.deepseek.com/api/create-chat-completion/
- JSON output: https://api-docs.deepseek.com/guides/json_mode/
- Tool calls: https://api-docs.deepseek.com/guides/tool_calls/
