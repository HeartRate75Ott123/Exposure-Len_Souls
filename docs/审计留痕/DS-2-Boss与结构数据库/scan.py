#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
DS-2 静态数据库扫描器（只读）。

扫描范围（只读，不写实例/仓库任何文件，除本目录产物）：
  - 实例 mods/*.jar（238 个）
  - 实例 global_packs/required_data/ 下的数据包（含 confluence_slimming、photo_wanderer 等）
  - 实例 config/champions-entities.toml、config/lensouls-common.toml
  - 实例 config/ftbquests/quests/chapters/*.snbt
  - 镜魂主仓 src/main/resources/data/lensouls/ 与 5 张平行硬编码表源码

产物（写入本脚本所在目录）：
  - inputs.json        输入清单（含 SHA-256）
  - bosses.csv         Boss 兼容进度表
  - structures.csv     结构总表
  - structure_sets.csv 结构集总表
  - biomes.csv         群系总表

用法：
  python scan.py
"""
from __future__ import annotations

import csv
import datetime
import hashlib
import json
import os
import re
import sys
import zipfile
from collections import defaultdict
from pathlib import Path

INSTANCE = Path(r"E:/programs/PCL2/.minecraft/versions/【摄影奇境】Photo Wanderer")
REPO = Path(r"E:/volans/Documents/GitHub/lensouls/lensouls-template-1.21.1")
OUT = Path(__file__).resolve().parent

MODS = INSTANCE / "mods"
GLOBAL_PACKS = INSTANCE / "global_packs"
SLIM_PACK = GLOBAL_PACKS / "required_data" / "confluence_slimming"
PHOTO_PACK = GLOBAL_PACKS / "required_data" / "photo_wanderer"
FTB_QUESTS = INSTANCE / "config" / "ftbquests" / "quests"
CHAMPIONS = INSTANCE / "config" / "champions-entities.toml"
LENSOULS_COMMON = INSTANCE / "config" / "lensouls-common.toml"

RES = REPO / "src" / "main" / "resources"
DATA = RES / "data" / "lensouls"
JAVA = REPO / "src" / "main" / "java" / "com" / "plumejade" / "lensouls"

BOSSES_JSON = DATA / "boss_entities" / "bosses.json"
TIER_JAVA = JAVA / "boss" / "BossTierLoader.java"
TOUGH_JAVA = JAVA / "boss" / "BossToughnessAttributes.java"
CONFIG_JAVA = JAVA / "Config.java"
PHOTO_JAVA = JAVA / "integration" / "PhotographEffectRegistry.java"
PHANTOM_JAVA = JAVA / "entity" / "BossPhantomType.java"

# 只有镜魂自己接入了 BGM 控制器的 Boss 能从源码静态确认（见 AUDIT.md）
LENSOULS_BGM = {
    "lensouls:level2_staff_boss": "lensouls:level2_staff_bgm（Level2StaffBossBgmHandler）",
    "lensouls:twilight_twisted_jicanggui": "lensouls:jicanggui.bgm_boss（JicangguiBgmHandler）",
    "lensouls:wen_jing": "lensouls:wen_jing.bgm_boss（WenJingBgmHandler）",
}

WANT_SUBPATHS = (
    "worldgen/structure/",
    "worldgen/structure_set/",
    "worldgen/biome/",
    "tags/worldgen/biome/",
    "tags/entity_type/",
    "loot_table/entities/",
    "loot_tables/entities/",
    "loot_table/bosses/",
    "neoforge/biome_modifier/",
    "entity_weakness/",
    "attacker_element/",
)
WANT_EXACT = (
    "boss_entities/bosses.json",
    "summon_limits/bosses.json",
    "server_bosses_ids.json",
    "jukebox_song/",
)

DIM_TAGS = {
    "minecraft:is_overworld": "overworld",
    "c:is_overworld": "overworld",
    "minecraft:is_nether": "nether",
    "c:is_nether": "nether",
    "minecraft:is_end": "end",
    "c:is_end": "end",
}

# 原版 1.21.1 群系维度（原版 jar 不在扫描范围，按原版内置名单静态补充；仅当模组标签未给出维度时使用）
VANILLA_BIOME_DIM = {}
for _b in ("badlands bamboo_jungle beach birch_forest cherry_grove cold_ocean dark_forest "
           "deep_cold_ocean deep_dark deep_frozen_ocean deep_lukewarm_ocean deep_ocean desert "
           "dripstone_caves eroded_badlands flower_forest forest frozen_ocean frozen_peaks "
           "frozen_river grove ice_spikes jagged_peaks jungle lukewarm_ocean lush_caves "
           "mangrove_swamp meadow mushroom_fields ocean old_growth_birch_forest "
           "old_growth_pine_taiga old_growth_spruce_taiga plains river savanna savanna_plateau "
           "snowy_beach snowy_plains snowy_slopes snowy_taiga sparse_jungle stony_peaks "
           "stony_shore swamp taiga windswept_forest windswept_gravelly_hills windswept_hills "
           "windswept_savanna wooded_badlands").split():
    VANILLA_BIOME_DIM["minecraft:" + _b] = "overworld"
for _b in "nether_wastes crimson_forest warped_forest soul_sand_valley basalt_deltas".split():
    VANILLA_BIOME_DIM["minecraft:" + _b] = "nether"
for _b in "the_end end_barrens end_highlands end_midlands small_end_islands".split():
    VANILLA_BIOME_DIM["minecraft:" + _b] = "end"


# --------------------------------------------------------------------------
# 基础工具
# --------------------------------------------------------------------------

def read_text(b: bytes) -> str:
    return b.decode("utf-8-sig", errors="replace")


def jload(b: bytes):
    try:
        return json.loads(read_text(b))
    except Exception:
        return None


def sha256_file(p: Path) -> str:
    h = hashlib.sha256()
    with p.open("rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def rel(p: Path, root: Path) -> str:
    try:
        return p.relative_to(root).as_posix()
    except Exception:
        return p.as_posix()


def join_ev(items):
    seen, out = set(), []
    for x in items:
        if x and x not in seen:
            seen.add(x)
            out.append(x)
    return " | ".join(out) if out else "待核"


# --------------------------------------------------------------------------
# 输入清单（SHA-256）
# --------------------------------------------------------------------------

def collect_inputs() -> dict:
    inputs = []

    def add(kind: str, p: Path):
        if not p.is_file():
            return
        inputs.append({
            "kind": kind,
            "path": p.as_posix(),
            "rel": rel(p, INSTANCE if str(p).startswith(str(INSTANCE)) else REPO),
            "size": p.stat().st_size,
            "sha256": sha256_file(p),
        })

    # 镜魂主仓：数据包 + 5 张表源码
    for p in sorted(DATA.rglob("*")):
        if p.is_file():
            add("lensouls_datapack", p)
    for p in [TIER_JAVA, TOUGH_JAVA, CONFIG_JAVA, PHOTO_JAVA, PHANTOM_JAVA,
              JAVA / "integration" / "PhotoSpecialEffects.java",
              JAVA / "entity" / "ModEntities.java",
              JAVA / "config" / "BossEntityLoader.java",
              JAVA / "handler" / "CopySoulDropHandler.java"]:
        add("lensouls_source", p)

    # 实例配置
    for p in [CHAMPIONS, LENSOULS_COMMON, INSTANCE / "config" / "champions-ranks.toml"]:
        add("instance_config", p)
    for p in sorted(FTB_QUESTS.rglob("*")):
        if p.is_file():
            add("ftbquests", p)

    # 数据包目录 / zip
    for p in sorted(GLOBAL_PACKS.rglob("*")):
        if p.is_file():
            add("instance_datapack", p)

    # 238 个 mod jar
    for p in sorted(MODS.glob("*.jar")):
        add("mod_jar", p)

    summary = defaultdict(int)
    for e in inputs:
        summary[e["kind"]] += 1

    return {
        "generated_at": datetime.datetime.now().astimezone().isoformat(timespec="seconds"),
        "generator": "scan.py (DS-2 只读静态扫描)",
        "roots": {
            "instance": INSTANCE.as_posix(),
            "repo": REPO.as_posix(),
            "output": OUT.as_posix(),
        },
        "summary": {
            "total_inputs": len(inputs),
            "by_kind": dict(summary),
        },
        "inputs": inputs,
    }


# --------------------------------------------------------------------------
# 资源收集
# --------------------------------------------------------------------------

class Resource:
    __slots__ = ("path", "data", "source")

    def __init__(self, path: str, data: bytes, source: str):
        self.path = path
        self.data = data
        self.source = source


def wanted(path: str) -> bool:
    if path.startswith("assets/"):
        if "/lang/" in path and path.endswith(".json"):
            return True
        return path.endswith("assets/boss_checklist/bosses.json")
    if not path.startswith("data/") or not path.endswith(".json"):
        return False
    parts = path.split("/", 2)
    if len(parts) < 3:
        return False
    sub = parts[2]
    if any(sub.startswith(p) for p in WANT_SUBPATHS):
        return True
    return any(sub.startswith(p) for p in WANT_EXACT)


def parse_modids(text: str):
    """只解析 [[mods]] 段里的 modId，避免把 [[dependencies]] 的依赖 modId 当成已安装模组"""
    ids, in_mods = [], False
    for line in text.splitlines():
        s = line.strip()
        if s.startswith("[["):
            in_mods = (s[2:].split("]]", 1)[0].strip() == "mods")
            continue
        if s.startswith("["):
            in_mods = False
            continue
        if in_mods:
            m = re.match(r'modId\s*=\s*"([^"]+)"', s)
            if m:
                ids.append(m.group(1))
    return ids


def collect_resources():
    """返回 (resources: dict path -> list[Resource], modids: dict modId -> jar名, jar_ns: dict ns -> set(jar名))"""
    resources = defaultdict(list)
    modids = {}
    jar_ns = defaultdict(set)

    for jar in sorted(MODS.glob("*.jar")):
        try:
            z = zipfile.ZipFile(jar)
        except Exception as e:
            print(f"[warn] 打不开 {jar.name}: {e}", file=sys.stderr)
            continue
        with z:
            for n in z.namelist():
                if n.endswith("META-INF/neoforge.mods.toml") or n.endswith("META-INF/mods.toml"):
                    t = read_text(z.read(n))
                    for mid in parse_modids(t):
                        modids[mid] = jar.name
                        jar_ns[mid].add(jar.name)
                m = re.match(r'(?:data|assets)/([^/]+)/', n)
                if m:
                    jar_ns[m.group(1)].add(jar.name)
                if n.endswith("/") or not wanted(n):
                    continue
                try:
                    b = z.read(n)
                except Exception:
                    continue
                resources[n].append(Resource(n, b, f"jar:{jar.name}!{n}"))

    # global_packs：目录包 + zip 包
    if GLOBAL_PACKS.is_dir():
        for p in sorted(GLOBAL_PACKS.rglob("*")):
            if not p.is_file():
                continue
            if p.suffix == ".zip":
                try:
                    z = zipfile.ZipFile(p)
                except Exception:
                    continue
                with z:
                    for n in z.namelist():
                        if wanted(n):
                            try:
                                b = z.read(n)
                            except Exception:
                                continue
                            resources[n].append(Resource(n, b, f"pack:{rel(p, INSTANCE)}!{n}"))
            else:
                rp = rel(p, INSTANCE)
                if "/data/" in rp:
                    n = "data/" + rp.split("/data/", 1)[1]
                elif "/assets/" in rp:
                    n = "assets/" + rp.split("/assets/", 1)[1]
                else:
                    continue
                if not wanted(n):
                    continue
                resources[n].append(Resource(n, p.read_bytes(), f"pack:{rp}"))

    # 镜魂主仓 data/lensouls
    if DATA.is_dir():
        for p in sorted(DATA.rglob("*.json")):
            rp = p.relative_to(DATA).as_posix()
            n = "data/lensouls/" + rp
            if wanted(n):
                resources[n].append(Resource(n, p.read_bytes(), f"repo:src/main/resources/data/lensouls/{rp}"))

    return resources, modids, jar_ns


def collect_lang(resources):
    """ns -> set(实体 id 去掉 ns 前缀后的剩余部分)"""
    lang = defaultdict(set)
    for path, lst in resources.items():
        m = re.match(r'assets/([^/]+)/lang/[^/]+\.json$', path)
        if not m:
            continue
        ns = m.group(1)
        for r in lst:
            d = jload(r.data)
            if not isinstance(d, dict):
                continue
            for k in d:
                if not k.startswith("entity."):
                    continue
                rest = k[len("entity."):]
                if rest.startswith(ns + "."):
                    rest = rest[len(ns) + 1:]
                if rest:
                    lang[ns].add(rest)
    return lang


def entity_in_lang(lang, eid: str) -> bool:
    if ":" not in eid:
        return False
    ns, p = eid.split(":", 1)
    s = lang.get(ns, set())
    return p in s or any(x.startswith(p + ".") for x in s)


# --------------------------------------------------------------------------
# Boss 表解析
# --------------------------------------------------------------------------

def line_of(text: str, pos: int) -> int:
    return text.count("\n", 0, pos) + 1


def parse_bosses_json():
    ids, ev = [], []
    if BOSSES_JSON.is_file():
        d = jload(BOSSES_JSON.read_bytes())
        if isinstance(d, list):
            for e in d:
                if isinstance(e, dict) and e.get("id"):
                    ids.append(e["id"])
                elif isinstance(e, str):
                    ids.append(e)
        ev.append("repo:src/main/resources/data/lensouls/boss_entities/bosses.json")
    return ids, ev


def parse_tier():
    out = {}
    ev = []
    if not TIER_JAVA.is_file():
        return out, ev
    text = read_text(TIER_JAVA.read_bytes())
    for m in re.finditer(r'put\("([^"]+)",\s*(\d+)\)', text):
        out[m.group(1)] = (int(m.group(2)), line_of(text, m.start()))
    ev.append("repo:src/main/java/com/plumejade/lensouls/boss/BossTierLoader.java")
    return out, ev


def parse_toughness():
    out = {}
    if not TOUGH_JAVA.is_file():
        return out
    text = read_text(TOUGH_JAVA.read_bytes())
    for m in re.finditer(r'put\("([^"]+)",\s*new ToughnessConfig\((\d+),\s*(\d+),\s*(\d+)\)\)', text):
        out[m.group(1)] = ((int(m.group(2)), int(m.group(3)), int(m.group(4))), line_of(text, m.start()))
    return out


def parse_config_lists():
    """Config.java 默认值：返回 {id: [('blacklist'|'whitelist', line)]}"""
    out = defaultdict(list)
    if not CONFIG_JAVA.is_file():
        return out
    text = read_text(CONFIG_JAVA.read_bytes())
    for name, key in (("TOUGHNESS_BLACKLIST", "blacklist"), ("TOUGHNESS_WHITELIST", "whitelist")):
        m = re.search(name + r"\s*=\s*BUILDER.*?defineListAllowEmpty\(\s*\"[^\"]+\"\s*,\s*java\.util\.List\.of\((.*?)\)\s*,\s*\(\)", text, re.S)
        if not m:
            continue
        for q in re.finditer(r'"([^"]+)"', m.group(1)):
            out[q.group(1)].append((key, line_of(text, m.start())))
    return out


def parse_live_config():
    """部署侧 config/lensouls-common.toml 的 toughnessFilter 实际值"""
    out = {"blacklist": set(), "whitelist": set(), "exists": LENSOULS_COMMON.is_file()}
    if not LENSOULS_COMMON.is_file():
        return out
    text = read_text(LENSOULS_COMMON.read_bytes())
    for key, field in (("blacklist", "toughnessBlacklist"), ("whitelist", "toughnessWhitelist")):
        m = re.search(field + r'\s*=\s*\[(.*?)\]', text, re.S)
        if m:
            for q in re.finditer(r'"([^"]+)"', m.group(1)):
                out[key].add(q.group(1))
    return out


def parse_photo_effects():
    """PhotographEffectRegistry 中实体 -> {lines, potions, kinds}"""
    out = defaultdict(lambda: {"lines": [], "potions": [], "kinds": set(), "line": None})
    if not PHOTO_JAVA.is_file():
        return out
    text = read_text(PHOTO_JAVA.read_bytes())
    for m in re.finditer(r'^\s*(add|potion|infusion)\("([^"]+)"', text, re.M):
        kind, eid = m.group(1), m.group(2)
        rec = out[eid]
        rec["kinds"].add(kind)
        rec["line"] = rec["line"] or line_of(text, m.start())
        if kind == "potion":
            pm = re.match(r'\s*"([^"]+)"\s*,\s*(-?\d+)', text[m.end():])
            if pm:
                rec["potions"].append(f"{pm.group(1)}:{pm.group(2)}")
    return out


def parse_phantom():
    out = {}
    if not PHANTOM_JAVA.is_file():
        return out
    text = read_text(PHANTOM_JAVA.read_bytes())
    for m in re.finditer(r'^\s*([A-Z][A-Z0-9_]*)\("([^"]+)",\s*"([^"]+)"', text, re.M):
        out[f"{m.group(2)}:{m.group(3)}"] = (m.group(1), line_of(text, m.start()))
    return out


def parse_ftb_kills():
    out = defaultdict(list)
    if not FTB_QUESTS.is_dir():
        return out
    for p in sorted(FTB_QUESTS.glob("chapters/*.snbt")):
        text = read_text(p.read_bytes())
        for m in re.finditer(r'\{\s*entity:\s*"([^"]+)"[^{}]*?type:\s*"kill"', text, re.S):
            out[m.group(1)].append(p.name)
    return out


def parse_datapack_entities(resources):
    """entity_weakness / attacker_element（photo_wanderer 包 + 主仓）"""
    weak = defaultdict(dict)
    attacker = defaultdict(dict)
    for path, lst in resources.items():
        m = re.match(r'data/([^/]+)/entity_weakness/([^/]+)\.json$', path)
        if m:
            for r in lst:
                d = jload(r.data)
                if isinstance(d, dict):
                    for eid, v in d.items():
                        if isinstance(v, dict):
                            weak[eid].update(v)
        m = re.match(r'data/([^/]+)/attacker_element/([^/]+)\.json$', path)
        if m:
            for r in lst:
                d = jload(r.data)
                if isinstance(d, dict):
                    for eid, v in d.items():
                        if isinstance(v, dict):
                            attacker[eid].update(v)
    return weak, attacker


def collect_boss_lists(resources):
    """从 jar/数据包中收集机器可读的 Boss 名单"""
    lists = {
        "boss_tag": defaultdict(set),      # id -> tag 名
        "boss_checklist": set(),
        "plume_summoner": set(),
        "plumestweaks": set(),
        "defeated_log": set(),
        "loot_table_boss": defaultdict(list),
        "class_bossbar": {},               # id -> 证据
    }
    tags = defaultdict(set)  # tag id -> set(values 含 #ref)

    for path, lst in resources.items():
        m = re.match(r'data/([^/]+)/tags/entity_type/(.+)\.json$', path)
        if m:
            tag_id = f"{m.group(1)}:{m.group(2)}"
            for r in lst:
                d = jload(r.data)
                if isinstance(d, dict):
                    tags[tag_id].update(v for v in d.get("values", []) if isinstance(v, str))
            continue
        m = re.match(r'data/([^/]+)/loot_table/bosses/(.+)\.json$', path)
        if m:
            lists["loot_table_boss"][f"{m.group(1)}:{m.group(2)}"].append(lst[-1].source)
            continue
        if path.endswith("assets/boss_checklist/bosses.json"):
            for r in lst:
                d = jload(r.data)
                if isinstance(d, list):
                    for e in d:
                        if isinstance(e, dict) and e.get("id"):
                            lists["boss_checklist"].add(e["id"])
        elif path.endswith("data/boss_checklist/server_bosses_ids.json"):
            for r in lst:
                d = jload(r.data)
                if isinstance(d, list):
                    for e in d:
                        if isinstance(e, dict) and e.get("id"):
                            lists["boss_checklist"].add(e["id"])
        elif path.endswith("data/plume_summoner/summon_limits/bosses.json"):
            for r in lst:
                d = jload(r.data)
                if isinstance(d, dict):
                    lists["plume_summoner"].update(d.keys())
        elif path.endswith("data/plumestweaks/boss_entities/bosses.json"):
            for r in lst:
                d = jload(r.data)
                if isinstance(d, list):
                    for e in d:
                        if isinstance(e, dict) and e.get("id"):
                            lists["plumestweaks"].add(e["id"])

    # 展开 boss 标签（含 # 引用）
    def expand(tag_id, seen=None):
        seen = seen or set()
        if tag_id in seen:
            return set()
        seen.add(tag_id)
        out = set()
        for v in tags.get(tag_id, ()):
            if v.startswith("#"):
                out |= expand(v[1:], seen)
            else:
                out.add(v)
        return out

    boss_tags = [t for t in tags if "boss" in t.split(":", 1)[1].lower()]
    for t in boss_tags:
        for eid in expand(t):
            lists["boss_tag"][eid].add(t)

    # 击败记录
    for p in sorted(INSTANCE.rglob("defeated_bosses.json")):
        try:
            d = jload(p.read_bytes())
        except Exception:
            continue
        if isinstance(d, list):
            lists["defeated_log"].update(x for x in d if isinstance(x, str))

    return lists, boss_tags


def build_class_entity_index(jar_ns, lang, candidates):
    """对 lang 里查不到、但需要验证的实体 id，按 jar 搜 Entity 类里的路径字符串"""
    result = {}
    need = defaultdict(set)  # jar -> set(path)
    for eid in candidates:
        if entity_in_lang(lang, eid):
            continue
        if ":" not in eid:
            continue
        ns, p = eid.split(":", 1)
        for jar in jar_ns.get(ns, ()):
            need[jar].add((ns, p))
    for jar, pairs in need.items():
        try:
            z = zipfile.ZipFile(MODS / jar)
        except Exception:
            continue
        blobs = []
        with z:
            for n in z.namelist():
                if n.endswith(".class") and "Entity" in os.path.basename(n) and "$" not in os.path.basename(n):
                    try:
                        blobs.append(z.read(n))
                    except Exception:
                        pass
        for ns, p in pairs:
            for b in blobs:
                if p.encode("utf-8") in b:
                    result[f"{ns}:{p}"] = f"class:{jar}!*Entity*.class"
                    break
    return result


def scan_bosses(resources, lang, modids, jar_ns):
    bosses_json, _ = parse_bosses_json()
    tier, _ = parse_tier()
    tough = parse_toughness()
    cfg_def = parse_config_lists()
    cfg_live = parse_live_config()
    photo = parse_photo_effects()
    phantom = parse_phantom()
    ftb = parse_ftb_kills()
    weak, attacker = parse_datapack_entities(resources)
    lists, boss_tags = collect_boss_lists(resources)

    all_ids = set()
    all_ids.update(bosses_json)
    all_ids.update(tier)
    all_ids.update(tough)
    all_ids.update(phantom)
    all_ids.update(ftb)
    all_ids.update(lists["boss_tag"])
    all_ids.update(lists["boss_checklist"])
    all_ids.update(lists["plume_summoner"])
    all_ids.update(lists["plumestweaks"])
    all_ids.update(lists["defeated_log"])
    # Config 黑白名单只是过滤面，不是 Boss 身份来源；仅作为列记录

    # 过滤：外部名单（checklist/plume/plumestweaks）只保留已安装命名空间的实体
    def installed(eid):
        if ":" not in eid:
            return False
        ns = eid.split(":", 1)[0]
        return ns in modids or ns == "minecraft"

    verified_by_class = build_class_entity_index(jar_ns, lang, all_ids)

    def verified(eid):
        if eid.startswith("minecraft:"):
            return "原版(无原版jar可验)"
        if entity_in_lang(lang, eid):
            return "lang"
        if eid in verified_by_class:
            return "class"
        return "待核"

    # ServerBossEvent 类扫描（补漏：无 boss 标签的模组）
    class_bossbar = defaultdict(list)
    for jar in sorted(MODS.glob("*.jar")):
        try:
            z = zipfile.ZipFile(jar)
        except Exception:
            continue
        with z:
            names = z.namelist()
            lang_ns = set()
            for n in names:
                m = re.match(r'assets/([^/]+)/lang/[^/]+\.json$', n)
                if m:
                    lang_ns.add(m.group(1))
            if not lang_ns:
                continue
            for n in names:
                if not n.endswith(".class") or "$" in os.path.basename(n):
                    continue
                try:
                    b = z.read(n)
                except Exception:
                    continue
                if b"ServerBossEvent" not in b:
                    continue
                base = os.path.basename(n)[:-6]
                snake = re.sub(r'(.)([A-Z][a-z]+)', r'\1_\2', base)
                snake = re.sub(r'([a-z0-9])([A-Z])', r'\1_\2', snake).lower()
                cands = {snake}
                if snake.endswith("_entity"):
                    cands.add(snake[:-7])
                for c in cands:
                    for ns in lang_ns:
                        if c in lang.get(ns, set()):
                            eid = f"{ns}:{c}"
                            class_bossbar[eid].append(f"class:{jar.name}!{n}")
    all_ids.update(class_bossbar)

    rows = []
    for eid in sorted(all_ids):
        ns = eid.split(":", 1)[0] if ":" in eid else ""
        srcs = []
        ev = []
        if eid in bosses_json:
            srcs.append("bosses_json")
            ev.append("bosses.json")
        if eid in tier:
            srcs.append("boss_tier")
            ev.append(f"BossTierLoader.java:{tier[eid][1]}")
        if eid in tough:
            srcs.append("toughness_attrs")
            ev.append(f"BossToughnessAttributes.java:{tough[eid][1]}")
        if eid in cfg_def:
            srcs.append("config_default")
            for k, ln in cfg_def[eid]:
                ev.append(f"Config.java:{ln}({k})")
        live = []
        if eid in cfg_live["blacklist"]:
            live.append("blacklist")
            srcs.append("config_live")
        if eid in cfg_live["whitelist"]:
            live.append("whitelist")
            srcs.append("config_live")
        if eid in photo:
            srcs.append("photo_effect")
            ev.append(f"PhotographEffectRegistry.java:{photo[eid]['line']}")
        if eid in phantom:
            srcs.append("phantom_enum")
            ev.append(f"BossPhantomType.java:{phantom[eid][1]}")
        if eid in weak:
            srcs.append("entity_weakness")
        if eid in attacker:
            srcs.append("attacker_element")
        if eid in ftb:
            srcs.append("ftb_quest_kill")
            ev.extend(f"ftbquests/chapters/{c}" for c in ftb[eid][:3])
        if eid in lists["boss_tag"]:
            srcs.append("boss_tag")
            for t in sorted(lists["boss_tag"][eid]):
                ev.append(f"tag:{t}")
        if eid in lists["boss_checklist"] and installed(eid):
            srcs.append("boss_checklist")
            ev.append("jar:boss_checklist*!bosses.json")
        if eid in lists["plume_summoner"] and installed(eid):
            srcs.append("plume_summoner")
            ev.append("jar:plume_summoner*!summon_limits/bosses.json")
        if eid in lists["plumestweaks"] and installed(eid):
            srcs.append("plumestweaks")
            ev.append("jar:plumestweaks*!boss_entities/bosses.json")
        if eid in lists["defeated_log"]:
            srcs.append("defeated_log")
            ev.append("defeated_bosses.json")
        if eid in lists["loot_table_boss"]:
            srcs.append("loot_table_boss")
            ev.append(lists["loot_table_boss"][eid][0])
        if eid in class_bossbar:
            srcs.append("class_bossbar")
            ev.extend(class_bossbar[eid][:2])

        # 外部名单只保留已安装命名空间的实体
        external_only = set(srcs) <= {"boss_checklist", "plume_summoner", "plumestweaks"}
        if external_only and (not installed(eid) or verified(eid) == "待核"):
            continue
        # 仅凭 ServerBossEvent 类 + Config 黑名单命中（无任何 Boss 名单/标签/任务/表）→ 视为非 Boss（如试验假人）
        if set(srcs) <= {"class_bossbar", "config_live", "config_default",
                         "entity_weakness", "attacker_element"} and (
                eid in cfg_live["blacklist"] or eid in cfg_def):
            continue

        # 战利品表：实体掉落表
        loot = []
        if ":" in eid:
            p = eid.split(":", 1)[1]
            for cand in (f"data/{ns}/loot_table/entities/{p}.json",
                         f"data/{ns}/loot_tables/entities/{p}.json"):
                for r in resources.get(cand, ()):
                    loot.append(r.source)
            for cand in (f"data/lensouls/loot_table/entities/{p}.json",):
                for r in resources.get(cand, ()):
                    loot.append(r.source)
            if eid in lists["loot_table_boss"]:
                loot.extend(lists["loot_table_boss"][eid])

        row = {
            "entity_id": eid,
            "mod_id": ns,
            "mod_installed": "yes" if installed(eid) else "no",
            "entity_verified": verified(eid),
            "bosses_json": "yes" if eid in bosses_json else "no",
            "boss_tier": str(tier[eid][0]) if eid in tier else "0(无阶层)",
            "toughness_override": "/".join(map(str, tough[eid][0])) if eid in tough else "无(走Config默认)",
            "config_default_list": "|".join(sorted({k for k, _ in cfg_def.get(eid, ())})) or "无",
            "config_live_list": "|".join(live) if live else ("无" if cfg_live["exists"] else "待核"),
            "photo_effect": ("yes(" + ",".join(sorted(photo[eid]["kinds"])) +
                             (",药水:" + ";".join(photo[eid]["potions"]) if photo[eid]["potions"] else "") + ")")
                            if eid in photo else "无",
            "phantom_type": phantom[eid][0] if eid in phantom else "无",
            "entity_weakness": ";".join(f"{k}:{v}" for k, v in sorted(weak[eid].items())) if eid in weak else "无",
            "attacker_element": (f"{attacker[eid].get('element', '?')}:L{attacker[eid].get('level', '?')}"
                                 if eid in attacker else "无"),
            "ftb_quest_kill": "|".join(sorted(set(ftb[eid]))) if eid in ftb else "无",
            "boss_tag": "|".join(sorted(lists["boss_tag"][eid])) if eid in lists["boss_tag"] else "无",
            "other_boss_lists": "|".join(
                x for x, s in (("boss_checklist", lists["boss_checklist"]),
                               ("plume_summoner", lists["plume_summoner"]),
                               ("plumestweaks", lists["plumestweaks"]),
                               ("class_bossbar", class_bossbar)) if eid in s) or "无",
            "defeated_log": "yes" if eid in lists["defeated_log"] else "无",
            "loot_table": join_ev(loot) if loot else "无",
            "boss_music": LENSOULS_BGM.get(eid, "待核"),
            "native_max_health": "待核",
            "summon_method": "待核",
            "sources": "|".join(srcs),
            "evidence_source": join_ev(ev) if ev else "待核",
        }
        rows.append(row)

    return rows, {
        "boss_tag_files": boss_tags,
        "bosses_json_count": len(bosses_json),
        "tier_count": len(tier),
        "toughness_count": len(tough),
        "photo_count": len(photo),
        "phantom_count": len(phantom),
    }


# --------------------------------------------------------------------------
# 结构 / 结构集 / 群系
# --------------------------------------------------------------------------

def scan_worldgen(resources, modids, jar_ns):
    # 1) 解析所有定义（同一 id 多来源时，取最后一份为最终定义，来源全部记录）
    structures = defaultdict(list)   # id -> [Resource]
    sets = defaultdict(list)
    biomes = defaultdict(list)
    tags = defaultdict(set)          # biome tag id -> set(values)
    tag_sources = defaultdict(list)

    for path, lst in resources.items():
        m = re.match(r'data/([^/]+)/worldgen/structure/(.+)\.json$', path)
        if m:
            structures[f"{m.group(1)}:{m.group(2)}"].extend(lst)
            continue
        m = re.match(r'data/([^/]+)/worldgen/structure_set/(.+)\.json$', path)
        if m:
            sets[f"{m.group(1)}:{m.group(2)}"].extend(lst)
            continue
        m = re.match(r'data/([^/]+)/worldgen/biome/(.+)\.json$', path)
        if m:
            biomes[f"{m.group(1)}:{m.group(2)}"].extend(lst)
            continue
        m = re.match(r'data/([^/]+)/tags/worldgen/biome/(.+)\.json$', path)
        if m:
            tid = f"{m.group(1)}:{m.group(2)}"
            for r in lst:
                d = jload(r.data)
                if isinstance(d, dict):
                    tags[tid].update(v for v in d.get("values", []) if isinstance(v, str))
                    tag_sources[tid].append(r.source)

    # 2) 群系标签解析（含嵌套 # 引用，带环保护）
    resolve_cache = {}

    def resolve_tag(tid, stack=None):
        if tid in resolve_cache:
            return resolve_cache[tid]
        stack = stack or set()
        if tid in stack:
            return set()
        stack.add(tid)
        out = set()
        for v in tags.get(tid, ()):
            if v.startswith("#"):
                out |= resolve_tag(v[1:], stack)
            else:
                out.add(v)
        stack.discard(tid)
        resolve_cache[tid] = out
        return out

    # 3) 群系维度（按维度标签反查）
    biome_dim = defaultdict(set)
    for tid, dim in DIM_TAGS.items():
        for bid in resolve_tag(tid):
            biome_dim[bid].add(dim)

    # 4) 群系 -> 所属标签（只列包含它的标签）
    biome_tags = defaultdict(list)
    for tid in tags:
        for bid in resolve_tag(tid):
            biome_tags[bid].append(tid)

    def dim_of_biome(bid):
        d = sorted(biome_dim.get(bid, ()))
        if d:
            return d
        if bid in VANILLA_BIOME_DIM:
            return [VANILLA_BIOME_DIM[bid]]
        return ["未判定"]

    # 5) 汇流精简：结构集置空/保留
    slim_sets = {}
    for path, lst in resources.items():
        if not path.startswith("data/confluence/worldgen/structure_set/"):
            continue
        for r in lst:
            if "confluence_slimming" not in r.source:
                continue
            d = jload(r.data)
            if isinstance(d, dict):
                sid = "confluence:" + path.rsplit("/", 1)[1][:-5]
                slim_sets[sid] = (d, r.source)

    # 6) 汇流精简：biome_modifier（置空=none / 保留=add_features 等）
    #    neoforge:none 的覆盖文件不带 biomes，选择器回落到 jar 内原定义
    orig_mod_defs = {}
    for path, lst in resources.items():
        if "/neoforge/biome_modifier/" not in path:
            continue
        mod_id = "confluence:" + path.split("/neoforge/biome_modifier/", 1)[1][:-5]
        for r in lst:
            if "confluence_slimming" not in r.source:
                d0 = jload(r.data)
                if isinstance(d0, dict):
                    orig_mod_defs[mod_id] = d0
    slim_mods = []  # (mod_id, type, biomes_set, source)
    for path, lst in resources.items():
        if "/neoforge/biome_modifier/" not in path:
            continue
        for r in lst:
            if "confluence_slimming" not in r.source:
                continue
            d = jload(r.data)
            if not isinstance(d, dict):
                continue
            mod_id = "confluence:" + path.split("/neoforge/biome_modifier/", 1)[1][:-5]
            sel = d.get("biomes")
            if sel is None and mod_id in orig_mod_defs:
                sel = orig_mod_defs[mod_id].get("biomes")
            slim_mods.append((mod_id, d.get("type", ""), sel, r.source))

    def selector_biomes(sel):
        if isinstance(sel, str):
            if sel.startswith("#"):
                return resolve_tag(sel[1:])
            return {sel}
        if isinstance(sel, dict):
            t = str(sel.get("type", ""))
            vals = sel.get("values")
            if isinstance(vals, list):
                parts = [selector_biomes(v) for v in vals]
                if t.endswith("and"):
                    out = set(parts[0]) if parts else set()
                    for p in parts[1:]:
                        out &= p
                    return out
                out = set()
                for p in parts:
                    out |= p
                return out
            if "tag" in sel:
                return resolve_tag(str(sel["tag"]).lstrip("#"))
            if "biomes" in sel:
                return selector_biomes(sel["biomes"])
        return set()

    biome_slim_kept = defaultdict(list)
    biome_slim_none = defaultdict(list)
    for mod_id, typ, sel, src in slim_mods:
        bs = selector_biomes(sel)
        for bid in bs:
            if typ == "neoforge:none":
                biome_slim_none[bid].append(mod_id)
            else:
                biome_slim_kept[bid].append(mod_id)

    # 7) 结构集行
    set_rows = []
    set_info = {}  # set id -> (placement dict, structures list) —— 取最终定义
    orig_members = defaultdict(set)  # set id -> 所有来源（含被覆盖的原始定义）的结构成员
    for sid, lst in sets.items():
        for r in lst:
            d = jload(r.data)
            if isinstance(d, dict) and isinstance(d.get("structures"), list):
                for s in d["structures"]:
                    if isinstance(s, dict) and s.get("structure"):
                        orig_members[sid].add(s["structure"])
    for sid in sorted(sets):
        lst = sets[sid]
        d = jload(lst[-1].data) or {}
        placement = d.get("placement", {}) if isinstance(d, dict) else {}
        members = []
        if isinstance(d, dict) and isinstance(d.get("structures"), list):
            for s in d["structures"]:
                if isinstance(s, dict) and s.get("structure"):
                    members.append(s["structure"])
        orig = sorted(orig_members.get(sid, ()))
        ex = placement.get("exclusion_zone") if isinstance(placement, dict) else None
        ex_s = "无"
        if isinstance(ex, dict):
            ex_s = f"{ex.get('other_set', '?')}(chunk_count={ex.get('chunk_count', '?')})"
        if sid in slim_sets:
            sd, ssrc = slim_sets[sid]
            st = "置空" if not sd.get("structures") else "保留"
            slim_ev = f"{ssrc} (structures={len(sd.get('structures') or [])})"
        else:
            st = "不涉及"
            slim_ev = "无覆盖(本包无该结构集文件)"
        set_info[sid] = (placement if isinstance(placement, dict) else {}, members)
        ev = [r.source for r in lst]
        if sid in slim_sets:
            ev.append(slim_sets[sid][1])
        set_rows.append({
            "structure_set_id": sid,
            "mod_id": sid.split(":", 1)[0],
            "placement_type": placement.get("type", "待核") if isinstance(placement, dict) else "待核",
            "spacing": str(placement.get("spacing", "待核")) if isinstance(placement, dict) else "待核",
            "separation": str(placement.get("separation", "待核")) if isinstance(placement, dict) else "待核",
            "salt": str(placement.get("salt", "待核")) if isinstance(placement, dict) else "待核",
            "spread_type": str(placement.get("spread_type", "无")) if isinstance(placement, dict) else "无",
            "exclusion_zone": ex_s,
            "structure_count": str(len(members)),
            "structures": "|".join(members) if members else "无",
            "original_structure_count": str(len(orig)),
            "original_structures": "|".join(orig) if orig else "无",
            "slimming_status": st,
            "slimming_evidence": slim_ev,
            "evidence_source": join_ev(ev),
        })

    # 结构 -> 所属结构集（用所有来源的成员并集，避免被精简覆盖后丢失原始归属）
    struct_to_sets = defaultdict(set)
    for sid, members in orig_members.items():
        for m in members:
            struct_to_sets[m].add(sid)
    for sid, (_, members) in set_info.items():
        for m in members:
            struct_to_sets[m].add(sid)

    # 8) 结构行
    struct_rows = []
    for stid in sorted(structures):
        lst = structures[stid]
        d = jload(lst[-1].data) or {}
        stype = d.get("type", "待核") if isinstance(d, dict) else "待核"
        biomes_sel = d.get("biomes", "待核") if isinstance(d, dict) else "待核"
        if isinstance(biomes_sel, (dict, list)):
            biomes_s = json.dumps(biomes_sel, ensure_ascii=False, separators=(",", ":"))
            bset = selector_biomes(biomes_sel)
        else:
            biomes_s = str(biomes_sel)
            bset = selector_biomes(biomes_sel)
        dims = set()
        for bid in bset:
            dims.update(biome_dim.get(bid, ()))
            if not biome_dim.get(bid) and bid in VANILLA_BIOME_DIM:
                dims.add(VANILLA_BIOME_DIM[bid])
        dim_s = "|".join(sorted(dims)) if dims else "未判定"

        ref_sets = sorted(struct_to_sets.get(stid, ()))
        pl_types, spacing, separation, salts, excl = [], [], [], [], []
        for sid in ref_sets:
            pl, _ = set_info[sid]
            pl_types.append(str(pl.get("type", "待核")))
            spacing.append(str(pl.get("spacing", "待核")))
            separation.append(str(pl.get("separation", "待核")))
            salts.append(str(pl.get("salt", "待核")))
            ex = pl.get("exclusion_zone")
            if isinstance(ex, dict):
                excl.append(f"{ex.get('other_set', '?')}(chunk_count={ex.get('chunk_count', '?')})")

        if not ref_sets:
            slim_status = "无结构集(不参与随机放置)"
            slim_ev = "无结构集引用"
        else:
            emptied = [sid for sid in ref_sets if set_rows and sid in slim_sets and not (slim_sets[sid][0].get("structures") or [])]
            kept = [sid for sid in ref_sets if sid not in emptied]
            if emptied and not kept:
                slim_status = "置空(所属结构集被精简置空)"
                slim_ev = "；".join(f"{sid}->{slim_sets[sid][1]}" for sid in emptied)
            elif emptied and kept:
                slim_status = "部分保留(仍有非置空结构集)"
                slim_ev = "置空:" + ",".join(emptied) + " 保留:" + ",".join(kept)
            elif any(sid in slim_sets for sid in ref_sets):
                slim_status = "保留(结构集覆盖未置空)"
                slim_ev = "；".join(f"{sid}->{slim_sets[sid][1]}" for sid in ref_sets if sid in slim_sets)
            else:
                slim_status = "不涉及"
                slim_ev = "未在本包出现覆盖文件"

        ev = [r.source for r in lst]
        if ref_sets:
            ev.append("结构集:" + ",".join(ref_sets))
        if slim_ev and slim_ev != "未在本包出现覆盖文件" and slim_ev != "无结构集引用":
            ev.append("精简:" + slim_ev)

        struct_rows.append({
            "structure_id": stid,
            "mod_id": stid.split(":", 1)[0],
            "structure_type": str(stype),
            "dimension": dim_s,
            "biomes": biomes_s,
            "structure_sets": "|".join(ref_sets) if ref_sets else "无",
            "placement_type": "|".join(pl_types) if pl_types else "待核(无结构集)",
            "spacing": "|".join(spacing) if spacing else "待核",
            "separation": "|".join(separation) if separation else "待核",
            "salt": "|".join(salts) if salts else "待核",
            "exclusion_zone": "|".join(excl) if excl else "无",
            "slimming_status": slim_status,
            "slimming_evidence": slim_ev,
            "evidence_source": join_ev(ev),
        })

    # 9) 群系行
    biome_rows = []
    for bid in sorted(biomes):
        lst = biomes[bid]
        d = jload(lst[-1].data) or {}
        dims = dim_of_biome(bid)
        tgs = sorted(biome_tags.get(bid, ()))
        if len(tgs) > 20:
            tg_s = "|".join(tgs[:20]) + f"|…(+{len(tgs) - 20})"
        else:
            tg_s = "|".join(tgs) if tgs else "无"
        kept = biome_slim_kept.get(bid, [])
        none = biome_slim_none.get(bid, [])
        if kept and not none:
            s_status = f"保留({len(kept)}个特征修饰)"
        elif kept and none:
            s_status = f"部分保留(保留{len(kept)}/置空{len(none)})"
        elif none:
            s_status = f"置空({len(none)}个修饰被置为none)"
        else:
            s_status = "不涉及"
        s_ev = "；".join([f"保留:{m}" for m in kept] + [f"置空:{m}" for m in none]) or "未匹配汇流精简的群系选择器"
        ev = [r.source for r in lst]
        if kept or none:
            ev.append("精简:" + s_ev)
        biome_rows.append({
            "biome_id": bid,
            "mod_id": bid.split(":", 1)[0],
            "dimension": "|".join(dims),
            "biome_tags": tg_s,
            "precipitation": str(d.get("has_precipitation", "待核")) if isinstance(d, dict) else "待核",
            "temperature": str(d.get("temperature", "待核")) if isinstance(d, dict) else "待核",
            "slimming_status": s_status,
            "slimming_evidence": s_ev,
            "evidence_source": join_ev(ev),
        })

    return struct_rows, set_rows, biome_rows


# --------------------------------------------------------------------------
# 主流程
# --------------------------------------------------------------------------

BOSS_COLS = [
    "entity_id", "mod_id", "mod_installed", "entity_verified", "bosses_json",
    "boss_tier", "toughness_override", "config_default_list", "config_live_list",
    "photo_effect", "phantom_type", "entity_weakness", "attacker_element",
    "ftb_quest_kill", "boss_tag", "other_boss_lists", "defeated_log", "loot_table",
    "boss_music", "native_max_health", "summon_method", "sources", "evidence_source",
]
STRUCT_COLS = [
    "structure_id", "mod_id", "structure_type", "dimension", "biomes",
    "structure_sets", "placement_type", "spacing", "separation", "salt",
    "exclusion_zone", "slimming_status", "slimming_evidence", "evidence_source",
]
SET_COLS = [
    "structure_set_id", "mod_id", "placement_type", "spacing", "separation",
    "salt", "spread_type", "exclusion_zone", "structure_count", "structures",
    "original_structure_count", "original_structures",
    "slimming_status", "slimming_evidence", "evidence_source",
]
BIOME_COLS = [
    "biome_id", "mod_id", "dimension", "biome_tags", "precipitation",
    "temperature", "slimming_status", "slimming_evidence", "evidence_source",
]


def write_csv(name, cols, rows):
    p = OUT / name
    with p.open("w", newline="", encoding="utf-8-sig") as f:
        w = csv.DictWriter(f, fieldnames=cols, extrasaction="ignore")
        w.writeheader()
        for r in rows:
            w.writerow({c: r.get(c, "") for c in cols})
    print(f"[write] {p.name}: {len(rows)} rows")


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    print("[1/5] 收集输入清单与 SHA-256 ...")
    manifest = collect_inputs()

    print("[2/5] 读取 238 个 jar / 数据包 / 语言文件 ...")
    resources, modids, jar_ns = collect_resources()
    lang = collect_lang(resources)

    print("[3/5] 扫描 Boss ...")
    boss_rows, boss_meta = scan_bosses(resources, lang, modids, jar_ns)

    print("[4/5] 扫描结构 / 结构集 / 群系 ...")
    struct_rows, set_rows, biome_rows = scan_worldgen(resources, modids, jar_ns)

    print("[5/5] 写出产物 ...")
    write_csv("bosses.csv", BOSS_COLS, boss_rows)
    write_csv("structures.csv", STRUCT_COLS, struct_rows)
    write_csv("structure_sets.csv", SET_COLS, set_rows)
    write_csv("biomes.csv", BIOME_COLS, biome_rows)
    with (OUT / "inputs.json").open("w", encoding="utf-8") as f:
        json.dump(manifest, f, ensure_ascii=False, indent=2)
    print(f"[write] inputs.json: {manifest['summary']['total_inputs']} inputs")

    # 控制台摘要
    inst = [r for r in boss_rows if r["mod_installed"] == "yes"]
    print(f"[summary] bosses={len(boss_rows)} (installed={len(inst)})")
    print(f"[summary] structures={len(struct_rows)} structure_sets={len(set_rows)} biomes={len(biome_rows)}")
    print(f"[summary] boss_meta={boss_meta}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
