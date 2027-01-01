import sys, json
from pathlib import Path
sys.path.insert(0, str(Path(__file__).resolve().parent))
import scan
qdir = Path(r"E:/programs/PCL2/.minecraft/versions/【摄影奇境】Photo Wanderer/config/ftbquests/quests")
tables = {}
for f in sorted((qdir/"reward_tables").glob("*.snbt")):
    d = scan.parse_snbt(f.read_text(encoding="utf-8-sig"))
    tid = scan.norm_id(d.get("id",""))
    tables[tid] = (f, d)
print("tables", list(tables))
ids = [7753945520298421782,4469495902146475139,6488792429628626747,2916658513475476730,2441582999484754371,2168554353739212571,3747805373968486803]
for i in ids:
    h = format(i, '016X')
    print(i, h, "exists", h in tables)
    if h in tables:
        f,d = tables[h]
        print("  file", f.name, "loot_size", d.get("loot_size"))
        for r in d.get("rewards",[]) or []:
            it = r.get("item") or {}
            print("   ", r.get("id"), it.get("id"), it.get("count", r.get("count",1)), r.get("type","item"))
