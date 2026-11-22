#!/usr/bin/env python3
"""Validate COCO GUI annotations, source-app splits and class coverage before training."""
from __future__ import annotations

import argparse
import json
import math
from collections import Counter
from pathlib import Path


def read_coco(path: Path, expected_classes: dict[int, str]):
    payload = json.loads(path.read_text(encoding="utf-8"))
    categories = {int(item["id"]): item["name"] for item in payload.get("categories", [])}
    if set(categories) != set(range(1, 301)):
        raise ValueError(f"{path}: category IDs must be exactly 1..300")
    if any(categories[class_id] != expected_classes[class_id] for class_id in expected_classes):
        raise ValueError(f"{path}: category names must exactly match canonical Sahab class IDs")
    images = {int(item["id"]): item for item in payload.get("images", [])}
    if not images:
        raise ValueError(f"{path}: no images found")
    counts = Counter()
    for annotation in payload.get("annotations", []):
        image_id = int(annotation["image_id"])
        category_id = int(annotation["category_id"])
        if image_id not in images:
            raise ValueError(f"{path}: annotation references missing image_id {image_id}")
        if category_id not in categories:
            raise ValueError(f"{path}: unknown category_id {category_id}")
        bbox = annotation.get("bbox", [])
        if len(bbox) != 4 or any(not math.isfinite(float(value)) for value in bbox):
            raise ValueError(f"{path}: invalid bbox in annotation {annotation.get('id')}")
        x, y, width, height = map(float, bbox)
        image = images[image_id]
        image_width, image_height = int(image.get("width", 0)), int(image.get("height", 0))
        if image_width <= 0 or image_height <= 0:
            raise ValueError(f"{path}: image {image_id} has invalid dimensions")
        if x < 0 or y < 0 or width <= 0 or height <= 0:
            raise ValueError(f"{path}: invalid bbox geometry in annotation {annotation.get('id')}")
        if x + width > image_width + 1 or y + height > image_height + 1:
            raise ValueError(f"{path}: bbox exceeds image bounds in annotation {annotation.get('id')}")
        counts[category_id] += 1
    return payload, images, counts


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--train-json", type=Path, required=True)
    parser.add_argument("--val-json", type=Path, required=True)
    parser.add_argument("--train-images", type=Path, required=True)
    parser.add_argument("--val-images", type=Path, required=True)
    parser.add_argument("--class-map", type=Path, required=True)
    parser.add_argument("--min-train", type=int, default=50)
    parser.add_argument("--min-val", type=int, default=10)
    parser.add_argument("--report", type=Path, default=Path("dataset-validation.json"))
    args = parser.parse_args()

    class_map = json.loads(args.class_map.read_text(encoding="utf-8"))["classes"]
    expected = {int(item["train_id"]): item["class_id"] for item in class_map}
    if set(expected) != set(range(1, 301)) or len(set(expected.values())) != 300:
        raise SystemExit("Class map must define 300 unique IDs with train_id 1..300")

    train, train_images, train_counts = read_coco(args.train_json, expected)
    val, val_images, val_counts = read_coco(args.val_json, expected)
    for split_name, images, root in (
        ("train", train_images, args.train_images),
        ("validation", val_images, args.val_images),
    ):
        missing = [
            item["file_name"] for item in images.values()
            if not (root / item["file_name"]).is_file()
        ]
        if missing:
            raise SystemExit(
                f"{split_name}: {len(missing)} image files are missing; "
                f"first missing: {missing[0]}"
            )

    train_apps = {
        str(item.get("source_app", "")).strip()
        for item in train_images.values()
    }
    val_apps = {
        str(item.get("source_app", "")).strip()
        for item in val_images.values()
    }
    if "" in train_apps or "" in val_apps:
        raise SystemExit("Every image must include source_app for leakage-safe split checks")
    overlap = train_apps & val_apps
    if overlap:
        raise SystemExit(
            "Source-app leakage: the same app occurs in train and validation: "
            + ", ".join(sorted(overlap)[:10])
        )

    insufficient = []
    supported = 0
    for train_id in range(1, 301):
        train_count = train_counts[train_id]
        val_count = val_counts[train_id]
        if train_count and val_count:
            supported += 1
        if train_count < args.min_train or val_count < args.min_val:
            insufficient.append({
                "train_id": train_id,
                "class_id": expected[train_id],
                "train_annotations": train_count,
                "validation_annotations": val_count,
            })

    report = {
        "images_train": len(train_images),
        "images_validation": len(val_images),
        "apps_train": len(train_apps),
        "apps_validation": len(val_apps),
        "classes_with_both_splits": supported,
        "classes_total": 300,
        "minimum_train_annotations_per_class": args.min_train,
        "minimum_validation_annotations_per_class": args.min_val,
        "classes_below_minimum": insufficient,
        "ready_for_full_300_class_training": not insufficient,
    }
    args.report.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps(report, ensure_ascii=False, indent=2))
    if insufficient:
        raise SystemExit(
            f"Dataset is not ready: {len(insufficient)} classes lack the required "
            "annotation support. Do not train or claim full 300-class coverage yet."
        )


if __name__ == "__main__":
    main()
