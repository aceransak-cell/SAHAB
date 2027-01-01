# SAHAB Code Collision Register

**Updated:** 2027-01-01  
**Scope:** Initial, evidence-backed candidates. A candidate is not a confirmed defect until current call paths and behavior are compared.

| ID | Area | Existing SAHAB owner(s) | Potential overlap | Severity | State | Initial decision |
|---|---|---|---|---|---|---|
| COL-001 | Device sequence execution | `SahabDeviceSequencePlanner`, `SahabDeviceSequenceRunner`, `VoiceTaskPlanExecutor`, `VoiceTaskStepRunner` | Two distinct sequencing abstractions may represent overlapping step lifecycle responsibilities | MEDIUM (unconfirmed) | INVESTIGATING | Preserve both; trace all callers and compare contracts before deciding consolidation |
| COL-002 | OCR | Tesseract4Android, ML Kit and existing OCR fusion | Imported PaddleOCR and light-ocr could duplicate OCR/runtime responsibilities | HIGH if both are activated without a single owner; currently unconfirmed | SOURCE_REVIEW_PENDING | Keep existing paths; benchmark and inspect licenses/native runtime before adding anything |
| COL-003 | Vision inference | ONNX Runtime and current screen candidate pipeline | Imported llama.cpp/MLC-LLM and visual repositories may bring overlapping inference or native runtime layers | MEDIUM (unconfirmed) | INVESTIGATING | ONNX remains current declared runtime; separate LLM inference from visual UI detection |
| COL-004 | Image preprocessing | Existing Bitmap/geometry policies | Imported OpenCV may duplicate preprocessing helpers | LOW (unconfirmed) | SOURCE_REVIEW_PENDING | Add only if measured OCR/vision gains justify the native dependency |
| COL-005 | Speech runtime | Android SpeechRecognizer/TextToSpeech | Imported sherpa-onnx or other speech engines overlap the speech path | HIGH under current repository guardrail | BLOCKED | Do not integrate third-party speech engines unless the project owner explicitly revises the guardrail |
| COL-006 | Workflow orchestration | `SahabAgentRuntimeCore`, `SahabAgentOrchestrator`, `VoiceTaskPlanExecutor` | Imported Conductor/Dapr/workflow systems may duplicate routing, task state and orchestration | HIGH if introduced as a second runtime owner; unconfirmed | SOURCE_REVIEW_PENDING | Do not add a workflow framework before a concrete scale/use-case gap and resource model are established |
| COL-007 | Third-party licensing | 29 imported source roots and nested assets | Several sources have missing/unclear grants, GPL/AGPL terms, or separately licensed models/assets | HIGH for public redistribution; not a runtime collision | BLOCKS RELEASE | Keep affected sources research-only; use `THIRD_PARTY_LICENSES.md` and require file-level approval before reuse |
| COL-008 | Source import manifest | `.github/workflows/import-external-sources.yml` and `metadata/imported-sources.csv` | The workflow had no aggregate CSV and would fail to recognize already imported source trees on a future manual run | MEDIUM | RESOLVED IN METADATA | Added 29-row manifest and verified exact ID/repository match against all 29 workflow entries; workflow was not run |

## Severity definitions

- **CRITICAL:** authorization bypass, circular dependency, conflicting target identity, unsafe duplicate side effect or a second owner that can independently dispatch the same operation.
- **HIGH:** incompatible public contracts, shared crash boundary, unresolved native dependency/license conflict or a provider failure that can take down unrelated core capability.
- **MEDIUM:** partial duplicated responsibility, inconsistent semantics, lifecycle ownership ambiguity or measurable performance conflict.
- **LOW:** documentation, naming or non-runtime organization improvement.

## Register rules

- Do not downgrade an unresolved conflict based only on the absence of a reproduced crash.
- CRITICAL and HIGH conflicts block integration.
- Every resolution records affected files, callers, tests, migration steps and rollback path.
- Do not delete the previous owner until all consumers are migrated and the replacement has passed its acceptance gate.
- No conflict may be marked RESOLVED without source-level evidence and the required authorized verification.

**Current confirmed CRITICAL conflicts:** none established by this initial pass.  
**Current confirmed HIGH conflicts:** none established by this initial pass.  
**Important unresolved candidate:** COL-001 requires a complete production reference scan before planner/runner consolidation can be decided.