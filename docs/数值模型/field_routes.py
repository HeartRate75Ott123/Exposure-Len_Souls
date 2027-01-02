"""Generate field sets, advancement tasks and FTB chapter from one route list.
Run from repo root. The FTB fragment goes to build/field for review before merging.
"""
import json
from pathlib import Path

DATA = Path("src/main/resources/data/lensouls")
OUT = Path("build/field")
OUT.mkdir(parents=True, exist_ok=True)
# Stable row numbers are save IDs. Append new routes instead of reordering.
routes = [
 ("ronin","浪人","林间试刀","iron_sword","zombie spider wolf","僵尸 蜘蛛 狼",
  "夜里找僵尸和蜘蛛，白天去针叶林找野狼。","浪人切到力击，看到完美窗口再出刀。频繁换位时改用迅击。","锻铁试剑",
  "ronin_stance_cost:-0.10","ronin_charge_speed:0.12 ronin_perfect_mult:0.08","架势消耗 -10%","蓄力速率 +12%，完美倍率 +8%"),
 ("mirror","虚与实","岸边双影","lensouls:xu_yu_shi","drowned squid enderman","溺尸 鱿鱼 末影人",
  "先沿河岸拍前两张。夜里找末影人，别盯着眼睛。","拿到虚与实后，留蓝槽接招，等敌人收手再切红槽反击。","虚实初映",
  "switch_cooldown:-0.08","switch_parry_bonus:0.14 switch_skill_damage:0.08","切换冷却 -8%","弹反增幅 +14%，技能伤害 +8%"),
 ("powder","火器","短管快装","gunpowder","creeper rabbit pillager","苦力怕 兔子 掠夺者",
  "隔着围栏拍苦力怕，沙漠找兔子。掠夺者常在前哨站附近。","用 Iron’s Artifice 火器，退到掩体后换弹。TaCZ 枪械走「掩体射击」。","黑火药整备",
  "irons_artifice:reload_speed_multiplier:0.12","irons_artifice:spread:-0.12 irons_artifice:damage:0.08","装填速度 +12%","散布 -12%，火器伤害 +8%"),
 ("phase","次元枪","深水回充","lensouls:dimensional_gun","glow_squid salmon goat","发光鱿鱼 鲑鱼 山羊",
  "河里拍鲑鱼，地下暗水池找发光鱿鱼，雪山找山羊。","次元枪留一发应急，换位时回弹。连射和蓄力都能缩短等待。","次元充能匣",
  "dg_ammo_regen:0.15","dg_fire_rate:-0.10 dg_damage:0.08","回弹速度 +15%","射击与蓄力耗时 -10%，伤害 +8%"),
 ("guard","光点","甲壳防线","shield","armadillo turtle iron_golem","犰狳 海龟 铁傀儡",
  "热带草原找犰狳，沙滩找海龟，村庄找铁傀儡。","先在「光点：护盾」里取得护盾。破盾后换位，等护盾恢复再近身。","回响僚机",
  "gy_shield_capacity:0.12","gy_shield_cooldown:-0.12 gy_construct_damage:0.10","护盾上限 +12%","护盾冷却 -12%，构造体伤害 +10%"),
 ("ember","持续伤害","余毒未散","lensouls:fire_soul","bee pufferfish cave_spider","蜜蜂 河豚 洞穴蜘蛛",
  "花丛旁等蜜蜂，暖海里找河豚，废弃矿井蛛网旁找洞穴蜘蛛。","右键使用普通元素镜魂，再命中敌人挂上持续伤害。趁伤害跳动时拉开距离。","蚀骨余烬",
  "dot_damage:0.12","dot_tick_rate:0.12 dot_damage:0.06","持续伤害 +12%","跳伤速率 +12%，持续伤害合计 +18%"),
 ("barrage","弹幕","冰火交织","snowball","snow_golem witch blaze","雪傀儡 女巫 烈焰人",
  "用两块雪和雕刻南瓜造雪傀儡。沼泽小屋找女巫，下界要塞找烈焰人。","装备带弹幕的照片，命中时有概率触发。先留够一轮精力，别把精力全用在跑动上。","轻影散射",
  "barrage_stamina_cost:-0.12","barrage_damage:0.15 stamina_regen_bonus:6","弹幕精力消耗 -12%","弹幕伤害 +15%，每秒精力回复 +6"),
 ("phantom","幻灵","守夜同伴","soul_lantern","cat zombie_villager fox","猫 僵尸村民 狐狸",
  "村里找流浪猫，夜里辨认长鼻子的僵尸村民，针叶林找狐狸。","先靠精力回复和普通武器打。取得首领镜魂后右键召唤幻灵，和它一起集火。","镜魂初唤",
  "stamina_regen_bonus:8 phantom_duration:0.12","phantom_damage:0.14 phantom_cooldown:-0.08","每秒精力回复 +8，幻灵持续时间 +12%","幻灵伤害 +14%，冷却 -8%"),
 ("marksman","弓与枪","掩体射击","bow","skeleton chicken stray","骷髅 鸡 流浪者",
  "草地拍鸡，夜里拍骷髅。雪原夜里找穿破衣服的流浪者。","用弓、弩或 TaCZ 枪械。挑有甲目标试穿透，射击后横移回掩体。穿透也能用于近战。","穿甲神射",
  "armor_pen:0.06","armor_pen:0.04 stamina_regen_bonus:6","物理护甲穿透 +6%","物理护甲穿透合计 +10%，每秒精力回复 +6"),
]

def write(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, ensure_ascii=False, indent=2)+"\n",encoding="utf8")

chapter = "6F41400000000001"
lang = {f"chapter.{chapter}.title":"&2流派实战"}
quests = []
def quest(index, x, y, title, icon, subtitle, lines, dep, adv, reward, count):
    def uid(kind):
        return f"6F414{kind}{index:010X}"
    q = uid(1)
    lang[f"quest.{q}.title"] = title
    lang[f"quest.{q}.quest_subtitle"] = subtitle
    lang[f"quest.{q}.quest_desc"] = lines
    if ":" not in icon:
        icon = "minecraft:"+icon
    task = dict(id=uid(2),type="advancement",advancement="lensouls:field/"+adv,criterion="") if adv else dict(id=uid(2),type="checkmark")
    if adv:
        lang[f"task.{uid(2)}.title"] = lines[0] if adv.endswith(("_pair","_full")) else subtitle
    quests.append(dict(id=q,icon=dict(id=icon),dependencies=[dep],tasks=[task],
                       rewards=[dict(id=uid(3),type="item",item=dict(id=reward,count=count))], x=float(x),y=float(y)))
    return q

paper = "exposure_polaroid:instant_black_and_white_slide"
root = quest(0,-4,0,"&6先装好拍立得","exposure_polaroid:instant_camera","从主线「相机相关」领取器材",
    ["右键使用能力窃取球。拿起拍立得，左键选「能力窃取」，在背包用相纸右键相机装填。",
     "右键取景，再右键拍摄。让目标单独入镜，宠物尽量在驯服前拍。",
     "左边四项练元素配装。右边九行选一行，任意两种就能开打，第三张以后再补。不同路线可以同时做。",
     "普通敌人用顺手的武器也能打。石剑带土，适合打僵尸。弩带火，适合打骷髅。铁甲挡土，金甲挡火。护甲元素防护只减对应追伤。",
     "勾选领取备用相纸。"],"29D294EAA7C52F3B",None,paper,1)
defs, members = {}, {}
for row,(key,style,name,icon,mobs,names,hunt,play,follow,first,last,a,b) in enumerate(routes,1):
    sid = "field_"+key
    targets = ["minecraft:"+m for m in mobs.split()]
    for mob in targets:
        members.setdefault(mob,[]).append(sid)
    effects = first.split()
    full = effects + last.split()
    # Merge repeated additive effects so tooltips show the total.
    if key in ("ember","marksman"):
        full = ["dot_damage:0.18","dot_tick_rate:0.12"] if key=="ember" else ["armor_pen:0.10","stamina_regen_bonus:6"]
    defs[sid] = dict(name=name,desc=play,tiers=[dict(count=2,effects=effects),dict(count=3,effects=full)])
    criteria = {m:dict(trigger="lensouls:photo_capture",conditions=dict(ability="ability_steal",target_type="entity",match=t)) for m,t in zip(mobs.split(),targets)}
    u,v,w = criteria
    folder = DATA/"advancement/field"
    write(folder/(sid+"_pair.json"),dict(criteria=criteria,requirements=[[u,v],[u,w],[v,w]]))
    write(folder/(sid+"_full.json"),dict(criteria=criteria))
    write(folder/(sid+"_trial.json"),dict(criteria=dict(trial=dict(trigger="minecraft:impossible"))))
    y = (row-5)*1.75
    listing = "、".join(names.split())
    pair = quest(row*10,0,y,style+" · "+name,icon,"能力窃取 · 三选二",
        [listing,hunt,"&a两张&r　"+a,play],root,sid+"_pair",paper,1)
    trial = quest(row*10+1,3,y,name+" · 试手","iron_sword","穿戴两张或三张，亲手击杀普通敌怪",
        ["把不同主体的照片装入照片饰品栏或已装备的相册，在照片效果面板确认「"+name+"」已生效。",
         play,"找一只僵尸或骷髅，自己打出最后一击。无需特定武器。"],pair,sid+"_trial","minecraft:golden_carrot",3)
    quest(row*10+2,6,y,name+" · 齐套","lensouls:gacha_ticket","能力窃取 · 拍齐三种",
        [listing,hunt,"&a两张&r　"+a,"&b第三张额外获得&r　"+b,"收齐后可试试「"+follow+"」，在照片说明中核对成员。"],trial,sid+"_full","lensouls:gacha_ticket",1)

write(DATA/"photo_set/field.json",members)
write(DATA/"photo_set_defs/field.json",defs)
# Parallel left branch. The server checks actual weapon and armor values on the killing blow.
for n,(elem,title,icon,hint,reward,count) in enumerate([
    ("earth","土 · 夜巡","stone_sword","石剑打僵尸，穿一件金胸甲防火。也可拿铁斧打溺尸，用铁护腿挡水。","minecraft:iron_ingot",3),
    ("fire","火 · 迎箭","crossbow","用金剑或弩打骷髅，穿铁胸甲防土。发射后保留弩在主手。","minecraft:arrow",24),
    ("water","水 · 降温","diamond_sword","钻石剑打烈焰人，穿金甲防火。它的火活性为 3，三件金甲可以挡住大部分火元素追伤，仍要小心点燃。","minecraft:golden_apple",1),
    ("ender","末影 · 近身","iron_sword","用铁剑打末影人，戴钻石头盔提供末影防护。找两格高的屋檐躲避反击。","minecraft:ender_pearl",2),
],1):
    key = "match_"+elem
    write(folder/(key+".json"),dict(criteria=dict(trial=dict(trigger="minecraft:impossible"))))
    quest(100+n,-7,(n-2.5)*2,title,icon,"主手命中弱点，同时穿戴对应防具",
          [hint,"亲手击杀普通敌怪时，主手带有标题所示活性，敌人弱该元素，身上至少有 1 级防护对应它的攻击元素。",
           "在 Jade 看目标，弱点决定拿什么打，活性决定穿什么防。照片也会增加自身弱点，混搭前先看面板。"],
          root,key,reward,count)

def snbt(v, indent=0):
    pad = "\n"+"\t"*indent
    if isinstance(v,dict):
        return "{"+ "".join(pad+"\t"+k+": "+snbt(val,indent+1) for k,val in v.items())+pad+"}"
    if isinstance(v,list):
        return "["+"".join(pad+"\t"+snbt(val,indent+1) for val in v)+pad+"]"
    if isinstance(v,float):
        return str(v)+"d"
    return json.dumps(v,ensure_ascii=False)

(OUT/(chapter.lower()+".snbt")).write_text(snbt(dict(filename=chapter.lower(),group="",id=chapter,
    icon=dict(id="exposure_polaroid:instant_camera"),order_index=2,quest_links=[],quests=quests))+"\n",encoding="utf8")
(OUT/"lang.txt").write_text(snbt(lang)[2:-1],encoding="utf8")

