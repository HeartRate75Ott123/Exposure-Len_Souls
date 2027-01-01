import sys, json
from pathlib import Path
sys.path.insert(0, str(Path(__file__).resolve().parent))
import scan
qdir = Path(r"E:/programs/PCL2/.minecraft/versions/【摄影奇境】Photo Wanderer/config/ftbquests/quests")
lang = scan.load_lang(qdir/"lang/zh_cn.snbt")
ids = ["195E771E22A15A12","287DBE9558648D8F","379A97767D1BC297","2B9E0E7A0FC9E998","0D32AF6E70249005","4BD631CE25F9070E","29D294EAA7C52F3B","4BE86C2A95BFCB10","62A638DEFBA0A1D4","4447FC31E7927AB9","7692F14552281D4F","02E0979C9B6A9B07","34D6E99F8FB360FA","5EB314BE7B53E192","2471A7D495B2053A","071CA657F08ED71D","37E0EF9549A8D764","3CAC721BFF4F5038","074FF7740867410A","6947E197C2C9C730","007F94E2AD7D771E"]
for qid in ids:
    print("=====", qid)
    for suffix in ("title","quest_subtitle","quest_desc"):
        v = lang.get("quest.%s.%s" % (qid, suffix))
        if v:
            if isinstance(v, list):
                print(suffix+":", " || ".join(str(x) for x in v))
            else:
                print(suffix+":", v)
