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
from audit_dataset_provenance import load_json, source_registry, sha256_file
from onnxruntime.quantization import (
    CalibrationDataReader,
    QuantFormat,
    QuantType,
    quantize_static,
)


IMAGE_SIZE = 224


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
    parser.add_argument("--output-dir", type=Path, default=Path("artifacts/nav001"))
    parser.add_argument("--sources-json", type=Path, required=True)
    parser.add_argument("--calibration-samples", type=int, default=256)
    parser.add_argument("--sources-json", type=Path, required=True)
    parser.add_argument("--validation-report", type=Path, default=None)
    parser.add_argument("--p95-latency-ms", type=float, default=None)
    parser.add_argument("--peak-ram-mb", type=float, default=None)
    args = parser.parse_args()

    import onnx
    import onnxruntime as ort

    manifest_path = args.manifest or args.dataset_root / "manifest.json"
    manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
    registry = source_registry(load_json(args.sources_json))
    used_source_ids = sorted({str(item.get("source_id", "")) for item in manifest.get("samples", [])})
    if not used_source_ids or any(source_id not in registry for source_id in used_source_ids):
        raise SystemExit("Manifest references missing or unapproved sources")
    source_records = []
    for source_id in used_source_ids:
        source = registry[source_id]
        if source.get("license_id") != "CC0-1.0":
            raise SystemExit("NAV_001 pilot currently accepts only CC0-1.0 sources")
        source_records.append({
            "source_id": source_id,
            "source_url": source["source_url"],
            "license_id": source["license_id"],
        })
    report_path = args.output_dir / "validation_report.json"
    if not report_path.is_file():
        raise SystemExit("Training validation_report.json is required before export")
    report = json.loads(report_path.read_text(encoding="utf-8"))
    test_metrics = report.get("test_metrics", {})
    threshold = float(report.get("validation_threshold_selection", {}).get("threshold", -1))
    precision = float(test_metrics.get("precision", -1))
    recall = float(test_metrics.get("recall", -1))
    if not (0.0 <= threshold <= 1.0 and 0.0 <= precision <= 1.0 and 0.0 <= recall <= 1.0):
        raise SystemExit("Training report is missing valid held-out test metrics")
    calibration_paths = [
        args.dataset_root / item["file_name"]
        for item in manifest.get("samples", [])
        if item.get("split") == "train"
    ][:args.calibration_samples]
    if len(calibration_paths) < 16 or any(not path.is_file() for path in calibration_paths):
        raise SystemExit("At least 16 existing training crops are required for INT8 calibration")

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

    if int8_path.stat().st_size > 5_000_000:
        raise SystemExit(
            f"INT8 model exceeds the 5 MB pilot budget: {int8_path.stat().st_size} bytes"
        )

    validation_path = args.validation_report or args.output_dir / "validation_report.json"
    if not validation_path.is_file():
        raise SystemExit("A qualified validation_report.json from train_nav001_classifier.py is required")
    validation_report = json.loads(validation_path.read_text(encoding="utf-8"))
    release_gate = validation_report.get("release_gate", {})
    test_metrics = validation_report.get("test_metrics", {})
    threshold_report = validation_report.get("validation_threshold_selection", {})
    if not release_gate.get("qualified", False):
        raise SystemExit("NAV_001 held-out test did not pass its precision/recall release gate")
    precision = float(test_metrics.get("precision", 0.0))
    recall = float(test_metrics.get("recall", 0.0))
    threshold = float(threshold_report.get("threshold", -1.0))
    if precision < 0.95 or recall < 0.85 or not 0.05 <= threshold <= 0.99:
        raise SystemExit("Validation report does not meet NAV_001 release thresholds")
    if args.p95_latency_ms is not None and args.p95_latency_ms > 150:
        raise SystemExit("Measured Android p95 latency exceeds 150 ms")
    if args.peak_ram_mb is not None and args.peak_ram_mb > 64:
        raise SystemExit("Measured Android peak RAM exceeds 64 MB")

    sources_payload = json.loads(args.sources_json.read_text(encoding="utf-8"))
    registry = {
        item["source_id"]: item for item in sources_payload.get("sources", [])
    }
    source_ids = sorted({item["source_id"] for item in manifest.get("samples", [])})
    if not source_ids:
        raise SystemExit("Training manifest contains no source provenance")
    approved_sources = []
    for source_id in source_ids:
        source = registry.get(source_id)
        if not source:
            raise SystemExit(f"Unknown dataset source in manifest: {source_id}")
        if (
            source.get("image_rights") != "approved_for_training"
            or source.get("annotation_rights") != "approved_for_training"
            or source.get("license_id") != "CC0-1.0"
            or not str(source.get("source_url", "")).startswith("https://")
        ):
            raise SystemExit(f"Source is not approved CC0 training material: {source_id}")
        approved_sources.append({
            "source_id": source_id,
            "source_url": source["source_url"],
            "license_id": source["license_id"],
        })

    manifest_sha = hashlib.sha256(manifest_path.read_bytes()).hexdigest()
    sources_sha = hashlib.sha256(args.sources_json.read_bytes()).hexdigest()
    dataset_provenance_sha = hashlib.sha256(
        f"{manifest_sha}:{sources_sha}".encode("ascii")
    ).hexdigest()
    model_sha = hashlib.sha256(int8_path.read_bytes()).hexdigest()

    manifest_bytes = manifest_path.read_bytes()
    source_bytes = args.sources_json.read_bytes()
    provenance_digest = hashlib.sha256(manifest_bytes + b"\\n" + source_bytes).hexdigest()
    model_digest = sha256_file(int8_path)
    metadata = {
        "class_id": "NAV_001",
        "labels": ["not_back", "back"],
        "architecture": "torchvision-mobilenet-v3-small",
        "input": [1, 3, IMAGE_SIZE, IMAGE_SIZE],
        "input_color": "RGB",
        "input_range": [0.0, 1.0],
        "preprocessing": "PIL RGB; aspect-preserving ImageOps.pad to 224x224 with Lanczos and RGB(16,16,16) padding; NCHW float32",
        "outputs": {"class_logits": ["not_back", "back"]},
        "license_id": "CC0-1.0",
        "sources": source_records,
        "model_sha256": model_digest,
        "dataset_provenance_sha256": provenance_digest,
        "model_size_bytes": int8_path.stat().st_size,
        "fp32_bytes": fp32_path.stat().st_size,
        "int8_bytes": int8_path.stat().st_size,
        "calibration_samples": len(calibration_paths),
        "runtime_smoke_test": "passed",
        "validation": {
            "qualified": False,
            "precision": precision,
            "recall": recall,
            "threshold": threshold,
            "p95_latency_ms": -1.0,
            "peak_ram_mb": -1.0,
            "device_benchmark_status": "pending",
            "note": "Held-out test metrics are measured; device latency and RAM are not yet measured. Installation remains blocked until the device benchmark is recorded."
        }
    }
    (args.output_dir / "model_metadata.json").write_text(
        json.dumps(metadata, ensure_ascii=False, indent=2), encoding="utf-8"
    )
    print(json.dumps(metadata, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
