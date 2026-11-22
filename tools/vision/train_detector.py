#!/usr/bin/env python3
"""Train Sahab's 300-class GUI detector from reviewed COCO-format annotations.

This script deliberately does not download or silently relabel datasets.
Input annotations must already be licensed, mapped to the exact Sahab class IDs,
and split by source application before training.
"""
from __future__ import annotations

import argparse
import json
import math
import random
import time
from collections import Counter, defaultdict
from pathlib import Path
from typing import Any

import torch
from PIL import Image, ImageEnhance
from torch.utils.data import DataLoader, Dataset, WeightedRandomSampler
from torchvision.models.detection import (
    FasterRCNN_MobileNet_V3_Large_FPN_Weights,
    fasterrcnn_mobilenet_v3_large_fpn,
)
from torchvision.models.detection.faster_rcnn import FastRCNNPredictor
from torchvision.ops import box_iou


NUM_CLASSES = 300
BACKGROUND_LABEL = 0


def seed_everything(seed: int) -> None:
    random.seed(seed)
    torch.manual_seed(seed)
    if torch.cuda.is_available():
        torch.cuda.manual_seed_all(seed)


def load_class_map(path: Path) -> dict[int, str]:
    payload = json.loads(path.read_text(encoding="utf-8"))
    classes = payload.get("classes", [])
    mapping = {int(item["train_id"]): str(item["class_id"]) for item in classes}
    expected = set(range(1, NUM_CLASSES + 1))
    if set(mapping) != expected or len(set(mapping.values())) != NUM_CLASSES:
        raise ValueError("class_map.json must map train_id 1..300 to 300 unique Sahab IDs")
    return mapping


class CocoGuiDataset(Dataset):
    def __init__(self, image_root: Path, annotation_file: Path, training: bool, class_map: dict[int, str]):
        self.image_root = image_root
        self.training = training
        payload = json.loads(annotation_file.read_text(encoding="utf-8"))
        categories = {int(item["id"]): str(item["name"]) for item in payload["categories"]}
        if set(categories) != set(range(1, NUM_CLASSES + 1)):
            raise ValueError(f"{annotation_file}: categories must contain IDs 1..300 exactly")
        if any(categories[class_id] != class_map[class_id] for class_id in class_map):
            raise ValueError(f"{annotation_file}: category names differ from canonical Sahab class map")
        self.images = {int(item["id"]): item for item in payload["images"]}
        self.annotations: dict[int, list[dict[str, Any]]] = defaultdict(list)
        for annotation in payload["annotations"]:
            if annotation.get("iscrowd", 0):
                continue
            category_id = int(annotation["category_id"])
            if category_id not in categories:
                raise ValueError(f"Unknown category_id {category_id}")
            self.annotations[int(annotation["image_id"])].append(annotation)
        self.image_ids = sorted(self.images)
        if not self.image_ids:
            raise ValueError(f"No images in {annotation_file}")

    def __len__(self) -> int:
        return len(self.image_ids)

    def __getitem__(self, index: int):
        image_id = self.image_ids[index]
        metadata = self.images[image_id]
        image_path = self.image_root / metadata["file_name"]
        image = Image.open(image_path).convert("RGB")
        width, height = image.size
        boxes, labels, areas = [], [], []
        for item in self.annotations.get(image_id, []):
            x, y, box_width, box_height = map(float, item["bbox"])
            left, top = max(0.0, x), max(0.0, y)
            right = min(float(width), x + box_width)
            bottom = min(float(height), y + box_height)
            if right <= left or bottom <= top:
                continue
            boxes.append([left, top, right, bottom])
            labels.append(int(item["category_id"]))
            areas.append((right - left) * (bottom - top))

        if self.training:
            # No horizontal flip: it can change the meaning of directional UI icons.
            if random.random() < 0.35:
                image = ImageEnhance.Brightness(image).enhance(random.uniform(0.82, 1.18))
            if random.random() < 0.25:
                image = ImageEnhance.Contrast(image).enhance(random.uniform(0.85, 1.15))

        tensor = torch.from_numpy(__import__("numpy").array(image)).permute(2, 0, 1).float() / 255.0
        target = {
            "boxes": torch.tensor(boxes, dtype=torch.float32).reshape(-1, 4),
            "labels": torch.tensor(labels, dtype=torch.int64),
            "image_id": torch.tensor([image_id], dtype=torch.int64),
            "area": torch.tensor(areas, dtype=torch.float32),
            "iscrowd": torch.zeros((len(labels),), dtype=torch.int64),
        }
        return tensor, target


def build_class_balanced_sampler(dataset: CocoGuiDataset) -> WeightedRandomSampler:
    """Oversample images containing rare classes without duplicating annotations."""
    frequencies = Counter(
        int(annotation["category_id"])
        for annotations in dataset.annotations.values()
        for annotation in annotations
    )
    weights = []
    for image_id in dataset.image_ids:
        classes = {
            int(annotation["category_id"])
            for annotation in dataset.annotations.get(image_id, [])
        }
        if not classes:
            weights.append(0.05)
            continue
        weights.append(
            sum(1.0 / math.sqrt(max(1, frequencies[class_id])) for class_id in classes)
            / len(classes)
        )
    return WeightedRandomSampler(weights, num_samples=len(weights), replacement=True)


def collate(batch):
    return tuple(zip(*batch))


def build_model() -> torch.nn.Module:
    model = fasterrcnn_mobilenet_v3_large_fpn(
        weights=FasterRCNN_MobileNet_V3_Large_FPN_Weights.DEFAULT,
        box_detections_per_img=300,
        box_score_thresh=0.01,
    )
    in_features = model.roi_heads.box_predictor.cls_score.in_features
    model.roi_heads.box_predictor = FastRCNNPredictor(in_features, NUM_CLASSES + 1)
    return model


def move_batch(batch, device):
    images, targets = batch
    return [image.to(device) for image in images], [
        {key: value.to(device) for key, value in target.items()} for target in targets
    ]


def train_epoch(model, loader, optimizer, device, scaler, epoch: int) -> float:
    model.train()
    losses_seen = []
    for batch in loader:
        images, targets = move_batch(batch, device)
        optimizer.zero_grad(set_to_none=True)
        with torch.autocast(
            device_type=device.type,
            dtype=torch.float16,
            enabled=device.type == "cuda",
        ):
            losses = model(images, targets)
            total_loss = sum(losses.values())
        if not torch.isfinite(total_loss):
            raise RuntimeError(f"Non-finite training loss at epoch {epoch}: {losses}")
        scaler.scale(total_loss).backward()
        scaler.unscale_(optimizer)
        torch.nn.utils.clip_grad_norm_(model.parameters(), max_norm=5.0)
        scaler.step(optimizer)
        scaler.update()
        losses_seen.append(float(total_loss.detach().cpu()))
    return sum(losses_seen) / max(1, len(losses_seen))


def match_detections(prediction, target, iou_threshold: float = 0.5):
    pred_boxes = prediction["boxes"].detach().cpu()
    pred_labels = prediction["labels"].detach().cpu()
    pred_scores = prediction["scores"].detach().cpu()
    gt_boxes = target["boxes"].detach().cpu()
    gt_labels = target["labels"].detach().cpu()

    order = torch.argsort(pred_scores, descending=True)
    used_gt: set[int] = set()
    records = []
    for pred_index in order.tolist():
        class_id = int(pred_labels[pred_index])
        candidates = torch.where(gt_labels == class_id)[0]
        best_gt, best_iou = None, 0.0
        if len(candidates):
            overlaps = box_iou(pred_boxes[pred_index].reshape(1, 4), gt_boxes[candidates])[0]
            value, offset = torch.max(overlaps, dim=0)
            best_iou = float(value)
            best_gt = int(candidates[int(offset)])
        true_positive = (
            best_gt is not None and best_iou >= iou_threshold and best_gt not in used_gt
        )
        if true_positive:
            used_gt.add(best_gt)
        records.append((class_id, float(pred_scores[pred_index]), int(true_positive)))
    false_negatives = Counter(int(label) for index, label in enumerate(gt_labels) if index not in used_gt)
    return records, false_negatives


@torch.no_grad()
def evaluate(model, loader, device):
    model.eval()
    records = []
    false_negatives = Counter()
    ground_truth_counts = Counter()
    for batch in loader:
        images, targets = move_batch(batch, device)
        predictions = model(images)
        for prediction, target in zip(predictions, targets):
            ground_truth_counts.update(int(value) for value in target["labels"].cpu().tolist())
            image_records, image_fn = match_detections(prediction, target)
            records.extend(image_records)
            false_negatives.update(image_fn)
    return records, false_negatives, ground_truth_counts


def metrics(records, false_negatives, ground_truth_counts):
    counts = defaultdict(lambda: [0, 0, 0])
    for class_id, score, is_tp in records:
        if is_tp:
            counts[class_id][0] += 1
        else:
            counts[class_id][1] += 1
    for class_id, amount in false_negatives.items():
        counts[class_id][2] += amount

    per_class = {}
    f1_values = []
    for class_id in range(1, NUM_CLASSES + 1):
        tp, fp, fn = counts[class_id]
        precision = tp / max(1, tp + fp)
        recall = tp / max(1, tp + fn)
        f1 = 2 * precision * recall / max(1e-12, precision + recall)
        support = int(ground_truth_counts[class_id])
        if support:
            f1_values.append(f1)
        per_class[str(class_id)] = {
            "support": support, "tp": tp, "fp": fp, "fn": fn,
            "precision": precision, "recall": recall, "f1": f1,
            "qualified": support >= 20 and precision >= 0.95 and recall >= 0.85,
        }
    return {
        "macro_f1_present_classes": sum(f1_values) / max(1, len(f1_values)),
        "classes_with_validation_support": len(f1_values),
        "classes_total": NUM_CLASSES,
        "per_class": per_class,
    }


def fit_detection_confidence_temperature(records) -> float:
    if not records:
        return 1.0
    scores = torch.tensor([min(0.9999, max(0.0001, item[1])) for item in records])
    labels = torch.tensor([float(item[2]) for item in records])
    logits = torch.logit(scores)
    log_temperature = torch.nn.Parameter(torch.zeros(()))
    optimizer = torch.optim.LBFGS([log_temperature], lr=0.1, max_iter=80)

    def closure():
        optimizer.zero_grad()
        temperature = log_temperature.exp().clamp(0.05, 20.0)
        loss = torch.nn.functional.binary_cross_entropy_with_logits(logits / temperature, labels)
        loss.backward()
        return loss

    optimizer.step(closure)
    return float(log_temperature.detach().exp().clamp(0.05, 20.0))


@torch.no_grad()
def collect_positive_roi_logits(model, loader, device):
    """Collect foreground class logits from proposals matched to held-out GT boxes."""
    model.eval()
    collected_logits, collected_labels = [], []
    for batch in loader:
        images, targets = move_batch(batch, device)
        image_list, transformed_targets = model.transform(images, targets)
        features = model.backbone(image_list.tensors)
        proposals, _ = model.rpn(image_list, features, None)
        pooled = model.roi_heads.box_roi_pool(features, proposals, image_list.image_sizes)
        representations = model.roi_heads.box_head(pooled)
        class_logits, _ = model.roi_heads.box_predictor(representations)
        proposal_lengths = [len(item) for item in proposals]
        split_logits = torch.split(class_logits, proposal_lengths)

        for proposal_boxes, logits, target in zip(
            proposals, split_logits, transformed_targets
        ):
            gt_boxes = target["boxes"]
            gt_labels = target["labels"]
            if not len(proposal_boxes) or not len(gt_boxes):
                continue
            overlaps = box_iou(proposal_boxes, gt_boxes)
            best_iou, best_gt = overlaps.max(dim=1)
            positive = torch.where(best_iou >= 0.50)[0]
            if not len(positive):
                continue
            # Bound calibration memory while retaining the best-matching proposals.
            if len(positive) > 256:
                positive = positive[torch.argsort(best_iou[positive], descending=True)[:256]]
            foreground_logits = logits[positive, 1:]
            foreground_labels = gt_labels[best_gt[positive]] - 1
            collected_logits.append(foreground_logits.detach().float().cpu())
            collected_labels.append(foreground_labels.detach().long().cpu())

    if not collected_logits:
        return torch.empty((0, NUM_CLASSES)), torch.empty((0,), dtype=torch.long)
    return torch.cat(collected_logits), torch.cat(collected_labels)


def fit_class_posterior_temperature(class_logits, class_labels) -> float:
    """Fit temperature with multiclass NLL on held-out positive proposals."""
    if class_logits.numel() == 0 or class_labels.numel() == 0:
        return 1.0
    log_temperature = torch.nn.Parameter(torch.zeros(()))
    optimizer = torch.optim.LBFGS([log_temperature], lr=0.1, max_iter=80)

    def closure():
        optimizer.zero_grad()
        temperature = log_temperature.exp().clamp(0.05, 20.0)
        loss = torch.nn.functional.cross_entropy(class_logits / temperature, class_labels)
        loss.backward()
        return loss

    optimizer.step(closure)
    return float(log_temperature.detach().exp().clamp(0.05, 20.0))


def multiclass_expected_calibration_error(class_logits, class_labels, temperature, bins=15):
    if class_logits.numel() == 0:
        return 1.0
    probabilities = torch.softmax(class_logits / temperature, dim=1)
    confidence, prediction = probabilities.max(dim=1)
    correct = prediction.eq(class_labels).float()
    error = 0.0
    for index in range(bins):
        low, high = index / bins, (index + 1) / bins
        mask = (confidence >= low) & (
            confidence < high if index < bins - 1 else confidence <= high
        )
        if mask.any():
            error += float(mask.float().mean()) * abs(
                float(confidence[mask].mean()) - float(correct[mask].mean())
            )
    return error


def expected_calibration_error(records, temperature: float, bins: int = 15) -> float:
    if not records:
        return 1.0
    scores = torch.tensor([min(0.9999, max(0.0001, item[1])) for item in records])
    labels = torch.tensor([float(item[2]) for item in records])
    calibrated = torch.sigmoid(torch.logit(scores) / temperature)
    error = 0.0
    for index in range(bins):
        low, high = index / bins, (index + 1) / bins
        mask = (calibrated >= low) & (calibrated < high if index < bins - 1 else calibrated <= high)
        if mask.any():
            error += float(mask.float().mean()) * abs(
                float(calibrated[mask].mean()) - float(labels[mask].mean())
            )
    return error


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--train-images", type=Path, required=True)
    parser.add_argument("--train-json", type=Path, required=True)
    parser.add_argument("--val-images", type=Path, required=True)
    parser.add_argument("--val-json", type=Path, required=True)
    parser.add_argument("--class-map", type=Path, required=True)
    parser.add_argument("--output", type=Path, default=Path("artifacts/sahab-vision"))
    parser.add_argument("--epochs", type=int, default=60)
    parser.add_argument("--batch-size", type=int, default=8)
    parser.add_argument("--workers", type=int, default=4)
    parser.add_argument("--learning-rate", type=float, default=0.0002)
    parser.add_argument("--seed", type=int, default=20261122)
    args = parser.parse_args()

    if args.epochs < 1 or args.batch_size < 1:
        raise ValueError("epochs and batch-size must be positive")
    class_map = load_class_map(args.class_map)
    seed_everything(args.seed)
    device = torch.device("cuda" if torch.cuda.is_available() else "cpu")
    if device.type != "cuda":
        raise RuntimeError(
            "Refusing an accidental CPU training run. Use a CUDA GPU; "
            "CPU is reserved for data validation and inference checks."
        )

    train_data = CocoGuiDataset(args.train_images, args.train_json, training=True, class_map=class_map)
    val_data = CocoGuiDataset(args.val_images, args.val_json, training=False, class_map=class_map)
    train_sampler = build_class_balanced_sampler(train_data)
    train_loader = DataLoader(
        train_data, batch_size=args.batch_size, sampler=train_sampler,
        num_workers=args.workers, pin_memory=True, collate_fn=collate,
        persistent_workers=args.workers > 0,
    )
    val_loader = DataLoader(
        val_data, batch_size=max(1, args.batch_size // 2), shuffle=False,
        num_workers=args.workers, pin_memory=True, collate_fn=collate,
        persistent_workers=args.workers > 0,
    )

    model = build_model().to(device)
    optimizer = torch.optim.AdamW(
        [parameter for parameter in model.parameters() if parameter.requires_grad],
        lr=args.learning_rate, weight_decay=0.0001,
    )
    scheduler = torch.optim.lr_scheduler.CosineAnnealingLR(optimizer, T_max=args.epochs)
    scaler = torch.amp.GradScaler("cuda")
    args.output.mkdir(parents=True, exist_ok=True)
    best_f1 = -1.0
    history = []

    for epoch in range(1, args.epochs + 1):
        started = time.time()
        loss = train_epoch(model, train_loader, optimizer, device, scaler, epoch)
        records, false_negatives, gt_counts = evaluate(model, val_loader, device)
        report = metrics(records, false_negatives, gt_counts)
        scheduler.step()
        row = {
            "epoch": epoch, "train_loss": loss,
            "validation_macro_f1": report["macro_f1_present_classes"],
            "validation_classes_with_support": report["classes_with_validation_support"],
            "seconds": round(time.time() - started, 2),
        }
        history.append(row)
        print(json.dumps(row, ensure_ascii=False), flush=True)

        if row["validation_macro_f1"] > best_f1:
            best_f1 = row["validation_macro_f1"]
            detection_temperature = fit_detection_confidence_temperature(records)
            class_logits, class_targets = collect_positive_roi_logits(model, val_loader, device)
            class_temperature = fit_class_posterior_temperature(class_logits, class_targets)
            class_calibrated = class_logits.numel() > 0
            report["detection_confidence_calibration"] = {
                "temperature": detection_temperature,
                "expected_calibration_error": expected_calibration_error(records, detection_temperature),
                "method": "held-out detections matched to GT at IoU 0.50",
            }
            report["class_posterior_calibration"] = {
                "temperature": class_temperature,
                "expected_calibration_error": multiclass_expected_calibration_error(
                    class_logits, class_targets, class_temperature
                ),
                "matched_validation_proposals": int(class_targets.numel()),
                "method": "multiclass NLL on held-out RPN proposals matched to GT at IoU 0.50",
                "calibrated": class_calibrated,
            }
            checkpoint = {
                "state_dict": model.state_dict(),
                "num_classes": NUM_CLASSES,
                "class_map": class_map,
                "class_temperature": class_temperature,
                "class_posterior_calibrated": class_calibrated,
                "detection_confidence_temperature": detection_temperature,
                "validation": report,
                "epoch": epoch,
                "architecture": "torchvision-fasterrcnn-mobilenet-v3-large-fpn",
            }
            torch.save(checkpoint, args.output / "best_checkpoint.pt")
            (args.output / "validation_report.json").write_text(
                json.dumps(report, indent=2), encoding="utf-8"
            )
        (args.output / "training_history.json").write_text(
            json.dumps(history, indent=2), encoding="utf-8"
        )

    print(f"Best validation macro-F1: {best_f1:.4f}")
    print(f"Artifacts: {args.output.resolve()}")


if __name__ == "__main__":
    main()
