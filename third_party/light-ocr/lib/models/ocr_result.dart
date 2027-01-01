class OcrResult {
  final String text;
  final int lineCount;

  final double detectionTimeMs;
  final double recognitionTimeMs;
  final double totalTimeMs;
  final double coldLoadTimeMs;

  const OcrResult({
    required this.text,
    required this.lineCount,
    required this.detectionTimeMs,
    required this.recognitionTimeMs,
    required this.totalTimeMs,
    required this.coldLoadTimeMs,
  });

  factory OcrResult.fromMap(Map<String, dynamic> map) {
    return OcrResult(
      text: map['text'] as String? ?? '',
      lineCount: (map['lineCount'] as num?)?.toInt() ?? 0,
      detectionTimeMs:
          (map['detectionTimeMs'] as num?)?.toDouble() ?? 0,
      recognitionTimeMs:
          (map['recognitionTimeMs'] as num?)?.toDouble() ?? 0,
      totalTimeMs:
          (map['totalTimeMs'] as num?)?.toDouble() ?? 0,
      coldLoadTimeMs:
          (map['coldLoadTimeMs'] as num?)?.toDouble() ?? 0,
    );
  }
}
