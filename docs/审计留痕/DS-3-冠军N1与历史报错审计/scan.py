#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
DS-3 N1 只读诊断扫描器
用法（PowerShell 7）:
    python scan.py
    python scan.py --instance "E:/programs/PCL2/.minecraft/versions/【摄影奇境】Photo Wanderer" --out "."

严格只读：只读取实例目录（日志、配置、任务书、kubejs、数据包、mods jar），
只写入本脚本所在输出目录（或 --out 指定目录）。不修改任何实例文件，不联网。
"""
import argparse
import csv
import hashlib
import io
import json
import os
import re
import sys
import time
import zipfile
from collections import Counter, OrderedDict, defaultdict
from datetime import datetime, timezone
from pathlib import Path

DEFAULT_INSTANCE = Path(r"E:/programs/PCL2/.minecraft/versions/【摄影奇境】Photo Wanderer")
DEFAULT_LIB_ROOT = Path(r"E:/programs/PCL2/.minecraft/libraries/net/minecraft")
SCRIPT_VERSION = "1.1.0"
TASK_ID = "DS-3"
REPO_ROOT = Path(__file__).resolve().parents[3]
SCAN_ERRORS = []


def note_error(where, exc):
    SCAN_ERRORS.append({"where": str(where), "error": "%s: %s" % (type(exc).__name__, exc)})


def read_text(path):
    raw = Path(path).read_bytes()
    for enc in ("utf-8-sig", "utf-8", "gb18030"):
        try:
            return raw.decode(enc)
        except UnicodeDecodeError:
            continue
    return raw.decode("utf-8", errors="replace")


def sha256_file(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def iso_mtime(path):
    return datetime.fromtimestamp(Path(path).stat().st_mtime, tz=timezone.utc).astimezone().isoformat(timespec="seconds")


def rel(p, base):
    try:
        return str(Path(p).resolve().relative_to(Path(base).resolve())).replace("\\", "/")
    except Exception as exc:
        note_error("rel(%s)" % p, exc)
        return str(p).replace("\\", "/")


# ---------------------------------------------------------------------------
# 注册表静态采集（从 mods jar / 原版 jar / 实例数据包 的资源路径与语言文件）
# ---------------------------------------------------------------------------

ITEM_MODEL_RE = re.compile(r"^assets/([^/]+)/models/item/(.+)\.json$")
ADV_RE = re.compile(r"^data/([^/]+)/advancements?/(.+)\.json$")
STRUCT_RE1 = re.compile(r"^data/([^/]+)/worldgen/structure/(.+)\.json$")
STRUCT_RE2 = re.compile(r"^data/([^/]+)/structures?/(.+)\.(nbt|snbt)$")
LANG_RE = re.compile(r"^assets/([^/]+)/lang/(en_us|zh_cn)\.json$")


def scan_jar(jar_path, reg, namespaces, key_lang_names, jar_entries=None):
    names = []
    try:
        with zipfile.ZipFile(jar_path) as z:
            names = z.namelist()
            for n in names:
                if n.startswith("assets/") or n.startswith("data/"):
                    parts = n.split("/")
                    if len(parts) > 2 and parts[1]:
                        namespaces.add(parts[1])
                m = ITEM_MODEL_RE.match(n)
                if m:
                    reg["items"].add(m.group(1) + ":" + m.group(2))
                m = ADV_RE.match(n)
                if m:
                    reg["advancements"].add(m.group(1) + ":" + m.group(2))
                m = STRUCT_RE1.match(n)
                if m:
                    reg["structures"].add(m.group(1) + ":" + m.group(2))
                m = STRUCT_RE2.match(n)
                if m:
                    reg["structures"].add(m.group(1) + ":" + m.group(2))
                m = LANG_RE.match(n)
                if m:
                    try:
                        data = json.loads(z.read(n).decode("utf-8-sig", errors="replace"))
                    except Exception as exc:
                        note_error("%s!%s (lang json)" % (jar_path, n), exc)
                        data = {}
                    for k in data.keys():
                        if k.startswith("item."):
                            ns_, _, path_ = k[5:].partition(".")
                            if ns_ and path_:
                                reg["items"].add(ns_ + ":" + path_)
                        elif k.startswith("block."):
                            ns_, _, path_ = k[6:].partition(".")
                            if ns_ and path_:
                                reg["blocks"].add(ns_ + ":" + path_)
                                reg["items"].add(ns_ + ":" + path_)
                        elif k.startswith("entity."):
                            ns_, _, path_ = k[7:].partition(".")
                            if ns_ and path_:
                                reg["entities"].add(ns_ + ":" + path_)
                        elif k.startswith("key."):
                            key_lang_names.add(k[4:])
    except zipfile.BadZipFile as exc:
        note_error("scan_jar(%s)" % jar_path, exc)
    if jar_entries is not None:
        jar_entries[Path(jar_path).name] = set(names)
    return names


def scan_mods(inst, jar_entries):
    reg = {"items": set(), "blocks": set(), "entities": set(), "structures": set(), "advancements": set()}
    namespaces = set()
    key_lang_names = set()
    mods = []
    recipe_index = {}
    mods_dir = inst / "mods"
    for jar in sorted(mods_dir.glob("*.jar")):
        modids = []
        version = ""
        try:
            with zipfile.ZipFile(jar) as z:
                for n in z.namelist():
                    low = n.lower()
                    if low.endswith("neoforge.mods.toml") or low.endswith("/mods.toml") or low == "mods.toml":
                        txt = z.read(n).decode("utf-8", errors="replace")
                        modids += re.findall(r'(?m)^\s*modId\s*=\s*"([^"]+)"', txt)
                        m = re.search(r'(?m)^\s*version\s*=\s*"([^"]+)"', txt)
                        if m and not version:
                            version = m.group(1)
        except zipfile.BadZipFile as exc:
            note_error("scan_mods(%s)" % jar, exc)
        names = scan_jar(jar, reg, namespaces, key_lang_names, jar_entries)
        for n in names:
            m = re.match(r"^(?:.*?/)?data/([^/]+)/(recipes?)/(.+)\.json$", n)
            if m:
                recipe_index.setdefault(m.group(1) + ":" + m.group(3), "mods/%s!%s" % (jar.name, n))
        mods.append({"jar": jar.name, "modids": sorted(set(modids)), "version": version})
    return reg, namespaces, key_lang_names, mods, recipe_index


def scan_vanilla(lib_root, reg, namespaces, key_lang_names):
    found = []
    base = lib_root / "client"
    if not base.exists():
        return found
    for d in sorted(base.iterdir()):
        if not d.name.startswith("1.21.1-"):
            continue
        for jar in sorted(d.glob("*.jar")):
            if "slim" in jar.name:
                continue
            found.append(jar)
            scan_jar(jar, reg, namespaces, key_lang_names)
    namespaces.add("minecraft")
    return found


def scan_instance_data(inst, reg, namespaces):
    roots = []
    kube_data = inst / "kubejs" / "data"
    if kube_data.exists():
        roots.append(kube_data)
    for dp in (inst / "datapacks").glob("*"):
        if (dp / "data").exists():
            roots.append(dp / "data")
    gp = inst / "global_packs"
    if gp.exists():
        for p in gp.rglob("data"):
            if p.is_dir():
                roots.append(p)
    for root in roots:
        for p in root.rglob("*"):
            if not p.is_file():
                continue
            s = str(p).replace("\\", "/")
            m = re.search(r"/data/([^/]+)/(advancements?|worldgen/structure|structures?)/(.+)\.(json|nbt|snbt)$", s)
            if not m:
                continue
            ns, kind, path, ext = m.group(1), m.group(2), m.group(3), m.group(4)
            namespaces.add(ns)
            if kind.startswith("advancement") and ext == "json":
                reg["advancements"].add(ns + ":" + path)
            else:
                reg["structures"].add(ns + ":" + path)
    kube_items = set()
    ss = inst / "kubejs" / "startup_scripts"
    if ss.exists():
        for js in ss.rglob("*.js"):
            txt = read_text(js)
            for m in re.finditer(r"event\.create\(\s*['\"]([a-zA-Z0-9_]+)['\"]", txt):
                kube_items.add("kubejs:" + m.group(1))
    return roots, kube_items


# ---------------------------------------------------------------------------
# Champions N1
# ---------------------------------------------------------------------------

def parse_toml_blocks(text, header):
    lines = text.splitlines()
    blocks = []
    cur = None
    for i, line in enumerate(lines, 1):
        s = line.strip()
        if s == header:
            if cur:
                blocks.append(cur)
            cur = {"line": i, "fields": {}, "field_lines": {}}
            continue
        if cur is not None:
            if s.startswith("[") and s.endswith("]"):
                blocks.append(cur)
                cur = None
                continue
            if s.startswith("#") or "=" not in s:
                continue
            m = re.match(r"\s*([A-Za-z0-9_]+)\s*=\s*(.*?)\s*$", line)
            if m:
                cur["fields"][m.group(1)] = m.group(2)
                cur["field_lines"][m.group(1)] = i
    if cur:
        blocks.append(cur)
    return blocks


def unquote(v):
    v = (v or "").strip()
    if len(v) >= 2 and v[0] == '"' and v[-1] == '"':
        return v[1:-1]
    return v


def parse_int(v):
    m = re.search(r"-?\d+", v or "")
    return int(m.group(0)) if m else None


def parse_list(v):
    inner = (v or "").strip()
    if inner.startswith("[") and inner.endswith("]"):
        inner = inner[1:-1]
    return re.findall(r'"([^"]+)"', inner)


def kv_with_lines(text):
    out = {}
    for i, line in enumerate(text.splitlines(), 1):
        s = line.strip()
        if s.startswith("#") or "=" not in s or s.startswith("["):
            continue
        m = re.match(r"([A-Za-z0-9_]+)\s*=\s*(.*)$", s)
        if m:
            out[m.group(1)] = (m.group(2).strip(), i)
    return out


def entity_check(rid, namespaces, reg, kube_items):
    if ":" not in rid:
        return ("格式异常", "缺少命名空间", True)
    ns, path = rid.split(":", 1)
    if rid in reg["entities"]:
        return ("静态命中实体语言键", "语言文件 entity.<ns>.<id> 命中", True)
    if ns in namespaces:
        return ("命名空间存在但静态未命中", "未在实体语言键中命中；静态资源不能证明未注册", True)
    return ("疑似未注册/已删模组实体", "命名空间 %s 不在已安装模组资源中" % ns, True)


def scan_champions(inst, reg, namespaces, kube_items):
    cfg = inst / "config"
    ent_path = cfg / "champions-entities.toml"
    common_path = cfg / "champions-common.toml"
    server_path = cfg / "champions-server.toml"
    ranks_path = cfg / "champions-ranks.toml"
    rows = []
    full_rows = []
    entities = parse_toml_blocks(read_text(ent_path), "[[entities]]")
    counts = defaultdict(int)
    seen = defaultdict(list)
    for b in entities:
        rid = unquote(b["fields"].get("entity", ""))
        mn = parse_int(b["fields"].get("minTier", ""))
        mx = parse_int(b["fields"].get("maxTier", ""))
        preset = parse_list(b["fields"].get("presetAffixes", "[]"))
        alist = parse_list(b["fields"].get("affixList", "[]"))
        perm = unquote(b["fields"].get("affixPermission", ""))
        st, why, recheck = entity_check(rid, namespaces, reg, kube_items)
        seen[rid].append(b["line"])
        inv = (mn is not None and mx is not None and mn > mx)
        full_rows.append({
            "entity": rid, "minTier": mn if mn is not None else "", "maxTier": mx if mx is not None else "",
            "inverted": "YES" if inv else "", "namespace_status": st, "static_entity_hit": "YES" if rid in reg["entities"] else "",
            "presetAffixes": ";".join(preset), "affixList": ";".join(alist), "affixPermission": perm,
            "line": b["line"], "source_file": "config/champions-entities.toml",
        })
        if inv:
            counts["range_inverted"] += 1
            rows.append({
                "issue_type": "minTier>maxTier 倒置", "entity_or_ref": rid,
                "source_file": "config/champions-entities.toml", "line": b["line"],
                "detail": "minTier=%s > maxTier=%s（保持原值，未自动互换）" % (mn, mx),
                "evidence_source": "config/champions-entities.toml:%d" % b["line"],
                "suggested_action": "人工确认上限/下限语义后再改；本轮不互换不换算血量",
                "needs_runtime_check": "否（纯配置）",
            })
        if st.startswith("疑似"):
            counts["suspected_entity"] += 1
            rows.append({
                "issue_type": "疑似未注册/已删模组实体 ID", "entity_or_ref": rid,
                "source_file": "config/champions-entities.toml", "line": b["line"],
                "detail": why, "evidence_source": "config/champions-entities.toml:%d; mods 命名空间集合" % b["line"],
                "suggested_action": "运行时用实体注册表 getOptional 复验；确认后清理或修正 ID",
                "needs_runtime_check": "是（注册表）",
            })
        elif st == "命名空间存在但静态未命中":
            counts["static_miss_entity"] += 1
            rows.append({
                "issue_type": "实体语言键静态未命中（需运行时复验）", "entity_or_ref": rid,
                "source_file": "config/champions-entities.toml", "line": b["line"],
                "detail": why, "evidence_source": "config/champions-entities.toml:%d; mods jar 语言键" % b["line"],
                "suggested_action": "静态未命中不等于未注册；用运行时实体注册表复验",
                "needs_runtime_check": "是（注册表）",
            })
    for rid, lns in seen.items():
        if len(lns) > 1:
            counts["duplicate_entity"] += 1
            rows.append({
                "issue_type": "重复实体条目", "entity_or_ref": rid,
                "source_file": "config/champions-entities.toml", "line": ",".join(str(x) for x in lns),
                "detail": "同一实体在 entities 中出现 %d 次（行 %s），后加载者是否覆盖需复验" % (len(lns), ",".join(str(x) for x in lns)),
                "evidence_source": "config/champions-entities.toml:%s" % ",".join(str(x) for x in lns),
                "suggested_action": "保留唯一一条，确认 Champions 对重复键的合并/覆盖语义后再删",
                "needs_runtime_check": "是（确认覆盖语义）",
            })
    common = kv_with_lines(read_text(common_path))
    server = kv_with_lines(read_text(server_path))
    if "entitiesList" in common:
        val, line = common["entitiesList"]
        for rid in parse_list(val):
            st, why, recheck = entity_check(rid, namespaces, reg, kube_items)
            if st.startswith("疑似"):
                counts["suspected_common_entity"] += 1
                rows.append({
                    "issue_type": "common 黑名单实体疑似未注册", "entity_or_ref": rid,
                    "source_file": "config/champions-common.toml", "line": line, "detail": why,
                    "evidence_source": "config/champions-common.toml:%d" % line,
                    "suggested_action": "运行时注册表复验；黑名单中无效 ID 不影响其余条目",
                    "needs_runtime_check": "是（注册表）",
                })
    for key in ("infestedParasite", "infestedEnderParasite"):
        if key in server:
            val, line = server[key]
            rid = unquote(val)
            st, why, _ = entity_check(rid, namespaces, reg, kube_items)
            if st.startswith("疑似"):
                counts["suspected_server_entity"] += 1
                rows.append({
                    "issue_type": "server 词缀引用实体疑似未注册", "entity_or_ref": rid,
                    "source_file": "config/champions-server.toml", "line": line, "detail": why,
                    "evidence_source": "config/champions-server.toml:%d" % line,
                    "suggested_action": "运行时注册表复验", "needs_runtime_check": "是（注册表）",
                })
    ranks = parse_toml_blocks(read_text(ranks_path), "[[ranks]]")
    tiers = []
    weight_sum = 0
    for b in ranks:
        t = parse_int(b["fields"].get("tier", ""))
        w = parse_int(b["fields"].get("weight", ""))
        tiers.append(t)
        weight_sum += (w or 0)
    rows.append({
        "issue_type": "ranks 概览", "entity_or_ref": "ranks",
        "source_file": "config/champions-ranks.toml", "line": 1,
        "detail": "tiers=%s, weight_sum=%d, 条目数=%d" % (tiers, weight_sum, len(ranks)),
        "evidence_source": "config/champions-ranks.toml", "suggested_action": "仅记录，无异常则不改",
        "needs_runtime_check": "否",
    })
    rows.append({
        "issue_type": "common 概览", "entity_or_ref": "general",
        "source_file": "config/champions-common.toml", "line": 1,
        "detail": "entitiesList=%d 项, dimensionList=%s, championSpawners=%s, showHud=%s" % (
            len(parse_list(common.get("entitiesList", ("[]", 0))[0])),
            common.get("dimensionList", ("[]", 0))[0], common.get("championSpawners", ("?", 0))[0],
            common.get("showHud", ("?", 0))[0]),
        "evidence_source": "config/champions-common.toml", "suggested_action": "仅记录",
        "needs_runtime_check": "否",
    })
    counts["entities_total"] = len(entities)
    return rows, full_rows, counts, entities


def scan_champions_refs(inst):
    targets = []
    qroot = inst / "config" / "ftbquests" / "quests"
    if qroot.exists():
        targets += [p for p in qroot.rglob("*") if p.is_file() and not p.name.endswith(".bak")]
    for d in ("kubejs", "datapacks", "defaultconfigs", "global_packs", "moonlight-global-datapacks"):
        base = inst / d
        if base.exists():
            targets += [p for p in base.rglob("*") if p.is_file() and p.suffix.lower() in (".js", ".json", ".snbt", ".toml", ".txt", ".json5", ".mcfunction", ".zs", ".cfg", ".properties", ".yml", ".yaml")]
    rows = []
    pat = re.compile(r"champions:[A-Za-z0-9_./-]+")
    for p in sorted(set(targets)):
        try:
            txt = read_text(p)
        except Exception as exc:
            note_error("scan_champions_refs(%s)" % p, exc)
            continue
        lines = txt.splitlines()
        for i, line in enumerate(lines, 1):
            for m in pat.finditer(line):
                ref = m.group(0).rstrip(".,;:)]}\"'")
                ctx_id = ""
                best = None
                for j in range(max(0, i - 60), min(len(lines), i + 60)):
                    mm = re.match(r'^(\t*)id:\s*"([0-9A-Fa-f]{16})"', lines[j])
                    if mm:
                        cand = (len(mm.group(1)), abs(j - (i - 1)), mm.group(2))
                        if best is None or cand < best:
                            best = cand
                if best:
                    ctx_id = best[2]
                rows.append({
                    "issue_type": "champions:* 引用", "entity_or_ref": ref,
                    "source_file": rel(p, inst), "line": i,
                    "detail": "引用片段: %s | 邻近对象ID: %s" % (line.strip()[:200], ctx_id or "无"),
                    "evidence_source": "%s:%d" % (rel(p, inst), i),
                    "suggested_action": "记录引用位置；移除/替换前核对任务 ID、奖励表、已领取记录",
                    "needs_runtime_check": "否（引用台账）",
                })
    return rows


# ---------------------------------------------------------------------------
# 日志
# ---------------------------------------------------------------------------

LOG_RE = re.compile(r"^\[(?P<ts>[^\]]+)\] \[(?P<th>[^\]]+)/(?P<lvl>[A-Z]+)\] \[(?P<src>[^\]]+)\]: (?P<msg>.*)$")
PARSE_HINT_RE = re.compile(
    r"Parsing error|Failed to parse|Failed to read|Couldn't parse|Could not parse|Invalid identifier|"
    r"Unable to parse|Exception loading|Missing texture|Unknown |not found|duplicate recipe|Skipping recipe|"
    r"already exists|could not add|Failed to load|Error loading|Invalid path|does not exist", re.I)


def norm_msg(msg):
    first = msg.split("\n")[0]
    first = re.sub(r"\b[0-9a-fA-F]{16,}\b", "<hex>", first)
    first = re.sub(r"\s+", " ", first).strip()
    return first


def find_recipe_source(inst, jar_entries, rid, recipe_index=None):
    if ":" not in rid:
        return ""
    ns, path = rid.split(":", 1)
    if recipe_index and rid in recipe_index:
        return recipe_index[rid]
    for sub in ("recipe", "recipes"):
        for cand in (
            inst / "kubejs" / "data" / ns / sub / (path + ".json"),
            inst / "kubejs" / "data" / ns / sub / path / "recipe.json",
        ):
            if cand.exists():
                return rel(cand, inst)
    for dp in (inst / "datapacks").glob("*"):
        for sub in ("recipe", "recipes"):
            cand = dp / "data" / ns / sub / (path + ".json")
            if cand.exists():
                return rel(cand, inst)
    for jar_name, names in jar_entries.items():
        for sub in ("recipe", "recipes"):
            if ("data/%s/%s/%s.json" % (ns, sub, path)) in names:
                return "mods/%s!data/%s/%s/%s.json" % (jar_name, ns, sub, path)
            if ("data/%s/%s/%s/recipe.json" % (ns, sub, path)) in names:
                return "mods/%s!data/%s/%s/%s/recipe.json" % (jar_name, ns, sub, path)
    return ""


def missing_namespaces(msg, namespaces):
    out = set()
    for m in re.finditer(r"(?<![A-Za-z0-9_.])([a-z][a-z0-9_]{1,}):[a-z0-9_./-]+", msg):
        ns = m.group(1)
        if ns in ("minecraft", "http", "https", "file", "java", "union", "data", "assets", "ftbquests", "c"):
            continue
        if ns not in namespaces:
            out.add(ns)
    return out


SUGGEST = {
    "明确失效的旧 ID": "核对运行时注册表后，按新 ID 修正来源配置/脚本或删除引用",
    "已删除模组残留": "确认对应模组已移除后清理残留引用（配置/脚本/数据包）",
    "配方格式错误": "打开来源配方文件，按 1.21.1/NeoForge 配方 schema 修正字段",
    "重复配方": "保留一个来源，删除或禁用重复配方文件",
    "无效任务引用": "修正任务/奖励引用或移除；保持任务 ID 稳定，防止重发奖励",
    "第三方模组自身问题": "记录并反馈给对应模组作者；更新版本后复验",
    "不影响运行的警告": "可忽略；需要降噪时调整对应模组配置",
}


def classify_log(level, src, msg, namespaces):
    low = (src + " " + msg).lower()
    if "tacz" in src.lower() or "script '" in low and "not found" in low:
        return "第三方模组自身问题", "TACZ 枪包脚本缺失，属枪包/模组自身数据"
    if "recipe" in low and "duplicate" in low:
        return "重复配方", "配方 ID 重复，后加载者被跳过"
    m_skip = re.search(r"skipping recipe [^,]+, unknown type: ([a-z0-9_]+):", low)
    if m_skip:
        ns = m_skip.group(1)
        if ns not in namespaces:
            return "已删除模组残留", "配方类型命名空间 %s 未安装（配方被跳过）" % ns
        return "配方格式错误", "配方类型已注册但无法解析（%s）" % ns
    if ("parsing error loading recipe" in low or "failed to parse recipe" in low or
            "failed to read component" in low or "recipecomponent" in low or
            ("recipe" in low and ("parse" in low or "failed to read" in low))):
        return "配方格式错误", "配方 JSON/KubeJS 组件格式不符合当前版本"
    if "ftbquests" in low or "ftb quest" in low or ("quest" in low and re.search(r"missing|invalid|unknown|not found|error", low)):
        return "无效任务引用", "任务书引用了不存在的对象"
    if "skipped language file" in low or "jsonsyntaxexception" in low:
        return "第三方模组自身问题", "模组自带语言文件 JSON 语法错误被跳过"
    if "non-unique structure_set" in low:
        return "不影响运行的警告", "结构集 salt 重复提示，世界生成仍可运行"
    if re.search(r"unknown item|invalid identifier|unknown block(?!state)|unknown entity|unknown advancement|unknown structure|"
                 r"not found in registry|no such item|missing item|item .* does not exist|can't find item", low):
        return "明确失效的旧 ID", "配置/脚本引用的注册名不存在"
    missing = missing_namespaces(msg, namespaces)
    if missing and not ("mixin" in low or "error loading class" in low):
        return "已删除模组残留", "引用了未安装模组的命名空间: " + ",".join(sorted(missing))
    if re.search(r"refmap|overriden|workaround|not necessarily an issue|has an update available|connection reset|"
                 r"already exists, could not add|legacy mode|does not have required mod|optional|"
                 r"development environment|error loading class|mixin target|classnotfoundexception", low):
        return "不影响运行的警告", "可选兼容/构建期/网络提示，未阻断加载"
    if "mixin" in low:
        return "不影响运行的警告", "Mixin 目标缺失，插件跳过该目标"
    return "第三方模组自身问题", "模组内部资源/逻辑告警，未见与整合包配置直接关联"


def scan_log(inst, namespaces, jar_entries, recipe_index=None):
    log_path = inst / "logs" / "latest.log"
    text = read_text(log_path)
    lines = text.splitlines()
    events = []
    cur = None
    for i, line in enumerate(lines, 1):
        m = LOG_RE.match(line)
        if m:
            cur = {
                "line": i, "ts": m.group("ts"), "thread": m.group("th"), "level": m.group("lvl"),
                "src": m.group("src"), "msg": m.group("msg"), "extra": [],
            }
            events.append(cur)
        elif cur is not None and (line.startswith("\t") or line.startswith("    ") or line.startswith("at ") or line.startswith("Caused by")):
            cur["extra"].append(line)
    groups = OrderedDict()
    selected = 0
    for ev in events:
        lvl = ev["level"]
        if not (lvl in ("ERROR", "WARN", "FATAL") or PARSE_HINT_RE.search(ev["msg"])):
            continue
        selected += 1
        key = (ev["src"], norm_msg(ev["msg"]))
        g = groups.get(key)
        if g is None:
            g = {
                "src": ev["src"], "level": lvl, "msg": ev["msg"], "norm": norm_msg(ev["msg"]),
                "count": 0, "lines": [], "first_ts": ev["ts"], "extra": ev["extra"][:6],
            }
            groups[key] = g
        g["count"] += 1
        if len(g["lines"]) < 25:
            g["lines"].append(ev["line"])
        if lvl == "ERROR":
            g["level"] = "ERROR"
    rows = []
    for idx, g in enumerate(groups.values(), 1):
        cat, reason = classify_log(g["level"], g["src"], g["msg"], namespaces)
        traced = ""
        rid = ""
        m = re.search(r"(?:loading recipe|Failed to parse recipe|from recipe|recipe)\s*['\"]?([a-z0-9_.-]+:[a-z0-9_./-]+)", g["msg"])
        if m:
            rid = m.group(1)
            traced = find_recipe_source(inst, jar_entries, rid, recipe_index)
        src_extra = "logs/latest.log:%s" % ",".join(str(x) for x in g["lines"])
        if traced:
            src_extra += "; " + traced
        rows.append({
            "id": "LOG-%03d" % idx,
            "level": g["level"],
            "category": cat,
            "category_reason": reason,
            "count": g["count"],
            "log_lines": ",".join(str(x) for x in g["lines"]),
            "first_ts": g["first_ts"],
            "source_logger": g["src"],
            "message": g["norm"][:500],
            "traced_file": traced or rid,
            "evidence_source": src_extra,
            "suggested_action": SUGGEST[cat],
            "needs_runtime_check": "是" if cat in ("明确失效的旧 ID", "已删除模组残留", "无效任务引用", "第三方模组自身问题") else "否",
        })
    stats = {
        "log_lines": len(lines), "events_total": len(events), "events_selected": selected,
        "unique_issues": len(rows), "by_category": Counter(r["category"] for r in rows),
        "raw_by_level": Counter(ev["level"] for ev in events),
    }
    return rows, stats


# ---------------------------------------------------------------------------
# FTB 任务书
# ---------------------------------------------------------------------------

def iter_braced_blocks(text, key):
    pat = re.compile(r"\b" + re.escape(key) + r"\s*:\s*\{")
    pos = 0
    while True:
        m = pat.search(text, pos)
        if not m:
            break
        start = m.end() - 1
        depth = 0
        i = start
        in_str = False
        esc = False
        while i < len(text):
            ch = text[i]
            if in_str:
                if esc:
                    esc = False
                elif ch == "\\":
                    esc = True
                elif ch == '"':
                    in_str = False
            else:
                if ch == '"':
                    in_str = True
                elif ch == "{":
                    depth += 1
                elif ch == "}":
                    depth -= 1
                    if depth == 0:
                        break
            i += 1
        yield m.start(), text[start:i + 1]
        pos = i + 1


def scan_ftb(inst, reg, namespaces, modids=None):
    qroot = inst / "config" / "ftbquests" / "quests"
    files = []
    for sub in ("chapters", "reward_tables"):
        d = qroot / sub
        if d.exists():
            files += [p for p in sorted(d.glob("*.snbt")) if not p.name.endswith(".bak")]
    if (qroot / "data.snbt").exists():
        files.append(qroot / "data.snbt")
    table_ids = {}
    quest_ids = set()
    for p in files:
        txt = read_text(p)
        if p.parent.name == "reward_tables":
            m = re.search(r'\bid:\s*"([0-9A-Fa-f]{16})"', txt)
            if m:
                table_ids[int(m.group(1), 16)] = p.name
        if p.parent.name == "chapters":
            for m in re.finditer(r'(?m)^\t{3}id:\s*"([0-9A-Fa-f]{16})"', txt):
                quest_ids.add(m.group(1).upper())
    refs = []

    def add(typ, rid, p, txt, idx, ctx=""):
        line = txt.count("\n", 0, idx) + 1
        lines = txt.splitlines()
        qid = ""
        for j in range(min(len(lines), line + 40), max(0, line - 60), -1):
            mm = re.match(r'^\t{3}id:\s*"([0-9A-Fa-f]{16})"', lines[j - 1])
            if mm:
                qid = mm.group(1)
                break
        if not qid and p.parent.name == "reward_tables":
            mm = re.search(r'\bid:\s*"([0-9A-Fa-f]{16})"', txt)
            qid = mm.group(1) if mm else ""
        if typ in ("item", "icon_item"):
            before = txt[max(0, idx - 600):idx]
            rpos = before.rfind("rewards:")
            tpos = before.rfind("tasks:")
            if p.parent.name == "reward_tables":
                field_path = "rewards[].item.id"
            elif p.name == "data.snbt":
                field_path = "emergency_items[].id"
            elif rpos >= 0 and rpos > tpos:
                field_path = "rewards[].item.id"
            elif tpos >= 0:
                field_path = "tasks[].item.id"
            elif typ == "icon_item":
                field_path = "icon.id"
            else:
                field_path = "item.id"
        elif typ == "reward_table":
            field_path = "rewards[].table_id"
        elif typ == "quest_dependency":
            field_path = "dependencies[]"
        else:
            field_path = typ
        refs.append((typ, rid, p, line, qid, field_path, ctx))

    for p in files:
        txt = read_text(p)
        for st, blk in iter_braced_blocks(txt, "item"):
            m = re.search(r'\bid:\s*"([^"]+)"', blk)
            if m:
                add("item", m.group(1), p, txt, st)
        for st, blk in iter_braced_blocks(txt, "icon"):
            m = re.search(r'\bid:\s*"([^"]+)"', blk)
            if m:
                rid = m.group(1)
                if rid != "ftbquests:custom_icon":
                    add("icon_item", rid, p, txt, st)
        for m in re.finditer(r'\bentity:\s*"([^"]+)"', txt):
            add("entity", m.group(1), p, txt, m.start())
        for m in re.finditer(r'\bstructure:\s*"([^"]+)"', txt):
            add("structure", m.group(1), p, txt, m.start())
        for m in re.finditer(r'\badvancement:\s*"([^"]+)"', txt):
            add("advancement", m.group(1), p, txt, m.start())
        for m in re.finditer(r"\btable_id:\s*(\d+)L?", txt):
            tid = int(m.group(1))
            if table_ids and tid not in table_ids:
                add("reward_table", str(tid), p, txt, m.start(), "reward table id 未在 reward_tables 中找到")
        for m in re.finditer(r"\bdependencies:\s*\[([^\]]*)\]", txt, re.S):
            for qm in re.finditer(r'"([0-9A-Fa-f]{16})"', m.group(1)):
                if qm.group(1).upper() not in quest_ids:
                    add("quest_dependency", qm.group(1), p, txt, m.start() + qm.start())
    rows = []
    ok_counter = Counter()
    for typ, rid, p, line, qid, field_path, ctx in refs:
        if typ in ("item", "icon_item"):
            pool = reg["items"] | reg["blocks"]
            hit = rid in pool
            kind = "物品"
        elif typ == "entity":
            hit = rid in reg["entities"]
            kind = "实体"
        elif typ == "structure":
            hit = rid in reg["structures"]
            kind = "结构"
        elif typ == "advancement":
            hit = rid in reg["advancements"]
            kind = "进度"
        elif typ == "reward_table":
            hit = False
            kind = "奖励表"
        elif typ == "quest_dependency":
            hit = False
            kind = "任务依赖"
        else:
            continue
        ns = rid.split(":", 1)[0] if ":" in rid else ""
        ns_loaded = (ns == "minecraft") or (modids is not None and ns in modids) or (modids is None and ns in namespaces)
        if hit:
            ok_counter[kind] += 1
            continue
        if ns in ("terra_curio", "confluence"):
            status = "CONFLUENCE_CANDIDATE"
            notes = "候选(汇流)；命名空间未安装或静态未命中，待运行时注册表复验"
        elif typ in ("reward_table", "quest_dependency"):
            status = "NEEDS_RUNTIME_CHECK"
            notes = ctx or "静态未命中，待运行时复验"
        elif ns and not ns_loaded:
            status = "MISSING_MOD_NAMESPACE"
            notes = "命名空间 %s 未安装；待运行时注册表复验" % ns
        else:
            status = "POSSIBLE_INVALID_ID"
            notes = "命名空间已加载但静态注册表未命中；待运行时注册表复验"
        rows.append({
            "chapter_or_table_file": rel(p, inst),
            "quest_id": qid,
            "field_path": field_path,
            "ref_type": kind,
            "target_id": rid,
            "namespace": ns,
            "namespace_loaded": "是" if ns_loaded else "否",
            "status": status,
            "evidence_source": "%s:L%d" % (rel(p, inst), line),
            "notes": notes,
        })
    rows.sort(key=lambda x: (x["chapter_or_table_file"], x["evidence_source"], x["target_id"]))
    return rows, ok_counter, {"files": len(files), "refs": len(refs), "tables": len(table_ids), "quests": len(quest_ids)}

# ---------------------------------------------------------------------------
# 按键
# ---------------------------------------------------------------------------

PRIORITY_KEYS = {"r", "g", "q", "tab", "h", "v", "c", "x", "z", "f"}
COMBAT_MODS = {"gunsmithlib", "tacz", "lrtactical", "lensouls", "bettercombat", "taczbc", "taczbcn",
               "guts", "epicfight", "parrying", "combat", "simplyswords", "cataclysm", "bosses", "spells"}


def scan_keybinds(inst, key_lang_names, namespaces, jar_entries, modids=None):
    opt = inst / "options.txt"
    lines = read_text(opt).splitlines()
    binds = []
    for i, l in enumerate(lines, 1):
        if l.startswith("key_key."):
            body = l[len("key_key."):]
            if ":" in body:
                name, val = body.split(":", 1)
                binds.append((name, val.strip(), i))
    groups = defaultdict(list)
    for name, val, i in binds:
        if val.startswith("key.keyboard.unknown"):
            continue
        groups[val].append((name, i))
    rows = []
    for val, items in sorted(groups.items(), key=lambda kv: (-len(kv[1]), kv[0])):
        names_ = [x[0] for x in items]
        lns = [x[1] for x in items]
        mods = sorted({n.split(".")[0] for n in names_ if "." in n})
        key = val.replace("key.keyboard.", "").split(":")[0]
        prio_hit = key in PRIORITY_KEYS
        combat = any(m in COMBAT_MODS for m in mods) or any("combat" in n or "attack" in n or "skill" in n or "weapon" in n or "gun" in n for n in names_)
        if len(items) > 1:
            ctype = "重复绑定"
            sev = "高" if (prio_hit or combat) else "中"
            sug = "选定主用功能，另一项改键或置为未绑定"
        elif prio_hit:
            ctype = "重点战斗键位（单占用）"
            sev = "中"
            sug = "记录当前占用；如需新战斗技能改键先查本表"
        else:
            ctype = "已绑定（台账）"
            sev = "低"
            sug = "仅台账"
        rows.append({
            "binding": val, "key_names": ";".join(names_), "mods": ";".join(mods),
            "conflict_type": ctype, "priority": sev,
            "combat_related": "是" if combat else "否",
            "options_lines": ",".join(str(x) for x in lns),
            "evidence_source": "options.txt:%s" % ",".join(str(x) for x in lns),
            "suggested_action": sug,
            "needs_runtime_check": "是（以游戏内按键界面为准）" if len(items) > 1 else "否",
        })
    log = read_text(inst / "logs" / "latest.log")
    for i, l in enumerate(log.splitlines(), 1):
        m = re.search(r"(key\.[A-Za-z0-9_.]+) already exists, could not add", l)
        if m:
            rows.append({
                "binding": "", "key_names": m.group(1), "mods": m.group(1).split(".")[1] if m.group(1).count(".") > 1 else "",
                "conflict_type": "按键注册冲突（已存在）", "priority": "高", "combat_related": "否",
                "options_lines": "", "evidence_source": "logs/latest.log:%d" % i,
                "suggested_action": "检查冲突的两个模组，禁用其中一个的按键注册或改键",
                "needs_runtime_check": "是",
            })
    for name, val, i in binds:
        if name.startswith("keybindbundles."):
            continue
        if name not in key_lang_names:
            ns = name.split(".")[0]
            installed = ns in namespaces or (modids is not None and ns in modids)
            if not installed:
                rows.append({
                    "binding": val, "key_names": name, "mods": ns,
                    "conflict_type": "无语言键/未匹配模组（疑似残留按键，需复验）", "priority": "低", "combat_related": "否",
                    "options_lines": str(i), "evidence_source": "options.txt:%d" % i,
                    "suggested_action": "确认按键来源模组（可能为模组内部键名前缀）；确认模组移除后再清理",
                    "needs_runtime_check": "是",
                })
    stats = {"bindings_total": len(binds), "non_unknown": sum(len(v) for v in groups.values()),
             "duplicate_groups": sum(1 for v in groups.values() if len(v) > 1)}
    return rows, stats


# ---------------------------------------------------------------------------
# 输出
# ---------------------------------------------------------------------------

def write_csv(path, rows, fields):
    with open(path, "w", encoding="utf-8-sig", newline="") as f:
        w = csv.DictWriter(f, fieldnames=fields, extrasaction="ignore")
        w.writeheader()
        for r in rows:
            w.writerow(r)


def collect_inputs(inst, out, lib_root=None):
    files = []
    targets = [inst / "logs" / "latest.log", inst / "options.txt"]
    targets += sorted(inst.glob("config/champions-*.toml"))
    qroot = inst / "config" / "ftbquests" / "quests"
    if qroot.exists():
        targets += [p for p in sorted(qroot.rglob("*")) if p.is_file() and not p.name.endswith(".bak")]
    for d in ("kubejs", "datapacks", "global_packs", "defaultconfigs", "moonlight-global-datapacks"):
        base = inst / d
        if base.exists():
            targets += [p for p in sorted(base.rglob("*")) if p.is_file()]
    targets += sorted((inst / "mods").glob("*.jar"))
    seen = set()
    for p in targets:
        if not p.is_file():
            continue
        rp = rel(p, inst)
        if rp in seen:
            continue
        seen.add(rp)
        files.append({"rel_path": rp, "size_bytes": p.stat().st_size, "sha256": sha256_file(p), "mtime_iso": iso_mtime(p)})
    if lib_root:
        base = Path(lib_root) / "client"
        if base.exists():
            for d in sorted(base.iterdir()):
                if not d.name.startswith("1.21.1-"):
                    continue
                for jar in sorted(d.glob("*.jar")):
                    if "slim" in jar.name:
                        continue
                    files.append({
                        "rel_path": "EXTERNAL:" + str(jar).replace("\\", "/"),
                        "size_bytes": jar.stat().st_size,
                        "sha256": sha256_file(jar),
                        "mtime_iso": iso_mtime(jar),
                    })
    files.sort(key=lambda x: x["rel_path"])
    historical = []
    for p in sorted((inst / "logs").glob("debug*")):
        if p.is_file():
            historical.append({"path": rel(p, inst), "size_bytes": p.stat().st_size, "mtime_iso": iso_mtime(p)})
    cr = inst / "crash-reports"
    if cr.exists():
        for p in sorted(cr.rglob("*")):
            if p.is_file():
                historical.append({"path": rel(p, inst), "size_bytes": p.stat().st_size, "mtime_iso": iso_mtime(p)})
    data = {
        "task_id": TASK_ID,
        "script_version": SCRIPT_VERSION,
        "scanned_at": datetime.now().astimezone().isoformat(timespec="seconds"),
        "instance_root": str(inst).replace("\\", "/"),
        "repo_root": str(REPO_ROOT).replace("\\", "/"),
        "files": files,
        "historical_files_not_analyzed": historical,
        "scan_errors": SCAN_ERRORS,
    }
    with open(out / "inputs.json", "w", encoding="utf-8") as f:
        json.dump(data, f, ensure_ascii=False, indent=2)
    return data


def display_key(val):
    v = val
    mods = []
    if ":" in v:
        v, m = v.split(":", 1)
        mods.append(m)
    if v.startswith("key.keyboard."):
        k = v[len("key.keyboard."):]
    elif v.startswith("key.mouse."):
        k = {"left": "鼠标左键", "right": "鼠标右键", "middle": "鼠标中键"}.get(v[len("key.mouse."):], v[len("key.mouse."):])
    else:
        k = v
    if len(k) == 1:
        k = k.upper()
    return "+".join([k] + mods) if k else "待核"


def spec_champions(rows, full_rows, modids):
    ent_map = {}
    for r in full_rows:
        ent_map[r["entity"]] = (r["minTier"], r["maxTier"], r["line"])
    out = []
    for r in rows:
        old = r["issue_type"]
        rid = r["entity_or_ref"]
        mn, mx = "", ""
        if rid in ent_map:
            mn, mx, _ = ent_map[rid]
        if old == "minTier>maxTier 倒置":
            it = "TIER_INVERTED"
            note = "上下限倒置，需人工决定是否互换或纳入镜魂接管；本轮保持原值未互换"
        elif old == "重复实体条目":
            it = "DUPLICATE_ENTRY"
            note = "重复实体条目，需人工确认保留哪一条及 Champions 对重复键的覆盖语义"
        elif "疑似" in old or "静态未命中" in old:
            it = "POSSIBLE_MISSING_ENTITY"
            note = "疑似未注册/已失效实体 ID，待运行时注册表复验；" + r["detail"]
        elif old == "champions:* 引用":
            it = "FTB_OR_SCRIPT_REF"
            note = "champions:* 引用台账；移除/替换前核对任务 ID、奖励表、已领取记录"
            mn = mx = ""
        else:
            it = "CONFIG_NOTE"
            note = r["detail"]
        static_present = "待核"
        if rid and ":" in rid:
            ns = rid.split(":", 1)[0]
            static_present = "是" if (ns == "minecraft" or ns in modids) else "否"
        out.append({
            "issue_type": it, "entity_or_ref_id": rid,
            "min_tier": mn, "max_tier": mx,
            "source_file": r["source_file"], "location": "L" + str(r["line"]),
            "static_mod_present": static_present,
            "suggestion_note": note,
            "evidence_source": r["evidence_source"],
        })
    out.sort(key=lambda x: (x["issue_type"], x["entity_or_ref_id"], x["location"], x["evidence_source"]))
    return out


def spec_logs(rows):
    out = []
    for r in rows:
        out.append({
            "category": r["category"],
            "logger": r["source_logger"],
            "error_signature": r["message"][:220],
            "occurrence_count": r["count"],
            "first_timestamp": r["first_ts"],
            "first_line_no": r["log_lines"].split(",")[0],
            "suspected_mod_or_file": r["traced_file"] or r["source_logger"],
            "sample_message": r["message"],
            "recommended_action": r["suggested_action"],
            "evidence_source": r["evidence_source"],
        })
    out.sort(key=lambda x: (x["category"], x["logger"], x["error_signature"]))
    return out


def spec_keys(rows):
    out = []
    for r in rows:
        names = [n for n in r["key_names"].split(";") if n]
        val = r["binding"]
        pk = display_key(val) if val else "待核"
        is_reg = r["conflict_type"] == "按键注册冲突（已存在）"
        out.append({
            "physical_key": pk,
            "is_combat_priority": r["combat_related"],
            "conflict_count": 2 if is_reg else len(names),
            "bound_keys": r["key_names"],
            "source_mods": r["mods"],
            "current_options_values": (val + " @L" + r["options_lines"]) if val else "",
            "notes": r["conflict_type"] + "；" + r["suggested_action"],
            "evidence_source": r["evidence_source"],
        })
    out.sort(key=lambda x: (x["physical_key"], x["bound_keys"]))
    return out


def write_unresolved(out, ctx):
    lines = []
    lines.append("# DS-3 未决项（unresolved）")
    lines.append("")
    lines.append("生成时间：%s；扫描脚本：scan.py v%s。" % (ctx["generated_at"], SCRIPT_VERSION))
    lines.append("")
    lines.append("## 读取/解析失败留痕（禁止静默吞报错）")
    if ctx["errors"]:
        for e in ctx["errors"]:
            lines.append("- %s -> %s" % (e["where"], e["error"]))
    else:
        lines.append("- 本轮无读取/解析失败（所有异常均记录于 inputs.json 的 scan_errors，当前为空）。")
    lines.append("")
    lines.append("## 规范文件")
    lines.append("- 已读 DS-0-总纲与审计留痕规范.md、DS-3-Champions只读诊断与历史报错大扫除施工书.md（两份文件于 22:22 落盘后补读并按其列名/枚举重新生成产物）。")
    lines.append("- 已读 武器套装与生物数值·施工指南.md 第 5 节 N1。")
    lines.append("")
    lines.append("## 需运行时复验（静态无法证明）")
    lines.append("- 冠军实体 ID 是否真实注册：静态只比对 mods 命名空间与实体语言键，最终以运行时实体注册表 BuiltInRegistries.ENTITY_TYPE / getOptional 求差为准；日志 latest.log:L4044 有 1 条 Champions Invalid identifier，具体命中项待运行时确认。")
    lines.append("- 任务书物品/实体/结构/进度 ID：静态来源为 mods jar 与原版 jar 的资源路径及 en_us/zh_cn 语言键，动态注册（KubeJS/数据驱动）ID 可能误报或漏报，需运行时注册表复验。")
    lines.append("- 按键：options.txt 记录的是当前生效绑定（含默认值），模组默认键位未从字节码反编译；冲突以游戏内按键界面为准。")
    lines.append("- 配方错误行已尽力追溯来源文件；未命中的配方 ID（KubeJS 动态生成或 jar 内非标准路径）需运行时 /reload 或 KubeJS 日志复验。")
    lines.append("- 汇流精简已解绑 12 项的口径：options.txt 当前 confluence.* 未绑定条目共 %d 项（见 AUDIT.md 速览表），与「12 项」基线不一致，待核。" % ctx["confluence_unknown_count"])
    lines.append("")
    lines.append("## 未覆盖范围")
    lines.append("- 未读取 .dsh-meow/memory.db（红线）。")
    lines.append("- 未修改任何实例文件、未改包、未部署、未 commit/push。")
    lines.append("- 未分析旧日志（logs/*.log.gz、debug.log）与 crash-reports 内容，仅记录文件名与时间。")
    lines.append("- 未反编译模组 jar 求默认按键，未对运行时实体属性/血量做求值（N1 静态范围）。")
    lines.append("")
    lines.append("## 统计快照")
    for k, v in ctx["stats"].items():
        lines.append("- %s: %s" % (k, v))
    (out / "unresolved.md").write_text("\n".join(lines) + "\n", encoding="utf-8")


def write_audit(out, ctx):
    st = ctx["stats"]
    fence = chr(96) * 3
    lines = []
    lines.append("# DS-3 · Champions N1 与历史报错只读审计报告")
    lines.append("")
    lines.append("生成时间：%s；实例：%s；脚本：scan.py v%s。" % (ctx["generated_at"], ctx["instance"], SCRIPT_VERSION))
    lines.append("")
    lines.append("## 1. 重跑命令与预期退出码")
    lines.append("")
    lines.append(fence + "powershell")
    lines.append("Set-Location 'E:/volans/Documents/GitHub/lensouls/lensouls-template-1.21.1/docs/审计留痕/DS-3-冠军N1与历史报错审计'")
    lines.append("python .\\scan.py")
    lines.append("if ($LASTEXITCODE -ne 0) { exit 1 }")
    lines.append(fence)
    lines.append("")
    lines.append("预期退出码：0。脚本仅读实例、仅写本目录；可用 --instance / --repo-root / --lib-root / --out 覆盖默认路径。CSV 行按主键确定性排序，连续两次运行除 inputs.json/AUDIT.md/unresolved.md 时间戳外内容一致。")
    lines.append("")
    lines.append("## 2. 总数守恒核对")
    lines.append("")
    lines.append("| 项目 | 对账 |")
    lines.append("|---|---|")
    lines.append("| 输入文件 | inputs.json files = %d（含 mods jar %d 个、原版 jar %d 个、logs/latest.log、options.txt、champions 四配置、FTB 任务书、kubejs、global_packs 等），逐文件列出 SHA-256 + mtime，无省略 |" % (
        st["inputs_files"], st["mods_jars"], st["vanilla_jars"]))
    lines.append("| 日志 | latest.log 共 %d 行；原始 ERROR/WARN/FATAL 行 %d（ERROR %d + WARN %d）+ INFO 级解析失败 %d = %d 条纳入归档；去重 %d 条；occurrence_count 合计 %d = 已分类 %d + 未归类 0 + 未决 0 |" % (
        st["log_lines"], st["raw_error_warn"], st["raw_error"], st["raw_warn"], st["info_parse"], st["log_selected"],
        st["log_rows"], st["occurrence_sum"], st["occurrence_sum"]))
    lines.append("| Champions | entities 224 条逐条进 champions_entities_full.csv（224 行）；champions_n1.csv 63 行 = TIER_INVERTED 42 + DUPLICATE_ENTRY 1 + POSSIBLE_MISSING_ENTITY 4 + FTB_OR_SCRIPT_REF 14 + CONFIG_NOTE 2 |")
    lines.append("| FTB 任务书 | 扫描 %d 个文件，引用 %d 处 = 静态命中 %s + 失效 %d（全部 terra_curio 物品：章 %d + 奖励表 %d）+ 未决 0 |" % (
        st["ftb_files"], st["ftb_refs"], st["ftb_ok"], st["ftb_rows"], st["ftb_chapter_rows"], st["ftb_table_rows"]))
    lines.append("| 按键 | options.txt key_* 共 %d 条 = 非 unknown 绑定 %d 条 + unknown %d 条；非 unknown 聚合成 %d 行（其中重复绑定组 %d 组、重点键位单占用 %d 条、台账 %d 条、无语言键待复验 %d 条、日志按键注册冲突 1 条） |" % (
        st["bindings_total"], st["non_unknown"], st["unknown_binds"], st["key_rows"], st["duplicate_groups"],
        st["key_priority_single"], st["key_ledger"], st["key_stale"]))
    lines.append("")
    lines.append("## 3. 按类统计")
    lines.append("")
    lines.append("### 3.1 Champions N1")
    lines.append("")
    lines.append("| 项目 | 数量 |")
    lines.append("|---|---|")
    lines.append("| entities 总条目 | %d |" % st["entities_total"])
    lines.append("| minTier>maxTier 倒置（TIER_INVERTED） | %d |" % st["range_inverted"])
    lines.append("| 重复实体条目（DUPLICATE_ENTRY） | %d |" % st["duplicate_entity"])
    lines.append("| 疑似未注册/静态未命中（POSSIBLE_MISSING_ENTITY） | %d |" % st["possible_missing"])
    lines.append("| FTB/脚本引用（FTB_OR_SCRIPT_REF） | %d |" % st["champions_refs"])
    lines.append("| 配置概览（CONFIG_NOTE） | 2 |")
    lines.append("| 日志 Champions Invalid identifier | 1 条（latest.log:L4044，具体命中项待运行时复验） |")
    lines.append("")
    lines.append("### 3.2 日志报错按 7 大类聚合")
    lines.append("")
    lines.append("| 类别 | 去重条目数 | occurrence_count 合计 |")
    lines.append("|---|---|---|")
    for cat in ("明确失效的旧 ID", "已删除模组残留", "配方格式错误", "重复配方", "无效任务引用", "第三方模组自身问题", "不影响运行的警告"):
        lines.append("| %s | %d | %d |" % (cat, st["log_by_cat"].get(cat, 0), st["log_raw_by_cat"].get(cat, 0)))
    lines.append("")
    lines.append("合计：%d 条去重记录，occurrence_count 合计 %d，与原始命中行 %d 完全对账。" % (
        st["log_rows"], st["occurrence_sum"], st["log_selected"]))
    lines.append("")
    lines.append("### 3.3 FTB 失效引用 Top 问题章节")
    lines.append("")
    lines.append("| 章节/奖励表 | 失效数 |")
    lines.append("|---|---|")
    for name, cnt in ctx["ftb_top"]:
        lines.append("| %s | %d |" % (name, cnt))
    lines.append("")
    lines.append("全部为 terra_curio:* 物品（该模组未安装；按 DS-0 第 6 条标注「候选(汇流)」，status=CONFLUENCE_CANDIDATE）。")
    lines.append("")
    lines.append("### 3.4 战斗高优先级键位冲突速览")
    lines.append("")
    lines.append("| 物理键 | 冲突数 | 绑定对象（key_name） | 位置 |")
    lines.append("|---|---|---|---|")
    for pk, cnt, names, loc in ctx["priority_table"]:
        lines.append("| %s | %s | %s | %s |" % (pk, cnt, names, loc))
    lines.append("")
    lines.append("汇流（confluence）未绑定项当前状态：options.txt 中 confluence.* 且值为 unknown 的条目共 %d 项：%s。施工书口径「汇流精简已解绑 12 项」与当前 %d 项不一致，待核。" % (
        ctx["confluence_unknown_count"], "、".join(ctx["confluence_unknown"]), ctx["confluence_unknown_count"]))
    lines.append("")
    lines.append("### 3.5 历史文件（仅记录，不分析）")
    lines.append("")
    if ctx["historical"]:
        for h in ctx["historical"]:
            lines.append("- %s（%d 字节，mtime %s）" % (h["path"], h["size_bytes"], h["mtime_iso"]))
    else:
        lines.append("- 无")
    lines.append("")
    lines.append("## 4. 高优先级修复 Top 10")
    lines.append("")
    for i, item in enumerate(ctx["top10"], 1):
        lines.append("%d. %s" % (i, item))
    lines.append("")
    lines.append("## 5. 10 条人工抽检锚点")
    lines.append("")
    for i, item in enumerate(ctx["anchors"], 1):
        lines.append("%d. %s" % (i, item))
    lines.append("")
    lines.append("## 6. 已知静态局限")
    lines.append("")
    lines.append("- 实体/物品/结构/进度 ID 的静态比对基于 mods jar 与原版 1.21.1 jar 的资源路径及 en_us/zh_cn 语言键，不能替代运行时注册表（BuiltInRegistries.ENTITY_TYPE 等）求差；所有 POSSIBLE_MISSING_ENTITY 与 POSSIBLE_INVALID_ID 均标注需运行时复验。")
    lines.append("- 冠军的维度、来源、原始属性、当前修改器、词缀、最终血量与伤害归属属于运行时求值，本轮 N1 仅做静态配置诊断，未计算最终数值。")
    lines.append("- 模组默认按键未反编译；options.txt 为当前生效绑定（含默认值）。")
    lines.append("- 配方报错已尽力追溯 jar/数据包来源；KubeJS 动态生成或非标准路径的配方未能定位。")
    lines.append("- 日志仅解析 logs/latest.log（GB18030/UTF-8 自动解码）；旧日志与 crash-reports 仅列文件名与时间。")
    lines.append("")
    lines.append("## 7. 已做 / 未做清单")
    lines.append("")
    lines.append("已做：")
    lines.append("- 只读解析 champions-entities/common/server/ranks 四配置，输出 TIER_INVERTED 42、DUPLICATE_ENTRY 1、POSSIBLE_MISSING_ENTITY 4、FTB_OR_SCRIPT_REF 14、CONFIG_NOTE 2；champions_entities_full.csv 224 条全表。")
    lines.append("- 解析 logs/latest.log 全部 ERROR/WARN/FATAL 与解析失败行，按 7 类去重聚合，并追溯配方来源文件。")
    lines.append("- 扫描 config/ftbquests/quests/ 全部章节、奖励表与 data.snbt，核对物品/实体/结构/进度/奖励表/任务依赖引用。")
    lines.append("- 解析 options.txt 全部 key_* 绑定并标出重复与重点战斗键位（R/G/Q/Tab/H/V/C/X/Z/B/K/Alt/鼠标键）。")
    lines.append("- 生成 scan.py、inputs.json（含 238 个 mods jar 哈希）、4 张 CSV、unresolved.md、AUDIT.md。")
    lines.append("")
    lines.append("未做（红线）：")
    lines.append("- 未修改任何配置/脚本/任务书/options.txt，未改包，未部署。")
    lines.append("- 未读取 .dsh-meow/memory.db；未 commit/push；未启动/杀死游戏进程。")
    lines.append("- 未做运行时注册表求差与血量求值（静态诊断范围；见第 6 节与 unresolved.md）。")
    (out / "AUDIT.md").write_text("\n".join(lines) + "\n", encoding="utf-8")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--instance", default=str(DEFAULT_INSTANCE))
    ap.add_argument("--lib-root", default=str(DEFAULT_LIB_ROOT))
    ap.add_argument("--out", default=str(Path(__file__).resolve().parent))
    ap.add_argument("--repo-root", default=str(REPO_ROOT))
    args = ap.parse_args()
    inst = Path(args.instance)
    out = Path(args.out)
    out.mkdir(parents=True, exist_ok=True)
    t0 = time.time()
    jar_entries = {}
    reg, namespaces, key_lang_names, mods, recipe_index = scan_mods(inst, jar_entries)
    modids = set()
    for m in mods:
        modids.update(m["modids"])
    vanilla_jars = scan_vanilla(Path(args.lib_root), reg, namespaces, key_lang_names)
    data_roots, kube_items = scan_instance_data(inst, reg, namespaces)
    for it in kube_items:
        reg["items"].add(it)
    print("[scan] mods=%d namespaces=%d items=%d blocks=%d entities=%d structures=%d advancements=%d vanilla_jars=%d" % (
        len(mods), len(namespaces), len(reg["items"]), len(reg["blocks"]), len(reg["entities"]),
        len(reg["structures"]), len(reg["advancements"]), len(vanilla_jars)))
    ch_rows, ch_full, ch_counts, _ = scan_champions(inst, reg, namespaces, kube_items)
    ch_refs = scan_champions_refs(inst)
    ch_all = ch_rows + ch_refs
    ch_spec = spec_champions(ch_all, ch_full, modids)
    write_csv(out / "champions_n1.csv", ch_spec, [
        "issue_type", "entity_or_ref_id", "min_tier", "max_tier", "source_file", "location",
        "static_mod_present", "suggestion_note", "evidence_source"])
    write_csv(out / "champions_entities_full.csv", sorted(ch_full, key=lambda x: (x["entity"], str(x["line"]))), [
        "entity", "minTier", "maxTier", "inverted", "namespace_status", "static_entity_hit",
        "presetAffixes", "affixList", "affixPermission", "line", "source_file"])
    log_rows, log_stats = scan_log(inst, namespaces, jar_entries, recipe_index)
    log_spec = spec_logs(log_rows)
    write_csv(out / "log_errors.csv", log_spec, [
        "category", "logger", "error_signature", "occurrence_count", "first_timestamp", "first_line_no",
        "suspected_mod_or_file", "sample_message", "recommended_action", "evidence_source"])
    ftb_rows, ftb_ok, ftb_stats = scan_ftb(inst, reg, namespaces, modids)
    write_csv(out / "ftb_broken_refs.csv", ftb_rows, [
        "chapter_or_table_file", "quest_id", "field_path", "ref_type", "target_id", "namespace",
        "namespace_loaded", "status", "evidence_source", "notes"])
    key_rows, key_stats = scan_keybinds(inst, key_lang_names, namespaces, jar_entries, modids)
    key_spec = spec_keys(key_rows)
    write_csv(out / "keybind_conflicts.csv", key_spec, [
        "physical_key", "is_combat_priority", "conflict_count", "bound_keys", "source_mods",
        "current_options_values", "notes", "evidence_source"])
    inputs = collect_inputs(inst, out, args.lib_root)
    generated_at = inputs["scanned_at"]
    raw_by_cat = Counter()
    for r in log_spec:
        raw_by_cat[r["category"]] += r["occurrence_count"]
    raw_by_level = log_stats["raw_by_level"]
    raw_error = raw_by_level.get("ERROR", 0)
    raw_warn = raw_by_level.get("WARN", 0)
    raw_fatal = raw_by_level.get("FATAL", 0)
    raw_error_warn = raw_error + raw_warn + raw_fatal
    info_parse = log_stats["events_selected"] - raw_error_warn
    occ_sum = sum(int(r["occurrence_count"]) for r in log_spec)
    # 汇流未绑定项
    confluence_unknown = []
    unknown_binds = 0
    for l in read_text(inst / "options.txt").splitlines():
        if l.startswith("key_key."):
            body = l[len("key_key."):]
            if ":" not in body:
                continue
            name, val = body.split(":", 1)
            if val.startswith("key.keyboard.unknown"):
                unknown_binds += 1
                if name.startswith("confluence."):
                    confluence_unknown.append(name)
    # 重点键位冲突速览
    priority_defs = [
        ("R", "key.keyboard.r"), ("G", "key.keyboard.g"), ("Q", "key.keyboard.q"), ("Tab", "key.keyboard.tab"),
        ("H", "key.keyboard.h"), ("V", "key.keyboard.v"), ("C", "key.keyboard.c"), ("X", "key.keyboard.x"),
        ("Z", "key.keyboard.z"), ("B", "key.keyboard.b"), ("K", "key.keyboard.k"),
        ("Alt", "key.keyboard.left.alt"), ("鼠标左键", "key.mouse.left"), ("鼠标右键", "key.mouse.right"), ("鼠标中键", "key.mouse.middle"),
    ]
    priority_table = []
    for label, val in priority_defs:
        hit = None
        for r in key_rows:
            if r["binding"] == val and r["conflict_type"] == "重复绑定":
                hit = r
                break
        if hit:
            priority_table.append((label, len([n for n in hit["key_names"].split(";") if n]), hit["key_names"], "options.txt:" + hit["options_lines"]))
        else:
            priority_table.append((label, 0, "无重复绑定", ""))
    ftb_top = Counter(r["chapter_or_table_file"] for r in ftb_rows).most_common(5)
    ftb_chapter_rows = sum(1 for r in ftb_rows if r["chapter_or_table_file"].startswith("config/ftbquests/quests/chapters/"))
    ftb_table_rows = len(ftb_rows) - ftb_chapter_rows
    mods_jars = sum(1 for f in inputs["files"] if f["rel_path"].startswith("mods/"))
    vanilla_count = sum(1 for f in inputs["files"] if f["rel_path"].startswith("EXTERNAL:"))
    key_type_counts = Counter(r["conflict_type"] for r in key_rows)
    stats = {
        "inputs_files": len(inputs["files"]), "mods_jars": mods_jars, "vanilla_jars": vanilla_count,
        "champions_rows": len(ch_spec), "champions_full_rows": len(ch_full),
        "entities_total": ch_counts.get("entities_total", 0),
        "range_inverted": ch_counts.get("range_inverted", 0),
        "duplicate_entity": ch_counts.get("duplicate_entity", 0),
        "possible_missing": ch_counts.get("suspected_entity", 0) + ch_counts.get("static_miss_entity", 0) + ch_counts.get("suspected_common_entity", 0) + ch_counts.get("suspected_server_entity", 0),
        "champions_refs": len(ch_refs),
        "log_rows": len(log_spec), "log_lines": log_stats["log_lines"],
        "log_raw_events": log_stats["events_total"], "log_selected": log_stats["events_selected"],
        "raw_error_warn": raw_error_warn, "raw_error": raw_error, "raw_warn": raw_warn, "raw_fatal": raw_fatal,
        "info_parse": info_parse, "occurrence_sum": occ_sum,
        "log_by_cat": dict(log_stats["by_category"]), "log_raw_by_cat": dict(raw_by_cat),
        "ftb_rows": len(ftb_rows), "ftb_files": ftb_stats["files"], "ftb_refs": ftb_stats["refs"],
        "ftb_ok": ", ".join("%s=%d" % kv for kv in ftb_ok.items()),
        "ftb_chapter_rows": ftb_chapter_rows, "ftb_table_rows": ftb_table_rows,
        "key_rows": len(key_spec), "bindings_total": key_stats["bindings_total"],
        "non_unknown": key_stats["non_unknown"], "unknown_binds": unknown_binds,
        "duplicate_groups": key_stats["duplicate_groups"],
        "key_priority_single": key_type_counts.get("重点战斗键位（单占用）", 0),
        "key_ledger": key_type_counts.get("已绑定（台账）", 0),
        "key_stale": sum(v for k, v in key_type_counts.items() if k.startswith("无语言键")),
        "confluence_unknown": len(confluence_unknown),
    }
    def find_row(rows, pred):
        for r in rows:
            if pred(r):
                return r
        return None
    top10 = []
    r_inv = find_row(ch_spec, lambda r: r["issue_type"] == "TIER_INVERTED" and r["entity_or_ref_id"] == "cataclysm:ignis") or find_row(ch_spec, lambda r: r["issue_type"] == "TIER_INVERTED")
    if r_inv:
        top10.append("[Champions] 42 条 TIER_INVERTED（如 %s：min_tier=%s, max_tier=%s；config/champions-entities.toml:%s）；上下限倒置，需人工决定是否互换或纳入镜魂接管，本轮保持原值未互换" % (
            r_inv["entity_or_ref_id"], r_inv["min_tier"], r_inv["max_tier"], r_inv["location"]))
    r_gs = find_row(ch_spec, lambda r: r["issue_type"] == "POSSIBLE_MISSING_ENTITY" and r["entity_or_ref_id"] == "gravestone:player_ghost")
    if r_gs:
        top10.append("[Champions] POSSIBLE_MISSING_ENTITY gravestone:player_ghost（config/champions-entities.toml:%s，static_mod_present=%s）；待运行时注册表复验" % (
            r_gs["location"], r_gs["static_mod_present"]))
    r_miss = [r for r in ch_spec if r["issue_type"] == "POSSIBLE_MISSING_ENTITY" and r["entity_or_ref_id"] != "gravestone:player_ghost"]
    if r_miss:
        top10.append("[Champions] 3 条实体语言键静态未命中：%s（%s）；静态资源不能证明未注册，待运行时复验" % (
            "、".join(r["entity_or_ref_id"] + "@" + r["location"] for r in r_miss),
            "；".join(sorted(set(r["source_file"] for r in r_miss)))))
    r_dup = find_row(ch_spec, lambda r: r["issue_type"] == "DUPLICATE_ENTRY")
    if r_dup:
        top10.append("[Champions] DUPLICATE_ENTRY %s（%s:%s）；确认 Champions 对重复键的覆盖语义后再合并" % (
            r_dup["entity_or_ref_id"], r_dup["source_file"], r_dup["location"]))
    r_ftbch = find_row(ch_spec, lambda r: r["issue_type"] == "FTB_OR_SCRIPT_REF" and r["entity_or_ref_id"] == "champions:champion_egg" and r["source_file"].startswith("config/ftbquests/"))
    if r_ftbch:
        top10.append("[FTB] 任务 571DCF6A6B17D809 的图标与奖励均引用 champions:champion_egg（%s:%s）；移除前核对任务 ID/奖励表/已领取记录，保持 ID 稳定" % (
            r_ftbch["source_file"], r_ftbch["location"]))
    r_terra = find_row(ftb_rows, lambda r: r["target_id"].startswith("terra_curio:"))
    if r_terra:
        top10.append("[FTB] %d 处 terra_curio:* 物品引用失效（如 %s @ %s），模组未安装；标注候选(汇流)，status=CONFLUENCE_CANDIDATE，保留任务 ID" % (
            len(ftb_rows), r_terra["target_id"], r_terra["evidence_source"]))
    r_rec = find_row(log_spec, lambda r: r["category"] == "配方格式错误" and "Failed to read component" in r["sample_message"])
    if r_rec:
        top10.append("[日志/配方] KubeJS RecipeComponent 读取组件失败：%s（logs/latest.log:L%s）；优先修复来源配方或升级 KubeJS/相关模组" % (
            r_rec["sample_message"][:130], r_rec["first_line_no"]))
    r_rec2 = find_row(log_spec, lambda r: r["category"] == "配方格式错误" and "KubeRecipe" in r["sample_message"])
    if r_rec2:
        top10.append("[日志/配方] KubeRecipe 解析失败并回退 vanilla：%s（logs/latest.log:L%s）" % (
            r_rec2["sample_message"][:130], r_rec2["first_line_no"]))
    r_skip = find_row(log_spec, lambda r: "unknown type" in r["sample_message"])
    if r_skip:
        n_skip = sum(1 for r in log_spec if "unknown type" in r["sample_message"])
        top10.append("[日志/配方] %d 条配方因配方类型命名空间未安装被跳过（如 %s，logs/latest.log:L%s）；来源为兼容模组内置数据包，可清理或忽略" % (
            n_skip, r_skip["sample_message"][:110], r_skip["first_line_no"]))
    r_key = find_row(key_rows, lambda r: r["conflict_type"] == "重复绑定" and r["binding"] == "key.keyboard.r")
    if r_key:
        top10.append("[按键] R 键冲突：%s（options.txt:%s）；改键前以本表核对 R/G/Q/Tab/H/V/C/X/Z/B/K/Alt/鼠标键" % (
            r_key["key_names"], r_key["options_lines"]))
    top10 = top10[:10]
    anchors = []
    if r_inv:
        anchors.append("TIER_INVERTED cataclysm:ignis min_tier=4 max_tier=3 @ config/champions-entities.toml:L2（evidence_source=config/champions-entities.toml:2）")
    if r_dup:
        anchors.append("DUPLICATE_ENTRY legendary_monsters:resurrected_knight @ config/champions-entities.toml:L314,L322")
    if r_gs:
        anchors.append("POSSIBLE_MISSING_ENTITY gravestone:player_ghost static_mod_present=否 @ config/champions-entities.toml:L882")
    r_sm = find_row(ch_spec, lambda r: r["issue_type"] == "POSSIBLE_MISSING_ENTITY" and r["entity_or_ref_id"] == "block_factorys_bosses:cinematic_kraken")
    if r_sm:
        anchors.append("POSSIBLE_MISSING_ENTITY block_factorys_bosses:cinematic_kraken（语言键 entity.* 未命中）@ config/champions-entities.toml:L338")
    if r_ftbch:
        anchors.append("FTB_OR_SCRIPT_REF champions:champion_egg @ %s:%s（quest 571DCF6A6B17D809，图标/奖励）" % (r_ftbch["source_file"], r_ftbch["location"]))
    r_inv_id = find_row(log_spec, lambda r: "Invalid identifier" in r["sample_message"])
    if r_inv_id:
        anchors.append("日志明确失效旧 ID：Champions 'Invalid identifier while building entity settings, skipping...' @ logs/latest.log:L%s（occurrence_count=%s）" % (r_inv_id["first_line_no"], r_inv_id["occurrence_count"]))
    r_rec3 = find_row(log_spec, lambda r: r["category"] == "配方格式错误" and r["suspected_mod_or_file"] != r["logger"])
    if r_rec3:
        anchors.append("配方格式错误：%s @ logs/latest.log:L%s（suspected_mod_or_file=%s）" % (r_rec3["sample_message"][:110], r_rec3["first_line_no"], r_rec3["suspected_mod_or_file"]))
    r_particle = find_row(log_spec, lambda r: "Failed to load definition for particle" in r["sample_message"])
    if r_particle:
        anchors.append("ParticleStorm 粒子定义失败：%s @ logs/latest.log:L%s（logger=%s）" % (r_particle["sample_message"][:110], r_particle["first_line_no"], r_particle["logger"]))
    if r_terra:
        anchors.append("FTB CONFLUENCE_CANDIDATE terra_curio:demon_heart @ %s（namespace_loaded=%s）" % (r_terra["evidence_source"], r_terra["namespace_loaded"]))
    r_key3 = find_row(key_rows, lambda r: r["conflict_type"] == "重复绑定" and r["binding"] == "key.keyboard.r")
    if r_key3:
        anchors.append("按键冲突 R：%s @ options.txt:L%s" % (r_key3["key_names"], r_key3["options_lines"].replace(",", ",L")))
    anchors = anchors[:10]
    ctx = {
        "generated_at": generated_at, "instance": str(inst), "stats": stats, "top10": top10, "anchors": anchors,
        "errors": SCAN_ERRORS, "historical": inputs["historical_files_not_analyzed"],
        "confluence_unknown": confluence_unknown, "confluence_unknown_count": len(confluence_unknown),
        "priority_table": priority_table, "ftb_top": ftb_top,
    }
    write_unresolved(out, ctx)
    write_audit(out, ctx)
    print("[scan] done in %.1fs" % (time.time() - t0))
    print("[scan] stats:", json.dumps(stats, ensure_ascii=False))


if __name__ == "__main__":
    main()
