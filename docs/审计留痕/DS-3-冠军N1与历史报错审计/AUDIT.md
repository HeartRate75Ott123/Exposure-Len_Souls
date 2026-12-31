# DS-3 · Champions N1 与历史报错只读审计报告

生成时间：2026-12-31T22:32:56+08:00；实例：E:\programs\PCL2\.minecraft\versions\【摄影奇境】Photo Wanderer；脚本：scan.py v1.1.0。

## 1. 重跑命令与预期退出码

```powershell
Set-Location 'E:/volans/Documents/GitHub/lensouls/lensouls-template-1.21.1/docs/审计留痕/DS-3-冠军N1与历史报错审计'
python .\scan.py
if ($LASTEXITCODE -ne 0) { exit 1 }
```

预期退出码：0。脚本仅读实例、仅写本目录；可用 --instance / --repo-root / --lib-root / --out 覆盖默认路径。CSV 行按主键确定性排序，连续两次运行除 inputs.json/AUDIT.md/unresolved.md 时间戳外内容一致。

## 2. 总数守恒核对

| 项目 | 对账 |
|---|---|
| 输入文件 | inputs.json files = 687（含 mods jar 238 个、原版 jar 2 个、logs/latest.log、options.txt、champions 四配置、FTB 任务书、kubejs、global_packs 等），逐文件列出 SHA-256 + mtime，无省略 |
| 日志 | latest.log 共 4957 行；原始 ERROR/WARN/FATAL 行 1257（ERROR 505 + WARN 752）+ INFO 级解析失败 29 = 1286 条纳入归档；去重 838 条；occurrence_count 合计 1286 = 已分类 1286 + 未归类 0 + 未决 0 |
| Champions | entities 224 条逐条进 champions_entities_full.csv（224 行）；champions_n1.csv 63 行 = TIER_INVERTED 42 + DUPLICATE_ENTRY 1 + POSSIBLE_MISSING_ENTITY 4 + FTB_OR_SCRIPT_REF 14 + CONFIG_NOTE 2 |
| FTB 任务书 | 扫描 28 个文件，引用 1647 处 = 静态命中 物品=1415, 进度=17, 实体=35, 结构=1 + 失效 179（全部 terra_curio 物品：章 178 + 奖励表 1）+ 未决 0 |
| 按键 | options.txt key_* 共 286 条 = 非 unknown 绑定 160 条 + unknown 126 条；非 unknown 聚合成 97 行（其中重复绑定组 40 组、重点键位单占用 6 条、台账 41 条、无语言键待复验 9 条、日志按键注册冲突 1 条） |

## 3. 按类统计

### 3.1 Champions N1

| 项目 | 数量 |
|---|---|
| entities 总条目 | 224 |
| minTier>maxTier 倒置（TIER_INVERTED） | 42 |
| 重复实体条目（DUPLICATE_ENTRY） | 1 |
| 疑似未注册/静态未命中（POSSIBLE_MISSING_ENTITY） | 4 |
| FTB/脚本引用（FTB_OR_SCRIPT_REF） | 14 |
| 配置概览（CONFIG_NOTE） | 2 |
| 日志 Champions Invalid identifier | 1 条（latest.log:L4044，具体命中项待运行时复验） |

### 3.2 日志报错按 7 大类聚合

| 类别 | 去重条目数 | occurrence_count 合计 |
|---|---|---|
| 明确失效的旧 ID | 1 | 1 |
| 已删除模组残留 | 38 | 38 |
| 配方格式错误 | 181 | 181 |
| 重复配方 | 0 | 0 |
| 无效任务引用 | 0 | 0 |
| 第三方模组自身问题 | 378 | 821 |
| 不影响运行的警告 | 240 | 245 |

合计：838 条去重记录，occurrence_count 合计 1286，与原始命中行 1286 完全对账。

### 3.3 FTB 失效引用 Top 问题章节

| 章节/奖励表 | 失效数 |
|---|---|
| config/ftbquests/quests/chapters/3a8e81bf227893ee.snbt | 178 |
| config/ftbquests/quests/reward_tables/5a0cd255ed42173b.snbt | 1 |

全部为 terra_curio:* 物品（该模组未安装；按 DS-0 第 6 条标注「候选(汇流)」，status=CONFLUENCE_CANDIDATE）。

### 3.4 战斗高优先级键位冲突速览

| 物理键 | 冲突数 | 绑定对象（key_name） | 位置 |
|---|---|---|---|
| R | 4 | jei.showRecipe;irons_artifice.reload;tacz.reload.desc;l2mods.swap | options.txt:179,282,356,444 |
| G | 3 | irons_artifice.open_modifier_menu;tacz.fire_select.desc;lensouls.photo_gui | options.txt:281,358,448 |
| Q | 2 | drop;ftbquests.gui_quest_panel.edit_quest_props | options.txt:104,342 |
| Tab | 2 | ftbquests.gui.next_chapter;lensouls.ability_wheel | options.txt:312,451 |
| H | 2 | tacz.inspect.desc;gytrinket.show_attributes | options.txt:357,429 |
| V | 4 | deeperdarker.transmit;tacz.melee.desc;tacz.zoom.desc;lensouls.converter | options.txt:301,359,360,447 |
| C | 0 | 无重复绑定 |  |
| X | 2 | gunsmithlib.switch_part_or_ammo_type.desc;ezactions.open | options.txt:132,377 |
| Z | 2 | tacz.refit.desc;lensouls.camera_draw | options.txt:362,453 |
| B | 3 | searchonmcmod.search_on_mcmod;sophisticatedbackpacks.open_backpack;deeperdarker.boost | options.txt:152,283,300 |
| K | 2 | keybindbundles.bundle_562603d7-caee-4d42-95c1-69e80585be82;jei.copy.recipe.id | options.txt:94,209 |
| Alt | 4 | constructionwand.wand_option;shouldersurfing.free_look;twilightforest.zoom;l2mods.alt | options.txt:151,228,293,446 |
| 鼠标左键 | 5 | attack;jei.showRecipe2;jei.cheatOneItem;tacz.shoot.desc;lrtactical.normal_attack.desc | options.txt:95,180,193,364,365 |
| 鼠标右键 | 6 | use;jei.showUses2;jei.clearSearchBar;jei.cheatOneItem2;tacz.aim.desc;lrtactical.sp_attack.desc | options.txt:96,182,189,194,354,366 |
| 鼠标中键 | 4 | pickItem;gunsmithlib.ballistic_computer.desc;jei.cheatItemStack2;sophisticatedcore.sort | options.txt:108,131,196,270 |

汇流（confluence）未绑定项当前状态：options.txt 中 confluence.* 且值为 unknown 的条目共 14 项：confluence.shoot、confluence.aim、confluence.inspect、confluence.soulcerer.overview、confluence.soulcerer.skill_switching、confluence.hook、confluence.mount、confluence.mount_descend、confluence.specular_detail、confluence.healing、confluence.quick_buff、confluence.mana、confluence.extra_inventory、confluence.activate_set_bonus。施工书口径「汇流精简已解绑 12 项」与当前 14 项不一致，待核。

### 3.5 历史文件（仅记录，不分析）

- logs/debug-1.log.gz（635663 字节，mtime 2026-12-31T19:53:42+08:00）
- logs/debug-2.log.gz（672825 字节，mtime 2026-12-31T19:40:30+08:00）
- logs/debug-3.log.gz（677792 字节，mtime 2026-12-27T18:49:59+08:00）
- logs/debug-4.log.gz（683070 字节，mtime 2026-12-27T18:42:06+08:00）
- logs/debug-5.log.gz（668963 字节，mtime 2026-12-27T18:32:48+08:00）
- logs/debug.log（9998846 字节，mtime 2026-12-31T20:19:34+08:00）
- crash-reports/crash-2026-08-12_18.53.39-client.txt（90743 字节，mtime 2026-08-12T18:53:40+08:00）
- crash-reports/crash-2026-08-19_10.36.30-client.txt（143661 字节，mtime 2026-08-19T10:36:31+08:00）
- crash-reports/crash-2026-08-20_10.53.55-client.txt（52050 字节，mtime 2026-08-20T10:53:55+08:00）
- crash-reports/crash-2026-08-21_19.30.54-client.txt（190922 字节，mtime 2026-08-21T19:30:55+08:00）
- crash-reports/crash-2026-08-21_19.32.18-client.txt（190898 字节，mtime 2026-08-21T19:32:18+08:00）
- crash-reports/crash-2026-08-21_22.04.42-client.txt（190898 字节，mtime 2026-08-21T22:04:43+08:00）
- crash-reports/crash-2026-08-23_05.54.24-client.txt（70817 字节，mtime 2026-08-23T05:54:25+08:00）
- crash-reports/crash-2026-08-24_15.24.24-fml.txt（3922 字节，mtime 2026-08-24T15:24:24+08:00）
- crash-reports/crash-2026-08-25_04.23.02-server.txt（191741 字节，mtime 2026-08-25T04:23:03+08:00）
- crash-reports/crash-2026-08-25_12.58.12-server.txt（191502 字节，mtime 2026-08-25T12:58:13+08:00）
- crash-reports/crash-2026-09-04_17.12.43-client.txt（187593 字节，mtime 2026-09-04T17:12:44+08:00）
- crash-reports/crash-2026-09-04_17.14.21-server.txt（125652 字节，mtime 2026-09-04T17:14:22+08:00）
- crash-reports/crash-2026-09-12_16.52.14-fml.txt（4001 字节，mtime 2026-09-12T16:52:14+08:00）
- crash-reports/crash-2026-09-12_16.55.41-fml.txt（3991 字节，mtime 2026-09-12T16:55:41+08:00）
- crash-reports/crash-2026-09-13_10.10.52-client.txt（152391 字节，mtime 2026-09-13T10:10:52+08:00）
- crash-reports/crash-2026-09-28_01.07.34-fml.txt（3947 字节，mtime 2026-09-28T01:07:34+08:00）
- crash-reports/crash-2026-09-28_01.08.43-fml.txt（4892 字节，mtime 2026-09-28T01:08:43+08:00）
- crash-reports/crash-2026-09-28_01.10.03-fml.txt（3949 字节，mtime 2026-09-28T01:10:03+08:00）
- crash-reports/crash-2026-09-28_01.11.21-fml.txt（3959 字节，mtime 2026-09-28T01:11:21+08:00）
- crash-reports/crash-2026-09-28_01.18.47-client.txt（146246 字节，mtime 2026-09-28T01:18:47+08:00）
- crash-reports/crash-2026-09-28_01.25.17-client.txt（146882 字节，mtime 2026-09-28T01:25:18+08:00）
- crash-reports/crash-2026-09-28_01.59.02-client.txt（139243 字节，mtime 2026-09-28T01:59:02+08:00）
- crash-reports/crash-2026-09-28_02.29.58-fml.txt（3940 字节，mtime 2026-09-28T02:29:58+08:00）
- crash-reports/crash-2026-09-28_02.30.43-fml.txt（3951 字节，mtime 2026-09-28T02:30:43+08:00）
- crash-reports/crash-2026-09-28_02.33.45-fml.txt（3945 字节，mtime 2026-09-28T02:33:45+08:00）
- crash-reports/crash-2026-09-29_20.59.08-client.txt（141178 字节，mtime 2026-09-29T20:59:09+08:00）
- crash-reports/crash-2026-09-30_20.40.14-client.txt（54566 字节，mtime 2026-09-30T20:40:14+08:00）
- crash-reports/crash-2026-09-30_21.02.52-client.txt（54562 字节，mtime 2026-09-30T21:02:52+08:00）
- crash-reports/crash-2026-10-01_01.27.25-client.txt（169967 字节，mtime 2026-10-01T01:27:25+08:00）
- crash-reports/crash-2026-10-01_01.35.47-client.txt（158422 字节，mtime 2026-10-01T01:35:47+08:00）
- crash-reports/crash-2026-10-01_12.04.31-client.txt（110447 字节，mtime 2026-10-01T12:04:32+08:00）
- crash-reports/crash-2026-10-01_12.34.10-client.txt（146650 字节，mtime 2026-10-01T12:34:10+08:00）
- crash-reports/crash-2026-10-01_15.15.58-client.txt（82043 字节，mtime 2026-10-01T15:15:58+08:00）
- crash-reports/crash-2026-10-02_00.19.26-server.txt（542619 字节，mtime 2026-10-02T00:19:27+08:00）
- crash-reports/crash-2026-10-02_00.19.28-client.txt（566778 字节，mtime 2026-10-02T00:19:29+08:00）
- crash-reports/crash-2026-10-17_21.24.10-fml.txt（3929 字节，mtime 2026-10-17T21:24:10+08:00）
- crash-reports/crash-2026-10-17_21.25.18-fml.txt（3932 字节，mtime 2026-10-17T21:25:18+08:00）
- crash-reports/crash-2026-10-24_00.07.34-fml.txt（3912 字节，mtime 2026-10-24T00:07:34+08:00）
- crash-reports/crash-2026-10-24_15.35.22-fml.txt（69704 字节，mtime 2026-10-24T15:35:22+08:00）
- crash-reports/crash-2026-10-24_15.36.01-client.txt（85873 字节，mtime 2026-10-24T15:36:01+08:00）
- crash-reports/crash-2026-10-24_15.36.01-fml.txt（69702 字节，mtime 2026-10-24T15:36:01+08:00）
- crash-reports/crash-2026-11-01_00.48.39-fml.txt（3926 字节，mtime 2026-11-01T00:48:39+08:00）
- crash-reports/crash-2026-11-01_01.15.45-fml.txt（72529 字节，mtime 2026-11-01T01:15:45+08:00）
- crash-reports/crash-2026-11-01_01.15.48-client.txt（91002 字节，mtime 2026-11-01T01:15:48+08:00）
- crash-reports/crash-2026-11-01_01.19.48-client.txt（29792 字节，mtime 2026-11-01T01:19:48+08:00）
- crash-reports/crash-2026-11-13_20.30.49-server.txt（163807 字节，mtime 2026-11-13T20:30:50+08:00）
- crash-reports/crash-2026-11-13_20.34.02-server.txt（164787 字节，mtime 2026-11-13T20:34:03+08:00）
- crash-reports/crash-2026-11-13_21.23.12-server.txt（164833 字节，mtime 2026-11-13T21:23:13+08:00）
- crash-reports/crash-2026-11-20_00.27.29-fml.txt（72330 字节，mtime 2026-11-20T00:27:29+08:00）
- crash-reports/crash-2026-11-20_02.41.28-client.txt（5562049 字节，mtime 2026-11-20T02:41:28+08:00）
- crash-reports/crash-2026-11-20_02.58.59-client.txt（171369 字节，mtime 2026-11-20T02:58:59+08:00）
- crash-reports/crash-2026-12-05_03.30.57-fml.txt（3980 字节，mtime 2026-12-05T03:30:57+08:00）
- crash-reports/crash-2026-12-05_04.50.44-client.txt（158750 字节，mtime 2026-12-05T04:50:44+08:00）
- crash-reports/crash-2026-12-10_07.12.48-server.txt（126276 字节，mtime 2026-12-10T07:12:49+08:00）
- crash-reports/crash-2026-12-27_17.56.16-fml.txt（4468 字节，mtime 2026-12-27T17:56:16+08:00）
- crash-reports/crash-2026-12-27_18.02.11-client.txt（86963 字节，mtime 2026-12-27T18:02:11+08:00）

## 4. 高优先级修复 Top 10

1. [Champions] 42 条 TIER_INVERTED（如 cataclysm:ignis：min_tier=4, max_tier=3；config/champions-entities.toml:L2）；上下限倒置，需人工决定是否互换或纳入镜魂接管，本轮保持原值未互换
2. [Champions] POSSIBLE_MISSING_ENTITY gravestone:player_ghost（config/champions-entities.toml:L882，static_mod_present=否）；待运行时注册表复验
3. [Champions] 3 条实体语言键静态未命中：block_factorys_bosses:cinematic_kraken@L338、eternal_starlight:solar_creeper@L818、twilightforest:plateau_boss@L1594（config/champions-entities.toml）；静态资源不能证明未注册，待运行时复验
4. [Champions] DUPLICATE_ENTRY legendary_monsters:resurrected_knight（config/champions-entities.toml:L314,322）；确认 Champions 对重复键的覆盖语义后再合并
5. [FTB] 任务 571DCF6A6B17D809 的图标与奖励均引用 champions:champion_egg（config/ftbquests/quests/chapters/3f8afc959ba37b48.snbt:L146）；移除前核对任务 ID/奖励表/已领取记录，保持 ID 稳定
6. [FTB] 179 处 terra_curio:* 物品引用失效（如 terra_curio:demon_heart @ config/ftbquests/quests/chapters/3a8e81bf227893ee.snbt:L1167），模组未安装；标注候选(汇流)，status=CONFLUENCE_CANDIDATE，保留任务 ID
7. [日志/配方] KubeJS RecipeComponent 读取组件失败：RecipeComponent.java#160: Failed to read component 'carrier: ingredient?' from recipe kaleidoscope_cookery:stockpot/dumpling_count（logs/latest.log:L3816）；优先修复来源配方或升级 KubeJS/相关模组
8. [日志/配方] KubeRecipe 解析失败并回退 vanilla：KubeRecipe.java#90: Failed to parse recipe 'corn_delight:pot/add/popcorn[kaleidoscope_cookery:pot]'! Falling back to vanilla: Fail（logs/latest.log:L3813）
9. [日志/配方] 37 条配方因配方类型命名空间未安装被跳过（如 Skipping recipe bakeries:blender/cocoa_dough, unknown type: bakeries:blender，logs/latest.log:L3835）；来源为兼容模组内置数据包，可清理或忽略
10. [按键] R 键冲突：jei.showRecipe;irons_artifice.reload;tacz.reload.desc;l2mods.swap（options.txt:179,282,356,444）；改键前以本表核对 R/G/Q/Tab/H/V/C/X/Z/B/K/Alt/鼠标键

## 5. 10 条人工抽检锚点

1. TIER_INVERTED cataclysm:ignis min_tier=4 max_tier=3 @ config/champions-entities.toml:L2（evidence_source=config/champions-entities.toml:2）
2. DUPLICATE_ENTRY legendary_monsters:resurrected_knight @ config/champions-entities.toml:L314,L322
3. POSSIBLE_MISSING_ENTITY gravestone:player_ghost static_mod_present=否 @ config/champions-entities.toml:L882
4. POSSIBLE_MISSING_ENTITY block_factorys_bosses:cinematic_kraken（语言键 entity.* 未命中）@ config/champions-entities.toml:L338
5. FTB_OR_SCRIPT_REF champions:champion_egg @ config/ftbquests/quests/chapters/3f8afc959ba37b48.snbt:L146（quest 571DCF6A6B17D809，图标/奖励）
6. 日志明确失效旧 ID：Champions 'Invalid identifier while building entity settings, skipping...' @ logs/latest.log:L4044（occurrence_count=1）
7. 配方格式错误：KubeRecipe.java#90: Failed to parse recipe 'corn_delight:pot/add/popcorn[kaleidoscope_cookery:pot]'! Falling b @ logs/latest.log:L3813（suspected_mod_or_file=mods/[森罗物语：兼容] kaleidoscope_compat-2.9.4-neoforge+mc1.21.1.jar!packs/always/data/corn_delight/recipe/pot/add/popcorn.json）
8. ParticleStorm 粒子定义失败：Failed to load definition for particle emx_re:emx_re.particle, skipped @ logs/latest.log:L1927（logger=ParticleStorm/）
9. FTB CONFLUENCE_CANDIDATE terra_curio:demon_heart @ config/ftbquests/quests/chapters/3a8e81bf227893ee.snbt:L1167（namespace_loaded=否）
10. 按键冲突 R：jei.showRecipe;irons_artifice.reload;tacz.reload.desc;l2mods.swap @ options.txt:L179,L282,L356,L444

## 6. 已知静态局限

- 实体/物品/结构/进度 ID 的静态比对基于 mods jar 与原版 1.21.1 jar 的资源路径及 en_us/zh_cn 语言键，不能替代运行时注册表（BuiltInRegistries.ENTITY_TYPE 等）求差；所有 POSSIBLE_MISSING_ENTITY 与 POSSIBLE_INVALID_ID 均标注需运行时复验。
- 冠军的维度、来源、原始属性、当前修改器、词缀、最终血量与伤害归属属于运行时求值，本轮 N1 仅做静态配置诊断，未计算最终数值。
- 模组默认按键未反编译；options.txt 为当前生效绑定（含默认值）。
- 配方报错已尽力追溯 jar/数据包来源；KubeJS 动态生成或非标准路径的配方未能定位。
- 日志仅解析 logs/latest.log（GB18030/UTF-8 自动解码）；旧日志与 crash-reports 仅列文件名与时间。

## 7. 已做 / 未做清单

已做：
- 只读解析 champions-entities/common/server/ranks 四配置，输出 TIER_INVERTED 42、DUPLICATE_ENTRY 1、POSSIBLE_MISSING_ENTITY 4、FTB_OR_SCRIPT_REF 14、CONFIG_NOTE 2；champions_entities_full.csv 224 条全表。
- 解析 logs/latest.log 全部 ERROR/WARN/FATAL 与解析失败行，按 7 类去重聚合，并追溯配方来源文件。
- 扫描 config/ftbquests/quests/ 全部章节、奖励表与 data.snbt，核对物品/实体/结构/进度/奖励表/任务依赖引用。
- 解析 options.txt 全部 key_* 绑定并标出重复与重点战斗键位（R/G/Q/Tab/H/V/C/X/Z/B/K/Alt/鼠标键）。
- 生成 scan.py、inputs.json（含 238 个 mods jar 哈希）、4 张 CSV、unresolved.md、AUDIT.md。

未做（红线）：
- 未修改任何配置/脚本/任务书/options.txt，未改包，未部署。
- 未读取 .dsh-meow/memory.db；未 commit/push；未启动/杀死游戏进程。
- 未做运行时注册表求差与血量求值（静态诊断范围；见第 6 节与 unresolved.md）。
