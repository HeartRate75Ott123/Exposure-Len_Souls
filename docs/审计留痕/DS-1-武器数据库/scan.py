#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""摄影奇境 · DS-1 全整合包武器只读扫描器（Python 标准库）。"""
import argparse, csv, hashlib, json, os, re, sys, zipfile
from collections import Counter, defaultdict
from datetime import datetime, timezone, timedelta
from pathlib import Path

DEFAULT_INSTANCE = r"E:/programs/PCL2/.minecraft/versions/【摄影奇境】Photo Wanderer"
SCRIPT_VERSION = "2.0.0"
TZ8 = timezone(timedelta(hours=8))
INST = None; REPO = None; OUT = None
INPUTS = {}; UNRESOLVED = []; CONFLICTS = []

WEAPON_COLS = ["source_system","namespace","weapon_path","base_item_id","actual_weapon_id","zh_cn_name","source_file","source_layer","faction_class","weapon_type","modes","raw_tacz_type","ammo_id","better_combat_supported","two_handed","attack_damage_static","attack_speed_static","has_independent_energy","disabled_or_hidden","release_status","confluence_candidate","element_placeholder","tier_placeholder","sword_art_eligible","void_real_eligible","evidence_source","notes"]
CONFLICT_COLS = ["actual_weapon_id","conflict_type","source_a","source_b","detail","evidence_source"]
OVERRIDE_COLS = ["source_system","namespace","weapon_path","faction_class_override","weapon_type_override","release_status_override","sword_art_eligible_override","void_real_eligible_override","reviewer_note"]

def sha256_bytes(b): return hashlib.sha256(b).hexdigest()
def sha256_file(p):
    h = hashlib.sha256()
    with open(p, "rb") as f:
        for ch in iter(lambda: f.read(1 << 20), b""): h.update(ch)
    return h.hexdigest()
def iso_mtime(p): return datetime.fromtimestamp(os.path.getmtime(p), TZ8).isoformat(timespec="seconds")
def note_input(rel, base=None):
    base = base or INST
    p = os.path.join(base, rel) if not os.path.isabs(rel) else rel
    if os.path.isfile(p):
        rp = rel.replace("\\", "/")
        if rp not in INPUTS:
            INPUTS[rp] = {"rel_path": rp, "size_bytes": os.path.getsize(p), "sha256": sha256_file(p), "mtime_iso": iso_mtime(p)}
def strip_json5(text):
    out = []; i = 0; n = len(text); in_str = False; q = ""
    while i < n:
        c = text[i]
        if in_str:
            out.append(c)
            if c == "\\" and i + 1 < n: out.append(text[i+1]); i += 2; continue
            if c == q: in_str = False
            i += 1; continue
        if c in "\"'": in_str = True; q = c; out.append(c); i += 1; continue
        if c == "/" and i + 1 < n and text[i+1] == "/":
            while i < n and text[i] not in "\r\n": i += 1
            continue
        if c == "/" and i + 1 < n and text[i+1] == "*":
            j = text.find("*/", i + 2); i = n if j < 0 else j + 2; continue
        out.append(c); i += 1
    s = "".join(out)
    return re.sub(r",(\s*[}\]])", r"\1", s)
def parse_json5(text): return json.loads(strip_json5(text.lstrip(chr(0xfeff))), strict=False)

class Pack:
    def __init__(self, name, path, kind, layer):
        self.name = name; self.path = path; self.kind = kind; self.layer = layer
        if kind == "zip": self.sha = sha256_file(path); self._zf = zipfile.ZipFile(path); self._names = set(self._zf.namelist())
        else:
            mp = os.path.join(path, "gunpack.meta.json"); self.sha = sha256_file(mp) if os.path.isfile(mp) else "dir"
            self._zf = None; self._names = set()
            for root, ds, fs in os.walk(path):
                for f in fs: self._names.add(os.path.relpath(os.path.join(root, f), path).replace("\\", "/"))
    def names(self): return sorted(self._names)
    def has(self, n): return n in self._names
    def read_bytes(self, n): return self._zf.read(n) if self.kind == "zip" else Path(os.path.join(self.path, n)).read_bytes()
    def read_text(self, n): return self.read_bytes(n).decode("utf-8", "replace")
    def close(self):
        if self._zf: self._zf.close()
def load_json(pack, name):
    try: return parse_json5(pack.read_text(name)), None
    except Exception as e:
        UNRESOLVED.append((pack.name, name, "JSON 解析失败: %s" % e)); return None, str(e)
def pack_lang(pack):
    d = {}
    for n in pack.names():
        if re.match(r"^assets/[^/]+/lang/(zh_cn|en_us)\.json$", n):
            try: d.update(parse_json5(pack.read_text(n)))
            except Exception as e: UNRESOLVED.append((pack.name, n, "语言文件解析失败: %s" % e))
    return d
def read_keep_table():
    keep = {}; p = Path(REPO) / "docs" / "独特武装·16把授权选留表.md"
    if not p.is_file():
        UNRESOLVED.append(("repo", "docs/独特武装·16把授权选留表.md", "选留表缺失，EA release_status 填待核")); return keep
    note_input(str(p)); txt = p.read_text(encoding="utf-8", errors="replace")
    for m in re.finditer(r"^\|\s*\d+\s*\|[^|]*\|\s*([^|]+?)\s*\|[^|]*\|[^|]*\|\s*(保留|排除)\s*\|", txt, re.M):
        keep[m.group(1).strip().strip(chr(96))] = m.group(2)
    return keep

def resolve_data(pack, ns, idx):
    ref = idx.get("data", ""); rns, rname = (ref.split(":", 1) if ":" in ref else (ns, ref))
    if not rname: return None, rns, rname
    for c in ("compat_1_21_1/data/%s/data/guns/%s.json" % (rns, rname), "data/%s/data/guns/%s.json" % (rns, rname)):
        if pack.has(c): return c, rns, rname
    return None, rns, rname
def resolve_script(pack, script_ref):
    if not script_ref or ":" not in script_ref: return None
    sns, sname = script_ref.split(":", 1)
    for c in ("compat_1_21_1/data/%s/scripts/%s.lua" % (sns, sname), "data/%s/scripts/%s.lua" % (sns, sname)):
        if pack.has(c): return c
    return None

def read_tacz_pack(pack, rows, keep_table, prefix):
    lang = pack_lang(pack); ver = "待核"
    if pack.has("gunpack.meta.json"):
        try:
            md = parse_json5(pack.read_text("gunpack.meta.json"))
            for k in ("version", "pack_version", "version_name"):
                if md.get(k): ver = str(md[k])
        except Exception as e: UNRESOLVED.append((pack.name, "gunpack.meta.json", "meta 解析失败: %s" % e))
    main_idx, over_idx, melee_idx = {}, {}, {}
    for n in pack.names():
        m = re.match(r"^data/([^/]+)/index/guns/([^/]+)\.json$", n)
        if m: main_idx[(m.group(1), m.group(2))] = n
        m = re.match(r"^compat_1_21_1/data/([^/]+)/index/guns/([^/]+)\.json$", n)
        if m: over_idx[(m.group(1), m.group(2))] = n
        m = re.match(r"^data/([^/]+)/index/melee/([^/]+)\.json$", n)
        if m: melee_idx[(m.group(1), m.group(2))] = n
        m = re.match(r"^compat_1_21_1/data/([^/]+)/index/melee/([^/]+)\.json$", n)
        if m: melee_idx[(m.group(1), m.group(2))] = n
    counts = {"guns": 0, "overlay_guns": 0, "melee": 0, "missing_data": 0}
    for key in sorted(set(main_idx) | set(over_idx)):
        ns, wid = key; counts["guns"] += 1
        ip = over_idx.get(key) or main_idx.get(key); idx, _ = load_json(pack, ip)
        if idx is None: continue
        dp, dns, dname = resolve_data(pack, ns, idx)
        data, _ = (load_json(pack, dp) if dp else (None, "missing"))
        if data is None: counts["missing_data"] += 1
        script_ref = (data or {}).get("script", "") if isinstance(data, dict) else ""
        sp = resolve_script(pack, script_ref)
        ammo = (data or {}).get("ammo", "") if isinstance(data, dict) else ""
        cn_key = idx.get("name", ""); cn = lang.get(cn_key, "") or cn_key or "待核"
        layer = "compat_1_21_1覆盖层" if (key in over_idx or (dp or "").startswith("compat_1_21_1/")) else "原枪包"
        if key in over_idx and key in main_idx:
            CONFLICTS.append({"actual_weapon_id": "%s:%s" % key, "conflict_type": "compat_1_21_1覆盖索引",
                "source_a": "%s!%s" % (pack.name, main_idx[key]), "source_b": "%s!%s" % (pack.name, over_idx[key]),
                "detail": "同包索引被 compat_1_21_1 覆盖，行取覆盖层", "evidence_source": "zip 内双路径存在"})
        wtype = "枪械"; note = []
        if ns == "exception_armorer" and wid in ("centumbrella_mk1", "crescent_rose"):
            wtype = "多形态"; note.append("多形态(DS-1 已核反例)")
        elif ammo.endswith(":melee") or ammo.endswith(":core_centumbrella"):
            wtype = "近战"; note.append("近战(弹药占位 %s)" % ammo)
        elif "bow" in wid.lower() or "arrow" in ammo.lower():
            wtype = "弓箭"; note.append("弓箭(路径/弹药 %s)" % (ammo or wid))
        if data is None: note.append("data 缺失")
        if not cn_key or cn == cn_key: note.append("中文名缺失，回退语言键")
        fire = (data or {}).get("fire_mode", []) if isinstance(data, dict) else []
        modes = "/".join(fire) if fire else "待核"
        if len(fire) > 1: note.append("fire_mode 多值(%s)" % modes)
        ekeys = [k for k in ((data or {}).keys() if isinstance(data, dict) else []) if k in ("heat", "energy", "charge", "extras")]
        has_energy = "是" if ekeys else "待核"
        release = "源包存在"
        if ns == "exception_armorer":
            d = keep_table.get(wid, "")
            release = "计划保留(EA16)" if d == "保留" else ("计划排除(EA16)" if d == "排除" else "待核")
        ev = ["%s!%s::type" % (prefix + pack.name, ip)]
        if dp: ev.append("%s!%s::ammo,fire_mode" % (prefix + pack.name, dp))
        if sp: ev.append("%s!%s::script" % (prefix + pack.name, sp))
        if ammo: ev.append("ammo_id=%s" % ammo)
        if cn_key: ev.append("lang#%s" % cn_key)
        rows.append({"source_system": "tacz", "namespace": ns, "weapon_path": wid,
            "base_item_id": "tacz:modern_kinetic_gun", "actual_weapon_id": "%s:%s" % (ns, wid),
            "zh_cn_name": cn, "source_file": "%s!%s" % (prefix + pack.name, ip), "source_layer": layer,
            "faction_class": "机兵", "weapon_type": wtype, "modes": modes, "raw_tacz_type": idx.get("type", ""),
            "ammo_id": ammo or "待核", "better_combat_supported": "待核", "two_handed": "待核",
            "attack_damage_static": "待核", "attack_speed_static": "待核", "has_independent_energy": has_energy,
            "disabled_or_hidden": "否", "release_status": release, "confluence_candidate": "",
            "element_placeholder": "", "tier_placeholder": "", "sword_art_eligible": "待核", "void_real_eligible": "待核",
            "evidence_source": "; ".join(ev), "notes": "; ".join(note)})
    for key in sorted(melee_idx):
        ns, wid = key; counts["melee"] += 1; ip = melee_idx[key]; idx, _ = load_json(pack, ip)
        if idx is None: continue
        cn_key = idx.get("name", ""); cn = lang.get(cn_key, "") or cn_key or "待核"
        rows.append({"source_system": "tacz", "namespace": ns, "weapon_path": "melee/" + wid,
            "base_item_id": idx.get("base_item", "待核"), "actual_weapon_id": "%s:%s" % (ns, wid),
            "zh_cn_name": cn, "source_file": "%s!%s" % (prefix + pack.name, ip), "source_layer": "原枪包",
            "faction_class": "机兵", "weapon_type": "近战", "modes": "待核", "raw_tacz_type": idx.get("type", ""),
            "ammo_id": "待核", "better_combat_supported": "待核", "two_handed": "待核",
            "attack_damage_static": "待核", "attack_speed_static": "待核", "has_independent_energy": "待核",
            "disabled_or_hidden": "否", "release_status": "源包存在", "confluence_candidate": "",
            "element_placeholder": "", "tier_placeholder": "", "sword_art_eligible": "待核", "void_real_eligible": "待核",
            "evidence_source": "%s!%s::base_item,type" % (prefix + pack.name, ip), "notes": "index/melee 独立近战索引"})
    return counts

def scan_tacz(rows, keep_table):
    tdir = os.path.join(INST, "tacz"); packs = []; per_pack = {}
    for f in sorted(os.listdir(tdir)):
        if f.lower().endswith(".zip"):
            note_input("tacz/" + f); packs.append(Pack(f, os.path.join(tdir, f), "zip", "原枪包"))
    ddir = os.path.join(tdir, "tacz_default_gun")
    if os.path.isdir(ddir): packs.append(Pack("tacz_default_gun", ddir, "dir", "原枪包"))
    for pk in packs:
        if pk.kind == "dir":
            for root, ds, fs in os.walk(ddir):
                for f in sorted(fs):
                    rel = os.path.relpath(os.path.join(root, f), INST).replace("\\", "/")
                    if ("/index/" in rel or "/data/" in rel or "/lang/" in rel or "/scripts/" in rel or f in ("gunpack.meta.json", "README.txt")):
                        note_input(rel)
        per_pack[pk.name] = read_tacz_pack(pk, rows, keep_table, "tacz/")
    orig = {p.name: p.sha for p in packs if p.name != "tacz_default_gun"}
    cdir = os.path.join(INST, "tacz-converted")
    if os.path.isdir(cdir):
        for f in sorted(os.listdir(cdir)):
            p = os.path.join(cdir, f); note_input("tacz-converted/" + f)
            if ".report" in f and f.endswith(".json"):
                CONFLICTS.append({"actual_weapon_id": "", "conflict_type": "report_not_counted",
                    "source_a": "tacz-converted/" + f, "source_b": "", "detail": "转换报告不是枪包，不计入武器行",
                    "evidence_source": "tacz-converted/%s 文件名含 .report" % f})
            elif f.lower().endswith(".zip"):
                if f in orig and sha256_file(p) == orig[f]:
                    CONFLICTS.append({"actual_weapon_id": "", "conflict_type": "identical_mirror",
                        "source_a": "tacz/" + f, "source_b": "tacz-converted/" + f,
                        "detail": "与 tacz 原包 SHA-256 相同，镜像副本，不重复计行", "evidence_source": "sha256=%s" % sha256_file(p)})
                else:
                    pk = Pack(f, p, "zip", "tacz-converted转换包")
                    per_pack["tacz-converted/" + f] = read_tacz_pack(pk, rows, keep_table, "tacz-converted/")
                    CONFLICTS.append({"actual_weapon_id": "", "conflict_type": "converted_differs",
                        "source_a": "tacz/" + f, "source_b": "tacz-converted/" + f,
                        "detail": "转换包内容与原包不同，按独立层登记", "evidence_source": "sha256=%s" % pk.sha})
    for f in sorted(os.listdir(os.path.join(INST, "mods"))):
        if "tacz-neoforge" in f and f.endswith(".jar"):
            jp = os.path.join(INST, "mods", f); note_input("mods/" + f)
            z = zipfile.ZipFile(jp); pref = "assets/tacz/custom/tacz_default_gun/"
            emb = [n for n in z.namelist() if n.startswith(pref) and "/index/guns/" in n and n.endswith(".json")]
            if os.path.isdir(ddir):
                same = diffs = 0
                for n in emb:
                    rel = n[len(pref):]; fp = os.path.join(ddir, rel)
                    if os.path.isfile(fp) and sha256_file(fp) == sha256_bytes(z.read(n)): same += 1
                    else: diffs += 1
                CONFLICTS.append({"actual_weapon_id": "", "conflict_type": "embedded_default_vs_dir",
                    "source_a": "mods/%s!%s" % (f, pref), "source_b": "tacz/tacz_default_gun",
                    "detail": "内嵌默认包与展开目录索引对比: 相同 %d, 不同/缺失 %d；tacz-pre.toml DefaultPackDebug=false 启动时内嵌覆盖默认包，运行时以哪个为准待实机核" % (same, diffs),
                    "evidence_source": "sha256 对比"})
    return per_pack

WEAPON_TAG_RE = re.compile(r"(sword|bow|crossbow|weapon|gun|firearm|axe|spear|dagger|katana|blade|scythe|hammer|halberd|pike|trident|staff|wand)", re.I)
def jar_lang(z, ns):
    d = {}
    for lc in ("zh_cn", "en_us"):
        n = "assets/%s/lang/%s.json" % (ns, lc)
        if n in z.namelist():
            try: d.update(parse_json5(z.read(n).decode("utf-8", "replace")))
            except Exception: pass
    return d
def tag_values(z, n):
    try:
        d = parse_json5(z.read(n).decode("utf-8", "replace")); out = []
        for v in d.get("values", []):
            if isinstance(v, str) and not v.startswith("#"): out.append(v)
            elif isinstance(v, dict) and v.get("id") and not str(v["id"]).startswith("#"): out.append(v["id"])
        return out
    except Exception as e:
        UNRESOLVED.append((n, "tag", "标签解析失败: %s" % e)); return []
def type_from_tag(n):
    low = n.lower()
    if "staff" in low or "wand" in low: return "待核"
    if "bow" in low or "crossbow" in low: return "弓箭"
    if "gun" in low or "firearm" in low: return "枪械"
    if any(k in low for k in ("sword","dagger","katana","blade","scythe","spear","halberd","pike","trident","axe","hammer","melee","weapon")): return "近战"
    return "待核"

def scan_mods(rows):
    mods_dir = os.path.join(INST, "mods")
    jars = sorted(f for f in os.listdir(mods_dir) if f.endswith(".jar"))
    generic = {}; wa_entries = {}; l2_bows = []; irons = []; lrt = []; conf = {}; conf_tags = defaultdict(set)
    for fn in jars:
        jp = os.path.join(mods_dir, fn); note_input("mods/" + fn)
        try: z = zipfile.ZipFile(jp)
        except Exception as e:
            UNRESOLVED.append((fn, "*", "jar 打开失败: %s" % e)); continue
        names = z.namelist(); nameset = set(names)
        for n in names:
            if not n.endswith(".json"): continue
            m = re.match(r"^data/([^/]+)/weapon_attributes/([^/]+)\.json$", n)
            if m:
                try: d = parse_json5(z.read(n).decode("utf-8", "replace"))
                except Exception as e:
                    UNRESOLVED.append((fn, n, "weapon_attributes 解析失败: %s" % e)); d = {}
                wa_entries["%s:%s" % (m.group(1), m.group(2))] = (fn, n, d); continue
            m = re.match(r"^data/([^/]+)/tags/(item|items)/(.+)\.json$", n)
            if m and WEAPON_TAG_RE.search(os.path.basename(n)):
                bn = os.path.basename(n).lower()
                if "pickaxe" in bn: continue
                ns = m.group(1)
                for vid in tag_values(z, n):
                    if ns == "confluence" or vid.startswith("confluence:"):
                        conf_tags[vid].add("%s!%s" % (fn, n)); continue
                    if ns == "l2archery" and "bow" in bn:
                        l2_bows.append((vid, fn, n)); continue
                    if ns == "lrtactical": continue
                    if vid.startswith(("minecraft:", "tacz:", "irons_artifice:", "l2archery:")): continue
                    t = type_from_tag(n)
                    g = generic.setdefault(vid, {"tags": set(), "type_hint": None, "source": "%s!%s" % (fn, n)})
                    g["tags"].add("%s!%s" % (fn, n))
                    if g["type_hint"] is None and t != "待核": g["type_hint"] = t
        if "irons_artifice" in fn:
            lang = jar_lang(z, "irons_artifice")
            anims = sorted(re.findall(r"^assets/irons_artifice/animations/item/([^/]+)\.animation\.json$", "\n".join(names), re.M))
            for wid in anims:
                lk = "item.irons_artifice.%s" % wid; rp = "data/irons_artifice/recipe/%s.json" % wid
                if lk not in lang:
                    UNRESOLVED.append((fn, wid, "有物品动画但语言键缺失，未列为武器")); continue
                irons.append((wid, fn, lk, rp if rp in nameset else None, lang[lk]))
        if "l2archery" in fn and "data/l2archery/tags/item/bows.json" in nameset:
            for vid in tag_values(z, "data/l2archery/tags/item/bows.json"):
                l2_bows.append((vid, fn, "data/l2archery/tags/item/bows.json"))
        if "LesRaisins" in fn:
            lang = jar_lang(z, "lrtactical")
            for n in names:
                m = re.match(r"^data/([^/]+)/index/melee/([^/]+)\.json$", n)
                if m:
                    try: idx = parse_json5(z.read(n).decode("utf-8", "replace"))
                    except Exception as e: UNRESOLVED.append((fn, n, "melee 索引解析失败: %s" % e)); continue
                    lrt.append((m.group(1), m.group(2), n, idx, lang.get(idx.get("name", ""), idx.get("name", "") or "待核"), fn))
        if "ConfluenceOtherworld" in fn:
            lang = jar_lang(z, "confluence")
            for n in names:
                m = re.match(r"^data/confluence/tags/item/(.+)\.json$", n)
                if m:
                    for vid in tag_values(z, n):
                        if vid.startswith("confluence:"): conf_tags[vid].add("%s!%s" % (fn, n))
            for k, v in lang.items():
                if not k.startswith("item.confluence."): continue
                wid = k.split(".")[-1]
                if re.search(r"(sword|bow|gun|pistol|musket|cannon|staff|wand|whip|yoyo|flail|boomerang|spear|trident|scythe|blade|dagger|waraxe|greataxe|warhammer|launcher|rifle|shotgun|revolver|blowgun|throwing_knife|phaseblade|falcon_blade)", wid, re.I) \
                   and not re.search(r"(spawn_egg|_arrow|_bullet|_pickaxe|_drill|_chainsaw|_bomb$|_rod$|_book$|_bowl|_pouch|_staff_core)", wid, re.I):
                    conf.setdefault("confluence:" + wid, {"lang": v, "src": "%s!assets/confluence/lang/zh_cn.json#%s" % (fn, k)})
        z.close()
    sl = os.path.join(INST, "kubejs", "server_scripts", "confluence_slimming.js"); sl_ex = set()
    if os.path.isfile(sl):
        note_input("kubejs/server_scripts/confluence_slimming.js")
        sl_ex = set(re.findall(r"'(confluence:[a-z0-9_]+)'", Path(sl).read_text(encoding="utf-8", errors="replace")))
    je = os.path.join(INST, "kubejs", "client_scripts", "confluence_jei_hide.js"); je_h = set()
    if os.path.isfile(je):
        note_input("kubejs/client_scripts/confluence_jei_hide.js")
        je_h = set(re.findall(r"'(confluence:[a-z0-9_]+)'", Path(je).read_text(encoding="utf-8", errors="replace")))
    rj = os.path.join(INST, "kubejs", "server_scripts", "recipes.js"); rj_rm = set()
    if os.path.isfile(rj):
        note_input("kubejs/server_scripts/recipes.js")
        rj_rm = set(re.findall(r"remove\(\{[^}]*?output:\s*'([a-z0-9_]+:[a-z0-9_/]+)'", Path(rj).read_text(encoding="utf-8", errors="replace"), re.S))
    for f in ("startup_scripts/items.js", "startup_scripts/potions.js", "server_scripts/loot_modifications.js", "client_scripts/main.js"):
        p = os.path.join(INST, "kubejs", f)
        if os.path.isfile(p): note_input("kubejs/" + f)
    def kj_status(aid):
        s = []
        if aid in sl_ex: s.append("配方已移除(汇流精简)")
        if aid in je_h: s.append("JEI隐藏(汇流精简)")
        if aid in rj_rm: s.append("配方已移除(recipes.js)")
        return "; ".join(s) if s else "否"
    for wid, fn, lk, rp, cn in irons:
        aid = "irons_artifice:" + wid
        rows.append({"source_system": "irons_artifice", "namespace": "irons_artifice", "weapon_path": wid,
            "base_item_id": aid, "actual_weapon_id": aid, "zh_cn_name": cn,
            "source_file": "mods/%s!assets/irons_artifice/animations/item/%s.animation.json" % (fn, wid),
            "source_layer": "模组内嵌", "faction_class": "浪人", "weapon_type": "枪械", "modes": "待核",
            "raw_tacz_type": "", "ammo_id": "待核", "better_combat_supported": "否", "two_handed": "待核",
            "attack_damage_static": "待核", "attack_speed_static": "待核", "has_independent_energy": "待核",
            "disabled_or_hidden": kj_status(aid), "release_status": "源包存在", "confluence_candidate": "",
            "element_placeholder": "", "tier_placeholder": "", "sword_art_eligible": "待核", "void_real_eligible": "待核",
            "evidence_source": "mods/%s!assets/irons_artifice/lang/zh_cn.json#%s%s" % (fn, lk, ("; mods/%s!%s" % (fn, rp)) if rp else ""),
            "notes": "Iron 武备火器(非 TaCZ) → 浪人/枪械"})
    seen = set()
    for vid, fn, n in l2_bows:
        if vid in seen: continue
        seen.add(vid); wid = vid.split(":", 1)[-1]
        rows.append({"source_system": "l2archery", "namespace": "l2archery", "weapon_path": wid,
            "base_item_id": vid, "actual_weapon_id": vid, "zh_cn_name": "待核", "source_file": "mods/%s!%s" % (fn, n),
            "source_layer": "模组内嵌", "faction_class": "浪人", "weapon_type": "弓箭", "modes": "待核",
            "raw_tacz_type": "", "ammo_id": "#l2archery:arrows", "better_combat_supported": "否", "two_handed": "待核",
            "attack_damage_static": "待核", "attack_speed_static": "待核", "has_independent_energy": "待核",
            "disabled_or_hidden": kj_status(vid), "release_status": "源包存在", "confluence_candidate": "",
            "element_placeholder": "", "tier_placeholder": "", "sword_art_eligible": "待核", "void_real_eligible": "待核",
            "evidence_source": "mods/%s!%s; data/l2archery/tags/item/arrows.json" % (fn, n), "notes": "莱特兰弓艺 → 浪人/弓箭"})
    for ns, wid, n, idx, cn, fn in lrt:
        aid = "%s:%s" % (ns, wid)
        rows.append({"source_system": "lrtactical", "namespace": ns, "weapon_path": wid,
            "base_item_id": idx.get("base_item", "待核"), "actual_weapon_id": aid, "zh_cn_name": cn,
            "source_file": "mods/%s!%s" % (fn, n), "source_layer": "模组内嵌", "faction_class": "机兵",
            "weapon_type": "近战", "modes": "待核", "raw_tacz_type": idx.get("type", ""), "ammo_id": "待核",
            "better_combat_supported": "否", "two_handed": "待核", "attack_damage_static": "待核",
            "attack_speed_static": "待核", "has_independent_energy": "待核", "disabled_or_hidden": kj_status(aid),
            "release_status": "源包存在", "confluence_candidate": "", "element_placeholder": "", "tier_placeholder": "",
            "sword_art_eligible": "待核", "void_real_eligible": "待核",
            "evidence_source": "mods/%s!%s::base_item,type" % (fn, n), "notes": "lrtactical 独立近战索引 → 机兵/近战"})
    for aid, info in sorted(conf.items()):
        wid = aid.split(":", 1)[-1]; t = "待核"
        if re.search(r"(bow)", wid, re.I): t = "弓箭"
        elif re.search(r"(gun|pistol|musket|cannon|launcher|rifle|shotgun|revolver|blowgun)", wid, re.I): t = "枪械"
        elif re.search(r"(staff|wand)", wid, re.I): t = "待核"
        elif re.search(r"(sword|blade|dagger|spear|trident|scythe|whip|yoyo|flail|boomerang|knife|waraxe|greataxe|warhammer|phaseblade)", wid, re.I): t = "近战"
        tags = sorted(conf_tags.get(aid, []))
        if tags and t == "待核":
            for tg in tags:
                tt = type_from_tag(tg)
                if tt != "待核": t = tt; break
        faction = "待核" if t == "待核" else "浪人"
        rows.append({"source_system": "confluence", "namespace": "confluence", "weapon_path": wid,
            "base_item_id": aid, "actual_weapon_id": aid, "zh_cn_name": info["lang"], "source_file": info["src"],
            "source_layer": "模组内嵌", "faction_class": faction, "weapon_type": t, "modes": "待核",
            "raw_tacz_type": "", "ammo_id": "待核", "better_combat_supported": "是" if aid in wa_entries else "否",
            "two_handed": "待核", "attack_damage_static": "待核", "attack_speed_static": "待核",
            "has_independent_energy": "待核", "disabled_or_hidden": kj_status(aid), "release_status": "源包存在",
            "confluence_candidate": "候选(汇流)", "element_placeholder": "", "tier_placeholder": "",
            "sword_art_eligible": "待核", "void_real_eligible": "待核",
            "evidence_source": info["src"] + ("; " + "; ".join(tags) if tags else "") + ("; kubejs" if kj_status(aid) != "否" else ""),
            "notes": "候选(汇流)，类型按 ID 后缀/标签判定，待人工复核" if t == "待核" else "候选(汇流)"})
    for aid, g in sorted(generic.items()):
        ns, wid = aid.split(":", 1); t = g["type_hint"] or "待核"
        if re.search(r"(staff|wand)", wid, re.I): t = "待核"
        cn = "待核"
        for fn in jars:
            try: z = zipfile.ZipFile(os.path.join(mods_dir, fn))
            except Exception: continue
            lang = jar_lang(z, ns); k = "item.%s.%s" % (ns, wid)
            if k in lang: cn = lang[k]; z.close(); break
            z.close()
        wa = wa_entries.get(aid); bc = "是" if wa else "否"; two = "待核"; ad = "待核"; asp = "待核"
        if wa:
            d = wa[2]
            if isinstance(d.get("two_handed"), bool): two = "是" if d["two_handed"] else "否"
            if isinstance(d.get("attack_damage"), (int, float)): ad = str(d["attack_damage"])
            if isinstance(d.get("attack_speed"), (int, float)): asp = str(d["attack_speed"])
        faction = "待核" if t == "待核" else "浪人"
        ev = "; ".join(sorted(g["tags"]))
        if wa: ev += "; mods/%s!%s::weapon_attributes" % (wa[0], wa[1])
        rows.append({"source_system": "mod", "namespace": ns, "weapon_path": wid, "base_item_id": aid,
            "actual_weapon_id": aid, "zh_cn_name": cn, "source_file": g["source"], "source_layer": "模组内嵌",
            "faction_class": faction, "weapon_type": t, "modes": "待核", "raw_tacz_type": "", "ammo_id": "待核",
            "better_combat_supported": bc, "two_handed": two, "attack_damage_static": ad, "attack_speed_static": asp,
            "has_independent_energy": "待核", "disabled_or_hidden": kj_status(aid), "release_status": "源包存在",
            "confluence_candidate": "", "element_placeholder": "", "tier_placeholder": "",
            "sword_art_eligible": "待核", "void_real_eligible": "待核", "evidence_source": ev,
            "notes": "模组武器标签/Better Combat 属性静态识别，玩法类型待复核" if t == "待核" else "模组武器标签/Better Combat 属性静态识别"})
    vanilla = [("minecraft:wooden_sword","近战"),("minecraft:stone_sword","近战"),("minecraft:iron_sword","近战"),("minecraft:golden_sword","近战"),("minecraft:diamond_sword","近战"),("minecraft:netherite_sword","近战"),
        ("minecraft:wooden_axe","近战"),("minecraft:stone_axe","近战"),("minecraft:iron_axe","近战"),("minecraft:golden_axe","近战"),("minecraft:diamond_axe","近战"),("minecraft:netherite_axe","近战"),
        ("minecraft:bow","弓箭"),("minecraft:crossbow","弓箭"),("minecraft:trident","近战"),("minecraft:mace","近战")]
    for aid, t in vanilla:
        wid = aid.split(":", 1)[1]
        rows.append({"source_system": "minecraft", "namespace": "minecraft", "weapon_path": wid, "base_item_id": aid,
            "actual_weapon_id": aid, "zh_cn_name": "待核", "source_file": "vanilla_static_list", "source_layer": "原版",
            "faction_class": "浪人", "weapon_type": t, "modes": "待核", "raw_tacz_type": "", "ammo_id": "待核",
            "better_combat_supported": "待核", "two_handed": "待核", "attack_damage_static": "待核",
            "attack_speed_static": "待核", "has_independent_energy": "待核", "disabled_or_hidden": "否",
            "release_status": "源包存在", "confluence_candidate": "", "element_placeholder": "", "tier_placeholder": "",
            "sword_art_eligible": "待核", "void_real_eligible": "待核",
            "evidence_source": "原版 1.21.1 物品静态清单（非实例文件）", "notes": "原版近战/弓箭 → 浪人"})
    return {"jars": len(jars), "weapon_attributes": len(wa_entries), "generic": len(generic), "irons": len(irons), "l2": len(seen), "lrt": len(lrt), "conf": len(conf)}

def main():
    global INST, REPO, OUT
    ap = argparse.ArgumentParser()
    ap.add_argument("--instance", default=DEFAULT_INSTANCE)
    ap.add_argument("--repo", default=str(Path(__file__).resolve().parents[3]))
    ap.add_argument("--out", default=str(Path(__file__).resolve().parent))
    a = ap.parse_args()
    INST = a.instance; REPO = a.repo; OUT = Path(a.out); OUT.mkdir(parents=True, exist_ok=True)
    for rel in ("docs/DS派工/DS-0-总纲与审计留痕规范.md", "docs/DS派工/DS-1-全整合包武器登记施工书.md", "docs/武器套装与生物数值·施工指南.md"):
        p = os.path.join(REPO, rel)
        if os.path.isfile(p): note_input(p)
        else: UNRESOLVED.append(("repo", rel, "规范文件缺失"))
    keep = read_keep_table(); rows = []
    per_pack = scan_tacz(rows, keep); mod_stats = scan_mods(rows)
    for sub, rx in (("config", r"^(tacz-|lrtactical-|irons_artifice-|global_packs\.)"), ("global_packs", r".")):
        base = os.path.join(INST, sub)
        if not os.path.isdir(base): continue
        for root, ds, fs in os.walk(base):
            for f in sorted(fs):
                if sub == "config" and not re.match(rx, f): continue
                rel = os.path.relpath(os.path.join(root, f), INST).replace("\\", "/"); note_input(rel)
    rows.sort(key=lambda r: (r["source_system"], r["namespace"], r["weapon_path"], r["source_file"]))
    byid = defaultdict(list)
    for r in rows: byid[r["actual_weapon_id"]].append(r)
    for aid, rs in sorted(byid.items()):
        if len(rs) > 1 and len(set(r["source_file"] for r in rs)) > 1:
            CONFLICTS.append({"actual_weapon_id": aid, "conflict_type": "duplicate_definition",
                "source_a": rs[0]["source_file"], "source_b": ";".join(sorted(set(r["source_file"] for r in rs[1:]))),
                "detail": "同一武器 ID 在多份来源中定义，不累加，加载顺序无静态证据",
                "evidence_source": "; ".join(r["evidence_source"] for r in rs)})
    CONFLICTS.sort(key=lambda c: (c["conflict_type"], c["actual_weapon_id"], c["source_a"], c["source_b"]))
    def wcsv(name, cols, data):
        with open(OUT / name, "w", encoding="utf-8-sig", newline="") as f:
            w = csv.DictWriter(f, fieldnames=cols, extrasaction="ignore"); w.writeheader()
            for r in data: w.writerow(r)
    wcsv("weapons.csv", WEAPON_COLS, rows); wcsv("conflicts.csv", CONFLICT_COLS, CONFLICTS)
    ov = []
    for r in rows:
        ov.append({"source_system": r["source_system"], "namespace": r["namespace"], "weapon_path": r["weapon_path"],
            "faction_class_override": "", "weapon_type_override": "", "release_status_override": "",
            "sword_art_eligible_override": "", "void_real_eligible_override": "", "reviewer_note": "待用户确认后另存 overrides.csv（重扫不覆盖）"})
    wcsv("overrides_template.csv", OVERRIDE_COLS, ov)
    ov_confirmed = (OUT / "overrides.csv").exists()
    inputs = {"task_id": "DS-1", "script_version": SCRIPT_VERSION,
        "scanned_at": datetime.now(TZ8).isoformat(timespec="seconds"),
        "instance_root": INST.replace("\\", "/"), "repo_root": REPO.replace("\\", "/"),
        "files": sorted(INPUTS.values(), key=lambda x: x["rel_path"])}
    (OUT / "inputs.json").write_text(json.dumps(inputs, ensure_ascii=False, indent=1), encoding="utf-8")
    c_sys = Counter(r["source_system"] for r in rows); c_fac = Counter(r["faction_class"] for r in rows)
    c_type = Counter(r["weapon_type"] for r in rows); c_rel = Counter(r["release_status"] for r in rows)
    c_kj = Counter(r["disabled_or_hidden"] for r in rows); c_conf = Counter(c["conflict_type"] for c in CONFLICTS)
    uniq = len(set(r["actual_weapon_id"] for r in rows))
    lines = ["# 未决项与待人工复核清单", "", "> scan.py v%s 自动生成。静态查不到的值一律为「待核」。" % SCRIPT_VERSION, "",
        "## 解析失败 / 缺失（%d）" % len(UNRESOLVED), ""]
    if UNRESOLVED:
        for s, i, r in UNRESOLVED[:400]: lines.append("- [%s] %s — %s" % (s, i, r))
    else: lines.append("- 无")
    lines += ["", "## 冲突（%d）" % len(CONFLICTS), ""]
    for c in CONFLICTS[:200]: lines.append("- [%s] %s: %s vs %s — %s" % (c["conflict_type"], c["actual_weapon_id"] or "-", c["source_a"], c["source_b"], c["detail"]))
    lines += ["", "## 静态覆盖边界", "",
        "- 纯 Java 注册且既无 Better Combat weapon_attributes 也无武器标签的物品不在表内，需要进游戏注册表或 javap 才能确认。",
        "- TaCZ 武器来自索引 JSON；模组武器来自武器标签与 Better Combat 属性；汇流候选来自标签与语言文件后缀匹配。",
        "- 运行时加载顺序、生存可获得性、Lua 动态字符串拼接与脚本内条件注册无法静态确认，相关字段填「待核」。",
        "- 多形态只登记 DS-1 已核反例（百机伞、新月玫瑰）；其它多 fire_mode 武器仅在 notes 标出，不猜测为多形态。",
        "- 法杖/魔杖类归 faction_class=待核、weapon_type=待核。", ""]
    (OUT / "unresolved.md").write_text("\n".join(lines) + "\n", encoding="utf-8")
    audit = ["# DS-1 武器数据库 审计留痕", "", "> scan.py v%s 只读扫描生成；未修改实例、未改镜魂代码、未读 memory.db。" % SCRIPT_VERSION, "",
        "## 1. 重跑命令与预期退出码", "", "~~~powershell", "python \"%s\"" % str(Path(__file__).resolve()), "echo $LASTEXITCODE", "~~~", "",
        "预期退出码 0；可选参数 --instance <实例根> --repo <仓库根> --out <输出目录>。", "",
        "## 2. 总数守恒核对", "",
        "- 武器行数: %d；唯一 actual_weapon_id: %d" % (len(rows), uniq),
        "- 按来源系统: " + ", ".join("%s=%d" % kv for kv in sorted(c_sys.items())),
        "- 按系别: " + ", ".join("%s=%d" % kv for kv in sorted(c_fac.items())),
        "- 按玩法类型: " + ", ".join("%s=%d" % kv for kv in sorted(c_type.items())),
        "- 按发布状态: " + ", ".join("%s=%d" % kv for kv in sorted(c_rel.items())),
        "- 禁用/隐藏: " + ", ".join("%s=%d" % kv for kv in sorted(c_kj.items())),
        "- 冲突: " + ", ".join("%s=%d" % kv for kv in sorted(c_conf.items())),
        "- 输入文件: %d（mods/*.jar=%d 全部列入 inputs.json）" % (len(INPUTS), mod_stats["jars"]),
        "- 守恒: 武器行 %d = 机兵 %d + 浪人 %d + 待核 %d；唯一 ID %d = 行数 %d - 跨来源重复 %d" % (
            len(rows), c_fac.get("机兵",0), c_fac.get("浪人",0), c_fac.get("待核",0), uniq, len(rows), len(rows)-uniq),
        "- TaCZ 各包（枪械索引/兼容层/近战索引/缺 data）: " + "; ".join("%s=%s" % (k, v) for k, v in sorted(per_pack.items())),
        "- 模组统计: jars=%d weapon_attributes=%d 通用武器=%d Iron火器=%d 莱特兰弓=%d lrt近战=%d 汇流=%d" % (
            mod_stats["jars"], mod_stats["weapon_attributes"], mod_stats["generic"], mod_stats["irons"], mod_stats["l2"], mod_stats["lrt"], mod_stats["conf"]),
        "- overrides.csv 存在: %s（存在时脚本只读取、不覆盖）" % ("是" if ov_confirmed else "否"), "",
        "## 3. 人工抽检锚点（10 条）", "",
        "| # | actual_weapon_id | 目标字段 | 值 | 原文件精确位置 |", "|---|---|---|---|---|"]
    anchors = [("trol:compound_bow", "faction_class/weapon_type"), ("trol:compound_bow_lv1", "faction_class/weapon_type"),
        ("trol:compound_bow_lv2", "faction_class/weapon_type"), ("exception_armorer:tactical_bow", "faction_class/weapon_type"),
        ("exception_armorer:centumbrella_mk1", "faction_class/weapon_type"), ("exception_armorer:crescent_rose", "faction_class/weapon_type"),
        ("exception_armorer:arc_maul", "faction_class/weapon_type"), ("irons_artifice:flintlock", "faction_class/weapon_type"),
        ("confluence:space_gun", "faction_class/weapon_type/disabled_or_hidden"), ("l2archery:starter_bow", "faction_class/weapon_type")]
    for i, (aid, field) in enumerate(anchors, 1):
        hit = [r for r in rows if r["actual_weapon_id"] == aid]
        if hit:
            r = hit[0]
            val = "%s/%s/%s" % (r["faction_class"], r["weapon_type"], r["disabled_or_hidden"]) if field.endswith("disabled_or_hidden") else "%s/%s" % (r["faction_class"], r["weapon_type"])
            audit.append("| %d | %s | %s | %s | %s |" % (i, aid, field, val, r["evidence_source"]))
        else: audit.append("| %d | %s | %s | 未命中 | - |" % (i, aid, field))
    audit += ["", "## 4. 已知静态局限", "",
        "- 纯 Java 注册且无 Better Combat 属性/武器标签的物品不在表内。",
        "- 运行时加载顺序、生存可获得性、Lua 动态拼接、条件注册无法静态确认，相关字段为「待核」。",
        "- 模组武器类型依据标签文件名/物品后缀判定，法杖/魔杖类为待核。",
        "- 汇流处于实机验收中，全部标「候选(汇流)」。", "",
        "## 5. 已做 / 未做", "",
        "- 已做: 只读扫描 tacz、tacz-converted、全部 mods/*.jar、kubejs、config、global_packs；输出 3 张 CSV、inputs.json、unresolved.md、AUDIT.md。",
        "- 已做: 元素等级/阶段列留空；静态查不到的字段填「待核」；付费包只记录 ID/路径/计数，不导出正文。",
        "- 未做: 未启动游戏、未读运行时日志、未验证加载顺序与生存可获得性；未修改实例/镜魂代码；未 commit/push。", ""]
    (OUT / "AUDIT.md").write_text("\n".join(audit) + "\n", encoding="utf-8")
    print("weapons=%d unique=%d conflicts=%d unresolved=%d inputs=%d" % (len(rows), uniq, len(CONFLICTS), len(UNRESOLVED), len(INPUTS)))
    print("sys:", dict(sorted(c_sys.items())))
    print("fac:", dict(sorted(c_fac.items())))
    print("type:", dict(sorted(c_type.items())))
    print("rel:", dict(sorted(c_rel.items())))
    print("kj:", dict(sorted(c_kj.items())))
    return 0
if __name__ == "__main__":
    sys.exit(main())
