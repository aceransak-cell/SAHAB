# NAV_001 (Back) Pilot Dataset and Training Contract

## What this pilot learns

The first model is a **candidate-crop classifier**, not a full-screen object detector. Sahab continues to obtain candidate bounds from Android Accessibility/OCR. The model scores each candidate crop as:

- `back`: a real Back/Return navigation control;
- `not_back`: a visually similar control or other content.

This keeps the first model small and avoids asking a tiny network to rediscover screen geometry that Accessibility already provides. A later detector is justified only if real screens show that candidate generation misses important controls.

## Permitted source families currently registered

The source registry template records these CC0/public-domain sources:

- Token GameDev, Arrow Icons Pack: 400+ arrow icons in PNG/SVG; publisher states CC0 and commercial use is allowed. The source page currently says "In development", so pin the exact downloaded archive SHA-256 and acquisition date.
- knekko, CC0 Arrows on OpenGameArt: two pixel-art arrow sprite sheets explicitly dedicated to the public domain under CC0.
- MOTION/LAB, Line Icons 48: 48 original SVG icons under CC0-1.0, including arrows, chevrons, menu and close controls.
- Screaming Brain Studios Tiny Buttons Pack: CC0 generic buttons/bullets only; not semantic Back positives.

A source's license does not determine its semantic label. A human reviewer must inspect every icon. A left/right arrow is not automatically Back; its role depends on the navigation convention and context. Do not label decorative arrows or next/forward controls as Back.

## Dataset location and format

Keep images, manifests and archives outside the Android source tree and APK. On the GPU runner, use:

```
/mnt/sahab-nav001-data/
  images/
    sample_000001.png
    sample_000002.png
    ...
  manifest.json
  dataset_sources.json
```

`dataset_sources.json` must contain only the source records actually used and already approved for both image and annotation training rights. Do not pass the full template unchanged: it intentionally contains other sources marked `review_required`.

Each image is a **candidate crop** centered on the control, with enough surrounding UI context to preserve its visual setting. Include the complete icon and its button/background; do not crop away the arrow tip or button edge. The training pipeline letterboxes each crop to 224x224 with Lanczos, applies the same ImageNet mean/std normalization used by the pretrained MobileNetV3-Small backbone, and does not rotate or flip it.

Every entry in `manifest.json` uses this schema:

```json
{
  "schema_version": 1,
  "samples": [
    {
      "sample_id": "nav001_000001",
      "split": "train",
      "file_name": "images/sample_000001.png",
      "label": "back",
      "source_id": "token_gamedev_arrow_icons_cc0",
      "source_app": "ui_template_family_01",
      "source_group": "token_arrow_asset_0042",
      "license_id": "CC0-1.0",
      "image_sha256": "64-character-lowercase-sha256",
      "review_status": "human_verified",
      "reviewer_id": "human-reviewer",
      "mapping_rationale": "Unambiguous return-navigation control in its UI context",
      "provenance_id": "archive-sha256-and-original-asset-path"
    }
  ]
}
```

Allowed split values are `train`, `val`, and `test`; allowed labels are `back` and `not_back`. Hash the final crop file, not the original sprite sheet. Keep the archive hash and acquisition date in the provenance record.

## Split and annotation rules

- Keep app/template families disjoint across train, validation and test.
- Keep original source-asset families disjoint across all three splits, even when the same asset has been recolored, resized or placed on different backgrounds.
- Do not split near-identical crops or generated variants of one source icon across different splits.
- Every crop and label requires human verification and a rationale.
- Positive coverage must include light/dark backgrounds, filled/outline/chevron forms, small and large controls, LTR and RTL navigation conventions, and different button containers.
- Hard negatives must include forward/next, previous, close, menu, decorative arrows, generic directional arrows and unrelated icons with similar silhouettes.
- Synthetic UI compositions may add background/context diversity, but must be marked in provenance and cannot replace real independently licensed UI examples.
- Never use personal screenshots, private messages, notifications or account details without separate explicit permission.

The script enforces at least 100 train samples and 25 validation and test samples **per label** as a minimum pilot gate. For a serious generalization claim, target at least 500 reviewed training crops per label and 100 per label in each held-out split, across multiple independent app/template families and source-asset families. More data is not useful if it is duplicated or semantically mislabeled.

## Training and release gate

Run `.github/workflows/train-sahab-nav001.yml` on a self-hosted Linux x64 runner labelled `gpu`, with CUDA available and the dataset mounted at `/mnt/sahab-nav001-data` (or the selected workflow input path).

The workflow:
1. audits CC0/approved source provenance, reviewer status, file hashes and split isolation;
2. fine-tunes ImageNet-pretrained MobileNetV3-Small with class-balanced sampling and conservative color/brightness augmentation;
3. selects the confidence threshold on validation only;
4. evaluates once on the untouched test split;
5. exports FP32 and static INT8 ONNX and runs ONNX Runtime CPU smoke tests;
6. uploads the checkpoint, reports and both model artifacts.

No model is production-qualified unless held-out test precision is at least 0.95 and recall at least 0.85 at the validation-selected threshold. The workflow does not claim Android latency or RAM results; those require a real-device benchmark. The exporter leaves the model unqualified unless both device measurements are supplied. After measuring on the target Android device, finalize the metadata with `python tools/vision/finalize_nav001_device_qualification.py --metadata artifacts/nav001/model_metadata.json --model artifacts/nav001/sahab_nav001_int8.onnx --p95-latency-ms MEASURED_VALUE --peak-ram-mb MEASURED_VALUE`. Never substitute estimated values. The proposed <=5 MB INT8 target is a target, not a measured guarantee.

## Current status

The source records, training script, ONNX exporter and GPU workflow are in the repository. No source archives or image crops have yet been acquired into the dataset mount, no model has been trained, and no model size or accuracy has been measured. The GitHub workflow requires a self-hosted GPU runner; a CPU-only fallback is intentionally disabled.
