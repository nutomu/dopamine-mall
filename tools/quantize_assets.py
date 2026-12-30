#!/usr/bin/env python3
"""Quantize approved delivered PNG assets to 256-color PNG8 (FASTOCTREE + tRNS).

Issue #702 / #734 / #741 / #752 (dynamic atlas page exclusion + lossless original policy):
  - Character atlas pages (`characters_*.png`) are resolved dynamically by
    parsing `android/assets/sprites2d/characters.atlas`:
      * Any page containing an **exact sprite name** in `LOSSLESS_CHAR_SPRITES`
        (currently none; Issue #760) is kept lossless RGBA.
      * Matching is intentionally exact (not prefix-based): walk frames such as
        `archangel_d*_f*` are quantized to PNG8 by default to keep bundle size
        small (Issue #741). Pages that only happen to share a page with the
        exact still sprite stay lossless RGBA.
      * All other `characters_*.png` pages plus `tiles.png` are quantized to
        PNG8 and checked by `--check`.
  - Explicitly excluded static assets kept lossless RGBA:
      * android/assets/sprites2d/world_0.png (boutique_mannequin color shift)
      * android/assets/splash/title_logo.png (neon glow alpha banding)
  - Dialog character splashes kept lossless RGBA (Issue #752):
      * Protagonist, NPC, and boss splashes (`hero.png`, `npc_*.png`,
        `boss_*.png`) are copied losslessly from `tools/splash_src/` to
        `android/assets/splash/` without PNG8 quantization, preventing
        256-color skin-gradient mottling on large dialog portraits.
      * Future NPC / boss splashes matching this naming rule are automatically
        kept lossless RGBA.

One-way generation & original preservation policy:
  - Splash PNGs are ALWAYS read from lossless originals in `tools/splash_src/`
    and written to `android/assets/splash/`, preventing cumulative quality loss.
  - Atlas PNGs have their lossless source sprites preserved under
    `android/assets/sprites2d/` (excluded from delivery by
    `gradle/asset-excludes.gradle` and `DopamineAssetFilter.java`). When
    re-packing atlases, run `build_sprites_atlas.py` (which invokes this script
    with `--atlases-only` unless `--no-quantize` is passed). Already-quantized
    (mode == 'P') atlases are skipped unless `--force` is passed.

`--check` uses only the Python standard library (PNG chunk scanning) so CI can
run it without installing Pillow.

Usage:
  python3 tools/quantize_assets.py                # Quantize targets & sync lossless dialog splashes
  python3 tools/quantize_assets.py --atlases-only # Quantize atlas targets only
  python3 tools/quantize_assets.py --check        # Verify PNG8 targets / excludes / originals
"""

from __future__ import annotations

import argparse
import shutil
import struct
import sys
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parent.parent
SPRITES_DIR = REPO_ROOT / "android" / "assets" / "sprites2d"
SPLASH_DIR = REPO_ROOT / "android" / "assets" / "splash"
SPLASH_SRC_DIR = REPO_ROOT / "tools" / "splash_src"
CHARACTERS_ATLAS_NAME = "characters.atlas"

# Exact sprite names kept lossless RGBA. Empty since Issue #760 removed the
# unused still `archangel` from the atlas; dynamic exclusion logic is kept
# for future use (walk frames like `archangel_d*_f*` stay PNG8; Issue #741).
LOSSLESS_CHAR_SPRITES: frozenset[str] = frozenset()

STATIC_ATLAS_TARGETS: tuple[str, ...] = ("tiles.png",)
STATIC_ATLAS_EXCLUDES: tuple[str, ...] = ("world_0.png",)

SPLASH_EXCLUDES: tuple[str, ...] = (
    "title_logo.png",
)

# Dialog character splashes kept lossless RGBA (Issue #752 / docs/ASSET_PIPELINE.md):
# protagonist (`hero.png`), NPCs (`npc_*.png`), and bosses (`boss_*.png`).
LOSSLESS_DIALOG_SPLASH_EXACT: frozenset[str] = frozenset({"hero.png"})
LOSSLESS_DIALOG_SPLASH_PREFIXES: tuple[str, ...] = ("npc_", "boss_")

PNG_SIGNATURE = b"\x89PNG\r\n\x1a\n"
_COLOR_TYPE_TO_MODE: dict[int, str] = {
    0: "L",
    2: "RGB",
    3: "P",
    4: "LA",
    6: "RGBA",
}


def is_lossless_dialog_splash(name: str) -> bool:
    """Return True if splash filename is a dialog character kept lossless RGBA (Issue #752)."""
    if not name.endswith(".png"):
        return False
    return name in LOSSLESS_DIALOG_SPLASH_EXACT or name.startswith(LOSSLESS_DIALOG_SPLASH_PREFIXES)


def parse_atlas_pages(atlas_path: Path) -> list[tuple[str, set[str]]]:
    """Parse a LibGDX `.atlas` file into `(page_png_name, sprite_names)` entries."""
    if not atlas_path.is_file():
        raise FileNotFoundError(f"Atlas file not found: {atlas_path}")
    pages: list[tuple[str, set[str]]] = []
    current_page: str | None = None
    current_sprites: set[str] = set()
    for raw_line in atlas_path.read_text(encoding="utf-8").splitlines():
        if not raw_line.strip():
            continue
        if raw_line.startswith((" ", "\t")):
            continue
        line = raw_line.strip()
        if line.endswith(".png") and ":" not in line:
            if current_page is not None:
                pages.append((current_page, current_sprites))
            current_page = line
            current_sprites = set()
        elif current_page is not None and ":" not in line:
            current_sprites.add(line)
    if current_page is not None:
        pages.append((current_page, current_sprites))
    return pages


def resolve_atlas_policy(
    sprites_dir: Path = SPRITES_DIR,
    lossless_sprites: frozenset[str] = LOSSLESS_CHAR_SPRITES,
) -> tuple[tuple[str, ...], tuple[str, ...]]:
    """Return `(atlas_targets, atlas_excludes)` resolved from `characters.atlas`.

    Every character page containing an exact sprite name in `lossless_sprites`
    is excluded (handles multiple pages containing the same lossless sprite).
    Matching is intentionally exact rather than prefix-based so walk frames
    (e.g. `archangel_d*_f*`) stay quantized to PNG8 unless explicitly listed
    (Issue #741). All other character pages plus `STATIC_ATLAS_TARGETS` are
    quantized targets.
    """
    atlas_path = sprites_dir / CHARACTERS_ATLAS_NAME
    pages = parse_atlas_pages(atlas_path)
    if not pages:
        raise ValueError(f"No pages found in atlas: {atlas_path}")

    char_targets: list[str] = []
    char_excludes: list[str] = []
    found_lossless_sprites: set[str] = set()

    for page_name, sprites in pages:
        matched = sprites & lossless_sprites
        if matched:
            found_lossless_sprites.update(matched)
            char_excludes.append(page_name)
        else:
            char_targets.append(page_name)

    missing_lossless = sorted(lossless_sprites - found_lossless_sprites)
    if missing_lossless:
        raise ValueError(
            f"Lossless sprite(s) not found in {atlas_path}: {', '.join(missing_lossless)}"
        )

    targets = tuple([*char_targets, *STATIC_ATLAS_TARGETS])
    excludes = tuple([*STATIC_ATLAS_EXCLUDES, *char_excludes])
    return targets, excludes


def read_png_info(path: Path) -> dict[str, object]:
    """Read PNG dimensions, color mode, and tRNS presence using stdlib only."""
    data = path.read_bytes()
    if len(data) < 8 or data[:8] != PNG_SIGNATURE:
        raise ValueError(f"Not a valid PNG file: {path}")

    pos = 8
    width: int | None = None
    height: int | None = None
    color_type: int | None = None
    has_trns = False

    while pos + 8 <= len(data):
        length = struct.unpack(">I", data[pos : pos + 4])[0]
        chunk_type = data[pos + 4 : pos + 8]
        chunk_start = pos + 8
        chunk_end = chunk_start + length
        if chunk_end + 4 > len(data):
            raise ValueError(f"Truncated PNG chunk {chunk_type!r} in {path}")
        if chunk_type == b"IHDR":
            if length < 13:
                raise ValueError(f"Invalid IHDR chunk length {length} in {path}")
            width, height, _bit_depth, color_type = struct.unpack(
                ">IIBB", data[chunk_start : chunk_start + 10]
            )
        elif chunk_type == b"tRNS":
            has_trns = True
        elif chunk_type == b"IEND":
            break
        pos = chunk_end + 4

    if width is None or height is None or color_type is None:
        raise ValueError(f"Missing IHDR chunk in {path}")

    mode = _COLOR_TYPE_TO_MODE.get(color_type, f"CT{color_type}")
    return {
        "width": width,
        "height": height,
        "size": (width, height),
        "color_type": color_type,
        "mode": mode,
        "has_trns": has_trns,
    }


def _load_pillow_image():
    try:
        from PIL import Image
    except ImportError as exc:
        raise RuntimeError(
            "Pillow is required for PNG8 quantization. "
            "Install it (e.g. `python3 -m pip install Pillow`) or pass --no-quantize "
            "when running build_sprites_atlas.py explicitly."
        ) from exc
    return Image


def list_splash_targets(splash_src_dir: Path = SPLASH_SRC_DIR) -> list[str]:
    """Return sorted splash PNG filenames to quantize (from tools/splash_src/)."""
    if not splash_src_dir.is_dir():
        return []
    return sorted(
        p.name
        for p in splash_src_dir.glob("*.png")
        if p.name not in SPLASH_EXCLUDES and not is_lossless_dialog_splash(p.name)
    )


def list_lossless_dialog_splashes(splash_src_dir: Path = SPLASH_SRC_DIR) -> list[str]:
    """Return sorted dialog splash PNG filenames kept lossless RGBA (from tools/splash_src/)."""
    if not splash_src_dir.is_dir():
        return []
    return sorted(
        p.name
        for p in splash_src_dir.glob("*.png")
        if p.name not in SPLASH_EXCLUDES and is_lossless_dialog_splash(p.name)
    )


def quantize_png8(src_path: Path, dst_path: Path) -> tuple[int, int]:
    """Convert an RGBA PNG to 256-color palette PNG8 (FASTOCTREE + tRNS)."""
    Image = _load_pillow_image()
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


def run_quantize(
    force_atlases: bool = False,
    atlases_only: bool = False,
    sprites_dir: Path = SPRITES_DIR,
    splash_dir: Path = SPLASH_DIR,
    splash_src_dir: Path = SPLASH_SRC_DIR,
) -> int:
    try:
        _load_pillow_image()
        atlas_targets, atlas_excludes = resolve_atlas_policy(sprites_dir=sprites_dir)
    except (FileNotFoundError, RuntimeError, ValueError) as exc:
        print(f"ERROR: {exc}", file=sys.stderr)
        return 1

    splash_targets: list[str] = []
    lossless_dialog_splashes: list[str] = []
    if not atlases_only:
        splash_targets = list_splash_targets(splash_src_dir=splash_src_dir)
        lossless_dialog_splashes = list_lossless_dialog_splashes(splash_src_dir=splash_src_dir)
        if not splash_targets and not lossless_dialog_splashes:
            print(f"ERROR: No lossless splash originals found in {splash_src_dir}", file=sys.stderr)
            return 1

    total_before = 0
    total_after = 0
    processed = 0
    skipped = 0

    print("=== Quantizing Atlas Targets ===")
    print(f"  Lossless excludes: {', '.join(atlas_excludes)}")
    for name in atlas_targets:
        path = sprites_dir / name
        if not path.is_file():
            print(f"ERROR: Missing atlas target: {path}", file=sys.stderr)
            return 1
        info = read_png_info(path)
        if info["mode"] == "P" and not force_atlases:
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

    if not atlases_only:
        print("\n=== Quantizing Splash Targets (from tools/splash_src/) ===")
        for name in splash_targets:
            src = splash_src_dir / name
            dst = splash_dir / name
            before_b, after_b = quantize_png8(src, dst)
            total_before += before_b
            total_after += after_b
            processed += 1
            diff_pct = (after_b - before_b) / before_b * 100.0
            print(f"  [OK] splash/{name}: {before_b:,} -> {after_b:,} B ({diff_pct:+.1f}%)")

        if lossless_dialog_splashes:
            print("\n=== Syncing Lossless Dialog Splashes (from tools/splash_src/) ===")
            splash_dir.mkdir(parents=True, exist_ok=True)
            for name in lossless_dialog_splashes:
                src = splash_src_dir / name
                dst = splash_dir / name
                shutil.copy2(src, dst)
                sz = dst.stat().st_size
                processed += 1
                print(f"  [LOSSLESS] splash/{name}: {sz:,} B")

    saved = total_before - total_after
    print(f"\nSummary: processed={processed}, skipped={skipped}")
    if total_before > 0:
        print(
            f"Total converted: {total_before / (1024 * 1024):.2f} MB -> "
            f"{total_after / (1024 * 1024):.2f} MB "
            f"(saved {saved / (1024 * 1024):.2f} MB / -{saved / total_before * 100.0:.1f}%)"
        )
    return 0


def run_check(
    sprites_dir: Path = SPRITES_DIR,
    splash_dir: Path = SPLASH_DIR,
    splash_src_dir: Path = SPLASH_SRC_DIR,
    lossless_sprites: frozenset[str] = LOSSLESS_CHAR_SPRITES,
) -> int:
    errors: list[str] = []

    try:
        atlas_targets, atlas_excludes = resolve_atlas_policy(sprites_dir=sprites_dir, lossless_sprites=lossless_sprites)
    except (FileNotFoundError, ValueError) as exc:
        print(f"CHECK FAILED:\n  - {exc}", file=sys.stderr)
        return 1

    # 1. Verify atlas targets are PNG8 (mode == 'P') with tRNS
    for name in atlas_targets:
        p = sprites_dir / name
        if not p.is_file():
            errors.append(f"Missing atlas target: {p}")
            continue
        try:
            info = read_png_info(p)
        except ValueError as exc:
            errors.append(str(exc))
            continue
        if info["mode"] != "P":
            errors.append(f"Atlas target not PNG8 (mode={info['mode']}): {p}")
        if not info["has_trns"]:
            errors.append(f"Atlas target missing tRNS transparency chunk: {p}")

    # 2. Verify excluded atlases remain lossless RGBA
    for name in atlas_excludes:
        p = sprites_dir / name
        if not p.is_file():
            errors.append(f"Missing excluded atlas: {p}")
            continue
        try:
            info = read_png_info(p)
        except ValueError as exc:
            errors.append(str(exc))
            continue
        if info["mode"] != "RGBA":
            errors.append(f"Excluded atlas should stay lossless RGBA (mode={info['mode']}): {p}")

    # 3. Verify static excluded splashes remain lossless RGBA
    for name in SPLASH_EXCLUDES:
        p = splash_dir / name
        if not p.is_file():
            errors.append(f"Missing excluded splash: {p}")
            continue
        try:
            info = read_png_info(p)
        except ValueError as exc:
            errors.append(str(exc))
            continue
        if info["mode"] != "RGBA":
            errors.append(f"Excluded splash should stay lossless RGBA (mode={info['mode']}): {p}")

    # 4. Verify dialog character splashes remain lossless RGBA and match tools/splash_src/ byte-for-byte
    delivered_dialog_splashes = sorted(
        p.name
        for p in splash_dir.glob("*.png")
        if p.name not in SPLASH_EXCLUDES and is_lossless_dialog_splash(p.name)
    )
    src_dialog_splashes = list_lossless_dialog_splashes(splash_src_dir=splash_src_dir)
    if delivered_dialog_splashes != src_dialog_splashes:
        errors.append(
            f"Dialog splash mismatch: delivered={len(delivered_dialog_splashes)} vs splash_src={len(src_dialog_splashes)}"
        )

    for name in delivered_dialog_splashes:
        dst = splash_dir / name
        src = splash_src_dir / name
        if not src.is_file():
            errors.append(f"Missing lossless dialog splash original: {src}")
            continue
        try:
            info_src = read_png_info(src)
            info_dst = read_png_info(dst)
        except ValueError as exc:
            errors.append(str(exc))
            continue
        if info_src["mode"] != "RGBA":
            errors.append(f"Dialog splash original is not lossless RGBA (mode={info_src['mode']}): {src}")
        if info_dst["mode"] != "RGBA":
            errors.append(f"Delivered dialog splash should stay lossless RGBA (mode={info_dst['mode']}): {dst}")
        if info_src["size"] != info_dst["size"]:
            errors.append(f"Dimension mismatch for dialog splash {name}: src={info_src['size']} vs dst={info_dst['size']}")
        if src.read_bytes() != dst.read_bytes():
            errors.append(f"Delivered dialog splash differs from lossless original: {dst} vs {src}")

    # 5. Verify quantized splash targets match tools/splash_src/ 1-to-1 and dimensions match
    delivered_splashes = sorted(
        p.name
        for p in splash_dir.glob("*.png")
        if p.name not in SPLASH_EXCLUDES and not is_lossless_dialog_splash(p.name)
    )
    src_splashes = list_splash_targets(splash_src_dir=splash_src_dir)
    if delivered_splashes != src_splashes:
        errors.append(
            f"Splash target mismatch: delivered={len(delivered_splashes)} vs splash_src={len(src_splashes)}"
        )

    for name in delivered_splashes:
        dst = splash_dir / name
        src = splash_src_dir / name
        if not src.is_file():
            errors.append(f"Missing lossless splash original: {src}")
            continue
        try:
            info_src = read_png_info(src)
            info_dst = read_png_info(dst)
        except ValueError as exc:
            errors.append(str(exc))
            continue
        if info_src["mode"] != "RGBA":
            errors.append(f"Splash original is not lossless RGBA (mode={info_src['mode']}): {src}")
        if info_dst["mode"] != "P":
            errors.append(f"Delivered splash is not PNG8 (mode={info_dst['mode']}): {dst}")
        if not info_dst["has_trns"]:
            errors.append(f"Delivered splash missing tRNS transparency chunk: {dst}")
        if info_src["size"] != info_dst["size"]:
            errors.append(f"Dimension mismatch for {name}: src={info_src['size']} vs dst={info_dst['size']}")

    if errors:
        print("CHECK FAILED:", file=sys.stderr)
        for e in errors:
            print(f"  - {e}", file=sys.stderr)
        return 1

    total_targets = len(atlas_targets) + len(delivered_splashes)
    total_excludes = len(atlas_excludes) + len(SPLASH_EXCLUDES) + len(delivered_dialog_splashes)
    total_originals = len(src_splashes) + len(src_dialog_splashes)
    print(
        f"CHECK PASSED: {total_targets} PNG8 targets verified "
        f"({len(atlas_targets)} atlases + {len(delivered_splashes)} splashes), "
        f"{total_excludes} lossless excludes verified "
        f"({len(atlas_excludes)} atlases + {len(SPLASH_EXCLUDES)} static splash + "
        f"{len(delivered_dialog_splashes)} dialog splashes), "
        f"{total_originals} lossless splash originals verified."
    )
    return 0


def main() -> int:
    parser = argparse.ArgumentParser(description="Quantize approved PNG assets to PNG8 (Issue #702 / #734 / #752).")
    parser.add_argument("--check", action="store_true", help="Verify PNG8 targets, excludes, and originals (stdlib only).")
    parser.add_argument("--force", action="store_true", help="Re-quantize atlas files even if already PNG8.")
    parser.add_argument("--atlases-only", action="store_true", help="Quantize atlas targets only (skip splash PNGs).")
    args = parser.parse_args()

    if args.check:
        return run_check()
    return run_quantize(force_atlases=args.force, atlases_only=args.atlases_only)


if __name__ == "__main__":
    raise SystemExit(main())
