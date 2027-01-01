import sys, json, re
from pathlib import Path
sys.path.insert(0, str(Path(__file__).resolve().parent))
import scan
qdir = Path(r"E:/programs/PCL2/.minecraft/versions/【摄影奇境】Photo Wanderer/config/ftbquests/quests")
lang = scan.load_lang(qdir/"lang/zh_cn.snbt")
chapters = {}
for cf in scan.chapter_files(qdir):
    d = scan.parse_snbt(cf.read_text(encoding="utf-8-sig"))
    chapters[scan.norm_id(d["id"])] = d
quests = {}
for cid,ch in chapters.items():
    for q in ch["quests"]:
        quests[scan.norm_id(q["id"])] = (cid,q)
def title(qid): return lang.get("quest.%s.title"%qid,"")
print("=== non-item tasks ===")
for qid,(cid,q) in quests.items():
    for t in q.get("tasks",[]) or []:
        if t.get("type") not in ("item","checkmark"):
            print(qid, cid, "|", title(qid), "|", t.get("type"), "|", json.dumps({k:v for k,v in t.items() if k not in ("id","type")}, ensure_ascii=False)[:300])
print("=== random/choice/table rewards ===")
for qid,(cid,q) in quests.items():
    for rw in q.get("rewards",[]) or []:
        if rw.get("type") in ("random","choice","loot","table"):
            print(qid, cid, "|", title(qid), "|", rw.get("type"), "table_id=", rw.get("table_id"), "loot_size=", rw.get("loot_size"))
print("=== photo slot commands ===")
for qid,(cid,q) in quests.items():
    for rw in q.get("rewards",[]) or []:
        c = str(rw.get("command",""))
        if "photograph" in c or "curios" in c:
            print(qid, cid, "|", title(qid), "|", c)
print("=== lens tier rewards ===")
for qid,(cid,q) in quests.items():
    for rw in q.get("rewards",[]) or []:
        it = rw.get("item") or {}
        if str(it.get("id","")).startswith("lensouls:lens_tier"):
            print(qid, cid, "|", title(qid), "|", it.get("id"), "x", rw.get("count", it.get("count",1)))
print("=== key item rewards ===")
keys = ("minecraft:diamond","hooked:","exposure:camera","exposure_polaroid:instant_camera","lensouls:dimensional_hammer","lensouls:heart_of_stone","lensouls:copy_soul","lensouls:converter","lensouls:photo_album")
for qid,(cid,q) in quests.items():
    for rw in q.get("rewards",[]) or []:
        it = rw.get("item") or {}
        iid = str(it.get("id",""))
        if any(k in iid for k in keys):
            print(qid, cid, "|", title(qid), "|", iid, "x", rw.get("count", it.get("count",1)))
print("=== copy_soul tasks/rewards ===")
for qid,(cid,q) in quests.items():
    for t in q.get("tasks",[]) or []:
        it = t.get("item") or {}
        if it.get("id") == "lensouls:copy_soul":
            print("TASK", qid, cid, "|", title(qid), "|", it.get("count"), t.get("count"))
    for rw in q.get("rewards",[]) or []:
        it = rw.get("item") or {}
        if it.get("id") == "lensouls:copy_soul":
            print("REWARD", qid, cid, "|", title(qid), "|", it.get("count"))
print("=== change_page links ===")
links = []
for k,v in lang.items():
    if not isinstance(v,str): continue
    if "change_page" in v:
        for m in re.finditer(r'"value":\s*"([0-9A-Fa-f]{16})/(\d+)"', v):
            qid = m.group(1).upper()
            src = k.split(".")[1].upper() if k.startswith(("quest.","task.","reward.","chapter.")) else ""
            links.append((src,qid,k))
print("count", len(links))
for src,tgt,k in links:
    sc = quests.get(src,("",{}))[0] if src else ""
    tc = quests.get(tgt,("",{}))[0] if tgt in quests else "MISSING"
    print(src, sc, "->", tgt, tc, "|", title(tgt), "|", k)
