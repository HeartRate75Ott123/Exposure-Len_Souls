import sys, json
from pathlib import Path
sys.path.insert(0, str(Path(__file__).resolve().parent))
import scan
qdir = Path(r"E:/programs/PCL2/.minecraft/versions/【摄影奇境】Photo Wanderer/config/ftbquests/quests")
lang = scan.load_lang(qdir/"lang/zh_cn.snbt")
ch = scan.parse_snbt((qdir/"chapters/39a3ef1816dd2d63.snbt").read_text(encoding="utf-8-sig"))
qs = {scan.norm_id(q["id"]): q for q in ch["quests"]}
def title(qid):
    return lang.get("quest.%s.title" % qid, "")
# terminal
term = "2471A7D495B2053A"
seen=set(); dq=[term]
while dq:
    x=dq.pop()
    q=qs.get(x)
    if not q: continue
    for d in q.get("dependencies",[]) or []:
        d=scan.norm_id(d)
        if d not in seen:
            seen.add(d); dq.append(d)
print("terminal", term, title(term), "deps", qs[term].get("dependencies"))
print("ancestors", len(seen))
# print quests with index sorted by y,x
for qid,q in qs.items():
    t = title(qid)
    deps = [scan.norm_id(d) for d in q.get("dependencies",[]) or []]
    tasks = []
    for tk in q.get("tasks",[]) or []:
        for ot, oid, qty in scan.task_objects(tk):
            tasks.append(f"{tk.get('type')}:{oid}x{qty}")
    rws = []
    for rw in q.get("rewards",[]) or []:
        for ot, oid, qty, extra in scan.reward_objects(rw):
            rws.append(f"{rw.get('type')}:{oid}x{qty}")
    mark = "*" if qid in seen else " "
    print(f"{mark} {qid} x={q.get('x')} y={q.get('y')} | {t} | deps={','.join(deps)} | tasks={' ; '.join(tasks)} | rewards={' ; '.join(rws)}")
