#!/usr/bin/env python3
"""Generate the canonical training label map from Sahab's Kotlin class catalog."""
from __future__ import annotations

import argparse
import json
import re
from pathlib import Path


GROUP_RE = re.compile(
    r'Group\(\s*code\s*=\s*"([^"]+)"\s*,\s*'
    r'category\s*=\s*"([^"]+)"\s*,\s*'
    r'priority\s*=\s*(\d+)\s*,\s*'
    r'entries\s*=\s*listOf\((.*?)\n\s*\)\s*\)',
    re.DOTALL,
)
ENTRY_RE = re.compile(r'"([a-z0-9_]+)\|([^"]+)"')


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument(
        "--catalog",
        type=Path,
        default=Path("app/src/main/java/com/sahab/assistant/ScreenVisualClassCatalog.kt"),
    )
    parser.add_argument("--output", type=Path, default=Path("tools/vision/class_map.json"))
    args = parser.parse_args()

    source = args.catalog.read_text(encoding="utf-8")
    classes = []
    for group_code, category, priority, entries_block in GROUP_RE.findall(source):
        entries = ENTRY_RE.findall(entries_block)
        if len(entries) != 25:
            raise SystemExit(
                f"{group_code}: expected 25 catalog entries, found {len(entries)}"
            )
        for index, (english_id, arabic_label) in enumerate(entries, start=1):
            classes.append({
                "train_id": len(classes) + 1,
                "class_id": f"{group_code}_{index:03d}",
                "category": category,
                "label_en": english_id.replace("_", " "),
                "label_ar": arabic_label,
                "priority": int(priority),
            })

    if len(classes) != 300:
        raise SystemExit(f"Expected exactly 300 catalog classes, found {len(classes)}")
    if len({item["class_id"] for item in classes}) != 300:
        raise SystemExit("Duplicate class IDs detected")

    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(
        json.dumps({"schema_version": 1, "classes": classes}, ensure_ascii=False, indent=2),
        encoding="utf-8",
    )
    print(f"Wrote {len(classes)} classes to {args.output}")


if __name__ == "__main__":
    main()
