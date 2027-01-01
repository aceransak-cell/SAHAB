# Aperture 📷✨

**Aperture** is an open-source Android camera app with on-device AI vision capabilities. Built to be a playground for adding AI features — object detection, OCR, transformations, pattern recognition — all running locally on your device.

## Features (Phase 1)

- **Live camera preview** using CameraX
- **Real-time object detection** — detects and labels 100+ object categories (person, chair, bottle, etc.) via ML Kit
- **OCR text recognition** — switch to text mode to detect and read text in camera frames
- **Toggle on/off** — tap the screen to enable/disable AI processing (save battery when not needed)
- **Bounding box overlay** with labels and confidence scores

## Tech Stack

| Component | Library |
|-----------|---------|
| Language | Kotlin |
| UI | Jetpack Compose (Material 3) |
| Camera | AndroidX CameraX |
| Object Detection | Google ML Kit (on-device) |
| OCR | Google ML Kit Text Recognition (on-device) |
| Architecture | MVVM (ViewModel + StateFlow) |
| Build | Gradle with Kotlin DSL + Version Catalog |

## Prerequisites

- Android Studio Hedgehog (2023.1.1) or newer
- JDK 17
- Android device running Android 8.0 (API 26) or higher (or an emulator with camera support)
- No API keys required — everything runs on-device

## Building

```bash
git clone https://github.com/agentsmith-lab/aperture
cd aperture
./gradlew assembleDebug
```

The APK will be at `app/build/outputs/apk/debug/app-debug.apk`.

## Usage

1. Launch the app
2. Grant camera permission
3. Point the camera at objects — bounding boxes appear automatically
4. **Tap the screen** to toggle AI detection on/off
5. Tap the mode badge at the top to switch between **Object Detection** and **Text OCR**

## Roadmap

| Phase | Feature |
|-------|---------|
| Phase 1 | ✅ Basic camera + object detection + OCR + toggle (current) |
| Phase 2 | ⬜ Custom TensorFlow Lite model loading |
| Phase 3 | ⬜ Real-time image transformations & filters |
| Phase 4 | ⬜ Pattern recognition & template matching |
| Phase 5 | ⬜ Annotated screenshot capture to gallery |
| Phase 6 | ⬜ Voice-controlled toggles |

## License

MIT
