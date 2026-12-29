#!/usr/bin/env python3
"""Regression tests for Issue #702 PNG8 asset quantization policy."""

from __future__ import annotations

import unittest
from pathlib import Path
from PIL import Image

import quantize_assets as qa


class QuantizeAssetsTest(unittest.TestCase):
    def test_target_and_exclude_lists_are_disjoint(self) -> None:
        self.assertEqual(set(qa.ATLAS_TARGETS) & set(qa.ATLAS_EXCLUDES), set())
        self.assertEqual(len(qa.ATLAS_TARGETS), 11)
        self.assertEqual(len(qa.ATLAS_EXCLUDES), 2)
        self.assertEqual(len(qa.SPLASH_EXCLUDES), 1)

    def test_check_passes_for_delivered_assets_and_originals(self) -> None:
        self.assertEqual(qa.run_check(), 0)

    def test_total_target_count_is_58_and_excludes_3(self) -> None:
        splash_targets = qa.list_splash_targets()
        self.assertEqual(len(splash_targets), 47)
        self.assertEqual(len(qa.ATLAS_TARGETS) + len(splash_targets), 58)
        for name in qa.ATLAS_EXCLUDES:
            with Image.open(qa.SPRITES_DIR / name) as im:
                self.assertEqual(im.mode, "RGBA")
        for name in qa.SPLASH_EXCLUDES:
            with Image.open(qa.SPLASH_DIR / name) as im:
                self.assertEqual(im.mode, "RGBA")


if __name__ == "__main__":
    unittest.main()
