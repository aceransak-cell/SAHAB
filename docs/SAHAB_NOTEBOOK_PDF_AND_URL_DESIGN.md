# SAHAB Notebook — PDF and URL ingestion design

Date: 2026-11-25
Repository: aceransak-cell/SAHAB
Branch: main

## Scope

This document records the next implementation contract for notebook PDF and public-URL sources. It is a design checkpoint, not a claim that PDF/URL import is already implemented.

## Verified Gemini API capabilities

The Gemini API supports document/file inputs through the Files API and Interactions API. The current official file-input guide documents:
- Direct PDF input for a single request, with a 50 MB PDF limit for that method.
- Files API upload for files reused across requests; uploaded files are temporary (48 hours) and support larger files.
- PDF and supported Office/OpenDocument formats can be passed as document inputs.
- File slicing controls announced on 2026-11-23 allow selected PDF/document page ranges and content layers (page text and/or page image) on supported Gemini 4 models.

Gemini File Search is different from the temporary Files API. It creates a persistent remote retrieval index, processes/chunks files and returns grounding metadata/citations. The documented upload flow is asynchronous: create/select a File Search Store, upload to it, poll the returned long-running operation, and only mark the source indexed after confirmed completion. File Search supports page-level citations according to Google's 2026-05-05 announcement.

Public HTTPS URLs can be passed as file inputs when the URL is a supported file resource. Arbitrary HTML article URLs are not interchangeable with PDF file URLs; SAHAB's existing ArticleReader/WebView extraction is the appropriate initial path for HTML articles.

## Product decision

Keep local notebooks as the source-of-truth registry. Do not silently upload files or create a remote index.

Two explicit user choices must remain distinct:

1. **Ask once with a file** — upload the selected PDF through Gemini Files API, ask the current question, then delete the temporary remote file when supported/appropriate. Explain that Files API storage is temporary and that the provider receives the document.
2. **Add to reusable cloud notebook index** — create/use a Gemini File Search Store, upload and wait for confirmed indexing, retain the remote store/document identifiers, and provide a delete-remote-copy action. Explain possible indexing and retrieved-token charges before consent.

Never treat the Files API temporary URI as a permanent notebook source or as a File Search Store document.

## Local source model additions required

A future additive SQLite migration should add source metadata without replacing the existing encrypted text-body design:
- source kind: PDF, public URL, HTML article, text, note, saved article summary;
- canonical URL where applicable;
- MIME type, byte size, SHA-256 content hash;
- local private-file identifier for encrypted binary data (never a raw filesystem path exposed to UI);
- remote provider, remote store ID, remote document/file ID, indexing state and last error code;
- source creation/update time and last successful verification time.

Binary source bytes must be encrypted at rest with an independent per-install key or an authenticated per-file envelope. Do not put base64 PDF data into SQLite TEXT. Do not include source bodies, URLs with secrets, API keys, or raw provider errors in diagnostics.

## PDF ingestion contract

1. Use Android Storage Access Framework ACTION_OPEN_DOCUMENT with PDF MIME type and persist read permission only if the URI provider grants it.
2. Read through a bounded stream; enforce a conservative local import limit before allocating or copying the whole file.
3. Validate MIME and filename as hints, not as proof. Inspect the PDF signature and reject malformed/empty content. Do not attempt to bypass DRM, password protection, or access restrictions.
4. Keep the original document in app-private encrypted storage if the user chooses local retention.
5. Before any provider upload, show the provider, document title, size, intended operation (one-off or reusable index), and the selected notebook.
6. For one-off analysis, use the official Files API upload + Interactions document input path; retain the operation/file ID only as long as needed and attempt provider-side deletion after completion.
7. For reusable indexing, use File Search Store upload, poll the operation with bounded backoff/deadline, then fetch document/store state. HTTP 200 or an operation resource alone is not proof that indexing completed.
8. On cancellation, timeout, quota failure, or uncertain state, preserve the local source and label the remote state as unknown/failed; never silently mark it indexed.
9. For answers, capture provider grounding metadata. A citation is displayable only when it maps to a known source and a valid page/passage reference. Do not convert model-written [1] labels into verified citations.
10. Delete local bytes and remote copies independently, report each outcome, and do not claim remote deletion if the provider call failed.

## Public URL ingestion contract

- Accept only absolute HTTPS URLs with a host.
- Reject user-info credentials, localhost, loopback, link-local, private, multicast, reserved and otherwise non-public IP literals.
- Revalidate every redirect and final URL; reject HTTPS-to-HTTP downgrade.
- Do not fetch arbitrary subresources or execute page scripts in a privileged context.
- For HTML articles, reuse the existing reader's visible-content extraction and paywall/access checks. Save the extracted article text as an explicitly labeled snapshot with its original URL and extraction timestamp; never call it a permanent live link.
- For direct PDF URLs, verify response MIME/size and then route through the same PDF ingestion policy.
- For pages that cannot be read, preserve a URL bookmark only if the user explicitly chooses that mode; do not make it a question-answer source until actual content is available.

## Citation and evidence requirements

- Keep the original provider grounding response separate from rendered answer text.
- Map citations to source IDs, document IDs and page/passage metadata returned by the provider.
- Validate page ranges and quote offsets against the stored source where possible.
- If only a source-level reference is returned, label it as a source reference, not a page-accurate quotation.
- If no valid grounding metadata is returned, say that the answer is not citation-verified and avoid showing invented reference numbers.

## Acceptance gates

- PDF import cancellation, unsupported MIME, oversized file, malformed signature, encrypted/password-protected PDF, duplicate hash, low-storage and URI permission loss.
- Upload consent decline and confirmation, cancellation during upload, timeout, 401/403/429/5xx, malformed operation response, operation never completing, remote document deletion failure.
- Page slicing boundaries, RTL Arabic PDF pages, scanned/image-only PDF pages, mixed text/images, tables and charts.
- URL redirects, private-IP redirect, DNS rebinding defense, HTTPS downgrade, paywall/login, malformed HTML, huge page, empty extraction and stale snapshots.
- Citation source mapping, invalid page index, absent grounding metadata, conflicting sources and deleted source.
- No build, tests, live Gemini requests or device validation is implied by this design checkpoint.

## Official references

- Gemini file input methods: https://ai.google.dev/gemini-api/docs/file-input-methods
- Gemini Files API: https://ai.google.dev/api/files
- Gemini Interactions API: https://ai.google.dev/gemini-api/docs/interactions
- Gemini File Search guide: https://ai.google.dev/gemini-api/docs/file-search
- Gemini File Search Stores REST API: https://ai.google.dev/api/file-search/file-search-stores
- Gemini File Search Documents REST API: https://ai.google.dev/api/file-search/documents
- File Search multimodal support and page-level citations announcement (2026-05-05): https://blog.google/innovation-and-ai/technology/developers-tools/expanded-gemini-api-file-search-multimodal-rag/
- File slicing controls and Office/OpenDocument inputs announcement (2026-11-23): https://blog.google/innovation-and-ai/technology/developers-tools/file-slicing-controls/

## Implemented local PDF OCR path (source-level, 2026-11-25)

The notebook now has an explicit **Extract text locally** action for an imported encrypted PDF:

1. Verify authenticated local decryption and the import-time SHA-256.
2. Create a temporary plaintext file in the app-private cache solely because Android `PdfRenderer` requires a seekable file descriptor; delete it in a `finally` block.
3. Render pages and run the existing Tesseract Arabic/English OCR engine.
4. Store page-tagged OCR text inside the same encrypted source body, next to the original PDF descriptor. Re-extraction replaces the prior OCR payload.
5. When that PDF source is selected for a question, include its OCR text in local passage retrieval and still attach the original PDF only after the existing explicit Gemini consent dialog.

Current bounds are 20 pages, 1,800 pixels maximum rendered dimension, 90 seconds per page, and 26,000 OCR characters. The source and notebook storage limits remain authoritative. First use may download the existing Tesseract Arabic/English models. This is image OCR, not native PDF text-layer extraction; the OCR may contain errors and page tags identify renderer page indices, not independently verified quotations. There is no page-range picker, cancellation, preview, or verified Gemini grounding metadata yet.

This path uses a temporary plaintext file in private app cache. It is not placed in shared storage, but a process crash can leave a temporary cache file until app/OS cleanup. No secure-erasure claim is made.

The current implementation is source-only: no build, tests, live API call, APK installation, or device validation has been performed. Treat runtime/compile compatibility as unverified until those gates are explicitly run.
