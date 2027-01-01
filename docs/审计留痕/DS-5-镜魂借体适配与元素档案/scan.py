#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""DS-5 镜魂 61 只 Boss 借体适配与元素档案 只读扫描脚本 (Python 3 标准库 + javap)。"""

from __future__ import annotations

import argparse
import csv
import datetime
import hashlib
import json
import pathlib
import re
import subprocess
import sys
import tomllib
import zipfile
from collections import OrderedDict

TASK_ID = "DS-5"
SCRIPT_VERSION = "1.0.0"

DEFAULT_INSTANCE = r"E:/programs/PCL2/.minecraft/versions/【摄影奇境】Photo Wanderer"
DEFAULT_REPO = r"E:/volans/Documents/GitHub/lensouls/lensouls-template-1.21.1"
DEFAULT_OUT = DEFAULT_REPO + r"/docs/审计留痕/DS-5-镜魂借体适配与元素档案"

# ---- 严格白名单：新增 61 只 ----
NEW_BOSSES = OrderedDict([
    ("cataclysm", ["the_harbinger", "ancient_remnant", "maledictus"]),
    ("twilightforest", ["lich", "minoshroom", "ur_ghast", "snow_queen"]),
    ("eternal_starlight", ["the_gatekeeper", "starlight_golem", "lunar_monstrosity"]),
    ("legendary_monsters", ["withered_abomination", "resurrected_knight", "mossy_golem", "overgrown_colossus",
                            "skeletosaurus", "ancient_guardian", "shulker_mimic", "dune_sentinel", "frostbitten_golem",
                            "beheaded_knight", "annihilation_pursuer", "endersent", "fractured_apostle"]),
    ("the_sift", ["monarch"]),
    ("confluence", ["king_slime", "eye_of_cthulhu", "eater_of_worlds", "brain_of_cthulhu", "wall_of_flesh",
                    "hill_of_flesh", "queen_bee", "skeletron", "deerclops"]),
    ("radiation_zone_reborn", ["decayed_totem", "sandstone_wither", "wastelands_tyrant"]),
    ("netherman", ["azazel", "azazel_human"]),
    ("wrathofpaimon", ["paimon"]),
    ("deeperdarker", ["stalker"]),
    ("harsh_encounters", ["voltaic_storm_elemental", "deviser"]),
    ("thedecay", ["the_decay", "sylvaneth", "mirror_of_rancor", "luna", "black"]),
    ("dog", ["devourer_head"]),
    ("minecraft", ["ender_dragon", "warden", "wither", "elder_guardian"]),
    ("block_factorys_bosses", ["infernal_dragon", "sandworm", "kraken", "yeti", "underworld_knight"]),
    ("fdbosses", ["chesed", "malkuth", "geburah"]),
    ("archaion", ["last_of_deepslate"]),
])

EXISTING_13 = [
    "cataclysm:ignis", "cataclysm:ender_guardian", "cataclysm:netherite_monstrosity", "cataclysm:the_leviathan",
    "cataclysm:scylla",
    "twilightforest:hydra", "twilightforest:knight_phantom", "twilightforest:alpha_yeti", "twilightforest:naga",
    "legendary_monsters:cloud_golem", "legendary_monsters:posessed_paladin", "legendary_monsters:the_obliterator",
    "legendary_monsters:lava_eater",
]

# 铁律排除清单（只做命中校验，绝不扫描、绝不入表）
EXCLUDED_IDS = [
    "lensouls:level2_staff_boss", "lensouls:mister_negative", "lensouls:twilight_twisted_jicanggui",
    "lensouls:twilight_harbinger", "lensouls:wen_jing",
    "eternal_starlight:permafrost", "eternal_starlight:solar_creeper", "twilightforest:plateau_boss",
    "confluence:queen_slime", "confluence:the_destroyer", "confluence:retinazer", "confluence:spazmatism",
    "confluence:skeletron_prime", "confluence:plantera", "confluence:duke_fishron", "confluence:lunatic_cultist",
    "confluence:dungeon_guardian",
    "thedecay:blanche", "thedecay:corona", "thedecay:empress_of_wither", "thedecay:fotifo", "thedecay:girl44",
    "thedecay:guard_captain", "thedecay:incomplete_wither_princess", "thedecay:ivel", "thedecay:joyful_reaper",
    "thedecay:lionheart", "thedecay:loppresseur", "thedecay:milky_whale", "thedecay:qilin", "thedecay:ragon",
    "thedecay:repentantor", "thedecay:silverblood_heart",
    "archaion:brave", "archaion:deepslate_sentinel", "archaion:grimoray", "archaion:haunter", "archaion:slated",
    "archaion:wight",
]
EXCLUDED_PREFIXES = ["terra_entity:"]

VANILLA_ENTITY_CLASS = {
    "minecraft:ender_dragon": "net.minecraft.world.entity.boss.enderdragon.EnderDragon",
    "minecraft:warden": "net.minecraft.world.entity.monster.warden.Warden",
    "minecraft:wither": "net.minecraft.world.entity.boss.wither.WitherBoss",
    "minecraft:elder_guardian": "net.minecraft.world.entity.monster.ElderGuardian",
}

TEXTURE_RENDERER_HINT = {}

ERRORS = []  # (stage, path, error) — 全部写入 unresolved.md，绝不静默


def short_id(eid):
    return eid.split(":", 1)[1]


def norm_key(s):
    return re.sub(r"[^a-z0-9]", "", s.lower())


def log_err(stage, path, exc):
    ERRORS.append((stage, str(path), repr(exc)))


# ---------------------------------------------------------------- JSON / 数据包

def strip_json_comments(text):
    """去掉 // 与 /* */ 注释，保留字符串字面量内部内容。"""
    out = []
    i, n = 0, len(text)
    in_str = False
    esc = False
    while i < n:
        c = text[i]
        if in_str:
            out.append(c)
            if esc:
                esc = False
            elif c == "\\":
                esc = True
            elif c == '"':
                in_str = False
            i += 1
            continue
        if c == '"':
            in_str = True
            out.append(c)
            i += 1
        elif c == "/" and i + 1 < n and text[i + 1] == "/":
            j = text.find("\n", i)
            i = n if j < 0 else j
        elif c == "/" and i + 1 < n and text[i + 1] == "*":
            j = text.find("*/", i + 2)
            i = n if j < 0 else j + 2
        else:
            out.append(c)
            i += 1
    return "".join(out)


def load_json_file(path):
    try:
        raw = pathlib.Path(path).read_text(encoding="utf-8-sig")
        return json.loads(strip_json_comments(raw)), None
    except Exception as e:  # noqa
        log_err("json", path, e)
        return None, e


# ---------------------------------------------------------------- JAR / class

class JarIndex:
    def __init__(self, mods_dir):
        self.mods_dir = pathlib.Path(mods_dir)
        self._zips = {}
        self.mod_jars = {}      # modId -> path (白名单命名空间)
        self.jar_mods = {}      # path -> [modId]
        self.all_jars = []
        self._scan()

    def _scan(self):
        for p in sorted(self.mods_dir.glob("*.jar"), key=lambda x: x.name):
            try:
                with zipfile.ZipFile(p) as z:
                    t = read_first(z, ("META-INF/neoforge.mods.toml", "META-INF/mods.toml"))
                    if t is None:
                        continue
                    try:
                        d = tomllib.loads(t)
                    except Exception as e:
                        log_err("toml", p.name, e)
                        continue
                    ids = [m.get("modId") for m in d.get("mods", []) if isinstance(m, dict)]
                    self.all_jars.append(p)
                    self.jar_mods[p] = ids
                    for mid in ids:
                        if mid in NEW_BOSSES and mid not in self.mod_jars:
                            self.mod_jars[mid] = p
            except Exception as e:
                log_err("jar-open", p.name, e)

    def zf(self, path):
        if path not in self._zips:
            self._zips[path] = zipfile.ZipFile(path)
        return self._zips[path]

    def close(self):
        for z in self._zips.values():
            try:
                z.close()
            except Exception as e:
                log_err("jar-close", z.filename, e)


def read_first(z, names):
    for n in names:
        try:
            return z.read(n).decode("utf-8-sig")
        except KeyError:
            continue
    return None


def parse_cp_strings(data):
    if len(data) < 10 or data[:4] != b"\xca\xfe\xba\xbe":
        raise ValueError("not a class file")
    i = 10
    n = int.from_bytes(data[8:10], "big")
    strs = []
    idx = 1
    while idx < n:
        tag = data[i]
        i += 1
        if tag == 1:
            ln = int.from_bytes(data[i:i + 2], "big")
            i += 2
            strs.append(data[i:i + ln].decode("utf-8", "replace"))
            i += ln
        elif tag in (7, 8, 16, 19, 20):
            i += 2
        elif tag == 15:
            i += 3
        elif tag in (3, 4, 9, 10, 11, 12, 17, 18):
            i += 4
        elif tag in (5, 6):
            i += 8
            idx += 1
        else:
            raise ValueError("bad constant pool tag %r" % tag)
        idx += 1
    return strs


class ClassIndex:
    def __init__(self, jar_index):
        self.ji = jar_index
        self._cp = {}
        self._names = {}
        self._text = {}

    def names(self, jar):
        if jar not in self._names:
            z = self.ji.zf(jar)
            self._names[jar] = sorted(n for n in z.namelist() if n.endswith(".class"))
        return self._names[jar]

    def cp_strings(self, jar, entry):
        key = (jar, entry)
        if key not in self._cp:
            self._cp[key] = parse_cp_strings(self.ji.zf(jar).read(entry))
        return self._cp[key]

    def javap_v(self, jar, cls):
        cls = cls.replace("/", ".")
        key = (jar, cls, "-v")
        if key not in self._text:
            if jar is None:
                cmd = ["javap", "-v", "-p", "-c", cls]
            else:
                cmd = ["javap", "-v", "-p", "-c", "-cp", str(jar), cls]
            r = subprocess.run(cmd, capture_output=True)
            out = r.stdout.decode("utf-8", "replace")
            err = r.stderr.decode("utf-8", "replace")
            if r.returncode != 0:
                log_err("javap", "%s!%s" % (jar, cls), err.strip() or ("exit %d" % r.returncode))
            self._text[key] = out
        return self._text[key]

    def javap_p(self, jar, cls):
        cls = cls.replace("/", ".")
        key = (jar, cls, "-p")
        if key not in self._text:
            cmd = ["javap", "-p", "-cp", str(jar), cls] if jar is not None else ["javap", "-p", cls]
            r = subprocess.run(cmd, capture_output=True)
            out = r.stdout.decode("utf-8", "replace")
            err = r.stderr.decode("utf-8", "replace")
            if r.returncode != 0:
                log_err("javap-p", "%s!%s" % (jar, cls), err.strip() or ("exit %d" % r.returncode))
            self._text[key] = out
        return self._text[key]

    def javap_pc(self, jar, cls):
        cls = cls.replace("/", ".")
        key = (jar, cls, "-pc")
        if key not in self._text:
            cmd = ["javap", "-p", "-c", "-cp", str(jar), cls] if jar is not None else ["javap", "-p", "-c", cls]
            r = subprocess.run(cmd, capture_output=True)
            out = r.stdout.decode("utf-8", "replace")
            err = r.stderr.decode("utf-8", "replace")
            if r.returncode != 0:
                log_err("javap-pc", "%s!%s" % (jar, cls), err.strip() or ("exit %d" % r.returncode))
            self._text[key] = out
        return self._text[key]


# ---------------------------------------------------------------- javap 文本解析

def parse_javap_v(text):
    """返回 fields{name:decl_line}, methods[{name,header,instrs[(op,comment)]}], boot{idx:[handles]}, header"""
    lines = text.splitlines()
    fields = {}
    methods = []
    boot = {}
    consts = {}
    header = ""
    started = False
    cur = None
    in_boot = False
    boot_cur = None
    in_cp = False
    last_field = None
    for line in lines:
        if not started:
            if re.match(r"^(?:public |protected |private |final |abstract |static )*?(?:class|interface)\s+[\w.$]+", line):
                header = line.strip()
                started = True
            continue
        if line == "Constant pool:":
            in_cp = True
            continue
        if in_cp:
            if line.strip() == "":
                in_cp = False
            continue
        if line.startswith("BootstrapMethods:"):
            in_boot = True
            cur = None
            continue
        if in_boot:
            m = re.match(r"^  (\d+): #\d+ (REF_\w+) (.*)$", line)
            if m:
                boot_cur = int(m.group(1))
                boot[boot_cur] = []
                continue
            m = re.match(r"^\s+#\d+ (REF_\w+) (.+)$", line)
            if m and boot_cur is not None:
                boot[boot_cur].append(m.group(1) + " " + m.group(2))
            continue
        if re.match(r"^ {2}(?:static )?\{\};$", line):
            name = "<clinit>" if line.strip().startswith("static") else "<initblock>"
            cur = {"name": name, "header": line.strip(), "instrs": []}
            methods.append(cur)
            last_field = None
            continue
        if re.match(r"^ {2}\S.*\(.*\).*;$", line) and not line.startswith("    "):
            # 方法头
            before = line[:line.find("(")].strip()
            name = before.split()[-1] if before.split() else ""
            cur = {"name": name, "header": line.strip(), "instrs": []}
            methods.append(cur)
            last_field = None
            continue
        if cur is None:
            if line.startswith("    ConstantValue:") and last_field:
                consts[last_field] = line.split(":", 1)[1].strip()
                continue
            if re.match(r"^  \S.*;$", line):
                nm = line.rstrip()[:-1].strip().split()[-1] if line.rstrip()[:-1].strip() else ""
                if nm:
                    fields[nm] = line.strip()
                    last_field = nm
            continue
        m = re.match(r"^\s+(\d+): (\S+)\s*(.*)$", line)
        if m:
            rest = m.group(3)
            comment = rest.split("//", 1)[1].strip() if "//" in rest else ""
            cur["instrs"].append((m.group(2), comment))
    return {"fields": fields, "methods": methods, "boot": boot, "header": header, "consts": consts}


def field_generic_class(decl):
    """从字段声明中取 EntityType<X> 的 X（点分类名）。"""
    if not decl:
        return ""
    m = re.search(r"EntityType<\? extends ([\w.$]+)>", decl)
    if m:
        return m.group(1)
    m = re.search(r"EntityType<([\w.$]+)>", decl)
    if m:
        return m.group(1)
    m = re.search(r"EntityType<([\w.$]+)\?>", decl)
    if m:
        return m.group(1)
    return ""


def _target_class(target):
    """'a/b/C.m:(...)V' -> ('a/b/C', 'm', '(...)V')"""
    meth_desc = target.split(" ", 1)[-1]
    md = meth_desc.split(":", 1)
    if "." not in md[0]:
        return None, None, None
    cls, meth = md[0].rsplit(".", 1)
    desc = md[1] if len(md) > 1 else ""
    return cls, meth, desc


def resolve_in_method(ci, jar, text, parsed, meth_name, depth=0):
    if depth > 5:
        return ""
    for m in parsed["methods"]:
        if m["name"] != meth_name:
            continue
        # 直接 invokedynamic（EntityFactory / Builder.of 的 create）
        for op, com in m["instrs"]:
            if op == "invokedynamic":
                mm = re.search(r"InvokeDynamic #(\d+):", com)
                if mm:
                    res = resolve_bootstrap(ci, jar, parsed, int(mm.group(1)), depth + 1)
                    if res:
                        return res
        # new X + invokespecial X.<init>
        for op, com in m["instrs"]:
            if op == "new":
                mm = re.search(r"class ([\w/$]+)", com)
                if mm:
                    cls = mm.group(1).replace("/", ".")
                    if not (cls.startswith("java.") or cls.startswith("net.minecraft.world.entity.EntityType")
                            or cls.endswith("EntityType$Builder") or cls.startswith("net.minecraft.world.entity.ai")):
                        return cls
        # 跟着 invokestatic 返回 EntityType 的工厂方法
        for op, com in m["instrs"]:
            if op == "invokestatic" and com.startswith("Method ") and com.endswith("Lnet/minecraft/world/entity/EntityType;"):
                tgt = com[len("Method "):]
                cls_s, meth, desc = _target_class(tgt)
                if cls_s:
                    t2 = text if cls_s.replace("/", ".") == cur_class_of(parsed) else ci.javap_v(jar, cls_s.replace("/", "."))
                    p2 = parse_javap_v(t2)
                    res = resolve_in_method(ci, jar, t2, p2, meth, depth + 1)
                    if res:
                        return res
    return ""


def cur_class_of(parsed):
    h = parsed["header"]
    m = re.search(r"(?:class|interface)\s+([\w.$]+)", h)
    return m.group(1) if m else ""


def resolve_bootstrap(ci, jar, parsed, boot_idx, depth=0):
    if depth > 5:
        return ""
    for h in parsed["boot"].get(boot_idx, []):
        kind, _, target = h.partition(" ")
        cls_s, meth, desc = _target_class(target)
        if not cls_s:
            continue
        cls = cls_s.replace("/", ".")
        if kind == "REF_newInvokeSpecial":
            if cls.startswith("java.") or cls.startswith("net.minecraft.world.entity.EntityType"):
                continue
            return cls
        if kind in ("REF_invokeStatic", "REF_invokeVirtual", "REF_invokeSpecial", "REF_invokeInterface"):
            if cls == cur_class_of(parsed):
                t2, p2 = parsed, parsed
            else:
                t2 = ci.javap_v(jar, cls)
                p2 = parse_javap_v(t2)
            res = resolve_in_method(ci, jar, t2, p2, meth, depth + 1)
            if res:
                return res
    return ""


def parse_rl_holder(ci, jar, holder_entry, field_name, literal_map):
    """解析 ResourceLocation 持有类的字段 -> 字符串常量（返回匹配到的 short id 或 ''）。"""
    cls = holder_entry.replace("/", ".")
    text = ci.javap_v(jar, cls)
    p = parse_javap_v(text)
    for m in p["methods"]:
        pending = []
        for op, com in m["instrs"]:
            if op in ("ldc", "ldc_w") and com.startswith("String "):
                s = com[7:].strip()
                if s:
                    pending.append(s)
            elif op == "putstatic":
                mm = re.search(r"Field ([\w$]+):", com)
                if mm and mm.group(1) == field_name:
                    for s in reversed(pending):
                        if s in literal_map:
                            return literal_map[s]
                    pending = []
                else:
                    pending = []
    return ""


def find_registry_mapping(ci, jar, ns, new_shorts, existing_shorts):
    targets = list(new_shorts) + [s for s in existing_shorts if s not in new_shorts]
    literal_map = {}
    for s in targets:
        literal_map[s] = s
        literal_map[ns + ":" + s] = s
    target_set = set(targets)
    candidates = []
    for entry in ci.names(jar):
        try:
            ss = ci.cp_strings(jar, entry)
        except Exception as e:
            log_err("cp", "%s!%s" % (jar, entry), e)
            continue
        if any("entity/EntityType" in s for s in ss) and any(("DeferredRegister" in s or "EntityType$Builder" in s) for s in ss):
            cnt = sum(1 for s in ss if s in literal_map)
            simple = entry.rsplit("/", 1)[-1]
            if cnt or re.search(r"Entit|Registr", simple):
                candidates.append((-cnt, entry))
    candidates.sort()
    mapping = {}
    for _, entry in candidates:
        cls = entry[:-6].replace("/", ".")
        text = ci.javap_v(jar, cls)
        p = parse_javap_v(text)
        if not p["header"]:
            continue
        # 第一遍：clinit 中 literal/getstatic RL ... putstatic FIELD
        for m in p["methods"]:
            pending_id = ""
            pending_rl = None
            pending_idy = []
            for op, com in m["instrs"]:
                if op in ("ldc", "ldc_w", "ldc2_w") and com.startswith("String "):
                    s = com[7:].strip()
                    if s in literal_map:
                        pending_id = literal_map[s]
                elif op == "getstatic" and "ResourceLocation;" in com:
                    mm = re.search(r"Field ([\w/$]+)\.([\w$]+):Lnet/minecraft/resources/ResourceLocation;", com)
                    if mm:
                        pending_rl = (mm.group(1), mm.group(2))
                elif op == "invokedynamic":
                    mm = re.search(r"InvokeDynamic #(\d+):", com)
                    if mm:
                        pending_idy.append(int(mm.group(1)))
                elif op == "putstatic":
                    mm = re.search(r"Field ([\w$]+):", com)
                    if mm:
                        field = mm.group(1)
                        idv = pending_id
                        if not idv and pending_rl:
                            idv = parse_rl_holder(ci, jar, pending_rl[0], pending_rl[1], literal_map)
                        if idv and idv in target_set and idv not in mapping:
                            ecls = field_generic_class(p["fields"].get(field, ""))
                            src = "field-signature"
                            if not ecls:
                                for bi in reversed(pending_idy):
                                    ecls = resolve_bootstrap(ci, jar, p, bi)
                                    if ecls:
                                        src = "bootstrap"
                                        break
                            if ecls:
                                mapping[idv] = {"cls": ecls, "field": field, "registry": cls, "entry": entry, "via": src}
                        pending_id = ""
                        pending_rl = None
                        pending_idy = []
        # 第二遍：任意方法中 literal 后 15 条指令内出现 invokedynamic -> bootstrap 解析
        for m in p["methods"]:
            ins = m["instrs"]
            for i, (op, com) in enumerate(ins):
                if op in ("ldc", "ldc_w") and com.startswith("String "):
                    s = com[7:].strip()
                    idv = literal_map.get(s)
                    if not idv or idv in mapping:
                        continue
                    for op2, com2 in ins[i:i + 15]:
                        if op2 == "invokedynamic":
                            mm = re.search(r"InvokeDynamic #(\d+):", com2)
                            if mm:
                                ecls = resolve_bootstrap(ci, jar, p, int(mm.group(1)))
                                if ecls:
                                    mapping[idv] = {"cls": ecls, "field": "", "registry": cls, "entry": entry, "via": "bootstrap"}
                                    break
        # 第三遍：字段/引导解析出的类名与实体 id 匹配（记录但标记 via）
        for idv in targets:
            if idv in mapping:
                continue
            nid = norm_key(idv)
            hit = []
            for fname, decl in p["fields"].items():
                e = field_generic_class(decl)
                if not e:
                    continue
                simple = e.rsplit(".", 1)[-1]
                simple_n = norm_key(re.sub(r"Entity$", "", simple))
                if simple_n == nid:
                    hit.append((fname, e))
            if hit:
                mapping[idv] = {"cls": hit[0][1], "field": hit[0][0], "registry": cls, "entry": entry,
                                "via": "field-name-heuristic"}
    # 第四遍：纯类名兜底
    all_names = ci.names(jar)
    for idv in targets:
        if idv in mapping:
            continue
        nid = norm_key(idv)
        hit = []
        for entry in all_names:
            simple = entry.rsplit("/", 1)[-1][:-6]
            if simple.startswith(nid) and entry:
                s2 = norm_key(re.sub(r"Entity$", "", simple))
                if s2 == nid:
                    hit.append(entry)
        if len(hit) == 1:
            mapping[idv] = {"cls": hit[0][:-6].replace("/", "."), "field": "", "registry": "", "entry": hit[0],
                            "via": "class-name-fallback"}
    return mapping


# ---------------------------------------------------------------- 原版 JAR / 语言 / 贴图

def find_vanilla_jar(repo_root):
    cands = []
    home = pathlib.Path.home()
    roots = [
        home / ".gradle" / "caches" / "neoformruntime" / "intermediate_results",
        pathlib.Path(repo_root) / ".gradle" / "local-home" / "caches" / "neoformruntime" / "intermediate_results",
    ]
    for root in roots:
        if not root.is_dir():
            continue
        for p in sorted(root.glob("compiledWithNeoForge_*_output.jar"), key=lambda x: x.name):
            try:
                with zipfile.ZipFile(p) as z:
                    if "net/minecraft/world/entity/monster/warden/Warden.class" in z.namelist():
                        cands.append(p)
            except Exception as e:
                log_err("vanilla-jar", p, e)
    return cands[0] if cands else None


_LANG_CACHE = {}


def read_lang_for(ji, jar, ns):
    key = (jar, ns)
    if key in _LANG_CACHE:
        return _LANG_CACHE[key]
    d = {}
    try:
        z = ji.zf(jar)
        nm = "assets/%s/lang/zh_cn.json" % ns
        if nm in z.namelist():
            raw = z.read(nm).decode("utf-8-sig")
            d = json.loads(strip_json_comments(raw))
    except Exception as e:
        log_err("lang", "%s!%s" % (jar, nm), e)
    _LANG_CACHE[key] = d
    return d


def zh_name_for(ji, jar, ns, short, eid=None):
    d = read_lang_for(ji, jar, ns)
    key = "entity.%s.%s" % (ns, short)
    v = d.get(key)
    if not v and eid:
        v = d.get("entity.%s" % eid)
    return v if v else "待核"


def _norm_tex(ns, s, entries):
    if s.startswith(ns + ":"):
        rel = s.split(":", 1)[1]
    elif s.startswith("assets/"):
        rel = s[len("assets/%s/" % ns):] if s.startswith("assets/%s/" % ns) else s
    else:
        rel = s
    if "/" not in rel:
        ms = [n for n in entries if n.rsplit("/", 1)[-1] == rel]
        if len(ms) == 1:
            rel = ms[0][len("assets/%s/" % ns):]
        else:
            return ""
    if not rel.startswith("textures/"):
        return ""
    return ns + ":" + rel


EXTRA_INPUT_FILES = []


def zh_lookup(ji, jar, ns, short, eid=None):
    """先读模组 JAR 的 zh_cn；缺键时回退实例 resourcepacks 里的 zh_cn（只读）。返回 (name, evidence)。"""
    if jar is not None:
        d = read_lang_for(ji, jar, ns)
        for key in ("entity.%s.%s" % (ns, short), "entity.%s" % eid if eid else ""):
            if key and d.get(key):
                return d[key], "jar:assets/%s/lang/zh_cn.json#%s" % (ns, key)
    rp_root = ji.mods_dir.parent / "resourcepacks"
    if rp_root.is_dir():
        for rp in sorted([x for x in rp_root.iterdir() if x.is_dir()], key=lambda x: x.name):
            f = rp / "assets" / ns / "lang" / "zh_cn.json"
            if not f.is_file():
                continue
            d2, err = load_json_file(f)
            if not isinstance(d2, dict):
                continue
            for key in ("entity.%s.%s" % (ns, short), "entity.%s" % eid if eid else ""):
                if key and d2.get(key):
                    if str(f) not in [str(x[0]) for x in EXTRA_INPUT_FILES]:
                        EXTRA_INPUT_FILES.append((f, f.relative_to(ji.mods_dir.parent).as_posix()))
                    return d2[key], "resourcepack:%s!assets/%s/lang/zh_cn.json#%s" % (rp.name, ns, key)
    return "待核", ""


def resolve_texture(ci, ji, jar, ns, short, cls):
    z = ji.zf(jar)
    entries = [n for n in z.namelist()
               if (n.startswith("assets/%s/textures/entity/" % ns) or n.startswith("assets/%s/textures/entities/" % ns))
               and n.endswith(".png")]
    simple = cls.rsplit(".", 1)[-1] if cls else ""
    STOP = {"entity", "entities", "renderer", "model", "layer", "boss", "mob", "texture", "textures", "part"}
    words = set()
    for t in (short, simple, re.sub(r"Entity$", "", simple)):
        s2 = re.sub(r"([a-z0-9])([A-Z])", r"\1_\2", t).lower()
        for w in re.split(r"[^a-z0-9]+", s2):
            if len(w) >= 4 and w not in STOP:
                words.add(w)
    toks = set(re.sub(r"[^a-z0-9]", "", t.lower()) for t in (short, simple, re.sub(r"Entity$", "", simple)) if t)
    toks.discard("")
    internal = cls.replace(".", "/") if cls else ""
    stem_to_full = {}
    for n in entries:
        stem_to_full[n.rsplit("/", 1)[-1][:-4]] = ns + ":" + n[len("assets/%s/" % ns):]
    BAD = ("emissive", "glowing", "glow", "phase2", "invuln", "invulnerable", "crack", "damaged", "layer",
           "eye", "overlay", "beam", "explosion", "exploding", "halo", "flare", "trail", "ring", "cocoon",
           "dormant", "peashooter", "sword", "noise", "_vfx", "/vfx/", "_ray", "ray_", "prepare", "ice_rock",
           "fire_rock", "_tail", "_dormant", "dead", "dying", "hurt", "ghost", "crown")

    def score_cand(full, source_class, primary_method):
        low = full.lower()
        if not ("textures/entity/" in low or "textures/entities/" in low):
            return None
        dirs = low.split("/")[:-1]
        if any(x in ("banner", "shield", "model", "boss_bar", "gui", "item", "block", "blockentity", "armor", "proj") for x in dirs):
            return None
        base = low.rsplit("/", 1)[-1]
        bn = base[:-4] if base.endswith(".png") else base
        bnn = re.sub(r"[^a-z0-9]", "", bn)
        ps = low.split("/")
        par = re.sub(r"[^a-z0-9]", "", ps[-2]) if len(ps) >= 2 else ""
        sc = 0
        if bnn in toks:
            sc += 50
        if par in toks:
            sc += 20
        if any(t and t in bnn for t in toks):
            sc += 30
        for w in words:
            if w in bn:
                sc += 4
        sc += 10
        if "phase1" in bn:
            sc += 8
        for kw in BAD:
            if kw in bn or kw in low:
                sc -= 30
        en = re.sub(r"[^a-z0-9]", "", source_class.rsplit("/", 1)[-1].split(".")[0].lower()) if source_class else ""
        if any(t and t in en for t in toks):
            sc += 15
        if primary_method:
            sc += 12
        return (sc, len(full), full)

    renderers = []
    seen_r = set()
    for e in ci.names(jar):
        if not e.endswith("Renderer.class") or "$" in e.rsplit("/", 1)[-1]:
            continue
        if internal:
            try:
                ss = ci.cp_strings(jar, e)
            except Exception as ex:
                log_err("cp", "%s!%s" % (jar, e), ex)
                ss = []
            if any(("L" + internal + ";") in x for x in ss):
                renderers.append((0, e))
                seen_r.add(e)
                continue
        bn = re.sub(r"[^a-z0-9]", "", e.rsplit("/", 1)[-1][:-6].lower())
        if any(t and (t in bn or (len(bn) >= 4 and bn in t)) for t in toks):
            if e not in seen_r:
                renderers.append((1, e))
                seen_r.add(e)
    renderers.sort()
    cands = []
    for _, e in renderers[:10]:
        pr = parse_javap_v(ci.javap_pc(jar, e[:-6].replace("/", ".")))
        for m in pr["methods"]:
            prim = "getTextureLocation" in m["name"]
            for op, com in m["instrs"]:
                if op in ("ldc", "ldc_w") and com.startswith("String "):
                    s = com[7:].strip()
                    full = ""
                    if ".png" in s:
                        full = _norm_tex(ns, s, entries)
                    elif s in stem_to_full:
                        full = stem_to_full[s]
                    if full:
                        sc = score_cand(full, e, prim)
                        if sc:
                            cands.append((-sc[0] - 5, sc[1], full, "renderer:%s" % e))
    for e in ci.names(jar):
        if not e.endswith(".class"):
            continue
        try:
            ss = ci.cp_strings(jar, e)
        except Exception as ex:
            log_err("cp", "%s!%s" % (jar, e), ex)
            continue
        for s in ss:
            if not s.endswith(".png"):
                continue
            sl = s.lower()
            if not any(w in sl for w in words):
                continue
            full = _norm_tex(ns, s, entries)
            if not full:
                continue
            sc = score_cand(full, e, False)
            if sc:
                cands.append((-sc[0], sc[1], full, "cp:%s!%s" % (e, s)))
    for n in entries:
        full = ns + ":" + n[len("assets/%s/" % ns):]
        low = full.lower()
        snack = low.rsplit("/", 1)[-1]
        bn0 = snack[:-4] if snack.endswith(".png") else snack
        bnn0 = re.sub(r"[^a-z0-9]", "", bn0)
        ps0 = low.split("/")
        par0 = re.sub(r"[^a-z0-9]", "", ps0[-2]) if len(ps0) >= 2 else ""
        if not (bnn0 in toks or par0 in toks or any(t and t in bnn0 for t in toks) or any(w in bn0 for w in words)):
            continue
        sc0 = score_cand(full, "", False)
        if sc0:
            cands.append((-sc0[0] - 1, sc0[1], full, "asset-entry:" + n))
    if cands:
        cands.sort()
        return cands[0][2], cands[0][3]
    cands2 = []
    for n in entries:
        bn = re.sub(r"[^a-z0-9]", "", n.rsplit("/", 1)[-1][:-4].lower())
        parts = n.split("/")
        parent = re.sub(r"[^a-z0-9]", "", parts[-2].lower()) if len(parts) >= 2 else ""
        if any(t and (t == bn or t == parent or (len(bn) >= 4 and bn in t) or (len(t) >= 4 and t in bn)) for t in toks):
            cands2.append(n)
    if len(cands2) == 1:
        return ns + ":" + cands2[0][len("assets/%s/" % ns):], "asset-entry:" + cands2[0]
    if len(cands2) > 1:
        exact = [n for n in cands2 if re.sub(r"[^a-z0-9]", "", n.rsplit("/", 1)[-1][:-4].lower()) in toks]
        if len(exact) == 1:
            return ns + ":" + exact[0][len("assets/%s/" % ns):], "asset-entry:" + exact[0]
        return "待核", "asset-candidates:" + "|".join(cands2[:4])
    return "待核", "no-texture-match"

def read_vanilla_lang():
    home = pathlib.Path.home()
    idx = home / ".gradle" / "caches" / "neoformruntime" / "assets" / "indexes" / "17.json"
    d = {}
    try:
        data = json.loads(idx.read_text(encoding="utf-8"))
        obj = data.get("objects", {}).get("minecraft/lang/zh_cn.json")
        if obj:
            p = home / ".gradle" / "caches" / "neoformruntime" / "assets" / "objects" / obj["hash"][:2] / obj["hash"]
            d = json.loads(p.read_text(encoding="utf-8-sig"))
    except Exception as e:
        log_err("vanilla-lang", idx, e)
    return d


# ---------------------------------------------------------------- 原生属性

ICONST = {"iconst_m1": -1, "iconst_0": 0, "iconst_1": 1, "iconst_2": 2, "iconst_3": 3, "iconst_4": 4, "iconst_5": 5}
DCONST = {"dconst_0": 0.0, "dconst_1": 1.0, "fconst_0": 0.0, "fconst_1": 1.0, "fconst_2": 2.0}


def const_value(op, com):
    if op in ICONST:
        return ICONST[op]
    if op in DCONST:
        return DCONST[op]
    if op in ("ldc", "ldc_w", "ldc2_w"):
        m = re.search(r"(?:double|float|int|long) ([0-9eE+.-]+)", com)
        if m:
            try:
                return float(m.group(1))
            except ValueError:
                return None
    return None


def fmt_num(v):
    try:
        f = float(v)
        if f.is_integer():
            return str(int(f))
        return ("%.6f" % f).rstrip("0").rstrip(".")
    except Exception:
        return str(v)


def extract_attributes(ci, jar, cls):
    text = ci.javap_pc(jar, cls)
    res = {"attrs": {}, "methods": [], "chosen": "", "error": ""}
    if not text:
        res["error"] = "javap failed"
        return res
    pr = parse_javap_v(text)
    methods = pr["methods"]
    per_method = {}
    for m in methods:
        if not any("AttributeSupplier$Builder.add" in c for _, c in m["instrs"]):
            continue
        attrs = {}
        cur = None
        for op, com in m["instrs"]:
            if op == "getstatic" and com.startswith("Field net/minecraft/world/entity/ai/attributes/Attributes."):
                cur = com.split("Attributes.", 1)[1].split(":", 1)[0]
                continue
            if cur is None:
                continue
            v = const_value(op, com)
            if v is not None:
                attrs.setdefault(cur, fmt_num(v))
                cur = None
                continue
            if op in ("dload_0", "dload_1", "dload_2", "dload_3"):
                attrs.setdefault(cur, "@" + op.split("_")[1])
                cur = None
                continue
            if op == "invokevirtual" and "AttributeSupplier$Builder.add" in com:
                attrs.setdefault(cur, "待核")
                cur = None
        if attrs:
            per_method[m["name"]] = attrs
    order = sorted(per_method, key=lambda n: (0 if "create" in n.lower() else 1, n))
    chosen = order[0] if order else ""
    attrs = dict(per_method.get(chosen, {}))
    if attrs and any(str(v).startswith("@") for v in attrs.values()):
        slot_map = {"0": 0, "2": 1, "1": 1, "3": 2, "4": 3}
        for m in methods:
            if "AttributeSupplier$Builder" not in m["header"] or m["name"] == chosen:
                continue
            ins = m["instrs"]
            consts = []
            for i, (op, com) in enumerate(ins):
                v = const_value(op, com)
                if v is not None:
                    consts.append(v)
                if op == "invokestatic" and re.search(r"Method (?:[\w/$]+\.)?" + re.escape(chosen) + r":\(DD\)", com):
                    if len(consts) >= 2:
                        args = consts[-2:]
                        for k, v in list(attrs.items()):
                            if str(v).startswith("@"):
                                idx = slot_map.get(str(v)[1:])
                                if idx is not None and idx < len(args):
                                    attrs[k] = fmt_num(args[idx])
                    break
            if not any(str(v).startswith("@") for v in attrs.values()):
                res["chosen"] = m["name"] + "->" + chosen
                break
        else:
            res["chosen"] = chosen
    else:
        res["chosen"] = chosen
    res["attrs"] = attrs
    res["methods"] = order
    return res


def extract_attributes_from_event(ci, jar, registry_cls, field_to_id):
    text = ci.javap_pc(jar, registry_cls)
    out = {}
    if not text:
        return out
    pr = parse_javap_v(text)
    for m in pr["methods"]:
        ins = m["instrs"]
        if not any("EntityAttributeCreationEvent.put" in c for _, c in ins):
            continue
        block = []
        for op, com in ins:
            block.append((op, com))
            if op == "invokevirtual" and "EntityAttributeCreationEvent.put" in com:
                field = ""
                for op2, com2 in reversed(block):
                    if op2 == "getstatic":
                        mm = re.search(r"Field ([\w$]+):Ljava/util/function/Supplier;", com2)
                        if mm:
                            field = mm.group(1)
                            break
                attrs = {}
                cur = None
                for op2, com2 in block:
                    if op2 == "getstatic" and com2.startswith("Field net/minecraft/world/entity/ai/attributes/Attributes."):
                        cur = com2.split("Attributes.", 1)[1].split(":", 1)[0]
                    elif cur:
                        v = const_value(op2, com2)
                        if v is not None:
                            attrs.setdefault(cur, fmt_num(v))
                            cur = None
                        elif op2 == "invokevirtual" and "AttributeSupplier$Builder.add" in com2:
                            attrs.setdefault(cur, "待核")
                            cur = None
                if field and field in field_to_id and attrs:
                    out[field_to_id[field]] = attrs
                block = []
    return out


# ---------------------------------------------------------------- 行为/借体风险提取

T_SLEEP = re.compile(r"(?i)(sleep|dormant|awake|awaken|hibernat|resting|inactive|activated|activation|spawnanim|spawnstate|spawning|emerging|is_?spawn|spawn_?delay|spawn_?tick|spawn_?timer|dormancy|is_?spawned|spawn_?phase)")
PART_CLASS_RE = re.compile(r"(?:^|[A-Z][A-Za-z0-9_]*)(?:Part|PartEntity|Segment|SegmentEntity|Tentacle|TentacleEntity|Hand|Head|Tail|Neck|Wing|Coil|Jaw|Claw|Body)(?:Entity)?\d*$")
PART_TOKENS = {"part", "parts", "segment", "segments", "body", "bodies", "neck", "tail", "hand", "hands", "head", "heads", "tentacle", "tentacles", "wing", "wings", "coil", "coils", "jaw", "jaws", "claw", "claws"}


def name_tokens(n):
    s2 = re.sub(r"([a-z0-9])([A-Z])", r"\1_\2", n)
    return [t.lower() for t in re.split(r"[_$]+", s2) if t]


def has_part_token(n):
    return any(t in PART_TOKENS for t in name_tokens(n))
T_HOME = re.compile(r"(?i)(home|anchor|origin|spawnpos|spawnpoint|spawn_pos|spawn_point|center|centre|arena|leash|patrol|staypos|returnpos|targetpos|retreat|territory|basepos|postpos|fightpos|startpos|spawnorigin|homepos|homing|respawns)")
T_COOLDOWN = re.compile(r"(?i)(cooldown|cooldownticks|attackdelay|attack_?delay|skill_?tt|shoot_?tt|charge_?tt|throw_?tt|fire_?tt|summon_?tt|heal_?tt|teleport_?tt|interval|timer|delay)")
T_PHASE = re.compile(r"(?i)(phase|invuln|invulnerab|immune|shield|teleport|invisible|hardmode|is_?act|active_?skill|act_?cooldown|damage_?cap|no_?damage|protected|enraged|transform|finalform|stage|dormant|deadly)")
T_BOSSBAR = re.compile(r"(?i)(bossevent|bossbar|boss_bar|boss_event|music|bossevent|bosstitle)")
T_MOVE = re.compile(r"(?i)(nogra?vity|no_?gravity|nophysics|noclip|flying|fly|swim|water|aquatic|breath|pushed|persistence|invulnerable|speed|gravity)")
T_PART = re.compile(r"(?i)(Part|Segment|Body|Neck|Tail|Hand|Head|Tentacle|Wing|Coil|Jaw|Claw|Piece|Joint)")
T_PROGRESSION = re.compile(r"(?i)(KillBoard|prepareHardmode|startHardmode|hardmode|EndDragonFight|DragonFight|createEndPlatform|EndGateway|setDragonFight|progression|worldprogress)")
T_GRIEF_CALLS = ("destroyBlock", "explode", "setBlock", "removeBlock", "setBlockAndUpdate", "dropResources",
                 "destroyBlockProgress", "setChunkModified", "updateNeighborsAt", "setDayTime", "setWeather",
                 "KillBoard", "prepareHardmode", "startHardmode", "EndDragonFight", "createEndPlatform", "EndGateway",
                 "setDragonFight", "tryRespawn", "convertTo")
GRIEF_EXACT = {"destroyBlock", "explode", "setBlock", "removeBlock", "setBlockAndUpdate", "dropResources", "destroyBlockProgress", "setChunkModified", "updateNeighborsAt", "setDayTime", "setWeatherParameters", "setWeather", "convertTo", "tryRespawn", "createEndPlatform", "setDragonKilled", "updateDragon", "getDragonFight", "setDragonFight", "prepareHardmode", "startHardmode"}
T_FORCED_RETURN = re.compile(r"(?i)(isOutsideHomeRange|goHome|returnHome|teleportHome|homeRadius|homePos|checkDespawn|setHome|forceReturn|returnToHome|backToHome|OutsideHomeRange|TeleportHome|ReturnToHome|tickTeleportHome)")


def _extract_extends(header):
    m = re.search(r"extends ([\w.$]+)", header)
    return m.group(1) if m else ""


def _short_call(com):
    m = re.search(r"(?:Method|InterfaceMethod) ([\w/$]+)\.([\w$<>]+):", com)
    if m:
        return m.group(1).rsplit("/", 1)[-1] + "." + m.group(2)
    return ""


def collect_behavior_classes(ci, jar, cls):
    entries = ci.names(jar)
    entry_set = set(entries)
    base = cls.replace(".", "/")
    out = []
    seen = set()

    def add(e):
        if e in entry_set and e not in seen:
            out.append(e)
            seen.add(e)

    add(base + ".class")
    for e in entries:
        if e.startswith(base + "$") and e.endswith(".class"):
            add(e)
    cur = cls
    for _ in range(6):
        pr = parse_javap_v(ci.javap_v(jar, cur))
        sup = _extract_extends(pr["header"])
        if not sup or sup.startswith("net.minecraft.") or sup.startswith("java."):
            break
        se = sup.replace(".", "/") + ".class"
        if se not in entry_set:
            break
        add(se)
        cur = sup
    parsed = {e: parse_javap_v(ci.javap_v(jar, e[:-6].replace("/", "."))) for e in list(out)}
    entity_entries = set(e for e in out if e == base + ".class" or e.startswith(base + "$"))
    refs = set()
    for e, pr in parsed.items():
        if e not in entity_entries:
            continue
        for m in pr["methods"]:
            for op, com in m["instrs"]:
                for mm in re.finditer(r"class ([\w/$]+)", com):
                    refs.add(mm.group(1))
                mm = re.match(r"(?:Method|InterfaceMethod|Field) ([\w/$]+)", com)
                if mm:
                    refs.add(mm.group(1))
    for r in sorted(refs):
        re_ = r + ".class"
        base_simple = r.rsplit("/", 1)[-1]
        if re_ in entry_set and re_ not in seen and PART_CLASS_RE.search(base_simple) and len(out) < 36:
            add(re_)
    return out


def analyze_behavior(ci, jar, cls):
    entries = collect_behavior_classes(ci, jar, cls)
    fields = {}
    consts = {}
    methods = []
    for e in entries:
        pr = parse_javap_v(ci.javap_v(jar, e[:-6].replace("/", ".")))
        owner = e.split("/")[-1][:-6].split("$")[-1]
        for n, d in pr["fields"].items():
            fields.setdefault(n, (d, owner))
        for n, val in pr["consts"].items():
            consts.setdefault(n, val)
        for m in pr["methods"]:
            methods.append((owner, m["name"], m["header"], m["instrs"], e))
    res = {
        "sleep": [], "home": [], "cooldown": [], "multipart": [], "phase": [], "grief": [],
        "bossbar": [], "movement": [], "progression": [], "forced_return": [], "long_cooldown": [],
        "part_classes": [], "entries": entries, "field_count": len(fields), "method_count": len(methods),
    }

    def uniq(seq, cap=12):
        out = []
        for x in seq:
            if x and x not in out:
                out.append(x)
        return out[:cap], len(uniq_all(seq))

    def uniq_all(seq):
        out = []
        for x in seq:
            if x and x not in out:
                out.append(x)
        return out

    for n, (d, owner) in sorted(fields.items()):
        tag = n if owner in (cls.rsplit(".", 1)[-1], cls.rsplit(".", 1)[-1].split("$")[-1]) else owner + "." + n
        if T_SLEEP.search(n):
            res["sleep"].append("f:" + tag)
        if T_HOME.search(n):
            res["home"].append("f:" + tag)
        if T_COOLDOWN.search(n):
            res["cooldown"].append("f:" + tag)
            cv = consts.get(n, "")
            m = re.search(r"int (-?\d+)", cv)
            if m and int(m.group(1)) >= 60:
                res["long_cooldown"].append("%s=%s" % (tag, m.group(1)))
        if T_PHASE.search(n):
            res["phase"].append("f:" + tag)
        if T_BOSSBAR.search(n) or re.search(r"(?i)(BossEvent|BossBar|ServerBossEvent|CustomBossEvent|LerpedBossBar)", d):
            res["bossbar"].append("f:" + tag)
        if T_MOVE.search(n):
            res["movement"].append("f:" + tag)
        dtype = d.rsplit(None, 1)[0] if d else ""
        if has_part_token(n) and re.search(r"(?i)(Part|Segment|Body|Neck|Tail|Hand|Tentacle|Wing|Coil|Jaw|Claw)", dtype) and "Accessor" not in dtype and (
                "[]" in d or "List<" in d or "Optional<" in d):
            res["multipart"].append("f:" + tag)
    base_entry = cls.replace(".", "/") + ".class"
    base_prefix = cls.replace(".", "/") + "$"
    for owner, mname, hdr, instrs, entry in methods:
        entity_scope = entry == base_entry or entry.startswith(base_prefix)
        mt = owner + "." + mname
        if mname in ("isInvulnerableTo", "setInvulnerable", "invulnerable", "getPhase", "setPhase", "nextPhase", "changePhase", "isPhase") or re.search(r"(?i)(setPhase|nextPhase|changePhase|isInvulnerableTo|invulnerable|setInvulnerable)", mname):
            res["phase"].append("m:" + mt)
        if T_BOSSBAR.search(mname):
            res["bossbar"].append("m:" + mt)
        if T_FORCED_RETURN.search(mname):
            res["forced_return"].append("m:" + mt)
        if re.match(r"(?i)(isOutsideHomeRange|goHome|returnHome|teleportHome|checkDespawn|tickTeleportHome)", mname):
            res["forced_return"].append("m:" + mt)
        if T_SLEEP.search(mname) and re.search(r"(?i)(set|is|start|awake|dormant|spawn|init)", mname):
            res["sleep"].append("m:" + mt)
        for op, com in instrs:
            if not com:
                continue
            if op in ("invokestatic", "invokevirtual", "invokeinterface", "invokespecial"):
                sc = _short_call(com)
                if sc:
                    cal = sc.split(".", 1)[1]
                    if cal in GRIEF_EXACT or any(g in sc for g in ("KillBoard", "EndDragonFight", "DragonFight", "EndGateway", "Hardmode")):
                        res["grief"].append("%s->%s" % (mt, sc))
                        if T_PROGRESSION.search(cal) or T_PROGRESSION.search(sc):
                            res["progression"].append("%s->%s" % (mt, sc))
                    if cal in ("setNoGravity", "noPhysics", "setInvulnerable", "setPersistenceRequired", "canBreatheUnderwater",
                               "isPushedByFluid", "setCanFloat", "setRemoveWhenFarAway", "shouldDespawnInPeaceful", "setSpeed"):
                        res["movement"].append("%s->%s" % (mt, sc))
                    if re.search(r"(?i)(BossEvent|BossBar|ServerBossEvent|CustomBossEvent|playMusic|MusicManager|setBossBar)", sc):
                        res["bossbar"].append("%s->%s" % (mt, sc))
                    if re.search(r"(?i)(setHome|homePos|outsideHomeRange|teleportHome|returnHome|checkDespawn|shouldDespawn)", cal):
                        res["forced_return"].append("%s->%s" % (mt, sc))
                    if re.search(r"(?i)(KillBoard|Hardmode)", sc) or re.search(r"(?i)(KillBoard|Hardmode)", com):
                        if not T_PROGRESSION.search(sc):
                            res["progression"].append("%s->%s" % (mt, sc))
            if entity_scope and "class " in com and "EntityType" not in com:
                mm = re.search(r"class ([\w/$]+)", com)
                if mm:
                    bn = mm.group(1).rsplit("/", 1)[-1]
                    if PART_CLASS_RE.search(bn):
                        res["part_classes"].append(bn)
    for e in entries:
        if e.startswith(base_prefix):
            bn = e.rsplit("$", 1)[-1][:-6]
            if PART_CLASS_RE.search(bn):
                res["part_classes"].append(bn)
    out = {}
    for k in ("sleep", "home", "cooldown", "multipart", "phase", "grief", "bossbar", "movement", "progression", "forced_return", "long_cooldown", "part_classes"):
        vals, total = uniq(res[k], 12)
        out[k] = "；".join(vals) + ("；…(+%d)" % (total - len(vals)) if total > len(vals) else "") if vals else "未检出"
        out[k + "_raw"] = res[k]
    out["entries"] = entries
    return out


# ---------------------------------------------------------------- 输出与主流程

COMPAT_COLS = ["entity_id", "zh_cn_name", "mod_id", "source_jar", "entity_class", "superclass",
               "has_entitytype_level_ctor", "primary_texture_static", "sleep_or_dormant_fields",
               "home_or_anchor_fields", "cooldown_fields", "multipart_or_segment_info",
               "phase_or_invuln_traps", "grief_or_world_side_effects", "bossbar_or_music_fields",
               "movement_or_water_flags", "borrow_risk_tier", "confluence_candidate", "evidence_source", "notes"]
ELEMENT_COLS = ["entity_id", "zh_cn_name", "mod_id", "is_existing_13", "in_bosses_json", "boss_tier",
                "attacker_elements_datapack", "entity_weaknesses_datapack", "native_hp_static",
                "native_armor_static", "native_attack_static", "suggested_primary_element",
                "confluence_candidate", "evidence_source", "notes"]
TIER_A = "A-直连"
TIER_B = "B-需init"
TIER_C = "C-需每tick干预"
TIER_D = "D-多体/高危"

# 人工复核后的定级覆盖（每项注明字节码证据；自动化信号仍保留在列中）
TIER_OVERRIDES = {}
TEXTURE_OVERRIDES = {
    "thedecay:mirror_of_rancor": ("待核", "renderer:com/thedecay/client/MirrorRenderer.class#getTextureLocation 条件贴图 mirror_butterfly.png|mirror_cocoon.png（isButterfly() 切换）"),
}
CURATED_NOTES = {
    "legendary_monsters:mossy_golem": "命名空间内为可驯服宠物(非Boss)：MossyGolemEntity 继承 IAnimatedTamableMob，含 SITTING/STANDING/COMMAND/cropGrowthCooldown；中文名「覆藓傀儡」；手绘「覆藓傀儡」贴图对应此实体。",
    "legendary_monsters:overgrown_colossus": "Boss：Overgrown_colossusEntity；中文名「蔓生巨像」；与 mossy_golem 为两个独立注册实体。",
    "netherman:azazel": "独立实体(非人形) netherman:azazel，单独注册项、独立场地。",
    "netherman:azazel_human": "独立实体(人形) netherman:azazel_human，与 netherman:azazel 分开注册与核查。",
}


def sha256_file(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        while True:
            b = f.read(1024 * 1024)
            if not b:
                break
            h.update(b)
    return h.hexdigest()


def iso_mtime(path):
    try:
        return datetime.datetime.fromtimestamp(path.stat().st_mtime).astimezone().isoformat(timespec="seconds")
    except Exception:
        return ""


def make_record(path, rel_path):
    return {
        "rel_path": rel_path,
        "size_bytes": path.stat().st_size,
        "sha256": sha256_file(path),
        "mtime_iso": iso_mtime(path),
    }


def load_element_entries(d):
    entries = {}
    files = []
    if not d.is_dir():
        log_err("datapack-dir", d, "directory missing")
        return entries, files
    for f in sorted(d.glob("*.json"), key=lambda x: x.name):
        files.append(f)
        data, err = load_json_file(f)
        if data is None:
            continue
        if isinstance(data, dict):
            for k, v in data.items():
                if isinstance(k, str) and ":" in k:
                    entries.setdefault(k, []).append((f.name, v))
        else:
            log_err("datapack-format", f, "top-level is %s" % type(data).__name__)
    return entries, files


def fmt_attacker(v):
    if isinstance(v, dict):
        if "element" in v and "level" in v:
            return "%s:%s" % (v.get("element"), v.get("level"))
        outs = []
        for k in sorted(v.keys()):
            vv = v[k]
            if isinstance(vv, dict):
                if "element" in vv and "level" in vv:
                    outs.append("%s:%s" % (vv.get("element"), vv.get("level")))
                else:
                    outs.append("%s:%s" % (k, fmt_attacker(vv)))
            else:
                outs.append("%s:%s" % (k, vv))
        return "|".join(outs)
    if isinstance(v, list):
        return "|".join(fmt_attacker(x) for x in v)
    if isinstance(v, str):
        return v
    return "待核"


def fmt_weakness(v):
    if isinstance(v, dict):
        return "|".join("%s:%s" % (k, v[k]) for k in sorted(v.keys()))
    if isinstance(v, list):
        return "|".join(fmt_weakness(x) for x in v)
    if isinstance(v, str):
        return v
    return "待核"


def pick_primary(attacker_str):
    if not attacker_str or attacker_str == "未配置" or attacker_str == "待核":
        return "待核"
    best = None
    tops = []
    for part in attacker_str.split("|"):
        if ":" not in part:
            continue
        el, lv = part.split(":", 1)
        try:
            lvf = float(lv)
        except ValueError:
            continue
        if best is None or lvf > best:
            best = lvf
            tops = [el]
        elif lvf == best:
            tops.append(el)
    if not tops:
        return "待核"
    return "/".join(sorted(set(tops)))


def ctor_info(ci, jar, cls):
    txt = ci.javap_p(jar, cls)
    pr = parse_javap_v(txt)
    simple = cls.rsplit(".", 1)[-1]
    ctors = []
    for m in pr["methods"]:
        h = m["header"]
        if not re.search(r"(?:^|[ .])" + re.escape(simple) + r"\(", h):
            continue
        l = h.find("(")
        r = h.rfind(")")
        params = h[l + 1:r] if l >= 0 and r > l else ""
        pub = h.lstrip().startswith("public ")
        ctors.append((pub, params))
    ok = any(pub and "net.minecraft.world.entity.EntityType" in p and "net.minecraft.world.level.Level" in p for pub, p in ctors)
    only_level = any(pub and "EntityType" not in p and "net.minecraft.world.level.Level" in p for pub, p in ctors)
    if ok:
        val = "是"
    elif only_level:
        val = "否(仅Level构造)"
    elif ctors:
        val = "否"
    else:
        val = "待核"
    return val, ctors


def damage_clues(ci, jar, entries):
    clues = []
    for e in entries:
        txt = ci.javap_v(jar, e[:-6].replace("/", "."))
        for mm in re.finditer(r"DamageTypes\.([A-Z0-9_]+)", txt):
            clues.append(mm.group(1))
        for mm in re.finditer(r"damage_type/([a-z0-9_/]+)", txt):
            clues.append(mm.group(1))
    out = []
    for c in sorted(set(clues)):
        if c not in out:
            out.append(c)
    return out[:8]


def decide_tier(b):
    if b["part_classes_raw"] or b["multipart_raw"] or b["progression_raw"]:
        return TIER_D
    if b["grief_raw"] or b["long_cooldown_raw"] or b["forced_return_raw"]:
        return TIER_C
    if b["sleep_raw"] or b["home_raw"]:
        return TIER_B
    return TIER_A


def write_csv(path, cols, rows):
    with open(path, "w", encoding="utf-8-sig", newline="") as f:
        w = csv.DictWriter(f, fieldnames=cols, lineterminator="\n", quoting=csv.QUOTE_MINIMAL)
        w.writeheader()
        for r in rows:
            w.writerow({c: ("" if r.get(c) is None else r.get(c)) for c in cols})


def main(argv=None):
    ap = argparse.ArgumentParser(description="DS-5 只读扫描")
    ap.add_argument("--instance-root", default=DEFAULT_INSTANCE)
    ap.add_argument("--repo-root", default=DEFAULT_REPO)
    ap.add_argument("--output-dir", default=DEFAULT_OUT)
    ap.add_argument("--vanilla-jar", default="")
    args = ap.parse_args(argv)

    inst = pathlib.Path(args.instance_root)
    repo = pathlib.Path(args.repo_root)
    out = pathlib.Path(args.output_dir)
    out.mkdir(parents=True, exist_ok=True)
    ERRORS.clear()

    ji = JarIndex(inst / "mods")
    ci = ClassIndex(ji)
    vanilla = pathlib.Path(args.vanilla_jar) if args.vanilla_jar else find_vanilla_jar(repo)
    if vanilla is not None and not vanilla.exists():
        log_err("vanilla-jar", vanilla, "not found")
        vanilla = None
    if vanilla is not None:
        ji.zf(vanilla)

    # --- 实体注册映射
    existing_by_ns = {}
    for e in EXISTING_13:
        ns, s = e.split(":", 1)
        existing_by_ns.setdefault(ns, []).append(s)
    mappings = {}
    for ns, shorts in NEW_BOSSES.items():
        if ns == "minecraft":
            for s in shorts:
                eid = "minecraft:" + s
                mappings[eid] = {"cls": VANILLA_ENTITY_CLASS[eid], "field": "", "registry": "",
                                 "entry": VANILLA_ENTITY_CLASS[eid].replace(".", "/") + ".class", "via": "vanilla-class"}
            continue
        jar = ji.mod_jars.get(ns)
        if jar is None:
            log_err("jar-missing", ns, "no installed jar with modId=%s" % ns)
            continue
        mp = find_registry_mapping(ci, jar, ns, shorts, existing_by_ns.get(ns, []))
        for s in shorts + existing_by_ns.get(ns, []):
            eid = ns + ":" + s
            if s in mp:
                mappings[eid] = mp[s]
            else:
                log_err("entity-map", ns, "未能在注册类中定位 %s" % eid)

    # --- 数据包
    lens_dp = inst / "global_packs" / "required_data" / "photo_wanderer" / "data" / "lensouls"
    att_entries, att_files = load_element_entries(lens_dp / "attacker_element")
    weak_entries, weak_files = load_element_entries(lens_dp / "entity_weakness")

    # --- bosses.json & BossTierLoader
    bosses_path = repo / "src" / "main" / "resources" / "data" / "lensouls" / "boss_entities" / "bosses.json"
    bosses_ids = set()
    bdata, berr = load_json_file(bosses_path)
    if isinstance(bdata, list):
        for x in bdata:
            if isinstance(x, dict) and x.get("id"):
                bosses_ids.add(x["id"])
    tier_path = repo / "src" / "main" / "java" / "com" / "plumejade" / "lensouls" / "boss" / "BossTierLoader.java"
    tier_map = {}
    try:
        ttxt = tier_path.read_text(encoding="utf-8-sig")
        for mm in re.finditer(r'put\("([^"]+)",\s*(\d+)\)', ttxt):
            tier_map[mm.group(1)] = int(mm.group(2))
    except Exception as e:
        log_err("BossTierLoader", tier_path, e)

    # --- fdbosses 属性事件回退
    fdb_event_attrs = {}
    if "fdbosses" in ji.mod_jars:
        f2i = {}
        for s in NEW_BOSSES["fdbosses"]:
            eid = "fdbosses:" + s
            fld = mappings.get(eid, {}).get("field", "")
            if fld:
                f2i[fld] = eid
        fdb_event_attrs = extract_attributes_from_event(ci, ji.mod_jars["fdbosses"],
                                                         "com.finderfeed.fdbosses.init.BossEntities", f2i)

    new_ids = [ns + ":" + s for ns, shorts in NEW_BOSSES.items() for s in shorts]
    existing_ids = list(EXISTING_13)
    all_ids = sorted(new_ids + existing_ids)
    new_set = set(new_ids)
    existing_set = set(existing_ids)
    vanilla_lang = read_vanilla_lang() if vanilla is not None else {}

    compat_rows = []
    elem_rows = []
    entity_data = {}

    for eid in all_ids:
        ns, short = eid.split(":", 1)
        is_existing = eid in existing_set
        jar = vanilla if ns == "minecraft" else ji.mod_jars.get(ns)
        mp = mappings.get(eid, {})
        cls = mp.get("cls", "")
        row_notes = []
        if jar is None or not cls:
            row_notes.append("实体类/模组 JAR 待核")
        # 中文名
        zh_ev = ""
        if ns == "minecraft":
            zh = vanilla_lang.get("entity.minecraft." + short, "待核") if vanilla_lang else "待核"
            if zh != "待核":
                zh_ev = "assets/minecraft/lang/zh_cn.json#entity.minecraft." + short
        else:
            zh, zh_ev = zh_lookup(ji, jar, ns, short, eid) if jar is not None else ("待核", "")
        # 贴图
        if cls and jar is not None:
            tex, tex_ev = resolve_texture(ci, ji, jar, ns, short, cls)
        else:
            tex, tex_ev = "待核", "无类"
        if eid in TEXTURE_OVERRIDES:
            tex, tex_ev = TEXTURE_OVERRIDES[eid]
        # 属性
        attr_res = {"attrs": {}, "methods": [], "chosen": "", "error": ""}
        if cls and jar is not None:
            attr_res = extract_attributes(ci, jar, cls)
        attrs = dict(attr_res.get("attrs", {}))
        attr_chosen = attr_res.get("chosen", "")
        if ns == "fdbosses" and not attrs and eid in fdb_event_attrs:
            attrs = dict(fdb_event_attrs[eid])
            attr_chosen = "com.finderfeed.fdbosses.init.BossEntities#registerAttributes"
        # 行为（仅 61 只新增）
        beh = None
        if not is_existing and cls and jar is not None:
            beh = analyze_behavior(ci, jar, cls)
        # 构造器 / 父类
        if cls and jar is not None:
            ctor_val, ctors = ctor_info(ci, jar, cls)
            hdr_pr = parse_javap_v(ci.javap_v(jar, cls))
            sup = _extract_extends(hdr_pr["header"])
        else:
            ctor_val, ctors, sup = "待核", [], "待核"
        # 数据包
        a_list = att_entries.get(eid, [])
        w_list = weak_entries.get(eid, [])
        if a_list:
            a_str = fmt_attacker(a_list[0][1])
            a_files = [f for f, _ in a_list]
            if len(a_list) > 1:
                uniq_vals = sorted(set(fmt_attacker(v) for _, v in a_list))
                if len(uniq_vals) > 1:
                    row_notes.append("attacker_element 跨文件/重复冲突: " + " / ".join("%s=%s" % (f, fmt_attacker(v)) for f, v in a_list))
        else:
            a_str = "未配置"
            a_files = []
        if w_list:
            w_str = fmt_weakness(w_list[0][1])
            w_files = [f for f, _ in w_list]
            if len(w_list) > 1:
                uniq_vals = sorted(set(fmt_weakness(v) for _, v in w_list))
                if len(uniq_vals) > 1:
                    row_notes.append("entity_weakness 跨文件/重复冲突: " + " / ".join("%s=%s" % (f, fmt_weakness(v)) for f, v in w_list))
        else:
            w_str = "未配置"
            w_files = []
        primary = pick_primary(a_str)
        tier = str(tier_map.get(eid, 0))
        in_bosses = "是" if eid in bosses_ids else "否"
        conf = "候选(汇流)" if ns == "confluence" else ""

        if eid in CURATED_NOTES:
            row_notes.append(CURATED_NOTES[eid])
        if is_existing:
            row_notes.append("原有 13 只，仅写元素档案")
        if ns == "confluence":
            row_notes.append("候选(汇流)")
        if a_str == "未配置":
            row_notes.append("attacker_element 未配置，主元素待核")
        if not attrs:
            if ns == "eternal_starlight":
                row_notes.append("原生属性读取 ESConfig 运行期字段，静态待核")
            elif ns == "confluence":
                row_notes.append("原生属性由 BossEntities/CreatureAttributeBuilder 运行期构建，静态待核")
        if attr_res.get("error"):
            row_notes.append("javap 属性读取失败: " + attr_res["error"])
        if zh == "待核":
            row_notes.append("zh_cn 名称待核")
        if tex == "待核":
            row_notes.append("主贴图待核(" + tex_ev + ")")

        # 伤害/元素静态线索
        clues = []
        if beh is not None:
            try:
                clues = damage_clues(ci, jar, beh["entries"])
            except Exception as e:
                log_err("damage-clues", eid, e)
        if a_str == "未配置" and clues:
            row_notes.append("可参考静态伤害线索: " + ", ".join(clues))

        tier_val = ""
        ev_compat = ""
        if not is_existing and beh is not None:
            tier_val = decide_tier(beh)
            override = TIER_OVERRIDES.get(eid)
            if override:
                tier_val = override[0]
                row_notes.append("定级复核: " + override[1])
            # multipart 合并
            mparts = []
            if beh["part_classes"] != "未检出":
                mparts.append("类:" + beh["part_classes"])
            if beh["multipart"] != "未检出":
                mparts.append("字段:" + beh["multipart"])
            multipart_str = "；".join(mparts) if mparts else "未检出"
            if beh["progression"] != "未检出" and tier_val != TIER_D:
                row_notes.append("progression: " + beh["progression"])
            reg = mp.get("registry", "")
            reg_entry = mp.get("entry", "")
            reg_field = mp.get("field", "")
            ev_compat = "%s!%s%s; javap -v %s; tex:%s" % (
                jar.name if jar is not None else "未找到JAR",
                reg_entry or (cls.replace(".", "/") + ".class" if cls else "待核"),
                ("#" + reg_field) if reg_field else "",
                cls or "待核", tex_ev)
            compat_rows.append({
                "entity_id": eid,
                "zh_cn_name": zh,
                "mod_id": ns,
                "source_jar": jar.name if jar is not None else "待核",
                "entity_class": cls or "待核",
                "superclass": sup or "待核",
                "has_entitytype_level_ctor": ctor_val,
                "primary_texture_static": tex,
                "sleep_or_dormant_fields": beh["sleep"],
                "home_or_anchor_fields": beh["home"],
                "cooldown_fields": beh["cooldown"],
                "multipart_or_segment_info": multipart_str,
                "phase_or_invuln_traps": beh["phase"],
                "grief_or_world_side_effects": beh["grief"],
                "bossbar_or_music_fields": beh["bossbar"],
                "movement_or_water_flags": beh["movement"],
                "borrow_risk_tier": tier_val,
                "confluence_candidate": conf,
                "evidence_source": ev_compat,
                "notes": "；".join(row_notes),
            })
        ev_elem = "%s; %s; %s!%s#%s; %s; BossTierLoader.java; bosses.json" % (
            ",".join(a_files) if a_files else "未配置",
            ",".join(w_files) if w_files else "未配置",
            jar.name if jar is not None else "未找到JAR",
            cls or "待核", attr_chosen or "属性方法待核",
            zh_ev or "zh_cn:待核")
        elem_rows.append({
            "entity_id": eid,
            "zh_cn_name": zh,
            "mod_id": ns,
            "is_existing_13": "是" if is_existing else "否",
            "in_bosses_json": in_bosses,
            "boss_tier": tier,
            "attacker_elements_datapack": a_str,
            "entity_weaknesses_datapack": w_str,
            "native_hp_static": attrs.get("MAX_HEALTH", "待核" if not attrs else "未声明"),
            "native_armor_static": attrs.get("ARMOR", "待核" if not attrs else "未声明"),
            "native_attack_static": attrs.get("ATTACK_DAMAGE", "待核" if not attrs else "未声明"),
            "suggested_primary_element": primary,
            "confluence_candidate": conf,
            "evidence_source": ev_elem,
            "notes": "；".join(row_notes),
        })
        entity_data[eid] = {
            "zh": zh, "cls": cls, "sup": sup, "jar": jar.name if jar is not None else "",
            "attrs": attrs, "attr_chosen": attr_chosen, "attr_methods": attr_res.get("methods", []),
            "attacker": a_str, "a_files": a_files, "weakness": w_str, "w_files": w_files,
            "tier": tier, "in_bosses": in_bosses, "tier_val": tier_val,
            "beh": beh, "tex": tex, "tex_ev": tex_ev, "clues": clues, "notes": row_notes,
            "mapping": mp, "ctors": ctors, "ctor_val": ctor_val,
        }

    comapt_sorted = sorted(compat_rows, key=lambda r: r["entity_id"])
    elem_sorted = sorted(elem_rows, key=lambda r: r["entity_id"])
    write_csv(out / "phantom_compat.csv", COMPAT_COLS, comapt_sorted)
    write_csv(out / "phantom_elements.csv", ELEMENT_COLS, elem_sorted)

    # --- inputs.json
    in_files = []
    seen_paths = set()
    for pth in sorted(set(ji.mod_jars.values()), key=lambda x: x.name):
        if pth not in seen_paths:
            seen_paths.add(pth)
            in_files.append(make_record(pth, "mods/" + pth.name))
    if vanilla is not None and vanilla not in seen_paths:
        seen_paths.add(vanilla)
        in_files.append(make_record(vanilla, str(vanilla).replace("\\", "/")))
    for f in sorted(att_files + weak_files, key=lambda x: str(x)):
        if f not in seen_paths:
            seen_paths.add(f)
            in_files.append(make_record(f, f.relative_to(inst).as_posix()))
    for f, rel in EXTRA_INPUT_FILES:
        if f not in seen_paths:
            seen_paths.add(f)
            in_files.append(make_record(f, rel))
    asset_idx = pathlib.Path.home() / ".gradle" / "caches" / "neoformruntime" / "assets" / "indexes" / "17.json"
    if asset_idx.is_file() and asset_idx not in seen_paths:
        seen_paths.add(asset_idx)
        in_files.append(make_record(asset_idx, str(asset_idx).replace("\\", "/")))
        try:
            d = json.loads(asset_idx.read_text(encoding="utf-8"))
            obj = d.get("objects", {}).get("minecraft/lang/zh_cn.json")
            if obj:
                ap = pathlib.Path.home() / ".gradle" / "caches" / "neoformruntime" / "assets" / "objects" / obj["hash"][:2] / obj["hash"]
                if ap.is_file() and ap not in seen_paths:
                    seen_paths.add(ap)
                    in_files.append(make_record(ap, str(ap).replace("\\", "/")))
        except Exception as e:
            log_err("vanilla-assets-inputs", asset_idx, e)
    for f in (bosses_path, tier_path):
        if f.exists() and f not in seen_paths:
            seen_paths.add(f)
            in_files.append(make_record(f, "lensouls-template-1.21.1/" + f.relative_to(repo).as_posix()))
    in_files.sort(key=lambda r: r["rel_path"])
    inputs = {
        "task_id": TASK_ID,
        "script_version": SCRIPT_VERSION,
        "scanned_at": datetime.datetime.now().astimezone().isoformat(timespec="seconds"),
        "instance_root": str(inst).replace("\\", "/"),
        "repo_root": str(repo).replace("\\", "/"),
        "files": in_files,
    }
    (out / "inputs.json").write_text(json.dumps(inputs, ensure_ascii=False, indent=2), encoding="utf-8")

    # --- 统计
    tier_counts = {t: 0 for t in (TIER_A, TIER_B, TIER_C, TIER_D)}
    for r in comapt_sorted:
        tier_counts[r["borrow_risk_tier"]] = tier_counts.get(r["borrow_risk_tier"], 0) + 1
    missing_att_all = [r["entity_id"] for r in elem_sorted if r["attacker_elements_datapack"] == "未配置"]
    missing_att_existing = [e for e in missing_att_all if e in existing_set]
    missing_att_new = [e for e in missing_att_all if e in new_set]
    excluded_hits = [r["entity_id"] for r in comapt_sorted + elem_sorted
                     if r["entity_id"] in EXCLUDED_IDS or any(r["entity_id"].startswith(px) for px in EXCLUDED_PREFIXES)]
    unresolved_map = [eid for eid in all_ids if not mappings.get(eid, {}).get("cls")]
    unknown_hp = [r["entity_id"] for r in elem_sorted if r["native_hp_static"] in ("待核", "")]
    unknown_tex = [r["entity_id"] for r in comapt_sorted if r["primary_texture_static"] == "待核"]
    unknown_zh = [r["entity_id"] for r in elem_sorted if r["zh_cn_name"] == "待核"]

    # --- unresolved.md
    ul = []
    ul.append("# DS-5 未决与异常清单\n")
    ul.append("- 生成时间：%s" % inputs["scanned_at"])
    ul.append("- 脚本版本：%s" % SCRIPT_VERSION)
    ul.append("- phantom_compat.csv：%d 行（目标 61）" % len(comapt_sorted))
    ul.append("- phantom_elements.csv：%d 行（目标 74）" % len(elem_sorted))
    ul.append("")
    ul.append("## 1. 读取 / 解析异常（无静默吞错）\n")
    if ERRORS:
        for stage, path, err in ERRORS:
            ul.append("- [%s] '%s' → %s" % (stage, path, err))
    else:
        ul.append("- 本轮运行未捕获读取/解析异常（工具返回码均为 0，或已在此逐条列出）。")
    ul.append("")
    ul.append("## 2. 实体映射未决\n")
    if unresolved_map:
        for e in unresolved_map:
            ul.append("- '%s'：注册类/实体类未能静态定位，相关字段已填 待核。" % e)
    else:
        ul.append("- 无。74 只白名单实体均已定位到实体类（原版 4 只为固定类名）。")
    ul.append("")
    ul.append("## 3. 原生属性待核清单（hp 为 待核）\n")
    if unknown_hp:
        for e in unknown_hp:
            ed = entity_data[e]
            ul.append("- '%s'（%s）：attrs=%s；原因见 evidence/source 与 notes。" % (
                e, ed["cls"] or "待核", json.dumps(ed["attrs"], ensure_ascii=False)))
    else:
        ul.append("- 无。")
    ul.append("")
    ul.append("### 3.1 属性未声明但已读取属性方法（输出为「未声明」）\n")
    undecl = []
    for r in elem_sorted:
        ed = entity_data[r["entity_id"]]
        if ed["attrs"] and any(r[k] == "未声明" for k in ("native_hp_static", "native_armor_static", "native_attack_static")):
            undecl.append(r["entity_id"])
    if undecl:
        ul.append("- " + "、".join("'%s'" % e for e in undecl))
        ul.append("- 说明：属性方法已静态读取，这些属性未在自身 Builder.add 中显式声明，运行期继承原版/父类默认值；未按 0 猜测。")
    else:
        ul.append("- 无。")
    ul.append("")
    ul.append("## 4. 贴图 / 中文名待核\n")
    ul.append("- 主贴图待核：%s" % ("、".join("'%s'" % e for e in unknown_tex) if unknown_tex else "无"))
    ul.append("- 中文名待核：%s" % ("、".join("'%s'" % e for e in unknown_zh) if unknown_zh else "无"))
    ul.append("")
    ul.append("## 5. 元素数据包冲突 / 缺失\n")
    conflicts = [r for r in elem_sorted if any("冲突" in n for n in entity_data[r["entity_id"]]["notes"])]
    if conflicts:
        for r in conflicts:
            ul.append("- '%s'：%s" % (r["entity_id"], [n for n in entity_data[r["entity_id"]]["notes"] if "冲突" in n]))
    else:
        ul.append("- 未发现同 ID 跨文件值冲突。")
    ul.append("- attacker_element 未配置：新增 %d 只，原有 %d 只（完整名单见 AUDIT.md 第 3 节）。" % (len(missing_att_new), len(missing_att_existing)))
    ul.append("")
    ul.append("## 6. legendary_monsters:mossy_golem 与 overgrown_colossus 核实\n")
    for e in ("legendary_monsters:mossy_golem", "legendary_monsters:overgrown_colossus"):
        ed = entity_data.get(e, {})
        ul.append("- '%s'：中文名 '%s'；实体类 '%s'；父类 '%s'；attrs=%s；行为列 sleep=%s / home=%s / cooldown=%s；attacker=%s；tier=%s。" % (
            e, ed.get("zh"), ed.get("cls"), ed.get("sup"), json.dumps(ed.get("attrs"), ensure_ascii=False),
            (ed.get("beh") or {}).get("sleep"), (ed.get("beh") or {}).get("home"),
            (ed.get("beh") or {}).get("cooldown"), ed.get("attacker"), ed.get("tier_val")))
    ul.append("- 结论：'覆藓傀儡' 的中文名与贴图归属 legendary_monsters:mossy_golem（entity.legendary_monsters.mossy_golem = 覆藓傀儡，贴图 assets/legendary_monsters/textures/entity/mossy_golem.png）；legendary_monsters:overgrown_colossus 的中文名为 蔓生巨像，贴图在 assets/legendary_monsters/textures/entity/overgrown_colosuss/overgrown_colossus.png。")
    ul.append("- 注意：mossy_golem 在原模组内是继承 IAnimatedTamableMob 的可驯服宠物（MossyGolemEntity，含 SITTING/STANDING/COMMAND/cropGrowthCooldown），并非 Boss AI；overgrown_colossus 才是 Boss（Overgrown_colossusEntity）。两者血量、AI、注册项均独立，手绘贴图匹配时不要把两者混用。")
    ul.append("")
    ul.append("## 7. 原版 4 只 JAR 查找情况\n")
    if vanilla is not None:
        ul.append("- 使用映射后的 NeoForge 编译产物：'%s'（含 Mojang 命名类与 NeoForge 补丁；从 Gradle neoformruntime 缓存只读取得）。" % str(vanilla).replace("\\", "/"))
        ul.append("- 另：minecraft_1.21.1_client.jar 为混淆类名，未用于 javap；原版 zh_cn 名称从 neoformruntime assets index 17.json → minecraft/lang/zh_cn.json 对象读取。")
    else:
        ul.append("- 未找到映射后的 1.21.1 原版/NeoForge JAR，原版 4 只属性与行为全部标 待核。")
    ul.append("")
    ul.append("## 8. confluence（候选(汇流)）静态属性与困难模式/击杀板线索\n")
    ul.append("- 9 只 confluence Boss 的 native_*_static 均为 待核：属性定义在 BossEntities 静态 CreatureAttributeBuilder.Definition lambda（bossBalance/creatureAttributes/StateBuilder）中运行期构建，本次只读静态扫描未逐 lambda 求值，不猜值。")
    for e in [x for x in sorted(new_set) if x.startswith("confluence:")]:
        ed = entity_data[e]
        b = ed.get("beh") or {}
        ul.append("- '%s'：grief='%s'；progression='%s'；forced_return='%s'；long_cooldown='%s'。" % (
            e, b.get("grief"), b.get("progression"), b.get("forced_return"), b.get("long_cooldown")))
    ul.append("- 困难模式/击杀板相关调用若在上列未出现，说明它们位于本次未展开的关联类（如击杀板/事件/队伍逻辑）中，需按上述线索进游戏或继续静态追踪；本报告不把未检出写成「不存在」。")
    ul.append("")
    ul.append("## 9. 其他静态局限\n")
    ul.append("- 行为列来源：实体类 + 其内部类 $* + 同 JAR 父类链 + 被引用的 Part/Segment 等类（最多 36 个）的 javap -v -p -c；未展开第三方前置库（如 lionfishapi、geckolib）与全部 AI Goal 传递调用。")
    ul.append("- 未检出 表示在本次扫描的类范围内没有匹配到字段/调用，不等于运行时绝对不存在；继承自原版/前置库的行为未逐级展开。")
    ul.append("- native_*_static 为属性 Builder 的静态常量；Config/数据包/事件在运行期覆盖的值不在静态范围。")
    ul.append("- 原版 WitherBoss/EnderDragon 等实体的 BossBar、阶段与世界副作用部分位于 EndDragonFight、ServerBossEvent 管理类（未全部入列），按实际检出填列。")
    ul.append("- borrow_risk_tier 为按施工书 A/B/C/D 定义、基于静态标记的判定；D-多体/高危 优先于 C，再有 C 优先于 B。人工复核项在 notes 标「定级复核」。")
    ul.append("")
    (out / "unresolved.md").write_text("\n".join(ul), encoding="utf-8")

    # --- AUDIT.md
    au = []
    au.append("# DS-5 · 镜魂 61 只 Boss 借体适配与元素档案 · 审计验收单\n")
    au.append("## 1. 重跑命令与预期退出码\n")
    au.append("~~~powershell")
    au.append("Set-Location 'E:\\volans\\Documents\\GitHub\\lensouls\\lensouls-template-1.21.1'")
    au.append("python 'docs\\审计留痕\\DS-5-镜魂借体适配与元素档案\\scan.py'")
    au.append("echo \"exit=$LASTEXITCODE\"   # 预期 exit=0")
    au.append("~~~")
    au.append("- 可选显式参数：--instance-root \"...\" --repo-root \"...\" --output-dir \"...\" --vanilla-jar \"...\"。")
    au.append("- 脚本仅标准库 + javap；输出文件名与列顺序固定；全部 CSV 以主键 entity_id 字典序排序、utf-8-sig 编码、LF 换行。")
    au.append("")
    au.append("## 2. 总数守恒核对\n")
    au.append("| 项 | 数量 | 目标 | 结果 |")
    au.append("| --- | ---: | ---: | --- |")
    au.append("| phantom_compat.csv | %d | 61 | %s |" % (len(comapt_sorted), "通过" if len(comapt_sorted) == 61 else "不符"))
    au.append("| phantom_elements.csv | %d | 74 (13 原有 + 61 新增) | %s |" % (len(elem_sorted), "通过" if len(elem_sorted) == 74 else "不符"))
    au.append("| 排除清单命中数 | %d | 0 | %s |" % (len(excluded_hits), "通过" if not excluded_hits else "不符"))
    au.append("| 白名单新增去重数 | %d | 61 | %s |" % (len(new_set), "通过" if len(new_set) == 61 else "不符"))
    au.append("| 原有 13 去重数 | %d | 13 | %s |" % (len(existing_set), "通过" if len(existing_set) == 13 else "不符"))
    au.append("")
    au.append("- 以上计数由本次扫描实时生成；输入文件（JAR、数据包 JSON、bosses.json、BossTierLoader.java）全部指纹记录在 inputs.json。")
    au.append("")
    au.append("## 3. 风险分级与元素缺口统计\n")
    au.append("| borrow_risk_tier | 数量 |")
    au.append("| --- | ---: |")
    for t in (TIER_A, TIER_B, TIER_C, TIER_D):
        au.append("| %s | %d |" % (t, tier_counts.get(t, 0)))
    au.append("")
    au.append("### attacker_elements_datapack == 未配置 的完整名单\n")
    au.append("- 原有 13（%d）：%s" % (len(missing_att_existing), "、".join("'%s'" % e for e in missing_att_existing) if missing_att_existing else "无"))
    au.append("- 新增 61（%d）：%s" % (len(missing_att_new), "、".join("'%s'" % e for e in missing_att_new) if missing_att_new else "无"))
    au.append("")
    au.append("## 4. 10 条人工抽检锚点\n")
    anchors = ["minecraft:ender_dragon", "dog:devourer_head", "confluence:wall_of_flesh", "thedecay:black",
               "radiation_zone_reborn:wastelands_tyrant", "netherman:azazel_human", "legendary_monsters:mossy_golem",
               "legendary_monsters:overgrown_colossus", "fdbosses:malkuth", "cataclysm:the_harbinger"]
    crow = {r["entity_id"]: r for r in comapt_sorted}
    erow = {r["entity_id"]: r for r in elem_sorted}
    for i, a in enumerate(anchors, 1):
        c = crow.get(a)
        e = erow.get(a)
        au.append("### %d. '%s'" % (i, a))
        if c:
            au.append("- 借体：class='%s'；ctor='%s'；texture='%s'；tier='%s'；sleep='%s'；home='%s'；multipart='%s'；grief='%s'" % (
                c["entity_class"], c["has_entitytype_level_ctor"], c["primary_texture_static"], c["borrow_risk_tier"],
                c["sleep_or_dormant_fields"], c["home_or_anchor_fields"], c["multipart_or_segment_info"], c["grief_or_world_side_effects"]))
            au.append("- compat 证据：'%s'" % c["evidence_source"])
        if e:
            au.append("- 元素：attacker='%s'；weakness='%s'；hp='%s'；armor='%s'；attack='%s'；tier=%s；in_bosses_json=%s" % (
                e["attacker_elements_datapack"], e["entity_weaknesses_datapack"], e["native_hp_static"],
                e["native_armor_static"], e["native_attack_static"], e["boss_tier"], e["in_bosses_json"]))
            au.append("- elements 证据：'%s'" % e["evidence_source"])
        au.append("")
    au.append("## 5. 已知静态局限 & 已做 / 未做清单\n")
    au.append("### 已知静态局限\n")
    au.append("- 仅静态读取：javap（运行期 JAR 字节码）+ 实时数据包 JSON + bosses.json + BossTierLoader.java；未进游戏、未调用运行期注册表、未读 NBT。")
    au.append("- Config 运行期覆盖（如 eternal_starlight ESConfig）与 confluence CreatureAttributeBuilder 运行期构建的属性记 待核，不猜值。")
    au.append("- AI Goal/前置库（lionfishapi、geckolib 等）行为未逐级展开；未检出 只代表本次扫描类范围未命中。")
    au.append("- 原版 4 只的 javap 来自 Gradle neoformruntime 缓存中映射后的 compiledWithNeoForge_*_output.jar；若缓存缺失，脚本会在 unresolved 记录。")
    au.append("- 无运行期实机验证；不得把本报告当作「已实测通过」。")
    au.append("")
    au.append("### 已做\n")
    au.append("- 61 只新增白名单实体的注册类/实体类定位、构造器 (EntityType, Level) 检查、主贴图、字段与调用级行为线索（sleep/dormant、home/anchor、cooldown、multipart/segment、phase/invuln、grief/world、bossbar/music、movement/water）。")
    au.append("- 74 只白名单实体的 attacker_element / entity_weakness 实时数据包值、原生 MAX_HEALTH/ARMOR/ATTACK_DAMAGE 静态值、boss 阶层与 bosses.json 命中情况。")
    au.append("- mossy_golem 与 overgrown_colossus 的中文名、注册类、血量/AI 区分；azazel 与 azazel_human 分开逐项核查。")
    au.append("- 白名单与排除清单校验（排除命中 0）。")
    au.append("")
    au.append("### 未做\n")
    au.append("- 未扫描任何 lensouls 自制 Boss、eternal_starlight:permafrost/solar_creeper、twilightforest:plateau_boss、terra_entity:*、汇流肉后/非首版实体、Blackey 自由支线 16 只、Archaion 其余 6 只、实例中未安装的历史模组。")
    au.append("- 未修改实例文件、主仓代码或 gradle.properties；未读 .dsh-meow/memory.db；未展开付费枪包；未 commit/push。")
    au.append("")
    (out / "AUDIT.md").write_text("\n".join(au), encoding="utf-8")

    ji.close()
    print("DS-5 scan done: compat=%d elements=%d tiers=%s excluded_hits=%d errors=%d" % (
        len(comapt_sorted), len(elem_sorted), json.dumps(tier_counts, ensure_ascii=False), len(excluded_hits), len(ERRORS)))
    return 0


if __name__ == "__main__":
    sys.exit(main())
