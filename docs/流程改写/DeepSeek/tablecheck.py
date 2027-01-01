import sys
from pathlib import Path
sys.path.insert(0, str(Path(__file__).resolve().parent))
import scan
qdir = Path(r"E:/programs/PCL2/.minecraft/versions/【摄影奇境】Photo Wanderer/config/ftbquests/quests")
refs=set()
for cf in scan.chapter_files(qdir):
    d=scan.parse_snbt(cf.read_text(encoding="utf-8-sig"))
    for q in d["quests"]:
        for r in q.get("rewards",[]) or []:
            if r.get("type") in ("random","choice") and "table_id" in r:
                refs.add(format(int(r["table_id"]),"016X"))
tables={scan.norm_id(scan.parse_snbt(f.read_text(encoding="utf-8-sig")).get("id")) for f in (qdir/"reward_tables").glob("*.snbt")}
print("referenced", sorted(refs))
print("tables", sorted(tables))
print("orphan", sorted(tables-refs))
print("missing", sorted(refs-tables))
