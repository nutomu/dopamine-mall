#!/usr/bin/env python3
"""ドパミン・モールの床・壁タイルをコード生成する v2。

調査レポート（research_notes/dungeon-tile-generation-research-20261205-1402）
の Phase 0「コード描画タイルのアップグレード」を実装したもの。

設計の要点:
- タイル可能ノイズ: 整数周期の value noise + fBm。対向する辺が必ず一致
  するので、3x3 に並べても継ぎ目が出ない（Ronja の tiling-noise の手法）。
- 床: 決定論的な下地（タイル目地・板・カーペットの模様）＋ノイズによる
  明暗・斑点・木目。外枠のボーダーは描かない（旧タイルの継ぎ目の原因）。
  1素材につき2バリアント（a/b）。ノイズのシードだけが違う。
- 壁: 上面＋前面＋巾木のコード組み立て（レポート §2.7）。上面は
  32x16 のレンガ、前面は 64x32 のレンガ、running bond。8バリアントは
  現行の wallAutoMask と同じ規約（bit0=北露出、bit1=東露出、bit2=西露出、
  露出辺の上面 16px を暗くする。前面は全バリアント共通）。
- 床は 160x160。壁は 256x448（上面256＋前面192）で、表示 102x178
  （TILE=102、上面102px＋前面76px）と上面:前面の比がほぼ一致する。
  旧 256x448（上面:前面=64:48 前提）を 102x150 に伸ばすと前面が
  48px より高く描かれ、縦に並んだ壁で次タイルに隠れきらない分が
  赤い横帯として残る（2026-12-15、にゅーいちの指摘）。

使い方:
  python3 tools/generate_tiles_v2.py [--out DIR] [--check]
  --out: 出力先（既定: ~/workspace/generated/tiles_v2）
  --check: 3x3 並べた継ぎ目チェック画像も出す

出力:
  floor_mall_a.png / floor_mall_b.png
  floor_wood_a.png / floor_wood_b.png
  floor_carpet_a.png / floor_carpet_b.png
  wall_auto/wall_0.png ... wall_7.png
"""
import argparse
import hashlib
import os
import sys

import numpy as np
from PIL import Image

# ---------------------------------------------------------------------------
# タイル可能ノイズ
# ---------------------------------------------------------------------------

def value_noise(w, h, period_x, period_y, seed):
    """整数周期の value noise。左右・上下の辺が一致する。
    period_x は w の約数、period_y は h の約数であること。
    戻り値は (h, w) の float 配列（0..1）。"""
    rng = np.random.default_rng(seed)
    lat = rng.random((period_y + 1, period_x + 1))
    lat[-1, :] = lat[0, :]
    lat[:, -1] = lat[:, 0]
    xs = np.arange(w) * period_x / w
    ys = np.arange(h) * period_y / h
    x0 = np.floor(xs).astype(int)
    y0 = np.floor(ys).astype(int)
    fx = xs - x0
    fy = ys - y0
    sx = fx * fx * (3 - 2 * fx)
    sy = fy * fy * (3 - 2 * fy)
    ly0 = lat[y0]
    ly1 = lat[y0 + 1]
    v00 = ly0[:, x0]
    v10 = ly0[:, x0 + 1]
    v01 = ly1[:, x0]
    v11 = ly1[:, x0 + 1]
    top = v00 + (v10 - v00) * sx[None, :]
    bot = v01 + (v11 - v01) * sx[None, :]
    return top + (bot - top) * sy[:, None]


def fbm(w, h, base_period, octaves, seed):
    """タイル可能な fBm。base_period * 2^k が w, h の約数であること。"""
    total = np.zeros((h, w))
    amp = 1.0
    norm = 0.0
    for o in range(octaves):
        p = base_period * (2 ** o)
        total += amp * value_noise(w, h, p, p, seed + o * 7919)
        norm += amp
        amp *= 0.5
    return total / norm


def hash01(*ints):
    """整数の組から 0..1 の決定的な値。レンガごとの色調などに使う。"""
    m = hashlib.sha256()
    for v in ints:
        m.update(str(int(v)).encode())
    return int(m.hexdigest()[:8], 16) / 0xFFFFFFFF


def to_image(arr):
    """(h, w, 3) float 配列（0..255）→ PIL Image（RGBA）。"""
    a = np.clip(np.round(arr), 0, 255).astype(np.uint8)
    return Image.fromarray(a, "RGB").convert("RGBA")


# ---------------------------------------------------------------------------
# 床タイル（160x160）
# ---------------------------------------------------------------------------
SIZE = 160


def floor_mall(seed):
    """テナント階：明るい大理石タイル。40px 周期の目地＋セルごとの色調＋斑点。"""
    h = w = SIZE
    base = np.array([232.0, 219.0, 189.0])
    img = np.zeros((h, w, 3))
    # セルごとの色調（40px セル。周期ノイズから読むので左右・上下で一致）
    cell_noise = value_noise(w, h, 4, 4, seed + 11)
    # セル中心の値をセル全体に広げる
    cell_tone = np.zeros((h, w))
    for cy in range(4):
        for cx in range(4):
            v = cell_noise[cy * 40 + 20, cx * 40 + 20]
            cell_tone[cy * 40:(cy + 1) * 40, cx * 40:(cx + 1) * 40] = 0.94 + 0.12 * v
    img[:] = base[None, None, :] * cell_tone[:, :, None]
    # 目地（2px、40px 周期＝タイルの辺にも来るので継ぎ目は連続する）
    grout = np.array([196.0, 181.0, 150.0])
    for p in (0, 40, 80, 120):
        img[p:p + 2, :, :] = grout[None, None, :]
        img[:, p:p + 2, :] = grout[None, None, :]
    # 斑点・質感（細かい fBm）
    speck = fbm(w, h, 4, 4, seed + 23)
    img *= (0.96 + 0.08 * speck)[:, :, None]
    # ごく薄い大理石の筋（低周波ノイズの帯だけ少し暗く）
    veins = value_noise(w, h, 2, 2, seed + 37)
    band = (np.abs(veins - 0.5) < 0.02)
    img[band] *= 0.98
    return to_image(img)


def floor_wood(seed, knot):
    """スーパー階：木の板。20px の横板＋木目＋板ごとの色調＋継ぎ目。"""
    h = w = SIZE
    base = np.array([186.0, 128.0, 68.0])
    img = np.zeros((h, w, 3))
    # 板ごとの色調（板は横に通っているので x 方向の継ぎ目は問題なし。
    # 上下の境界は板の境目の線で隠れる）
    for row in range(8):
        tone = 0.92 + 0.16 * hash01(seed, row)
        img[row * 20:(row + 1) * 20, :, :] = base[None, None, :] * tone
    # 木目：横に伸びたノイズ（x 方向に長く、y 方向に細かい）
    grain = value_noise(w, h, 3, 48, seed + 41)
    dark = grain < 0.42
    img[dark] *= 0.90
    light = grain > 0.72
    img[light] *= 1.06
    # 木目の短いダッシュ（板の中、辺から離れた位置にだけ）
    rng = np.random.default_rng(seed + 53)
    for row in range(8):
        y0 = row * 20
        for _ in range(3):
            x = int(rng.integers(16, 136))
            y = y0 + int(rng.integers(3, 17))
            ln = int(rng.integers(8, 22))
            img[y:y + 1, x:x + ln, :] *= 0.88
    # 板の境目（2px、20px 周期）
    edge = np.array([120.0, 80.0, 40.0])
    for p in range(0, 160, 20):
        img[p:p + 2, :, :] = edge[None, None, :]
    # 板の継ぎ目（縦2px、板ごとにずらす。辺から離す）
    for row in range(8):
        x = 24 + int(hash01(seed, row, 7) * 112)
        img[row * 20 + 2: (row + 1) * 20, x:x + 2, :] = edge[None, None, :]
    # 節（バリアント b のみ。辺から離れた位置）
    if knot:
        cx, cy = 104, 92
        for r, mult in ((10, 0.88), (7, 0.92), (4, 0.96)):
            yy, xx = np.ogrid[:h, :w]
            mask = ((xx - cx) / (r * 1.4)) ** 2 + ((yy - cy) / r) ** 2 <= 1.0
            img[mask] *= mult
    # 斑点
    speck = fbm(w, h, 4, 3, seed + 67)
    img *= (0.97 + 0.06 * speck)[:, :, None]
    return to_image(img)


def floor_carpet(seed):
    """イベント階：赤いカーペット。ダイヤ模様＋織り目＋使い古しの斑。"""
    h = w = SIZE
    base = np.array([178.0, 42.0, 52.0])
    img = np.zeros((h, w, 3))
    img[:] = base[None, None, :]
    # 大まかな斑（低周波）
    blotch = fbm(w, h, 2, 3, seed + 71)
    img *= (0.94 + 0.12 * blotch)[:, :, None]
    # ダイヤ模様（40px グリッド、奇数行は半分ずらす。辺に触れないので継ぎ目は安全）
    yy, xx = np.ogrid[:h, :w]
    for row in range(4):
        for col in range(4):
            cx = col * 40 + 20 + (20 if row % 2 else 0)
            if cx >= w:
                cx -= w
            cy = row * 40 + 20
            d = (np.abs(xx - cx) + np.abs(yy - cy))
            dia = d <= 7
            img[dia] *= 1.18
            inner = d <= 3
            img[inner] *= 0.86
    # 織り目（細かい市松、ごく薄く）
    weave = ((xx + yy) % 2 == 0)
    img[weave] *= 1.02
    img[~weave] *= 0.99
    # 使い古しの斑点
    speck = fbm(w, h, 8, 3, seed + 83)
    img *= (0.97 + 0.06 * speck)[:, :, None]
    return to_image(img)


# ---------------------------------------------------------------------------
# 壁タイル（256x448）。上面 y0-255、前面 y256-447、巾木 y420-447。
# ---------------------------------------------------------------------------
WW, WH = 256, 448
TOP_H = 256


def draw_bricks(img, y0, y1, bw, bh, base, mortar, tone_range, seed,
                offset_row=True):
    """running bond のレンガを描く。x 方向は bw が WW の約数なので横に継げる。
    レンガごとの色調は (列, 行) のハッシュで決め、ずらし行の端の半レンガも
    向こう側の半分と同一の列番号になるようにする。
    描き方：面全体を目地色で塗り、各レンガを 1px ずつ内側に寄せて描く
    （隣との隙間が 2px の目地になる。タイルの辺でも同じ 2px になる）。"""
    h, w, _ = img.shape
    img[y0:y1, :, :] = np.array(mortar)[None, None, :]
    for row in range((y1 - y0) // bh):
        ry0 = y0 + row * bh
        off = (bw // 2) if (offset_row and row % 2 == 1) else 0
        for col in range(-1, w // bw + 1):
            cx0 = col * bw - off
            # canonical な列番号（端の半レンガは向こう側の半分と同一）
            canon = (col - (1 if off else 0)) % (w // bw)
            tone = 1.0 - tone_range / 2 + tone_range * hash01(seed, canon, row)
            x0 = max(cx0 + 1, 0)
            x1 = min(cx0 + bw - 1, w)
            if x1 <= x0:
                continue
            img[ry0 + 1:ry0 + bh - 1, x0:x1, :] = \
                np.array(base)[None, None, :] * tone
            # レンガの陰影：上辺を明るく、下辺を暗く（光は上から）
            img[ry0 + 1:ry0 + 4, x0:x1, :] *= 1.08
            img[ry0 + bh - 4:ry0 + bh - 1, x0:x1, :] *= 0.92


def wall_tile(mask):
    """壁オートタイル 1枚。mask: bit0=北露出、bit1=東露出、bit2=西露出。
    露出辺の上面 16px を暗くする（現行の規約と同じ）。前面は全共通。"""
    img = np.zeros((WH, WW, 3))
    # 上面：タン色の小レンガ（32x16）
    draw_bricks(img, 0, TOP_H, 32, 16,
                base=(188.0, 162.0, 118.0), mortar=(148.0, 124.0, 84.0),
                tone_range=0.14, seed=101)
    # 前面：暗い赤レンガ（64x32）
    draw_bricks(img, TOP_H, WH, 64, 32,
                base=(148.0, 54.0, 44.0), mortar=(108.0, 34.0, 30.0),
                tone_range=0.12, seed=202)
    # 上面と前面の境の影は、前面の上辺に落とす。
    # （上面の下辺に置くと、壁が縦に並んだときにタイルの境目ごとに
    # 横線が出る。2026-12-06、にゅーいちの指摘。
    # 上面は上下の辺がどちらも目地色1pxで一致するので、縦に積んでも
    # 継ぎ目は内部の目地と同じ2pxになり、線が目立たない）
    # 前面の質感（横方向にだけ継げるノイズ）
    speck = value_noise(WW, WH, 8, 8, 303)
    img *= (0.97 + 0.06 * speck)[:, :, None]
    # 上面の影：前面の上辺に 8px のグラデーションで落とす
    # （上面がせり出して前面に影を落とす、という見た目。
    #  前面が見えるのは壁の列の一番下や単独の壁だけなので、
    #  縦に並んだ上面の境目には出ない）
    for dy in range(8):
        img[TOP_H + dy, :, :] *= 0.70 + 0.30 * (dy / 8.0)
    # 巾木（下端28px）：暗い帯＋上辺のハイライト線
    img[WH - 28:WH, :, :] = np.array([88.0, 26.0, 24.0])[None, None, :]
    img[WH - 28:WH - 25, :, :] = np.array([128.0, 48.0, 40.0])[None, None, :]
    # 露出辺の暗化（上面のみ、16px）
    if mask & 1:  # 北＝上面の上辺
        img[0:16, :, :] *= 0.65
    if mask & 2:  # 東＝上面の右辺
        img[0:TOP_H, WW - 16:WW, :] *= 0.65
    if mask & 4:  # 西＝上面の左辺
        img[0:TOP_H, 0:16, :] *= 0.65
    return to_image(img)


# ---------------------------------------------------------------------------
# 生成
# ---------------------------------------------------------------------------

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", default=os.path.expanduser("~/workspace/generated/tiles_v2"))
    ap.add_argument("--check", action="store_true",
                    help="3x3 並べた継ぎ目チェック画像も出す")
    args = ap.parse_args()
    out = args.out
    os.makedirs(os.path.join(out, "wall_auto"), exist_ok=True)

    floors = {
        "floor_mall_a": lambda: floor_mall(1001),
        "floor_mall_b": lambda: floor_mall(2002),
        "floor_wood_a": lambda: floor_wood(3003, knot=False),
        "floor_wood_b": lambda: floor_wood(4004, knot=True),
        "floor_carpet_a": lambda: floor_carpet(5005),
        "floor_carpet_b": lambda: floor_carpet(6006),
    }
    for name, fn in floors.items():
        im = fn()
        p = os.path.join(out, name + ".png")
        im.save(p)
        print("wrote", p, im.size)
        if args.check:
            rep = Image.new("RGBA", (SIZE * 3, SIZE * 3), (255, 255, 255, 255))
            for i in range(3):
                for j in range(3):
                    rep.paste(im, (i * SIZE, j * SIZE), im)
            rp = os.path.join(out, "repeat_" + name + ".png")
            rep.save(rp)
            print("wrote", rp)

    for mask in range(8):
        im = wall_tile(mask)
        p = os.path.join(out, "wall_auto", f"wall_{mask}.png")
        im.save(p)
        print("wrote", p, im.size)
        if args.check:
            # 横に 3枚並べた継ぎ目チェック（壁は横方向にだけ継げる）
            rep = Image.new("RGBA", (WW * 3, WH), (255, 255, 255, 255))
            for i in range(3):
                rep.paste(im, (i * WW, 0), im)
            rp = os.path.join(out, f"repeat_wall_{mask}.png")
            rep.save(rp)
            print("wrote", rp)

    print("done.")


if __name__ == "__main__":
    main()
