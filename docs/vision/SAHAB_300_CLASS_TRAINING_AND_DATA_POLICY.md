# SAHAB 300-Class Detector: Training and Data Policy

## Current implementation status

The repository contains:
- a canonical 300-class vocabulary;
- a GPU training pipeline based on Torchvision Faster R-CNN MobileNetV3-Large-FPN;
- dataset validation for exact class IDs, image integrity, class coverage and app-level train/validation separation;
- held-out validation matching at IoU 0.50;
- per-class precision, recall, F1 and support reporting;
- separate held-out temperature calibration for (a) class posterior logits
  matched to ground-truth regions and (b) detection confidence as a true/false
  localization signal;
- ONNX export carrying each candidate region's 300 foreground logits, with an
  ONNX Runtime CPU smoke test before the artifact is accepted;
- an Android-side posterior interpreter that reports ranked hypotheses, entropy,
  top-two margin, supporting evidence and missing/contradicting evidence.

This is **training infrastructure**, not a trained model. No 300-class weights
or accuracy results are claimed. A real training run requires an approved
annotated dataset and a CUDA GPU runner.

## Model design

The first trainable baseline is Faster R-CNN with MobileNetV3-Large-FPN:
- COCO-pretrained feature extractor and region proposal network;
- a new 301-way classifier (background + 300 Sahab classes);
- AdamW optimization, gradient clipping and cosine learning-rate schedule;
- GPU mixed precision;
- bounded brightness/contrast augmentation only;
- no horizontal flips, because flipping arrows and directional controls can
  change their meaning;
- checkpoint selection by macro F1 over classes with validation support.

The baseline prioritizes a stable, inspectable detector and a measurable
quality gate. It is not assumed to be the final fastest Android architecture.
After a reproducible baseline exists, compare a compact one-stage detector and
quantized ONNX/TFLite-compatible candidates on the same held-out data and
real Android devices.

## Lightweight first-class pilot: NAV_001 (Back)

The first pilot class is `NAV_001` (Back / رجوع). The Screaming Brain
Studios Tiny Buttons Pack is registered as `sbs_tiny_buttons_cc0` in
`tools/vision/dataset_sources.template.json`. Its publisher explicitly
releases the 216 generic button/bullet sprites under CC0 and permits commercial
use. The pack is **not** a semantic Back-arrow dataset: its sprites may only be
used as generic button-appearance examples or hard negatives where the reviewed
annotation actually supports that role. They must never be relabelled as Back
positives merely because they look like buttons.

Positive NAV_001 examples must depict an unambiguous back/return arrow and be
created from original synthetic vector geometry or acquired from a separately
verified CC0/public-domain source. Preserve direction: do not horizontally flip
left/right arrows. Include visually similar hard negatives (forward/next,
close, menu, and decorative arrows) with their correct labels. Record source,
archive SHA-256, acquisition date, transformation and annotation review for
every image. Do not claim a useful trained class until real held-out evaluation
passes.

## Model and app-size budget (mandatory)

The 300-class Faster R-CNN training script is a research baseline, not an
Android shipping target. Do not use it to create a separate large model for
each class, and do not bundle training datasets, checkpoints, Python runtimes,
or model weights inside the APK.

For the first on-device pilot:
- train and evaluate NAV_001 as an isolated experiment; keep its data and
  checkpoints outside the Android repository and APK;
- prefer one shared compact detector/backbone for later classes, with class
  heads/label metadata, rather than 300 independent models;
- export an INT8-quantized ONNX/TFLite-compatible artifact only after accuracy
  checks; load it lazily and keep it out of the base APK;
- download/install a model only when the visual feature is first needed,
  verify its SHA-256, and use atomic replacement with rollback;
- reuse one inference session and preprocessing buffers; never run all models
  for every screen or create parallel inference workers;
- retain Accessibility/OCR as the fast default and invoke visual inference
  only when semantic evidence is insufficient.

Proposed release budgets (acceptance limits, not measured results):
- NAV_001 pilot artifact: target <= 5 MB;
- cumulative optional visual-model cache: target <= 20 MB;
- additional peak RAM during inference: target <= 64 MB;
- p95 inference latency: target <= 150 ms on a representative mid-range
  Android device.

If a model cannot meet the budgets without unacceptable precision loss, do not
ship it or silently relax the limits. Benchmark on real devices before
marking any class production-ready. Model downloads and cached weights must
remain separate from the APK size.

## Dataset sources and licensing decisions

### RICO

Official project page: https://www.interactionmining.org/archive/rico

RICO reports 66k+ unique Android UI screens from 9.3k+ apps, with screenshots,
view hierarchies, element bounds, text, visibility and interaction properties.
Its semantic annotation package describes 24 component categories, 197 text
button concepts and 97 icon classes.

RICO is a strong source for Android layout structure and candidate labels, but
the official page links a separate copyright notice. Do not bulk-ingest,
redistribute, or train on its screenshots until the applicable dataset and
underlying app-content terms have been reviewed and approved for this use.
The existence of a public download is not proof of an unrestricted training
license.

### ScreenAI Screen Annotation

Repository: https://github.com/google-research-datasets/screen_annotation

The repository documents 15,743 train, 2,364 validation and 4,310 test
annotations, with element type, position, OCR text and descriptions. Its
README identifies the annotation dataset license as CC BY 4.0. The screenshots
are sourced from RICO, so the annotation license must not be interpreted as
automatically relicensing the underlying screenshots. Use the annotation
schema and mappings only after checking source-image rights.

### ScreenSpot

Dataset card: https://huggingface.co/datasets/bevaya/ScreenSpot

ScreenSpot is a small cross-platform grounding benchmark with more than 1,200
instructions and target boxes. Its dataset card says Apache 2.0 and explicitly
states that it is for evaluation, not training. Keep it out of training and
use it as an independent grounding benchmark where the terms and files permit.

### OmniParser icon_detect_v3

Model card: https://huggingface.co/microsoft/OmniParser-v2.0

The model card describes an MIT-licensed single-class interactable-region
detector. It can inform region-proposal research or serve as a baseline after
license review, but it is not a 300-class semantic classifier. Its detection
training data and model-weight license are separate questions; do not infer
training-data rights from the weight license.

## Annotation contract

Training data is supplied outside GitHub because screenshots can be large and
may contain private information. Required layout on the GPU runner:

```
/mnt/sahab-vision-data/
  train/
    images/
    annotations.json
  val/
    images/
    annotations.json
```

Each COCO annotation file must:
- declare exactly 300 categories, with IDs 1..300;
- use the canonical Sahab class ID as each category name (for example
  `NAV_001`);
- contain valid xywh bounding boxes and existing image files;
- include `source_app` on every image record;
- split by app/source collection, not random screenshot rows, so screens from
  the same app do not leak across train and validation;
- contain at least 50 reviewed boxes per class in train and 10 in validation
  before the full 300-class run is allowed.

Every annotation must have provenance: source, source license, source revision,
annotator/reviewer, mapping rationale and whether the label is human-reviewed
or automatically proposed. Automatically proposed labels are not ground truth
until reviewed.

Do not put personal screenshots, private messages, notifications, account
details or other user data into training without separate explicit informed
permission. Runtime screen processing remains on-device.

## GPU training

The opt-in workflow `.github/workflows/train-sahab-vision.yml` requires a
self-hosted Linux x64 GitHub Actions runner labelled `gpu`, with NVIDIA CUDA
support. It expects the dataset directory above to already exist on that
runner. It does not download private datasets or store them in the repository.

The workflow:
1. verifies the GPU and dataset mount;
2. generates the class map directly from the Kotlin taxonomy;
3. blocks training if app leakage, missing images, invalid boxes or insufficient
   class support are detected;
4. trains for the selected number of epochs with class-balanced image sampling;
5. calibrates class posterior logits on held-out RPN proposals matched to
   ground-truth boxes, separately calibrating detector true/false confidence;
6. exports ONNX with per-region class logits and runs an ONNX Runtime smoke test;
7. uploads the checkpoint, ONNX model, metadata, class map, history and
   per-class report as an Actions artifact.

A CPU-only GitHub runner is intentionally rejected. Do not silently run a long
300-class training job on CPU and call it intensive training.

## Self-explanation and uncertainty

The Android interpreter consumes the 300 foreground
classification-head logits emitted by the exported ONNX model, not guessed
labels. The export stores the fitted class-posterior temperature separately
from the detector's true/false confidence temperature. It returns:
- top class hypotheses and normalized probabilities;
- normalized entropy (distribution uncertainty);
- top-two probability margin (how clearly the leading class wins);
- supporting evidence such as accessibility role/label, OCR, visual
  description and geometry context;
- missing or contradicting evidence;
- whether the supplied temperature was fitted on held-out validation data.

The explanation is a trace of available evidence, not a claim that the model
has human-like introspection or that a text rationale proves correctness.
Uncalibrated logits must remain explicitly marked uncalibrated.

## Release gates

A class is not enabled for action merely because the model emits its ID.
Minimum proposed per-class gates:
- at least 50 reviewed training boxes and 10 held-out validation boxes;
- validation precision >= 0.95 and recall >= 0.85 at IoU 0.50;
- calibration error reported, not hidden;
- tests on unseen app families, light/dark themes, screen sizes and languages;
- false-action evaluation and device latency/memory measurements.

The current training script records these per-class gates but does not enable
classes automatically. The final action path must still require fresh
Accessibility grounding, active-window identity, unchanged screen fingerprint
and post-action verification. Visual confidence alone never authorizes a tap.
