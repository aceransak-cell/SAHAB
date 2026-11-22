# SAHAB compact on-device screen detector

## Runtime status

The Android ONNX adapter is a lazy, optional one-class pilot for `NAV_001` (Back / رجوع). It is not a 300-class detector and does not bundle model weights in the APK. The repository currently contains no trained NAV_001 ONNX artifact, so detection remains inactive until a model passes the admission gates and is installed.

The 300-class Faster R-CNN MobileNetV3 pipeline remains a research/training baseline. It is not accepted by this Android runtime and must not be shipped as a screen model.

## Runtime files

The installer stores the model in app-private storage:

- `filesDir/models/nav_001/nav_001_yolo_int8.onnx`
- `filesDir/models/nav_001/nav_001_yolo_int8.metadata.json`

Use `ScreenOnnxUiDetector.installModelFromUris` with the model and metadata selected through Android's document picker. Installation is staged, checksum-verified, graph-validated, and atomically swapped. If the swap fails, the previous model directory is restored.

The model is loaded only when visual inference is requested. The runtime keeps one ONNX session and serializes inference on one worker. No model is downloaded automatically because no approved model URL/artifact is available yet.

## Required model signature

- Architecture identifier: `yolov8n-int8`.
- Exactly one semantic class: `NAV_001`.
- Model file maximum: 5 MiB.
- Input: float32 NCHW RGB tensor, shape `[1, 3, 640, 640]`.
- Input range: `[0, 1]`.
- Preprocessing: aspect-preserving 640×640 letterbox with reversible source-coordinate mapping.
- Output format: YOLOv8 single-class tensor `[1,5,N]` or `[1,N,5]`.
- Per candidate: center-x, center-y, width, height, class score; coordinates are model-input pixels and score is in `[0,1]`.

The runtime rejects generic COCO weights, multi-class models, objectness-based YOLOv5 output, incompatible input/output shapes, missing provenance, and unverified hashes.

## Required metadata

The JSON must include:

- `architecture`: `yolov8n-int8`
- `class_id`: `NAV_001`
- `output_format`: `yolov8-single-class`
- `input_shape`: `[1,3,640,640]`
- `input_color`: `RGB`
- `input_range`: `[0.0,1.0]`
- `model_sha256`: 64-character SHA-256 hex digest
- `source_url`, `license_id`, and `dataset_provenance_sha256`
- `validation.precision` >= 0.95
- `validation.recall` >= 0.85
- `validation.p95_latency_ms` <= 150
- `validation.peak_ram_mb` <= 64

The runtime validates these fields before accepting the model. The values must come from real held-out evaluation and representative Android-device measurements, never estimates.

## Release budgets

- NAV_001 pilot artifact: <= 5 MiB.
- Cumulative optional visual-model cache: target <= 20 MiB.
- Additional peak RAM during inference: <= 64 MiB.
- p95 inference latency: <= 150 ms on a representative mid-range Android device.

If these limits cannot be met without unacceptable precision loss, do not ship the model or relax the limits silently.

## Training and data policy

Positive NAV_001 samples must depict an unambiguous back/return arrow. The CC0 Tiny Buttons Pack is approved only for generic button-appearance examples or correctly reviewed hard negatives; it is not a Back-arrow dataset and must not be relabelled as positive NAV_001 data. Preserve arrow direction and include forward/next, close, menu, and decorative-arrow hard negatives.

Record source, license, source revision, archive SHA-256, acquisition date, transformation, annotation rationale and human review for every sample. Keep screenshots, datasets and checkpoints outside the Android repository and APK.

## Safety and privacy

The model produces perception evidence only. A visual box never authorizes a tap. The action path must still revalidate the target against the live Accessibility tree, active-window identity and current screen fingerprint, then verify the post-action result. Missing, malformed, oversized, uncalibrated or incompatible model files fail closed.
