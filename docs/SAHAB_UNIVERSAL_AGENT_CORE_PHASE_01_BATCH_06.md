# SAHAB Universal Agent Core — Phase 01, Batch 06

## Repository baseline

- Repository: https://github.com/aceransak-cell/SAHAB
- Branch: \`main\`
- Baseline: \`aef1b64e669fd9f16e377fd8c2ea25895587d56e\`
- Scope: executable, read-only understanding of the live foreground Android application screen.
- No new Gradle dependency or external model asset was added.

## Existing project code reused

This batch deliberately composes SAHAB's existing modules instead of adding a second vision stack:

- \`AccessibilityScreenSnapshotReader\` and \`ScreenSemanticSnapshot\` provide the fresh application-window tree, labels, roles, geometry, and password-field redaction.
- Android \`AccessibilityService.takeScreenshot\` supplies an ephemeral full-display bitmap on API 30+. The existing \`accessibility_service_config.xml\` already declares \`android:canTakeScreenshot="true"\`.
- \`ScreenOcrEngine\` fuses existing Arabic/English/Russian Tesseract recognition and ML Kit Latin OCR.
- \`ScreenOnnxUiClassifier\` is reused only for its actual NAV_001 top-bar candidate classifier. It is not a general object detector and is not described as one.
- \`ScreenPerceptionFusion\` joins screenshot/OCR regions with live Accessibility elements using geometry and preserves provenance.

## Ready-made upstream project references

These were reviewed as implementation references; no upstream code was copied into SAHAB and no new dependency was introduced:

1. Microsoft ONNX Runtime Android inference examples:
   https://github.com/microsoft/onnxruntime-inference-examples/tree/main/mobile/examples
   The Kotlin Android sample demonstrates the established ORT session/tensor/inference lifecycle. SAHAB already has its own validated NAV_001 session and crop pipeline, so this batch reuses that implementation rather than duplicating it.
2. Google ML Kit Android samples:
   https://github.com/googlesamples/mlkit/tree/master/android
   The Text Recognition sample demonstrates the asynchronous recognizer lifecycle and extraction of text blocks/lines/element geometry. SAHAB's existing ML Kit adapter already follows that integration pattern.
3. Android AccessibilityService API:
   https://developer.android.com/reference/android/accessibilityservice/AccessibilityService#takeScreenshot(int,java.util.concurrent.Executor,android.accessibilityservice.AccessibilityService.TakeScreenshotCallback)
   The system API provides a screenshot through a HardwareBuffer; SAHAB copies it into an app-owned software Bitmap and closes the HardwareBuffer immediately.

MediaPipe Tasks and OpenCV were not added. The existing ONNX Runtime and OCR stack is already present; another runtime would duplicate infrastructure before an on-device quality/latency comparison justifies it.

## Delivered

### 1. Executable live-screen agent

- Added \`SahabVisionAgent\` and registered it in \`SahabAgentRuntimeFactory\`.
- Added a distinct \`SCREEN_UNDERSTANDING\` task kind. Generic image/photo understanding remains a separate task kind and is not falsely routed to this live-screen adapter.
- Natural-language routing recognizes Arabic/English live-screen requests such as "حلل الشاشة", "اقرأ الشاشة", "افهم الشاشة", "read screen", and "analyze screen".
- The optional target is interpreted strictly as a package name. A mismatch blocks the task instead of reading another foreground application.
- The agent captures a fresh semantic Accessibility snapshot and a full-display screenshot, then verifies that the interaction generation did not change across capture.
- On API 30+, screenshot capture uses the system AccessibilityService screenshot API. Below API 30, the agent falls back to the Accessibility tree without bitmap OCR.
- The screenshot remains in memory only. It is not written to disk, diagnostic logs, notebook storage, or a remote provider.
- The result includes a bounded readable Accessibility map, bounded OCR text when available, optional NAV_001 classifier output, and fused perception-region counts.

### 2. Runtime safety and queue behavior

- Live screen tasks require the runtime's fresh-context gate. The dashboard supplies that gate only when the Accessibility service is enabled; the agent independently captures the live screen and checks its generation.
- The agent is read-only. It does not click, type, swipe, navigate, or authorize an Android action.
- Fresh-context tasks are rejected by durable queue insertion. A queued task cannot safely preserve the identity of a future live screen.
- Generic photo/image tasks remain separate and are not claimed as supported by this screen adapter.
- The dashboard target hint now accepts an optional app package name for screen analysis.

### 3. Resource bounds

- Screenshot callback wait: 5 seconds.
- OCR callback wait: 15 seconds.
- OCR output included in the result: at most 7,000 characters.
- Accessibility text included in the result: at most 9,000 characters.
- Total result: at most 18,000 characters.
- HardwareBuffer is closed after copying to a software Bitmap.
- If OCR completes after the agent wait expires, bitmap release is deferred until the callback completes. The existing OCR APIs do not expose a cancellation handle.

### 4. Tests added

- Live-screen phrase routing.
- Separation between photo/image and live-screen task kinds.
- Exact foreground-package matching.
- Interaction-generation stability.
- Fresh-context requirement for screen analysis.

## Known limitations

- NAV_001 classifies only its trained top-bar/back-control candidate crops. It is not a broad 300-class screen detector.
- The 300-class taxonomy is not proof that all classes have trained, qualified model weights.
- General gallery-photo understanding, arbitrary image URI import, and general-purpose object detection are not implemented by this batch.
- Screenshot/OCR behavior can vary on secure windows, OEM builds, and devices that restrict screen capture.
- If an OCR callback never returns, its bitmap may remain retained; the current OCR engine does not expose a cancellation handle.
- Visual and OCR evidence remain descriptive. Accessibility identity and a separate verified action path are required before any later action integration.

## Verification status

- Repository source/API call sites and Android API contract were reviewed.
- Test source was added but not executed.
- No Gradle build, unit tests, lint, APK build, GitHub Actions run, or device test was started.
- Compile-time and runtime behavior remain unverified.
