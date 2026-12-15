#!/usr/bin/env python3
"""Pack floor, wall auto-tile, wall deco, wall decal, and gimmick PNGs
into a single LibGDX TextureAtlas (android/assets/sprites2d/tiles.atlas + tiles.png).

Uses 2px edge extrusion around every region so Linear texture filtering
never bleeds adjacent sprites or transparent borders at tile seams.
"""

from pathlib import Path
from PIL import Image

ASSETS_DIR = Path(__file__).resolve().parent.parent / "android" / "assets" / "sprites2d"
ATLAS_PNG = ASSETS_DIR / "tiles.png"
ATLAS_TXT = ASSETS_DIR / "tiles.atlas"

ATLAS_W = 2048
ATLAS_H = 1024
PAD = 2  # 2px edge extrusion on each side

# Exact list of regions to pack (relative to sprites2d/, without .png)
REGIONS = [
    # Wall auto-tiles (8 x 256x376)
    *[f"wall_auto/wall_{i}" for i in range(8)],
    # Wall deco (8 x 204x152)
    *[f"wall_deco/supermarket_{i}" for i in range(4)],
    *[f"wall_deco/gamecenter_{i}" for i in range(4)],
    # Wall decals (10 x 204x152)
    *[f"wall_decal/{k}_modern" for k in ("poster", "door", "shutter", "sign", "window")],
    *[f"wall_decal/{k}_old" for k in ("poster", "door", "shutter", "sign", "window")],
    # Floor tiles (6 x 160x160)
    "floor_mall_a",
    "floor_mall_b",
    "floor_wood_a",
    "floor_wood_b",
    "floor_carpet_a",
    "floor_carpet_b",
    # Gimmick tiles (9 x 102x102)
    "gimmick_slippery",
    "gimmick_adhesive",
    "gimmick_mine",
    "gimmick_spin",
    "gimmick_heal",
    "gimmick_dp",
    "gimmick_pitfall",
    "gimmick_launch",
    "gimmick_warp",
]


def paste_with_extrusion(canvas: Image.Image, src: Image.Image, x: int, y: int, pad: int) -> None:
    """Paste src at (x, y) and extrude its 1px border outward by `pad` pixels."""
    w, h = src.size
    canvas.paste(src, (x, y))

    # Top and bottom edges
    top_row = src.crop((0, 0, w, 1))
    bot_row = src.crop((0, h - 1, w, h))
    for i in range(1, pad + 1):
        canvas.paste(top_row, (x, y - i))
        canvas.paste(bot_row, (x, y + h - 1 + i))

    # Left and right edges
    left_col = src.crop((0, 0, 1, h))
    right_col = src.crop((w - 1, 0, w, h))
    for i in range(1, pad + 1):
        canvas.paste(left_col, (x - i, y))
        canvas.paste(right_col, (x + w - 1 + i, y))

    # Four corners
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


def pack_regions() -> list[tuple[str, int, int, int, int]]:
    """Deterministic guillotine/row layout fitting all 41 sprites into 2048x1024."""
    wall_autos = [r for r in REGIONS if r.startswith("wall_auto/")]
    wall_overlays = [r for r in REGIONS if r.startswith("wall_deco/") or r.startswith("wall_decal/")]
    floors = [r for r in REGIONS if r.startswith("floor_")]
    gimmicks = [r for r in REGIONS if r.startswith("gimmick_")]

    placements: list[tuple[str, int, int, int, int]] = []

    # Row 1: 7 wall_auto (256x376 -> 260x380 cell) across x=0..1820, y=0..380
    wa_cw, wa_ch = 256 + 2 * PAD, 376 + 2 * PAD
    for i in range(7):
        placements.append((wall_autos[i], i * wa_cw + PAD, PAD, 256, 376))

    # Row 1 right strip (x=1820..2048): 2 wall_overlays stacked vertically (208x156 cell)
    ov_cw, ov_ch = 204 + 2 * PAD, 152 + 2 * PAD
    for j in range(2):
        placements.append((wall_overlays[j], 7 * wa_cw + PAD, j * ov_ch + PAD, 204, 152))

    # Row 2 left: remaining 1 wall_auto at x=0..260, y=380..760
    placements.append((wall_autos[7], PAD, wa_ch + PAD, 256, 376))

    # Row 2 right (x=260..2048, y=380..760): remaining 16 wall_overlays in 2 rows x 8 cols
    for idx, name in enumerate(wall_overlays[2:]):
        sub_row = idx // 8
        sub_col = idx % 8
        px = wa_cw + sub_col * ov_cw + PAD
        py = wa_ch + sub_row * ov_ch + PAD
        placements.append((name, px, py, 204, 152))

    # Row 3 (y=760..1024): 6 floors (164x164 cell) + 9 gimmicks (106x106 cell)
    fl_cw = 160 + 2 * PAD
    row3_y = 2 * wa_ch
    for i, name in enumerate(floors):
        placements.append((name, i * fl_cw + PAD, row3_y + PAD, 160, 160))

    gm_cw = 102 + 2 * PAD
    gm_start_x = len(floors) * fl_cw
    for i, name in enumerate(gimmicks):
        placements.append((name, gm_start_x + i * gm_cw + PAD, row3_y + PAD, 102, 102))

    return placements


def main() -> None:
    placements = pack_regions()
    assert len(placements) == len(REGIONS), f"Expected {len(REGIONS)}, got {len(placements)}"

    canvas = Image.new("RGBA", (ATLAS_W, ATLAS_H), (0, 0, 0, 0))
    boxes: list[tuple[str, int, int, int, int]] = []

    atlas_lines = [
        "",
        "tiles.png",
        f"size: {ATLAS_W},{ATLAS_H}",
        "format: RGBA8888",
        "filter: Linear,Linear",
        "repeat: none",
    ]

    for name, x, y, expected_w, expected_h in placements:
        src_path = ASSETS_DIR / f"{name}.png"
        with Image.open(src_path) as im:
            src = im.convert("RGBA")
        w, h = src.size
        assert (w, h) == (expected_w, expected_h), f"{name}: expected {(expected_w, expected_h)}, got {(w, h)}"
        bx0, by0, bx1, by1 = x - PAD, y - PAD, x + w + PAD, y + h + PAD
        assert 0 <= bx0 and 0 <= by0 and bx1 <= ATLAS_W and by1 <= ATLAS_H, f"{name} out of bounds: {(bx0, by0, bx1, by1)}"
        for oname, ox0, oy0, ox1, oy1 in boxes:
            overlap = not (bx1 <= ox0 or bx0 >= ox1 or by1 <= oy0 or by0 >= oy1)
            assert not overlap, f"Overlap between {name} and {oname}"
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

    canvas.save(ATLAS_PNG, format="PNG", optimize=True)
    ATLAS_TXT.write_text("\n".join(atlas_lines) + "\n", encoding="utf-8")

    # Verify round-trip pixel equality for every region
    with Image.open(ATLAS_PNG) as check_img:
        check_rgba = check_img.convert("RGBA")
        for name, x, y, w, h in placements:
            with Image.open(ASSETS_DIR / f"{name}.png") as orig:
                orig_rgba = orig.convert("RGBA")
            cropped = check_rgba.crop((x, y, x + w, y + h))
            assert list(cropped.getdata()) == list(orig_rgba.getdata()), f"Pixel mismatch for {name}"

    png_kb = ATLAS_PNG.stat().st_size / 1024
    print(f"Packed {len(placements)} sprites into {ATLAS_PNG.name} ({ATLAS_W}x{ATLAS_H}, {png_kb:.1f} KB) + {ATLAS_TXT.name}")


if __name__ == "__main__":
    main()
