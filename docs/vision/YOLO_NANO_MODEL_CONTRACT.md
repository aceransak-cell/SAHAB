# SAHAB small UI detector: model contract

## Runtime status

The Android ONNX adapter is implemented in `ScreenOnnxUiDetector.kt`, but this repository does **not** currently contain trained YOLO weights. The detector therefore reports “model not installed” and returns no visual candidates until a separately reviewed model is installed. ONNX Runtime alone is not a detector.

## Runtime files

Place both files in the app-private directory:

- `filesDir/models/sahab_ui_yolo.onnx`
- `filesDir/models/sahab_ui_yolo.labels`

The labels file must contain exactly 300 unique canonical class IDs, one per line, in the same order used by the model's classification head. Each ID must exist in `ScreenVisualClassCatalog`. Display labels, translated aliases, and arbitrary class names are not accepted as substitutes.

## Supported model signature

- Input: float32 NCHW RGB tensor, shape `[1, 3, 960, 960]`.
- Input range: `[0, 1]`, RGB channel order.
- Preprocessing: aspect-preserving 960×960 letterbox; gray padding; source-coordinate restoration through `ScreenLetterboxTransform`.
- Output: one float32 YOLOv8-style detection tensor, either `[1, 304, N]` or `[1, N, 304]`.
- Per detection: center-x, center-y, width, height, then 300 class scores in `[0, 1]`.
- Coordinates are measured in model-input pixels.
- NMS and confidence filtering are applied by `ScreenVisionDecoder`.

YOLOv5 outputs with an objectness column, end-to-end post-NMS outputs, multiple output heads, quantized tensors, and models with other input sizes are not supported by this adapter.

## Model admission requirements

Before shipping any model:

1. Record the exact upstream source, immutable revision, model architecture, training recipe, and license.
2. Publish a SHA-256 checksum and verify it before installation.
3. Confirm that the model was trained for the exact 300-class canonical map; a generic COCO detector is not a UI detector.
4. Keep train, validation, calibration, and test data isolated by source application/site to prevent screen-template leakage.
5. Measure precision, recall, per-class AP, calibration error, latency, peak memory, and model file size on representative Android devices.
6. Test Arabic, English, and Russian interfaces, dark/light themes, scaled displays, overlays, and accessibility-hidden controls.
7. Treat detections as perception evidence only. A visual box never authorizes a tap; revalidate the target against the live Accessibility tree and current screen state.

## Safety and privacy

The adapter does not download models, upload screenshots, persist screenshots, or perform gestures. It loads only the two app-private model files. Missing, malformed, oversized, or incompatible model files fail closed and produce no candidates.

## Current limitation

No model artifact is included in this commit. The runtime integration is ready for a reviewed model, but visual UI detection is not yet active on-device. Do not describe the 300-class taxonomy as a trained detector.
