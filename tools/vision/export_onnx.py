#!/usr/bin/env python3
"""Export a trained Sahab detector with per-region 300-class logits for Android."""
from __future__ import annotations

import argparse
import json
from pathlib import Path

import torch
from torch import nn
from torchvision.models.detection import fasterrcnn_mobilenet_v3_large_fpn
from torchvision.models.detection.faster_rcnn import FastRCNNPredictor


NUM_CLASSES = 300
INPUT_SIZE = 960
MAX_REGIONS = 300


class SahabRegionLogitExport(nn.Module):
    """Return boxes, confidence, zero-based class IDs and foreground logits."""

    def __init__(self, model: nn.Module):
        super().__init__()
        self.model = model

    def forward(self, image):
        image_list, _ = self.model.transform([image[0]], None)
        features = self.model.backbone(image_list.tensors)
        proposals, _ = self.model.rpn(image_list, features, None)
        pooled = self.model.roi_heads.box_roi_pool(
            features, proposals, image_list.image_sizes
        )
        representations = self.model.roi_heads.box_head(pooled)
        class_logits, box_regression = self.model.roi_heads.box_predictor(representations)

        foreground_probabilities = torch.softmax(class_logits, dim=1)[:, 1:]
        scores, labels = foreground_probabilities.max(dim=1)
        decoded_boxes = self.model.roi_heads.box_coder.decode(box_regression, proposals)
        proposal_indices = torch.arange(labels.shape[0], device=labels.device)
        selected_boxes = decoded_boxes[proposal_indices, labels + 1]

        top_scores, top_indices = torch.topk(scores, k=MAX_REGIONS)
        return (
            selected_boxes[top_indices],
            top_scores,
            labels[top_indices],
            class_logits[top_indices, 1:],
        )


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--checkpoint", type=Path, required=True)
    parser.add_argument("--output", type=Path, default=Path("sahab_vision_300.onnx"))
    args = parser.parse_args()

    checkpoint = torch.load(args.checkpoint, map_location="cpu", weights_only=False)
    if checkpoint.get("num_classes") != NUM_CLASSES:
        raise SystemExit("Checkpoint is not a 300-class Sahab detector")
    if not checkpoint.get("class_posterior_calibrated", False):
        raise SystemExit("Refusing export: class posterior has not been calibrated")
    if not checkpoint.get("class_map") or len(checkpoint["class_map"]) != NUM_CLASSES:
        raise SystemExit("Checkpoint is missing the canonical 300-class map")

    model = fasterrcnn_mobilenet_v3_large_fpn(
        weights=None,
        weights_backbone=None,
        box_detections_per_img=MAX_REGIONS,
        box_score_thresh=0.01,
    )
    in_features = model.roi_heads.box_predictor.cls_score.in_features
    model.roi_heads.box_predictor = FastRCNNPredictor(in_features, NUM_CLASSES + 1)
    model.load_state_dict(checkpoint["state_dict"], strict=True)
    model.transform.min_size = (INPUT_SIZE,)
    model.transform.max_size = INPUT_SIZE
    model.eval()

    wrapper = SahabRegionLogitExport(model).eval()
    sample = torch.zeros((1, 3, INPUT_SIZE, INPUT_SIZE), dtype=torch.float32)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    torch.onnx.export(
        wrapper,
        sample,
        str(args.output),
        input_names=["screen_rgb"],
        output_names=["boxes_xyxy", "scores", "class_ids", "class_logits"],
        opset_version=17,
        do_constant_folding=True,
        input_names=["screen_rgb"],
        dynamic_axes=None,
    )

    import onnx
    import onnxruntime as ort

    graph = onnx.load(str(args.output))
    onnx.checker.check_model(graph)
    session = ort.InferenceSession(str(args.output), providers=["CPUExecutionProvider"])
    outputs = session.run(None, {"screen_rgb": sample.numpy()})
    boxes, scores, labels, logits = outputs
    if boxes.shape != (MAX_REGIONS, 4):
        raise SystemExit(f"Unexpected boxes shape: {boxes.shape}")
    if scores.shape != (MAX_REGIONS,) or labels.shape != (MAX_REGIONS,):
        raise SystemExit("Unexpected confidence or class ID output shape")
    if logits.shape != (MAX_REGIONS, NUM_CLASSES):
        raise SystemExit(f"Unexpected class-logit shape: {logits.shape}")

    metadata = {
        "architecture": "torchvision-fasterrcnn-mobilenet-v3-large-fpn",
        "input": [1, 3, INPUT_SIZE, INPUT_SIZE],
        "input_color": "RGB",
        "input_range": [0.0, 1.0],
        "outputs": {
            "boxes_xyxy": "float32 model-input pixel coordinates",
            "scores": "foreground probability before Sahab temperature calibration",
            "class_ids": "int64 zero-based IDs 0..299",
            "class_logits": "float32 foreground logits for all 300 classes",
        },
        "class_temperature": float(checkpoint["class_temperature"]),
        "class_posterior_calibrated": True,
        "class_map": checkpoint["class_map"],
        "validation": checkpoint.get("validation", {}),
    }
    args.output.with_suffix(".metadata.json").write_text(
        json.dumps(metadata, ensure_ascii=False, indent=2), encoding="utf-8"
    )
    print(json.dumps({
        "onnx": str(args.output),
        "bytes": args.output.stat().st_size,
        "class_temperature": metadata["class_temperature"],
        "smoke_test": "passed",
    }, ensure_ascii=False))


if __name__ == "__main__":
    main()
