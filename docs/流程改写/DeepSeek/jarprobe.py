import zipfile, re
p = r"E:/programs/PCL2/.minecraft/versions/【摄影奇境】Photo Wanderer/mods/DwarfsTyranny-1.0.9-1.21.1-NeoForge.jar"
z = zipfile.ZipFile(p)
t = z.read("assets/dwarfs_tyranny/lang/en_us.json").decode("utf-8","ignore")
for line in t.splitlines():
    if "heart_of_the_stone" in line or "heart_of_stone" in line:
        print(line.strip())
