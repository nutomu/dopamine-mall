#!/usr/bin/env python3
"""Regression tests for Issue #702 / #734 / #752 PNG8 asset quantization policy."""

from __future__ import annotations

import struct
import sys
import tempfile
import unittest
import zlib
from pathlib import Path

TOOLS_DIR = Path(__file__).resolve().parent
if str(TOOLS_DIR) not in sys.path:
    sys.path.insert(0, str(TOOLS_DIR))

import quantize_assets as qa


def _chunk(chunk_type: bytes, data: bytes) -> bytes:
    crc = zlib.crc32(chunk_type + data) & 0xFFFFFFFF
    return struct.pack(">I", len(data)) + chunk_type + data + struct.pack(">I", crc)


def _write_minimal_png(path: Path, color_type: int, with_trns: bool = False) -> None:
    ihdr = struct.pack(">IIBBBBB", 1, 1, 8, color_type, 0, 0, 0)
    parts = [qa.PNG_SIGNATURE, _chunk(b"IHDR", ihdr)]
    if color_type == 3:
        parts.append(_chunk(b"PLTE", b"\x00\x00\x00"))
        if with_trns:
            parts.append(_chunk(b"tRNS", b"\x00"))
        raw = b"\x00\x00"
    else:
        raw = b"\x00\x00\x00\x00\x00"
    parts.append(_chunk(b"IDAT", zlib.compress(raw)))
    parts.append(_chunk(b"IEND", b""))
    path.write_bytes(b"".join(parts))


class QuantizeAssetsTest(unittest.TestCase):
    def test_target_and_exclude_lists_are_disjoint(self) -> None:
        targets, excludes = qa.resolve_atlas_policy()
        self.assertEqual(set(targets) & set(excludes), set())
        self.assertIn("tiles.png", targets)
        self.assertIn("world_0.png", excludes)
        self.assertEqual(len(qa.SPLASH_EXCLUDES), 1)
        # Issue #760: no lossless stills remain; exact `archangel` is not packed
        self.assertEqual(qa.LOSSLESS_CHAR_SPRITES, frozenset())
        pages = dict(qa.parse_atlas_pages(qa.SPRITES_DIR / qa.CHARACTERS_ATLAS_NAME))
        self.assertFalse(any("archangel" in sprites for sprites in pages.values()))

    def test_dialog_splash_classification_rule(self) -> None:
        self.assertTrue(qa.is_lossless_dialog_splash("hero.png"))
        self.assertTrue(qa.is_lossless_dialog_splash("npc_receptionist.png"))
        self.assertTrue(qa.is_lossless_dialog_splash("npc_custom_shop.png"))
        self.assertTrue(qa.is_lossless_dialog_splash("boss_part_timer.png"))
        self.assertTrue(qa.is_lossless_dialog_splash("boss_mad_assistant_manager.png"))
        self.assertFalse(qa.is_lossless_dialog_splash("enemy_employee.png"))
        self.assertFalse(qa.is_lossless_dialog_splash("enemy_distorted_hero.png"))
        self.assertFalse(qa.is_lossless_dialog_splash("title_logo.png"))
        self.assertFalse(qa.is_lossless_dialog_splash("boss_notes.txt"))

    def test_check_passes_for_delivered_assets_and_originals(self) -> None:
        self.assertEqual(qa.run_check(), 0)

    def test_delivered_excludes_are_rgba_and_splash_count_matches(self) -> None:
        targets, excludes = qa.resolve_atlas_policy()
        splash_targets = qa.list_splash_targets()
        dialog_splashes = qa.list_lossless_dialog_splashes()
        self.assertEqual(set(splash_targets) & set(dialog_splashes), set())
        self.assertEqual(len(dialog_splashes), 12)
        self.assertEqual(len(splash_targets), 38)
        self.assertEqual(len(splash_targets) + len(dialog_splashes), 50)
        self.assertGreaterEqual(len(targets), 2)
        for name in excludes:
            info = qa.read_png_info(qa.SPRITES_DIR / name)
            self.assertEqual(info["mode"], "RGBA", name)
        for name in qa.SPLASH_EXCLUDES:
            info = qa.read_png_info(qa.SPLASH_DIR / name)
            self.assertEqual(info["mode"], "RGBA", name)
        for name in dialog_splashes:
            info = qa.read_png_info(qa.SPLASH_DIR / name)
            self.assertEqual(info["mode"], "RGBA", name)
            self.assertEqual(
                (qa.SPLASH_SRC_DIR / name).read_bytes(),
                (qa.SPLASH_DIR / name).read_bytes(),
                name,
            )

    def test_dynamic_exclusion_tracks_moved_and_multiple_archangel_pages(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            atlas = root / "characters.atlas"
            atlas.write_text(
                "\n".join([
                    "",
                    "characters_0.png",
                    "size: 64,64",
                    "hero_d0_f0",
                    "  rotate: false",
                    "",
                    "characters_1.png",
                    "size: 64,64",
                    "archangel",
                    "  rotate: false",
                    "",
                    "characters_2.png",
                    "size: 64,64",
                    "slime",
                    "  rotate: false",
                    "",
                    "characters_3.png",
                    "size: 64,64",
                    "archangel",
                    "  rotate: false",
                ]) + "\n",
                encoding="utf-8",
            )
            targets, excludes = qa.resolve_atlas_policy(sprites_dir=root, lossless_sprites=frozenset({"archangel"}))
            self.assertEqual(targets, ("characters_0.png", "characters_2.png", "tiles.png"))
            self.assertEqual(excludes, ("world_0.png", "characters_1.png", "characters_3.png"))

    def test_resolve_atlas_policy_fails_if_archangel_missing(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            (root / "characters.atlas").write_text(
                "characters_0.png\nhero_d0_f0\n  rotate: false\n",
                encoding="utf-8",
            )
            with self.assertRaises(ValueError):
                qa.resolve_atlas_policy(sprites_dir=root, lossless_sprites=frozenset({"archangel"}))

    def test_run_check_detects_rgba_regression_and_missing_trns(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            sprites = root / "sprites2d"
            splash = root / "splash"
            splash_src = root / "splash_src"
            sprites.mkdir()
            splash.mkdir()
            splash_src.mkdir()

            (sprites / "characters.atlas").write_text(
                "characters_0.png\nhero_d0_f0\ncharacters_1.png\narchangel\n",
                encoding="utf-8",
            )
            _write_minimal_png(sprites / "characters_0.png", color_type=6)  # Regressed RGBA
            _write_minimal_png(sprites / "characters_1.png", color_type=6)  # Excluded RGBA
            _write_minimal_png(sprites / "world_0.png", color_type=6)       # Excluded RGBA
            _write_minimal_png(sprites / "tiles.png", color_type=3, with_trns=False)  # Missing tRNS
            _write_minimal_png(splash / "title_logo.png", color_type=6)

            self.assertEqual(
                qa.run_check(sprites_dir=sprites, splash_dir=splash, splash_src_dir=splash_src, lossless_sprites=frozenset({"archangel"})),
                1,
            )

            _write_minimal_png(sprites / "characters_0.png", color_type=3, with_trns=True)
            _write_minimal_png(sprites / "tiles.png", color_type=3, with_trns=True)
            self.assertEqual(
                qa.run_check(sprites_dir=sprites, splash_dir=splash, splash_src_dir=splash_src, lossless_sprites=frozenset({"archangel"})),
                0,
            )

    def test_run_check_detects_quantized_dialog_splash_regression(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            sprites = root / "sprites2d"
            splash = root / "splash"
            splash_src = root / "splash_src"
            sprites.mkdir()
            splash.mkdir()
            splash_src.mkdir()

            (sprites / "characters.atlas").write_text(
                "characters_0.png\nhero_d0_f0\n",
                encoding="utf-8",
            )
            _write_minimal_png(sprites / "characters_0.png", color_type=3, with_trns=True)
            _write_minimal_png(sprites / "world_0.png", color_type=6)
            _write_minimal_png(sprites / "tiles.png", color_type=3, with_trns=True)
            _write_minimal_png(splash / "title_logo.png", color_type=6)

            # Dialog splash accidentally quantized to PNG8 must fail check
            _write_minimal_png(splash_src / "npc_receptionist.png", color_type=6)
            _write_minimal_png(splash / "npc_receptionist.png", color_type=3, with_trns=True)
            # Non-dialog enemy splash stays PNG8
            _write_minimal_png(splash_src / "enemy_employee.png", color_type=6)
            _write_minimal_png(splash / "enemy_employee.png", color_type=3, with_trns=True)

            self.assertEqual(
                qa.run_check(sprites_dir=sprites, splash_dir=splash, splash_src_dir=splash_src),
                1,
            )

            # Restoring lossless RGBA original passes check
            _write_minimal_png(splash / "npc_receptionist.png", color_type=6)
            self.assertEqual(
                qa.run_check(sprites_dir=sprites, splash_dir=splash, splash_src_dir=splash_src),
                0,
            )


if __name__ == "__main__":
    unittest.main()
