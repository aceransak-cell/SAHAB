# SAHAB Universal Agent Core — Phase 01, Batch 05

## Repository and baseline

- Repository: https://github.com/aceransak-cell/SAHAB
- Branch: \`main\`
- Baseline: \`d99568e383d0d584b96d2f44733e11de56522171\`
- Focus: connect the document specialist to existing encrypted notebook and on-device PDF/OCR APIs.

## Delivered

### 1. Executable document agent

- Added \`SahabDocumentAgent\`, registered in \`SahabAgentRuntimeFactory\` when an Android application context is available.
- The agent handles \`DOCUMENT_READING\` and uses \`task.target\` as the existing knowledge notebook ID.
- It reads only sources marked selected in that notebook.
- Ordinary text/file sources are read from the existing local encrypted notebook store.
- PDF sources use the existing \`KnowledgeNotebookPdfVault\` and \`KnowledgeNotebookPdfOcr\` path. The vault verifies the stored PDF against its SHA-256 digest before the OCR subsystem renders pages.
- Existing cached OCR text is reused. Otherwise, OCR is performed locally with the existing Arabic/English Tesseract engine.
- Extracted PDF text is returned to the caller but is not automatically written back to the notebook.
- The agent does not upload PDF bytes or extracted text to Gemini, DeepSeek, or another remote provider.

### 2. Bounded input and output

- At most 3 selected PDF files per agent request, matching the notebook question UI's PDF selection limit.
- PDF descriptor validation checks the local-only marker, UUID-shaped vault ID, file size up to 12 MiB, and 64-character SHA-256.
- Per-source returned text is capped at 12,000 characters; total response is capped at 18,000 characters.
- OCR work is observed with the agent execution deadline and cooperative cancellation checks.
- If a PDF fails integrity verification or OCR, the agent returns a failure instead of presenting partial content as a successful read.

### 3. Tests added

- Valid local PDF descriptor parsing.
- Unknown descriptor and malformed-field rejection.
- Zero and over-limit PDF size rejection.
- First-line-only descriptor parsing.

## Security and lifecycle boundaries

- Reading is local and read-only; no notebook source is created, changed, selected, or deleted by the agent.
- The notebook ID must be supplied in the task target. The agent does not guess which notebook the user intended.
- Only selected notebook sources are read.
- The existing PDF vault and OCR limits remain authoritative; the agent adds stricter request-level caps.
- The current OCR API exposes a callback but no cancellation handle. If the outer agent deadline expires during OCR, the agent stops waiting and reports cancellation through the runtime, but the already-started OCR operation may continue until its own page timeout/completion. This is a known resource-lifecycle limitation.
- The agent is not a general filesystem picker and cannot read arbitrary paths or PDFs that have not been imported into the encrypted notebook.
- Vision and device specialists are not registered as executable agents in this batch. No Android action is authorized by agent output.

## Verification

- Source and API wiring were inspected against the current \`main\` branch before editing.
- Unit-test source was added but not executed.
- No Gradle build, lint, APK build, GitHub Actions run, or device test was started.
- Compile-time and runtime behavior therefore remain unverified.
