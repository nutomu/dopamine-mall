#!/usr/bin/env python3
"""Generate the asset-management page from the game's master data.

The page is a *view*, never a second master:

- Enemy / skill / item / facility definitions come from the Java enums.
- Sprite assignment comes from ``Sprites.java`` (chibi key, legacy sprite,
  item / prop / gimmick mapping) and the texture atlases under
  ``android/assets/sprites2d``.
- SE / BGM assignment comes from ``SoundEffects.java`` / ``MusicManager.java``.
- Adopted-but-not-yet-integrated work comes from ``docs/ADOPTED_ASSETS.md``.
- Unadopted candidates are deliberately not read here; they stay on the
  (private) candidate dashboard / local storage.

Images and audio are referenced from the game assets that GitHub Pages
already serves (``../assets/...`` relative to ``/dashboard/``), so the
generated page duplicates no binary files.  The GWT preloader renames
served files with a content hash (``splash/hero-<hash>.png``), so CI
passes ``--assets-txt`` (the dist ``assets/assets.txt``) and logical
paths are resolved through it; without it, plain names are used for
local previews.  In CI the page is only
regenerated when one of those master inputs changes (see the cache key in
``.github/workflows/daily-apk.yml``).
"""

from __future__ import annotations

import argparse
import html
import json
import math
import re
import sys
from dataclasses import dataclass, field
from datetime import datetime
from pathlib import Path
from zoneinfo import ZoneInfo

ROOT = Path(__file__).resolve().parent.parent
CORE = ROOT / "core/src/com/nutomu/dopaminemall"
ASSETS = ROOT / "android/assets"

# Logical asset path -> served file name, from the GWT dist assets.txt.
# Empty for local previews, where plain file names are correct.
ASSET_URL_MAP: dict[str, str] = {}
REFERENCED_ASSETS: set[str] = set()


def load_asset_url_map(assets_txt: Path) -> dict[str, str]:
    """Parse GWT preloader assets.txt lines: type:logical:served:size:mime:1."""
    mapping = {}
    for line in read(assets_txt).splitlines():
        parts = line.split(":")
        if len(parts) >= 3 and parts[0] in ("i", "t", "b", "a"):
            mapping[parts[1]] = parts[2]
    return mapping


def asset_url(asset_base: str, logical_path: str) -> str:
    REFERENCED_ASSETS.add(logical_path)
    return asset_base + ASSET_URL_MAP.get(logical_path, logical_path)


def read(path: Path) -> str:
    return path.read_text(encoding="utf-8")


def esc(value: object) -> str:
    return html.escape(str(value), quote=True)


# --------------------------------------------------------------------------
# Small Java-source parsing helpers (enums and switch mappings only).
# --------------------------------------------------------------------------

def split_args(text: str) -> list[str]:
    """Split a Java argument list on top-level commas."""
    args, buf, depth, quote = [], [], 0, None
    i = 0
    while i < len(text):
        ch = text[i]
        if quote:
            buf.append(ch)
            if ch == "\\" and i + 1 < len(text):
                buf.append(text[i + 1])
                i += 1
            elif ch == quote:
                quote = None
        elif ch in "\"'":
            quote = ch
            buf.append(ch)
        elif ch in "([{":
            depth += 1
            buf.append(ch)
        elif ch in ")]}":
            depth -= 1
            buf.append(ch)
        elif ch == "," and depth == 0:
            args.append("".join(buf).strip())
            buf = []
        else:
            buf.append(ch)
        i += 1
    if "".join(buf).strip():
        args.append("".join(buf).strip())
    return args


def java_string(token: str) -> str:
    token = token.strip()
    if len(token) >= 2 and token[0] == '"' and token[-1] == '"':
        return bytes(token[1:-1], "utf-8").decode("unicode_escape") \
            if "\\" in token else token[1:-1]
    return token


def java_number(token: str, constants: dict[str, float] | None = None) -> float:
    token = token.strip()
    if constants and token in constants:
        return constants[token]
    return float(re.sub(r"(?<=[0-9.])[fFdDlL]$", "", token))


def numeric_constants(source: str) -> dict[str, float]:
    out = {}
    for name, value in re.findall(
            r"static final (?:double|float|int|long) ([A-Z][A-Z0-9_]*)\s*=\s*"
            r"(-?[0-9][0-9_]*(?:\.[0-9]+)?)[fFdDlL]?\s*;", source):
        out[name] = float(value.replace("_", ""))
    return out


def enum_entries(source: str, enum_marker: str, end_marker: str):
    """Yield (name, raw_args) for each constant of the named enum."""
    start = source.index(enum_marker) + len(enum_marker)
    segment = source[start:source.index(end_marker, start)]
    pos = 0
    pattern = re.compile(r"(?m)^[ \t]{4,8}([A-Z][A-Z0-9_]*)\(")
    while True:
        m = pattern.search(segment, pos)
        if not m:
            return
        depth, quote, i = 1, None, m.end()
        while i < len(segment) and depth:
            ch = segment[i]
            if quote:
                if ch == "\\":
                    i += 1
                elif ch == quote:
                    quote = None
            elif ch in "\"'":
                quote = ch
            elif ch == "(":
                depth += 1
            elif ch == ")":
                depth -= 1
            i += 1
        yield m.group(1), segment[m.end():i - 1]
        pos = i
        if segment[i - 1:i + 1].endswith(";") or \
                segment[i:i + 2].strip().startswith(";"):
            return


def method_segment(source: str, start_marker: str) -> str:
    start = source.index(start_marker)
    nxt = re.search(r"\n    (?:public|private|protected|static) ", source[start + 10:])
    end = start + 10 + nxt.start() if nxt else len(source)
    return source[start:end]


def switch_string_map(source: str, start_marker: str) -> dict[str, object]:
    """Parse `case A: case B: return "x";` groups from a switch method."""
    segment = method_segment(source, start_marker)
    mapping: dict[str, object] = {}
    pending: list[str] = []
    for line in segment.splitlines():
        stripped = line.strip()
        case = re.match(r"case ([A-Z][A-Z0-9_]*):", stripped)
        if case:
            pending.append(case.group(1))
            continue
        if stripped.startswith("default:"):
            pending.append("__default__")
            continue
        ternary = re.search(r'return isBoss \? "([^"]+)" : "([^"]+)"', stripped)
        plain = re.search(r'return (?:cachedRegion\()?"([^"]+)"', stripped)
        concat = re.search(r'return "([^"]+)" \+ dir', stripped)
        value = None
        if ternary:
            value = {"boss": ternary.group(1), "mob": ternary.group(2)}
        elif concat:
            value = concat.group(1) + "{dir}"
        elif plain:
            value = plain.group(1)
        if value is not None and pending:
            for key in pending:
                mapping[key] = value
            pending = []
    return mapping


def switch_return_map(source: str, start_marker: str,
                      value_pattern: str) -> dict[str, str]:
    segment = method_segment(source, start_marker)
    mapping: dict[str, str] = {}
    pending: list[str] = []
    for line in segment.splitlines():
        stripped = line.strip()
        case = re.match(r"case ([0-9]+|[A-Z][A-Z0-9_]*):", stripped)
        if case:
            pending.append(case.group(1))
            continue
        m = re.search(value_pattern, stripped)
        if m and pending:
            for key in pending:
                mapping[key] = m.group(1)
            pending = []
    return mapping


# --------------------------------------------------------------------------
# Master-data model
# --------------------------------------------------------------------------

@dataclass
class Skill:
    key: str
    name: str
    cost: float
    description: str


@dataclass
class Enemy:
    key: str
    name: str
    english: str
    hp_ratio: float
    atk_ratio: float
    def_ratio: float
    min_floor: int
    max_floor: int
    spawn_weight: float
    weight_kg: int
    skills: list[str] = field(default_factory=list)
    category: str = ""
    boss_floor: int | None = None
    boss_rank: str = ""
    sprite_name: str = ""
    sprite_kind: str = ""          # 専用歩行 / 旧絵 / 仮絵・流用
    splash: str | None = None


@dataclass
class Item:
    key: str
    name: str
    type: str
    heal: float
    dopamine: float
    attack: float
    defense: float
    min_floor: int
    rarity: float
    icon: str
    icon_fallback: bool


CATEGORY_LABELS = {
    "CUSTOMER": "客系", "STAFF": "スタッフ系",
    "ANIMAL_MASCOT": "動物・着ぐるみ系", "CELESTIAL": "天体・神話系",
}
ITEM_TYPE_LABELS = {
    "CONSUMABLE": "消耗品", "WEAPON": "武器", "ARMOR": "防具", "ARROW": "投擲",
}
GENERIC_SPRITES = {"customer", "clerk", "guard"}


def parse_skills() -> dict[str, Skill]:
    source = read(CORE / "EnemySkill.java")
    skills = {}
    for key, raw in enum_entries(source, "public enum EnemySkill {",
                                 "\n    /** 日本語スキル名。 */"):
        args = split_args(raw)
        skills[key] = Skill(key, java_string(args[0]),
                            float(args[2]), java_string(args[3]))
    return skills


def parse_enemies(skills: dict[str, Skill]) -> list[Enemy]:
    source = read(CORE / "Enemy.java")
    constants = numeric_constants(source)
    categories = switch_return_map(
        source, "public Category category()",
        r"return Category\.([A-Z_]+);")
    boss_kind = switch_return_map(
        source, "public static Kind bossKind(int floorNumber)",
        r"return Kind\.([A-Z_]+);")
    boss_rank = switch_return_map(
        source, "public static BossRank bossRank(int floorNumber)",
        r"return BossRank\.([A-Z_]+);")
    boss_by_kind = {kind: int(floor) for floor, kind in boss_kind.items()}

    sprites = read(CORE / "Sprites.java")
    chibi = switch_string_map(sprites, "public String enemyChibiKey(")
    legacy = switch_string_map(sprites, "public String enemySpriteName(Enemy.Kind kind) {")
    directional = set(switch_return_map(
        sprites, "public boolean hasDirectionSprites(",
        r"return (true);").keys())

    enemies = []
    for key, raw in enum_entries(source, "public enum Kind {",
                                 "\n        /** 日本語名（仕様上の名称）。 */"):
        args = split_args(raw)
        enemy = Enemy(
            key=key,
            name=java_string(args[0]),
            english=java_string(args[1]),
            hp_ratio=float(args[3]), atk_ratio=float(args[4]),
            def_ratio=float(args[5]),
            min_floor=int(float(args[6])), max_floor=int(float(args[7])),
            spawn_weight=float(args[8]), weight_kg=int(float(args[12])),
            skills=[a.replace("EnemySkill.", "") for a in args[13:]
                    if a.startswith("EnemySkill.")],
            category=CATEGORY_LABELS.get(categories.get(key, ""), ""),
            boss_floor=boss_by_kind.get(key),
        )
        if enemy.boss_floor is not None:
            rank = boss_rank.get(str(enemy.boss_floor), "")
            enemy.boss_rank = {"MID": "中ボス", "MAJOR": "大ボス"}.get(rank, rank)
        # Sprite assignment: dedicated chibi walk first, then the legacy
        # directional / single image named by Sprites.enemySpriteName.
        chibi_key = chibi.get(key)
        if isinstance(chibi_key, dict):
            chibi_key = chibi_key["boss"] if enemy.boss_floor else chibi_key["mob"]
        if chibi_key:
            enemy.sprite_name = f"{chibi_key}_d0_idle"
            if not atlas_has(enemy.sprite_name):
                enemy.sprite_name = f"{chibi_key}_d0_f0"
            enemy.sprite_kind = "専用歩行"
        else:
            base = str(legacy.get(key, legacy.get("__default__", "customer")))
            enemy.sprite_name = f"{base}_0" if key in directional else base
            enemy.sprite_kind = "仮絵・流用" if base in GENERIC_SPRITES else "旧絵"
        enemy.splash = splash_for(enemy)
        enemies.append(enemy)
    _ = constants, skills
    return enemies


def splash_candidates(enemy: Enemy) -> list[str]:
    lower = enemy.key.lower()
    prefer_boss = enemy.spawn_weight <= 0 and enemy.key not in (
        "GUARD_YOUNG", "GUARD_OLD") or enemy.key in (
        "PART_TIMER", "EMPLOYEE", "ANGEL")
    names = ([f"boss_{lower}.png"] if prefer_boss else []) + \
        [f"enemy_{lower}.png", f"{lower}.png"]
    return names


def splash_for(enemy: Enemy) -> str | None:
    for name in splash_candidates(enemy):
        if (ASSETS / "splash" / name).exists():
            return f"splash/{name}"
    return None


def enemy_stats(enemy: Enemy, skills: dict[str, Skill]) -> tuple[int, int, int, int]:
    """Representative HP/ATK/DEF, mirroring Enemy.Kind's budget formula."""
    floor = enemy.boss_floor or enemy.min_floor
    multiplier = {"中ボス": 1.45, "大ボス": 1.70}.get(enemy.boss_rank, 1.0)
    budget = (24.0 + 4.1 * max(1, floor)) * multiplier
    if not enemy.boss_floor:
        budget *= 1.0 - sum(skills[s].cost for s in enemy.skills if s in skills)
    hp_r, atk_r, def_r = enemy.hp_ratio, enemy.atk_ratio, enemy.def_ratio
    if enemy.boss_floor and enemy.spawn_weight > 0:
        hp_r, atk_r, def_r = 0.63, 0.35, 0.02  # dual-role mid-boss ratios
    if def_r > 0.08:
        excess = def_r - 0.08
        def_r = 0.08
        rest = hp_r + atk_r
        hp_r += excess * (hp_r / rest if rest else 1.0)
        atk_r += excess * (atk_r / rest if rest else 0.0)
    return (floor,
            max(1, round(budget * hp_r)),
            max(1, round(budget * atk_r / 4.0)),
            max(0, round(budget * def_r / 5.0)))


def tier_of(enemy: Enemy) -> str:
    if enemy.min_floor >= 90:
        return "天界"
    if enemy.min_floor >= 81:
        return "上層"
    if enemy.min_floor >= 51:
        return "中層"
    return "下層"


def parse_items() -> list[Item]:
    source = read(CORE / "Item.java")
    constants = numeric_constants(source)
    icons = switch_string_map(read(CORE / "Sprites.java"),
                              "public TextureRegion itemTexture(")
    items = []
    for key, raw in enum_entries(source, "public enum Kind {",
                                 "\n        /** 日本語名（仕様上の名称）。 */"):
        args = split_args(raw)
        icon = icons.get(key)
        items.append(Item(
            key=key, name=java_string(args[0]),
            type=ITEM_TYPE_LABELS.get(args[3].replace("Type.", ""), args[3]),
            heal=java_number(args[4], constants),
            dopamine=java_number(args[5], constants),
            attack=java_number(args[6], constants),
            defense=java_number(args[7], constants),
            min_floor=int(java_number(args[8], constants)),
            rarity=java_number(args[9], constants),
            icon=str(icon or icons.get("__default__", "drink")),
            icon_fallback=icon is None,
        ))
    return items


def parse_facilities() -> list[dict]:
    source = read(CORE / "Facility.java")
    out = []
    for key, raw in enum_entries(source, "public enum Facility {",
                                 "\n    /** 日本語名（仕様上の名称）。 */"):
        args = split_args(raw)
        out.append({"key": key, "name": java_string(args[0]),
                    "description": java_string(args[2]),
                    "tile": args[4].replace("Floor.Tile.", "")})
    return out


def parse_audio() -> tuple[list[dict], list[dict], list[str]]:
    se_source = read(CORE / "SoundEffects.java")
    ses = []
    for key, raw in enum_entries(se_source, "public enum Se {",
                                 "\n        final String fileName;"):
        args = split_args(raw)
        file_name = java_string(args[0])
        ses.append({"key": key, "file": f"sounds/{file_name}",
                    "volume": float(args[1].rstrip("f")),
                    "exists": (ASSETS / "sounds" / file_name).exists()})
    music_source = read(CORE / "MusicManager.java")
    labels = {"lower": "下層フロア", "dungeon": "中層以上のダンジョン",
              "boss": "ボスフロア／モンスターハウス"}
    bgms = []
    for var, file_name in re.findall(
            r'(\w+) = Gdx\.audio\.newMusic\(Gdx\.files\.internal\("music/([^"]+)"\)\)',
            music_source):
        bgms.append({"key": var, "label": labels.get(var, var),
                     "file": f"music/{file_name}",
                     "exists": (ASSETS / "music" / file_name).exists()})
    loaded = {Path(b["file"]).name for b in bgms}
    unused = sorted(p.name for p in (ASSETS / "music").glob("*.ogg")
                    if p.name not in loaded)
    return ses, bgms, unused


# --------------------------------------------------------------------------
# Texture atlases (so the page can show sprites without duplicating PNGs)
# --------------------------------------------------------------------------

@dataclass
class Region:
    page: str
    page_w: int
    page_h: int
    x: int
    y: int
    w: int
    h: int


_ATLAS: dict[str, Region] | None = None


def atlas_regions() -> dict[str, Region]:
    global _ATLAS
    if _ATLAS is not None:
        return _ATLAS
    regions: dict[str, Region] = {}
    # Same lookup order as Sprites.cachedRegion: characters, world, tiles.
    for atlas_name in ("characters", "world", "tiles"):
        path = ASSETS / "sprites2d" / f"{atlas_name}.atlas"
        if not path.exists():
            continue
        page, page_w, page_h, current = "", 0, 0, None
        props: dict[str, str] = {}

        def flush():
            if current and "xy" in props and "size" in props:
                x, y = (int(v) for v in props["xy"].split(","))
                w, h = (int(v) for v in props["size"].split(","))
                regions.setdefault(current, Region(page, page_w, page_h, x, y, w, h))

        for line in read(path).splitlines():
            if not line.strip():
                flush()
                current, props = None, {}
            elif not line.startswith(" "):
                if line.endswith(".png"):
                    flush()
                    page, current, props = line.strip(), None, {}
                else:
                    flush()
                    current, props = line.strip(), {}
            else:
                key, _, value = line.strip().partition(":")
                if key == "size" and current is None:
                    page_w, page_h = (int(v) for v in value.split(","))
                else:
                    props[key] = value.strip()
        flush()
    _ATLAS = regions
    return regions


def atlas_has(name: str) -> bool:
    return name in atlas_regions()


def sprite_html(name: str, asset_base: str, max_w: int = 112,
                max_h: int = 128, label: str = "") -> str:
    region = atlas_regions().get(name)
    title = esc(label or name)
    if region:
        scale = min(max_w / region.w, max_h / region.h)
        w, h = max(1, round(region.w * scale)), max(1, round(region.h * scale))
        style = (
            f"width:{w}px;height:{h}px;"
            f"background-image:url('{asset_url(asset_base, 'sprites2d/' + region.page)}');"
            f"background-size:{round(region.page_w * scale)}px "
            f"{round(region.page_h * scale)}px;"
            f"background-position:{-round(region.x * scale)}px "
            f"{-round(region.y * scale)}px;")
        return f'<span class="sprite" role="img" aria-label="{title}" style="{style}"></span>'
    if (ASSETS / "sprites2d" / f"{name}.png").exists():
        return (f'<img class="sprite-img" alt="{title}" loading="lazy" '
                f'src="{esc(asset_url(asset_base, "sprites2d/" + name + ".png"))}">')
    return f'<span class="sprite-missing">{title}<br>画像なし</span>'


# --------------------------------------------------------------------------
# Adopted-assets ledger (docs/ADOPTED_ASSETS.md)
# --------------------------------------------------------------------------

LINEUP_ALIASES = {
    "女性客": "ドパガキ女性客",
    "アルバイト田中": "アルバイト 田中",
    "鳥": "逃げ出した鳥",
    "蛇": "逃げ出した蛇",
    "クマ": "クマの着ぐるみ",
    "ウサギ": "ウサギの着ぐるみ",
    "狂った田中": "狂ったアルバイト 田中",
}


def parse_ledger() -> tuple[list[dict], list[str]]:
    """Return (sections, confirmed lineup names) from the ledger."""
    text = read(ROOT / "docs/ADOPTED_ASSETS.md")
    sections: list[dict] = []
    lineup: list[str] = []
    current = None
    in_lineup = False
    for line in text.splitlines():
        if line.startswith("## "):
            current = {"title": line[3:].strip(), "items": []}
            sections.append(current)
            in_lineup = "敵ラインアップ" in line
        elif line.startswith("### ") and current is not None:
            current["items"].append(("heading", line[4:].strip()))
        elif line.startswith("- ") and current is not None:
            item = line[2:].strip()
            current["items"].append(("item", item))
            if in_lineup:
                lineup.extend(lineup_names(item))
    return sections, lineup


def lineup_names(line: str) -> list[str]:
    body = line.split(":", 1)[1] if ":" in line else line
    names = []
    for token in re.split(r"[、／]", body):
        token = re.sub(r"（[^）]*）", "", token).strip()
        for part in token.split("・"):
            part = part.strip()
            if not part:
                continue
            if part == "歪みドパガキ":
                names.extend(["歪みドパガキ（赤）", "歪みドパガキ（黒）"])
            else:
                names.append(LINEUP_ALIASES.get(part, part))
    # 歪みドパガキ（赤・黒） loses its parenthetical above; restore it.
    if "歪みドパガキ（赤・黒）" in body and "歪みドパガキ（赤）" not in names:
        names = [n for n in names if n != "歪みドパガキ"]
        names.extend(["歪みドパガキ（赤）", "歪みドパガキ（黒）"])
    return names


# --------------------------------------------------------------------------
# HTML rendering
# --------------------------------------------------------------------------

CSS = """
:root{color-scheme:dark;--bg:#14101d;--panel:#1f1930;--panel2:#28203f;
--text:#f2edff;--muted:#b8add4;--accent:#ff5fa2;--accent2:#39d5c0;
--warn:#ffb84d;--bad:#ff6b6b;--line:#3a3058}
*{box-sizing:border-box}body{margin:0;background:var(--bg);color:var(--text);
font-family:"Hiragino Kaku Gothic ProN","Noto Sans JP",sans-serif;line-height:1.55}
header{position:sticky;top:0;z-index:5;background:rgba(20,16,29,.94);
border-bottom:2px solid var(--accent);padding:14px 20px 0}
h1{margin:0;font-size:22px}h1 .sub{color:var(--accent2);font-size:14px;margin-left:10px}
.meta{color:var(--muted);font-size:13px;margin:4px 0 10px}
nav{display:flex;gap:6px;flex-wrap:wrap}
nav button{background:var(--panel);color:var(--text);border:1px solid var(--line);
border-bottom:none;border-radius:10px 10px 0 0;padding:8px 16px;cursor:pointer;font-size:15px}
nav button.active{background:var(--panel2);color:var(--accent);font-weight:700}
main{padding:18px 20px 60px;max-width:1500px;margin:auto}
section.tab{display:none}section.tab.active{display:block}
.grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(250px,1fr));gap:14px}
.card{background:var(--panel);border:1px solid var(--line);border-radius:14px;padding:14px}
.card h3{margin:8px 0 2px;font-size:17px}.en{color:var(--muted);font-size:12px}
.thumb{height:150px;display:flex;align-items:flex-end;justify-content:center;gap:10px;
background:radial-gradient(ellipse at 50% 90%,#3a2c5e 0,#211a38 70%);border-radius:10px;padding:8px}
.thumb img.splash{max-height:134px;max-width:45%;object-fit:contain}
.sprite{display:inline-block;background-repeat:no-repeat;flex:none}
.sprite-img{max-width:112px;max-height:128px;object-fit:contain}
.sprite-missing{color:var(--bad);font-size:13px;text-align:center;align-self:center}
.tags{margin:6px 0}.tag{display:inline-block;background:var(--panel2);border:1px solid var(--line);
border-radius:999px;padding:1px 9px;font-size:12px;margin:0 4px 4px 0}
.tag.boss{border-color:var(--accent);color:var(--accent)}
.tag.warn{border-color:var(--warn);color:var(--warn)}
.tag.ok{border-color:var(--accent2);color:var(--accent2)}
dl{display:grid;grid-template-columns:auto 1fr;gap:2px 10px;font-size:13px;margin:8px 0}
dt{color:var(--muted)}dd{margin:0}
.bar{display:flex;height:10px;border-radius:5px;overflow:hidden;margin:4px 0 2px}
.bar i{display:block}.bar .hp{background:#ff5fa2}.bar .atk{background:#ffb84d}.bar .def{background:#39d5c0}
.bar-label{font-size:11px;color:var(--muted)}
.toolbar{display:flex;gap:10px;flex-wrap:wrap;margin:0 0 14px}
.toolbar input,.toolbar select{background:var(--panel);color:var(--text);
border:1px solid var(--line);border-radius:8px;padding:8px 12px;font-size:15px}
.stats{display:grid;grid-template-columns:repeat(auto-fill,minmax(190px,1fr));gap:14px;margin-bottom:18px}
.stat{background:var(--panel);border:1px solid var(--line);border-radius:14px;padding:16px}
.stat b{font-size:30px;color:var(--accent2);display:block}
table{width:100%;border-collapse:collapse;background:var(--panel);border-radius:12px;overflow:hidden}
th,td{padding:9px 12px;border-bottom:1px solid var(--line);text-align:left;font-size:14px;vertical-align:middle}
th{color:var(--muted)}audio{height:34px;max-width:230px}
h2{border-left:5px solid var(--accent);padding-left:10px;margin:26px 0 12px}
.note{color:var(--muted);font-size:14px}
.ledger{columns:2;column-gap:28px}.ledger li{break-inside:avoid;font-size:14px}
@media(max-width:700px){.ledger{columns:1}main{padding:14px 10px 50px}}
"""

JS = """
const tabs=document.querySelectorAll('nav button'),sections=document.querySelectorAll('section.tab');
function show(id){tabs.forEach(b=>b.classList.toggle('active',b.dataset.tab===id));
sections.forEach(s=>s.classList.toggle('active',s.id===id));location.hash=id;}
tabs.forEach(b=>b.onclick=()=>show(b.dataset.tab));
if(location.hash&&document.querySelector(location.hash))show(location.hash.slice(1));
const q=document.getElementById('enemy-search'),tier=document.getElementById('enemy-tier'),
status=document.getElementById('enemy-status');
function filterEnemies(){const word=(q.value||'').toLowerCase(),t=tier.value,s=status.value;
document.querySelectorAll('#characters .card[data-search]').forEach(c=>{
c.style.display=(!word||c.dataset.search.includes(word))&&(!t||c.dataset.tier===t)
&&(!s||(c.dataset.status||'').split(' ').includes(s))?'':'none';});}
q.oninput=filterEnemies;tier.onchange=filterEnemies;status.onchange=filterEnemies;
"""


def tag(text: str, cls: str = "") -> str:
    return f'<span class="tag {cls}">{esc(text)}</span>'


def enemy_card(enemy: Enemy, skills: dict[str, Skill], asset_base: str,
               in_lineup: bool) -> str:
    floor, hp, atk, dfn = enemy_stats(enemy, skills)
    floors = (f"{enemy.min_floor}F" if enemy.min_floor == enemy.max_floor
              else f"{enemy.min_floor}–{enemy.max_floor}F"
              if enemy.max_floor < 9999 else f"{enemy.min_floor}F〜")
    tags = [tag(tier_of(enemy)), tag(enemy.category)]
    if enemy.boss_floor:
        tags.append(tag(f"{enemy.boss_floor}F {enemy.boss_rank}", "boss"))
    if enemy.key in ("GUARD_YOUNG", "GUARD_OLD"):
        tags.append(tag("警備員・特別抽選"))
    elif enemy.spawn_weight == 0 and not enemy.boss_floor:
        tags.append(tag("通常出現なし", "warn"))
    if not in_lineup:
        tags.append(tag("確定ラインアップ外・出現する" if enemy.spawn_weight > 0
                        else "確定ラインアップ外・出現なし", "warn"))
    tags.append(tag(enemy.sprite_kind,
                    "ok" if enemy.sprite_kind == "専用歩行" else "warn"))
    tags.append(tag("スプラッシュ組み込み済み" if enemy.splash
                    else "スプラッシュ未組み込み",
                    "ok" if enemy.splash else "warn"))
    splash_img = (f'<img class="splash" alt="{esc(enemy.name)} スプラッシュアート" '
                  f'loading="lazy" src="{esc(asset_url(asset_base, enemy.splash))}">'
                  if enemy.splash else "")
    skill_rows = "".join(
        f"<dt>{esc(skills[s].name)}</dt><dd>{esc(skills[s].description)}"
        f"（コスト{skills[s].cost:.0%}）</dd>"
        for s in enemy.skills if s in skills)
    search = f"{enemy.name} {enemy.english} {enemy.key}".lower()
    status = ["sprite-dedicated" if enemy.sprite_kind == "専用歩行"
              else "sprite-temp" if enemy.sprite_kind == "仮絵・流用"
              else "sprite-old"]
    status.append("splash-ok" if enemy.splash else "splash-missing")
    if not in_lineup:
        status.append("lineup-out")
    if enemy.boss_floor:
        status.append("boss")
    if enemy.boss_floor and enemy.spawn_weight > 0:
        spawn = f"モブ {floors}（重み {enemy.spawn_weight:g}）／ボス {enemy.boss_floor}F"
    elif enemy.boss_floor:
        spawn = f"ボス {enemy.boss_floor}F のみ"
    elif enemy.key in ("GUARD_YOUNG", "GUARD_OLD"):
        spawn = f"{floors}（特別抽選）"
    elif enemy.spawn_weight == 0:
        spawn = "出現なし"
    else:
        spawn = f"{floors}（重み {enemy.spawn_weight:g}）"
    return f"""<article class="card" data-tier="{esc(tier_of(enemy))}"
 data-search="{esc(search)}" data-status="{' '.join(status)}">
 <div class="thumb">{sprite_html(enemy.sprite_name, asset_base, label=enemy.name)}{splash_img}</div>
 <h3>{esc(enemy.name)}</h3><div class="en">{esc(enemy.english)} / {esc(enemy.key)}</div>
 <div class="tags">{''.join(tags)}</div>
 <dl><dt>出現</dt><dd>{spawn}</dd>
 <dt>代表値</dt><dd>{floor}F：HP {hp} / 攻撃 {atk} / 防御 {dfn}</dd>
 <dt>体重</dt><dd>{enemy.weight_kg}kg</dd>{skill_rows}</dl>
 <div class="bar"><i class="hp" style="width:{enemy.hp_ratio * 100:.0f}%"></i>
 <i class="atk" style="width:{enemy.atk_ratio * 100:.0f}%"></i>
 <i class="def" style="width:{enemy.def_ratio * 100:.0f}%"></i></div>
 <div class="bar-label">配分 HP{enemy.hp_ratio:.0%} / 攻撃{enemy.atk_ratio:.0%}
 / 防御{enemy.def_ratio:.0%}</div></article>"""


def dungeon_cards(asset_base: str) -> str:
    sprites = read(CORE / "Sprites.java")
    groups: list[tuple[str, list[tuple[str, str]]]] = [
        ("床", [("モールタイル A", "floor_mall_a"), ("モールタイル B", "floor_mall_b"),
                ("木目 A", "floor_wood_a"), ("木目 B", "floor_wood_b"),
                ("カーペット A", "floor_carpet_a"), ("カーペット B", "floor_carpet_b")]),
        ("壁", [("壁", "wall")] +
               [(f"壁オートタイル {i}", f"wall_auto/wall_{i}") for i in range(8)] +
               [(f"スーパー壁装飾 {i + 1}/4", f"wall_deco/supermarket_{i}") for i in range(4)] +
               [(f"ゲームセンター壁装飾 {i + 1}/4", f"wall_deco/gamecenter_{i}") for i in range(4)] +
               [(f"{label}（現代版）", f"wall_decal/{key}_modern")
                for key, label in (("poster", "ポスター"), ("door", "ドア"),
                                   ("shutter", "シャッター"), ("sign", "看板"),
                                   ("window", "窓"))] +
               [(f"{label}（旧版）", f"wall_decal/{key}_old")
                for key, label in (("poster", "ポスター"), ("door", "ドア"),
                                   ("shutter", "シャッター"), ("sign", "看板"),
                                   ("window", "窓"))]),
        ("床ギミック", [(label, f"gimmick_{key}") for key, label in (
            ("slippery", "滑る床"), ("adhesive", "吸着床"), ("mine", "地雷"),
            ("spin", "回転床"), ("heal", "回復床"), ("dp", "DP床"),
            ("pitfall", "落とし穴"), ("launch", "跳ね上げ床"), ("warp", "ワープ床"))]),
        ("家具・設備", [(label, key) for key, label in (
            ("shelf", "商品棚"), ("bookshelf", "本棚"), ("counter", "カウンター"),
            ("table", "テーブル"), ("arcade", "アーケード筐体"), ("bench", "ベンチ"),
            ("escalator", "エスカレーター"), ("stairs", "階段"), ("stage", "ステージ"))]),
    ]
    props = switch_string_map(sprites, "public TextureRegion propTexture(")
    prop_labels = {"LANTERN": "提灯", "PLANT": "植木鉢", "VENDING": "自動販売機",
                   "TRASH": "ゴミ箱", "CART": "ショッピングカート", "SIGN": "看板",
                   "BENCH": "ベンチ", "LAMP": "街灯ランプ", "COINS": "コインの山"}
    groups.append(("小物", [(prop_labels.get(k, k), str(v))
                            for k, v in props.items() if k != "__default__"]))
    html_parts = []
    for title, entries in groups:
        cards = "".join(
            f'<article class="card"><div class="thumb">'
            f'{sprite_html(name, asset_base, 150, 128, label)}</div>'
            f'<h3>{esc(label)}</h3><div class="en">{esc(name)}</div></article>'
            for label, name in entries)
        html_parts.append(f"<h2>{esc(title)}（{len(entries)}）</h2>"
                          f'<div class="grid">{cards}</div>')
    facilities = parse_facilities()
    rows = "".join(
        f"<tr><td>{esc(f['name'])}</td><td>{esc(f['description'])}</td>"
        f"<td>{esc(f['tile'] or 'なし')}</td></tr>" for f in facilities)
    html_parts.append(f"<h2>施設（Facility.java）</h2><table>"
                      f"<tr><th>施設</th><th>説明</th><th>家具タイル</th></tr>{rows}</table>")
    return "".join(html_parts)


def build_html(asset_base: str, commit: str, generated_at: str) -> tuple[str, dict]:
    skills = parse_skills()
    enemies = parse_enemies(skills)
    items = parse_items()
    ses, bgms, unused_music = parse_audio()
    sections, lineup = parse_ledger()
    enemy_names = {e.name for e in enemies}
    missing_lineup = [n for n in lineup if n not in enemy_names]
    outside_lineup = [e.name for e in enemies if e.name not in lineup]
    dedicated = [e for e in enemies if e.sprite_kind == "専用歩行"]
    splash_done = [e for e in enemies if e.splash]
    icon_fallback = [i for i in items if i.icon_fallback]

    hero_card = f"""<article class="card" data-tier="主人公" data-search="主人公 hero">
 <div class="thumb">{sprite_html('hero_d0_idle', asset_base, label='主人公')}
 <img class="splash" alt="主人公スプラッシュアート" loading="lazy"
 src="{esc(asset_url(asset_base, 'splash/hero.png'))}"></div>
 <h3>主人公</h3><div class="en">HERO</div>
 <div class="tags">{tag('専用歩行', 'ok')}{tag('スプラッシュ組み込み済み', 'ok')}</div>
 <dl><dt>歩行</dt><dd>8方向×8フレーム＋idle</dd>
 <dt>アクション</dt><dd>飲む・食べる・罠（正面）</dd></dl></article>"""
    npc_cards = ""
    for name, key in (("カスタム屋", "npc_custom_shop"), ("転売ヤー", "npc_reseller")):
        npc_cards += f"""<article class="card" data-tier="NPC"
 data-search="{esc(name)} {key}">
 <div class="thumb">{sprite_html(key, asset_base, label=name)}
 <img class="splash" alt="{esc(name)}スプラッシュアート" loading="lazy"
 src="{esc(asset_url(asset_base, 'splash/' + key + '.png'))}"></div>
 <h3>{esc(name)}</h3><div class="en">{key}</div>
 <div class="tags">{tag('NPC')}{tag('スプラッシュ組み込み済み', 'ok')}</div></article>"""

    enemy_cards = "".join(enemy_card(e, skills, asset_base, e.name in lineup)
                          for e in enemies)
    item_cards = ""
    for item in items:
        facts = []
        if item.heal:
            facts.append(f"HP+{item.heal:g}")
        if item.dopamine:
            facts.append(f"DP+{item.dopamine:g}")
        if item.attack:
            facts.append(f"攻撃+{item.attack:g}")
        if item.defense:
            facts.append(f"防御+{item.defense:g}")
        item_cards += f"""<article class="card">
 <div class="thumb">{sprite_html(item.icon, asset_base, 96, 96, item.name)}</div>
 <h3>{esc(item.name)}</h3><div class="en">{esc(item.key)}</div>
 <div class="tags">{tag(item.type)}
 {tag('アイコン流用（ドリンク絵）', 'warn') if item.icon_fallback else tag('専用アイコン', 'ok')}</div>
 <dl><dt>効果</dt><dd>{esc(' / '.join(facts) or '特殊効果')}</dd>
 <dt>出現</dt><dd>{item.min_floor}F〜</dd><dt>内部R</dt><dd>{item.rarity:g}</dd></dl></article>"""

    se_rows = "".join(
        f"<tr><td>{esc(s['key'])}</td><td>{esc(s['file'])}</td>"
        f"<td>{s['volume']:.2f}</td><td>"
        + (f'<audio controls preload="none" src="{esc(asset_url(asset_base, s["file"]))}"></audio>'
           if s["exists"] else '<span class="tag warn">ファイルなし</span>')
        + "</td></tr>" for s in ses)
    bgm_rows = "".join(
        f"<tr><td>{esc(b['label'])}</td><td>{esc(b['file'])}</td><td>"
        + (f'<audio controls preload="none" src="{esc(asset_url(asset_base, b["file"]))}"></audio>'
           if b["exists"] else '<span class="tag warn">ファイルなし</span>')
        + "</td></tr>" for b in bgms)

    ledger_html = ""
    for section in sections:
        entries = "".join(
            f"<h3>{esc(text)}</h3>" if kind == "heading" else f"<li>{esc(text)}</li>"
            for kind, text in section["items"])
        count = sum(1 for kind, _ in section["items"] if kind == "item")
        ledger_html += (f"<h2>{esc(section['title'])}（{count}件）</h2>"
                        f'<ul class="ledger">{entries}</ul>')

    gaps = [
        ("確定ラインアップにあるが Enemy.java に未実装",
         "、".join(missing_lineup) or "なし"),
        ("Enemy.java にあるが確定ラインアップ外",
         "、".join(outside_lineup) or "なし"),
        ("専用歩行スプライトがない敵（旧絵・仮絵流用）",
         "、".join(e.name for e in enemies if e.sprite_kind != "専用歩行") or "なし"),
        ("スプラッシュアートがゲーム未組み込みの敵",
         f"{len(enemies) - len(splash_done)}種（完成品は採用台帳タブ参照）"),
        ("専用アイコンがなくドリンク絵を流用するアイテム",
         "、".join(i.name for i in icon_fallback) or "なし"),
        ("MusicManager が読み込んでいない音楽ファイル",
         "、".join(unused_music) or "なし"),
        ("ファイルが見つからない SE / BGM",
         "、".join([s["file"] for s in ses if not s["exists"]] +
                   [b["file"] for b in bgms if not b["exists"]]) or "なし"),
    ]
    gap_rows = "".join(f"<tr><td>{esc(a)}</td><td>{esc(b)}</td></tr>" for a, b in gaps)

    summary = {
        "commit": commit, "generated_at": generated_at,
        "enemies_in_code": len(enemies), "lineup": len(lineup),
        "lineup_not_in_code": missing_lineup,
        "dedicated_walk_sprites": len(dedicated),
        "splash_integrated": len(splash_done),
        "items": len(items), "item_icon_fallback": [i.key for i in icon_fallback],
        "se": len(ses), "bgm": len(bgms), "unused_music": unused_music,
    }
    page = f"""<!DOCTYPE html>
<html lang="ja"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="robots" content="noindex, nofollow">
<title>ドパミン・モール アセット台帳</title><style>{CSS}</style></head>
<body>
<header><h1>ドパミン・モール<span class="sub">アセット台帳（自動生成）</span></h1>
<p class="meta">正本はソースコードと採用台帳。このページは push 時に自動生成される表示用ビューで、
未採用候補は載せていません。生成 {esc(generated_at)} / commit {esc(commit[:12])} /
<a href="../" style="color:var(--accent2)">Web版ゲーム</a></p>
<nav>
<button data-tab="overview" class="active">概要</button>
<button data-tab="characters">キャラクター</button>
<button data-tab="items">アイテム</button>
<button data-tab="dungeon">ダンジョン</button>
<button data-tab="audio">SE・BGM</button>
<button data-tab="ledger">採用台帳</button>
<button data-tab="gaps">不足・要確認</button>
</nav></header>
<main>
<section class="tab active" id="overview">
<div class="stats">
<div class="stat"><b>{len(enemies)}</b>コード上の敵（Enemy.java）</div>
<div class="stat"><b>{len(lineup)}</b>確定ラインアップ</div>
<div class="stat"><b>{len(missing_lineup)}</b>ラインアップ未実装</div>
<div class="stat"><b>{len(dedicated)}</b>専用歩行スプライトあり</div>
<div class="stat"><b>{len(splash_done)}</b>スプラッシュ組み込み済み</div>
<div class="stat"><b>{len(items)}</b>アイテム（Item.java）</div>
<div class="stat"><b>{len(ses)}</b>採用SE</div>
<div class="stat"><b>{len(bgms)}</b>実装中BGM</div>
</div>
<p class="note">敵・スキル・アイテム・施設の定義は Java の enum、スプライト割り当ては
Sprites.java とアトラス、SE・BGM 割り当ては SoundEffects.java / MusicManager.java、
採用済みだが未組み込みの完成品は docs/ADOPTED_ASSETS.md が正本です。
このページを直接編集しても次回生成で上書きされます。直すときは正本を直してください。</p>
<h2>不足・要確認（概要）</h2><table>{gap_rows}</table>
</section>
<section class="tab" id="characters">
<div class="toolbar"><input id="enemy-search" type="search" placeholder="名前で検索">
<select id="enemy-tier"><option value="">全階層</option><option>主人公</option>
<option>下層</option><option>中層</option><option>上層</option><option>天界</option>
<option>NPC</option></select>
<select id="enemy-status"><option value="">全状態</option>
<option value="splash-missing">スプラッシュ未組み込み</option>
<option value="sprite-old">旧絵</option><option value="sprite-temp">仮絵・流用</option>
<option value="sprite-dedicated">専用歩行</option>
<option value="lineup-out">確定ラインアップ外</option>
<option value="boss">ボス</option></select></div>
<div class="grid">{hero_card}{enemy_cards}{npc_cards}</div>
</section>
<section class="tab" id="items"><div class="grid">{item_cards}</div></section>
<section class="tab" id="dungeon">{dungeon_cards(asset_base)}</section>
<section class="tab" id="audio">
<h2>BGM（MusicManager.java が読み込む曲）</h2>
<table><tr><th>用途</th><th>ファイル</th><th>再生</th></tr>{bgm_rows}</table>
<h2>SE（SoundEffects.java の採用一覧）</h2>
<table><tr><th>用途</th><th>ファイル</th><th>音量係数</th><th>再生</th></tr>{se_rows}</table>
</section>
<section class="tab" id="ledger">
<p class="note">docs/ADOPTED_ASSETS.md の表示です。採用済みの完成品・原案の正本はあちらで、
未採用候補はここにも載せません。</p>{ledger_html}</section>
<section class="tab" id="gaps"><h2>不足・要確認</h2>
<p class="note">正本同士を突き合わせて自動で出した差分です。意図して残しているものも含みます。</p>
<table>{gap_rows}</table></section>
</main><script>{JS}</script></body></html>
"""
    return page, summary


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, required=True,
                        help="directory to write index.html / data.json into")
    parser.add_argument("--asset-base", default="../assets/",
                        help="URL prefix for game assets, relative to the page")
    parser.add_argument("--assets-txt", type=Path, default=None,
                        help="GWT dist assets.txt; resolves hashed served names")
    parser.add_argument("--commit", default="local")
    parser.add_argument("--generated-at", default=None)
    parser.add_argument("--check", action="store_true",
                        help="fail if a master parses empty or audio is missing")
    args = parser.parse_args(argv)
    generated_at = args.generated_at or datetime.now(
        ZoneInfo("Asia/Tokyo")).strftime("%Y-%m-%d %H:%M JST")
    if args.assets_txt:
        ASSET_URL_MAP.update(load_asset_url_map(args.assets_txt))
    page, summary = build_html(args.asset_base, args.commit, generated_at)
    args.output.mkdir(parents=True, exist_ok=True)
    (args.output / "index.html").write_text(page, encoding="utf-8")
    (args.output / "data.json").write_text(
        json.dumps(summary, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(summary, ensure_ascii=False))
    if args.check:
        problems = []
        if summary["enemies_in_code"] < 40:
            problems.append("enemy parse looks incomplete")
        if summary["se"] != 19 or summary["bgm"] != 3:
            problems.append("audio parse looks incomplete")
        ses, bgms, _ = parse_audio()
        missing = [x["file"] for x in ses + bgms if not x["exists"]]
        if missing:
            problems.append(f"missing audio files: {missing}")
        if args.assets_txt:
            unresolved = sorted(REFERENCED_ASSETS - ASSET_URL_MAP.keys())
            if unresolved:
                problems.append(f"assets not served by Pages dist: {unresolved}")
        if problems:
            print("CHECK FAILED: " + "; ".join(problems), file=sys.stderr)
            return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
