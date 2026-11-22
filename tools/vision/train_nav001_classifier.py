#!/usr/bin/env python3
"""Train a compact binary Back-vs-not-Back candidate-crop classifier.

The classifier is intended to score candidate regions supplied by Android
Accessibility/OCR geometry. It does not search an entire screen for boxes.
All samples must be human-reviewed, rights-approved and split by app/template
family into train, validation and test before this script will train.
"""
from __future__ import annotations

import argparse
import json
import random
from collections import Counter, defaultdict
from pathlib import Path
from typing import Any

import numpy as np
import torch
from PIL import Image, ImageEnhance, ImageOps
from torch import nn
from torch.utils.data import DataLoader, Dataset, WeightedRandomSampler
from torchvision.models import MobileNet_V3_Small_Weights, mobilenet_v3_small

from audit_dataset_provenance import (
    APPROVED_RIGHTS,
    REVIEWED_ANNOTATION,
    load_json,
    safe_image_path,
    sha256_file,
    source_registry,
)


LABELS = {"not_back": 0, "back": 1}
IMAGE_SIZE = 224
IMAGENET_MEAN = np.asarray([0.485, 0.456, 0.406], dtype=np.float32).reshape(1, 1, 3)
IMAGENET_STD = np.asarray([0.229, 0.224, 0.225], dtype=np.float32).reshape(1, 1, 3)


def seed_everything(seed: int) -> None:
    random.seed(seed)
    np.random.seed(seed)
    torch.manual_seed(seed)
    if torch.cuda.is_available():
        torch.cuda.manual_seed_all(seed)


def validate_manifest(manifest_path: Path, image_root: Path, sources_path: Path):
    payload = load_json(manifest_path)
    if payload.get("schema_version") != 1:
        raise ValueError("NAV_001 manifest schema_version must be 1")
    samples = payload.get("samples")
    if not isinstance(samples, list) or not samples:
        raise ValueError("NAV_001 manifest must contain samples")
    registry = source_registry(load_json(sources_path))

    seen_ids: set[str] = set()
    seen_hashes: dict[str, str] = {}
    apps_by_split: dict[str, set[str]] = defaultdict(set)
    groups_by_split: dict[str, set[str]] = defaultdict(set)
    hashes_by_split: dict[str, set[str]] = defaultdict(set)
    counts: dict[str, Counter[str]] = defaultdict(Counter)
    normalized = []

    for item in samples:
        sample_id = str(item.get("sample_id", "")).strip()
        split = str(item.get("split", "")).strip()
        label = str(item.get("label", "")).strip()
        source_id = str(item.get("source_id", "")).strip()
        source_app = str(item.get("source_app", "")).strip()
        source_group = str(item.get("source_group", "")).strip()
        license_id = str(item.get("license_id", "")).strip()
        declared_hash = str(item.get("image_sha256", "")).strip().lower()
        if not sample_id or sample_id in seen_ids:
            raise ValueError(f"Missing or duplicate sample_id: {sample_id!r}")
        seen_ids.add(sample_id)
        if split not in {"train", "val", "test"}:
            raise ValueError(f"{sample_id}: split must be train, val or test")
        if label not in LABELS:
            raise ValueError(f"{sample_id}: label must be one of {sorted(LABELS)}")
        if source_id not in registry:
            raise ValueError(f"{sample_id}: unknown source_id {source_id!r}")
        source = registry[source_id]
        if source.get("image_rights") != APPROVED_RIGHTS or source.get("annotation_rights") != APPROVED_RIGHTS:
            raise ValueError(f"{sample_id}: source rights are not approved for training")
        if license_id != source.get("license_id"):
            raise ValueError(f"{sample_id}: license_id does not match source registry")
        if not source_app:
            raise ValueError(f"{sample_id}: source_app/template-family is required")
        if not source_group:
            raise ValueError(f"{sample_id}: source_group/original-asset-family is required")
        if item.get("review_status") != REVIEWED_ANNOTATION:
            raise ValueError(f"{sample_id}: sample must be human_verified")
        for field in ("reviewer_id", "mapping_rationale", "provenance_id"):
            if not str(item.get(field, "")).strip():
                raise ValueError(f"{sample_id}: missing {field}")
        if len(declared_hash) != 64:
            raise ValueError(f"{sample_id}: image_sha256 must be a SHA-256 hex digest")

        image_path = safe_image_path(image_root, str(item.get("file_name", "")))
        if not image_path.is_file():
            raise ValueError(f"{sample_id}: image file is missing: {image_path}")
        actual_hash = sha256_file(image_path)
        if actual_hash != declared_hash:
            raise ValueError(f"{sample_id}: SHA-256 mismatch")
        if actual_hash in seen_hashes:
            raise ValueError(f"Duplicate image content: {sample_id} and {seen_hashes[actual_hash]}")
        seen_hashes[actual_hash] = sample_id
        apps_by_split[split].add(source_app)
        groups_by_split[split].add(source_group)
        hashes_by_split[split].add(actual_hash)
        counts[split][label] += 1
        normalized.append({**item, "_path": image_path, "_label_id": LABELS[label]})

    splits = ("train", "val", "test")
    for index, left in enumerate(splits):
        for right in splits[index + 1:]:
            overlap_apps = apps_by_split[left] & apps_by_split[right]
            overlap_groups = groups_by_split[left] & groups_by_split[right]
            overlap_hashes = hashes_by_split[left] & hashes_by_split[right]
            if overlap_apps:
                raise ValueError(
                    f"Template/app-family leakage between {left} and {right}: "
                    + ", ".join(sorted(overlap_apps)[:10])
                )
            if overlap_groups:
                raise ValueError(
                    f"Original-asset leakage between {left} and {right}: "
                    + ", ".join(sorted(overlap_groups)[:10])
                )
            if overlap_hashes:
                raise ValueError(f"Image-content leakage between {left} and {right}")

    for split in splits:
        for label in LABELS:
            if counts[split][label] == 0:
                raise ValueError(f"{split} split has no {label} samples")
    return normalized, counts, {
        "app_or_template_families": {key: sorted(value) for key, value in apps_by_split.items()},
        "original_asset_families": {key: sorted(value) for key, value in groups_by_split.items()},
    }


class CandidateCropDataset(Dataset):
    def __init__(self, samples: list[dict[str, Any]], training: bool):
        self.samples = samples
        self.training = training

    def __len__(self):
        return len(self.samples)

    def __getitem__(self, index: int):
        item = self.samples[index]
        with Image.open(item["_path"]) as source:
            image = ImageOps.pad(source.convert("RGB"), (IMAGE_SIZE, IMAGE_SIZE), method=Image.Resampling.LANCZOS, color=(16, 16, 16), centering=(0.5, 0.5))
        if self.training:
            # Preserve arrow direction and shape: deliberately no flips or rotations.
            if random.random() < 0.35:
                image = ImageEnhance.Brightness(image).enhance(random.uniform(0.88, 1.12))
            if random.random() < 0.25:
                image = ImageEnhance.Contrast(image).enhance(random.uniform(0.90, 1.10))
            if random.random() < 0.15:
                image = ImageEnhance.Color(image).enhance(random.uniform(0.90, 1.10))
        array = np.asarray(image, dtype=np.float32) / 255.0
        array = (array - IMAGENET_MEAN) / IMAGENET_STD
        tensor = torch.from_numpy(array).permute(2, 0, 1)
        return tensor, torch.tensor(item["_label_id"], dtype=torch.long)


def build_model(pretrained: bool = True) -> nn.Module:
    weights = MobileNet_V3_Small_Weights.DEFAULT if pretrained else None
    model = mobilenet_v3_small(weights=weights)
    in_features = model.classifier[-1].in_features
    model.classifier[-1] = nn.Linear(in_features, 2)
    return model


def make_loader(samples, training: bool, batch_size: int, workers: int):
    dataset = CandidateCropDataset(samples, training)
    if training:
        labels = [item["_label_id"] for item in samples]
        frequencies = Counter(labels)
        weights = [1.0 / frequencies[label] for label in labels]
        sampler = WeightedRandomSampler(weights, num_samples=len(weights), replacement=True)
        return DataLoader(dataset, batch_size=batch_size, sampler=sampler, num_workers=workers, pin_memory=torch.cuda.is_available())
    return DataLoader(dataset, batch_size=batch_size, shuffle=False, num_workers=workers, pin_memory=torch.cuda.is_available())


def evaluate(model, loader, device):
    model.eval()
    scores, labels = [], []
    with torch.no_grad():
        for images, targets in loader:
            logits = model(images.to(device))
            probabilities = torch.softmax(logits, dim=1)[:, 1]
            scores.extend(probabilities.cpu().tolist())
            labels.extend(targets.tolist())
    return np.asarray(scores, dtype=np.float64), np.asarray(labels, dtype=np.int64)


def choose_threshold(scores: np.ndarray, labels: np.ndarray, minimum_precision: float):
    candidates = sorted(set([0.05, 0.10, 0.15, 0.20, 0.25, 0.30, 0.35, 0.40, 0.45, 0.50, 0.55, 0.60, 0.65, 0.70, 0.75, 0.80, 0.85, 0.90, 0.95] + scores.tolist()))
    best = None
    for threshold in candidates:
        predicted = scores >= threshold
        tp = int(np.sum(predicted & (labels == 1)))
        fp = int(np.sum(predicted & (labels == 0)))
        fn = int(np.sum(~predicted & (labels == 1)))
        precision = tp / max(1, tp + fp)
        recall = tp / max(1, tp + fn)
        f1 = 2 * precision * recall / max(1e-12, precision + recall)
        if precision >= minimum_precision and (best is None or recall > best["recall"] or (recall == best["recall"] and f1 > best["f1"])):
            best = {"threshold": float(threshold), "precision": precision, "recall": recall, "f1": f1}
    if best is None:
        raise RuntimeError(
            f"Validation cannot meet required precision {minimum_precision:.3f}; refusing to calibrate."
        )
    return best


def score_metrics(scores, labels, threshold):
    predicted = scores >= threshold
    tp = int(np.sum(predicted & (labels == 1)))
    fp = int(np.sum(predicted & (labels == 0)))
    fn = int(np.sum(~predicted & (labels == 1)))
    tn = int(np.sum(~predicted & (labels == 0)))
    precision = tp / max(1, tp + fp)
    recall = tp / max(1, tp + fn)
    f1 = 2 * precision * recall / max(1e-12, precision + recall)
    return {
        "threshold": float(threshold), "tp": tp, "fp": fp, "fn": fn, "tn": tn,
        "precision": precision, "recall": recall, "f1": f1,
        "positive_support": int(np.sum(labels == 1)),
        "negative_support": int(np.sum(labels == 0)),
    }


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--dataset-root", type=Path, required=True)
    parser.add_argument("--manifest", type=Path, default=None)
    parser.add_argument("--sources-json", type=Path, required=True)
    parser.add_argument("--output", type=Path, default=Path("artifacts/nav001"))
    parser.add_argument("--epochs", type=int, default=50)
    parser.add_argument("--batch-size", type=int, default=32)
    parser.add_argument("--workers", type=int, default=4)
    parser.add_argument("--seed", type=int, default=20261122)
    parser.add_argument("--min-train-per-class", type=int, default=100)
    parser.add_argument("--min-eval-per-class", type=int, default=25)
    parser.add_argument("--minimum-validation-precision", type=float, default=0.95)
    parser.add_argument("--patience", type=int, default=8)
    parser.add_argument("--no-pretrained", action="store_true")
    args = parser.parse_args()

    if args.epochs < 1 or args.batch_size < 2:
        raise SystemExit("epochs must be positive and batch-size must be at least 2")
    manifest = args.manifest or args.dataset_root / "manifest.json"
    seed_everything(args.seed)
    samples, counts, app_splits = validate_manifest(manifest, args.dataset_root, args.sources_json)
    for label in LABELS:
        if counts["train"][label] < args.min_train_per_class:
            raise SystemExit(f"Insufficient train {label}: {counts['train'][label]} < {args.min_train_per_class}")
        for split in ("val", "test"):
            if counts[split][label] < args.min_eval_per_class:
                raise SystemExit(f"Insufficient {split} {label}: {counts[split][label]} < {args.min_eval_per_class}")

    train_samples = [item for item in samples if item["split"] == "train"]
    val_samples = [item for item in samples if item["split"] == "val"]
    test_samples = [item for item in samples if item["split"] == "test"]
    device = torch.device("cuda" if torch.cuda.is_available() else "cpu")
    if device.type != "cuda":
        raise SystemExit("A CUDA GPU is required for the approved high-capability training run; CPU fallback is intentionally disabled.")

    train_loader = make_loader(train_samples, True, args.batch_size, args.workers)
    val_loader = make_loader(val_samples, False, args.batch_size, args.workers)
    test_loader = make_loader(test_samples, False, args.batch_size, args.workers)

    model = build_model(pretrained=not args.no_pretrained).to(device)
    backbone_parameters = list(model.features.parameters())
    head_parameters = list(model.classifier.parameters())
    optimizer = torch.optim.AdamW(
        [{"params": backbone_parameters, "lr": 0.00008}, {"params": head_parameters, "lr": 0.0006}],
        weight_decay=0.0001,
    )
    scheduler = torch.optim.lr_scheduler.CosineAnnealingLR(optimizer, T_max=args.epochs)
    criterion = nn.CrossEntropyLoss(label_smoothing=0.03)
    scaler = torch.amp.GradScaler("cuda")
    best_f1 = -1.0
    stale_epochs = 0
    history = []
    args.output.mkdir(parents=True, exist_ok=True)

    for epoch in range(1, args.epochs + 1):
        model.train()
        epoch_losses = []
        for images, labels in train_loader:
            images = images.to(device, non_blocking=True)
            labels = labels.to(device, non_blocking=True)
            optimizer.zero_grad(set_to_none=True)
            with torch.autocast(device_type="cuda", dtype=torch.float16):
                logits = model(images)
                loss = criterion(logits, labels)
            if not torch.isfinite(loss):
                raise RuntimeError(f"Non-finite loss at epoch {epoch}")
            scaler.scale(loss).backward()
            scaler.unscale_(optimizer)
            torch.nn.utils.clip_grad_norm_(model.parameters(), 2.0)
            scaler.step(optimizer)
            scaler.update()
            epoch_losses.append(float(loss.detach().cpu()))
        scheduler.step()
        val_scores, val_labels = evaluate(model, val_loader, device)
        provisional = score_metrics(val_scores, val_labels, 0.5)
        history.append({
            "epoch": epoch,
            "train_loss": float(np.mean(epoch_losses)),
            "validation_f1_at_0_5": provisional["f1"],
            "validation_precision_at_0_5": provisional["precision"],
            "validation_recall_at_0_5": provisional["recall"],
        })
        if provisional["f1"] > best_f1:
            best_f1 = provisional["f1"]
            stale_epochs = 0
            torch.save({
                "state_dict": model.cpu().state_dict(),
                "architecture": "torchvision-mobilenet-v3-small",
                "labels": LABELS,
                "input_size": IMAGE_SIZE,
                "best_epoch": epoch,
            }, args.output / "best_checkpoint.pt")
            model.to(device)
        else:
            stale_epochs += 1
        print(json.dumps(history[-1]))
        if stale_epochs >= args.patience:
            break

    checkpoint = torch.load(args.output / "best_checkpoint.pt", map_location="cpu", weights_only=False)
    model = build_model(pretrained=False)
    model.load_state_dict(checkpoint["state_dict"], strict=True)
    model.to(device).eval()
    val_scores, val_labels = evaluate(model, val_loader, device)
    threshold = choose_threshold(val_scores, val_labels, args.minimum_validation_precision)
    test_scores, test_labels = evaluate(model, test_loader, device)
    test_report = score_metrics(test_scores, test_labels, threshold["threshold"])
    qualified = (
        test_report["precision"] >= args.minimum_validation_precision
        and test_report["recall"] >= 0.85
    )
    report = {
        "class_id": "NAV_001",
        "class_name": "Back",
        "architecture": "torchvision-mobilenet-v3-small",
        "input_size": IMAGE_SIZE,
        "training_device": str(device),
        "best_epoch": checkpoint["best_epoch"],
        "sample_counts": {split: dict(counts[split]) for split in ("train", "val", "test")},
        "source_app_families": app_splits,
        "validation_threshold_selection": threshold,
        "test_metrics": test_report,
        "release_gate": {
            "required_precision": args.minimum_validation_precision,
            "required_recall": 0.85,
            "qualified": qualified,
        },
        "note": "Test split was evaluated once after threshold selection on validation. No Android device latency or memory claim is made.",
    }
    (args.output / "training_history.json").write_text(json.dumps(history, indent=2), encoding="utf-8")
    (args.output / "validation_report.json").write_text(json.dumps(report, indent=2), encoding="utf-8")
    print(json.dumps(report, indent=2))
    if not qualified:
        raise SystemExit("NAV_001 failed the held-out test release gate; do not export for production.")


if __name__ == "__main__":
    main()
