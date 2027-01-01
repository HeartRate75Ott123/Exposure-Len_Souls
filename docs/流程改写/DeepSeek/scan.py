#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""摄影奇境 · 流程改写第 0 批独立审计扫描器。

只读：实例 config/ftbquests/quests、kubejs、global_packs、config、mods；主仓 git 状态与 src/main。
只写：--out 目录下的 old_edges.csv / rewards.csv / cases.csv / inputs.json / summary.json。

复跑：
  python docs/流程改写/DeepSeek/scan.py --root E:/volans/Documents/GitHub/lensouls --out docs/流程改写/DeepSeek
"""
from __future__ import annotations

import argparse
import csv
import hashlib
import io
import json
import re
import subprocess
import sys
import zipfile
from collections import Counter, defaultdict, deque
from pathlib import Path

INSTANCE_REL = "E:/programs/PCL2/.minecraft/versions/【摄影奇境】Photo Wanderer"

TARGET_ITEMS = [
    "hooked:wood_hook", "hooked:iron_hook", "hooked:diamond_hook", "hooked:ender_hook",
    "exposure:camera", "exposure_polaroid:instant_camera",
    "exposure_polaroid:instant_black_and_white_slide",
    "lensouls:heart_of_stone", "lensouls:dimensional_hammer", "lensouls:copy_soul",
    "lensouls:lens_tier_1", "lensouls:lens_tier_2", "lensouls:lens_tier_3", "lensouls:lens_tier_4",
    "lensouls:converter", "lensouls:photo_album",
    "confluence:slime_crown", "confluence:slime_hook", "confluence:gel",
    "confluence:gold_crown", "confluence:platinum_crown", "confluence:ruby",
    "the_sift:siftite_ingot", "the_sift:charoite",
    "archaion:echo_charge", "minecraft:diamond",
]

KEY_JAR_SUBSTRINGS = [
    "lensouls-", "hooked-neoforge", "exposure-neoforge", "exposure_polaroid",
    "ConfluenceOtherworld", "DwarfsTyranny", "MielonsTheSift", "archaion-",
    "legendary_monsters", "L_Ender's Cataclysm", "BlackeysBossBattle",
    "RadiationZoneReborn", "WrathOfPaimon", "DevourerOfGods", "HarshEncounters",
    "ftb-quests", "kubejs-neoforge", "plumes_ftb_compat",
]


# ---------------------------------------------------------------- SNBT parser
class SNBTError(ValueError):
    pass


class SNBTParser:
    def __init__(self, text: str):
        self.s = text
        self.i = 0
        self.n = len(text)

    def ws(self):
        s, n = self.s, self.n
        while self.i < n and s[self.i] in " \t\r\n":
            self.i += 1

    def quoted(self) -> str:
        assert self.s[self.i] == '"'
        self.i += 1
        out = []
        s, n = self.s, self.n
        while self.i < n:
            c = s[self.i]
            if c == "\\":
                self.i += 1
                if self.i >= n:
                    break
                e = s[self.i]
                if e == "n":
                    out.append("\n"); self.i += 1
                elif e == "t":
                    out.append("\t"); self.i += 1
                elif e == "r":
                    out.append("\r"); self.i += 1
                elif e == "u" and self.i + 4 < n:
                    out.append(chr(int(s[self.i + 1:self.i + 5], 16))); self.i += 5
                else:
                    out.append(e); self.i += 1
            elif c == '"':
                self.i += 1
                break
            else:
                out.append(c); self.i += 1
        return "".join(out)

    def unquoted(self, stop: str) -> str:
        start = self.i
        s, n = self.s, self.n
        while self.i < n and s[self.i] not in stop:
            self.i += 1
        return s[start:self.i]

    def value(self):
        self.ws()
        if self.i >= self.n:
            raise SNBTError("unexpected eof")
        c = self.s[self.i]
        if c == "{":
            return self.obj()
        if c == "[":
            return self.arr()
        if c == '"':
            return self.quoted()
        tok = self.unquoted(" \t\r\n{}[],;")
        if tok == "":
            raise SNBTError("empty token at %d" % self.i)
        return convert(tok)

    def key(self) -> str:
        self.ws()
        if self.s[self.i] == '"':
            return self.quoted()
        start = self.i
        while self.i < self.n and self.s[self.i] not in ": \t\r\n{}[],;":
            self.i += 1
        return self.s[start:self.i]

    def obj(self):
        assert self.s[self.i] == "{"
        self.i += 1
        out = {}
        while True:
            self.ws()
            if self.i >= self.n:
                raise SNBTError("unclosed object")
            if self.s[self.i] == "}":
                self.i += 1
                return out
            k = self.key()
            self.ws()
            if self.i >= self.n or self.s[self.i] != ":":
                raise SNBTError("expected ':' at %d near %r" % (self.i, self.s[self.i:self.i + 20]))
            self.i += 1
            out[k] = self.value()
            self.ws()
            if self.i < self.n and self.s[self.i] == ",":
                self.i += 1

    def arr(self):
        assert self.s[self.i] == "["
        self.i += 1
        self.ws()
        if self.i + 1 < self.n and self.s[self.i] in "BIL" and self.s[self.i + 1] == ";":
            self.i += 2
        out = []
        while True:
            self.ws()
            if self.i >= self.n:
                raise SNBTError("unclosed array")
            if self.s[self.i] == "]":
                self.i += 1
                return out
            out.append(self.value())
            self.ws()
            if self.i < self.n and self.s[self.i] == ",":
                self.i += 1


def convert(tok: str):
    if tok == "true":
        return True
    if tok == "false":
        return False
    if tok in ("NaN", "Infinity", "-Infinity"):
        return tok
    m = re.fullmatch(r"([+-]?\d+)([bBsSlL])?", tok)
    if m:
        return int(m.group(1))
    m = re.fullmatch(r"([+-]?(?:\d+\.\d*|\.\d+|\d+)(?:[eE][+-]?\d+)?)([fFdD])?", tok)
    if m:
        return float(m.group(1))
    return tok


def parse_snbt(text: str):
    return SNBTParser(text).value()


# ---------------------------------------------------------------- helpers
def sha256_bytes(b: bytes) -> str:
    return hashlib.sha256(b).hexdigest()


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def norm_id(x) -> str:
    return str(x).upper() if x is not None else ""


def s(x) -> str:
    if x is None:
        return ""
    if isinstance(x, bool):
        return "true" if x else "false"
    return str(x)


def intval(x, default=1):
    try:
        return int(x)
    except Exception:
        return default


def load_lang(path: Path) -> dict:
    return parse_snbt(path.read_text(encoding="utf-8-sig"))


def chapter_files(qdir: Path):
    return sorted((qdir / "chapters").glob("*.snbt"), key=lambda p: p.name)


def item_of(obj):
    if not isinstance(obj, dict):
        return ("", 1)
    return (s(obj.get("id", "")), intval(obj.get("count", 1)))


def task_objects(task: dict):
    t = s(task.get("type", ""))
    if t == "item":
        iid, cnt = item_of(task.get("item") or {})
        yield ("item", iid, intval(task.get("count", cnt)))
    elif t == "kill":
        yield ("entity", s(task.get("entity", "")), intval(task.get("value", task.get("count", 1))))
    elif t == "dimension":
        yield ("dimension", s(task.get("dimension", "")), 1)
    elif t == "advancement":
        yield ("advancement", s(task.get("advancement", "")), 1)
    elif t == "stat":
        yield ("stat", s(task.get("stat", "")), intval(task.get("value", 1)))
    elif t == "stage":
        yield ("stage", s(task.get("stage", "")), 1)
    elif t == "observation":
        yield ("observation", s(task.get("to_observe", task.get("observation", ""))), 1)
    elif t == "biome":
        yield ("biome", s(task.get("biome", "")), 1)
    elif t == "structure":
        yield ("structure", s(task.get("structure", "")), 1)
    elif t == "checkmark":
        yield ("checkmark", "", 1)
    elif t == "fluid":
        yield ("fluid", s(task.get("fluid", "")), intval(task.get("amount", 1000)))
    elif t == "xp":
        yield ("xp", s(task.get("xp", "")), 1)
    else:
        oid = ""
        for k in ("item", "entity", "dimension", "advancement", "stage", "stat", "biome", "structure", "tag"):
            if k in task:
                v = task[k]
                oid = s(v.get("id", "")) if isinstance(v, dict) else s(v)
                break
        yield (t or "unknown", oid, intval(task.get("value", task.get("count", 1))))


def reward_objects(reward: dict):
    t = s(reward.get("type", ""))
    if t == "item":
        iid, cnt = item_of(reward.get("item") or {})
        yield ("item", iid, intval(reward.get("count", cnt)), "")
    elif t == "command":
        yield ("command", s(reward.get("command", "")), 1, s(reward.get("permission_level", "")))
    elif t == "xp":
        yield ("xp", "levels", intval(reward.get("levels", reward.get("value", 1))), "")
    elif t == "random":
        yield ("reward_table", s(reward.get("table_id", "")), 1, "random")
    elif t == "choice":
        yield ("reward_table", s(reward.get("table_id", "")), 1, "choice")
    elif t == "loot":
        yield ("loot_table", s(reward.get("table", "")), 1, "")
    else:
        yield (t or "unknown", s(reward.get("id", "")), 1, "")


def table_hex(v) -> str:
    if isinstance(v, int):
        return format(v, "016X")
    t = s(v).strip()
    if re.fullmatch(r"\d+", t):
        return format(int(t), "016X")
    return t.upper()


def table_entries(tabledata: dict):
    out = []
    for r in tabledata.get("rewards", []) or []:
        t = s(r.get("type", "item"))
        if t == "command":
            out.append(("command", s(r.get("command", "")), 1, r))
        elif t == "item" or "item" in r:
            iid, cnt = item_of(r.get("item") or {})
            out.append(("item", iid, intval(r.get("count", cnt)), r))
        elif t == "xp":
            out.append(("xp", "levels", intval(r.get("levels", r.get("value", 1))), r))
        else:
            out.append((t or "unknown", s(r.get("id", "")), 1, r))
    return out


def evidence_path(prefix: str, path: Path, line=None) -> str:
    p = str(path).replace("\\", "/")
    return p + (":" + str(line) if line else "")


def line_index(lines, pattern):
    out = {}
    for i, line in enumerate(lines, 1):
        m = re.search(pattern, line)
        if m:
            out[m.group(1)] = i
    return out


def eval_requires(expr, reachable, nodes):
    expr = (expr or "").strip()
    if expr == "ROOT":
        return True
    m = re.fullmatch(r"(ALL|ANY)\((.*)\)", expr)
    if m:
        parts = [p.strip() for p in m.group(2).split(",") if p.strip()]
        vals = [eval_requires(p, reachable, nodes) for p in parts]
        return all(vals) if m.group(1) == "ALL" else any(vals)
    return expr in reachable


def node_closure(active, nodes):
    reachable = set()
    changed = True
    while changed:
        changed = False
        for nid in active:
            if nid in reachable:
                continue
            if eval_requires(nodes[nid].get("requires", ""), reachable, nodes):
                reachable.add(nid)
                changed = True
    return reachable


# ---------------------------------------------------------------- main
def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", default=r"E:/volans/Documents/GitHub/lensouls")
    ap.add_argument("--instance", default=INSTANCE_REL)
    ap.add_argument("--out", default=str(Path(__file__).resolve().parent))
    args = ap.parse_args()

    root = Path(args.root).resolve()
    repo = root / "lensouls-template-1.21.1"
    inst = Path(args.instance)
    out = Path(args.out).resolve()
    out.mkdir(parents=True, exist_ok=True)

    qdir = inst / "config/ftbquests/quests"
    lang_path = qdir / "lang/zh_cn.snbt"
    lang = load_lang(lang_path)
    lang_lines = line_index(lang_path.read_text(encoding="utf-8-sig").splitlines(), r"^\s*([A-Za-z0-9_.]+):")

    # ---- chapters and quests
    chapters = {}
    chapter_info = {}
    for cf in chapter_files(qdir):
        raw = cf.read_text(encoding="utf-8-sig")
        data = parse_snbt(raw)
        cid = norm_id(data.get("id", cf.stem.upper()))
        lines = raw.splitlines()
        chapters[cid] = data
        chapter_info[cid] = {
            "id": cid,
            "file": cf,
            "rel": f"instance/config/ftbquests/quests/chapters/{cf.name}",
            "title": lang.get("chapter.%s.title" % cid, ""),
            "order_index": data.get("order_index", 0),
            "quests": data.get("quests", []) or [],
            "lines": lines,
            "line_of": line_index(lines, r'id:\s*"([0-9A-Fa-f]{16})"'),
        }

    quests = {}
    for cid, info in chapter_info.items():
        for q in info["quests"]:
            qid = norm_id(q.get("id", ""))
            if qid:
                quests[qid] = {"chapter_id": cid, "quest": q, "line": info["line_of"].get(qid)}

    def qtitle(qid):
        return lang.get("quest.%s.title" % qid, "")

    def qchapter(qid):
        return quests.get(qid, {}).get("chapter_id", "")

    # ---- reward tables
    tables = {}
    for tf in sorted((qdir / "reward_tables").glob("*.snbt")):
        raw = tf.read_text(encoding="utf-8-sig")
        d = parse_snbt(raw)
        tid = norm_id(d.get("id", tf.stem.upper()))
        tables[tid] = {
            "file": tf,
            "rel": f"instance/config/ftbquests/quests/reward_tables/{tf.name}",
            "data": d,
            "lines": raw.splitlines(),
            "line_of": line_index(raw.splitlines(), r'id:\s*"([0-9A-Fa-f]{16})"'),
        }

    # ---- graph basics
    total_tasks = total_rewards = 0
    quest_ids = Counter()
    task_ids = Counter()
    reward_ids = Counter()
    dep_internal = []
    dep_cross = []
    dep_missing = []
    text_links = []
    ftb_copy_soul_refs = []
    ftb_dwarf_refs = 0
    for cid, info in chapter_info.items():
        for q in info["quests"]:
            qid = norm_id(q.get("id", ""))
            quest_ids[qid] += 1
            for d in q.get("dependencies", []) or []:
                did = norm_id(d)
                if did not in quests:
                    dep_missing.append((cid, qid, did))
                elif quests[did]["chapter_id"] == cid:
                    dep_internal.append((cid, qid, did))
                else:
                    dep_cross.append((cid, qid, did))
            for t in q.get("tasks", []) or []:
                total_tasks += 1
                tid = norm_id(t.get("id", ""))
                task_ids[tid] += 1
                if t.get("type") == "item":
                    it = t.get("item") or {}
                    if it.get("id") == "lensouls:copy_soul":
                        ftb_copy_soul_refs.append({
                            "chapter_id": cid, "quest_id": qid, "task_id": tid,
                            "count": intval(t.get("count", it.get("count", 1))),
                            "kind": "task", "quest_title": qtitle(qid),
                        })
            for r in q.get("rewards", []) or []:
                total_rewards += 1
                rid = norm_id(r.get("id", ""))
                reward_ids[rid] += 1
                for ot, oid, qty, extra in reward_objects(r):
                    if ot == "item" and oid == "lensouls:copy_soul":
                        ftb_copy_soul_refs.append({
                            "chapter_id": cid, "quest_id": qid, "reward_id": rid,
                            "count": qty, "kind": "reward", "quest_title": qtitle(qid),
                        })
        ftb_dwarf_refs += len(re.findall(r"dwarfs_tyranny|dwarf_king|skeleton_dwarf_king|dwarf", "\n".join(info["lines"]), re.I))

    # text links from lang
    for key, val in lang.items():
        vals = val if isinstance(val, list) else [val]
        for text in vals:
            if not isinstance(text, str) or "change_page" not in text:
                continue
            for m in re.finditer(r"change_page.*?([0-9A-F]{16})/(\d+)", text):
                tgt = m.group(1).upper()
                if key.startswith("quest."):
                    src = key.split(".")[1].upper()
                elif key.startswith("chapter."):
                    src = ""
                else:
                    continue
                text_links.append({
                    "key": key, "source_id": src, "target_id": tgt,
                    "line": lang_lines.get(key), "target_exists": tgt in quests,
                })

    # ---- terminal and ancestors
    terminal_tasks = [k.split(".")[1].upper() for k, v in lang.items() if k.startswith("task.") and v == "终焉"]
    terminal_quests = []
    for qid, rec in quests.items():
        for t in rec["quest"].get("tasks", []) or []:
            if norm_id(t.get("id", "")) in terminal_tasks:
                terminal_quests.append(qid)

    def ancestors(start_ids):
        seen = set()
        dq = deque(start_ids)
        while dq:
            x = dq.popleft()
            rec = quests.get(x)
            if not rec:
                continue
            for d in rec["quest"].get("dependencies", []) or []:
                did = norm_id(d)
                if did not in seen:
                    seen.add(did)
                    dq.append(did)
        return seen

    term_strict = ancestors(terminal_quests)
    term_incl = set(term_strict) | set(terminal_quests)
    mainline_cids = [cid for cid, info in chapter_info.items() if info["title"] == "主线"]
    mainline_qids = [qid for qid, rec in quests.items() if rec["chapter_id"] in mainline_cids]

    # cycles
    color = {}
    cycles = []
    def dfs(u, stack):
        color[u] = 1
        for d in quests[u]["quest"].get("dependencies", []) or []:
            d = norm_id(d)
            if d not in quests:
                continue
            if color.get(d) == 1:
                cycles.append(stack + [d])
            elif color.get(d, 0) == 0:
                dfs(d, stack + [d])
        color[u] = 2
    for qid in quests:
        if color.get(qid, 0) == 0:
            dfs(qid, [])

    # ---- key old facts
    old8 = [
        ("46751D949B91319B", "legendary_monsters:overgrown_colossus"),
        ("4240FBA74ABA06B0", "legendary_monsters:dune_sentinel"),
        ("6712223863F2C2C7", "legendary_monsters:skeletosaurus"),
        ("110708EDA49E5F28", "legendary_monsters:lava_eater"),
        ("37DA3C214A00B793", "legendary_monsters:frostbitten_golem"),
        ("6BF6EE4DEBC36A9C", "legendary_monsters:ancient_guardian"),
        ("62BBFCAFDABC2457", "block_factorys_bosses:yeti"),
        ("07A20774149F443B", "legendary_monsters:withered_abomination"),
    ]
    stage_proofs = ["02E0979C9B6A9B07", "34D6E99F8FB360FA", "5EB314BE7B53E192"]
    lens_tier_sources = []
    photo_slots = []
    for qid, rec in quests.items():
        for r in rec["quest"].get("rewards", []) or []:
            for ot, oid, qty, extra in reward_objects(r):
                if ot == "item" and oid.startswith("lensouls:lens_tier_"):
                    lens_tier_sources.append({"quest_id": qid, "title": qtitle(qid), "object_id": oid, "quantity": qty})
                if ot == "command" and "curios add photograph" in oid:
                    m = re.search(r"/curios add photograph @s (\d+)", oid)
                    photo_slots.append({"quest_id": qid, "title": qtitle(qid), "command": oid,
                                        "count": int(m.group(1)) if m else 0})
    shop_copy_soul = [x for x in ftb_copy_soul_refs if x["chapter_id"] == "3F8AFC959BA37B48"]
    guide_copy_soul = [x for x in ftb_copy_soul_refs if x["chapter_id"] == "5B3CCEF0023D1D1C"]

    # ---- chapter stats
    chapter_stats = []
    for cid, info in sorted(chapter_info.items(), key=lambda kv: (intval(kv[1]["order_index"], 999), kv[0])):
        tc = Counter(); rc = Counter()
        for q in info["quests"]:
            for t in q.get("tasks", []) or []:
                tc[s(t.get("type", ""))] += 1
            for r in q.get("rewards", []) or []:
                rc[s(r.get("type", ""))] += 1
        chapter_stats.append({
            "chapter_id": cid, "title": info["title"], "order_index": info["order_index"],
            "quests": len(info["quests"]), "tasks": sum(tc.values()), "rewards": sum(rc.values()),
            "task_types": dict(tc), "reward_types": dict(rc),
        })

    # ---- input hashes
    input_files = []
    def add_file(role, path: Path, rel: str):
        if path.exists() and path.is_file():
            input_files.append({
                "role": role, "path": rel, "bytes": path.stat().st_size,
                "sha256": sha256_file(path),
            })

    add_file("ftb_lang", lang_path, "instance/config/ftbquests/quests/lang/zh_cn.snbt")
    add_file("ftb_data", qdir / "data.snbt", "instance/config/ftbquests/quests/data.snbt")
    add_file("ftb_chapter_groups", qdir / "chapter_groups.snbt", "instance/config/ftbquests/quests/chapter_groups.snbt")
    for cf in chapter_files(qdir):
        add_file("ftb_chapter", cf, f"instance/config/ftbquests/quests/chapters/{cf.name}")
    for tf in sorted((qdir / "reward_tables").glob("*.snbt")):
        add_file("ftb_reward_table", tf, f"instance/config/ftbquests/quests/reward_tables/{tf.name}")
    for sf in sorted((inst / "kubejs/server_scripts").glob("*.js")):
        add_file("kubejs_server_script", sf, f"instance/kubejs/server_scripts/{sf.name}")
    for jf in sorted((inst / "global_packs/required_data/photo_wanderer").rglob("*.json")):
        add_file("datapack_json", jf, "instance/" + str(jf.relative_to(inst)).replace("\\", "/"))
    for f in ["copy_blacklist.json", "copy_whitelist.json", "drop_blacklist.json", "drop_whitelist.json"]:
        p = inst / "global_packs/required_data/photo_wanderer/data/lensouls/copysoul_filter" / f
        add_file("copysoul_filter", p, f"instance/{p.relative_to(inst)}".replace("\\", "/"))
    add_file("reliable_remover", inst / "config/reliable_remover/confluence_purge.json", "instance/config/reliable_remover/confluence_purge.json")
    add_file("lensouls_config", inst / "config/lensouls-common.toml", "instance/config/lensouls-common.toml")
    for jf in [
        "src/main/java/com/plumejade/lensouls/handler/CopySoulDropHandler.java",
        "src/main/java/com/plumejade/lensouls/mixin/compat/GatekeeperSoulDropMixin.java",
        "src/main/java/com/plumejade/lensouls/config/CopySoulFilter.java",
        "src/main/java/com/plumejade/lensouls/recipe/CopySoulRecipe.java",
        "src/main/java/com/plumejade/lensouls/item/CopySoulItem.java",
        "src/main/java/com/plumejade/lensouls/handler/CopySoulSealHandler.java",
        "src/main/java/com/plumejade/lensouls/handler/curse/ZeroforgeCurse.java",
        "src/main/java/com/plumejade/lensouls/damage/FilterDamageHandler.java",
        "src/main/java/com/plumejade/lensouls/mixin/ResultSlotMixin.java",
        "src/main/java/com/plumejade/lensouls/boss/ToughnessPhotoHandler.java",
        "src/main/java/com/plumejade/lensouls/ability/handler/VitalStrikeHandler.java",
        "src/main/java/com/plumejade/lensouls/reinforce/BeyondDimensionsCompat.java",
    ]:
        add_file("main_repo_source", repo / jf, "repo/" + jf)

    mods = sorted((inst / "mods").glob("*.jar"), key=lambda p: p.name)
    key_jars = []
    for p in mods:
        if any(k.lower() in p.name.lower() for k in KEY_JAR_SUBSTRINGS):
            key_jars.append(p)
        add_file("mod_jar", p, f"instance/mods/{p.name}")

    # ---- jar scan (recursive, nested jars included)
    jar_hits = defaultdict(list)
    nested_jars = []
    def scan_zip(z, prefix, depth=0):
        for name in sorted(z.namelist()):
            if name.endswith("/"):
                continue
            if name.endswith(".jar") and depth < 3:
                try:
                    data = z.read(name)
                    nested_jars.append({
                        "outer": prefix, "inner": name, "bytes": len(data),
                        "sha256": sha256_bytes(data),
                    })
                    with zipfile.ZipFile(io.BytesIO(data)) as nz:
                        scan_zip(nz, prefix + "!" + name, depth + 1)
                except Exception:
                    pass
                continue
            if not name.endswith(".json"):
                continue
            low = name.lower()
            if not any(x in low for x in ("/recipe", "/loot", "/advancement", "/tags/")):
                continue
            try:
                text = z.read(name).decode("utf-8", "ignore")
            except Exception:
                continue
            for target in TARGET_ITEMS:
                if target in text:
                    ln = next((i + 1 for i, line in enumerate(text.splitlines()) if target in line), None)
                    if len(jar_hits[target]) < 20:
                        jar_hits[target].append({
                            "path": prefix + "!" + name, "line": ln,
                            "kind": ("recipe" if "/recipe" in low else
                                     "loot" if "/loot" in low else
                                     "advancement" if "/advancement" in low else "tag"),
                        })
    for p in key_jars:
        try:
            with zipfile.ZipFile(p) as z:
                scan_zip(z, f"instance/mods/{p.name}")
        except Exception:
            pass

    # text sources: kubejs, datapack, main resources
    text_hits = defaultdict(list)
    def scan_text(path: Path, rel: str, limit=20):
        try:
            text = path.read_text(encoding="utf-8-sig", errors="ignore")
        except Exception:
            return
        for target in TARGET_ITEMS:
            if target in text:
                ln = next((i + 1 for i, line in enumerate(text.splitlines()) if target in line), None)
                if len(text_hits[target]) < limit:
                    text_hits[target].append({"path": rel, "line": ln})
    for sf in sorted((inst / "kubejs/server_scripts").glob("*.js")):
        scan_text(sf, f"instance/kubejs/server_scripts/{sf.name}")
    for jf in sorted((inst / "global_packs/required_data/photo_wanderer").rglob("*.json")):
        scan_text(jf, "instance/" + str(jf.relative_to(inst)).replace("\\", "/"))
    for jf in sorted((repo / "src/main/resources").rglob("*.json")):
        scan_text(jf, "repo/" + str(jf.relative_to(repo)).replace("\\", "/"))

    # dynamic script hooks
    dynamic_scripts = []
    for sf in sorted((inst / "kubejs/server_scripts").glob("*.js")):
        lines = sf.read_text(encoding="utf-8-sig", errors="ignore").splitlines()
        for i, line in enumerate(lines, 1):
            if re.search(r"ServerEvents\.recipes|modifyRecipeResult|LootJS|EntityEvents\.drops|ServerEvents\.tags", line):
                dynamic_scripts.append({"path": f"instance/kubejs/server_scripts/{sf.name}", "line": i, "text": line.strip()[:160]})

    # id drift / registry evidence
    id_drift = {}
    # Confluence lang: slime_hook item/entity
    try:
        with zipfile.ZipFile(inst / "mods/[汇流来世] ConfluenceOtherworld-1.2.15-1.21.1-NeoForge.jar") as z:
            t = z.read("assets/confluence/lang/zh_cn.json").decode("utf-8", "ignore")
            id_drift["confluence_slime_hook_lang"] = [l.strip() for l in t.splitlines() if "slime_hook" in l][:10]
    except Exception:
        id_drift["confluence_slime_hook_lang"] = []
    # plume summoner boss list namespace
    try:
        p = inst / "global_packs/required_data/photo_wanderer/data/plume_summoner/summon_limits/bosses.json"
        t = p.read_text(encoding="utf-8-sig", errors="ignore").splitlines()
        id_drift["plume_summoner_terra_entity"] = [f"instance/{str(p.relative_to(inst)).replace(chr(92), '/')}:{i}:{l.strip()}" for i, l in enumerate(t, 1) if "terra_entity:king_slime" in l or "terra_entity:eye_of_cthulhu" in l][:10]
    except Exception:
        id_drift["plume_summoner_terra_entity"] = []
    # Blackey dimension vs structure
    try:
        with zipfile.ZipFile(inst / "mods/[Blackey的Boss战] BlackeysBossBattle-1.7.2-1.21.1-NeoForge.jar") as z:
            id_drift["blackey_paths"] = [n for n in z.namelist() if n in (
                "data/thedecay/dimension/silverblood_heart.json",
                "data/thedecay/dimension_type/silverblood_heart.json",
                "data/thedecay/structure/silverblood_ruins/ruins.nbt",
                "data/thedecay/worldgen/structure/silverblood_ruins.json",
                "data/thedecay/structure/mirror_rift/rift.nbt",
                "data/thedecay/structure/ancient_citadel/citadel.nbt",
            )]
    except Exception:
        id_drift["blackey_paths"] = []
    # reliable remover whitelist membership
    try:
        purge = json.loads((inst / "config/reliable_remover/confluence_purge.json").read_text(encoding="utf-8-sig"))
        wl = set((purge.get("not") or {}).get("items") or [])
        id_drift["confluence_purge_whitelist"] = {
            "slime_hook": "confluence:slime_hook" in wl,
            "slime_crown": "confluence:slime_crown" in wl,
            "gel": "confluence:gel" in wl,
            "gold_crown": "confluence:gold_crown" in wl,
            "platinum_crown": "confluence:platinum_crown" in wl,
            "ruby": "confluence:ruby" in wl,
        }
    except Exception:
        id_drift["confluence_purge_whitelist"] = {}
    id_drift["ftb_dwarf_refs"] = ftb_dwarf_refs

    # ---- old_edges.csv
    edge_rows = []
    def add_edge(chapter_id, quest_id, source_id, relation, target_id, object_type, object_id, quantity, evidence, status):
        edge_rows.append({
            "chapter_id": chapter_id, "quest_id": quest_id, "source_id": source_id,
            "relation": relation, "target_id": target_id, "object_type": object_type,
            "object_id": object_id, "quantity": quantity, "evidence": evidence, "status": status,
        })

    for cid, info in chapter_info.items():
        for q in info["quests"]:
            qid = norm_id(q.get("id", ""))
            qline = info["line_of"].get(qid)
            qev = f"{info['rel']}:{qline}" if qline else info["rel"]
            # dependencies
            for d in q.get("dependencies", []) or []:
                did = norm_id(d)
                if did not in quests:
                    add_edge(cid, qid, did, "dependency_missing", qid, "quest", did, 1, qev, "unknown")
                else:
                    rel = "dependency" if quests[did]["chapter_id"] == cid else "cross_chapter_dependency"
                    add_edge(cid, qid, did, rel, qid, "quest", did, 1, qev, "static_ok")
            # tasks
            for t in q.get("tasks", []) or []:
                tid = norm_id(t.get("id", ""))
                tline = info["line_of"].get(tid)
                tev = f"{info['rel']}:{tline}" if tline else qev
                for ot, oid, qty in task_objects(t):
                    status = "static_ok"
                    if t.get("type") == "checkmark":
                        status = "checkmark_only"
                    if ot == "item" and oid == "lensouls:copy_soul":
                        status = "blocked_old_source"
                    add_edge(cid, qid, qid, "task", tid, ot, oid, qty, tev, status)
            # rewards
            for r in q.get("rewards", []) or []:
                rid = norm_id(r.get("id", ""))
                rline = info["line_of"].get(rid)
                rev = f"{info['rel']}:{rline}" if rline else qev
                for ot, oid, qty, extra in reward_objects(r):
                    if ot == "reward_table":
                        oid = table_hex(oid)
                    status = "static_ok"
                    add_edge(cid, qid, qid, "reward", rid, ot, oid, qty, rev, status)
                    if ot == "reward_table":
                        tid = table_hex(oid)
                        if tid in tables:
                            tinfo = tables[tid]
                            for tot, toid, tqty, tr in table_entries(tinfo["data"]):
                                trid = norm_id(tr.get("id", ""))
                                tline = tinfo["line_of"].get(trid)
                                tev2 = f"{tinfo['rel']}:{tline}" if tline else tinfo["rel"]
                                add_edge(cid, qid, rid, "reward_table_item", trid, tot, toid, tqty, tev2, "static_ok")
                        else:
                            add_edge(cid, qid, rid, "reward_table_missing", tid, "reward_table", tid, 1, rev, "unknown")

    # text links
    for lk in text_links:
        src = lk["source_id"]
        tgt = lk["target_id"]
        if src not in quests or tgt not in quests:
            add_edge(qchapter(src), src, src, "text_link_missing", tgt, "quest", tgt, 1,
                     f"instance/config/ftbquests/quests/lang/zh_cn.snbt:{lk['line']}", "unknown")
            continue
        rel = "cross_chapter_text_link" if qchapter(src) != qchapter(tgt) else "text_link"
        add_edge(qchapter(src), src, src, rel, tgt, "quest", tgt, 1,
                 f"instance/config/ftbquests/quests/lang/zh_cn.snbt:{lk['line']}", "static_ok")

    edge_rows.sort(key=lambda r: (r["chapter_id"], r["quest_id"], r["relation"], r["source_id"], r["target_id"],
                                  r["object_type"], r["object_id"], str(r["quantity"]), r["evidence"]))
    with open(out / "old_edges.csv", "w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, fieldnames=["chapter_id", "quest_id", "source_id", "relation", "target_id",
                                          "object_type", "object_id", "quantity", "evidence", "status"],
                           lineterminator="\n")
        w.writeheader()
        w.writerows(edge_rows)

    # ---- rewards.csv
    KEY_ITEM_PROPOSALS = {
        "minecraft:diamond_block": ("第三单·最后的嘱托完成后（新区域钻石矿）", "第三单完成奖励或后期（不得在首单前发放）"),
        "lensouls:lens_tier_1": ("开局双线汇合后（保留旧 02F914 位置，待新图）", "开局/阶段一入口（保留旧出处，待新节点表）"),
        "lensouls:lens_tier_2": ("阶段一完成证明", "阶段一完成证明（保留）"),
        "lensouls:lens_tier_3": ("阶段二完成证明", "阶段二完成证明（保留）"),
        "lensouls:lens_tier_4": ("阶段三完成证明", "阶段三完成证明（保留）"),
        "lensouls:photo_album": ("阶段三/商店", "阶段三完成证明或商店保留"),
        "lensouls:converter": ("开局可领取", "保留开局可领取"),
        "lensouls:soul_sever_ball": ("开局能力教学", "保留开局可领取"),
        "lensouls:ability_steal_ball": ("开局能力教学", "保留开局可领取"),
        "lensouls:wild_glimpse_ball": ("开局能力教学", "保留开局可领取"),
        "exposure:camera": ("开局（胶卷相机）", "保留旧合成/后续；首单用拍立得"),
        "exposure_polaroid:instant_camera": ("开局首单前", "老国王给予/首单前可取得"),
        "exposure_polaroid:instant_black_and_white_slide": ("开局首单耗材", "老国王补给/首单前可取得"),
        "exposure_expanded:hicap_black_and_white_film": ("开局首单耗材", "老国王补给/首单前可取得"),
        "hooked:diamond_hook": ("旧钩爪升级（旧路线）", "旧支线/引导保留；不得替代首单基础钩锁"),
        "lensouls:vital_strike_ball": ("阶段一", "阶段一完成证明保留"),
        "lensouls:temporal_recall_ball": ("阶段二", "阶段二完成证明保留"),
        "minecraft:nether_star": ("阶段一", "阶段一完成证明保留"),
        "minecraft:heart_of_the_sea": ("阶段二", "阶段二完成证明保留"),
        "twilightforest:uncrafting_table": ("阶段二", "阶段二完成证明保留"),
        "gytrinket:token": ("商店/阶段奖励", "保留（商店货币）"),
        "lensouls:experience_can": ("开局能力窃取/循环委托", "保留"),
        "minecraft:chainmail_chestplate": ("开局新手装备", "保留（不得给首单前提供钻石/钩锁）"),
        "minecraft:iron_pickaxe": ("开局新手装备", "保留（不得给首单前提供钻石/钩锁）"),
        "minecraft:iron_sword": ("开局新手装备", "保留（不得给首单前提供钻石/钩锁）"),
        "minecraft:bread": ("开局新手装备", "保留"),
        "minecraft:torch": ("开局新手装备", "保留"),
        "minecraft:oak_log": ("开局新手装备", "保留"),
        "sophisticatedbackpacks:netherite_backpack": ("开局新手装备", "保留"),
        "simple_enhancement:reflective_shield": ("开局新手装备", "保留"),
        "plumestweaks:teleport_len": ("开局随身洞天", "保留"),
        "plumestweaks:temp_respawn_point": ("开局随身洞天", "保留"),
        "plumestweaks:dimensional_rift": ("开局随身洞天", "保留"),
        "lensouls:heal_potion": ("开局补给", "保留"),
    }
    for k in list(KEY_ITEM_PROPOSALS):
        if k.startswith("exposure_expanded:"):
            pass
    KEY_QUEST_PROPOSALS = {
        "37E0EF9549A8D764": ("支线B交易开放后（旧魂停掉后）", "商店（改用支线B交易货币）"),
        "571DCF6A6B17D809": ("支线B交易开放后（旧魂停掉后）", "商店（改用支线B交易货币）"),
        "3CAC721BFF4F5038": ("支线B交易开放后（旧魂停掉后）", "商店（改用支线B交易货币）"),
        "074FF7740867410A": ("商店开放后", "商店（保留；奖励为饰品/头部栏位命令）"),
        "071CA657F08ED71D": ("阶段二完成证明后", "商店（保留）"),
        "6947E197C2C9C730": ("商店开放后", "商店（保留；补充胶卷渠道）"),
        "007F94E2AD7D771E": ("商店开放后", "商店（保留）"),
        "43064822598CDDF0": ("开局引导", "游玩须知（保留；会改全局 gamerule，需单独确认）"),
    }

    reward_rows = []
    for cid, info in chapter_info.items():
        for q in info["quests"]:
            qid = norm_id(q.get("id", ""))
            qline = info["line_of"].get(qid)
            for r in q.get("rewards", []) or []:
                rid = norm_id(r.get("id", ""))
                rline = info["line_of"].get(rid)
                ev = f"{info['rel']}:{rline}" if rline else (f"{info['rel']}:{qline}" if qline else info["rel"])
                for ot, oid, qty, extra in reward_objects(r):
                    if ot == "reward_table":
                        oid = table_hex(oid)
                    # scope
                    scope = "personal"
                    if r.get("team"):
                        scope = "team"
                    if ot == "command":
                        if "gamerule" in oid or "@a" in oid:
                            scope = "world"
                    if ot == "reward_table" and oid in tables:
                        for tot, toid, tqty, tr in table_entries(tables[oid]["data"]):
                            if tot == "command" and ("gamerule" in toid or "@a" in toid):
                                scope = "world"
                    # mapping
                    first_need = "unknown"
                    proposed = "unknown"
                    status = "unknown"
                    if ot == "item" and oid in KEY_ITEM_PROPOSALS:
                        first_need, proposed = KEY_ITEM_PROPOSALS[oid]
                        status = "proposed"
                    elif ot == "reward_table" and qid in KEY_QUEST_PROPOSALS:
                        first_need, proposed = KEY_QUEST_PROPOSALS[qid]
                        status = "proposed"
                    elif ot == "command" and "curios add photograph" in oid:
                        first_need, proposed = ("旧沿路永久照片栏位", "保留旧沿路 1+1+1+3+3 的去重发放")
                        status = "proposed"
                    elif ot == "item" and oid.startswith("exposure_expanded:"):
                        first_need, proposed = ("阶段奖励/可选", "保留")
                        status = "proposed"
                    elif ot == "item" and oid.startswith("paraglider:"):
                        first_need, proposed = ("开局/支线", "保留")
                        status = "proposed"
                    old_source = f"quest:{qid}" + (f"({qtitle(qid)})" if qtitle(qid) else "")
                    reward_rows.append({
                        "quest_id": qid, "reward_id": rid, "object_id": oid, "quantity": qty,
                        "scope": scope, "first_need": first_need, "old_source": old_source,
                        "proposed_destination": proposed, "evidence": ev, "status": status,
                    })

    reward_rows.sort(key=lambda r: (r["quest_id"], r["reward_id"], r["object_id"]))
    with open(out / "rewards.csv", "w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, fieldnames=["quest_id", "reward_id", "object_id", "quantity", "scope",
                                          "first_need", "old_source", "proposed_destination", "evidence", "status"],
                           lineterminator="\n")
        w.writeheader()
        w.writerows(reward_rows)

    # ---- new route nodes (GPT nodes.csv, if present)
    nodes_path = repo / "docs/流程改写/GPT/nodes.csv"
    node_rows = []
    nodes = {}
    node_line = {}
    if nodes_path.exists():
        with open(nodes_path, encoding="utf-8-sig", newline="") as nf:
            node_rows = list(csv.DictReader(nf))
        for idx, nr in enumerate(node_rows, 2):
            nid = nr.get("node_id", "")
            nodes[nid] = nr
            node_line[nid] = idx
    for role, path, rel in [
        ("new_graph_nodes", nodes_path, "docs/流程改写/GPT/nodes.csv"),
        ("new_graph_contract", repo / "docs/流程改写/GPT/首单契约.md", "docs/流程改写/GPT/首单契约.md"),
        ("new_graph_pending", repo / "docs/流程改写/GPT/待决项.md", "docs/流程改写/GPT/待决项.md"),
        ("gemini_first_sift", repo / "docs/流程改写/Gemini/首单与Sift.md", "docs/流程改写/Gemini/首单与Sift.md"),
        ("gemini_entrances", repo / "docs/流程改写/Gemini/entrances.csv", "docs/流程改写/Gemini/entrances.csv"),
    ]:
        if path.exists():
            input_files.append({"role": role, "path": rel, "bytes": path.stat().st_size, "sha256": sha256_file(path)})
    node_reach = {}
    node_disable_checks = 0
    node_disable_failures = 0
    node_combo_count = 0
    node_active_count = 0
    if nodes:
        base_active = {nid for nid, nr in nodes.items() if nr.get("kind") in ("主线", "战内", "任选")}
        groups = [("terra.worm", "terra.brain"), ("terra.wall", "terra.mountain"),
                  ("decay.sylvaneth", "decay.mirror")]
        import itertools
        for picks in itertools.product(*groups):
            active = set(base_active)
            for g in groups:
                for x in g:
                    if x not in picks:
                        active.discard(x)
            reach = node_closure(active, nodes)
            node_combo_count += 1
            node_active_count = len(active)
            node_reach[tuple(picks)] = {
                "active": len(active), "reached": len(reach),
                "final_end": "final.end" in reach,
            }
            for nid in sorted(reach):
                trial = set(active)
                trial.discard(nid)
                node_disable_checks += 1
                if "final.end" in node_closure(trial, nodes):
                    node_disable_failures += 1

    # ---- cases.csv
    cases = []
    def add_case(cid, station, initial, actions, allow, deny, reward, evidence, status="未测（新图静态；无运行时）"):
        cases.append({
            "case_id": cid, "station": station, "initial_state": initial, "actions": actions,
            "expected_allow": allow, "expected_deny": deny, "expected_reward": reward,
            "evidence": evidence, "status": status,
        })

    gates = [
        ("首单", "未交首单", "基础钩锁", "docs/流程改写/验收表.md:31; docs/流程改写执行方案.md:9"),
        ("委托1", "未完成委托1", "委托2", "docs/流程改写/验收表.md:42"),
        ("委托2", "未完成委托2", "委托3", "docs/流程改写/验收表.md:42"),
        ("委托3", "未完成委托3", "钻石矿/循环委托", "docs/流程改写/验收表.md:42-43"),
        ("阶段一", "未进 Sift", "王冠/史莱姆王", "docs/流程改写/验收表.md:54"),
        ("阶段一", "未胜史莱姆王", "次元锤/前哨", "docs/流程改写/验收表.md:54; docs/流程改写执行方案.md:77"),
        ("阶段一", "未领次元锤", "前哨", "docs/流程改写/验收表.md:54; docs/流程改写执行方案.md:77"),
        ("阶段二", "双守卫缺一", "荒原", "docs/流程改写/验收表.md:59"),
        ("阶段二", "荒原三战缺一", "阿撒泻勒", "docs/流程改写/验收表.md:60"),
        ("阶段二", "未胜阿撒泻勒", "派蒙", "docs/流程改写/验收表.md:60"),
        ("阶段二", "派蒙未最终形态", "克眼", "docs/流程改写/验收表.md:61"),
        ("阶段二", "未胜克眼", "吞噬怪/克脑", "docs/流程改写/验收表.md:65"),
        ("阶段二", "吞噬怪/克脑整组缺", "血肉墙/血肉山", "docs/流程改写/验收表.md:65"),
        ("阶段二", "血肉墙/血肉山整组缺", "阶段三", "docs/流程改写/验收表.md:65"),
        ("阶段三", "未胜监守者", "深渊之心/幽邃", "docs/流程改写/验收表.md:70"),
        ("阶段三", "无深渊之心", "幽邃黑暗", "docs/流程改写/验收表.md:70"),
        ("阶段三", "未进幽邃黑暗", "雷霆之塔", "docs/流程改写/验收表.md:70"),
        ("阶段三", "伏特风暴元素/Deviser 缺一", "后续", "docs/流程改写/验收表.md:70"),
        ("阶段三", "未胜 The Decay", "Sylvaneth/Mirror of Rancor", "docs/流程改写/验收表.md:71"),
        ("阶段三", "Sylvaneth/Mirror of Rancor 整组缺", "Luna", "docs/流程改写/验收表.md:71"),
        ("阶段三", "未胜 Luna", "Black", "docs/流程改写/验收表.md:71"),
        ("阶段三", "Black 未最终胜", "末地", "docs/流程改写/验收表.md:71"),
        ("末地", "未胜末影龙", "神明吞噬者/湮灭猎影", "docs/流程改写/验收表.md:76"),
        ("末地", "神明吞噬者/湮灭猎影缺一", "湮灭构造体", "docs/流程改写/验收表.md:76"),
        ("末地", "未胜湮灭构造体", "心魔", "docs/流程改写/验收表.md:77"),
        ("末地", "未胜心魔", "最终战", "docs/流程改写/验收表.md:77"),
        ("终焉", "最终战未第五阶段真胜", "终焉", "docs/流程改写/验收表.md:77"),
    ]
    for i, (station, missing, nxt, ev) in enumerate(gates, 1):
        add_case(f"C{i:02d}", station,
                 f"前置已满足，仅缺：{missing}",
                 f"尝试开启：{nxt}",
                 "无",
                 f"{nxt} 不开放",
                 "无",
                 ev)

    special = [
        ("首单", "新生存档；无钻石/钩锁/后续维度物品；未交任何委托",
         "找到普通国王→主手拍立得潜行右键接单→主世界露天地表拍鸡或羊→持单张记录片潜行右键交片1次→工作台合成木钩锁",
         "接单|交片|基础钩锁合成", "进阶钩锁|钻石矿|循环委托", "拍立得+耗材；基础钩锁解锁；仅扣1张合格片",
         "docs/流程改写/GPT/nodes.csv:4-8; docs/流程改写/GPT/首单契约.md:7; docs/流程改写/验收表.md:29-31"),
        ("首单", "已接委托1，持拍立得+耗材",
         "空目标/错能力(胶卷调查)/牛马猪或僵尸等非鸡羊目标/仅人站结构未拍目标/坏标签/改显示名→交片",
         "无", "交片成功|扣片|解锁", "零扣除",
         "docs/流程改写/GPT/nodes.csv:6; docs/流程改写/GPT/首单契约.md:30; docs/流程改写/验收表.md:25,31"),
        ("首单", "未取得拍立得或耗材耗尽", "拍摄/交片", "无", "出片|交片", "无",
         "docs/流程改写执行方案.md:9; docs/流程改写/验收表.md:29"),
        ("首单", "首单已交", "双击/重放/断线重连/背包满后重试",
         "首次成功一次", "重复发奖|重复扣片", "首次一次；恢复后不重扣重发",
         "docs/流程改写/验收表.md:31"),
        ("首单", "新档未交首单，旧主线仍显示下矿时间/伤害不对",
         "打开旧引导；尝试按旧要求交钻石/升级宝珠",
         "老国王路径可达", "旧引导把钻石/钩爪设为前置", "无",
         "instance/config/ftbquests/quests/chapters/39a3ef1816dd2d63.snbt:176,3897; docs/流程改写执行方案.md:9,40"),
        ("首单", "甲已交首单，乙未交", "乙尝试合成基础钩锁",
         "甲可合", "乙可合|乙继承甲进度", "乙零变化", "docs/流程改写执行方案.md:9; docs/流程改写/验收表.md:31"),
        ("首单", "首单已交", "尝试进阶钩锁/钻石矿/循环委托",
         "基础钩锁", "进阶钩锁|钻石矿|循环委托", "仅基础钩锁", "docs/流程改写/验收表.md:42"),
        ("首单", "新档未交首单", "走旧 4BD631 末影钩爪/29D294 相机领取",
         "相机可按新入口取得", "旧钩爪链替代首单|旧相机分支绕过首单", "无",
         "instance/config/ftbquests/quests/chapters/39a3ef1816dd2d63.snbt:3066,3996; docs/流程改写执行方案.md:9"),
        ("首单", "老国王未生成/死亡/交互冲突", "尝试接单",
         "可达补救入口", "卡死无补救", "无", "docs/流程改写/验收表.md:29"),
        ("首单", "首单已交", "重登/重载", "结论保持", "需重交|进度丢失", "无重复",
         "docs/流程改写执行方案.md:9"),
        ("能力窃取", "新档，持拍立得", "能力窃取拍鸡或羊", "成功窃取事件",
         "普通观察/失败快门/重复打印/背包已有照片", "扩容+1（实际值按代码）",
         "docs/长期规划细化清单.md:42-48; docs/流程改写/验收表.md:25"),
        ("能力窃取", "新档，持拍立得", "能力窃取拍牛或马", "成功窃取事件",
         "普通观察/失败快门/重复打印/背包已有照片", "再生/抗击退 或 移速/跳跃",
         "docs/长期规划细化清单.md:42-48; docs/流程改写/验收表.md:25"),
        ("能力窃取", "新档，持拍立得", "能力窃取拍僵尸/骷髅/苦力怕", "成功窃取事件",
         "普通观察/失败快门/重复打印/背包已有照片", "强效果+负面/套装引导",
         "docs/长期规划细化清单.md:42-48; docs/流程改写/验收表.md:25"),
        ("能力窃取", "新档，持拍立得", "普通观察/失败快门/重复打印/背包已有照片",
         "无", "窃取事件", "无", "docs/流程改写/验收表.md:25"),
        ("能力窃取", "佩戴照片饰品", "佩戴/摘下", "临时栏位+1", "永久栏位+1|暗改数值", "无",
         "docs/流程改写/验收表.md:25; docs/流程改写执行方案.md:38"),
        ("三单", "新档", "委托1→2→3", "基础钩锁→进阶钩锁→钻石矿+循环",
         "跳序|提前后项", "固定", "docs/流程改写/验收表.md:42"),
        ("三单", "委托3未完成", "新区域找钻石矿", "无", "钻石矿生成", "无", "docs/流程改写/验收表.md:43"),
        ("三单", "委托3完成", "新区域找钻石矿", "新区域生成", "已生成区块补矿", "钻石矿",
         "docs/流程改写/验收表.md:43"),
        ("三单", "委托3完成", "领取循环委托/换轮", "本玩家循环", "他人循环|跳关", "按轮次",
         "docs/流程改写/验收表.md:42"),
        ("三单", "甲交委托3，乙未交", "甲/乙分别找矿", "甲可开世界矿标记", "乙个人配方/委托继承", "世界矿开放",
         "docs/流程改写/验收表.md:43"),
        ("旧八战", "完成开局双线汇合", "跳过 8 旧 boss、深板岩之末、石之心、旧锤",
         "进入 Sift/史莱姆王→次元锤→前哨", "旧八战成为主线前置", "无旧材料",
         "docs/流程改写/验收表.md:55; docs/流程改写执行方案.md:40"),
        ("旧八战", "有旧锤但未完成 Sift+史莱姆王", "尝试开前哨", "无", "前哨", "无",
         "docs/流程改写/验收表.md:54; docs/流程改写执行方案.md:77"),
        ("旧八战", "无石之心", "尝试深板岩/阶段1旧证明", "旧支线可玩", "主线要求石之心", "无",
         "docs/流程改写执行方案.md:40; docs/流程改写/验收表.md:55"),
        ("旧八战", "旧配方仍在", "合成石之心/次元锤", "旧支线可合成", "旧配方承担主线放行", "无",
         "instance/kubejs/server_scripts/recipes.js:456,469; docs/流程改写执行方案.md:40"),
        ("阶段一", "进 Sift，未集材料", "尝试旧祭坛配方", "旧配方仅旧材料", "用主世界材料提前召唤", "无",
         "instance/mods/[汇流来世] ConfluenceOtherworld-1.2.15-1.21.1-NeoForge.jar!data/confluence/recipe/altar/slime_crown.json; docs/流程改写/验收表.md:54"),
        ("阶段一", "Sift 已进，王冠已合", "主世界召唤/重复召唤", "Sift 召唤", "主世界召唤/重复奖励", "史莱姆王掉落",
         "docs/流程改写/验收表.md:53-54"),
        ("阶段一", "史莱姆王已胜", "领取次元锤", "领一次", "未胜领取|遗失不可补", "次元锤",
         "docs/流程改写/验收表.md:54; docs/流程改写执行方案.md:77"),
        ("阶段二", "双胜", "进入荒原", "荒原", "白送放射焰/碎片", "放射焰/现场门户",
         "docs/流程改写/验收表.md:59"),
        ("阶段二", "三战齐", "找阿撒泻勒", "阿撒泻勒", "重复同一只充数", "无",
         "docs/流程改写/验收表.md:60"),
        ("阶段二", "派蒙最终形态胜", "开克眼", "克眼", "仅转阶段即开", "无", "docs/流程改写/验收表.md:61"),
        ("阶段二", "fallen_caldera", "进入/离开", "往返", "被困/回程丢失", "无", "docs/流程改写/验收表.md:61"),
        ("阶段二", "克眼胜，仅吞噬怪", "尝试墙/山", "墙/山", "需要两者", "无", "docs/流程改写/验收表.md:65"),
        ("阶段二", "克眼胜，仅克脑", "尝试墙/山", "墙/山", "需要两者", "无", "docs/流程改写/验收表.md:65"),
        ("阶段二", "吞/脑胜，仅血肉墙", "进入阶段三", "阶段三", "需要两者", "无", "docs/流程改写/验收表.md:65"),
        ("阶段二", "吞/脑胜，仅血肉山", "进入阶段三", "阶段三", "需要两者", "无", "docs/流程改写/验收表.md:65"),
        ("阶段二", "克眼/吞脑/墙山完成", "跳过蜂王/骷髅王/独眼巨鹿/肉后/旧灾变五战",
         "阶段三", "可选成为硬依赖", "无", "docs/流程改写/验收表.md:66"),
        ("阶段三", "幽邃已进，仅胜 Deviser", "尝试后续", "无", "后续", "无", "docs/流程改写/验收表.md:70"),
        ("阶段三", "仅胜伏特风暴元素", "尝试后续", "无", "后续", "无", "docs/流程改写/验收表.md:70"),
        ("阶段三", "两战齐", "继续 Blackey", "Blackey", "地表捷径/无基座空间", "无", "docs/流程改写/验收表.md:70"),
        ("阶段三", "The Decay 胜，仅 Sylvaneth", "尝试 Luna", "Luna", "需要两者", "无", "docs/流程改写/验收表.md:71"),
        ("阶段三", "The Decay 胜，仅 Mirror of Rancor", "尝试 Luna", "Luna", "需要两者", "无", "docs/流程改写/验收表.md:71"),
        ("阶段三", "The Decay 胜，Sylvaneth/Mirror 均未胜", "尝试 Luna", "无", "Luna", "无", "docs/流程改写/验收表.md:71"),
        ("阶段三", "Black 最终形态胜", "触发首次末地事件", "末地", "重复触发/旧档循环", "首次末地事件一次",
         "docs/流程改写/验收表.md:71"),
        ("末地", "Black 胜，末影龙胜", "神吞→猎影→构造体", "构造体", "缺一", "无", "docs/流程改写/验收表.md:76"),
        ("末地", "Black 胜，末影龙胜", "猎影→神吞→构造体", "构造体", "缺一", "无", "docs/流程改写/验收表.md:76"),
        ("末地", "龙+神吞+猎影", "用眼之水晶等旧激活物绕行", "无", "构造体绕过", "无", "docs/流程改写/验收表.md:76"),
        ("末地", "龙+神吞+猎影，跳过紫颂遣使/潜影拟态者/末影守卫", "进构造体",
         "构造体", "可选成为硬依赖", "无", "docs/流程改写/验收表.md:76"),
        ("末地", "最终战进行到第4阶段/转场", "观察是否结算终焉", "无", "终焉结算", "无", "docs/流程改写/验收表.md:77"),
        ("末地", "第五阶段真胜", "结算", "终焉", "转场/实体移除/清场误发", "终焉", "docs/流程改写/验收表.md:77"),
        ("终焉", "主线完成，支线A/B、旧八战、石之心、旧锤、商店、可选boss、旧魂全部跳过",
         "从终焉倒推", "终焉可达", "任何支线成为硬前置", "终焉",
         "docs/流程改写/验收表.md:89-90; docs/流程改写/验收表.md:85"),
        ("支线A", "主线", "跳过A", "主线", "A成为硬前置", "无", "docs/流程改写/验收表.md:47,85"),
        ("支线B", "主线", "跳过B", "主线", "B/拓印成为硬前置", "无", "docs/流程改写/验收表.md:85"),
        ("支线B", "新档", "切换虚影", "出生可用", "需先完成B", "无", "docs/流程改写/验收表.md:83"),
        ("复制之魂", "200+ HP 怪/守门人", "击杀", "无常规复制之魂掉落", "旧魂掉落", "无",
         "docs/流程改写/验收表.md:85; repo/src/main/java/com/plumejade/lensouls/handler/CopySoulDropHandler.java:33,59; repo/src/main/java/com/plumejade/lensouls/mixin/compat/GatekeeperSoulDropMixin.java:50-53"),
        ("复制之魂", "旧魂停掉", "使用复制配方/诅咒/滤镜/商店", "B交易替代", "旧魂仍被必需", "无",
         "docs/流程改写/验收表.md:85; docs/流程改写执行方案.md:43"),
        ("旧档", "旧档有阶段证明/旧魂/永久栏位", "预览迁移/再执行/重启",
         "保留旧物品/权益", "误判新Boss已杀/重复发奖", "按映射",
         "docs/流程改写/验收表.md:90"),
        ("四档摄魂", "旧档四档", "核对来源/去向", "四档保留", "旧8战独占/缺失", "阶段对应",
         "docs/流程改写/验收表.md:90"),
        ("永久栏位", "旧档已领 1+1+1+3+3", "核对", "9 个照片永久栏位保留", "额外送/重复发", "9",
         "docs/流程改写/验收表.md:90; docs/流程改写执行方案.md:38"),
        ("商店", "旧魂停掉", "使用 40/2/1 旧魂任务", "商店改用新交易货币", "旧魂仍是唯一货币", "无",
         "instance/config/ftbquests/quests/chapters/3f8afc959ba37b48.snbt:127,173,217; docs/流程改写/验收表.md:85"),
        ("游玩须知", "旧魂停掉", "查看 26805D89F7C0632B 的复制之魂条目", "改为新交易物/说明", "旧魂任务仍要求旧魂", "无",
         "instance/config/ftbquests/quests/chapters/5b3ccef0023d1d1c.snbt:595; docs/流程改写执行方案.md:43"),
        ("世界矿", "甲交第三单后重启", "新区域找矿", "标记保留", "旧区块补矿|乙个人继承", "新区域矿",
         "docs/流程改写/验收表.md:43"),
        ("旧档", "旧阶段证明", "直接开新阶段", "仅作映射线索", "推定新Boss已杀", "无",
         "docs/流程改写执行方案.md:49; docs/流程改写/验收表.md:90"),
        ("首单", "找到废弃村骷髅王或普通国王低声望", "主手拍立得潜行右键出示",
         "普通国王高声望按原对话接单", "骷髅王/低声望原拒绝分支被摄影手势绕过", "无",
         "docs/流程改写/GPT/首单契约.md:19-20"),
        ("首单", "首单已交，木钩锁权限开启", "工作台/背包2x2/超越维度终端/自动合成器分别取件",
         "工作台按个人权限取件；权限外机器按获批口径", "未交片玩家|终端陈旧结果|自动合成器绕过", "木钩锁",
         "docs/流程改写/GPT/首单契约.md:48-50"),
        ("首单", "新档，旧游玩须知根 checkmark 仍可点", "领取 4C905522AAAAA6B6 奖励 hooked:diamond_hook",
         "新图应在第二单后才发", "首单前领取钻石钩|旧领取者被删物", "无",
         "instance/config/ftbquests/quests/chapters/5b3ccef0023d1d1c.snbt:242,252,362; docs/流程改写/GPT/待决项.md:10"),
        ("首单", "两人各自领取预填 camera_id 的拍立得", "分别拍摄并交片",
         "各自实物/实际 camera_id 独立核验", "用相同预填值推定实际发放相同|用显示名作唯一证据", "无",
         "docs/流程改写/GPT/首单契约.md:17,35"),
        ("首单", "已接首单，持多张待交记录片", "国王验收扣一张",
         "仅扣1张，其他照片保留", "拆相册|自动拆照片堆|扫整背包或维度网络", "无",
         "docs/流程改写/GPT/首单契约.md:31"),
        ("首单", "首单已交，FTB 离线或队伍变动", "重登/换队/重载",
         "个人配方权由服务端事实派生", "FTB 勾选或队友领奖代开|离线撤销配方", "无",
         "docs/流程改写/GPT/首单契约.md:32,51"),
    ]
    for j, (station, initial, actions, allow, deny, reward, ev) in enumerate(special, 1):
        cid = f"C{len(gates) + j:02d}"
        add_case(cid, station, initial, actions, allow, deny, reward, ev)

    # 新图固定组合下，81 个生效节点逐一缺失（终焉不可达）
    if nodes:
        fixed_picks = {"terra.worm", "terra.wall", "decay.sylvaneth"}
        fixed_active = {nid for nid, nr in nodes.items() if nr.get("kind") in ("主线", "战内", "任选")}
        for g in (("terra.worm", "terra.brain"), ("terra.wall", "terra.mountain"),
                  ("decay.sylvaneth", "decay.mirror")):
            for x in g:
                if x not in fixed_picks:
                    fixed_active.discard(x)
        fixed_reach = node_closure(fixed_active, nodes)
        for i, nid in enumerate(sorted(fixed_reach), 1):
            nr = nodes[nid]
            add_case(f"N{i:03d}", f"新图批{nr.get('batch','?')}/{nr.get('kind','?')}",
                     f"固定组合（世界吞噬怪/血肉墙/Sylvaneth；龙→神吞→猎影）；仅缺 {nid} {nr.get('title','')}",
                     "推进到终焉", "无", "终焉不可达（该节点是固定组合的必经节点）", "无",
                     f"docs/流程改写/GPT/nodes.csv:{node_line.get(nid,'')}",
                     "未测（新图静态；无运行时）")

        # 三组任选 × 末地双顺序：16 条顺序标记路径
        combo_groups = (("terra.worm", "terra.brain"), ("terra.wall", "terra.mountain"),
                        ("decay.sylvaneth", "decay.mirror"))
        end_orders = (("end.devourer", "end.hunter"), ("end.hunter", "end.devourer"))
        import itertools
        for ci, (picks, order) in enumerate(itertools.product(itertools.product(*combo_groups), end_orders), 1):
            add_case(f"K{ci:02d}", "新图/任选组合",
                     "任选：" + " / ".join(picks) + "；其余前置满足",
                     "只击败所选节点；末影龙后依次 " + " → ".join(order) + " → end.construct → final.end",
                     "终焉可达", "未选替代节点不应阻挡；未选替代不得被当成已击败", "终焉",
                     "docs/流程改写/GPT/nodes.csv:65,68,78,83-85,92",
                     "未测（新图静态；无运行时）")

    cases.sort(key=lambda r: r["case_id"])
    with open(out / "cases.csv", "w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, fieldnames=["case_id", "station", "initial_state", "actions",
                                          "expected_allow", "expected_deny", "expected_reward",
                                          "evidence", "status"], lineterminator="\n")
        w.writeheader()
        w.writerows(cases)

    # ---- summary
    def count_by(rows, key):
        c = Counter(r[key] for r in rows)
        return dict(sorted(c.items()))

    copy_soul_java_hits = []
    for jf in [
        "src/main/java/com/plumejade/lensouls/handler/CopySoulDropHandler.java",
        "src/main/java/com/plumejade/lensouls/mixin/compat/GatekeeperSoulDropMixin.java",
        "src/main/java/com/plumejade/lensouls/config/CopySoulFilter.java",
        "src/main/java/com/plumejade/lensouls/recipe/CopySoulRecipe.java",
        "src/main/java/com/plumejade/lensouls/item/CopySoulItem.java",
        "src/main/java/com/plumejade/lensouls/handler/CopySoulSealHandler.java",
        "src/main/java/com/plumejade/lensouls/handler/curse/ZeroforgeCurse.java",
        "src/main/java/com/plumejade/lensouls/damage/FilterDamageHandler.java",
        "src/main/java/com/plumejade/lensouls/mixin/ResultSlotMixin.java",
        "src/main/java/com/plumejade/lensouls/reinforce/BeyondDimensionsCompat.java",
    ]:
        p = repo / jf
        if not p.exists():
            continue
        for i, line in enumerate(p.read_text(encoding="utf-8", errors="ignore").splitlines(), 1):
            if re.search(r"copy_soul|CopySoul|COPY_SOUL", line):
                copy_soul_java_hits.append({"path": "repo/" + jf, "line": i, "text": line.strip()[:160]})

    summary = {
        "batch": "0",
        "auditor": "DeepSeek",
        "instance_root": str(inst),
        "repo_root": str(repo),
        "chapter_files": len(chapter_info),
        "active_chapters": sum(1 for x in chapter_stats if x["quests"] > 0),
        "chapter_stats": chapter_stats,
        "total_quests": len(quests),
        "total_tasks": total_tasks,
        "total_rewards": total_rewards,
        "unique_quest_ids": len([k for k, v in quest_ids.items() if v == 1]),
        "duplicate_quest_ids": [k for k, v in quest_ids.items() if v > 1],
        "duplicate_task_ids": [k for k, v in task_ids.items() if v > 1],
        "duplicate_reward_ids": [k for k, v in reward_ids.items() if v > 1],
        "task_types": dict(sorted(Counter(s(t.get("type", "")) for rec in quests.values() for t in rec["quest"].get("tasks", []) or []).items())),
        "reward_types": dict(sorted(Counter(s(r.get("type", "")) for rec in quests.values() for r in rec["quest"].get("rewards", []) or []).items())),
        "dependencies_internal": len(dep_internal),
        "dependencies_cross_chapter": len(dep_cross),
        "dependencies_missing": len(dep_missing),
        "cross_chapter_dependencies": [{"chapter_id": c, "quest_id": q, "prerequisite": d} for c, q, d in dep_cross],
        "text_links_total": len(text_links),
        "text_links_cross_chapter": sum(1 for x in text_links if x["target_exists"] and qchapter(x["source_id"]) != qchapter(x["target_id"])),
        "text_links_same_chapter": sum(1 for x in text_links if x["target_exists"] and qchapter(x["source_id"]) == qchapter(x["target_id"])),
        "text_links_missing_target": sum(1 for x in text_links if not x["target_exists"]),
        "quest_links_chapter_level": sum(len(ch.get("quest_links", []) or []) for ch in chapters.values()),
        "cycles": len(cycles),
        "mainline_chapters": mainline_cids,
        "mainline_quests": len(mainline_qids),
        "mainline_non_ancestors": len([q for q in mainline_qids if q not in term_incl]),
        "terminal_task_ids": terminal_tasks,
        "terminal_quests": terminal_quests,
        "terminal_ancestors_strict": len(term_strict),
        "terminal_ancestors_inclusive": len(term_incl),
        "terminal_ancestor_ids": sorted(term_strict),
        "mainline_non_ancestor_ids": sorted([q for q in mainline_qids if q not in term_incl]),
        "history_comparison": {
            "mainline_141": len(mainline_qids) == 141,
            "terminal_62_inclusive": len(term_incl) == 62,
            "terminal_61_strict": len(term_strict) == 61,
            "note": "141 为主线章任务数；62 为终焉任务自身+61 个严格祖先；严格祖先为 61。",
        },
        "old_eight": [{"quest_id": q, "entity": e, "title": qtitle(q), "is_terminal_ancestor": q in term_incl} for q, e in old8],
        "old_optional_boss": {"quest_id": "62A638DEFBA0A1D4", "title": qtitle("62A638DEFBA0A1D4"), "is_terminal_ancestor": "62A638DEFBA0A1D4" in term_incl},
        "stage_proofs": [{"quest_id": q, "title": qtitle(q), "is_terminal_ancestor": q in term_incl} for q in stage_proofs],
        "lens_tier_sources": sorted(lens_tier_sources, key=lambda x: (x["quest_id"], x["object_id"])),
        "photo_slot_commands": sorted(photo_slots, key=lambda x: (x["quest_id"], x["command"])),
        "photo_slot_total": sum(x["count"] for x in photo_slots),
        "copy_soul_ftb_refs": sorted(ftb_copy_soul_refs, key=lambda x: (x["chapter_id"], x["quest_id"], x["kind"])),
        "copy_soul_ftb_chapters": sorted(set(x["chapter_id"] for x in ftb_copy_soul_refs)),
        "copy_soul_shop_refs": shop_copy_soul,
        "copy_soul_guide_refs": guide_copy_soul,
        "copy_soul_java_hits": copy_soul_java_hits,
        "copy_soul_drop": {
            "threshold": "max_health >= 200 or boss_entities/bosses.json",
            "count": "5 + random.nextInt(16) => 5..20",
            "multiplier": "Timecore curse reversal => x1.5",
            "filters": {"drop_whitelist": ["all"], "drop_blacklist": [], "copy_whitelist": ["all"],
                        "copy_blacklist_entries": len(json.loads((inst / "global_packs/required_data/photo_wanderer/data/lensouls/copysoul_filter/copy_blacklist.json").read_text(encoding="utf-8-sig")))},
            "paths": ["repo/src/main/java/com/plumejade/lensouls/handler/CopySoulDropHandler.java:27-63",
                      "repo/src/main/java/com/plumejade/lensouls/mixin/compat/GatekeeperSoulDropMixin.java:30-58"],
        },
        "jar_hits": {k: sorted(v, key=lambda x: (x["path"], x["line"] or 0)) for k, v in sorted(jar_hits.items())},
        "text_hits": {k: sorted(v, key=lambda x: (x["path"], x["line"] or 0)) for k, v in sorted(text_hits.items())},
        "nested_jar_count": len(nested_jars),
        "nested_jars": sorted(nested_jars, key=lambda x: (x["outer"], x["inner"])),
        "dynamic_scripts": dynamic_scripts,
        "id_drift": id_drift,
        "edge_counts": {"total": len(edge_rows), "by_relation": count_by(edge_rows, "relation"), "by_status": count_by(edge_rows, "status")},
        "reward_counts": {"total": len(reward_rows), "by_scope": count_by(reward_rows, "scope"), "by_status": count_by(reward_rows, "status")},
        "case_counts": {"total": len(cases), "by_station": count_by(cases, "station")},
        "new_graph": {
            "gpt_nodes_csv_present": nodes_path.exists(),
            "path": "docs/流程改写/GPT/nodes.csv" if nodes_path.exists() else "",
            "sha256": sha256_file(nodes_path) if nodes_path.exists() else "",
            "rows": len(node_rows),
            "columns": list(node_rows[0].keys()) if node_rows else [],
            "status_counts": dict(sorted(Counter(r.get("status", "") for r in node_rows).items())),
            "kind_counts": dict(sorted(Counter(r.get("kind", "") for r in node_rows).items())),
            "batch_counts": dict(sorted(Counter(r.get("batch", "") for r in node_rows).items())),
            "reachability": {
                "active_kinds": ["主线", "战内", "任选"],
                "choice_groups": [["terra.worm", "terra.brain"], ["terra.wall", "terra.mountain"],
                                  ["decay.sylvaneth", "decay.mirror"]],
                "distinct_choice_combos": node_combo_count,
                "order_labelled_combos": node_combo_count * 2,
                "active_nodes_per_combo": node_active_count,
                "final_end_reached_in_all_combos": all(v["final_end"] for v in node_reach.values()) if node_reach else False,
                "node_disable_checks": node_disable_checks,
                "node_disable_failures": node_disable_failures,
                "order_note": "末影龙后神吞/猎影的两种先后不改变节点集合；16 = 8 种三组任选 × 2 种先后。",
                "combo_details": [{"picks": list(k), **v} for k, v in sorted(node_reach.items())],
            },
            "note": "新图已到；本批只做静态依赖演算，未验证实现/运行时；cases 仍全部未测。",
        },
    }

    # ---- inputs.json
    def git_out(*args):
        try:
            r = subprocess.run(["git", "-c", "core.quotepath=false", "-C", str(repo)] + list(args),
                               capture_output=True, text=True, encoding="utf-8", errors="replace")
            return r.stdout.strip()
        except Exception:
            return ""
    status_lines = []
    for line in git_out("status", "--porcelain=v1", "--untracked-files=all").splitlines():
        if "docs/流程改写/DeepSeek" in line:
            continue
        status_lines.append(line)
    status_lines.sort()

    inputs = {
        "batch": "0",
        "auditor": "DeepSeek",
        "root": str(root),
        "repo": str(repo),
        "instance": str(inst),
        "rerun_command": "python docs/流程改写/DeepSeek/scan.py --root E:/volans/Documents/GitHub/lensouls --out docs/流程改写/DeepSeek",
        "script": {"path": "docs/流程改写/DeepSeek/scan.py", "sha256": sha256_file(Path(__file__))},
        "git": {
            "head": git_out("rev-parse", "HEAD"),
            "status_porcelain_filtered": status_lines,
            "diff_stat": git_out("diff", "--stat"),
            "mod_version": next((l.split("=", 1)[1].strip() for l in (repo / "gradle.properties").read_text(encoding="utf-8", errors="ignore").splitlines() if l.startswith("mod_version=")), ""),
        },
        "files": sorted(input_files, key=lambda x: (x["role"], x["path"])),
        "mods_count": len(mods),
        "key_jars": [f"instance/mods/{p.name}" for p in sorted(key_jars, key=lambda p: p.name)],
        "nested_jars": sorted(nested_jars, key=lambda x: (x["outer"], x["inner"])),
        "unread": [
            "未逐项反汇编 240 个 mod jar；只对关键 jar 的 recipe/loot/advancement/tags JSON 与嵌套 jar 做文本扫描。",
            "未启动游戏、未读取存档、未验证运行时注册表与 KubeJS 动态结果。",
            "已读取 GPT/nodes.csv，做静态依赖演算；未验证新图实现、运行时或游戏内路径。",
            "已读取 GPT/首单契约.md、待决项.md 与 Gemini/首单与Sift.md、entrances.csv；未逐行复核其全部外部证据。",
            "未读取实例 logs/latest.log 与 debug.log；本批为静态审计。",
            "未验证 FTB 任务实际取物范围（plumes_ftb_compat 的运行时容器桥接）。",
        ],
        "notes": [
            "证据路径前缀：instance/ = 实例根；repo/ = 主仓根；jar 内路径用 ! 分隔。",
            "old_edges 的 dependency 行：source_id=前置任务，target_id=依赖它的任务，quest_id=后者。",
            "old_edges 的 task/reward 行：source_id=quest_id，target_id=task/reward id。",
            "old_edges 的 text_link 行：source_id=含链接文本的任务，target_id=被链接任务。",
            "rewards.csv 只列顶层奖励；random/choice 的展开条目在 old_edges 的 reward_table_item 行。",
        ],
    }
    (out / "inputs.json").write_text(json.dumps(inputs, ensure_ascii=False, indent=2), encoding="utf-8")
    (out / "summary.json").write_text(json.dumps(summary, ensure_ascii=False, indent=2), encoding="utf-8")

    print(json.dumps({
        "chapters": summary["chapter_files"], "quests": summary["total_quests"],
        "tasks": summary["total_tasks"], "rewards": summary["total_rewards"],
        "edges": summary["edge_counts"], "reward_counts": summary["reward_counts"],
        "cases": summary["case_counts"], "terminal": [summary["terminal_ancestors_strict"], summary["terminal_ancestors_inclusive"]],
        "nested_jars": summary["nested_jar_count"],
    }, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
