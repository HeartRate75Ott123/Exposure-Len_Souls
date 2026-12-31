# DS-1 武器数据库 审计留痕

> scan.py v2.0.0 只读扫描生成；未修改实例、未改镜魂代码、未读 memory.db。

## 1. 重跑命令与预期退出码

~~~powershell
python "E:\volans\Documents\GitHub\lensouls\lensouls-template-1.21.1\docs\审计留痕\DS-1-武器数据库\scan.py"
echo $LASTEXITCODE
~~~

预期退出码 0；可选参数 --instance <实例根> --repo <仓库根> --out <输出目录>。

## 2. 总数守恒核对

- 武器行数: 695；唯一 actual_weapon_id: 695
- 按来源系统: confluence=184, irons_artifice=7, l2archery=19, lrtactical=3, minecraft=16, mod=200, tacz=266
- 按系别: 待核=10, 机兵=269, 浪人=416
- 按玩法类型: 多形态=2, 弓箭=84, 待核=10, 枪械=256, 近战=343
- 按发布状态: 源包存在=645, 计划保留(EA16)=16, 计划排除(EA16)=34
- 禁用/隐藏: 否=638, 配方已移除(汇流精简); JEI隐藏(汇流精简)=57
- 冲突: embedded_default_vs_dir=1, identical_mirror=5, report_not_counted=14
- 输入文件: 1695（mods/*.jar=238 全部列入 inputs.json）
- 守恒: 武器行 695 = 机兵 269 + 浪人 416 + 待核 10；唯一 ID 695 = 行数 695 - 跨来源重复 0
- TaCZ 各包（枪械索引/兼容层/近战索引/缺 data）: Cyber Armorer-1.1.5_for114-universal.zip={'guns': 35, 'overlay_guns': 0, 'melee': 0, 'missing_data': 0}; T.R.O.L-The Roar Of Loong V4-universal.zip={'guns': 61, 'overlay_guns': 0, 'melee': 5, 'missing_data': 0}; Tacz1.2.0-EMXRE-Refactor-Gunspack-v1.0.0-universal.zip={'guns': 19, 'overlay_guns': 0, 'melee': 0, 'missing_data': 0}; [NPGP3.2]Release-universal.zip={'guns': 18, 'overlay_guns': 0, 'melee': 0, 'missing_data': 0}; [独特武装]Exception Armorer_v1.0.23-hotfix_for_tacz1.2.0-neoforge.zip={'guns': 50, 'overlay_guns': 0, 'melee': 0, 'missing_data': 0}; cataclysm_guns_1.0-universal.zip={'guns': 8, 'overlay_guns': 0, 'melee': 0, 'missing_data': 0}; tacz_default_gun={'guns': 70, 'overlay_guns': 0, 'melee': 0, 'missing_data': 0}
- 模组统计: jars=238 weapon_attributes=141 通用武器=200 Iron火器=7 莱特兰弓=19 lrt近战=3 汇流=184
- overrides.csv 存在: 否（存在时脚本只读取、不覆盖）

## 3. 人工抽检锚点（10 条）

| # | actual_weapon_id | 目标字段 | 值 | 原文件精确位置 |
|---|---|---|---|---|
| 1 | trol:compound_bow | faction_class/weapon_type | 机兵/弓箭 | tacz/T.R.O.L-The Roar Of Loong V4-universal.zip!data/trol/index/guns/compound_bow.json::type; tacz/T.R.O.L-The Roar Of Loong V4-universal.zip!data/trol/data/guns/compound_bow_data.json::ammo,fire_mode; ammo_id=trol:dcs; lang#trol.gun.compound_bow.name |
| 2 | trol:compound_bow_lv1 | faction_class/weapon_type | 机兵/弓箭 | tacz/T.R.O.L-The Roar Of Loong V4-universal.zip!data/trol/index/guns/compound_bow_lv1.json::type; tacz/T.R.O.L-The Roar Of Loong V4-universal.zip!data/trol/data/guns/compound_bow_lv1_data.json::ammo,fire_mode; ammo_id=trol:dcs; lang#trol.gun.compound_bow_lv1.name |
| 3 | trol:compound_bow_lv2 | faction_class/weapon_type | 机兵/弓箭 | tacz/T.R.O.L-The Roar Of Loong V4-universal.zip!data/trol/index/guns/compound_bow_lv2.json::type; tacz/T.R.O.L-The Roar Of Loong V4-universal.zip!data/trol/data/guns/compound_bow_lv2_data.json::ammo,fire_mode; ammo_id=trol:dcs; lang#trol.gun.compound_bow_lv2.name |
| 4 | exception_armorer:tactical_bow | faction_class/weapon_type | 机兵/弓箭 | tacz/[独特武装]Exception Armorer_v1.0.23-hotfix_for_tacz1.2.0-neoforge.zip!data/exception_armorer/index/guns/tactical_bow.json::type; tacz/[独特武装]Exception Armorer_v1.0.23-hotfix_for_tacz1.2.0-neoforge.zip!data/exception_armorer/data/guns/tactical_bow_data.json::ammo,fire_mode; tacz/[独特武装]Exception Armorer_v1.0.23-hotfix_for_tacz1.2.0-neoforge.zip!data/exception_armorer/scripts/tactical_bow_logic.lua::script; ammo_id=exception_armorer:arrow; lang#exception_armorer.gun.tactical_bow.name |
| 5 | exception_armorer:centumbrella_mk1 | faction_class/weapon_type | 机兵/多形态 | tacz/[独特武装]Exception Armorer_v1.0.23-hotfix_for_tacz1.2.0-neoforge.zip!data/exception_armorer/index/guns/centumbrella_mk1.json::type; tacz/[独特武装]Exception Armorer_v1.0.23-hotfix_for_tacz1.2.0-neoforge.zip!data/exception_armorer/data/guns/centumbrella_mk1_data.json::ammo,fire_mode; tacz/[独特武装]Exception Armorer_v1.0.23-hotfix_for_tacz1.2.0-neoforge.zip!data/exception_armorer/scripts/centumbrella_mk1_logic.lua::script; ammo_id=exception_armorer:core_centumbrella; lang#exception_armorer.gun.centumbrella_mk1.name |
| 6 | exception_armorer:crescent_rose | faction_class/weapon_type | 机兵/多形态 | tacz/[独特武装]Exception Armorer_v1.0.23-hotfix_for_tacz1.2.0-neoforge.zip!data/exception_armorer/index/guns/crescent_rose.json::type; tacz/[独特武装]Exception Armorer_v1.0.23-hotfix_for_tacz1.2.0-neoforge.zip!data/exception_armorer/data/guns/crescent_rose_data.json::ammo,fire_mode; tacz/[独特武装]Exception Armorer_v1.0.23-hotfix_for_tacz1.2.0-neoforge.zip!data/exception_armorer/scripts/crescent_rose_logic.lua::script; ammo_id=exception_armorer:core_centumbrella; lang#exception_armorer.gun.crescent_rose.name |
| 7 | exception_armorer:arc_maul | faction_class/weapon_type | 机兵/近战 | tacz/[独特武装]Exception Armorer_v1.0.23-hotfix_for_tacz1.2.0-neoforge.zip!data/exception_armorer/index/guns/arc_maul.json::type; tacz/[独特武装]Exception Armorer_v1.0.23-hotfix_for_tacz1.2.0-neoforge.zip!data/exception_armorer/data/guns/arc_maul_data.json::ammo,fire_mode; tacz/[独特武装]Exception Armorer_v1.0.23-hotfix_for_tacz1.2.0-neoforge.zip!data/exception_armorer/scripts/arc_maul_logic.lua::script; ammo_id=exception_armorer:core_centumbrella; lang#exception_armorer.gun.arc_maul.name |
| 8 | irons_artifice:flintlock | faction_class/weapon_type | 浪人/枪械 | mods/irons_artifice-1.21.1-1.2.0.jar!assets/irons_artifice/lang/zh_cn.json#item.irons_artifice.flintlock; mods/irons_artifice-1.21.1-1.2.0.jar!data/irons_artifice/recipe/flintlock.json |
| 9 | confluence:space_gun | faction_class/weapon_type/disabled_or_hidden | 浪人/枪械/配方已移除(汇流精简); JEI隐藏(汇流精简) | [汇流来世] ConfluenceOtherworld-1.2.15-1.21.1-NeoForge.jar!assets/confluence/lang/zh_cn.json#item.confluence.space_gun; [汇流来世] ConfluenceOtherworld-1.2.15-1.21.1-NeoForge.jar!data/confluence/tags/item/automatic_gun.json; [汇流来世] ConfluenceOtherworld-1.2.15-1.21.1-NeoForge.jar!data/confluence/tags/item/mana_weapon.json; kubejs |
| 10 | l2archery:starter_bow | faction_class/weapon_type | 浪人/弓箭 | mods/[莱特兰-弓艺] l2archery-3.0.4.jar!data/l2archery/tags/item/bows.json; data/l2archery/tags/item/arrows.json |

## 4. 已知静态局限

- 纯 Java 注册且无 Better Combat 属性/武器标签的物品不在表内。
- 运行时加载顺序、生存可获得性、Lua 动态拼接、条件注册无法静态确认，相关字段为「待核」。
- 模组武器类型依据标签文件名/物品后缀判定，法杖/魔杖类为待核。
- 汇流处于实机验收中，全部标「候选(汇流)」。

## 5. 已做 / 未做

- 已做: 只读扫描 tacz、tacz-converted、全部 mods/*.jar、kubejs、config、global_packs；输出 3 张 CSV、inputs.json、unresolved.md、AUDIT.md。
- 已做: 元素等级/阶段列留空；静态查不到的字段填「待核」；付费包只记录 ID/路径/计数，不导出正文。
- 未做: 未启动游戏、未读运行时日志、未验证加载顺序与生存可获得性；未修改实例/镜魂代码；未 commit/push。

