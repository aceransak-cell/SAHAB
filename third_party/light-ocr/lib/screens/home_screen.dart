import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:share_plus/share_plus.dart';

import '../models/ocr_result.dart';
import '../services/image_service.dart';
import '../services/ocr_service.dart';

class HomeScreen extends StatefulWidget {
  const HomeScreen({super.key});

  @override
  State<HomeScreen> createState() => _HomeScreenState();
}

class _HomeScreenState extends State<HomeScreen> {
  final ImageService _imageService = ImageService();
  final OcrService _ocrService = OcrService();

  File? _selectedImage;

  OcrResult? _ocrResult;
  bool _isProcessing = false;

  // ─────────────────────────────────────────────
  // OCR PROCESSING
  // ─────────────────────────────────────────────

  Future<void> _processImage(File image) async {
    setState(() {
      _selectedImage = image;
      _ocrResult = null;
      _isProcessing = true;
    });

    try {
      final result = await _ocrService.recognizeText(image);

      if (!mounted) return;

      setState(() {
        _ocrResult = result;
        _isProcessing = false;
      });
    } on PlatformException catch (e) {
      if (!mounted) return;

      setState(() {
        _ocrResult = null;
        _isProcessing = false;
      });

      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(
            e.message ?? 'OCR failed.',
          ),
        ),
      );
    } catch (e) {
      if (!mounted) return;

      setState(() {
        _ocrResult = null;
        _isProcessing = false;
      });

      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text('OCR failed: $e'),
        ),
      );
    }
  }

  // ─────────────────────────────────────────────
  // CAMERA
  // ─────────────────────────────────────────────

  Future<void> _takePhoto() async {
    final image = await _imageService.takePhoto();

    if (image == null) {
      return;
    }

    await _processImage(image);
  }

  // ─────────────────────────────────────────────
  // GALLERY
  // ─────────────────────────────────────────────

  Future<void> _pickFromGallery() async {
    final image = await _imageService.pickFromGallery();

    if (image == null) {
      return;
    }

    await _processImage(image);
  }

  // ─────────────────────────────────────────────
  // COPY TEXT
  // ─────────────────────────────────────────────

  Future<void> _copyText() async {
    if (_ocrResult == null || _ocrResult!.text.trim().isEmpty) {
      return;
    }

    await Clipboard.setData(
      ClipboardData(
        text: _ocrResult!.text,
      ),
    );

    if (!mounted) return;

    ScaffoldMessenger.of(context).showSnackBar(
      const SnackBar(
        content: Text('Text copied to clipboard'),
        duration: Duration(seconds: 2),
      ),
    );
  }

  // ─────────────────────────────────────────────
  // SHARE TEXT
  // ─────────────────────────────────────────────

  Future<void> _shareText() async {
    if (_ocrResult == null || _ocrResult!.text.trim().isEmpty) {
      return;
    }

    await SharePlus.instance.share(
      ShareParams(
        text: _ocrResult!.text,
        subject: 'OCR Text',
      ),
    );
  }

  // ─────────────────────────────────────────────
  // CLEAR
  // ─────────────────────────────────────────────

  void _clearResult() {
    setState(() {
      _selectedImage = null;
      _ocrResult = null;
      _isProcessing = false;
    });
  }

  // ─────────────────────────────────────────────
  // UI
  // ─────────────────────────────────────────────

  @override
  Widget build(BuildContext context) {
    final hasText =
        _ocrResult != null && _ocrResult!.text.trim().isNotEmpty;

    return Scaffold(
      appBar: AppBar(
        title: const Text('Light OCR'),
        centerTitle: true,
        actions: [
          if (_selectedImage != null && !_isProcessing)
            IconButton(
              onPressed: _clearResult,
              tooltip: 'Clear',
              icon: const Icon(Icons.clear),
            ),
        ],
      ),

      body: SafeArea(
        child: SingleChildScrollView(
          padding: const EdgeInsets.all(16),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [

              // ─────────────────────────────────────────────
              // IMAGE PREVIEW
              // ─────────────────────────────────────────────

              Container(
                height: 280,
                decoration: BoxDecoration(
                  borderRadius: BorderRadius.circular(16),
                  color: Theme.of(context)
                      .colorScheme
                      .surfaceContainerHighest,
                ),
                clipBehavior: Clip.antiAlias,
                child: _selectedImage == null
                    ? const Center(
                        child: Column(
                          mainAxisSize: MainAxisSize.min,
                          children: [
                            Icon(
                              Icons.document_scanner_outlined,
                              size: 64,
                            ),
                            SizedBox(height: 12),
                            Text(
                              'Select an image to recognize text',
                            ),
                          ],
                        ),
                      )
                    : Image.file(
                        _selectedImage!,
                        fit: BoxFit.contain,
                      ),
              ),

              const SizedBox(height: 16),

              // ─────────────────────────────────────────────
              // CAMERA / GALLERY BUTTONS
              // ─────────────────────────────────────────────

              Row(
                children: [
                  Expanded(
                    child: FilledButton.icon(
                      onPressed:
                          _isProcessing ? null : _takePhoto,
                      icon: const Icon(Icons.camera_alt),
                      label: const Text('Camera'),
                    ),
                  ),

                  const SizedBox(width: 12),

                  Expanded(
                    child: OutlinedButton.icon(
                      onPressed:
                          _isProcessing ? null : _pickFromGallery,
                      icon: const Icon(Icons.photo_library),
                      label: const Text('Gallery'),
                    ),
                  ),
                ],
              ),

              const SizedBox(height: 24),

              // ─────────────────────────────────────────────
              // PROCESSING
              // ─────────────────────────────────────────────

              if (_isProcessing) ...[
                const Center(
                  child: Column(
                    children: [
                      CircularProgressIndicator(),
                      SizedBox(height: 12),
                      Text(
                        'Running PaddleOCR...',
                      ),
                    ],
                  ),
                ),

                const SizedBox(height: 24),
              ],

              // ─────────────────────────────────────────────
              // OCR STATISTICS
              // ─────────────────────────────────────────────

              if (!_isProcessing && _ocrResult != null) ...[
                Row(
                  children: [
                    Expanded(
                      child: _InfoCard(
                        icon: Icons.text_fields,
                        label: 'Lines',
                        value: '${_ocrResult!.lineCount}',
                      ),
                    ),

                    const SizedBox(width: 12),

                    Expanded(
                      child: _InfoCard(
                        icon: Icons.timer_outlined,
                        label: 'Total',
                        value:
                            '${_ocrResult!.totalTimeMs.toStringAsFixed(0)} ms',
                      ),
                    ),
                  ],
                ),

                const SizedBox(height: 12),

                Row(
                  children: [
                    Expanded(
                      child: _InfoCard(
                        icon: Icons.search,
                        label: 'Detection',
                        value:
                            '${_ocrResult!.detectionTimeMs.toStringAsFixed(0)} ms',
                      ),
                    ),

                    const SizedBox(width: 12),

                    Expanded(
                      child: _InfoCard(
                        icon: Icons.text_snippet_outlined,
                        label: 'Recognition',
                        value:
                            '${_ocrResult!.recognitionTimeMs.toStringAsFixed(0)} ms',
                      ),
                    ),
                  ],
                ),

                const SizedBox(height: 16),
              ],

              // ─────────────────────────────────────────────
              // OCR RESULT
              // ─────────────────────────────────────────────

              if (!_isProcessing && hasText) ...[
                Row(
                  children: [
                    Expanded(
                      child: Text(
                        'Recognized Text',
                        style: Theme.of(context)
                            .textTheme
                            .titleLarge
                            ?.copyWith(
                              fontWeight: FontWeight.bold,
                            ),
                      ),
                    ),

                    IconButton(
                      onPressed: _copyText,
                      tooltip: 'Copy',
                      icon: const Icon(Icons.copy),
                    ),

                    IconButton(
                      onPressed: _shareText,
                      tooltip: 'Share',
                      icon: const Icon(Icons.share),
                    ),
                  ],
                ),

                const SizedBox(height: 8),

                Container(
                  width: double.infinity,
                  padding: const EdgeInsets.all(16),
                  decoration: BoxDecoration(
                    borderRadius: BorderRadius.circular(16),
                    border: Border.all(
                      color: Theme.of(context)
                          .colorScheme
                          .outlineVariant,
                    ),
                  ),
                  child: SelectableText(
                    _ocrResult!.text,
                    style: const TextStyle(
                      fontSize: 16,
                      height: 1.5,
                    ),
                  ),
                ),

                const SizedBox(height: 12),

                // ─────────────────────────────────────────
                // COPY / SHARE BUTTONS
                // ─────────────────────────────────────────

                Row(
                  children: [
                    Expanded(
                      child: OutlinedButton.icon(
                        onPressed: _copyText,
                        icon: const Icon(Icons.copy),
                        label: const Text('Copy'),
                      ),
                    ),

                    const SizedBox(width: 12),

                    Expanded(
                      child: FilledButton.icon(
                        onPressed: _shareText,
                        icon: const Icon(Icons.share),
                        label: const Text('Share'),
                      ),
                    ),
                  ],
                ),
              ],

              // ─────────────────────────────────────────────
              // NO TEXT DETECTED
              // ─────────────────────────────────────────────

              if (!_isProcessing &&
                  _ocrResult != null &&
                  _ocrResult!.text.trim().isEmpty) ...[
                Container(
                  padding: const EdgeInsets.all(16),
                  decoration: BoxDecoration(
                    borderRadius: BorderRadius.circular(16),
                    color: Theme.of(context)
                        .colorScheme
                        .surfaceContainerHighest,
                  ),
                  child: const Column(
                    children: [
                      Icon(
                        Icons.text_fields,
                        size: 40,
                      ),

                      SizedBox(height: 8),

                      Text(
                        'No text detected.',
                        textAlign: TextAlign.center,
                      ),
                    ],
                  ),
                ),
              ],
            ],
          ),
        ),
      ),
    );
  }
}

// ─────────────────────────────────────────────
// INFO CARD
// ─────────────────────────────────────────────

class _InfoCard extends StatelessWidget {
  final IconData icon;
  final String label;
  final String value;

  const _InfoCard({
    required this.icon,
    required this.label,
    required this.value,
  });

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
        borderRadius: BorderRadius.circular(14),
        color: Theme.of(context)
            .colorScheme
            .surfaceContainerHighest,
      ),
      child: Row(
        children: [
          Icon(icon),

          const SizedBox(width: 10),

          Expanded(
            child: Column(
              crossAxisAlignment:
                  CrossAxisAlignment.start,
              children: [
                Text(
                  label,
                  style: Theme.of(context)
                      .textTheme
                      .bodySmall,
                ),

                const SizedBox(height: 2),

                Text(
                  value,
                  style: Theme.of(context)
                      .textTheme
                      .titleMedium
                      ?.copyWith(
                        fontWeight: FontWeight.bold,
                      ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}