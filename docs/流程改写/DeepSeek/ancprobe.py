import sys
from pathlib import Path
sys.path.insert(0, str(Path(__file__).resolve().parent))
import scan
qdir = Path(r"E:/programs/PCL2/.minecraft/versions/【摄影奇境】Photo Wanderer/config/ftbquests/quests")
lang = scan.load_lang(qdir/"lang/zh_cn.snbt")
ch = scan.parse_snbt((qdir/"chapters/39a3ef1816dd2d63.snbt").read_text(encoding="utf-8-sig"))
qs = {scan.norm_id(q["id"]): q for q in ch["quests"]}
def title(qid): return lang.get("quest.%s.title"%qid,"")
term="2471A7D495B2053A"
# BFS depth from terminal upward
from collections import deque
depth={term:0}; dq=deque([term])
while dq:
    x=dq.popleft(); q=qs[x]
    for d in q.get("dependencies",[]) or []:
        d=scan.norm_id(d)
        if d not in depth:
            depth[d]=depth[x]+1; dq.append(d)
print("ancestors incl terminal", len(depth))
print("=== ancestors sorted by depth ===")
for qid,d in sorted(depth.items(), key=lambda kv:(kv[1],kv[0])):
    print(d, qid, title(qid))
print("=== mainline non-ancestors ===")
for qid in qs:
    if qid not in depth:
        print(qid, title(qid), "deps", [scan.norm_id(x) for x in qs[qid].get("dependencies",[]) or []])
# cycle detection
color={}
cycles=[]
def dfs(u,stack):
    color[u]=1
    for d in qs.get(u,{}).get("dependencies",[]) or []:
        d=scan.norm_id(d)
        if d not in qs: continue
        if color.get(d)==1:
            cycles.append(stack+[d])
        elif color.get(d,0)==0:
            dfs(d,stack+[d])
    color[u]=2
for qid in qs:
    if color.get(qid,0)==0: dfs(qid,[])
print("cycles", len(cycles), cycles[:5])
