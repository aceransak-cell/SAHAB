#!/usr/bin/env python3
"""Finalize NAV_001 metadata only from measured Android-device benchmark results."""
from __future__ import annotations

import argparse
import json
from pathlib import Path

from audit_dataset_provenance import sha256_file


MAX_MODEL_BYTES = 5_000_000


def main():
    parser = argparse.ArgumentParser(
        description="Record measured p95 latency and peak RAM from a real Android device benchmark."
    )
    parser.add_argument("--metadata", type=Path, required=True)
    parser.add_argument("--model", type=Path, required=True)
    parser.add_argument("--p95-latency-ms", type=float, required=True)
    parser.add_argument("--peak-ram-mb", type=float, required=True)
    args = parser.parse_args()

    metadata = json.loads(args.metadata.read_text(encoding="utf-8"))
    if metadata.get("class_id") != "NAV_001":
        raise SystemExit("Metadata is not for NAV_001")
    if not args.model.is_file():
        raise SystemExit("INT8 model file is missing")
    model_size = args.model.stat().st_size
    model_sha = sha256_file(args.model)
    if metadata.get("model_sha256") != model_sha:
        raise SystemExit("Model SHA-256 does not match the exported metadata")

    validation = metadata.get("validation")
    if not isinstance(validation, dict):
        raise SystemExit("Missing held-out validation metrics")
    precision = float(validation.get("precision", -1))
    recall = float(validation.get("recall", -1))
    threshold = float(validation.get("threshold", -1))
    if not all(value == value and abs(value) != float("inf") for value in (
        precision, recall, threshold, args.p95_latency_ms, args.peak_ram_mb
    )):
        raise SystemExit("All recorded metrics must be finite numbers")

    device_pass = (
        args.p95_latency_ms >= 0
        and args.p95_latency_ms <= 150.0
        and args.peak_ram_mb >= 0
        and args.peak_ram_mb <= 64.0
    )
    accuracy_pass = precision >= 0.95 and recall >= 0.85 and 0.05 <= threshold <= 0.99
    size_pass = 0 < model_size <= MAX_MODEL_BYTES

    validation.update({
        "p95_latency_ms": args.p95_latency_ms,
        "peak_ram_mb": args.peak_ram_mb,
        "device_benchmark_status": "measured_on_android_device",
        "qualified": bool(device_pass and accuracy_pass and size_pass),
        "qualification_checks": {
            "test_precision_at_least_0_95": precision >= 0.95,
            "test_recall_at_least_0_85": recall >= 0.85,
            "p95_latency_at_most_150_ms": device_pass and args.p95_latency_ms <= 150.0,
            "peak_ram_at_most_64_mb": device_pass and args.peak_ram_mb <= 64.0,
            "int8_model_at_most_5mb": size_pass,
        },
    })
    metadata["model_size_bytes"] = model_size
    metadata["model_sha256"] = model_sha
    args.metadata.write_text(json.dumps(metadata, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({
        "qualified": validation["qualified"],
        "model_size_bytes": model_size,
        "validation": validation,
    }, ensure_ascii=False, indent=2))
    if not validation["qualified"]:
        raise SystemExit("NAV_001 did not meet all release gates; Android installation must remain blocked.")


if __name__ == "__main__":
    main()
