# SAHAB Third-Party License and Asset Risk Register

**Audit date:** 2027-01-01  
**Scope:** License and rights statements recorded in the 29 per-source provenance notes.  
**SAHAB repository license:** No repository-level license was declared in the inspected GitHub repository metadata. This register does not grant SAHAB a license and is not legal advice.

## Rules

1. A source snapshot being public or present under `third_party/` does not grant permission to copy, modify, link, redistribute or publish it.
2. Keep every upstream LICENSE, NOTICE, copyright header and nested dependency notice intact.
3. Source-code licensing and model/data/weight/media/APK licensing are separate reviews.
4. A README statement without the referenced license file is not treated as a fully verified license grant.
5. GPL/AGPL sources are research-only for now. Do not copy, link, adapt or redistribute their code into the SAHAB product until the project owner makes an explicit licensing decision after legal review.
6. No source in this register is approved for production reuse merely because its license appears permissive. Check the exact file, nested dependencies, model and asset terms.

## Source-level license classification from existing provenance notes

| Source | Recorded license / rights evidence | Current reuse decision |
|---|---|---|
| Android LLM Standalone | README says MIT unless otherwise noted; no standalone LICENSE file in pinned tree | BLOCKED pending confirmation of the actual grant; Gemma model terms are separate |
| Android UI Analyser | MIT code; bundled FunctionGemma adapter is subject to separate Gemma terms; LICENSE and NOTICE preserved | CONDITIONAL; adapter and model rights require separate review |
| AndroidWorld | Apache-2.0; MiniWoB++ and third-party web assets have separate notices/rights | CONDITIONAL; benchmark/reference use only until asset audit |
| Aperture | MIT; LICENSE preserved | CONDITIONAL; inspect transitive dependencies/assets before reuse |
| Appium UiAutomator2 Driver | Apache-2.0; LICENSE preserved | CONDITIONAL; Node.js test driver, not Android runtime code |
| Conductor | Apache-2.0; LICENSE preserved | CONDITIONAL; server/platform source, not Android runtime code |
| Dapr Agents | Apache-2.0; LICENSE preserved | CONDITIONAL; Python/Dapr infrastructure source, not Android runtime code |
| DroidAgent | No root LICENSE or explicit grant found; nested DroidBot submodule is MIT | BLOCKED for DroidAgent main-project code; nested DroidBot rights are separate |
| DroidBot | MIT; LICENSE preserved | CONDITIONAL; legacy Python test tooling |
| Droidline | MIT; LICENSE preserved | CONDITIONAL; inspect Go/Android/MCP component dependencies separately |
| Jarvis | GPL-3.0; LICENSE preserved | BLOCKED for product code pending explicit legal/licensing decision |
| LangIndex | README declares Apache-2.0 but no standalone LICENSE file; bundled model binaries have unverified provenance/terms | BLOCKED pending license grant and model rights confirmation |
| Light OCR | No LICENSE; README says license information will be added later | BLOCKED — rights unspecified |
| llama.cpp | MIT; upstream LICENSE preserved; vendored components have their own notices/licenses | CONDITIONAL; audit every reused vendored component and native build dependency |
| LocalAssistant | GPL-3.0; LICENSE preserved; bundled audio asset has separate rights | BLOCKED for product code pending explicit legal/licensing decision |
| MLC LLM | Apache-2.0 main project; recursive dependencies retain their own license/notice files | CONDITIONAL; full nested license audit required before reuse |
| MobiAgent | Apache-2.0; LICENSE preserved | CONDITIONAL; only specifically reviewed source fragments may be considered |
| MobileAgent | MIT; LICENSE preserved | CONDITIONAL; inspect bundled assets/model references separately |
| MobileUse | Root and nested LICENSE files are retained; nested repositories have independent source pins | INCOMPLETE; identify and record each applicable root/nested license before reuse |
| Offline RAG Android | MIT; LICENSE preserved | CONDITIONAL; sample embeddings/knowledge data are reference-only until provenance reviewed |
| OpenCV | Apache-2.0; LICENSE preserved | CONDITIONAL; inspect selected modules and third-party components |
| OpenWOP | Apache-2.0; LICENSE preserved | CONDITIONAL; protocol/specification reuse requires version and security review |
| Orion | README says MIT OR Apache-2.0, but referenced LICENSE-MIT and LICENSE-APACHE files are absent; NOTICE exists | BLOCKED pending confirmation of the license grant |
| PaddleOCR | Apache-2.0; LICENSE preserved | CONDITIONAL; model weights, training data and optional runtime dependencies require separate review |
| SemanticSearchAPP | MIT; LICENSE preserved | CONDITIONAL; inspect model/data and dependency terms |
| sherpa-onnx | Apache-2.0; LICENSE preserved | NOT APPROVED for integration under the current SAHAB rule prohibiting third-party speech engines; source may remain research-only |
| SmartScan Android Library | GPL-3.0; LICENSE preserved | BLOCKED for product code pending explicit legal/licensing decision |
| Suspendo | MIT; LICENSE preserved | CONDITIONAL; server/database dependencies make it unsuitable as a drop-in Android component |
| Takeout Assistant | `assistant/` is AGPL-3.0; `lava_clock/` is Apache-2.0; bundled Vosk model archive has separate unverified rights | BLOCKED for assistant code; evaluate Apache subproject separately; do not reuse model archive until rights verified |

## High-risk blockers before a public SAHAB release

### A. Missing or incomplete license grants

- Android LLM Standalone: no standalone LICENSE file.
- DroidAgent: no root license or explicit grant for the main project.
- LangIndex: Apache-2.0 is stated in README but no standalone LICENSE file; model binaries need separate rights.
- Light OCR: no license file and README says licensing will be added later.
- Orion: dual-license statement references files absent from the pinned tree.
- MobileUse: the retained root and nested license files must be enumerated and mapped to all imported source portions.

### B. Copyleft sources

- Jarvis — GPL-3.0.
- LocalAssistant — GPL-3.0.
- SmartScan Android Library — GPL-3.0.
- Takeout Assistant `assistant/` — AGPL-3.0.

These remain excluded from SAHAB production code unless an explicit compatible licensing path is approved. Their presence as preserved research snapshots must not be confused with permission to incorporate them into a distributed APK.

### C. Models and other non-code assets

Separate rights review is required for:
- Gemma weights/adapter terms in Android LLM Standalone and Android UI Analyser.
- LangIndex model binaries.
- DroidAgent APKs, JARs, media and benchmark apps.
- LocalAssistant audio sample.
- Takeout Assistant Vosk model archive.
- PaddleOCR model weights and datasets if separately imported or later downloaded.
- Every nested model, tokenizer, corpus, image, audio and benchmark asset in MLC LLM, MobileUse and other repositories.

## Public-release gate

Before public release, create a file-level reuse bill of materials with:
- Exact SAHAB destination path and upstream source path.
- Source repository and immutable commit.
- Copyright holder and exact license identifier/text.
- Required notices, attribution, source-offer and modification obligations.
- Whether the file is copied, modified, linked, compiled, downloaded or generated.
- Separate model/data/asset terms and provenance.
- Final legal disposition: APPROVED, REJECTED, or PENDING.

Do not publish a combined license statement until every included source and asset is classified. Do not add a root SAHAB license until the owner has selected the intended license with the full dependency and source-reuse picture available.

**Current status: INCOMPLETE — evidence-backed triage is recorded, but no complete file-level legal approval exists.**
