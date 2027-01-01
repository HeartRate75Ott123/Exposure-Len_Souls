# DS-5 · 镜魂 61 只 Boss 借体适配与元素档案施工书

执行前请先读 [DS-0 总纲与审计留痕规范](DS-0-总纲与审计留痕规范.md) 及 [首领清单](../首领清单.md)。

- **输出目录**：`E:/volans/Documents/GitHub/lensouls/lensouls-template-1.21.1/docs/审计留痕/DS-5-镜魂借体适配与元素档案/`
- **目标**：严格按**白名单**对新增的 **61 只** 第三方/原版 Boss 做只读字节码（`javap`）与数据结构核查，摸清借体驱动（`BossPhantomType` / `BossPhantomManager`）的初始化、冷却、多部件、地形破坏与高危世界副作用；同时拉取全部 **74 只**（原有 13 + 新增 61）的实时数据包元素（`attacker_element` / `entity_weakness`）与原生基础属性，供下一步「统一镜魂接入 + 数值区分度 + 本体元素继承」使用。

> **核心纪律**：**只查下方白名单！严禁扫描已删除、已跳过、自制 Boss 或未安装的模组**，避免浪费时间与污染结论。

---

## 1. 严格白名单（仅查以下条目）

### A. 新增借体适配目标（共 **61 只**，`phantom_compat.csv` + `phantom_elements.csv` 均须包含）

| 模组（命名空间） | 数量 | 实体 ID 白名单 |
| --- | ---: | --- |
| 灾变（`cataclysm`） | 3 | `cataclysm:the_harbinger`、`cataclysm:ancient_remnant`、`cataclysm:maledictus` |
| 暮色森林（`twilightforest`） | 4 | `twilightforest:lich`、`twilightforest:minoshroom`、`twilightforest:ur_ghast`、`twilightforest:snow_queen` |
| 永恒星光（`eternal_starlight`） | 3 | `eternal_starlight:the_gatekeeper`、`eternal_starlight:starlight_golem`、`eternal_starlight:lunar_monstrosity` |
| 传奇怪物（`legendary_monsters`） | 13 | `legendary_monsters:withered_abomination`、`legendary_monsters:resurrected_knight`、`legendary_monsters:mossy_golem`、`legendary_monsters:overgrown_colossus`、`legendary_monsters:skeletosaurus`、`legendary_monsters:ancient_guardian`、`legendary_monsters:shulker_mimic`、`legendary_monsters:dune_sentinel`、`legendary_monsters:frostbitten_golem`、`legendary_monsters:beheaded_knight`、`legendary_monsters:annihilation_pursuer`、`legendary_monsters:endersent`、`legendary_monsters:fractured_apostle` |
| Mielon's The Sift（`the_sift`） | 1 | `the_sift:monarch` |
| 汇流来世（`confluence`）※ | 9 | `confluence:king_slime`、`confluence:eye_of_cthulhu`、`confluence:eater_of_worlds`、`confluence:brain_of_cthulhu`、`confluence:wall_of_flesh`、`confluence:hill_of_flesh`、`confluence:queen_bee`、`confluence:skeletron`、`confluence:deerclops` |
| 辐射荒原（`radiation_zone_reborn`） | 3 | `radiation_zone_reborn:decayed_totem`、`radiation_zone_reborn:sandstone_wither`、`radiation_zone_reborn:wastelands_tyrant` |
| 阿撒泻勒（`netherman`） | 2 | `netherman:azazel`、`netherman:azazel_human` |
| 派蒙之怒（`wrathofpaimon`） | 1 | `wrathofpaimon:paimon` |
| 幽邃黑暗（`deeperdarker`） | 1 | `deeperdarker:stalker` |
| Harsh Encounters（`harsh_encounters`） | 2 | `harsh_encounters:voltaic_storm_elemental`、`harsh_encounters:deviser` |
| Blackey 主线（`thedecay`） | 5 | `thedecay:the_decay`、`thedecay:sylvaneth`、`thedecay:mirror_of_rancor`、`thedecay:luna`、`thedecay:black` |
| 神明吞噬者（`dog`） | 1 | `dog:devourer_head` |
| 原版（`minecraft`） | 4 | `minecraft:ender_dragon`、`minecraft:warden`、`minecraft:wither`、`minecraft:elder_guardian` |
| 首领崛起（`block_factorys_bosses`） | 5 | `block_factorys_bosses:infernal_dragon`、`block_factorys_bosses:sandworm`、`block_factorys_bosses:kraken`、`block_factorys_bosses:yeti`、`block_factorys_bosses:underworld_knight` |
| 逆卡巴拉：觉醒（`fdbosses`） | 3 | `fdbosses:chesed`、`fdbosses:malkuth`、`fdbosses:geburah` |
| Archaion（`archaion`） | 1 | `archaion:last_of_deepslate` |

> **说明**：
> - ※ `confluence` 命名空间 9 只在两张 CSV 的 `confluence_candidate` 列一律填 `候选(汇流)`。
> - `legendary_monsters` 同时列入 `mossy_golem` 与 `overgrown_colossus`，用于在 `unresolved.md` 中核实手绘贴图「覆藓傀儡」的准确归属与两只实体的血量/AI 差异。
> - `netherman:azazel` 与 `netherman:azazel_human` 为两个独立实体、独立场地，**必须分开逐项核查**。

### B. 原有已接入 Boss（共 **13 只**，**仅写入 `phantom_elements.csv`**）

无需对其重做 `javap` 借体兼容排查，仅拉取 `attacker_element`、`entity_weakness` 与基础属性：

- `cataclysm:ignis`、`cataclysm:ender_guardian`、`cataclysm:netherite_monstrosity`、`cataclysm:the_leviathan`、`cataclysm:scylla`
- `twilightforest:hydra`、`twilightforest:knight_phantom`、`twilightforest:alpha_yeti`、`twilightforest:naga`
- `legendary_monsters:cloud_golem`、`legendary_monsters:posessed_paladin`、`legendary_monsters:the_obliterator`、`legendary_monsters:lava_eater`

---

## 2. 铁律排除清单（严禁扫描 / 严禁入表）

凡属下列任一类别的对象，**一律跳过，不得出现在输出 CSV 或耗费反编译/`javap` 时间**：

1. **全部镜魂自制 Boss（`lensouls:*`）**：`level2_staff_boss`、`mister_negative`、`twilight_twisted_jicanggui`、`twilight_harbinger`、`wen_jing`，以及规划中的铁序双守卫、心魔、秘仪长老、失控秘仪神兽等（**项目定案：自制 Boss 明确不设镜魂召唤器与虚影幻灵**）。
2. **明确跳过 / 非 Boss 实体**：`eternal_starlight:permafrost`、`eternal_starlight:solar_creeper`、`twilightforest:plateau_boss`。
3. **废弃命名空间与汇流肉后/未入首版实体**：全部 `terra_entity:*`；`confluence:queen_slime`、`confluence:the_destroyer`、`confluence:retinazer`、`confluence:spazmatism`、`confluence:skeletron_prime`、`confluence:plantera`、`confluence:duke_fishron`、`confluence:lunatic_cultist`、`confluence:dungeon_guardian`。
4. **Blackey 自由支线 16 只**：除主线 5 只外，不查其余 `thedecay:*`（`blanche`、`corona`、`empress_of_wither`、`fotifo`、`girl44`、`guard_captain`、`incomplete_wither_princess`、`ivel`、`joyful_reaper`、`lionheart`、`loppresseur`、`milky_whale`、`qilin`、`ragon`、`repentantor`、`silverblood_heart`）。
5. **Archaion 其余 6 只小头目**：除 `last_of_deepslate` 外，不查其余 `archaion:*`（`brave`、`deepslate_sentinel`、`grimoray`、`haunter`、`slated`、`wight`）。
6. **已删 / 未装 / 顺延模组**：不查实例 `mods/` 中不存在的 `bosses.json` 历史遗留模组（`alexsmobs`、`alexscaves`、`goety`、`aether`、`mowziesmobs`、`soulsweapons`、`bosses_of_mass_destruction`、`terramity`、`blue_skies`、`armageddon_mod`、`irons_spellbooks`、`witherstormmod`、`aquamirae`、`born_in_chaos_v1`、`eeeabsmobs`、`mutantmonsters`、`mutantmore`、`friendsandfoes`、`call_of_yucutan`、`callfromthedepth_`、`ars_nouveau`、`traveloptics`、`darkdoppelganger`、`dungeonnowloading`、`dungeons_and_combat`、`dungeonsdelight`、`graveyard`、`illagerinvasion`、`illageandspillage`、`blue_skies`、`mythsandlegends` 等），也不查已顺延的呼啸骑士、凋灵：重生等候选。
7. **DS-0 通用红线**：严禁读取 `E:/volans/Documents/GitHub/lensouls/.dsh-meow/memory.db`；严禁修改实例或主仓代码；严禁展开付费枪包内容；严禁把静态推断写成「实机已测」。

---

## 3. 核查内容与数据来源

### A. 实例与主仓实时数据源
- 实例根目录：`E:/programs/PCL2/.minecraft/versions/【摄影奇境】Photo Wanderer/`
  - 实体 JAR：`mods/*.jar`（仅读取白名单 16 个第三方模组对应的 JAR + 必要前置）
  - 实时元素数据包：`global_packs/required_data/photo_wanderer/data/lensouls/attacker_element/*.json` 与 `entity_weakness/*.json`
- 主仓根目录：`E:/volans/Documents/GitHub/lensouls/lensouls-template-1.21.1/`
  - 首领清单：`src/main/resources/data/lensouls/boss_entities/bosses.json`
  - 阶层表：`src/main/java/com/plumejade/lensouls/boss/BossTierLoader.java`
  - 现行幻灵：`src/main/java/com/plumejade/lensouls/entity/BossPhantomType.java`
  - 已有兼容情报参考：`docs/兼容情报/boss_compat_intel.md`（仅作线索交叉对照，关键字段必须回 JAR/`javap` 核实并写明来源）
- 原版 4 只类核查：可从 NeoForge 客户端/服务端 merged JAR（如 Gradle 缓存中的 MC `1.21.1` JAR，仅只读）用 `javap` 核实 `EnderDragon`、`Warden`、`WitherBoss`、`ElderGuardian` 的构造器与关键字段；若当前环境找不到原版 JAR，在 `unresolved.md` 如实注明并标 `待核`。

### B. 借体风险分级标准（`borrow_risk_tier`）
- **`A-直连`**：`EntityType.create(level)` 后设 target 即可正常出招，无睡眠/锚点/严重世界副作用。
- **`B-需init`**：召唤瞬间须调 1~2 个初始化字段/方法（如唤醒睡眠、设家园锚点、解锁休眠态、关方块破坏开关）。
- **`C-需每tick干预`**：存在内置长冷却、强行回位/失联撤场、持续地形破坏或每 tick 强制锁玩家/飞离视野等，需在 `BossPhantomManager.tick()` 中专项干预。
- **`D-多体/高危`**：多体节/多部件/编队实体（如神吞体节链、世吞 60 节、血肉墙/山部件、骷髅王双手、末影龙 `DragonPhaseInstance`、克脑一阶段无敌），或存在可能触发世界进度/死亡事件（如困难模式、末地折跃门、区块破坏、全局事件标记）的高危副作用，必须单列隔离方案。

---

## 4. 强制交付 5 件套（写入 `docs/审计留痕/DS-5-镜魂借体适配与元素档案/`）

除 `scan.py`、`inputs.json`、`unresolved.md`、`AUDIT.md` 外，必须产出以下 **2 张 CSV**（统一 `utf-8-sig` 编码、主键字典序确定性排序）：

### ① `phantom_compat.csv`（精确 **61** 行）
固定列顺序：
`entity_id,zh_cn_name,mod_id,source_jar,entity_class,superclass,has_entitytype_level_ctor,primary_texture_static,sleep_or_dormant_fields,home_or_anchor_fields,cooldown_fields,multipart_or_segment_info,phase_or_invuln_traps,grief_or_world_side_effects,bossbar_or_music_fields,movement_or_water_flags,borrow_risk_tier,confluence_candidate,evidence_source,notes`

- 关键检查点：`has_entitytype_level_ctor`（确认 `EntityType.create(level)` 通用路径是否可行，彻底替代反射 `ModEntities`）；`sleep_or_dormant_fields`（防招出来趴着睡觉）；`home_or_anchor_fields`（防瞬移回原点或失联撤场）；`grief_or_world_side_effects`（`destroyBlock` / `explode` / `KillBoard.defeat` / `prepareHardmode` / `EndDragonFight` / `setBlock` 等）。
- 静态无法确认的值一律填 **`待核`**，禁止凭常识猜测。

### ② `phantom_elements.csv`（精确 **74** 行 = 原有 13 + 新增 61）
固定列顺序：
`entity_id,zh_cn_name,mod_id,is_existing_13,in_bosses_json,boss_tier,attacker_elements_datapack,entity_weaknesses_datapack,native_hp_static,native_armor_static,native_attack_static,suggested_primary_element,confluence_candidate,evidence_source,notes`

- `attacker_elements_datapack` 严格按实时 JSON 输出（如 `fire:3|earth:1`）；若无条目填 `未配置`，严禁编造。
- `entity_weaknesses_datapack` 严格按实时 JSON 输出（如 `water:0.5`）；无条目填 `未配置`。
- `suggested_primary_element` 仅当 `attacker_elements_datapack` 已配置时取最高级元素；若未配置则填 `待核`，并在 `notes` 中注明可参考的静态线索（如该实体造成的伤害标签或源码常量），由人类/主控拍板。

### ③ `unresolved.md`
逐条列出：
- 混淆/缺失类或无法静态读取的属性（如 Config 运行期覆盖）
- `legendary_monsters:mossy_golem` 与 `legendary_monsters:overgrown_colossus` 的准确区分（含中文名、血量、注册类与手绘贴图匹配建议）
- 原版 4 只 JAR 查找情况
- `confluence` 中 `BossEntities` 静态属性读取与困难模式/击杀板副作用隔离线索
- 任何解析失败的文件路径与具体异常（严禁 `except: pass` 静默吞报错）

### ④ `AUDIT.md`（必须包含 5 节）
1. **重跑命令与预期退出码**（完整 PowerShell 命令）。
2. **总数守恒核对**：`phantom_compat.csv = 61`、`phantom_elements.csv = 74`（13 原有 + 61 新增），并确认 **排除清单命中数 = 0**。
3. **风险分级与元素缺口统计**：按 `borrow_risk_tier`（A/B/C/D）计数、列出 `attacker_elements_datapack == 未配置` 的完整名单（拆出原有 13 vs 新增 61）。
4. **10 条人工抽检锚点**（必含边界案例）：`minecraft:ender_dragon`、`dog:devourer_head`、`confluence:wall_of_flesh`、`thedecay:black`、`radiation_zone_reborn:wastelands_tyrant`、`netherman:azazel_human`、`legendary_monsters:mossy_golem`、`legendary_monsters:overgrown_colossus`、`fdbosses:malkuth`、`cataclysm:the_harbinger`（给出目标字段值 + 原文件/类精确位置）。
5. **已知静态局限 & 已做 / 未做清单**：如实列清哪些需进游戏验证，不虚报「已实测通过」。
