"""Regression tests for the dataset rights and provenance gate."""
from __future__ import annotations

import hashlib
import json
import tempfile
import unittest
from pathlib import Path

from audit_dataset_provenance import audit_split, assert_split_isolation, source_registry


class DatasetProvenanceTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.root = Path(self.temp.name)
        self.image_root = self.root / "images"
        self.image_root.mkdir()
        self.image_bytes = b"SAHAB provenance test image"
        (self.image_root / "screen.png").write_bytes(self.image_bytes)
        self.digest = hashlib.sha256(self.image_bytes).hexdigest()
        self.registry_payload = {
            "schema_version": 1,
            "sources": [{
                "source_id": "approved_demo",
                "source_url": "https://example.org/dataset",
                "revision": "test-revision",
                "license_id": "CC-BY-4.0",
                "license_url": "https://creativecommons.org/licenses/by/4.0/",
                "rights_evidence": "Explicit test fixture permission",
                "image_rights": "approved_for_training",
                "annotation_rights": "approved_for_training",
            }],
        }
        self.coco = {
            "images": [{
                "id": 1,
                "file_name": "screen.png",
                "source_id": "approved_demo",
                "source_app": "demo.app",
                "license_id": "CC-BY-4.0",
                "image_sha256": self.digest,
            }],
            "annotations": [{
                "id": 1,
                "image_id": 1,
                "category_id": 1,
                "bbox": [1, 1, 4, 4],
                "review_status": "human_verified",
                "reviewer_id": "reviewer-1",
                "mapping_rationale": "Unambiguous visual and semantic match",
                "provenance_id": "annotation-source-1",
            }],
        }

    def tearDown(self):
        self.temp.cleanup()

    def test_approved_source_and_reviewed_annotation_pass(self):
        registry = source_registry(self.registry_payload)
        apps, hashes, stats = audit_split(
            "train", self._write_coco("train.json", self.coco),
            self.image_root, registry
        )
        self.assertEqual(apps, {"demo.app"})
        self.assertEqual(hashes, {self.digest})
        self.assertEqual(stats["reviewed_annotations"], 1)

    def test_unknown_image_rights_are_rejected(self):
        payload = json.loads(json.dumps(self.registry_payload))
        payload["sources"][0]["image_rights"] = "review_required"
        with self.assertRaisesRegex(ValueError, "image_rights"):
            source_registry(payload)

    def test_unreviewed_annotation_is_rejected(self):
        payload = json.loads(json.dumps(self.coco))
        payload["annotations"][0]["review_status"] = "machine_generated"
        with self.assertRaisesRegex(ValueError, "human_verified"):
            audit_split(
                "train", self._write_coco("unreviewed.json", payload),
                self.image_root, source_registry(self.registry_payload)
            )

    def test_image_hash_mismatch_is_rejected(self):
        payload = json.loads(json.dumps(self.coco))
        payload["images"][0]["image_sha256"] = "0" * 64
        with self.assertRaisesRegex(ValueError, "SHA-256 mismatch"):
            audit_split(
                "train", self._write_coco("bad-hash.json", payload),
                self.image_root, source_registry(self.registry_payload)
            )

    def test_path_traversal_is_rejected(self):
        payload = json.loads(json.dumps(self.coco))
        payload["images"][0]["file_name"] = "../outside.png"
        with self.assertRaisesRegex(ValueError, "Unsafe image"):
            audit_split(
                "train", self._write_coco("traversal.json", payload),
                self.image_root, source_registry(self.registry_payload)
            )

    def test_same_app_cannot_be_split_across_train_and_validation(self):
        with self.assertRaisesRegex(ValueError, "Application leakage"):
            assert_split_isolation({"demo.app"}, {"demo.app"}, {self.digest}, set())

    def test_identical_image_cannot_cross_split_boundary(self):
        with self.assertRaisesRegex(ValueError, "Image-content leakage"):
            assert_split_isolation({"train.app"}, {"validation.app"}, {self.digest}, {self.digest})

    def _write_coco(self, name, payload):
        path = self.root / name
        path.write_text(json.dumps(payload), encoding="utf-8")
        return path


if __name__ == "__main__":
    unittest.main()
