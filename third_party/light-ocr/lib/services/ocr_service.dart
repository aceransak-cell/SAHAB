import 'dart:io';

import 'package:flutter/services.dart';

import '../models/ocr_result.dart';

class OcrService {
  static const MethodChannel _channel = MethodChannel(
    'light_ocr/paddle_ocr',
  );

  Future<Map<String, dynamic>> initialize() async {
    final result = await _channel.invokeMethod<Map<dynamic, dynamic>>(
      'initialize',
    );

    return Map<String, dynamic>.from(result ?? {});
  }

  Future<OcrResult> recognizeText(File image) async {
    final imageBytes = await image.readAsBytes();

    if (imageBytes.isEmpty) {
      throw Exception('Image is empty.');
    }

    final result = await _channel.invokeMethod<Map<dynamic, dynamic>>(
      'recognize',
      <String, dynamic>{
        'image': imageBytes,
      },
    );

    final map = Map<String, dynamic>.from(result ?? {});

    return OcrResult.fromMap(map);
  }

  Future<void> release() async {
    await _channel.invokeMethod('release');
  }
}
