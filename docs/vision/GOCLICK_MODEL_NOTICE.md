# SAHAB visual grounding model notice

SAHAB uses the GoClick on-device GUI grounding model from
[ThreeLucky/Goclick-Ondevice](https://huggingface.co/ThreeLucky/Goclick-Ondevice).

- Model family: Florence-2 based natural-language GUI point grounding
- Runtime: ONNX Runtime for Android
- Model license: MIT (as declared by the model repository)
- Pinned model revision: `54a422baf4349195e96da87ab209cab0c4732313`
- Quantization: INT8
- Weight files: vision encoder, text encoder, and autoregressive decoder
- Approximate weight download: 303 MB; downloaded on first visual-grounding request, not bundled into the base APK
- Runtime mode: local inference after download; no screenshot upload is performed by this model path

## Scope and safety

GoClick returns a point for a natural-language target description. It does not return a calibrated confidence score or a complete inventory of every screen element.

SAHAB therefore treats the point as a visual hypothesis, not as permission to tap. Before the visual fallback can click, it:
1. Captures the screen through Android Accessibility.
2. Redacts sensitive regions before model inference.
3. Runs inference on a background worker.
4. Rejects the result if the foreground package or screen fingerprint changed.
5. Requires the point to land inside one unique, visible, enabled, clickable accessibility node with matching current bounds.
6. Rechecks the screen immediately before dispatching the accessibility click.

A visual point that cannot be grounded to a unique clickable accessibility node is returned as non-actionable. No blind coordinate tap is performed by this integration.

## Integrity

The three INT8 ONNX weights are downloaded from the pinned revision and verified against their published SHA-256 object digests before installation in app-private storage. Incomplete downloads are discarded. Cached weights are reused after their integrity marker and expected size are checked.

The model is downloaded only when the visual fallback is first needed. Once downloaded, inference can run offline.
