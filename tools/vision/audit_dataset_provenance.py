#!/usr/bin/env python3
"""Audit dataset rights, image integrity, annotation review and split isolation.

This gate runs before model training. It intentionally rejects unknown image
rights, unreviewed class mappings, duplicate image content across splits and
app-level leakage. A public download URL is not evidence of training rights.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import re
from collections import Counter
from pathlib import Path, PurePosixPath
from typing import Any


APPROVED_RIGHTS = "approved_for_training"
REVIEWED_ANNOTATION = "human_verified"
SHA256_RE = re.compile(r"^[0-9a-f]{64}$")


def load_json(path: Path) -> dict[str, Any]:
    payload = json.loads(path.read_text(encoding="utf-8"))
    if not isinstance(payload, dict):
        raise ValueError(f"{path}: expected a JSON object")
    return payload


def safe_image_path(root: Path, file_name: str) -> Path:
    relative = PurePosixPath(file_name)
    if relative.is_absolute() or not relative.parts or any(part in ("..", "") for part in relative.parts):
        raise ValueError(f"Unsafe image file_name: {file_name!r}")
    candidate = (root / Path(*relative.parts)).resolve()
    resolved_root = root.resolve()
    if candidate != resolved_root and resolved_root not in candidate.parents:
        raise ValueError(f"Image path escapes dataset root: {file_name!r}")
    return candidate


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def source_registry(payload: dict[str, Any]) -> dict[str, dict[str, Any]]:
    if payload.get("schema_version") != 1:
        raise ValueError("Source registry schema_version must be 1")
    sources = payload.get("sources")
    if not isinstance(sources, list) or not sources:
        raise ValueError("Source registry must contain a non-empty 'sources' list")
    registry: dict[str, dict[str, Any]] = {}
    for source in sources:
        source_id = str(source.get("source_id", "")).strip()
        if not source_id or source_id in registry:
            raise ValueError(f"Missing or duplicate source_id: {source_id!r}")
        for field in ("source_url", "revision", "license_id", "license_url", "rights_evidence"):
            if not str(source.get(field, "")).strip():
                raise ValueError(f"Source {source_id}: missing {field}")
        if source.get("image_rights") != APPROVED_RIGHTS:
            raise ValueError(
                f"Source {source_id}: image_rights must be explicitly "
                f"{APPROVED_RIGHTS}; current={source.get('image_rights')!r}"
            )
        if source.get("annotation_rights") != APPROVED_RIGHTS:
            raise ValueError(
                f"Source {source_id}: annotation_rights must be explicitly "
                f"{APPROVED_RIGHTS}; current={source.get('annotation_rights')!r}"
            )
        registry[source_id] = source
    return registry


def audit_split(
    split_name: str,
    annotation_path: Path,
    image_root: Path,
    registry: dict[str, dict[str, Any]],
) -> tuple[set[str], set[str], dict[str, int]]:
    payload = load_json(annotation_path)
    images = payload.get("images", [])
    annotations = payload.get("annotations", [])
    if not images:
        raise ValueError(f"{split_name}: no images found")

    image_ids = [int(item["id"]) for item in images]
    if len(image_ids) != len(set(image_ids)):
        raise ValueError(f"{split_name}: duplicate image IDs")

    apps: set[str] = set()
    hashes: set[str] = set()
    image_sources: dict[int, str] = {}
    for image in images:
        image_id = int(image["id"])
        source_id = str(image.get("source_id", "")).strip()
        app_id = str(image.get("source_app", "")).strip()
        license_id = str(image.get("license_id", "")).strip()
        declared_hash = str(image.get("image_sha256", "")).strip().lower()
        if source_id not in registry:
            raise ValueError(f"{split_name}: image {image_id} uses unregistered source {source_id!r}")
        source = registry[source_id]
        if not app_id:
            raise ValueError(f"{split_name}: image {image_id} is missing source_app")
        if license_id != str(source["license_id"]):
            raise ValueError(f"{split_name}: image {image_id} license_id does not match source registry")
        if not SHA256_RE.fullmatch(declared_hash):
            raise ValueError(f"{split_name}: image {image_id} needs a valid image_sha256")
        file_name = str(image.get("file_name", "")).strip()
        if not file_name:
            raise ValueError(f"{split_name}: image {image_id} is missing file_name")
        image_path = safe_image_path(image_root, file_name)
        if not image_path.is_file():
            raise ValueError(f"{split_name}: missing image file {image_path}")
        actual_hash = sha256_file(image_path)
        if actual_hash != declared_hash:
            raise ValueError(f"{split_name}: SHA-256 mismatch for image {image_id}")
        if actual_hash in hashes:
            raise ValueError(f"{split_name}: duplicate image content detected ({actual_hash})")
        apps.add(app_id)
        hashes.add(actual_hash)
        image_sources[image_id] = source_id

    reviewed_by_source: Counter[str] = Counter()
    for annotation in annotations:
        image_id = int(annotation["image_id"])
        if image_id not in image_sources:
            raise ValueError(f"{split_name}: annotation references unknown image {image_id}")
        if annotation.get("review_status") != REVIEWED_ANNOTATION:
            raise ValueError(
                f"{split_name}: annotation {annotation.get('id')} is not marked "
                f"{REVIEWED_ANNOTATION}"
            )
        if not str(annotation.get("reviewer_id", "")).strip():
            raise ValueError(f"{split_name}: annotation {annotation.get('id')} is missing reviewer_id")
        if not str(annotation.get("mapping_rationale", "")).strip():
            raise ValueError(f"{split_name}: annotation {annotation.get('id')} is missing mapping_rationale")
        if not str(annotation.get("provenance_id", "")).strip():
            raise ValueError(f"{split_name}: annotation {annotation.get('id')} is missing provenance_id")
        reviewed_by_source[image_sources[image_id]] += 1

    return apps, hashes, {
        "images": len(images),
        "annotations": len(annotations),
        "apps": len(apps),
        "reviewed_annotations": sum(reviewed_by_source.values()),
    }



def assert_split_isolation(
    train_apps: set[str],
    val_apps: set[str],
    train_hashes: set[str],
    val_hashes: set[str],
) -> None:
    overlap_apps = sorted(train_apps & val_apps)
    if overlap_apps:
        raise ValueError(
            "Application leakage between train and validation: "
            + ", ".join(overlap_apps[:20])
        )
    overlap_hashes = train_hashes & val_hashes
    if overlap_hashes:
        raise ValueError(
            f"Image-content leakage: {len(overlap_hashes)} identical images "
            "cross the split boundary"
        )


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--sources-json", type=Path, required=True)
    parser.add_argument("--train-json", type=Path, required=True)
    parser.add_argument("--val-json", type=Path, required=True)
    parser.add_argument("--train-images", type=Path, required=True)
    parser.add_argument("--val-images", type=Path, required=True)
    parser.add_argument("--report", type=Path, default=Path("dataset-provenance-report.json"))
    args = parser.parse_args()

    registry = source_registry(load_json(args.sources_json))
    train_apps, train_hashes, train_stats = audit_split(
        "train", args.train_json, args.train_images, registry
    )
    val_apps, val_hashes, val_stats = audit_split(
        "validation", args.val_json, args.val_images, registry
    )
    try:
        assert_split_isolation(train_apps, val_apps, train_hashes, val_hashes)
    except ValueError as error:
        raise SystemExit(str(error)) from error

    report = {
        "status": "passed",
        "sources_approved": len(registry),
        "train": train_stats,
        "validation": val_stats,
        "application_overlap": 0,
        "cross_split_duplicate_images": 0,
        "training_rights_checked": True,
        "human_review_required": True,
    }
    args.report.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps(report, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
