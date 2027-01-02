#!/usr/bin/env python3
"""Pack character/enemy sprites and world (item/furniture/prop/effect) PNGs
into multi-page LibGDX TextureAtlases:
  - android/assets/sprites2d/characters.atlas (+ characters_0.png, ...)
  - android/assets/sprites2d/world.atlas (+ world_0.png, ...)

Design constraints:
  - Max page size is 2048x2048 for full WebGL / mobile GPU compatibility.
  - 2px edge extrusion around every region prevents Linear-filter bleeding.
  - Regions preserve original dimensions (rotate: false, offset: 0, 0) so
    Sprites.java's norm.json alignment math remains pixel-identical.
  - Verifies exact lossless pixel equality for every packed region.
"""

from __future__ import annotations

import argparse
import re
import subprocess
import sys
from pathlib import Path
from PIL import Image

ASSETS_DIR = Path(__file__).resolve().parent.parent / "android" / "assets" / "sprites2d"

MAX_W = 2048
MAX_H = 2048
PAD = 2

CHIBI_ENEMY_KEYS = [
    "dopakid_male",
    "dopakid_female",
    "part_timer",
    "part_timer_tanaka",
    "guard_young",
    "guard_old",
    "voyeur",
    "groper",
    "pickpocket",
    "complainer",
    "shoplifter",
    "charismatic_clerk",
    "discount_clerk",
    "slacking_clerk",
    "meddlesome_clerk",
    "cleaner",
    "nuisance_streamer",
    "arcade_clerk",
    "employee",
    "shift_leader",
    "assistant_manager",
    "manager",
    "sentai_hero",
    "distorted_dopakid_red",
    "distorted_dopakid_black",
    "sentai_villain",
    "bear_mascot",
    "rabbit_mascot",
    "escaped_dog",
    "escaped_bird",
    "kappa",
    "mothman",
    "zombie",
    "tengu",
    "bigfoot",
    "chupacabra",
    "angel",
    "vampire",
    "lesser_angel",
    "archangel",
    "mouse_mascot",
    "escaped_snake",
    "distorted_guard",
    "mad_assistant_manager",
    "distorted_complainer",
    "distorted_customer",
    "real_villain",
    "distorted_hero",
    "mouse_uma",
    "distorted_shoplifter",
    "distorted_cleaner",
    "mad_part_timer",
    "mad_shift_leader",
    "mad_manager",
    "jiangshi",
    "basilisk",
    "cockatrice",
    "cerberus",
    "kirin",
    "elite_employee",
    "mad_elite_employee",
]

# Static 1-frame enemies still drawn in game (Issue #760: unused legacy
# sprites are no longer packed; source PNGs stay in sprites2d/ for reference).
STATIC_ENEMY_KEYS = [
    "giant_bear",
]

WORLD_REGIONS = [
    # Furniture & facilities
    "bookshelf",
    "shelf",
    "counter",
    "table",
    "arcade",
    "escalator",
    "stairs",
    "stage",
    "bench",
    # Boutique spanning objects (Issue #454)
    "boutique_mannequin",
    "boutique_rack",
    "boutique_curtain",
    "boutique_shoe_shelf",
    "boutique_bag_shelf",
    "general_shelf",
    "general_stationery",
    "general_plush",
    "cafe_table",
    "cafe_cake_case",
    "cafe_counter",
    "bookstore_shelf",
    "bookstore_table",
    "bookstore_magazine",
    # Supermarket / toilet / game-center spanning objects (Hana, 2027-01-01)
    "supermarket_endcap",
    "supermarket_fridge",
    "supermarket_produce",
    "supermarket_shelf_vertical",
    "supermarket_shelf",
    "toilet_bowl",
    "toilet_sink",
    "gamecenter_crane",
    "gamecenter_medal",
    "gamecenter_purikura",
    # Effects
    "fog",
    "slash",
    "hitstar",
    # Props (bench is already listed above)
    "lantern",
    "plant",
    "vending",
    "trash",
    "cart_side",
    "sign",
    "lamp",
    "coins",
    # Items
    "drink",
    "onigiri",
    "hamburger",
    "cake",
    "umbrella",
    "pan",
    "apron",
    "jacket",
    "buzzer",
    "tear_spray",
    "bear_spray",
    "aroma",
    "tape",
    "caffeine",
    "sparkler",
    "firework",
    "big_firework",
    "cracker",
    "firecracker",
    "firecracker_bundle",
    "stun_gun",
    "marble",
    "battery",
    "golf_ball",
    "bowling_ball",
    "energy_drink",
    "polish",
    "bat",
    "knife",
    "golf_club",
    "dumbbell",
    "coat",
    "down_jacket",
    "riders_jacket",
    "leather_coat",
    "protector",
    "darts",
    "medal",
]


def build_character_regions() -> list[str]:
    regions: list[str] = []
    # Hero: 8 dirs x (8 walk + 1 idle) + 3 front actions x 8 frames = 96
    for d in range(8):
        regions.append(f"hero_d{d}_idle")
        for f in range(8):
            regions.append(f"hero_d{d}_f{f}")
    for act in ("drink", "eat", "trap"):
        for f in range(8):
            regions.append(f"hero_action_{act}_f{f}")

    # Chibi enemies: 19 kinds x 8 dirs x 8 frames = 1,216 (enemy *_idle.png unused)
    for k in CHIBI_ENEMY_KEYS:
        for d in range(8):
            for f in range(8):
                regions.append(f"{k}_d{d}_f{f}")

    # Static 1-frame enemies
    regions.extend(STATIC_ENEMY_KEYS)

    # NPC sprites (deform-derived, front only, no walk): 3
    regions.extend(["npc_custom_shop", "npc_reseller", "npc_receptionist"])
    return regions


def paste_with_extrusion(canvas: Image.Image, src: Image.Image, x: int, y: int, pad: int) -> None:
    """Paste src at (x, y) and extrude its 1px border outward by `pad` pixels."""
    w, h = src.size
    canvas.paste(src, (x, y))

    top_row = src.crop((0, 0, w, 1))
    bot_row = src.crop((0, h - 1, w, h))
    for i in range(1, pad + 1):
        canvas.paste(top_row, (x, y - i))
        canvas.paste(bot_row, (x, y + h - 1 + i))

    left_col = src.crop((0, 0, 1, h))
    right_col = src.crop((w - 1, 0, w, h))
    for i in range(1, pad + 1):
        canvas.paste(left_col, (x - i, y))
        canvas.paste(right_col, (x + w - 1 + i, y))

    tl = src.getpixel((0, 0))
    tr = src.getpixel((w - 1, 0))
    bl = src.getpixel((0, h - 1))
    br = src.getpixel((w - 1, h - 1))
    for dy in range(1, pad + 1):
        for dx in range(1, pad + 1):
            canvas.putpixel((x - dx, y - dy), tl)
            canvas.putpixel((x + w - 1 + dx, y - dy), tr)
            canvas.putpixel((x - dx, y + h - 1 + dy), bl)
            canvas.putpixel((x + w - 1 + dx, y + h - 1 + dy), br)


def next_pow2(v: int) -> int:
    p = 64
    while p < v:
        p *= 2
    return p


def character_group_key(name: str) -> str:
    """Group frames belonging to the same character for atlas locality."""
    if name.startswith("hero_"):
        return "hero"
    m = re.match(r"^(.+?)_d\d+_f\d+$", name)
    if m:
        return m.group(1)
    return name


def pack_multipage(
    regions: list[str],
    group_by_height: bool = False,
    group_by_character_height: bool = False,
) -> list[list[tuple[str, int, int, int, int]]]:
    """Multi-page Guillotine best-area-fit packer.

    When group_by_character_height=True, orders character groups by their tallest
    sprite descending while keeping each character's frames together in input
    order and trying pages from newest to oldest for locality (Issue #582 Plan 2).
    When group_by_height=False, keeps input order (grouping frames of the same
    character onto the same page for better PNG compression and fewer batch flushes)
    while packing each page tightly.
    """
    sizes: dict[str, tuple[int, int]] = {}
    for name in regions:
        p = ASSETS_DIR / f"{name}.png"
        assert p.is_file(), f"Missing source PNG: {p}"
        with Image.open(p) as im:
            sizes[name] = im.size

    if group_by_character_height:
        groups: dict[str, list[str]] = {}
        group_order: list[str] = []
        for name in regions:
            key = character_group_key(name)
            if key not in groups:
                groups[key] = []
                group_order.append(key)
            groups[key].append(name)
        group_order.sort(
            key=lambda k: (
                -max(sizes[n][1] for n in groups[k]),
                -max(sizes[n][0] for n in groups[k]),
                k,
            )
        )
        order = [n for k in group_order for n in groups[k]]
    elif group_by_height:
        order = sorted(regions, key=lambda n: (-sizes[n][1], -sizes[n][0], n))
    else:
        order = list(regions)

    pages_free: list[list[tuple[int, int, int, int]]] = []
    pages_placements: list[list[tuple[str, int, int, int, int]]] = []

    def try_place(page_idx: int, cw: int, ch: int) -> tuple[int, int] | None:
        free = pages_free[page_idx]
        best = None
        for i, (x, y, fw, fh) in enumerate(free):
            if cw <= fw and ch <= fh:
                score = (fw * fh - cw * ch, min(fw - cw, fh - ch))
                if best is None or score < best[0]:
                    best = (score, i)
        if best is None:
            return None
        x, y, fw, fh = free.pop(best[1])
        opt_a = [(x + cw, y, fw - cw, ch), (x, y + ch, fw, fh - ch)]
        opt_b = [(x + cw, y, fw - cw, fh), (x, y + ch, cw, fh - ch)]

        def max_area(rects: list[tuple[int, int, int, int]]) -> int:
            return max([rw * rh for _, _, rw, rh in rects] + [0])

        rects = opt_a if max_area(opt_a) >= max_area(opt_b) else opt_b
        free.extend(r for r in rects if r[2] > 0 and r[3] > 0)
        return x, y

    for name in order:
        w, h = sizes[name]
        cw, ch = w + 2 * PAD, h + 2 * PAD
        assert cw <= MAX_W and ch <= MAX_H, f"{name} ({cw}x{ch}) exceeds {MAX_W}x{MAX_H}"

        placed = False
        # Try existing pages from newest to oldest when preserving character locality,
        # or oldest to newest when sorting globally by height.
        page_indices = (
            range(len(pages_free))
            if group_by_height
            else range(len(pages_free) - 1, -1, -1)
        )
        for pi in page_indices:
            pos = try_place(pi, cw, ch)
            if pos is not None:
                px, py = pos
                pages_placements[pi].append((name, px + PAD, py + PAD, w, h))
                placed = True
                break
        if not placed:
            pages_free.append([(0, 0, MAX_W, MAX_H)])
            pages_placements.append([])
            pi = len(pages_free) - 1
            pos = try_place(pi, cw, ch)
            assert pos is not None, f"Failed to place {name} on fresh page"
            px, py = pos
            pages_placements[pi].append((name, px + PAD, py + PAD, w, h))

    return pages_placements


def build_atlas(
    atlas_name: str,
    regions: list[str],
    group_by_height: bool,
    group_by_character_height: bool = False,
) -> None:
    # Remove any stale pages from prior runs
    for old_png in ASSETS_DIR.glob(f"{atlas_name}_*.png"):
        old_png.unlink()

    pages = pack_multipage(
        regions,
        group_by_height=group_by_height,
        group_by_character_height=group_by_character_height,
    )
    total_placed = sum(len(p) for p in pages)
    assert total_placed == len(regions), f"{atlas_name}: expected {len(regions)}, got {total_placed}"

    atlas_lines: list[str] = []
    total_png_bytes = 0

    for page_idx, placements in enumerate(pages):
        page_file = f"{atlas_name}_{page_idx}.png"
        page_path = ASSETS_DIR / page_file

        max_x = max(x + w + PAD for _, x, _, w, _ in placements)
        max_y = max(y + h + PAD for _, _, y, _, h in placements)
        page_w = min(MAX_W, next_pow2(max_x))
        page_h = min(MAX_H, next_pow2(max_y))

        canvas = Image.new("RGBA", (page_w, page_h), (0, 0, 0, 0))
        boxes: list[tuple[str, int, int, int, int]] = []

        atlas_lines.extend([
            "",
            page_file,
            f"size: {page_w},{page_h}",
            "format: RGBA8888",
            "filter: Linear,Linear",
            "repeat: none",
        ])

        for name, x, y, expected_w, expected_h in placements:
            with Image.open(ASSETS_DIR / f"{name}.png") as im:
                src = im.convert("RGBA")
            w, h = src.size
            assert (w, h) == (expected_w, expected_h)
            bx0, by0, bx1, by1 = x - PAD, y - PAD, x + w + PAD, y + h + PAD
            assert 0 <= bx0 and 0 <= by0 and bx1 <= page_w and by1 <= page_h
            for oname, ox0, oy0, ox1, oy1 in boxes:
                overlap = not (bx1 <= ox0 or bx0 >= ox1 or by1 <= oy0 or by0 >= oy1)
                assert not overlap, f"Overlap between {name} and {oname} on {page_file}"
            boxes.append((name, bx0, by0, bx1, by1))

            paste_with_extrusion(canvas, src, x, y, PAD)

            atlas_lines.extend([
                name,
                "  rotate: false",
                f"  xy: {x}, {y}",
                f"  size: {w}, {h}",
                f"  orig: {w}, {h}",
                "  offset: 0, 0",
                "  index: -1",
            ])

        canvas.save(page_path, format="PNG", optimize=True)
        sz = page_path.stat().st_size
        total_png_bytes += sz

        # Verify round-trip pixel equality for every region on this page
        with Image.open(page_path) as check_img:
            check_rgba = check_img.convert("RGBA")
            for name, x, y, w, h in placements:
                with Image.open(ASSETS_DIR / f"{name}.png") as orig:
                    orig_rgba = orig.convert("RGBA")
                cropped = check_rgba.crop((x, y, x + w, y + h))
                assert cropped.tobytes() == orig_rgba.tobytes(), f"Pixel mismatch for {name}"

        print(
            f"  {page_file}: {len(placements):4d} sprites | {page_w}x{page_h} | {sz / 1024:.1f} KB"
        )

    atlas_txt = ASSETS_DIR / f"{atlas_name}.atlas"
    atlas_txt.write_text("\n".join(atlas_lines) + "\n", encoding="utf-8")
    print(
        f"Built {atlas_txt.name}: {total_placed} sprites across {len(pages)} page(s), "
        f"{total_png_bytes / (1024 * 1024):.2f} MB total"
    )


def main() -> int:
    parser = argparse.ArgumentParser(
        description="Build characters/world TextureAtlases and quantize delivered PNG8 pages."
    )
    parser.add_argument(
        "--no-quantize",
        action="store_true",
        help="Skip automatic PNG8 quantization after atlas packing (debug only).",
    )
    args = parser.parse_args()

    char_regions = build_character_regions()
    build_atlas(
        "characters",
        char_regions,
        group_by_height=False,
        group_by_character_height=True,
    )
    build_atlas("world", WORLD_REGIONS, group_by_height=True)

    if args.no_quantize:
        print("Skipping PNG8 quantization (--no-quantize).")
        return 0

    quantize_script = Path(__file__).resolve().parent / "quantize_assets.py"
    result = subprocess.run(
        [sys.executable, str(quantize_script), "--atlases-only"],
        check=False,
    )
    if result.returncode != 0:
        print(
            f"ERROR: quantize_assets.py --atlases-only failed (exit {result.returncode}).",
            file=sys.stderr,
        )
        return result.returncode
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
