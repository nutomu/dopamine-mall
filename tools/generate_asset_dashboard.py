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
    english: str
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
    chibi_key: str | None = None
    legacy_base: str = ""
    has_directions: bool = False
    splash: str | None = None


@dataclass
class Item:
    key: str
    name: str
    type: str
    category: str
    heal: float
    dopamine: float
    attack: float
    defense: float
    min_floor: int
    rarity: float
    icon: str
    icon_fallback: bool
    status_kind: str | None = None
    status_duration: int = 0
    status_self: bool = False
    percent_damage: bool = False
    fixed_damage: bool = False
    special_weapon: bool = False
    throw_power: float = 1.0
    throw_range: int = 10
    piercing: bool = False
    rolling: bool = False
    max_carry: int = 0
    max_stack: int = 1
    deprecated: bool = False


CATEGORY_LABELS = {
    "CUSTOMER": "客系", "STAFF": "スタッフ系",
    "ANIMAL_MASCOT": "動物・着ぐるみ系", "CELESTIAL": "天体・神話系",
}
ITEM_TYPE_LABELS = {
    "CONSUMABLE": "消耗品", "WEAPON": "武器", "ARMOR": "防具", "ARROW": "投擲",
}
ITEM_CATEGORY_LABELS = {
    "WEAPON": "武器",
    "RANGED": "遠距離",
    "CONSUMABLE": "消耗品",
    "GADGET": "ガジェット",
    "ARMOR": "防具",
}
STATUS_KIND_LABELS = {
    "PARALYSIS": "麻痺",
    "CONFUSION": "混乱",
    "POISON": "毒",
    "SLEEP": "睡眠",
    "SLOW": "鈍足",
    "HASTE": "倍速",
}
DEPRECATED_ITEMS = {"POLISHING_AGENT"}
GENERIC_SPRITES = {"customer", "clerk", "guard"}


def parse_skills() -> dict[str, Skill]:
    source = read(CORE / "EnemySkill.java")
    skills = {}
    for key, raw in enum_entries(source, "public enum EnemySkill {",
                                 "\n    /** 日本語スキル名。 */"):
        args = split_args(raw)
        skills[key] = Skill(key, java_string(args[0]), java_string(args[1]),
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
    chibi = switch_string_map(sprites, "static String enemyChibiKeyStatic(")
    legacy = switch_string_map(sprites, "private static String enemySpriteNameStatic(Enemy.Kind kind) {")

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
            enemy.chibi_key = chibi_key
            enemy.has_directions = True
            enemy.sprite_name = f"{chibi_key}_d0_idle"
            if not atlas_has(enemy.sprite_name):
                enemy.sprite_name = f"{chibi_key}_d0_f0"
            enemy.sprite_kind = "専用歩行"
        else:
            base = str(legacy.get(key, ""))
            enemy.legacy_base = base
            enemy.has_directions = False
            enemy.sprite_name = base
            enemy.sprite_kind = "仮絵・流用" if base in GENERIC_SPRITES else "旧絵"
        enemy.splash = splash_for(enemy)
        enemies.append(enemy)
    _ = constants, skills
    return enemies


def splash_candidates(enemy: Enemy) -> list[str]:
    if enemy.key == "ELITE_EMPLOYEE":
        return ["boss_elite_employee.png", "boss_employee.png",
                "enemy_elite_employee.png", "elite_employee.png"]
    if enemy.key == "MAD_ELITE_EMPLOYEE":
        return ["boss_mad_elite_employee.png", "boss_mad_employee.png",
                "enemy_mad_elite_employee.png", "mad_elite_employee.png"]
    lower = enemy.key.lower()
    prefer_boss = enemy.spawn_weight <= 0 and enemy.key not in (
        "GUARD_YOUNG", "GUARD_OLD") or enemy.key == "ANGEL"
    names = ([f"boss_{lower}.png"] if prefer_boss else []) + \
        [f"enemy_{lower}.png", f"{lower}.png"]
    return names


def splash_for(enemy: Enemy) -> str | None:
    for name in splash_candidates(enemy):
        if (ASSETS / "splash" / name).exists():
            return f"splash/{name}"
    return None


def budget_shares(hp_r: float, atk_r: float, def_r: float,
                  skill_cost: float = 0.0) -> tuple[float, float, float, float]:
    """Return total-budget shares (hp, atk, def, skill) summing to 1.0.

    Mirrors Enemy.Kind.effectiveRatios() (8% defense cap) and
    Enemy.Kind.allocatableBudgetAt() (mob skillCostRatio deduction; 0 for bosses).
    """
    if def_r > 0.08:
        excess = def_r - 0.08
        def_r = 0.08
        rest = hp_r + atk_r
        hp_r += excess * (hp_r / rest if rest else 1.0)
        atk_r += excess * (atk_r / rest if rest else 0.0)
    skill_r = max(0.0, min(1.0, skill_cost))
    remain = max(0.0, 1.0 - skill_r)
    return (hp_r * remain, atk_r * remain, def_r * remain, skill_r)


def _format_budget_percents(values: list[float]) -> list[str]:
    """Format shares (summing to 1.0) as percentages summing to exact 100%."""
    scaled = [v * 1000.0 for v in values]
    floors = [math.floor(x) for x in scaled]
    remainder = 1000 - sum(floors)
    order = sorted(range(len(values)),
                   key=lambda i: (scaled[i] - floors[i], values[i]),
                   reverse=True)
    for i in order[:max(0, remainder)]:
        floors[i] += 1
    out = []
    for tenths in floors:
        if tenths % 10 == 0:
            out.append(f"{tenths // 10}%")
        else:
            out.append(f"{tenths / 10:.1f}%")
    return out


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


def _java_round(value: float) -> int:
    return math.floor(value + 0.5)


def item_category_of(raw_type: str, status_kind: str | None,
                     percent_damage: bool, fixed_damage: bool) -> str:
    """Mirror Item.Kind#category() priority order."""
    if raw_type == "WEAPON":
        return "WEAPON"
    if raw_type == "ARMOR":
        return "ARMOR"
    if status_kind is not None or percent_damage or fixed_damage:
        return "GADGET"
    if raw_type == "ARROW":
        return "RANGED"
    return "CONSUMABLE"


def format_item_effect(item: Item) -> str:
    """Build a human-readable effect summary with no generic fallback."""
    if item.deprecated:
        return "廃止・互換維持（ドロップ・自販機販売廃止）"

    facts: list[str] = []
    if item.heal > 0:
        facts.append(f"HP+{item.heal:g}")
    if item.dopamine > 0:
        facts.append(f"DP+{item.dopamine:g}")
    if item.attack > 0:
        facts.append(f"攻撃+{item.attack:g}")
    if item.defense > 0:
        facts.append(f"防御+{item.defense:g}")

    if item.special_weapon:
        chance = 10.0 + item.rarity * 0.3
        fixed = _java_round(5.0 + item.rarity * 0.25)
        facts.append(f"確率{chance:g}%で追加固定{fixed}ダメ")

    if item.status_kind:
        label = STATUS_KIND_LABELS.get(item.status_kind, item.status_kind)
        target = "自分" if item.status_self else "投擲"
        facts.append(f"{target}・{label}{item.status_duration}T")
    elif item.percent_damage:
        pct = 10.0 + item.rarity * 0.4
        facts.append(f"投擲・最大HP{pct:g}%ダメ（防御無視）")
    elif item.fixed_damage:
        dmg = _java_round(10.0 + item.rarity * 0.4)
        facts.append(f"投擲・固定{dmg}ダメ（防御無視）")
    elif item.type == "ARROW":
        parts = [f"投擲・攻撃×{item.throw_power:g}", f"射程{item.throw_range}"]
        if item.piercing:
            parts.append("貫通")
        if item.rolling:
            parts.append("転がり")
        if item.max_carry > 0:
            parts.append(f"最大所持{item.max_carry}")
        elif item.max_stack > 1:
            parts.append(f"最大束{item.max_stack}")
        facts.append("・".join(parts))

    return " / ".join(facts)


def parse_items() -> list[Item]:
    source = read(CORE / "Item.java")
    constants = numeric_constants(source)
    icons = switch_string_map(read(CORE / "Sprites.java"),
                              "public TextureRegion itemTexture(")
    items = []
    for key, raw in enum_entries(source, "public enum Kind {",
                                 "\n        /** 日本語名（仕様上の名称）。 */"):
        args = split_args(raw)
        raw_type = args[3].replace("Type.", "").strip()
        status_kind: str | None = None
        status_duration = 0
        status_self = False
        percent_damage = False
        fixed_damage = False
        special_weapon = False
        throw_power = 1.0
        throw_range = 10
        piercing = False
        rolling = False
        max_carry = 0
        max_stack = 1

        if len(args) == 16:
            if args[13].strip() in ("true", "false"):
                percent_damage = args[13].strip() == "true"
                fixed_damage = args[14].strip() == "true"
                special_weapon = args[15].strip() == "true"
            else:
                status_kind = args[13].replace("StatusEffect.Kind.", "").strip()
                status_duration = int(java_number(args[14], constants))
                status_self = args[15].strip() == "true"
        elif len(args) == 19:
            throw_power = java_number(args[13], constants)
            throw_range = int(java_number(args[14], constants))
            piercing = args[15].strip() == "true"
            rolling = args[16].strip() == "true"
            max_carry = int(java_number(args[17], constants))
            max_stack = int(java_number(args[18], constants))

        cat_key = item_category_of(raw_type, status_kind, percent_damage, fixed_damage)
        icon = icons.get(key)
        items.append(Item(
            key=key, name=java_string(args[0]),
            type=raw_type,
            category=ITEM_CATEGORY_LABELS.get(cat_key, cat_key),
            heal=java_number(args[4], constants),
            dopamine=java_number(args[5], constants),
            attack=java_number(args[6], constants),
            defense=java_number(args[7], constants),
            min_floor=int(java_number(args[8], constants)),
            rarity=java_number(args[9], constants),
            icon=str(icon or icons.get("__default__", "drink")),
            icon_fallback=icon is None,
            status_kind=status_kind,
            status_duration=status_duration,
            status_self=status_self,
            percent_damage=percent_damage,
            fixed_damage=fixed_damage,
            special_weapon=special_weapon,
            throw_power=throw_power,
            throw_range=throw_range,
            piercing=piercing,
            rolling=rolling,
            max_carry=max_carry,
            max_stack=max_stack,
            deprecated=key in DEPRECATED_ITEMS,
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
    orig_w: int = 0
    orig_h: int = 0
    off_x: int = 0
    off_y: int = 0
    rotate_deg: int = 0

    def __post_init__(self) -> None:
        if self.orig_w == 0:
            self.orig_w = self.w
        if self.orig_h == 0:
            self.orig_h = self.h

    @property
    def has_transform(self) -> bool:
        return (self.rotate_deg != 0
                or self.orig_w != self.w or self.orig_h != self.h
                or self.off_x != 0 or self.off_y != 0)


_ATLAS: dict[str, Region] | None = None


def _parse_rotate_deg(raw: str) -> int:
    val = raw.strip().lower()
    if val in ("", "false", "0"):
        return 0
    if val == "true":
        return 90
    try:
        return int(val) % 360
    except ValueError:
        return 90


def parse_atlas_file(path: Path) -> dict[str, Region]:
    regions: dict[str, Region] = {}
    if not path.exists():
        return regions
    page, page_w, page_h, current = "", 0, 0, None
    props: dict[str, str] = {}

    def flush():
        if current and "xy" in props and "size" in props:
            x, y = (int(v) for v in props["xy"].split(","))
            w, h = (int(v) for v in props["size"].split(","))
            if "orig" in props:
                orig_w, orig_h = (int(v) for v in props["orig"].split(","))
            else:
                orig_w, orig_h = w, h
            if "offset" in props:
                off_x, off_y = (int(v) for v in props["offset"].split(","))
            else:
                off_x, off_y = 0, 0
            rot = _parse_rotate_deg(props.get("rotate", "false"))
            regions.setdefault(
                current,
                Region(page, page_w, page_h, x, y, w, h,
                       orig_w, orig_h, off_x, off_y, rot),
            )

    for line in read(path).splitlines():
        if not line.strip():
            flush()
            current, props = None, {}
        elif not line.startswith(" "):
            if line.endswith(".png"):
                flush()
                page, page_w, page_h, current, props = line.strip(), 0, 0, None, {}
            elif current is None and ":" in line:
                # Page properties (size/format/filter/repeat) are written
                # without indentation before the first region.
                key, _, value = line.partition(":")
                if key.strip() == "size":
                    page_w, page_h = (int(v) for v in value.split(","))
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
    return regions


def atlas_regions() -> dict[str, Region]:
    global _ATLAS
    if _ATLAS is not None:
        return _ATLAS
    regions: dict[str, Region] = {}
    # Same lookup order as Sprites.cachedRegion: characters, world, tiles.
    for atlas_name in ("characters", "world", "tiles"):
        path = ASSETS / "sprites2d" / f"{atlas_name}.atlas"
        for name, region in parse_atlas_file(path).items():
            regions.setdefault(name, region)
    _ATLAS = regions
    return regions


def find_character_atlas_anomalies(
        atlas_path: Path | None = None) -> list[str]:
    """Return character-atlas regions that use rotation or trim/offset."""
    path = atlas_path or (ASSETS / "sprites2d" / "characters.atlas")
    anomalies: list[str] = []
    for name, r in parse_atlas_file(path).items():
        if r.has_transform:
            reasons = []
            if r.rotate_deg != 0:
                reasons.append(f"rotate={r.rotate_deg}")
            if r.orig_w != r.w or r.orig_h != r.h:
                reasons.append(f"orig={r.orig_w}x{r.orig_h}!=size={r.w}x{r.h}")
            if r.off_x != 0 or r.off_y != 0:
                reasons.append(f"offset={r.off_x},{r.off_y}")
            anomalies.append(f"{name}({', '.join(reasons)})")
    return anomalies


HERO_ACTIONS: tuple[tuple[str, str], ...] = (
    ("drink", "飲む"),
    ("eat", "食べる"),
    ("trap", "罠"),
)
WALK_FRAME_SEC = 0.12


def _collect_numbered_frames(prefix: str, regions: dict[str, Region]) -> list[str]:
    names: list[str] = []
    i = 0
    while f"{prefix}{i}" in regions:
        names.append(f"{prefix}{i}")
        i += 1
    return names


def load_sprite_norm() -> dict[str, dict]:
    """norm.json（内容 bbox・方向倍率）を読む。無ければ空。"""
    path = ASSETS / "sprites2d" / "norm.json"
    if not path.exists():
        return {}
    try:
        data = json.loads(read(path))
    except (ValueError, OSError):
        return {}
    return data if isinstance(data, dict) else {}


def collect_character_animations(
        enemies: list[Enemy], asset_base: str) -> dict[str, object]:
    """Collect per-character walk/direction/idle/action atlas frames for dialog."""
    regions = atlas_regions()
    pages: list[str] = []
    page_sizes: list[list[int]] = []
    page_index: dict[str, int] = {}

    norm = load_sprite_norm()

    def encode(name: str) -> list | None:
        r = regions.get(name)
        if not r:
            return None
        idx = page_index.get(r.page)
        if idx is None:
            idx = len(pages)
            page_index[r.page] = idx
            pages.append(asset_url(asset_base, "sprites2d/" + r.page))
            page_sizes.append([r.page_w, r.page_h])
        # ゲーム内描画（Sprites.drawCharacter）と同じ補正を台帳でも
        # 行えるよう、norm.json の実測値をフレームへ添える。
        n = norm.get(name)
        norm_vals = ([n["x"], n["y"], n["w"], n["h"], n["scale"]]
                     if n else None)
        return [idx, r.x, r.y, r.w, r.h,
                r.orig_w, r.orig_h, r.off_x, r.off_y, r.rotate_deg,
                norm_vals]

    def build_chibi_entry(
            name: str, sub: str, kind: str, chibi_key: str,
            actions_spec: tuple[tuple[str, str], ...] = ()) -> dict[str, object] | None:
        dirs: dict[str, list[list[int]]] = {}
        idles: dict[str, list[int]] = {}
        all_regions: list[Region] = []
        for d in range(8):
            fnames = _collect_numbered_frames(f"{chibi_key}_d{d}_f", regions)
            encoded = [f for n in fnames if (f := encode(n)) is not None]
            if encoded:
                dirs[str(d)] = encoded
                all_regions.extend(regions[n] for n in fnames if n in regions)
            idle_name = f"{chibi_key}_d{d}_idle"
            if idle_name in regions:
                ef = encode(idle_name)
                if ef is not None:
                    idles[str(d)] = ef
                    all_regions.append(regions[idle_name])
        actions = []
        for act_key, act_label in actions_spec:
            fnames = _collect_numbered_frames(
                f"{chibi_key}_action_{act_key}_f", regions)
            encoded = [f for n in fnames if (f := encode(n)) is not None]
            if encoded:
                actions.append({"key": act_key, "label": act_label, "frames": encoded})
                all_regions.extend(regions[n] for n in fnames if n in regions)
        if not dirs:
            return None
        max_w = max((r.orig_w for r in all_regions), default=1)
        max_h = max((r.orig_h for r in all_regions), default=1)
        has_walk = any(len(v) > 1 for v in dirs.values())
        return {
            "name": name,
            "sub": sub,
            "kind": kind,
            "hasWalk": has_walk,
            "hasIdle": bool(idles),
            "frameSec": WALK_FRAME_SEC,
            "maxW": max_w,
            "maxH": max_h,
            "dirs": dirs,
            "idles": idles,
            "actions": actions,
        }

    chars: dict[str, dict[str, object]] = {}
    hero_entry = build_chibi_entry(
        "主人公", "HERO", "専用歩行", "hero", HERO_ACTIONS)
    if hero_entry:
        chars["hero"] = hero_entry

    for enemy in enemies:
        if enemy.chibi_key:
            entry = build_chibi_entry(
                enemy.name, f"{enemy.english} / {enemy.key}",
                enemy.sprite_kind, enemy.chibi_key)
            if entry:
                chars[enemy.key] = entry
        elif enemy.has_directions and enemy.legacy_base:
            dirs: dict[str, list[list[int]]] = {}
            all_regions: list[Region] = []
            for d in range(8):
                rname = f"{enemy.legacy_base}_{d}"
                if rname in regions:
                    ef = encode(rname)
                    if ef is not None:
                        dirs[str(d)] = [ef]
                        all_regions.append(regions[rname])
            if len(dirs) >= 2:
                chars[enemy.key] = {
                    "name": enemy.name,
                    "sub": f"{enemy.english} / {enemy.key}",
                    "kind": f"{enemy.sprite_kind}・{len(dirs)}方向",
                    "hasWalk": False,
                    "hasIdle": False,
                    "frameSec": WALK_FRAME_SEC,
                    "maxW": max(r.orig_w for r in all_regions),
                    "maxH": max(r.orig_h for r in all_regions),
                    "dirs": dirs,
                    "idles": {},
                    "actions": [],
                }

    return {"pages": pages, "pageSizes": page_sizes, "chars": chars}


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
    "アルバイト田中": "バイト田中",
    "鳥": "逃げ出した鳥",
    "蛇": "逃げ出した蛇",
    "クマ": "クマの着ぐるみ",
    "ウサギ": "ウサギの着ぐるみ",
    "狂った田中": "狂ったバイト田中",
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
.bar i{display:block}.bar .hp{background:#ff5fa2}.bar .atk{background:#ffb84d}.bar .def{background:#39d5c0}.bar .skill{background:#a78bfa}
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
.sprite-btn,.splash-btn{background:none;border:1px solid transparent;border-radius:8px;padding:2px;
cursor:pointer;display:inline-flex;flex-direction:column;align-items:center;justify-content:flex-end;
position:relative;color:inherit;transition:border-color .15s,background .15s}
.sprite-btn:hover,.sprite-btn:focus-visible,.splash-btn:hover,.splash-btn:focus-visible{
border-color:var(--accent2);background:rgba(57,213,192,.12);outline:none}
.sprite-hint{font-size:10px;color:var(--accent2);background:rgba(20,16,29,.82);
border:1px solid rgba(57,213,192,.45);border-radius:999px;padding:0 6px;margin-top:2px;line-height:1.5}
.splash-btn{max-width:48%;height:134px;justify-content:center}
.splash-btn img.splash{max-height:128px;max-width:100%;object-fit:contain}
.bar-group{margin-top:6px}.bar-group+.bar-group{margin-top:6px}
.bar-group .bar-label strong{color:var(--text);font-weight:600}
dialog.viewer{background:var(--panel);color:var(--text);border:1px solid var(--line);
border-radius:16px;padding:0;max-width:min(620px,calc(100vw - 20px));width:100%;
box-shadow:0 20px 60px rgba(0,0,0,.7)}
dialog.viewer::backdrop{background:rgba(8,6,14,.78);backdrop-filter:blur(3px)}
.dlg-inner{padding:16px 18px 18px}
.dlg-head{display:flex;align-items:flex-start;justify-content:space-between;gap:10px;margin-bottom:10px}
.dlg-head h3{margin:0;font-size:19px}.dlg-sub{color:var(--muted);font-size:12px;margin-top:2px}
.dlg-close{background:var(--panel2);color:var(--text);border:1px solid var(--line);
border-radius:8px;width:34px;height:34px;font-size:20px;line-height:1;cursor:pointer;flex:none}
.dlg-close:hover{border-color:var(--accent);color:var(--accent)}
.anim-stage{height:220px;display:flex;align-items:flex-end;justify-content:center;
background:radial-gradient(ellipse at 50% 90%,#3a2c5e 0,#1b142e 72%);
border:1px solid var(--line);border-radius:12px;padding:12px;overflow:hidden}
.anim-status{font-size:13px;color:var(--accent2);margin:10px 0 8px;text-align:center;min-height:20px}
.anim-controls{display:flex;flex-wrap:wrap;gap:14px;align-items:center;justify-content:center;margin:8px 0 12px}
.dir-pad{display:grid;grid-template-columns:repeat(3,minmax(62px,76px));gap:6px}
.dir-pad button,.act-btns button{background:var(--panel2);color:var(--text);border:1px solid var(--line);
border-radius:8px;padding:7px 6px;font-size:13px;cursor:pointer;min-height:38px}
.dir-pad button:hover:not(:disabled),.act-btns button:hover:not(:disabled){border-color:var(--accent2)}
.dir-pad button.active,.act-btns button.active{background:var(--accent);border-color:var(--accent);
color:#14101d;font-weight:700}
.dir-pad button:disabled{opacity:.42;cursor:not-allowed}
.act-btns{display:flex;flex-wrap:wrap;gap:6px;justify-content:center}
.frame-strip-wrap{border-top:1px solid var(--line);padding-top:10px;margin-top:8px}
.frame-strip-title{font-size:12px;color:var(--muted);margin-bottom:6px}
.frame-strip{display:flex;gap:6px;overflow-x:auto;padding-bottom:4px;-webkit-overflow-scrolling:touch}
.frame-item{flex:none;background:var(--panel2);border:2px solid var(--line);border-radius:8px;
padding:4px 6px;display:flex;flex-direction:column;align-items:center;justify-content:flex-end;
cursor:pointer;min-width:58px;color:var(--muted);font-size:11px}
.frame-item.active{border-color:var(--accent);background:rgba(255,95,162,.16);color:var(--text);font-weight:700}
.frame-item .frame-thumb{height:58px;display:flex;align-items:flex-end;justify-content:center}
dialog.splash-viewer{max-width:min(820px,calc(100vw - 20px))}
.splash-stage{display:flex;align-items:center;justify-content:center;
background:radial-gradient(ellipse at 50% 60%,#3a2c5e 0,#1b142e 75%);
border:1px solid var(--line);border-radius:12px;padding:12px;min-height:240px}
.splash-stage img{max-width:100%;max-height:72vh;object-fit:contain;border-radius:6px}
.skill-link{color:var(--accent2);text-decoration:none;border-bottom:1px dotted rgba(57,213,192,.65)}
.skill-link:hover,.skill-link:focus-visible{color:var(--accent);border-bottom-color:var(--accent);outline:none}
.char-link{display:inline-block;background:var(--panel2);color:var(--accent2);border:1px solid var(--line);
border-radius:999px;padding:1px 9px;font-size:12px;margin:2px 4px 2px 0;text-decoration:none}
.char-link:hover,.char-link:focus-visible{border-color:var(--accent);color:var(--accent);background:rgba(255,95,162,.12);outline:none}
.flash-target{outline:2px solid var(--accent);outline-offset:2px;box-shadow:0 0 0 4px rgba(255,95,162,.22)}
tr.flash-target td{background:rgba(255,95,162,.14)}
.table-wrap{overflow-x:auto}
@media(max-width:700px){.ledger{columns:1}main{padding:14px 10px 50px}
.dlg-inner{padding:12px}.anim-stage{height:185px}
.dir-pad{grid-template-columns:repeat(3,minmax(56px,1fr));width:100%;max-width:250px}}
"""

JS = """
const tabs=document.querySelectorAll('nav button'),sections=document.querySelectorAll('section.tab');
const q=document.getElementById('enemy-search'),tier=document.getElementById('enemy-tier'),
status=document.getElementById('enemy-status');
function filterEnemies(){const word=(q.value||'').toLowerCase(),t=tier.value,s=status.value;
document.querySelectorAll('#characters .card[data-search]').forEach(c=>{
c.style.display=(!word||c.dataset.search.includes(word))&&(!t||c.dataset.tier===t)
&&(!s||(c.dataset.status||'').split(' ').includes(s))?'':'none';});}
q.oninput=filterEnemies;tier.onchange=filterEnemies;status.onchange=filterEnemies;
let flashTimer=null,lastFlashEl=null;
function flashElement(el){
  if(lastFlashEl)lastFlashEl.classList.remove('flash-target');
  if(flashTimer!==null){clearTimeout(flashTimer);flashTimer=null;}
  el.classList.add('flash-target');lastFlashEl=el;
  flashTimer=setTimeout(()=>{el.classList.remove('flash-target');if(lastFlashEl===el)lastFlashEl=null;flashTimer=null;},1800);
}
function show(id,updateHash=true){
  tabs.forEach(b=>b.classList.toggle('active',b.dataset.tab===id));
  sections.forEach(s=>s.classList.toggle('active',s.id===id));
  if(updateHash&&location.hash!=='#'+id)location.hash=id;
}
function navigateToTarget(tabId,targetId,updateHash=true){
  show(tabId,false);
  const el=document.getElementById(targetId);
  if(el){
    if(tabId==='characters'&&el.style.display==='none'){
      q.value='';tier.value='';status.value='';filterEnemies();
    }
    if(updateHash&&location.hash!=='#'+targetId)location.hash=targetId;
    el.scrollIntoView({behavior:'smooth',block:'center'});
    flashElement(el);
  }else if(updateHash){
    location.hash=tabId;
  }
}
function applyHash(){
  const raw=location.hash?location.hash.slice(1):'';
  if(!raw)return;
  const el=document.getElementById(raw);
  if(!el)return;
  if(el.matches('section.tab')){show(raw,false);return;}
  const sec=el.closest('section.tab');
  if(sec)navigateToTarget(sec.id,raw,false);
}
tabs.forEach(b=>b.onclick=()=>show(b.dataset.tab));
window.addEventListener('hashchange',applyHash);
applyHash();

const animDataEl=document.getElementById('anim-data');
const ANIM_DATA=animDataEl?JSON.parse(animDataEl.textContent):{pages:[],pageSizes:[],chars:{}};
const DIR_SHORT=['S','SW','W','NW','N','NE','E','SE'];
const DIR_NAMES=['S（正面）','SW（南西）','W（西）','NW（北西）','N（背面）','NE（北東）','E（東）','SE（南東）'];
const DIR_GRID=[3,4,5,2,-1,6,1,0,7];
const IMG_CACHE={};

function loadAtlasImage(url,cb){
  let entry=IMG_CACHE[url];
  if(!entry){
    const img=new Image();
    entry={img,loaded:false,cbs:[]};
    IMG_CACHE[url]=entry;
    img.onload=()=>{entry.loaded=true;entry.cbs.forEach(fn=>fn(img));entry.cbs=[];};
    img.src=url;
  }
  if(entry.loaded){cb(entry.img);}else{entry.cbs.push(cb);}
}

function renderSpriteFrame(container,frame,maxW,maxH,boxW,boxH){
  container.innerHTML='';
  if(!frame)return;
  const pIdx=frame[0],x=frame[1],y=frame[2],w=frame[3],h=frame[4];
  const url=ANIM_DATA.pages[pIdx];
  const ps=ANIM_DATA.pageSizes[pIdx];
  const baseScale=Math.min(boxW/Math.max(1,maxW),boxH/Math.max(1,maxH));
  const norm=frame.length>10?frame[10]:null;
  const normScale=norm?norm[4]:1;
  const scale=baseScale*normScale;
  // ゲーム内（Sprites.drawCharacter）と同じ補正：内容の横中心と
  // 足元下端がそろうようずらす。
  let shiftX=0,shiftY=0;
  if(norm&&norm[3]>0){
    shiftX=-(norm[0]+norm[2]/2-w/2)*scale;
    shiftY=(h-(norm[1]+norm[3]))*scale;
  }
  const ow=frame[5],oh=frame[6],ox=frame[7],oy=frame[8],rot=frame[9];
  if(rot!==0||ox!==0||oy!==0||ow!==w||oh!==h){
    const cw=Math.max(1,Math.round(ow*scale)),ch=Math.max(1,Math.round(oh*scale));
    const canvas=document.createElement('canvas');
    canvas.width=cw;canvas.height=ch;
    canvas.style.width=cw+'px';canvas.style.height=ch+'px';
    canvas.style.transform=`translate(${shiftX}px,${shiftY}px)`;
    container.appendChild(canvas);
    loadAtlasImage(url,img=>{
      const ctx=canvas.getContext('2d');
      if(!ctx)return;
      ctx.clearRect(0,0,cw,ch);
      ctx.save();
      ctx.scale(scale,scale);
      const drawY=oh-oy-h;
      if(rot===90){
        ctx.translate(ox,drawY+h);
        ctx.rotate(-Math.PI/2);
        ctx.drawImage(img,x,y,h,w,0,0,h,w);
      }else if(rot===270){
        ctx.translate(ox+w,drawY);
        ctx.rotate(Math.PI/2);
        ctx.drawImage(img,x,y,h,w,0,0,h,w);
      }else if(rot===180){
        ctx.translate(ox+w,drawY+h);
        ctx.rotate(Math.PI);
        ctx.drawImage(img,x,y,w,h,0,0,w,h);
      }else{
        ctx.drawImage(img,x,y,w,h,ox,drawY,w,h);
      }
      ctx.restore();
    });
    return;
  }
  const sp=document.createElement('span');
  sp.className='sprite';
  const dw=Math.max(1,Math.round(w*scale)),dh=Math.max(1,Math.round(h*scale));
  sp.style.width=dw+'px';
  sp.style.height=dh+'px';
  sp.style.backgroundImage=`url('${url}')`;
  sp.style.backgroundSize=`${Math.round(ps[0]*scale)}px ${Math.round(ps[1]*scale)}px`;
  sp.style.backgroundPosition=`${-Math.round(x*scale)}px ${-Math.round(y*scale)}px`;
  sp.style.transform=`translate(${shiftX}px,${shiftY}px)`;
  container.appendChild(sp);
}

const animDlg=document.getElementById('anim-dialog');
const animTitle=document.getElementById('anim-title');
const animSub=document.getElementById('anim-sub');
const animStage=document.getElementById('anim-stage');
const animStatus=document.getElementById('anim-status');
const animDirPad=document.getElementById('anim-dir-pad');
const animActBtns=document.getElementById('anim-act-btns');
const animStrip=document.getElementById('anim-strip');
const animStripTitle=document.getElementById('anim-strip-title');

let curChar=null,curDir=0,curMode='walk',curAction=null,curFrame=0,playing=true,timer=null;

function stopTimer(){if(timer!==null){clearInterval(timer);timer=null;}}
function startTimer(){
  stopTimer();
  if(!curChar||!playing)return;
  const frames=currentFrames();
  if(frames.length<=1)return;
  const ms=Math.max(40,Math.round((curChar.frameSec||0.12)*1000));
  timer=setInterval(()=>{
    const list=currentFrames();
    if(list.length<=1){stopTimer();return;}
    curFrame=(curFrame+1)%list.length;
    updateStageAndHighlight();
  },ms);
}

function currentFrames(){
  if(!curChar)return [];
  if(curMode==='action'&&curAction)return curAction.frames||[];
  if(curMode==='idle'){
    const idleF=curChar.idles&&curChar.idles[String(curDir)];
    if(idleF)return [idleF];
    const df=curChar.dirs[String(curDir)]||[];
    return df.length?[df[0]]:[];
  }
  return curChar.dirs[String(curDir)]||[];
}

function statusText(){
  if(!curChar)return '';
  const frames=currentFrames();
  const n=frames.length;
  const sec=((curChar.frameSec||0.12)*n).toFixed(2);
  const dirCount=Object.keys(curChar.dirs).length;
  if(curMode==='action'&&curAction){
    const state=playing?`${n}フレーム・1サイクル${sec}秒`:'停止中';
    return `アクション：${curAction.label}（${state}）・正面・フレーム ${curFrame+1}/${n}`;
  }
  if(curMode==='idle'){
    const hasOwn=Boolean(curChar.idles&&curChar.idles[String(curDir)]);
    return `静止絵（idle）・${DIR_NAMES[curDir]}`;
  }
  if(!curChar.hasWalk){
    return `${dirCount}方向静止画（歩行アニメなし）・${DIR_NAMES[curDir]}`;
  }
  const state=playing?`1サイクル${sec}秒`:'停止中';
  return `${dirCount}方向×${n}フレーム歩行（${state}）・${DIR_NAMES[curDir]}・フレーム ${curFrame+1}/${n}`;
}

function updateStageAndHighlight(){
  if(!curChar)return;
  const frames=currentFrames();
  const idx=frames.length?curFrame%frames.length:0;
  renderSpriteFrame(animStage,frames[idx],curChar.maxW,curChar.maxH,180,190);
  animStatus.textContent=statusText();
  const items=animStrip.querySelectorAll('.frame-item');
  if(!curChar.hasWalk&&curMode==='walk'){
    items.forEach(el=>el.classList.toggle('active',Number(el.dataset.dir)===curDir));
  }else{
    items.forEach((el,i)=>el.classList.toggle('active',i===idx));
  }
}

function rebuildStrip(){
  animStrip.innerHTML='';
  if(!curChar)return;
  if(!curChar.hasWalk&&curMode==='walk'){
    animStripTitle.textContent='方向一覧（クリックで切り替え）';
    Object.keys(curChar.dirs).sort((a,b)=>Number(a)-Number(b)).forEach(dk=>{
      const d=Number(dk),f=curChar.dirs[dk][0];
      const btn=document.createElement('button');
      btn.type='button';btn.className='frame-item';btn.dataset.dir=String(d);
      const th=document.createElement('div');th.className='frame-thumb';
      renderSpriteFrame(th,f,curChar.maxW,curChar.maxH,46,54);
      const lb=document.createElement('span');lb.textContent=DIR_SHORT[d];
      btn.appendChild(th);btn.appendChild(lb);
      btn.onclick=()=>{curDir=d;updateControls();updateStageAndHighlight();};
      animStrip.appendChild(btn);
    });
    return;
  }
  const frames=currentFrames();
  animStripTitle.textContent=curMode==='idle'?'静止絵':`フレーム一覧（${frames.length}フレーム・クリックで停止確認）`;
  frames.forEach((f,i)=>{
    const btn=document.createElement('button');
    btn.type='button';btn.className='frame-item';
    const th=document.createElement('div');th.className='frame-thumb';
    renderSpriteFrame(th,f,curChar.maxW,curChar.maxH,46,54);
    const lb=document.createElement('span');lb.textContent=curMode==='idle'?'idle':`#${i+1}`;
    btn.appendChild(th);btn.appendChild(lb);
    btn.onclick=()=>{curFrame=i;playing=false;stopTimer();updateControls();updateStageAndHighlight();};
    animStrip.appendChild(btn);
  });
}

function updateControls(){
  if(!curChar)return;
  animDirPad.innerHTML='';
  DIR_GRID.forEach(d=>{
    const btn=document.createElement('button');
    btn.type='button';
    if(d===-1){
      const canPlay=curChar.hasWalk||(curMode==='action'&&currentFrames().length>1);
      btn.textContent=!canPlay?'静止画':(playing?'停止':'再生');
      btn.disabled=!canPlay;
      btn.classList.toggle('active',canPlay&&!playing);
      btn.onclick=()=>{
        if(curMode==='idle'){curMode='walk';playing=true;rebuildStrip();startTimer();}
        else{playing=!playing;if(playing)startTimer();else stopTimer();}
        updateControls();updateStageAndHighlight();
      };
    }else{
      const avail=Boolean(curChar.dirs[String(d)]);
      btn.textContent=DIR_SHORT[d];
      btn.disabled=!avail;
      btn.classList.toggle('active',curMode!=='action'&&curDir===d);
      btn.onclick=()=>{
        curDir=d;curMode='walk';curAction=null;curFrame=0;
        playing=curChar.hasWalk;
        rebuildStrip();updateControls();updateStageAndHighlight();
        if(playing)startTimer();else stopTimer();
      };
    }
    animDirPad.appendChild(btn);
  });

  animActBtns.innerHTML='';
  (curChar.actions||[]).forEach(act=>{
    const ab=document.createElement('button');
    ab.type='button';ab.textContent=act.label;
    ab.classList.toggle('active',curMode==='action'&&curAction&&curAction.key===act.key);
    ab.onclick=()=>{
      curMode='action';curAction=act;curFrame=0;playing=true;
      rebuildStrip();updateControls();updateStageAndHighlight();startTimer();
    };
    animActBtns.appendChild(ab);
  });
}

function openAnimDialog(id){
  const ch=ANIM_DATA.chars[id];
  if(!ch||!animDlg)return;
  curChar=ch;
  curDir=ch.dirs['0']?0:Number(Object.keys(ch.dirs)[0]||0);
  curMode='walk';curAction=null;curFrame=0;playing=Boolean(ch.hasWalk);
  animTitle.textContent=ch.name;
  animSub.textContent=`${ch.sub} / ${ch.kind}`;
  rebuildStrip();updateControls();updateStageAndHighlight();
  if(playing)startTimer();else stopTimer();
  animDlg.showModal();
}

if(animDlg){
  animDlg.addEventListener('close',stopTimer);
  animDlg.addEventListener('click',e=>{if(e.target===animDlg)animDlg.close();});
  animDlg.querySelector('.dlg-close').onclick=()=>animDlg.close();
}

const splashDlg=document.getElementById('splash-dialog');
const splashTitle=document.getElementById('splash-title');
const splashSub=document.getElementById('splash-sub');
const splashImgEl=document.getElementById('splash-full-img');
if(splashDlg){
  splashDlg.addEventListener('click',e=>{if(e.target===splashDlg)splashDlg.close();});
  splashDlg.querySelector('.dlg-close').onclick=()=>splashDlg.close();
}

document.addEventListener('click',e=>{
  const gotoLink=e.target.closest('a[data-goto-tab][data-goto-target]');
  if(gotoLink){e.preventDefault();navigateToTarget(gotoLink.dataset.gotoTab,gotoLink.dataset.gotoTarget,true);return;}
  const spBtn=e.target.closest('.sprite-btn[data-anim]');
  if(spBtn){openAnimDialog(spBtn.dataset.anim);return;}
  const slBtn=e.target.closest('.splash-btn[data-splash-src]');
  if(slBtn&&splashDlg){
    splashTitle.textContent=`${slBtn.dataset.splashName} スプラッシュアート`;
    splashSub.textContent=slBtn.dataset.splashFile||'';
    splashImgEl.src=slBtn.dataset.splashSrc;
    splashImgEl.alt=`${slBtn.dataset.splashName} スプラッシュアート`;
    splashDlg.showModal();
  }
});
"""


def tag(text: str, cls: str = "") -> str:
    return f'<span class="tag {cls}">{esc(text)}</span>'


def _budget_bar_html(label: str, hp_r: float, atk_r: float, def_r: float,
                     skill_cost: float = 0.0) -> str:
    hp_s, atk_s, def_s, sk_s = budget_shares(hp_r, atk_r, def_r, skill_cost)
    if sk_s > 0.0:
        hp_p, atk_p, def_p, sk_p = _format_budget_percents([hp_s, atk_s, def_s, sk_s])
        segments = (
            f'<i class="hp" style="width:{hp_s * 100:.2f}%"></i>'
            f'<i class="atk" style="width:{atk_s * 100:.2f}%"></i>'
            f'<i class="def" style="width:{def_s * 100:.2f}%"></i>'
            f'<i class="skill" style="width:{sk_s * 100:.2f}%"></i>'
        )
        text = f"HP{hp_p} / 攻撃{atk_p} / 防御{def_p} / スキル{sk_p}"
    else:
        hp_p, atk_p, def_p = _format_budget_percents([hp_s, atk_s, def_s])
        segments = (
            f'<i class="hp" style="width:{hp_s * 100:.2f}%"></i>'
            f'<i class="atk" style="width:{atk_s * 100:.2f}%"></i>'
            f'<i class="def" style="width:{def_s * 100:.2f}%"></i>'
        )
        text = f"HP{hp_p} / 攻撃{atk_p} / 防御{def_p}"
    return (
        f'<div class="bar-group">'
        f'<div class="bar">{segments}</div>'
        f'<div class="bar-label"><strong>{esc(label)}</strong> {text}</div></div>'
    )


def _sprite_trigger_html(sprite_markup: str, anim_id: str | None,
                         anim_chars: dict[str, dict[str, object]],
                         name: str) -> str:
    if anim_id and anim_id in anim_chars:
        has_walk = bool(anim_chars[anim_id].get("hasWalk"))
        hint = "▶ 歩行確認" if has_walk else "↻ 8方向"
        return (
            f'<button type="button" class="sprite-btn" data-anim="{esc(anim_id)}" '
            f'aria-label="{esc(name)}の歩行スプライトを確認" '
            f'title="クリックしてアニメーション・方向を確認">'
            f'{sprite_markup}<span class="sprite-hint">{hint}</span></button>'
        )
    return sprite_markup


def _splash_trigger_html(asset_base: str, splash_path: str | None, name: str) -> str:
    if not splash_path:
        return ""
    url = asset_url(asset_base, splash_path)
    return (
        f'<button type="button" class="splash-btn" '
        f'data-splash-src="{esc(url)}" data-splash-name="{esc(name)}" '
        f'data-splash-file="{esc(splash_path)}" '
        f'aria-label="{esc(name)}のスプラッシュアートを拡大表示" '
        f'title="クリックしてスプラッシュアートを拡大表示">'
        f'<img class="splash" alt="{esc(name)} スプラッシュアート" '
        f'loading="lazy" src="{esc(url)}"></button>'
    )


def enemy_card(enemy: Enemy, skills: dict[str, Skill], asset_base: str,
               in_lineup: bool,
               anim_chars: dict[str, dict[str, object]] | None = None) -> str:
    anim_chars = anim_chars or {}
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
    if enemy.sprite_kind == "専用歩行":
        sprite_tag_label = "専用歩行"
    elif enemy.key in anim_chars:
        sprite_tag_label = f"{enemy.sprite_kind}・8方向"
    else:
        sprite_tag_label = f"{enemy.sprite_kind}・正面のみ"
    tags.append(tag(sprite_tag_label,
                    "ok" if enemy.sprite_kind == "専用歩行" else "warn"))
    tags.append(tag("スプラッシュ組み込み済み" if enemy.splash
                    else "スプラッシュ未組み込み",
                    "ok" if enemy.splash else "warn"))
    sprite_part = _sprite_trigger_html(
        sprite_html(enemy.sprite_name, asset_base, max_w=108, max_h=110 if enemy.key in anim_chars else 128, label=enemy.name),
        enemy.key, anim_chars, enemy.name)
    splash_img = _splash_trigger_html(asset_base, enemy.splash, enemy.name)
    skill_rows = "".join(
        f'<dt><a class="skill-link" href="#skill-{esc(s)}" '
        f'data-goto-tab="skills" data-goto-target="skill-{esc(s)}">'
        f'{esc(skills[s].name)}</a></dt><dd>{esc(skills[s].description)}'
        f'（コスト{skills[s].cost:.0%}）</dd>'
        for s in enemy.skills if s in skills)
    skill_search = " ".join(skills[s].name for s in enemy.skills if s in skills)
    search = f"{enemy.name} {enemy.english} {enemy.key} {skill_search}".lower()
    status = ["sprite-dedicated" if enemy.sprite_kind == "専用歩行"
              else "sprite-temp" if enemy.sprite_kind == "仮絵・流用"
              else "sprite-old"]
    status.append("splash-ok" if enemy.splash else "splash-missing")
    if not in_lineup:
        status.append("lineup-out")
    if enemy.boss_floor:
        status.append("boss")
    mob_skill_cost = sum(skills[s].cost for s in enemy.skills if s in skills)
    is_dual_role = bool(enemy.boss_floor and enemy.spawn_weight > 0)
    if is_dual_role:
        spawn = f"モブ {floors}（重み {enemy.spawn_weight:g}）／ボス {enemy.boss_floor}F"
        rep_val = f"{floor}F（ボス時配分）：HP {hp} / 攻撃 {atk} / 防御 {dfn}"
        bars_html = (
            _budget_bar_html("モブ時配分", enemy.hp_ratio, enemy.atk_ratio, enemy.def_ratio, mob_skill_cost)
            + _budget_bar_html("ボス時配分", 0.63, 0.35, 0.02, 0.0)
        )
    elif enemy.boss_floor:
        spawn = f"ボス {enemy.boss_floor}F のみ"
        rep_val = f"{floor}F（ボス配分）：HP {hp} / 攻撃 {atk} / 防御 {dfn}"
        bars_html = _budget_bar_html("ボス配分", enemy.hp_ratio, enemy.atk_ratio, enemy.def_ratio, 0.0)
    else:
        if enemy.key in ("GUARD_YOUNG", "GUARD_OLD"):
            spawn = f"{floors}（特別抽選）"
        elif enemy.spawn_weight == 0:
            spawn = "出現なし"
        else:
            spawn = f"{floors}（重み {enemy.spawn_weight:g}）"
        rep_val = f"{floor}F：HP {hp} / 攻撃 {atk} / 防御 {dfn}"
        bars_html = _budget_bar_html("配分", enemy.hp_ratio, enemy.atk_ratio, enemy.def_ratio, mob_skill_cost)
    return f"""<article class="card" id="char-{esc(enemy.key)}" data-tier="{esc(tier_of(enemy))}"
 data-search="{esc(search)}" data-status="{' '.join(status)}">
 <div class="thumb">{sprite_part}{splash_img}</div>
 <h3>{esc(enemy.name)}</h3><div class="en">{esc(enemy.english)} / {esc(enemy.key)}</div>
 <div class="tags">{''.join(tags)}</div>
 <dl><dt>出現</dt><dd>{spawn}</dd>
 <dt>代表値</dt><dd>{rep_val}</dd>
 <dt>体重</dt><dd>{enemy.weight_kg}kg</dd>{skill_rows}</dl>
 {bars_html}</article>"""


def dungeon_cards(asset_base: str) -> str:
    sprites = read(CORE / "Sprites.java")
    groups: list[tuple[str, list[tuple[str, str]]]] = [
        ("床", [("モールタイル A", "floor_mall_a"), ("モールタイル B", "floor_mall_b"),
                ("木目 A", "floor_wood_a"), ("木目 B", "floor_wood_b"),
                ("カーペット A", "floor_carpet_a"), ("カーペット B", "floor_carpet_b")]),
        ("壁", [(f"壁オートタイル {i}", f"wall_auto/wall_{i}") for i in range(8)] +
               [(f"スーパー壁装飾 {i + 1}/4", f"wall_deco/supermarket_{i}") for i in range(4)] +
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
            ("escalator", "エスカレーター"), ("stairs", "階段（背景装飾候補・未使用）"), ("stage", "ステージ"))]),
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


def skill_master_table(skills: dict[str, Skill], enemies: list[Enemy]) -> str:
    holders_by_skill: dict[str, list[Enemy]] = {k: [] for k in skills}
    for enemy in enemies:
        for sk in enemy.skills:
            if sk in holders_by_skill:
                holders_by_skill[sk].append(enemy)
    rows = []
    for key, sk in skills.items():
        holders = holders_by_skill.get(key, [])
        if holders:
            holder_html = "".join(
                f'<a class="char-link" href="#char-{esc(e.key)}" '
                f'data-goto-tab="characters" data-goto-target="char-{esc(e.key)}">'
                f'{esc(e.name)}</a>'
                for e in holders
            )
        else:
            holder_html = '<span class="note">なし</span>'
        rows.append(
            f'<tr id="skill-{esc(key)}">'
            f'<td><strong>{esc(sk.name)}</strong>'
            f'<div class="en">{esc(sk.english)} / {esc(key)}</div></td>'
            f'<td>{sk.cost:.0%}</td>'
            f'<td>{esc(sk.description)}</td>'
            f'<td>{holder_html}</td>'
            f'</tr>'
        )
    return (
        f'<h2>スキル一覧（EnemySkill.java・{len(skills)}種）</h2>'
        f'<p class="note">EnemySkill.java の enum が正本です。通常モブはスキルコスト（総予算からの先引き割合）を引いた残りで '
        f'HP・攻撃・防御を配分します（ボス時はスキル先引きなし）。保持敵をクリックするとキャラクタータブの該当カードへ移動します。</p>'
        f'<div class="table-wrap"><table>'
        f'<tr><th>スキル名</th><th>コスト</th><th>効果説明</th><th>保持敵</th></tr>'
        f'{"".join(rows)}</table></div>'
    )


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

    anim_payload = collect_character_animations(enemies, asset_base)
    anim_chars: dict[str, dict[str, object]] = anim_payload["chars"]  # type: ignore[assignment]
    anim_json = json.dumps(
        anim_payload, ensure_ascii=False, separators=(",", ":")
    ).replace("</", "<\/")

    hero_sprite = _sprite_trigger_html(
        sprite_html("hero_d0_idle", asset_base, max_w=108, max_h=110, label="主人公"),
        "hero", anim_chars, "主人公")
    hero_splash = _splash_trigger_html(asset_base, "splash/hero.png", "主人公")
    hero_card = f"""<article class="card" data-tier="主人公" data-search="主人公 hero">
 <div class="thumb">{hero_sprite}{hero_splash}</div>
 <h3>主人公</h3><div class="en">HERO</div>
 <div class="tags">{tag('専用歩行', 'ok')}{tag('スプラッシュ組み込み済み', 'ok')}</div>
 <dl><dt>歩行</dt><dd>8方向×8フレーム＋idle</dd>
 <dt>アクション</dt><dd>飲む・食べる・罠（正面）</dd></dl></article>"""
    npc_cards = ""
    for name, key in (("カスタム屋", "npc_custom_shop"), ("転売ヤー", "npc_reseller"), ("受付嬢", "npc_receptionist")):
        npc_splash = _splash_trigger_html(asset_base, f"splash/{key}.png", name)
        npc_cards += f"""<article class="card" data-tier="NPC"
 data-search="{esc(name)} {key}">
 <div class="thumb">{sprite_html(key, asset_base, label=name)}{npc_splash}</div>
 <h3>{esc(name)}</h3><div class="en">{key}</div>
 <div class="tags">{tag('NPC')}{tag('スプラッシュ組み込み済み', 'ok')}</div></article>"""

    enemy_cards = "".join(
        enemy_card(e, skills, asset_base, e.name in lineup, anim_chars)
        for e in enemies)
    item_cards = ""
    for item in items:
        effect_text = format_item_effect(item)
        extra_tags = tag('廃止・互換維持', 'warn') if item.deprecated else ""
        item_cards += f"""<article class="card" id="item-{esc(item.key)}">
 <div class="thumb">{sprite_html(item.icon, asset_base, 96, 96, item.name)}</div>
 <h3>{esc(item.name)}</h3><div class="en">{esc(item.key)}</div>
 <div class="tags">{tag(item.category)}{extra_tags}
 {tag('アイコン流用（ドリンク絵）', 'warn') if item.icon_fallback else tag('専用アイコン', 'ok')}</div>
 <dl><dt>効果</dt><dd>{esc(effect_text)}</dd>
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
        "skills": len(skills),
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
<button data-tab="skills">スキル一覧</button>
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
<div class="stat"><b>{len(skills)}</b>スキル（EnemySkill.java）</div>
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
<section class="tab" id="skills">{skill_master_table(skills, enemies)}</section>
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
</main>
<dialog id="anim-dialog" class="viewer" aria-labelledby="anim-title">
 <div class="dlg-inner">
  <div class="dlg-head">
   <div><h3 id="anim-title"></h3><div id="anim-sub" class="dlg-sub"></div></div>
   <button type="button" class="dlg-close" aria-label="閉じる">×</button>
  </div>
  <div id="anim-stage" class="anim-stage"></div>
  <div id="anim-status" class="anim-status"></div>
  <div class="anim-controls">
   <div id="anim-dir-pad" class="dir-pad" role="group" aria-label="方向選択"></div>
   <div id="anim-act-btns" class="act-btns" role="group" aria-label="アクション"></div>
  </div>
  <div class="frame-strip-wrap">
   <div id="anim-strip-title" class="frame-strip-title"></div>
   <div id="anim-strip" class="frame-strip"></div>
  </div>
 </div>
</dialog>
<dialog id="splash-dialog" class="viewer splash-viewer" aria-labelledby="splash-title">
 <div class="dlg-inner">
  <div class="dlg-head">
   <div><h3 id="splash-title"></h3><div id="splash-sub" class="dlg-sub"></div></div>
   <button type="button" class="dlg-close" aria-label="閉じる">×</button>
  </div>
  <div class="splash-stage"><img id="splash-full-img" alt=""></div>
 </div>
</dialog>
<script id="anim-data" type="application/json">{anim_json}</script>
<script>{JS}</script></body></html>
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
        if summary["skills"] < 1:
            problems.append("skill parse looks incomplete")
        if summary["se"] != 19 or summary["bgm"] != 4:
            problems.append("audio parse looks incomplete")
        ses, bgms, _ = parse_audio()
        missing = [x["file"] for x in ses + bgms if not x["exists"]]
        if missing:
            problems.append(f"missing audio files: {missing}")
        atlas_anomalies = find_character_atlas_anomalies()
        if atlas_anomalies:
            sample = ", ".join(atlas_anomalies[:5])
            problems.append(
                f"character atlas has rotated/trimmed frames "
                f"({len(atlas_anomalies)}): {sample}")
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
