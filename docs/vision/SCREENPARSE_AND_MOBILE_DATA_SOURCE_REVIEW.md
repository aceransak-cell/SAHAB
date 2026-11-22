# SAHAB Vision Data Sources: ScreenParse and Mobile UI Coverage

## Decision summary

ScreenParse v2 is the strongest currently identified large-scale, openly declared
UI-element source for **structural pretraining**. It is not a 300-class mobile
dataset and must not be treated as one.

The source card declares CC-BY-4.0 and reports 1,447,100 web screenshots,
25,575,213 annotations, 55 UI element labels and 935 GB total size. Its data is
generated from crawled websites using DOM extraction, VLM refinement and
automated quality filtering. The screenshots are web pages, not native Android
screens. The labels are machine-refined, not individually human-verified.

Source: https://huggingface.co/datasets/docling-project/screenparse

## Conservative mapping

The mapping file
`tools/vision/source_mappings/screenparse_v2.json` only maps source labels
that have a defensible structural equivalent in Sahab's taxonomy. Examples
include Button -> LAY_001, Checkbox -> INP_004, Text Input -> INP_001,
Navigation Bar -> LAY_005 and Link -> WEB_012.

It deliberately excludes ambiguous labels such as generic Utility Button,
Alert, Notification, Avatar, Page control, Date-Time picker and generic Menu.
A generic web button cannot be relabelled as a semantic action such as
`send`, `share`, `delete` or `phone_call` without additional evidence.

The mapping is a proposal for review, not ground truth. All converted labels
must remain `machine_proposed` until a reviewer confirms both the box and the
Sahab class. The provenance gate rejects them until they are marked
`human_verified`.

## Source rights and attribution

The ScreenParse dataset card declares CC-BY-4.0. That declaration is recorded
as the dataset's stated license, not as a substitute for checking the rights
and attribution obligations associated with crawled third-party page content.
Before a production training run, record the exact dataset revision, license
URL, attribution text and rights evidence in `dataset_sources.json`. Keep
`image_rights=review_required` until this review is complete. Do not mark the
source approved merely because it is downloadable.

## Mobile-specific sources

### Google Screen Annotation

https://github.com/google-research-datasets/screen_annotation

The repository describes 15,743 train, 2,364 validation and 4,310 test
screenshots, with UI element type, position, OCR text and short descriptions.
The README declares CC-BY-4.0 for the annotation dataset. Its screenshot
references point to RICO, so the annotation license does not automatically
clear the underlying screenshot assets. It is useful as a mapping and
annotation source after image rights are separately reviewed.

### RICO and RICO Semantics

https://www.interactionmining.org/archive/rico
https://github.com/google-research-datasets/rico_semantics

RICO contains 66k+ Android screens and view hierarchies. Its semantic
annotations report roughly 500k human annotations, 97 icon classes and 197
text-button concepts. This is especially relevant to Sahab's semantic icon
classes, but the official RICO page links a separate copyright notice. Do not
ingest screenshots or derived assets for training until the exact terms are
reviewed and documented.

### RICO Semantics

https://github.com/google-research-datasets/rico_semantics

This is the strongest discovered mobile-specific source for semantic icon
training. The official README reports approximately 500k human annotations:
350k Icon Shape annotations, 78k Icon Semantics annotations and 66k UI
elements with text-label associations. It provides normalized bounding boxes
and train/validation/test annotation files.

The official README declares CC-BY-SA-4.0 for the annotations. This is not the
same license as CC-BY-4.0: the share-alike condition must be reviewed before
using annotations to train a product model. The annotation files reference
RICO screen IDs; the underlying RICO screenshot assets have separate terms.
The official RICO copyright notice warns that screenshots may contain
copyrighted work, places responsibility for use on the researcher, and says
the terms also bind an employer when the researcher works for a for-profit
commercial entity. A person authorized to bind the relevant organization must
review and accept those terms before the images are used. Therefore, RICO
Semantics is a high-priority candidate, but both annotation share-alike
obligations and screenshot rights must be approved independently.

### MoCon

The MoCon release reports 10,364 mobile screenshots and 154 icon classes.
Its published license is CC-BY-NC-SA-4.0. This is non-commercial/share-alike
and must not enter a commercial training pipeline unless the project has
explicitly accepted those restrictions and legal review approves the use.

### ScreenQA

https://github.com/google-research-datasets/screen_qa

ScreenQA contains approximately 86k question-answer pairs over approximately
35k RICO screenshots. It is useful for screen-level semantic QA, not a
replacement for dense object-detection boxes for the 300 classes.

## Training use

Use ScreenParse as a candidate source for a separate structural pretraining
stage, after rights review and conservative mapping. Use RICO-derived mobile
sources for mobile-domain adaptation only after rights review. Build a separate
human-reviewed icon/action corpus for the semantic classes that these broad
datasets do not cover.

Never convert weak or automated labels into reviewed ground truth by changing
a status field. Keep source annotation status, Sahab mapping status and
reviewer evidence separate.

## Current status

- 300-class taxonomy: present in the repository.
- ScreenParse source mapping: added; not yet downloaded or converted.
- Source-rights audit and image-hash/split-isolation gate: implemented.
- Human-reviewed 300-class corpus: not yet available.
- Trained 300-class checkpoint: not yet produced.
- GPU training: blocked until a rights-approved dataset and CUDA runner with
  sufficient disk space are available.
