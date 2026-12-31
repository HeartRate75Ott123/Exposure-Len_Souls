# -*- coding: utf-8 -*-
"""DS-4 库存扫描调用链静态审计 - 只读扫描脚本（Python 3 标准库）。

用法:
    python scan.py --instance <实例根> --repo <lensouls-template-1.21.1 根> --out <输出目录>
无参数时使用默认路径。脚本只读实例 mods/ 与仓库源码，只写 --out 目录。
"""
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
import zipfile

TASK_ID = "DS-4"
SCRIPT_VERSION = "1.0.0"
DEFAULT_INSTANCE = pathlib.Path("E:/programs/PCL2/.minecraft/versions/【摄影奇境】Photo Wanderer")
DEFAULT_REPO = pathlib.Path("E:/volans/Documents/GitHub/lensouls/lensouls-template-1.21.1")
DEFAULT_OUT = DEFAULT_REPO / "docs/审计留痕/DS-4-库存扫描调用链审计"

JAR_KEYWORDS = [
    ("plumes_ftb_compat-1.0.3.jar", "plumes_ftb_compat"),
    ("beyonddimensions-", "beyonddimensions"),
    ("sophisticatedbackpacks-", "sophisticatedbackpacks"),
    ("sophisticatedstorage-", "sophisticatedstorage"),
    ("ftb-quests-neoforge-", "ftb-quests"),
]

SOURCE_KEYWORDS = [
    "ReinforceInventoryScanner", "BeyondDimensionsCompat", "CopySoulSealHandler",
    "ReinforceMenu", "ZeroforgeCurse", "Capabilities.ItemHandler", "ItemStackHandler",
    "inventoryMenu", "tally(", "consume(", "sealCopySouls", "sweep(",
    "SWEEP_INTERVAL_TICKS", "SEALED_IN_CONTAINERS", "SEALING", "SEAL_FLAG",
    "PlayerTickEvent", "CurioChangeEvent", "PlayerContainerEvent",
    "sophisticated", "beyonddimensions", "matter_compress_ball",
]

MIXIN_SUFFIXES = ("ItemTaskMixin", "PlayerInventorySummaryMixin", "TeamDataMixin",
                  "QuestCompletionContextMixin", "WrappedQuestCacheMixin",
                  "ChapterPanelMixin", "RewardButtonMixin", "EditObjectMessageMixin")


def sha256_file(path: pathlib.Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def mtime_iso(path: pathlib.Path) -> str:
    ts = path.stat().st_mtime
    return datetime.datetime.fromtimestamp(ts, datetime.timezone.utc).astimezone().isoformat(timespec="seconds")


def rel_posix(path: pathlib.Path, root: pathlib.Path) -> str:
    try:
        return path.resolve().relative_to(root.resolve()).as_posix()
    except ValueError:
        return path.as_posix()


def find_jars(mods: pathlib.Path):
    jars = {}
    for keyword, key in JAR_KEYWORDS:
        matches = sorted(p for p in mods.glob("*.jar") if keyword in p.name)
        if not matches:
            raise FileNotFoundError("missing jar for keyword %r under %s" % (keyword, mods))
        jars[key] = matches[0]
    return jars


def run_javap(jar: pathlib.Path, cls: str, extra):
    cmd = ["javap", "-J-Dfile.encoding=UTF-8"] + list(extra) + ["-cp", str(jar), cls]
    proc = subprocess.run(cmd, capture_output=True, text=True, encoding="utf-8", errors="replace")
    if proc.returncode != 0:
        raise RuntimeError("javap failed (%s): %s" % (cls, proc.stderr.strip()[:500]))
    return proc.stdout


def parse_javap_methods(class_name: str, text: str, javap_rel: str):
    """从 javap -p -c 输出提取方法签名、描述符、起始行、指令数。"""
    rows = []
    lines = text.splitlines()
    sig_re = re.compile(r"^  (?:public |private |protected |static |final |abstract |synchronized |native |strictfp |default )*[^;]*\(.*\)\s*(?:throws [^;]*)?;?\s*$")
    for i, line in enumerate(lines):
        if not re.match(r"^  (?:public|private|protected|static|final|abstract|synchronized|native|default)\b", line):
            continue
        if "(" not in line or line.rstrip().endswith("\""):
            continue
        # 方法签名行（javap -c 输出中方法签名以 '(' 结尾，下一行是 Code: 或 )）
        stripped = line.strip()
        m = re.match(r"^(.*?)\s+([\w$<>]+)\((.*)\)\s*(?:throws .*)?;?$", stripped)
        if not m:
            continue
        method_name = m.group(2)
        descriptor = "(" + m.group(3) + ")"
        start_line = i + 1
        instr = 0
        j = i + 1
        while j < len(lines):
            if re.match(r"^  (?:public|private|protected|static|final|abstract|synchronized|native|default)\b", lines[j]) and "(" in lines[j] and not lines[j].startswith("    "):
                break
            if lines[j].startswith("}"):
                break
            if re.match(r"^\s+\d+: ", lines[j]):
                instr += 1
            j += 1
        rows.append({
            "class": class_name,
            "method": method_name,
            "descriptor": descriptor,
            "instruction_count": instr,
            "javap_file": javap_rel,
            "javap_line": start_line,
            "evidence_source": "%s:%d" % (javap_rel, start_line),
        })
    return rows


def write_csv(path: pathlib.Path, fieldnames, rows):
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("w", encoding="utf-8-sig", newline="") as f:
        w = csv.DictWriter(f, fieldnames=fieldnames, lineterminator="\n")
        w.writeheader()
        for row in sorted(rows, key=lambda r: tuple(str(r.get(k, "")) for k in fieldnames)):
            w.writerow(row)


def main():
    ap = argparse.ArgumentParser(description="DS-4 read-only inventory scan audit")
    ap.add_argument("--instance", default=str(DEFAULT_INSTANCE))
    ap.add_argument("--repo", default=str(DEFAULT_REPO))
    ap.add_argument("--out", default=str(DEFAULT_OUT))
    args = ap.parse_args()

    instance = pathlib.Path(args.instance)
    repo = pathlib.Path(args.repo)
    out = pathlib.Path(args.out)
    mods = instance / "mods"
    src_root = repo / "src/main/java"
    out.mkdir(parents=True, exist_ok=True)
    javap_dir = out / "javap"
    javap_dir.mkdir(parents=True, exist_ok=True)
    javap_v_dir = out / "javap_v"
    javap_v_dir.mkdir(parents=True, exist_ok=True)

    jars = find_jars(mods)

    # ---------- 1. 输入指纹 ----------
    input_files = []
    for key, jar in jars.items():
        input_files.append((jar, instance))
    for p in sorted((src_root / "com/plumejade/lensouls/reinforce").rglob("*.java")):
        input_files.append((p, repo))
    extra_src = [
        src_root / "com/plumejade/lensouls/handler/CopySoulSealHandler.java",
        src_root / "com/plumejade/lensouls/gui/ReinforceMenu.java",
        src_root / "com/plumejade/lensouls/handler/curse/ZeroforgeCurse.java",
        src_root / "com/plumejade/lensouls/LenSouls.java",
        src_root / "com/plumejade/lensouls/item/CopySoulItem.java",
    ]
    for p in extra_src:
        if p.exists():
            input_files.append((p, repo))
    seen = set()
    files_meta = []
    for path, root in input_files:
        rp = rel_posix(path, root)
        if rp in seen:
            continue
        seen.add(rp)
        files_meta.append({
            "rel_path": rp,
            "size_bytes": path.stat().st_size,
            "sha256": sha256_file(path),
            "mtime_iso": mtime_iso(path),
        })
    files_meta.sort(key=lambda d: d["rel_path"])
    inputs = {
        "task_id": TASK_ID,
        "script_version": SCRIPT_VERSION,
        "scanned_at": datetime.datetime.now().astimezone().isoformat(timespec="seconds"),
        "instance_root": instance.as_posix(),
        "repo_root": repo.as_posix(),
        "files": files_meta,
    }
    (out / "inputs.json").write_text(json.dumps(inputs, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

    # ---------- 2. plumes jar 全部类 javap ----------
    plumes_jar = jars["plumes_ftb_compat"]
    with zipfile.ZipFile(plumes_jar) as z:
        class_names = sorted(n[:-6].replace("/", ".") for n in z.namelist() if n.endswith(".class"))
    javap_rows = []
    mixin_annotation_rows = []
    for cls in class_names:
        simple = cls.split(".")[-1]
        text = run_javap(plumes_jar, cls, ["-p", "-c", "-constants"])
        rel = "javap/%s.javap.txt" % simple
        (out / rel).write_text(text, encoding="utf-8")
        javap_rows.extend(parse_javap_methods(cls, text, rel))
        if simple in MIXIN_SUFFIXES:
            vtext = run_javap(plumes_jar, cls, ["-p", "-v"])
            vrel = "javap_v/%s.javap_v.txt" % simple
            (out / vrel).write_text(vtext, encoding="utf-8")
            # 提取方法级 @Inject 注解（method=[...] at=[@... value=...]）
            cur = None
            for line in vtext.splitlines():
                if re.match(r"^  (public|private|protected|static)\b", line) and "(" in line:
                    cur = line.strip()
                if cur and re.search(r"org\.spongepowered\.asm\.mixin\.injection\.Inject\(", line):
                    mixin_annotation_rows.append({"class": cls, "method": cur, "annotation": "Inject", "evidence_source": vrel})
    javap_rows.sort(key=lambda r: (r["class"], r["method"], r["descriptor"], r["javap_line"]))
    write_csv(out / "javap_signatures.csv",
              ["class", "method", "descriptor", "instruction_count", "javap_file", "javap_line", "evidence_source"],
              javap_rows)
    # ---------- 2b. 第三方关键类 javap 证据（FTB / 超越维度 / 精妙背包） ----------
    ext_dir = out / "javap_ext"
    ext_dir.mkdir(parents=True, exist_ok=True)
    ext_jobs = [
        ("ftb", jars["ftb-quests"], [
            "dev.ftb.mods.ftbquests.util.FTBQuestsInventoryListener",
            "dev.ftb.mods.ftbquests.util.PlayerInventorySummary",
            "dev.ftb.mods.ftbquests.util.DeferredInventoryDetection",
            "dev.ftb.mods.ftbquests.FTBQuestsEventHandler",
            "dev.ftb.mods.ftbquests.quest.task.Task",
            "dev.ftb.mods.ftbquests.quest.task.ItemTask",
            "dev.ftb.mods.ftbquests.quest.TeamData",
            "dev.ftb.mods.ftbquests.quest.BaseQuestFile",
            "dev.ftb.mods.ftbquests.net.SubmitTaskMessage",
        ]),
        ("beyond", jars["beyonddimensions"], [
            "com.wintercogs.beyonddimensions.api.dimensionnet.DimensionsNet",
            "com.wintercogs.beyonddimensions.api.dimensionnet.UnifiedStorage",
            "com.wintercogs.beyonddimensions.api.storage.handler.IStackHandler",
            "com.wintercogs.beyonddimensions.common.item.NetedItem",
            "com.wintercogs.beyonddimensions.common.item.NetTerminalItem",
            "com.wintercogs.beyonddimensions.common.menu.DimensionsNetMenu",
        ]),
        ("backpacks", jars["sophisticatedbackpacks"], [
            "net.p3pp3rf1y.sophisticatedbackpacks.backpack.wrapper.BackpackWrapper",
            "net.p3pp3rf1y.sophisticatedbackpacks.backpack.BackpackItem",
        ]),
    ]
    for tag, jar, classes in ext_jobs:
        for cls in classes:
            text = run_javap(jar, cls, ["-p", "-c", "-constants"])
            rel = "javap_ext/%s.javap.txt" % cls.split(".")[-1]
            (out / rel).write_text(text, encoding="utf-8")

    write_csv(out / "mixin_annotations.csv", ["class", "method", "annotation", "evidence_source"], mixin_annotation_rows)

    # ---------- 3. 源码关键引用扫描 ----------
    ref_rows = []
    scanned_src = sorted(src_root.rglob("*.java"))
    for p in scanned_src:
        try:
            text = p.read_text(encoding="utf-8")
        except UnicodeDecodeError:
            text = p.read_text(encoding="utf-8", errors="replace")
        for ln, line in enumerate(text.splitlines(), 1):
            for kw in SOURCE_KEYWORDS:
                if kw in line:
                    ref_rows.append({
                        "file": rel_posix(p, repo),
                        "line": ln,
                        "keyword": kw,
                        "line_text": line.strip()[:300],
                        "evidence_source": "%s:%d" % (rel_posix(p, repo), ln),
                    })
    write_csv(out / "source_refs.csv", ["file", "line", "keyword", "line_text", "evidence_source"], ref_rows)

    # ---------- 4. risks.csv 证据锚点校验 ----------
    risks_path = out / "risks.csv"
    anchor_rows = []
    javap_cache = {}
    def cached_javap(jar_path, cls_name):
        k = (str(jar_path), cls_name)
        if k not in javap_cache:
            javap_cache[k] = run_javap(jar_path, cls_name, ["-p", "-c"])
        return javap_cache[k]
    if risks_path.exists():
        with risks_path.open("r", encoding="utf-8-sig", newline="") as f:
            for row in csv.DictReader(f):
                rid = row.get("risk_id", "")
                ev = row.get("evidence_source", "")
                anchors = []
                for m in re.finditer(r"([\w./-]+\.java):(\d+)", ev):
                    anchors.append(("java", m.group(1), int(m.group(2))))
                for m in re.finditer(r"([\w.-]+\.jar)::([\w.$]+)#([\w$<>]+)", ev):
                    anchors.append(("jar", m.group(1), m.group(2), m.group(3)))
                if not anchors:
                    anchor_rows.append({"risk_id": rid, "anchor": ev, "ok": "False", "detail": "no parsable anchor"})
                for a in anchors:
                    if a[0] == "java":
                        fp = repo / a[1]
                        ok, detail = False, "file missing"
                        if fp.exists():
                            n = len(fp.read_text(encoding="utf-8", errors="replace").splitlines())
                            ok = 1 <= a[2] <= n
                            detail = "line %d of %d" % (a[2], n)
                        anchor_rows.append({"risk_id": rid, "anchor": "%s:%d" % (a[1], a[2]), "ok": str(ok), "detail": detail})
                    else:
                        jar = next((p for p in mods.glob("*.jar") if a[1] in p.name), None)
                        ok, detail = False, "jar missing"
                        if jar is not None:
                            with zipfile.ZipFile(jar) as z:
                                cp = a[2].replace(".", "/") + ".class"
                                has_cls = cp in z.namelist()
                            ok = has_cls
                            detail = "class present" if has_cls else "class missing"
                            if has_cls:
                                jt = cached_javap(jar, a[2])
                                if a[3] not in jt:
                                    ok = False
                                    detail = "class present, method not found in javap"
                                else:
                                    detail = "class+method present"
                        anchor_rows.append({"risk_id": rid, "anchor": "%s::%s#%s" % (a[1], a[2], a[3]), "ok": str(ok), "detail": detail})
    write_csv(out / "risk_anchor_check.csv", ["risk_id", "anchor", "ok", "detail"], anchor_rows)

    # ---------- 5. 汇总 ----------
    summary = {
        "task_id": TASK_ID,
        "script_version": SCRIPT_VERSION,
        "jar_inputs": len(jars),
        "source_inputs": len([f for f in files_meta if f["rel_path"].endswith(".java")]),
        "plumes_classes": len(class_names),
        "javap_methods": len(javap_rows),
        "javap_instructions": sum(r["instruction_count"] for r in javap_rows),
        "mixin_inject_annotations": len(mixin_annotation_rows),
        "source_files_scanned": len(scanned_src),
        "source_refs": len(ref_rows),
        "risks_total": len({r["risk_id"] for r in anchor_rows}),
        "anchors_total": len(anchor_rows),
        "anchors_ok": sum(1 for r in anchor_rows if r["ok"] == "True"),
        "anchors_failed": sum(1 for r in anchor_rows if r["ok"] != "True"),
    }
    (out / "scan_summary.json").write_text(json.dumps(summary, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(summary, ensure_ascii=False, indent=2))
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except Exception as exc:  # 不静默：打印具体异常并以 1 退出
        print("SCAN FAILED: %s: %s" % (type(exc).__name__, exc), file=sys.stderr)
        sys.exit(1)