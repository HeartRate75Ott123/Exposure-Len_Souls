import sys
from pathlib import Path
from collections import Counter
sys.path.insert(0, str(Path(__file__).resolve().parent))
import scan
qdir = Path(r"E:/programs/PCL2/.minecraft/versions/【摄影奇境】Photo Wanderer/config/ftbquests/quests")
qids=Counter(); tids=Counter(); rids=Counter()
for cf in scan.chapter_files(qdir):
    d=scan.parse_snbt(cf.read_text(encoding="utf-8-sig"))
    for q in d["quests"]:
        qids[scan.norm_id(q["id"])]+=1
        for t in q.get("tasks",[]) or []: tids[scan.norm_id(t["id"])]+=1
        for r in q.get("rewards",[]) or []: rids[scan.norm_id(r["id"])]+=1
print("quests",sum(qids.values()),"unique",len(qids),"dups",[k for k,v in qids.items() if v>1])
print("tasks",sum(tids.values()),"unique",len(tids),"dups",[k for k,v in tids.items() if v>1][:10])
print("rewards",sum(rids.values()),"unique",len(rids),"dups",[k for k,v in rids.items() if v>1][:10])
