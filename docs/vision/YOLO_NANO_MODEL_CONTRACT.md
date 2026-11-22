# SAHAB on-device screen detector contract

## Runtime status

The Android ONNX adapter is implemented in `ScreenOnnxUiDetector.kt` and matches the model exported by `tools/vision/export_onnx.py`. The repository does **not** currently contain a trained ONNX model artifact. The detector therefore reports “model not installed” and returns no visual candidates until the trained artifact and its metadata are installed. ONNX Runtime alone is not a detector.

## Runtime files

Place both files in the app-private directory:

- `filesDir/models/sahab_vision_300.onnx`
- `filesDir/models/sahab_vision_300.metadata.json`

The metadata must be produced by the repository's exporter. It carries the exact canonical class map and the held-out class-posterior calibration temperature. The runtime validates the architecture name, input shape, output names, class IDs, and calibration state before opening a session.

## Supported model signature

- Architecture: `torchvision-fasterrcnn-mobilenet-v3-large-fpn`.
- Input: float32 NCHW RGB tensor, shape `[1, 3, 960, 960]`.
- Input range: `[0, 1]`, RGB channel order.
- Preprocessing: aspect-preserving 960×960 letterbox; gray padding; source-coordinate restoration through `ScreenLetterboxTransform`.
- Output names: `boxes_xyxy`, `scores`, `class_ids`, `class_logits`.
- Output shapes: `[300,4]`, `[300]`, `[300]`, and `[300,300]` respectively.
- Boxes are float32 model-input pixel coordinates; class IDs are zero-based; logits are foreground class logits for the canonical 300 classes.
- Class-posterior temperature must be calibrated on the held-out validation split.

The runtime does not accept a generic YOLO model, a COCO model, a mismatched class order, uncalibrated metadata, or alternate output heads.

## Model admission requirements

Before shipping any model:

1. Record the exact training data sources, rights, human review status, model architecture, training recipe, and license.
2. Publish a SHA-256 checksum and verify it before installation.
3. Confirm that the model was trained for the exact 300-class canonical map.
4. Keep train, validation, calibration, and test data isolated by source application/site to prevent screen-template leakage.
5. Measure precision, recall, per-class AP, calibration error, latency, peak memory, and model file size on representative Android devices.
6. Test Arabic, English, and Russian interfaces, dark/light themes, scaled displays, overlays, and accessibility-hidden controls.
7. Treat detections as perception evidence only. A visual box never authorizes a tap; revalidate the target against the live Accessibility tree and current screen state.

## Safety and privacy

The adapter does not download models, upload screenshots, persist screenshots, or perform gestures. It loads only app-private model files. Missing, malformed, oversized, or incompatible files fail closed and produce no candidates.

## Current limitation

No trained model artifact is included in this commit. The Android runtime is wired to the repository's actual MobileNet Faster R-CNN exporter, but visual UI detection is not yet active on-device. Do not describe the 300-class taxonomy as a trained detector.
