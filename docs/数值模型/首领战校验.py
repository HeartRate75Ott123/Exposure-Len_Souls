# -*- coding: utf-8 -*-
"""
首领战静态数值与一致性校验脚本（1.8.415）
校验内容：
1. combat_tiers 多文件零冲突（特别是 fdbosses）
2. boss_toughness/all_bosses.json 条目数与镜头阶位可达性（季沧癸/前期三战=1，Black=3）
3. 4 组伤害对比（对元素破韧 / 对元素满韧 / 错元素破韧 / 错元素满韧）
4. 2 组承伤对比（匹配护甲元素防护 vs 裸防）
5. FTB 主线章节与新建 advancement 文件引用完整性
"""
import json
import os
import re

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
DATA = os.path.join(ROOT, "src", "main", "resources", "data", "lensouls")
INST = r"E:\programs\PCL2\.minecraft\versions\【摄影奇境】Photo Wanderer"

def load_json(path):
    with open(path, "r", encoding="utf-8") as f:
        return json.load(f)

errors = []

# 1. combat_tiers 冲突检查
tier_dir = os.path.join(DATA, "combat_tiers")
seen_entities = {}
baselines = {}
for fn in sorted(os.listdir(tier_dir)):
    if not fn.endswith(".json"):
        continue
    doc = load_json(os.path.join(tier_dir, fn))
    if "stage_baselines" in doc:
        baselines.update(doc["stage_baselines"])
    for eid, cfg in doc.get("entities", {}).items():
        if eid in seen_entities:
            errors.append(f"combat_tiers duplicate entity: {eid} in {seen_entities[eid]} and {fn}")
        seen_entities[eid] = fn

print(f"[1] combat_tiers loaded: {len(baselines)} stages, {len(seen_entities)} entity overrides, conflicts={sum('duplicate' in e for e in errors)}")

# 2. boss_toughness 校验
bt = load_json(os.path.join(DATA, "boss_toughness", "all_bosses.json"))
print(f"[2] boss_toughness entries: {len(bt)}")
must_tiers = {
    "block_factorys_bosses:sandworm": 1,
    "block_factorys_bosses:kraken": 1,
    "block_factorys_bosses:infernal_dragon": 1,
    "lensouls:twilight_twisted_jicanggui": 1,
    "thedecay:black": 3,
}
for k, expect_t in must_tiers.items():
    actual = bt.get(k)
    if not actual or actual.get("tier") != expect_t:
        errors.append(f"boss_toughness tier mismatch for {k}: expected {expect_t}, got {actual}")

# 3. 静态 4 组伤害与 2 组承伤对比表（近似模型：不含走位、招式无敌帧、药水、照片词条）
formulas = load_json(os.path.join(DATA, "combat_formulas", "combat_formulas.json"))
act_curve = formulas["element_activity_curve"]
mismatch_mult = formulas["weakness_mismatch_cap"]
match_def_mult = formulas["armor_elem_defense"]["match_mult"]

# 各阶代表性武器基础面板/活性等级与敌方弱点倍率（静态估算）
profiles = [
    ("S0 基准", 380, 10, 0.0, 1, 0.45, 4, 2.0),
    ("前期-沙虫", 360, 18, 10.0, 1, 0.45, 4, 1.75),
    ("前期-克拉肯", 420, 18, 10.0, 1, 0.45, 5, 1.75),
    ("前期-飞龙", 600, 18, 10.0, 1, 0.50, 6, 2.0),
    ("S1 季沧癸/基准", 950, 18, 16.0, 2, 0.45, 8, 2.25),
    ("S2 基准", 2400, 30, 28.0, 2, 0.45, 9, 2.5),
    ("S3 基准/Black", 5500, 46, 42.0, 3, 0.45, 12, 2.75),
    ("S4 基准", 9500, 64, 56.0, 4, 0.45, 15, 3.25),
    ("S5 基准", 21000, 85, 70.0, 5, 0.45, 18, 3.25),
]
base_hit_by_stage = [10, 16, 16, 16, 24, 42, 75, 115, 180]
print("\n[3] 静态 4 组单次伤害对比（对元素破韧 / 对元素满韧 / 错元素破韧 / 错元素满韧）与理论破韧时间")
print(f"{'阶位':<14} {'HP':>6} {'弱点':>4} {'削韧':>4} {'拍完秒':>6} | {'对/破':>7} {'对/满':>7} {'错/破':>7} {'错/满':>7} | {'破满比':>5} {'对错比':>5}")
for (name, hp, atk, armor, elem_lvl, weak, hits, inv_s), raw_hit in zip(profiles, base_hit_by_stage):
    act = act_curve[min(elem_lvl, len(act_curve) - 1)]
    elem_bonus = 1.0 + act * weak
    ok_broken = raw_hit * elem_bonus
    ok_full = ok_broken * 0.10
    bad_broken = raw_hit * mismatch_mult
    bad_full = raw_hit * 0.10 * mismatch_mult
    break_sec = hits * inv_s
    print(f"{name:<14} {hp:>6} {weak:>4.2f} {hits:>4} {break_sec:>6.1f} | {ok_broken:>7.1f} {ok_full:>7.1f} {bad_broken:>7.1f} {bad_full:>7.1f} | {ok_broken/ok_full:>5.1f}x {ok_broken/bad_broken:>5.1f}x")

print("\n[4] 静态 2 组元素追伤承伤对比（匹配护甲防护 vs 裸防，假设敌方活性 lvl=2, 玩家弱点=0.50）")
enemy_act = act_curve[2]
raw_elem_extra = enemy_act * 0.50
for label, atk in [("S1 前期三战", 18), ("S2", 30), ("S3", 46), ("S5", 85)]:
    naked = atk * (1.0 + raw_elem_extra)
    matched = atk * (1.0 + raw_elem_extra * match_def_mult)
    print(f"  {label:<12}: 裸防元素承伤={naked:>6.1f} | 匹配护甲元素承伤={matched:>6.1f} (减免 {(1-matched/naked)*100:.1f}%)")

print("\n  注：上述为静态近似模型；实机还受物理护甲、双抗曲线 K_T、招式无敌帧、浓雾治愈、船炮豁免、强化与照片词条影响。")

# 5. 检查新建 advancement 与 FTB 引用
adv_dir = os.path.join(DATA, "advancement", "flow")
for a in ["tw_jicanggui.json", "early_drake.json", "early_worm.json", "early_kraken.json"]:
    p = os.path.join(adv_dir, a)
    if not os.path.exists(p):
        errors.append(f"Missing advancement file: {p}")

ch_path = os.path.join(INST, "config", "ftbquests", "quests", "chapters", "39a3ef1816dd2d63.snbt")
if os.path.exists(ch_path):
    with open(ch_path, "r", encoding="utf-8") as f:
        ch = f.read()
    for adv_ref in ["lensouls:flow/tw_jicanggui", "lensouls:flow/early_drake", "lensouls:flow/early_worm", "lensouls:flow/early_kraken"]:
        if adv_ref not in ch:
            errors.append(f"Missing FTB reference: {adv_ref}")
    if "violet_force_field" in ch:
        errors.append("Stale violet_force_field reference still present in main chapter!")
    print("[5] FTB main chapter reference check done.")

if errors:
    print("\nERRORS FOUND:")
    for e in errors:
        print(" -", e)
    raise SystemExit(1)
print("\nALL CHECKS PASSED.")
