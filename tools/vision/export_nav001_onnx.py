#!/usr/bin/env python3
"""Export a qualified NAV_001 MobileNetV3-Small classifier to FP32 and INT8 ONNX."""
from __future__ import annotations

import argparse
import hashlib
import json
from pathlib import Path

import numpy as np
import torch
from PIL import Image, ImageOps
from torch import nn
from torchvision.models import mobilenet_v3_small
from onnxruntime.quantization import (
    CalibrationDataReader,
    QuantFormat,
    QuantType,
    quantize_static,
)

from audit_dataset_provenance import load_json, source_registry, sha256_file


IMAGE_SIZE = 224
IMAGENET_MEAN = np.asarray([0.485, 0.456, 0.406], dtype=np.float32).reshape(1, 1, 3)
IMAGENET_STD = np.asarray([0.229, 0.224, 0.225], dtype=np.float32).reshape(1, 1, 3)
MAX_INT8_BYTES = 5_000_000


def load_model(checkpoint_path: Path):
    checkpoint = torch.load(checkpoint_path, map_location="cpu", weights_only=False)
    if checkpoint.get("architecture") != "torchvision-mobilenet-v3-small":
        raise SystemExit("Checkpoint architecture is not the NAV_001 MobileNetV3-Small pilot")
    if checkpoint.get("input_size") != IMAGE_SIZE:
        raise SystemExit("Unexpected checkpoint input size")
    model = mobilenet_v3_small(weights=None)
    model.classifier[-1] = nn.Linear(model.classifier[-1].in_features, 2)
    model.load_state_dict(checkpoint["state_dict"], strict=True)
    model.eval()
    return model


def preprocess(path: Path) -> np.ndarray:
    with Image.open(path) as source:
        image = ImageOps.pad(
            source.convert("RGB"),
            (IMAGE_SIZE, IMAGE_SIZE),
            method=Image.Resampling.LANCZOS,
            color=(16, 16, 16),
            centering=(0.5, 0.5),
        )
    array = np.asarray(image, dtype=np.float32) / 255.0
    array = (array - IMAGENET_MEAN) / IMAGENET_STD
    return np.transpose(array, (2, 0, 1))[None, ...].astype(np.float32)


class CalibrationReader(CalibrationDataReader):
    def __init__(self, paths: list[Path]):
        self.paths = paths
        self.iterator = iter(self.paths)

    def get_next(self):
        try:
            path = next(self.iterator)
        except StopIteration:
            return None
        return {"candidate_rgb": preprocess(path)}

    def rewind(self):
        self.iterator = iter(self.paths)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--checkpoint", type=Path, required=True)
    parser.add_argument("--dataset-root", type=Path, required=True)
    parser.add_argument("--manifest", type=Path, default=None)
    parser.add_argument("--sources-json", type=Path, required=True)
    parser.add_argument("--output-dir", type=Path, default=Path("artifacts/nav001"))
    parser.add_argument("--validation-report", type=Path, default=None)
    parser.add_argument("--calibration-samples", type=int, default=256)
    parser.add_argument("--p95-latency-ms", type=float, default=None)
    parser.add_argument("--peak-ram-mb", type=float, default=None)
    args = parser.parse_args()

    import onnx
    import onnxruntime as ort

    manifest_path = args.manifest or args.dataset_root / "manifest.json"
    manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
    registry = source_registry(load_json(args.sources_json))
    source_ids = sorted({
        str(item.get("source_id", "")).strip()
        for item in manifest.get("samples", [])
    })
    if not source_ids or "" in source_ids:
        raise SystemExit("Training manifest contains missing source provenance")

    source_records = []
    for source_id in source_ids:
        source = registry.get(source_id)
        if not source:
            raise SystemExit(f"Unknown source in NAV_001 manifest: {source_id}")
        if (
            source.get("image_rights") != "approved_for_training"
            or source.get("annotation_rights") != "approved_for_training"
            or source.get("license_id") != "CC0-1.0"
            or not str(source.get("source_url", "")).startswith("https://")
        ):
            raise SystemExit(f"Source is not approved CC0 training material: {source_id}")
        source_records.append({
            "source_id": source_id,
            "source_url": source["source_url"],
            "license_id": source["license_id"],
        })

    validation_path = args.validation_report or args.output_dir / "validation_report.json"
    if not validation_path.is_file():
        raise SystemExit("Training validation_report.json is required before export")
    report = json.loads(validation_path.read_text(encoding="utf-8"))
    release_gate = report.get("release_gate", {})
    test_metrics = report.get("test_metrics", {})
    threshold_report = report.get("validation_threshold_selection", {})
    if not release_gate.get("qualified", False):
        raise SystemExit("NAV_001 held-out test did not pass its precision/recall release gate")

    precision = float(test_metrics.get("precision", -1.0))
    recall = float(test_metrics.get("recall", -1.0))
    threshold = float(threshold_report.get("threshold", -1.0))
    if precision < 0.95 or recall < 0.85 or not 0.05 <= threshold <= 0.99:
        raise SystemExit("Validation report does not meet NAV_001 release thresholds")

    if args.p95_latency_ms is not None and not 0.0 < args.p95_latency_ms <= 150.0:
        raise SystemExit("Measured Android p95 latency must be in (0, 150] ms")
    if args.peak_ram_mb is not None and not 0.0 < args.peak_ram_mb <= 64.0:
        raise SystemExit("Measured Android peak RAM must be in (0, 64] MB")

    calibration_by_label = {"back": [], "not_back": []}
    for item in manifest.get("samples", []):
        if item.get("split") in {"train"} and item.get("label") in calibration_by_label:
            calibration_by_label[item["label"]].append(args.dataset_root / item["file_name"])
    per_class_limit = max(8, args.calibration_samples // 2)
    calibration_paths = (
        calibration_by_label["back"][:per_class_limit]
        + calibration_by_label["not_back"][:per_class_limit]
    )
    if (
        len(calibration_by_label["back"]) < 8
        or len(calibration_by_label["not_back"]) < 8
        or any(not path.is_file() for path in calibration_paths)
    ):
        raise SystemExit("At least 8 existing training crops per label are required for balanced INT8 calibration")

    args.output_dir.mkdir(parents=True, exist_ok=True)
    fp32_path = args.output_dir / "sahab_nav001_fp32.onnx"
    int8_path = args.output_dir / "sahab_nav001_int8.onnx"
    model = load_model(args.checkpoint)
    sample = torch.zeros((1, 3, IMAGE_SIZE, IMAGE_SIZE), dtype=torch.float32)
    torch.onnx.export(
        model,
        sample,
        str(fp32_path),
        input_names=["candidate_rgb"],
        output_names=["class_logits"],
        opset_version=17,
        do_constant_folding=True,
        dynamic_axes={"candidate_rgb": {0: "batch"}, "class_logits": {0: "batch"}},
    )
    graph = onnx.load(str(fp32_path))
    onnx.checker.check_model(graph)
    fp_session = ort.InferenceSession(str(fp32_path), providers=["CPUExecutionProvider"])
    fp_outputs = fp_session.run(None, {"candidate_rgb": sample.numpy()})
    if fp_outputs[0].shape != (1, 2):
        raise SystemExit(f"Unexpected FP32 output shape: {fp_outputs[0].shape}")

    quantize_static(
        model_input=str(fp32_path),
        model_output=str(int8_path),
        calibration_data_reader=CalibrationReader(calibration_paths),
        quant_format=QuantFormat.QDQ,
        activation_type=QuantType.QUInt8,
        weight_type=QuantType.QInt8,
        per_channel=True,
    )
    int8_graph = onnx.load(str(int8_path))
    onnx.checker.check_model(int8_graph)
    int8_session = ort.InferenceSession(str(int8_path), providers=["CPUExecutionProvider"])
    int8_outputs = int8_session.run(None, {"candidate_rgb": sample.numpy()})
    if int8_outputs[0].shape != (1, 2):
        raise SystemExit(f"Unexpected INT8 output shape: {int8_outputs[0].shape}")

    model_size_bytes = int8_path.stat().st_size
    if model_size_bytes > MAX_INT8_BYTES:
        raise SystemExit(
            f"INT8 model exceeds the 5 MB pilot budget: {model_size_bytes} bytes"
        )

    manifest_bytes = manifest_path.read_bytes()
    source_bytes = args.sources_json.read_bytes()
    provenance_digest = hashlib.sha256(manifest_bytes + b"\n" + source_bytes).hexdigest()
    model_digest = sha256_file(int8_path)

    device_measured = (
        args.p95_latency_ms is not None and args.peak_ram_mb is not None
    )
    device_qualified = device_measured
    metadata = {
        "class_id": "NAV_001",
        "labels": ["not_back", "back"],
        "architecture": "torchvision-mobilenet-v3-small",
        "input": [1, 3, IMAGE_SIZE, IMAGE_SIZE],
        "input_color": "RGB",
        "input_range": [-2.118, 2.640],
        "input_normalization": {"mean": [0.485, 0.456, 0.406], "std": [0.229, 0.224, 0.225]},
        "preprocessing": "PIL RGB; aspect-preserving ImageOps.pad to 224x224 with Lanczos and RGB(16,16,16) padding; ImageNet mean/std normalization; NCHW float32",
        "outputs": {"class_logits": ["not_back", "back"]},
        "license_id": "CC0-1.0",
        "sources": source_records,
        "model_sha256": model_digest,
        "dataset_provenance_sha256": provenance_digest,
        "model_size_bytes": model_size_bytes,
        "fp32_bytes": fp32_path.stat().st_size,
        "int8_bytes": model_size_bytes,
        "calibration_samples": len(calibration_paths),
        "runtime_smoke_test": "passed",
        "validation": {
            "qualified": bool(release_gate.get("qualified", False) and device_qualified),
            "precision": precision,
            "recall": recall,
            "threshold": threshold,
            "p95_latency_ms": args.p95_latency_ms if device_measured else -1.0,
            "peak_ram_mb": args.peak_ram_mb if device_measured else -1.0,
            "device_benchmark_status": "measured" if device_measured else "pending",
            "test_positive_support": int(test_metrics.get("positive_support", 0)),
            "test_negative_support": int(test_metrics.get("negative_support", 0)),
        },
    }
    (args.output_dir / "model_metadata.json").write_text(
        json.dumps(metadata, ensure_ascii=False, indent=2), encoding="utf-8"
    )
    print(json.dumps(metadata, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
