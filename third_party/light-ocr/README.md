# Light OCR

A lightweight on-device OCR application for Android built with Flutter and PaddleOCR.

Light OCR is designed to recognize text directly on the device without requiring an internet connection or a remote OCR API.

## Features

- 📷 Capture images using the device camera
- 🖼️ Select images from the gallery
- 🔎 On-device OCR using PaddleOCR
- ⚡ Local inference without a server
- 📊 OCR performance statistics
  - Number of detected lines
  - Detection time
  - Recognition time
  - Total inference time
- 📋 Copy recognized text
- 📤 Share recognized text
- 🖼️ Image preview
- 📱 Android support

## Current Architecture

```text
Flutter UI
    │
    ▼
ImageService
    │
    ▼
OcrService
    │
    ▼
Flutter MethodChannel
    │
    ▼
Android Kotlin
    │
    ▼
PaddleOCR
    │
    ▼
ONNX Runtime / Native Libraries
    │
    ▼
OCR Result
    │
    ▼
Flutter OcrResult
```

## Tech Stack

- Flutter
- Dart
- Kotlin
- PaddleOCR
- ONNX Runtime
- OpenCV
- Android

## Project Structure

```text
lib/
├── models/
│   └── ocr_result.dart
├── screens/
│   └── home_screen.dart
├── services/
│   ├── image_service.dart
│   └── ocr_service.dart
└── theme/
    └── app_theme.dart
```

## Requirements

- Flutter
- Dart
- Android SDK
- Java/JDK 17
- Android device or emulator

For development, enable USB debugging on a physical Android device or use an Android emulator.

## Getting Started

Clone the repository:

```bash
git clone https://github.com/YOUR_USERNAME/light-ocr.git
cd light-ocr
```

Install Flutter dependencies:

```bash
flutter pub get
```

Connect an Android device and verify that Flutter can detect it:

```bash
flutter devices
```

Run the application:

```bash
flutter run
```

## Building the APK

To build a debug APK:

```bash
flutter build apk --debug
```

The generated APK will be located under:

```text
build/app/outputs/flutter-apk/
```

For a release build:

```bash
flutter build apk --release
```

## OCR Pipeline

The current OCR pipeline is:

```text
Camera / Gallery
       ↓
Image File
       ↓
Flutter MethodChannel
       ↓
Android Kotlin
       ↓
PaddleOCR
       ↓
OCR Result
       ↓
Flutter
       ↓
Text + Performance Statistics
```

## Performance

The application reports:

- Detection time
- Recognition time
- Total processing time
- Number of recognized lines

These measurements are intended to help evaluate on-device OCR performance.

## Roadmap

### Document Processing

- [ ] Automatic document detection
- [ ] Perspective correction
- [ ] Image cropping
- [ ] Deskewing
- [ ] Contrast enhancement
- [ ] Grayscale / threshold preprocessing

### OCR

- [ ] Printed document mode
- [ ] Handwritten English mode
- [ ] Confidence scores
- [ ] Improved text layout preservation
- [ ] OCR configuration options

### Results

- [x] Display recognized text
- [x] Copy recognized text
- [x] Share recognized text
- [ ] Edit recognized text
- [ ] Export as TXT
- [ ] Export as PDF
- [ ] Export as DOCX

### Application

- [ ] Scan history
- [ ] Saved documents
- [ ] Search OCR history
- [ ] Dark mode
- [ ] Improved scanning UI
- [ ] Document scanner workflow

## Privacy

OCR inference is performed locally on the Android device.

The application does not require sending captured images to a remote OCR server.

## License

License information will be added as the project develops.
