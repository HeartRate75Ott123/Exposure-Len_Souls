# DS-5 · 镜魂 61 只 Boss 借体适配与元素档案 — 调查进展与当前结论

- 更新时间：2027-01-01（收口）
- 任务目录：`E:/volans/Documents/GitHub/lensouls/lensouls-template-1.21.1/docs/审计留痕/DS-5-镜魂借体适配与元素档案/`
- 当前状态：**已收口**。`scan.py` 已重跑完成（后台一次 + 前台复核一次，两次 CSV 的 SHA-256 完全一致）。`phantom_compat.csv` 61 行、`phantom_elements.csv` 74 行、`inputs.json`（47 个文件指纹）、`unresolved.md`、`AUDIT.md` 均为最新；5 条旧版贴图错配已修正（`maledictus_armor` / `slime_blue` / `twilightlich64` / `minoshroomtaur` / `towerboss`）；`thedecay:mirror_of_rancor` 因按 `isButterfly()` 条件切换 `mirror_butterfly.png` / `mirror_cocoon.png` 仍标 `待核`。

> 收口补充：下文「一、卡在哪里」中的两个卡点均已解决（后台重跑成功、贴图补丁已落表、确定性已复核）。

## 一、卡在哪里

1. **全量 javap 扫描耗时 2~3 分钟，前台调用被超时打断。**
   - 每只新增 Boss 需要 `javap -v -p -c` 扫描：实体类 + 全部内部类 `$*` + 同 JAR 父类链 + 被引用的 Part/Segment 类（上限 36 个）。61 只累计数百次 javap 调用。
   - 第一次直接前台运行超过 `run_code` 默认 120s 被取消；后来改用后台任务/显式 300s 超时曾成功完成（`compat=61 elements=74 excluded_hits=0 errors=0`）。最后一次重跑在工具层被取消，**当前没有残留的 python 进程**，输出文件仍是 15:16 那版。
2. **主贴图归属是启发式，已校准到最后一版但还没重跑。**
   - 部分模组用 GeckoLib/模型类/条件贴图：渲染器常量里只有 `_emissive`、`_invulnerable`、`_phase2`、`_crack`、`banner/`、`model/` 等配件贴图，主贴图路径不在渲染器字符串里（或由模型类拼接）。
   - 目前 `scan.py` 已加入：渲染器泛型签名精确绑定（`L<实体类>;`）、`getTextureLocation` 优先、GeckoLib 模型路径 stem → `textures/entity/<stem>.png` 还原、全 JAR 常量池与 assets 候选统一打分、排除 `banner/shield/model/boss_bar/gui/item/block/blockentity/armor/proj` 目录，并对 `emissive/glow/phase2/invuln/crack/damaged/exploding/ghost/crown/dead/dying/hurt/...` 降权。
   - **尚未重跑**：当前 CSV 里仍有 5 条贴图是旧版错配（见下）；最后一版补丁正是针对它们。
3. **静态不可确定项已按红线标「待核」，未猜值：**
   - confluence 9 只 Boss 的原生属性在 `BossEntities` 静态 `CreatureAttributeBuilder.Definition` lambda（`bossBalance` / `creatureAttributes` / `StateBuilder`）中运行期构建 → `native_*` 全部 `待核`。
   - eternal_starlight 3 只（`the_gatekeeper` / `starlight_golem` / `lunar_monstrosity`）的 HP/ARMOR 来自 `ESConfig` 运行期配置 → `待核`；可静态读到的攻击值已填（`lunar_monstrosity` 5、`starlight_golem` 0、`the_gatekeeper` 无）。
   - 部分实体属性 Builder 未显式 `add` 的项输出「未声明」（继承原版默认值），不按 0 猜测。

## 二、最近一次成功运行（15:16）的产出统计

- `phantom_compat.csv`：**61 行**（目标 61，通过）
- `phantom_elements.csv`：**74 行**（13 原有 + 61 新增，通过）
- 排除清单命中数：**0**（通过）
- 扫描异常数：**0**（ERRORS 为空）
- `inputs.json`：47 个输入文件（16 个目标模组 JAR + 映射后的原版编译产物 1 个 + 20 个实时数据包 JSON + bosses.json + BossTierLoader.java + 6 个 `Translation Plus` 资源包 zh_cn + 原版 assets index 与 zh_cn 对象）。
- 借体风险分级（当前 CSV）：
  - `A-直连` **2**：`legendary_monsters:dune_sentinel`、`radiation_zone_reborn:decayed_totem`
  - `B-需init` **12**：`archaion:last_of_deepslate`、`deeperdarker:stalker`、`fdbosses:malkuth`、`legendary_monsters:fractured_apostle`、`radiation_zone_reborn:sandstone_wither`、`radiation_zone_reborn:wastelands_tyrant`、`the_sift:monarch`、`thedecay:black`、`thedecay:luna`、`thedecay:mirror_of_rancor`、`thedecay:the_decay`、`wrathofpaimon:paimon`
  - `C-需每tick干预` **33**：`block_factorys_bosses:infernal_dragon`、`block_factorys_bosses:underworld_knight`、`block_factorys_bosses:yeti`、`cataclysm:ancient_remnant`、`cataclysm:maledictus`、`cataclysm:the_harbinger`、`eternal_starlight:lunar_monstrosity`、`eternal_starlight:starlight_golem`、`eternal_starlight:the_gatekeeper`、`fdbosses:chesed`、`fdbosses:geburah`、`harsh_encounters:deviser`、`harsh_encounters:voltaic_storm_elemental`、`legendary_monsters:ancient_guardian`、`legendary_monsters:annihilation_pursuer`、`legendary_monsters:beheaded_knight`、`legendary_monsters:endersent`、`legendary_monsters:frostbitten_golem`、`legendary_monsters:mossy_golem`、`legendary_monsters:overgrown_colossus`、`legendary_monsters:resurrected_knight`、`legendary_monsters:skeletosaurus`、`legendary_monsters:withered_abomination`、`minecraft:elder_guardian`、`minecraft:warden`、`minecraft:wither`、`netherman:azazel`、`netherman:azazel_human`、`thedecay:sylvaneth`、`twilightforest:lich`、`twilightforest:minoshroom`、`twilightforest:snow_queen`、`twilightforest:ur_ghast`
  - `D-多体/高危` **14**：`block_factorys_bosses:kraken`、`block_factorys_bosses:sandworm`、`confluence:brain_of_cthulhu`、`confluence:deerclops`、`confluence:eater_of_worlds`、`confluence:eye_of_cthulhu`、`confluence:hill_of_flesh`、`confluence:king_slime`、`confluence:queen_bee`、`confluence:skeletron`、`confluence:wall_of_flesh`、`dog:devourer_head`、`legendary_monsters:shulker_mimic`、`minecraft:ender_dragon`

> 分级的判定口径：D 优先（多体/部件类或 KillBoard/EndDragonFight 等世界进度调用）；C 优先于 B（真实地形/方块破坏、长冷却常量 ≥60 tick、`tickTeleportHome`/`isOutsideHomeRange`/`checkDespawn` 等强制回位撤场）；B 为休眠/唤醒/家园锚点/关键初始化字段；其余 A。`shouldDespawnInPeaceful`、`removeWhenFarAway` 这类原版通用覆写已从 C 信号里剔除，不抬级。

## 三、已确认的关键事实

### 1. 实体映射与数据源
- 白名单 74 只全部定位到实体类：第三方 70 只（61 新增 + 13 原有中的 9 个非原版模组 + 原版 4 只固定类）——具体为 69 只走注册类 `DeferredHolder/Supplier<EntityType<X>>` 字段签名，1 只（`paimon`）走注册类 lambda bootstrap 解析；原版 4 只用映射后的 `compiledWithNeoForge_*_output.jar`（Gradle neoformruntime 缓存只读）中的 `EnderDragon` / `Warden` / `WitherBoss` / `ElderGuardian`。
- 原版 4 只的中文名来自 neoformruntime assets index `17.json` → `minecraft/lang/zh_cn.json` 对象（`末影龙` / `监守者` / `凋灵` / `远古守卫者`）；`minecraft_1.21.1_client.jar` 是混淆类名，未用于 javap。
- 多个模组 JAR 内没有 `zh_cn.json`（archaion、block_factorys_bosses 的 kraken 键、dog、harsh_encounters、thedecay、wrathofpaimon），已回退读取实例 `resourcepacks/Translation Plus/assets/<ns>/lang/zh_cn.json` 补齐，并在每行 `evidence_source` 的 `resourcepack:...` 标注来源、在 `inputs.json` 列出该文件指纹。
- `legendary_monsters` 注册类 `ModEntities` 中 `Mossy_Golem` 与 `Overgrown_colossus` 是两个独立字段/实体。

### 2. 元素数据包（实时）
- 数据源：`global_packs/required_data/photo_wanderer/data/lensouls/attacker_element/*.json`（7 个文件：1stage/2stage/3stage/4stage/all_mobs/archaion/no_tier）与 `entity_weakness/*.json`（13 个文件）。
- 74 只中：attacker_element 已配置 47 只、未配置 **27 只**；entity_weakness 已配置 55 只、未配置 19 只。
- 未配置 attacker_element 的 27 只（**全部为新增 61 中，原有 13 只 0 缺失**）：
  - confluence 9 只：`brain_of_cthulhu`、`deerclops`、`eater_of_worlds`、`eye_of_cthulhu`、`hill_of_flesh`、`king_slime`、`queen_bee`、`skeletron`、`wall_of_flesh`
  - 其余 18 只：`deeperdarker:stalker`、`dog:devourer_head`、`eternal_starlight:the_gatekeeper`、`fdbosses:chesed`、`fdbosses:geburah`、`fdbosses:malkuth`、`legendary_monsters:mossy_golem`、`netherman:azazel`、`radiation_zone_reborn:decayed_totem`、`radiation_zone_reborn:sandstone_wither`、`radiation_zone_reborn:wastelands_tyrant`、`the_sift:monarch`、`thedecay:black`、`thedecay:luna`、`thedecay:mirror_of_rancor`、`thedecay:sylvaneth`、`thedecay:the_decay`、`wrathofpaimon:paimon`
- 未配置 attacker 的行，`suggested_primary_element` 已填 `待核`，并在 notes 附静态伤害线索（如 `EXPLOSION/IN_WALL/LAVA`（confluence）、`DROWN/FALL/IN_FIRE/ON_FIRE`（radiation_zone_reborn）、`FELL_OUT_OF_WORLD/GENERIC_KILL`（fdbosses/netherman）等），不猜主元素。

### 3. `legendary_monsters:mossy_golem` 与 `overgrown_colossus`（重点核实）
| 项 | mossy_golem | overgrown_colossus |
| --- | --- | --- |
| 中文名（jar zh_cn） | 覆藓傀儡（`entity.legendary_monsters.mossy_golem`） | 蔓生巨像（`entity.legendary_monsters.overgrown_colossus`） |
| 实体类 | `net.miauczel.legendary_monsters.entity.AnimatedMonster.Mobs.Pets.MossyGolemEntity` | `net.miauczel.legendary_monsters.entity.AnimatedMonster.Mobs.Overgrown_colossusEntity` |
| 定位/父类 | 继承 `IAnimatedTamableMob`（可驯服宠物，非 Boss AI；含 SITTING/STANDING/COMMAND/cropGrowthCooldown） | Boss（继承 `IAnimatedMiniBoss` 体系；含休眠/回位/地形破坏） |
| 注册字段 | `ModEntities.Mossy_Golem` | `ModEntities.Overgrown_colossus` |
| 静态属性 | HP 60 / ARMOR 6 / ATTACK 16 | HP 170 / ARMOR 10 / ATTACK 14 |
| bosses.json / 阶层 | 否 / 0 | 是 / 1 |
| attacker / weakness | 未配置 / 未配置 | earth:2 / fire:0.5 |
| 主贴图 | `legendary_monsters:textures/entity/mossy_golem.png` | `legendary_monsters:textures/entity/overgrown_colosuss/overgrown_colossus.png`（目录拼写为 mod 原有 `overgrown_colosuss`） |
| 借体分级（当前） | C（`accelerateCropGrowth -> Level.setBlock`） | C（`destroy -> destroyBlock` + `breakCheeseBlocks -> destroyBlock`） |

- **手绘「覆藓傀儡」贴图归属结论**：应匹配 `legendary_monsters:mossy_golem`（中文名/资源名/贴图三者一致）；不要匹配 `overgrown_colossus`（中文名「蔓生巨像」）。同时注意 `mossy_golem` 在原模组是可驯服宠物（非 Boss），若镜魂借体按 Boss 处理，需要人工拍板是否仍列入或降级处理。

### 4. `netherman:azazel` 与 `netherman:azazel_human`（独立核查）
- 注册：同为 `com.benji.netherman.init.ModEntities` 下的两个独立字段/实体类 `AzazelEntity` 与 `AzazelHumanEntity`，独立场地。
- 中文名：`神圣战车阿撒泻勒` vs `真正的阿撒泻勒`。
- 原生属性：HP 800 / 1000；ARMOR、ATTACK_DAMAGE 在各自属性 Builder 中未显式声明（输出「未声明」）。
- 元素数据包：`azazel` attacker 未配置、weakness water:0.5；`azazel_human` attacker fire:2、weakness water:0.5。
- 形态/场地字段：`azazel` 有 `prisonCenter`（home），`azazel_human` 未检出 home 字段；二者 `grief` 均有 `Level.setBlockAndUpdate/destroyBlock` 调用（C 级）。
- 结论：两者必须按两个独立实体分别接入/配置，不能共用属性或元素。

### 5. confluence（候选(汇流)）关键线索
- 9 只全部在 `die` 中调用 `KillBoard.defeat`、在 `BaseMonster.tick` 中调用 `KillBoard.getGamePhase` → 当前按 D（世界进度/击杀板副作用）处理；候选标注 `候选(汇流)`。
- 多体/部件线索：`wall_of_flesh` → `WallOfFleshPart` + 字段 `wallParts`；`hill_of_flesh` → `HillOfFlesh$Part` + `parts`；`skeletron` → `SkeletronHand` + `handHealth`；`eater_of_worlds` → `BossWormPart` + `segmentHealths`。
- `eye_of_cthulhu` / `brain_of_cthulhu` / `king_slime` / `queen_bee` / `deerclops` 未检出专属 Part 类，但仍有 `KillBoard.defeat` → D；`deerclops` 含 `DATA_FAR_INVULNERABLE` 等阶段陷阱。
- 困难模式相关：当前扫描的 grief 列未直接命中 `prepareHardmode` 字样（未检出 ≠ 不存在；可能位于未展开的关联类/事件/队伍逻辑中，需继续静态追踪或实机确认）。

### 6. 其它值得注意的单点
- `dog:devourer_head`：类 `DevourerHeadEntity`，引用 `DevourerSegmentEntity`（多体节链），`seizeTheSun -> ServerLevel.setDayTime`、`setWeather -> setWeatherParameters` 等世界副作用，D；贴图 `dog:textures/entity/devourer_of_gods.png`；那条 `DevourerHeadEntity` 也作为 Part 类被计入。
- `minecraft:ender_dragon`：`EnderDragonPart`、`EndDragonFight`/`DragonFight` 调用、阶段字段、`fightOrigin`，D；贴图 `minecraft:textures/entity/enderdragon/dragon.png`。
- `fdbosses` 三只属性来自 `BossEntities.registerAttributes(EntityAttributeCreationEvent)` 事件块：`chesed` HP 10、`geburah` HP 20、`malkuth` HP 20（ARMOR/ATTACK 未显式声明）；分级分别为 C/C/B（`chesed`/`geburah` 有 `tickTeleportHome`）。
- `fdbosses` attribution 低血量（10/20）是静态字节码常量原样记录，不按「Boss 应该很多血」猜测；若运行期另有阶段放大，属于未读到的运行期逻辑。
- 原版 4 只：`elder_guardian` C（无 grief 命中，判定来自其余信号）；`warden` C（`isDiggingOrEmerging` / 休眠相关）；`wither` C（`explode`/`destroyBlock`）；`ender_dragon` D。

## 四、贴图现状（当前 CSV vs 已打补丁未重跑）
- 当前 61 行中 60 行有贴图路径，1 行 `待核`：`thedecay:mirror_of_rancor`（`MirrorRenderer.getTextureLocation` 按 `isButterfly()` 在 `mirror_butterfly.png` / `mirror_cocoon.png` 间切换，静态不确定 → `待核`，notes/evidence 已记候选）。
- **当前 CSV 遗留 5 条旧版错配（scan.py 已打补丁，待重跑生效）**：
  - `cataclysm:maledictus`：当前 `maledictus_ghost.png` → 应为 `maledictus_armor.png`（该实体唯一渲染器常量主贴图）。
  - `confluence:king_slime`：当前 `entity/model/crown_of_king_slime.png` → 应回到 `entity/slime/slime_blue.png`（排除 `model/` 目录后由渲染器常量命中）。
  - `twilightforest:lich`：当前 `entity/banner/lich.png` → 应为 `entity/twilightlich64.png`。
  - `twilightforest:minoshroom`：当前 `entity/banner/minoshroom.png` → 应为 `entity/minoshroomtaur.png`。
  - `twilightforest:ur_ghast`：当前 `entity/banner/ur_ghast.png` → 应为 `entity/towerboss.png`。

## 五、下一步（待执行）
1. ✅ 已完成：重跑 `scan.py` 刷新全部输出；5 条贴图已修正；`excluded_hits=0`、`errors=0`、行数 61/74。
2. ✅ 已完成：连续两次运行 CSV 字节一致（compat `3b2348e5…` / elements `10f88648…`）。
3. ✅ 已完成：本文件结论已与最终 CSV/AUDIT 对齐。

> 仍保留的静态「待核」项：confluence 9 只原生属性；eternal_starlight 3 只 HP/ARMOR（`ESConfig` 运行期）；`thedecay:mirror_of_rancor` 条件贴图；其余静态不可达字段见 `unresolved.md`。

## 六、当前交付物与状态表
| 文件 | 状态 | 说明 |
| --- | --- | --- |
| `scan.py` | 已写入，含最后一版贴图补丁（未重跑） | 标准库 + javap，支持 `--instance-root/--repo-root/--output-dir/--vanilla-jar` |
| `phantom_compat.csv` | 最近成功运行产物（61 行） | 5 条贴图待重跑修正；其余列已可用 |
| `phantom_elements.csv` | 最近成功运行产物（74 行） | 47 attacker 已配置 / 27 未配置；12 只 hp 待核 |
| `inputs.json` | 最近成功运行产物（47 文件指纹） | 重跑会刷新时间戳 |
| `unresolved.md` | 最近成功运行产物 | 记录解析异常=无、待核清单、mossy/overgrown、confluence 说明 |
| `AUDIT.md` | 最近成功运行产物 | 含重跑命令、守恒核对、分级统计、10 锚点、已做/未做 |
| `DS-5-调查进展.md` | 本文件（人工留痕） | 记录当前调查事实与卡点 |
