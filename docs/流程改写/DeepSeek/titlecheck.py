import sys
from pathlib import Path
sys.path.insert(0, str(Path(__file__).resolve().parent))
import scan
qdir = Path(r"E:/programs/PCL2/.minecraft/versions/【摄影奇境】Photo Wanderer/config/ftbquests/quests")
d=scan.parse_snbt((qdir/"chapters/39a3ef1816dd2d63.snbt").read_text(encoding="utf-8-sig"))
qs={scan.norm_id(q["id"]):q for q in d["quests"]}
for i in ["4EB334EE113CFA25","7D56A75FDB6E55E2","73BA012FCBD96612","61D5301601C2B83C","23FBDD1091AF6B19"]:
    print(i, "deps", [scan.norm_id(x) for x in qs[i].get("dependencies",[]) or []])
