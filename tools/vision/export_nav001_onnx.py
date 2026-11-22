#!/usr/bin/env python3
"""Export a qualified NAV_001 MobileNetV3-Small classifier to FP32 and INT8 ONNX."""
from __future__ import annotations

import argparse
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
    parser.add_argument("--calibration-samples", type=int, default=256)
    args = parser.parse_args()

    import onnx
    import onnxruntime as ort

    manifest_path = args.manifest or args.dataset_root / "manifest.json"
    manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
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

    metadata = {
        "class_id": "NAV_001",
        "labels": ["not_back", "back"],
        "architecture": "torchvision-mobilenet-v3-small",
        "input": [1, 3, IMAGE_SIZE, IMAGE_SIZE],
        "input_color": "RGB",
        "input_range": [0.0, 1.0],
        "preprocessing": "PIL RGB; aspect-preserving ImageOps.fit to 224x224 with Lanczos; NCHW float32",
        "outputs": {"class_logits": ["not_back", "back"]},
        "fp32_bytes": fp32_path.stat().st_size,
        "int8_bytes": int8_path.stat().st_size,
        "calibration_samples": len(calibration_paths),
        "runtime_smoke_test": "passed",
        "device_latency_and_ram": "not measured; Android device benchmark required",
    }
    (args.output_dir / "model_metadata.json").write_text(
        json.dumps(metadata, ensure_ascii=False, indent=2), encoding="utf-8"
    )
    print(json.dumps(metadata, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
