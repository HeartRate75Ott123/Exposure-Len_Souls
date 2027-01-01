import csv, re, itertools
from pathlib import Path
rows=list(csv.DictReader(Path(r"docs/流程改写/GPT/nodes.csv").open(encoding="utf-8")))
nodes={r["node_id"]:r for r in rows}
def ev(expr, reach):
    expr=expr.strip()
    if expr=="ROOT": return True
    m=re.fullmatch(r"(ALL|ANY)\((.*)\)", expr)
    if m:
        parts=[p.strip() for p in m.group(2).split(",")]
        vals=[ev(p,reach) for p in parts]
        return all(vals) if m.group(1)=="ALL" else any(vals)
    return expr in reach
def closure(active):
    reach=set(); changed=True
    while changed:
        changed=False
        for nid in active:
            if nid in reach: continue
            if ev(nodes[nid]["requires"], reach):
                reach.add(nid); changed=True
    return reach
base={n for n,r in nodes.items() if r["kind"] in {"主线","战内","任选"}}
groups=[("terra.worm","terra.brain"),("terra.wall","terra.mountain"),("decay.sylvaneth","decay.mirror")]
total=0; fails=0; combos=0
for picks in itertools.product(*groups):
    active=set(base)
    for g in groups:
        for x in g:
            if x not in picks: active.discard(x)
    reach=closure(active)
    combos+=1
    if "final.end" not in reach: print("NOT REACHED", picks)
    for nid in sorted(reach):
        a=set(active); a.discard(nid)
        total+=1
        if "final.end" in closure(a): fails+=1; print("still", picks, nid)
print("combos",combos,"active",len(active),"checks",total,"fails",fails,"order-labelled",combos*2)
