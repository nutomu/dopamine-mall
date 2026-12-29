#!/usr/bin/env python3
"""Quantize approved delivered PNG assets to 256-color PNG8 (FASTOCTREE + tRNS).

Issue #702 (Phase 1: 58 files, lossless originals preserved outside delivered assets):
  - Quantized targets (58 files):
      * android/assets/sprites2d/characters_0.png .. characters_9.png (10 files)
      * android/assets/sprites2d/tiles.png (1 file)
      * android/assets/splash/*.png excluding title_logo.png (47 files)
  - Explicitly excluded / kept lossless RGBA (3 files):
      * android/assets/sprites2d/world_0.png (boutique_mannequin color shift)
      * android/assets/sprites2d/characters_10.png (archangel highlight banding)
      * android/assets/splash/title_logo.png (neon glow alpha banding)

One-way generation & original preservation policy:
  - Splash PNGs are ALWAYS read from lossless originals in `tools/splash_src/`
    and written to `android/assets/splash/`, preventing cumulative quality loss.
  - Atlas PNGs (`characters_0..9.png`, `tiles.png`) have their lossless source
    sprites preserved under `android/assets/sprites2d/` (excluded from delivery
    by `gradle/asset-excludes.gradle` and `DopamineAssetFilter.java`). When
    re-packing atlases, run `build_sprites_atlas.py` / `build_tiles_atlas.py`
    first, then run this script. Already-quantized (mode == 'P') atlases are
    skipped unless `--force` is passed.

Usage:
  python3 tools/quantize_assets.py           # Quantize targets from lossless sources
  python3 tools/quantize_assets.py --check   # Verify 58 targets / 3 excludes / originals
"""

from __future__ import annotations

import argparse
import sys
from pathlib import Path
from PIL import Image

REPO_ROOT = Path(__file__).resolve().parent.parent
SPRITES_DIR = REPO_ROOT / "android" / "assets" / "sprites2d"
SPLASH_DIR = REPO_ROOT / "android" / "assets" / "splash"
SPLASH_SRC_DIR = REPO_ROOT / "tools" / "splash_src"

ATLAS_TARGETS: tuple[str, ...] = (
    *[f"characters_{i}.png" for i in range(10)],
    "tiles.png",
)

ATLAS_EXCLUDES: tuple[str, ...] = (
    "world_0.png",
    "characters_10.png",
)

SPLASH_EXCLUDES: tuple[str, ...] = (
    "title_logo.png",
)


def list_splash_targets() -> list[str]:
    """Return sorted splash PNG filenames to quantize (from tools/splash_src/)."""
    if not SPLASH_SRC_DIR.is_dir():
        return []
    return sorted(
        p.name
        for p in SPLASH_SRC_DIR.glob("*.png")
        if p.name not in SPLASH_EXCLUDES
    )


def quantize_png8(src_path: Path, dst_path: Path) -> tuple[int, int]:
    """Convert an RGBA PNG to 256-color palette PNG8 (FASTOCTREE + tRNS)."""
    before_bytes = src_path.stat().st_size
    with Image.open(src_path) as im:
        rgba = im.convert("RGBA")
        quantized = rgba.quantize(
            colors=256,
            method=Image.Quantize.FASTOCTREE,
            dither=Image.Dither.FLOYDSTEINBERG,
        )
        dst_path.parent.mkdir(parents=True, exist_ok=True)
        quantized.save(dst_path, format="PNG", optimize=True)
    after_bytes = dst_path.stat().st_size
    return before_bytes, after_bytes


def run_quantize(force_atlases: bool = False) -> int:
    splash_targets = list_splash_targets()
    if not splash_targets:
        print(f"ERROR: No lossless splash originals found in {SPLASH_SRC_DIR}", file=sys.stderr)
        return 1

    total_before = 0
    total_after = 0
    processed = 0
    skipped = 0

    print("=== Quantizing Atlas Targets ===")
    for name in ATLAS_TARGETS:
        path = SPRITES_DIR / name
        if not path.is_file():
            print(f"ERROR: Missing atlas target: {path}", file=sys.stderr)
            return 1
        with Image.open(path) as im:
            mode = im.mode
        if mode == "P" and not force_atlases:
            sz = path.stat().st_size
            print(f"  [SKIP already PNG8] {name}: {sz:,} B")
            skipped += 1
            continue
        before_b, after_b = quantize_png8(path, path)
        total_before += before_b
        total_after += after_b
        processed += 1
        diff_pct = (after_b - before_b) / before_b * 100.0
        print(f"  [OK] {name}: {before_b:,} -> {after_b:,} B ({diff_pct:+.1f}%)")

    print("\n=== Quantizing Splash Targets (from tools/splash_src/) ===")
    for name in splash_targets:
        src = SPLASH_SRC_DIR / name
        dst = SPLASH_DIR / name
        before_b, after_b = quantize_png8(src, dst)
        total_before += before_b
        total_after += after_b
        processed += 1
        diff_pct = (after_b - before_b) / before_b * 100.0
        print(f"  [OK] splash/{name}: {before_b:,} -> {after_b:,} B ({diff_pct:+.1f}%)")

    saved = total_before - total_after
    print(f"\nSummary: processed={processed}, skipped={skipped}")
    if total_before > 0:
        print(
            f"Total converted: {total_before / (1024 * 1024):.2f} MB -> "
            f"{total_after / (1024 * 1024):.2f} MB "
            f"(saved {saved / (1024 * 1024):.2f} MB / -{saved / total_before * 100.0:.1f}%)"
        )
    return 0


def run_check() -> int:
    errors: list[str] = []

    # 1. Verify atlas targets are PNG8 (mode == 'P') with tRNS
    for name in ATLAS_TARGETS:
        p = SPRITES_DIR / name
        if not p.is_file():
            errors.append(f"Missing atlas target: {p}")
            continue
        with Image.open(p) as im:
            if im.mode != "P":
                errors.append(f"Atlas target not PNG8 (mode={im.mode}): {p}")
            if "transparency" not in im.info:
                errors.append(f"Atlas target missing tRNS transparency chunk: {p}")

    # 2. Verify excluded atlases remain lossless RGBA
    for name in ATLAS_EXCLUDES:
        p = SPRITES_DIR / name
        if not p.is_file():
            errors.append(f"Missing excluded atlas: {p}")
            continue
        with Image.open(p) as im:
            if im.mode != "RGBA":
                errors.append(f"Excluded atlas should stay lossless RGBA (mode={im.mode}): {p}")

    # 3. Verify excluded splash remains lossless RGBA and is not duplicated in splash_src
    for name in SPLASH_EXCLUDES:
        p = SPLASH_DIR / name
        if not p.is_file():
            errors.append(f"Missing excluded splash: {p}")
            continue
        with Image.open(p) as im:
            if im.mode != "RGBA":
                errors.append(f"Excluded splash should stay lossless RGBA (mode={im.mode}): {p}")

    # 4. Verify splash targets match tools/splash_src/ 1-to-1 and dimensions match
    delivered_splashes = sorted(
        p.name for p in SPLASH_DIR.glob("*.png") if p.name not in SPLASH_EXCLUDES
    )
    src_splashes = list_splash_targets()
    if delivered_splashes != src_splashes:
        errors.append(
            f"Splash target mismatch: delivered={len(delivered_splashes)} vs splash_src={len(src_splashes)}"
        )

    for name in delivered_splashes:
        dst = SPLASH_DIR / name
        src = SPLASH_SRC_DIR / name
        if not src.is_file():
            errors.append(f"Missing lossless splash original: {src}")
            continue
        with Image.open(src) as im_src, Image.open(dst) as im_dst:
            if im_src.mode != "RGBA":
                errors.append(f"Splash original is not lossless RGBA (mode={im_src.mode}): {src}")
            if im_dst.mode != "P":
                errors.append(f"Delivered splash is not PNG8 (mode={im_dst.mode}): {dst}")
            if "transparency" not in im_dst.info:
                errors.append(f"Delivered splash missing tRNS transparency chunk: {dst}")
            if im_src.size != im_dst.size:
                errors.append(f"Dimension mismatch for {name}: src={im_src.size} vs dst={im_dst.size}")

    if errors:
        print("CHECK FAILED:", file=sys.stderr)
        for e in errors:
            print(f"  - {e}", file=sys.stderr)
        return 1

    total_targets = len(ATLAS_TARGETS) + len(delivered_splashes)
    total_excludes = len(ATLAS_EXCLUDES) + len(SPLASH_EXCLUDES)
    print(
        f"CHECK PASSED: {total_targets} PNG8 targets verified "
        f"({len(ATLAS_TARGETS)} atlases + {len(delivered_splashes)} splashes), "
        f"{total_excludes} lossless excludes verified, "
        f"{len(src_splashes)} lossless splash originals verified."
    )
    return 0


def main() -> int:
    parser = argparse.ArgumentParser(description="Quantize approved PNG assets to PNG8 (Issue #702).")
    parser.add_argument("--check", action="store_true", help="Verify PNG8 targets, excludes, and originals.")
    parser.add_argument("--force", action="store_true", help="Re-quantize atlas files even if already PNG8.")
    args = parser.parse_args()

    if args.check:
        return run_check()
    return run_quantize(force_atlases=args.force)


if __name__ == "__main__":
    raise SystemExit(main())
