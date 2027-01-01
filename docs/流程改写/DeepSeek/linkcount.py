import sys, re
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
        quests[scan.norm_id(q["id"])] = cid
total=0; cross=0; missing=0; same=0
for k,v in lang.items():
    vals = v if isinstance(v,list) else [v]
    for s in vals:
        if not isinstance(s,str) or "change_page" not in s: continue
        for m in re.finditer(r'change_page.*?([0-9A-F]{16})/(\d+)', s):
            tgt=m.group(1).upper(); src=k.split(".")[1].upper()
            total+=1
            if tgt not in quests: missing+=1
            elif quests[tgt] != quests.get(src): cross+=1
            else: same+=1
print(total, "cross", cross, "same", same, "missing", missing)
