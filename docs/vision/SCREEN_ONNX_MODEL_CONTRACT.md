# SAHAB compact NAV_001 candidate classifier

## Runtime status

The Android ONNX adapter is a lazy, optional binary candidate-crop classifier for `NAV_001` (Back / رجوع), using the repository's MobileNetV3-Small INT8 training/export pipeline. It is not a full-screen object detector. Accessibility supplies candidate element bounds; the model classifies only small, visible, actionable top-bar crops. A visual classification never creates a tap coordinate by itself.

No trained INT8 model artifact is currently included in the repository, so the optional classifier remains inactive until a qualified model is exported and installed.

The 300-class Faster R-CNN MobileNetV3 pipeline remains a research/training baseline. It is not accepted by this Android runtime.

## Runtime files

The installer stores the model in app-private storage:

- `filesDir/models/nav_001/sahab_nav001_int8.onnx`
- `filesDir/models/nav_001/model_metadata.json`

Use `ScreenOnnxUiClassifier.installModelFromUris` with the model and metadata selected through Android's document picker. Installation is staged, SHA-256 verified, graph validated, and atomically swapped. If the swap fails, the previous working model directory is restored.

The model is loaded only when visual classification is needed. The runtime keeps one ONNX session and serializes inference on one worker. No model is downloaded automatically because no approved hosted artifact is available yet.

## Required model signature

- Architecture: `torchvision-mobilenet-v3-small`.
- Classes: `not_back`, `back`; semantic class ID: `NAV_001`.
- Model file maximum: 5,000,000 bytes.
- Input: float32 NCHW RGB tensor, shape `[1,3,224,224]`.
- Input range after normalization: approximately `[-2.118,2.640]`.
- Preprocessing: RGB conversion; preserve crop aspect ratio and center it on an RGB(16,16,16) square; resize to 224×224; apply ImageNet channel mean `[0.485,0.456,0.406]` and standard deviation `[0.229,0.224,0.225]`; emit NCHW float32.
- Input name: `candidate_rgb`.
- Output name: `class_logits`, shape `[batch,2]`.

The classifier scores candidate crops supplied by Accessibility. It does not search the whole screen or invent candidate boxes. It only considers small, actionable elements in the upper-left/top-bar region, and the action path must still revalidate any match against the live Accessibility tree and screen fingerprint.

## Required metadata

The exporter must include:

- `architecture`: `torchvision-mobilenet-v3-small`
- `class_id`: `NAV_001`
- `labels`: `["not_back","back"]`
- `input`: `[1,3,224,224]`
- `input_color`: `RGB`
- `input_range`: `[-2.118,2.640]` after ImageNet normalization
- `input_normalization.mean`: `[0.485,0.456,0.406]`
- `input_normalization.std`: `[0.229,0.224,0.225]`
- `outputs.class_logits`
- `model_sha256` and `dataset_provenance_sha256`
- approved `sources` with source ID, source URL, and license
- `validation.qualified` = true
- `validation.precision` >= 0.95
- `validation.recall` >= 0.85
- `validation.threshold` selected on validation data
- `validation.p95_latency_ms` <= 150
- `validation.peak_ram_mb` <= 64
- `model_size_bytes` <= 5,000,000

Device latency and peak RAM must be measured on a representative Android device. Missing measurements intentionally prevent installation; do not substitute estimates.

## Release budgets

- NAV_001 pilot artifact: <= 5 MB.
- Cumulative optional visual-model cache: target <= 20 MB.
- Additional peak RAM during inference: <= 64 MB.
- p95 inference latency: <= 150 ms.

If these limits cannot be met without unacceptable precision loss, do not ship the model or relax the limits silently.

## Training and data policy

The binary classifier is trained on human-reviewed candidate crops split by application/template family into train, validation, and test. Preserve arrow direction; do not use flips or rotations that change semantics. The CC0 Tiny Buttons source is suitable only for generic button examples or reviewed hard negatives. Arrow sprites must be individually reviewed before they are labelled as Back.

The test split is evaluated once after threshold selection on validation. Only a model meeting the held-out precision/recall gate may be exported for release consideration. Keep screenshots, datasets, checkpoints and model artifacts outside the Android source tree and APK.

## Safety and privacy

The classifier produces perception evidence only. It cannot tap, swipe, or authorize a gesture. A candidate must still match a live actionable Accessibility node in the same active window and unchanged screen state. Missing, malformed, oversized, unqualified or incompatible model files fail closed.
