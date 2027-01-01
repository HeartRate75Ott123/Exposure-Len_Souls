import zipfile, json, re, sys, io
from pathlib import Path
mods = Path(r"E:/programs/PCL2/.minecraft/versions/【摄影奇境】Photo Wanderer/mods")
targets = ["hooked:ender_hook","exposure:camera","exposure_polaroid:instant_camera","lensouls:heart_of_stone","lensouls:dimensional_hammer","lensouls:copy_soul","lensouls:lens_tier_1","lensouls:lens_tier_2","lensouls:lens_tier_3","lensouls:lens_tier_4","lensouls:ability_steal_ball","lensouls:soul_sever_ball","lensouls:wild_glimpse_ball","lensouls:photo_album","lensouls:converter","minecraft:diamond"]
def walk_jar(z, prefix, depth=0):
    for n in z.namelist():
        if n.endswith('.jar') and depth < 3:
            try:
                data = z.read(n)
                with zipfile.ZipFile(io.BytesIO(data)) as nz:
                    yield from walk_jar(nz, prefix + n + "!", depth+1)
            except Exception:
                pass
        elif n.endswith('.json') and ('/recipe' in n or '/loot' in n or '/loot_table' in n or '/advancement' in n):
            yield prefix + n, z
hits = {}
for p in sorted(mods.glob('*.jar')):
    try:
        z = zipfile.ZipFile(p)
    except Exception as e:
        continue
    for name, zz in walk_jar(z, p.name + "!"):
        if not ('/recipe' in name or '/loot' in name or '/loot_table' in name):
            continue
        try:
            raw = zz.read(name.split('!')[-1] if '!' not in name else name.split('!')[-1])
            txt = raw.decode('utf-8', 'ignore')
        except Exception:
            continue
        for t in targets:
            if t in txt:
                hits.setdefault(t, []).append((name, txt[:600]))
for t in targets:
    print("=====", t, len(hits.get(t, [])))
    for name, txt in hits.get(t, [])[:12]:
        print("  ", name)
        print("     ", re.sub(r'\s+', ' ', txt)[:300])
