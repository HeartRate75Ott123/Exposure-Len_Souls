# DS-6-05 · FTB 任务书填肉台账

> 只读核对：实例 config/ftbquests/quests/chapters/39a3ef1816dd2d63.snbt（主线，解析得 173 个 quest）、5b3ccef0023d1d1c.snbt（游玩须知，39 个 quest）、lang/zh_cn.snbt（945 个键）。元素数据按主仓 data/lensouls/entity_weakness/all_active_mobs.json 与 data/lensouls/attacker_element/all_active_mobs.json 读取；nodes.csv 为新流程节点表（docs/流程改写/GPT/nodes.csv）。

## 1. 第 1 批验收遗留冲突（精确位置与现状）

| 项 | 文件 / 位置 | 现状（本次读取实例文件） |
|---|---|---|
| 游玩须知免费钻石钩 | config/ftbquests/quests/chapters/5b3ccef0023d1d1c.snbt:246 quest 4C905522AAAAA6B6（标题「钩爪」） | **已移除**：该 quest 的 tasks 前直接结束，无 rewards；全章搜 diamond_hook / 30AFBD60C7EDD03B 均 0 命中。即 旧奖励候选.patch 的删除 hunk 已在实例生效 |
| 矮人地图指令奖励 | chapters/39a3ef1816dd2d63.snbt:125 起 reward 6A11000100000002，command: /lensouls_wish_map grant {p}，permission_level: 2、silent: true、team_reward: false | **已合入实例**（挂在 quest 287DBE9558648D8F 新手装备的 rewards 末尾） |
| 相机礼包个人奖励 | chapters/39a3ef1816dd2d63.snbt:3294/3311/3335/3345/3354/3363/3372（reward ids 4E03E3D41D9142A5、7F3B78A7E6F9AC2F、337511FEB9C289B0、0DD985029BF5FED7、64E4CA0FCDB6F8D7、69BBE1966E31B039、4437EF1040994BBE），team_reward: false 位于 3307/3330/3340/3350/3359/3368/3377 | **已合入实例**：7 项均为 team_reward: false（第 102 个 quest 29D294EAA7C52F3B 相机相关） |
| 测试说明章语言键 | lang/zh_cn.snbt 中 chapter.6A11000100000001.title 与 quest.6A11000100000003/05/07/09.* 等 | **已存在**（6A110001 在语言文件命中 97 次） |
| 测试启用标记包 | global_packs/optional_data/lensouls_wish1_test/pack.mcmeta 与 data/lensouls/tags/entity_type/flow/wish1_enabled.json | **实例中不存在**（optional_data/lensouls_wish1_test 未安装）——若要按第 1 批契约实测新交互，这是当前唯一未落地的测试包；正式资源不含标记，属预期隔离 |

> 说明：docs/流程改写/Gemini/1/旧奖励候选.patch 仍是候选文档，仓库内没有 config/ftbquests 的受控副本，实例文件是唯一现行版本；如后续重装/合并整份任务书，需按上表复核，避免旧版覆盖回去。

## 2. 新展开检查点（32 个 6A110001... 节点）

说明：stage 按新节点表落位；target_boss_id 取 kill 任务实体或 advancement 对应实体（6A11000100000021 对应 confluence:king_slime；6A11000100000031 为双守卫，无单一实体；其余非战斗节点记 —）。当前缺项的「缺弱点说明」= 任务描述未写该 Boss 的真实元素弱点（32 条描述均未出现「弱点」字样）；缺奖励 = rewards 数组为空。

| quest_id | title | stage | 节点 | target_boss_id | 真实元素弱点（仓库 all_active_mobs.json） | 真实攻击元素（仓库 all_active_mobs.json） | 当前缺项 |
|---|---|---|---|---|---|---|---|
| 6A11000100000011 | 老国王第一单：地表的生机 | 阶段一 | king.wish1 | — | — | — | — |
| 6A11000100000016 | 合成木钩 | 阶段一 | hook.craft | — | — | — | 缺奖励 |
| 6A11000100000012 | 老国王第二单：战后的人烟 | 阶段一 | king.wish2 | — | — | — | — |
| 6A11000100000013 | 老国王第三单：最后的嘱托 | 阶段一 | king.wish3 | — | — | — | — |
| 6A11000100000014 | 支线 A：寻找 N 公司员工 | 阶段一/支线A | side.a.start | — | — | — | 缺奖励 |
| 6A11000100000015 | 支线 B：寻找底片先生 | 阶段一/支线B | side.b.start | — | — | — | 缺奖励 |
| 6A11000100000020 | 进入 The Sift | 阶段一 | sift.enter | — | — | — | 缺奖励 |
| 6A11000100000022 | 制作史莱姆王冠 | 阶段一 | sift.crown | — | — | — | 缺奖励 |
| 6A11000100000021 | Sift 史莱姆王 | 阶段一 | sift.king_slime | confluence:king_slime | fire=0.45 | water=1 | 缺弱点说明 |
| 6A11000100000031 | 铁序封锁前哨（辐射双守卫） | 阶段二 | outpost.won | — | — | — | — |
| 6A11000100000032 | 腐衰图腾 | 阶段二 | waste.decayed_totem | radiation_zone_reborn:decayed_totem | fire=0.5 | earth=2 | 缺弱点说明 |
| 6A11000100000036 | 砂岩凋灵 | 阶段二 | waste.sandstone_wither | radiation_zone_reborn:sandstone_wither | water=0.5 | earth=2 | 缺弱点说明 |
| 6A11000100000037 | 荒原龙 | 阶段二 | waste.wastelands_tyrant | radiation_zone_reborn:wastelands_tyrant | earth=0.5 | fire=2 | 缺弱点说明 |
| 6A11000100000033 | 阿撒泻勒 | 阶段二 | azazel.won | netherman:azazel | water=0.5 | fire=2 | 缺弱点说明 |
| 6A11000100000034 | 派蒙之怒 | 阶段二 | paimon.won | wrathofpaimon:paimon | water=0.45 | ender=2 | 缺弱点说明 |
| 6A11000100000035 | 克苏鲁之眼 | 阶段二 | terra.eye | confluence:eye_of_cthulhu | fire=0.45 | ender=2 | 缺弱点说明 |
| 6A11000100000038 | 世界吞噬怪（二选一） | 阶段二 | terra.eater | confluence:eater_of_worlds | fire=0.5 | earth=2 | 缺弱点说明 |
| 6A11000100000039 | 克苏鲁之脑（二选一） | 阶段二 | terra.brain | confluence:brain_of_cthulhu | earth=0.5 | ender=2 | 缺弱点说明 |
| 6A1100010000003A | 血肉墙（二选一） | 阶段二 | terra.wall | confluence:wall_of_flesh | water=0.55 | fire=2 | 缺弱点说明 |
| 6A1100010000003B | 血肉山（二选一） | 阶段二 | terra.mountain | confluence:hill_of_flesh | water=0.55 | fire=2 | 缺弱点说明 |
| 6A1100010000003C | 蜂王（可选） | 阶段二 | opt.bee | confluence:queen_bee | fire=0.45 | earth=2 | 缺弱点说明；缺奖励 |
| 6A1100010000003D | 骷髅王（可选） | 阶段二 | opt.skull | confluence:skeletron | earth=0.5 | earth=2 | 缺弱点说明；缺奖励 |
| 6A1100010000003E | 独眼巨鹿（可选） | 阶段二 | opt.deer | confluence:deerclops | fire=0.45 | water=2 | 缺弱点说明；缺奖励 |
| 6A11000100000041 | 进入幽邃黑暗 | 阶段三 | dark.enter | — | — | — | 缺奖励 |
| 6A11000100000042 | 伏特风暴元素 | 阶段三 | dark.storm | harsh_encounters:voltaic_storm_elemental | earth=0.55 | ender=3 | 缺弱点说明 |
| 6A11000100000044 | Deviser | 阶段三 | dark.deviser | harsh_encounters:deviser | earth=0.55 | ender=3 | 缺弱点说明 |
| 6A11000100000043 | The Decay | 阶段三 | decay.first | thedecay:the_decay | fire=0.5 | earth=3 | 缺弱点说明 |
| 6A11000100000045 | Sylvaneth（二选一） | 阶段三 | decay.sylvaneth | thedecay:sylvaneth | fire=0.45 | earth=3 | 缺弱点说明 |
| 6A11000100000046 | Mirror of Rancor（二选一） | 阶段三 | decay.mirror | thedecay:mirror_of_rancor | ender=0.55 | ender=3 | 缺弱点说明 |
| 6A11000100000047 | Luna | 阶段三 | decay.luna | thedecay:luna | earth=0.5 | water=3 | 缺弱点说明 |
| 6A11000100000048 | 第一英雄 Black | 阶段三 | decay.black | thedecay:black | water=0.45 | ender=3 | 缺弱点说明 |
| 6A11000100000051 | 神明吞噬者 | 阶段四 | end.devourer | dog:devourer_head | water=0.5 | ender=4 | 缺弱点说明 |

统计：缺描述 0；缺奖励 9（6A11000100000016、14、15、20、22、3C、3D、3E、41）；缺弱点说明 = 全部有 Boss 目标的节点（22 个目标节点中除 6A11000100000031 双守卫外，其余 21 个实体目标均未写弱点；所有描述均未出现「弱点」）。

## 3. 需要统一加「可选」标的旧支线节点（23 个）

来源：docs/流程改写/GPT/nodes.csv 中 kind=可选 且带 legacy_id、且该 legacy quest 仍存在于 39a3ef1816dd2d63 的节点。这 23 个旧节点当前标题均不含「可选」；其中 21 个在 zh_cn.snbt 中缺 quest.<id>.title（标题为空），2 个 advancement 节点有中文标题但同样无「可选」标。

| quest_id | title | stage | 新节点 | target_boss_id | 真实元素弱点 | 真实攻击元素 | 当前缺项 |
|---|---|---|---|---|---|---|---|
| 46751D949B91319B | (无中文title) | 阶段一 | opt.colossus | legendary_monsters:overgrown_colossus | earth=0.4 | fire=4 | 缺「可选」标（标题未含可选）；缺中文标题 |
| 4240FBA74ABA06B0 | (无中文title) | 阶段一 | opt.dune | legendary_monsters:dune_sentinel | ender=0.4 | water=4 | 缺「可选」标（标题未含可选）；缺中文标题 |
| 6712223863F2C2C7 | (无中文title) | 阶段一 | opt.skeleton | legendary_monsters:skeletosaurus | fire=0.4 | earth=4 | 缺「可选」标（标题未含可选）；缺中文标题 |
| 110708EDA49E5F28 | (无中文title) | 阶段一 | opt.lava | legendary_monsters:lava_eater | water=0.5 | fire=4 | 缺「可选」标（标题未含可选）；缺中文标题 |
| 37DA3C214A00B793 | (无中文title) | 阶段一 | opt.frost | legendary_monsters:frostbitten_golem | earth=0.45 | water=4 | 缺「可选」标（标题未含可选）；缺中文标题 |
| 6BF6EE4DEBC36A9C | (无中文title) | 阶段一 | opt.guard | legendary_monsters:ancient_guardian | earth=0.45 | water=4 | 缺「可选」标（标题未含可选）；缺中文标题 |
| 62BBFCAFDABC2457 | 击杀：1x雪怪，斯科尔 | 阶段一 | opt.skor | block_factorys_bosses:yeti | ender=0.4 | water=2 | 缺「可选」标（标题未含可选） |
| 07A20774149F443B | (无中文title) | 阶段一 | opt.abom | legendary_monsters:withered_abomination | earth=0.45 | earth=4 | 缺「可选」标（标题未含可选）；缺中文标题 |
| 4447FC31E7927AB9 | 深板岩之末 | 阶段一 | opt.deepslate | archaion:last_of_deepslate | water=0.4 | ender=2 | 缺「可选」标（标题未含可选） |
| 17DECDBEDD58229E | (无中文title) | 阶段二 | opt.maledictus | cataclysm:maledictus | ender=0.4 | water=4 | 缺「可选」标（标题未含可选）；缺中文标题 |
| 01E791AD98524D2F | (无中文title) | 阶段二 | opt.nether | cataclysm:netherite_monstrosity | water=0.5 | fire=4 | 缺「可选」标（标题未含可选）；缺中文标题 |
| 684CD9729EE41099 | (无中文title) | 阶段二 | opt.scylla | cataclysm:scylla | earth=0.4 | fire=4 | 缺「可选」标（标题未含可选）；缺中文标题 |
| 5D18D2FF90696498 | (无中文title) | 阶段二 | opt.remnant | cataclysm:ancient_remnant | ender=0.4 | water=4 | 缺「可选」标（标题未含可选）；缺中文标题 |
| 56D6A4DBCAC2AAD4 | (无中文title) | 阶段三 | opt.wither | minecraft:wither | earth=0.45 | earth=4 | 缺「可选」标（标题未含可选）；缺中文标题 |
| 050556A45CCED5D8 | (无中文title) | 阶段三 | opt.harbinger | cataclysm:the_harbinger | ender=0.4 | water=4 | 缺「可选」标（标题未含可选）；缺中文标题 |
| 09447C87CB5CECE8 | (无中文title) | 阶段三 | opt.cloud | legendary_monsters:cloud_golem | earth=0.45 | earth=4 | 缺「可选」标（标题未含可选）；缺中文标题 |
| 148F5FE76FC242BA | (无中文title) | 阶段三 | opt.paladin | legendary_monsters:posessed_paladin | water=0.4 | ender=4 | 缺「可选」标（标题未含可选）；缺中文标题 |
| 51C35435B052BA52 | (无中文title) | 阶段三 | opt.leviathan | cataclysm:the_leviathan | earth=0.4 | fire=4 | 缺「可选」标（标题未含可选）；缺中文标题 |
| 43F8C75DC242A024 | 击杀：1x冥界骑士，赫尔瓦 | 阶段三 | opt.helvar | block_factorys_bosses:underworld_knight | water=0.4 | ender=4 | 缺「可选」标（标题未含可选） |
| 76CA3093884B8B31 | (无中文title) | 阶段三 | opt.ignis | cataclysm:ignis | water=0.5 | fire=4 | 缺「可选」标（标题未含可选）；缺中文标题 |
| 6369B60E752501D4 | (无中文title) | 阶段四 | opt.chorus | legendary_monsters:endersent | ender=0.45 | ender=5 | 缺「可选」标（标题未含可选）；缺中文标题 |
| 06B86195BAAD3905 | (无中文title) | 阶段四 | opt.shulker | legendary_monsters:shulker_mimic | ender=0.45 | ender=5 | 缺「可选」标（标题未含可选）；缺中文标题 |
| 45DB7A4925A2A6C2 | (无中文title) | 阶段四 | opt.ender | cataclysm:ender_guardian | earth=0.45 | water=5 | 缺「可选」标（标题未含可选）；缺中文标题 |

## 4. 元素数据口径与漂移（影响「真实」二字）

- 主仓 data/lensouls/entity_weakness/all_active_mobs.json 与 attacker_element/all_active_mobs.json 是**旧扁平格式**：{"entity":{"fire":0.5}} / {"entity":{"earth":2}}。当前 AttackerElementLoader.parseEntries() 只认 {"element":"fire","level":3}（或数组）；因此仓库 attacker_element/all_active_mobs.json（486 条）按现行源码会被判为「缺少 element 字段」跳过。
- 实例 global_packs/required_data/photo_wanderer/data/lensouls/attacker_element/*.json 是现行格式（1stage/2stage/3stage/4stage/all_mobs/archaion/no_tier，去重后 222 个实体），日志 [AttackerElement] 加载了 222 条映射 与该数量一致。也就是说**实机真正生效的攻击元素来自 pack，不是仓库 all_active_mobs.json**。两者对同一实体的值不同：

| 实体 | 仓库 all_active_mobs.json（弱点 / 攻击） | 实例 pack（弱点 / 攻击） |
|---|---|---|
| harsh_encounters:deviser | earth=0.55 / ender=3 | water=0.5 / fire level 5 |
| harsh_encounters:voltaic_storm_elemental | earth=0.55 / ender=3 | water=0.5 / fire level 5 |
| radiation_zone_reborn:decayed_totem | fire=0.5 / earth=2 | ender=0.5 / — |
| radiation_zone_reborn:sandstone_wither | water=0.5 / earth=2 | water=0.5 / — |
| radiation_zone_reborn:wastelands_tyrant | earth=0.5 / fire=2 | water=0.5 / — |
| netherman:azazel | water=0.5 / fire=2 | water=0.5 / — |
| wrathofpaimon:paimon | water=0.45 / ender=2 | — / — |
| confluence:eye_of_cthulhu | fire=0.45 / ender=2 | — / — |
| confluence:slime_crown | unknown / unknown | — / — |

- confluence:king_slime 在仓库 all_active_mobs.json 为弱点 fire=0.45、攻击 water=1；pack 无覆盖。其余 Confluence/辐射/阿撒泻勒/派蒙/thedecay/dog 目标在 pack 的攻击元素里**没有条目**（运行时按无攻击元素处理）。entity_weakness 的 pack 文件（1tier..9tier 等）与仓库 all_active_mobs.json 有多处覆盖（如 radiation 三个 Boss、harsh 两个 Boss），两处同名键按加载顺序后写覆盖，存在不确定性；上表弱点列按要求展示仓库值，并列出 pack 冲突供核对。

- 另：photo_wanderer 的 pack 里没有 entity_weakness/all_active_mobs.json（同名文件），但 tier 文件与 all_mobs.json 与仓库 mod 文件共同参与加载；同名实体元素按 DataPackLoader 的 merge 语义由后加载者覆盖，建议后续把仓库旧文件与 pack 新文件收口到单一来源。

## 5. 与任务书直接相关的其它发现

- 39a3ef1816dd2d63.snbt 的 173 个 quest 中，除 32 个新节点外，大量旧节点在 zh_cn.snbt 缺 quest.<id>.title（如 21 个旧支线节点里的 21 个），玩家侧会显示空白标题；这是填肉时要一起补的文案缺口。
- 新节点 6A11000100000031（铁序封锁前哨）描述仍写「右键前哨传送门框或辐射水晶即可解除封锁并发放 1 个放射焰」，与新版「占位待自制/双守卫实装」口径冲突，需随填肉重写。
- 新节点 6A11000100000051（神明吞噬者）依赖 end.enter/end.dragon，但主线当前没有新 end.enter/end.dragon 节点（旧 628401B487F46A3A 等仍在），属阶段四填肉未接入项。
