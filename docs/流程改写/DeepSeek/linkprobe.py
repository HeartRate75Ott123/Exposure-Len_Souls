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
links=[]
for k,v in lang.items():
    vals = v if isinstance(v,list) else [v]
    for s in vals:
        if not isinstance(s,str) or "change_page" not in s: continue
        for m in re.finditer(r'change_page.*?([0-9A-F]{16})/(\d+)', s):
            tgt=m.group(1).upper()
            src = k.split(".")[1].upper() if k.startswith(("quest.","task.","reward.","chapter.")) else ""
            links.append((src,tgt,k))
print("count",len(links))
for src,tgt,k in links:
    sc = quests.get(src,("",{}))[0] if src else ""
    tc = quests.get(tgt,("",{}))[0] if tgt in quests else "MISSING"
    print(src, sc, "->", tgt, tc, "|", title(tgt), "|", k)
