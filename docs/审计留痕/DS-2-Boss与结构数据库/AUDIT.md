# DS-2 Boss 与结构数据库 · 审计说明（AUDIT）

- 生成日期：2026-12-31
- 执行方式：只读静态扫描（未修改任何游戏代码、配置、数据包或实例文件；未读取 `.dsh-meow/memory.db`；未 commit/push）
- 产物目录：`docs/审计留痕/DS-2-Boss与结构数据库/`
- 扫描器：`scan.py`（Python 3.14，仅标准库）

> 说明：派工书里点名的 `docs/DS派工/DS-0-总纲与审计留痕规范.md`、`docs/DS派工/DS-2-全整合包Boss与结构群系数据库施工书.md` 在工作区与 `E:\volans\Documents` 下均未找到（见 `unresolved.md`），本目录按任务消息里给出的五件套要求执行。

## 一、交付清单（五件套）

| 文件 | 内容 |
|---|---|
| `scan.py` | 只读扫描器，一条命令重跑生成全部产物 |
| `inputs.json` | 684 个输入文件的路径、大小、SHA-256（238 个 mod jar、306 个实例数据包文件、35 个 FTB 任务文件、3 个配置、93 个镜魂数据包文件、9 个镜魂源码文件） |
| `bosses.csv` | 230 行 Boss 兼容进度表（已安装模组 105 行、未安装模组 125 行） |
| `structures.csv` | 257 行结构总表（所属模组、结构类型、维度、群系选择器、所属结构集、放置类型、间距/间隔/盐、排斥规则、汇流精简状态） |
| `structure_sets.csv` | 159 行结构集总表（最终定义 + 原始定义、放置参数、排斥规则、汇流精简置空/保留状态） |
| `biomes.csv` | 216 行群系总表（所属模组、维度、包含该群系的全部群系标签、降水/温度、汇流精简特征修饰保留/置空状态） |
| `unresolved.md` | 待核项、口径限制、发现的数据漂移 |
| `AUDIT.md` | 本文件：重跑命令、覆盖率统计、10 条抽检锚点、已做/未做清单 |

CSV 为 UTF-8 with BOM（Excel 可直接打开），每行都带 `evidence_source`（源码行号 / jar 内路径 / 数据包路径 / 标签名）；静态拿不到的值写「待核」。

## 二、重跑命令

在 PowerShell 7 中执行（只写本目录，不碰实例）：

```powershell
python 'E:\volans\Documents\GitHub\lensouls\lensouls-template-1.21.1\docs\审计留痕\DS-2-Boss与结构数据库\scan.py'
```

- 需要 Python 3.10+（本机 3.14.5）。脚本无第三方依赖。
- 扫描根路径写死在 `scan.py` 顶部（`INSTANCE` / `REPO` / `OUT`）；实例或仓库搬家时改这三行即可。
- 已验证两次连续运行生成的 4 个 CSV 字节一致（确定性输出）。`inputs.json` 的 `generated_at` 为运行时刻，其余内容确定性。
- 实测耗时约 20–30 秒（主要是 238 个 jar 的 SHA-256 与 class 扫描）。

## 三、Boss 表口径

### 3.1 Boss 宇宙（哪些实体算 Boss）

取以下机器可读来源的并集（`sources` 列逐项标注）：

| 来源 key | 说明 |
|---|---|
| `bosses_json` | 镜魂唯一事实源 `data/lensouls/boss_entities/bosses.json`（195 条） |
| `boss_tier` | `boss/BossTierLoader` 硬编码表（29 条） |
| `toughness_attrs` | `boss/BossToughnessAttributes` 硬编码表（29 条） |
| `phantom_enum` | `entity/BossPhantomType` 枚举（13 条） |
| `ftb_quest_kill` | `config/ftbquests/quests/chapters/*.snbt` 的 kill 任务（33 个实体） |
| `boss_tag` | jar 内 `data/*/tags/entity_type/*boss*.json`（含 `c:bosses`、`twilightforest:bosses`、`neoforge:bosses`、`block_factorys_bosses:bf_boss`、`fieldguide:bosses`），已展开 `#` 引用（52 条） |
| `boss_checklist` | `boss_checklist` jar 的 `assets/boss_checklist/bosses.json` + `server_bosses_ids.json`，仅保留已安装命名空间且实体可验证的条目 |
| `plume_summoner` / `plumestweaks` | 同两个 jar 的 Boss 名单，过滤口径同上 |
| `defeated_log` | 实例 `.boss_checklist_data/*/defeated_bosses.json`（10 条） |
| `class_bossbar` | class 文件引用 `ServerBossEvent` 且类名可映射到 lang 实体名（补漏：无 boss 标签的模组，如 The Decay、Cult of Azazel、Wraith of Paimon、The Sift） |

不作为 Boss 身份来源、只作为列的：`PhotographEffectRegistry`（覆盖 264 个可拍摄实体，含大量非 Boss）、`entity_weakness` / `attacker_element`（覆盖普通怪物）、Config 黑白名单（是过滤面，不是身份）、实体掉落表路径、`loot_table/bosses/*`。

过滤规则：
- `boss_checklist` / `plume_summoner` / `plumestweaks` 三条外部名单，要求命名空间在 `[[mods]]` 段声明且实体在 lang/class 中可验证。
- `class_bossbar` 单独命中且同时出现在 Config 黑名单（默认或部署侧）的实体剔除（如 `dummmmmmy:target_dummy`）。

### 3.2 列说明

| 列 | 含义 |
|---|---|
| `mod_installed` | 命名空间是否出现在某个 jar 的 `[[mods]]` 段（`minecraft` 视为已安装） |
| `entity_verified` | `lang`（任意语言文件有 `entity.<ns>.<id>`）/ `class`（jar 内 `*Entity*.class` 含该注册名）/ `原版(无原版jar可验)` / `待核` |
| `bosses_json` | 是否在唯一事实源 `bosses.json` 中 |
| `boss_tier` | `BossTierLoader` 阶层；未登记显示 `0(无阶层)` |
| `toughness_override` | `BossToughnessAttributes` 的 `requiredHits/stunDurationTicks/invincibleTicks`；未登记显示 `无(走Config默认)` |
| `config_default_list` | `Config.java` 默认 `toughnessBlacklist` / `toughnessWhitelist` 命中 |
| `config_live_list` | 部署侧 `config/lensouls-common.toml` 的 `toughnessFilter` 实际命中 |
| `photo_effect` | `PhotographEffectRegistry` 注册情况（`add` 描述 / `potion` 常驻药水 / `infusion` 元素灌注） |
| `phantom_type` | `BossPhantomType` 枚举名 |
| `entity_weakness` | `photo_wanderer` 数据包 `entity_weakness/*.json` 的元素弱点倍率 |
| `attacker_element` | `photo_wanderer` 数据包 `attacker_element/*.json` 的元素与等级 |
| `ftb_quest_kill` | FTB 任务里击杀该实体的章节文件名 |
| `boss_tag` | 命中的实体类型标签 |
| `other_boss_lists` | 其它 Boss 名单命中（boss_checklist / plume_summoner / plumestweaks / class_bossbar） |
| `defeated_log` | 实例击败记录里是否出现 |
| `loot_table` | 匹配到的实体掉落表（`loot_table/entities/<id>.json`、`loot_tables/entities/<id>.json`、`loot_table/bosses/*`、镜魂仓内同名表）；未匹配显示「无」 |
| `boss_music` | 仅镜魂源码能静态确认的 3 个 BGM；其余「待核」 |
| `native_max_health` / `summon_method` | 模组原生数值与召唤方式：静态未解析，统一「待核」 |

## 四、5 张平行硬编码表覆盖率统计

总数：`bosses.csv` 230 行，其中已安装模组 105 行、未安装 125 行。

| # | 表 | 位置 | 表内条目 | 命中已安装 Boss（/105） | 命中全部行（/230） | 未命中已安装 Boss |
|---|---|---|---|---|---|---|
| 1 | 阶层表 | `boss/BossTierLoader.java` | 29 | 29 | 29 | 76 |
| 2 | 削韧属性表 | `boss/BossToughnessAttributes.java` | 29 | 29 | 29 | 76 |
| 3 | Config 黑白名单 | `Config.java` 默认值 / `config/lensouls-common.toml` 部署值 | 默认 13（黑名单 13、白名单 0）；部署 5（黑名单 5、白名单 0） | 13 / 5 | 13 / 5 | 92 / 100 |
| 4 | 照片效果注册表 | `integration/PhotographEffectRegistry.java` | 264 个实体（全量，非 Boss 专属） | 52 | 52 | 53 |
| 5 | 幻灵类型枚举 | `entity/BossPhantomType.java` | 13 | 13 | 13 | 92 |

补充覆盖（非五表，但属于 Boss 兼容面）：

| 数据面 | 命中已安装 Boss（/105） | 命中全部行（/230） |
|---|---|---|
| `bosses.json` 唯一事实源 | 70 | 195 |
| FTB 击杀任务 | 33 | 33 |
| Boss 实体标签 | 52 | 52 |
| 实体掉落表匹配 | 60 | 60 |
| 元素弱点数据包 | 55 | 63 |
| 攻击者元素数据包 | 48 | 52 |
| 专属音乐（镜魂 BGM） | 3 | 3 |
| 元素活性 `item_element_activity` | 0（该表按物品登记，不按实体；见 `unresolved.md`） | 0 |

**五表全空（阶层=0、无削韧覆盖、不在默认/部署黑白名单、无照片效果、无幻灵）的已安装 Boss：51 / 105。**

已安装 Boss 按模组分布：thedecay 21、confluence 19、legendary_monsters 13、twilightforest 9、cataclysm 8、archaion 7、block_factorys_bosses 5、eternal_starlight 4、lensouls 4、minecraft 4、fdbosses 3、netherman 2、radiation_zone_reborn 2、deeperdarker 1、dog 1、the_sift 1、wrathofpaimon 1。

## 五、结构 / 结构集 / 群系统计

- `structures.csv`：257 行。按模组：dungeons_arise 40、confluence 30、terralith 28、explorify 23、the_sift 21、twilightforest 21、thedecay 20、cataclysm 15、legendary_monsters 13、netherman 11、radiation_zone_reborn 9、eternal_starlight 8、其余 29。
  - 汇流精简：22 个结构因所属结构集被置空而不可自然放置；21 个结构没有任何结构集引用（不参与随机放置）；其余 214 个标「不涉及」。
  - 维度：overworld 148、nether 17、end 7、end|overworld 3、未判定 82（未判定原因见 `unresolved.md`）。
  - 放置类型：`minecraft:random_spread` 178、`thedecay:avoiding_random_spread` 18、`twilightforest:landmark_grid` 16、`cataclysm:cataclysm_random_spread` 13、`twilightforest:avoid_landmark_grid` 4、无结构集 21、其余 7。
- `structure_sets.csv`：159 行。汇流精简置空 21 个（`confluence:caves`、`desert_underground_cabins`、`enchanted_sword_shrine`、`glowing_mushroom_underground_cabins`、`heaven_islands`、`ice_thorn`、`ice_underground_cabins`、`jungle_shrine`、`jungle_underground_cabins`、`living_mahogany_tree`、`living_tree`、`mine_tunnels`、`nether_tower`、`oasis`、`obsidian_castle`、`obsidian_pillar`、`shimmer_lake`、`sky_village`、`small_living_mahogany_tree`、`spider_nest`、`underground_cabins`），其余 138 个标「不涉及」；其中 32 个结构集带排斥区（exclusion_zone）。
  - 被置空的结构集同时保留 `original_structures` / `original_structure_count`，后续「一切唯心」可直接复用原始成员与放置参数。
- `biomes.csv`：216 行。维度：overworld 135、end 8、nether 2、未判定 71。
  - 汇流精简（群系特征修饰）：部分保留 102、置空 2、不涉及 112。口径：`confluence_slimming` 中 `neoforge:none` 的覆盖文件不带 `biomes` 选择器，脚本回落到 jar 内原定义的 `biomes` 选择器，再展开群系标签计算归属。

## 六、10 条抽检锚点（均可按证据复核）

1. **`lensouls:twilight_harbinger`（漂移）**：不在 `bosses.json`（195 条里没有）；`ModEntities.java` / `JicangguiEntities` / `WenJingEntities` 均无该实体注册；但 `BossTierLoader.java:57` 给了阶层 4、`BossToughnessAttributes.java:32` 给了 `10/240/80`。行内 `bosses_json=no`、`entity_verified=待核`、`boss_tier=4`、`toughness_override=10/240/80`。
2. **`lensouls:level2_staff_boss`**：`bosses.json` 有；`BossTierLoader.java:47` 阶层 3；`BossToughnessAttributes.java:36` `10/200/60`；`PhotographEffectRegistry.java:403`；`ModEntities.java:62` 注册；`data/lensouls/loot_table/entities/level2_staff_boss.json`（jar 与仓库双份）；BGM `lensouls:level2_staff_bgm`（`Level2StaffBossBgmHandler`）。
3. **`cataclysm:ignis`**：`bosses.json` 有；`BossTierLoader.java:42` 阶层 3；`BossToughnessAttributes.java:50` `20/200/60`；`PhotographEffectRegistry.java:75`（描述+药水）；`BossPhantomType.java:30` 枚举 `IGNIS`；`c:bosses` 标签；FTB 章节 `39a3ef1816dd2d63.snbt`；灾变 jar 内 `data/cataclysm/loot_table/entities/ignis.json`；击败记录命中。
4. **`minecraft:wither`**：`bosses.json` 有；`BossTierLoader.java:39` 阶层 3；`BossToughnessAttributes.java:45` `10/200/60`；`Config.java:204` 默认黑名单命中，部署侧 `config/lensouls-common.toml` 的 `toughnessBlacklist` 也命中 → `config_live_list=blacklist`（按现行判定链黑名单覆盖，不触发韧性）。
5. **`block_factorys_bosses:kraken`**：`bosses.json` 有；命中 `block_factorys_bosses:bf_boss` 与 `c:bosses` 标签；`Config.java:204` 默认黑名单 + 部署黑名单命中；`PhotographEffectRegistry.java:387`；无阶层/无削韧覆盖（走默认）；jar 内 `data/block_factorys_bosses/loot_table/entities/kraken.json`。
6. **`confluence:king_slime`**：`bosses.json` 有、`c:bosses` 标签有；五表全空（阶层 0、无削韧覆盖、不在黑白名单、无照片效果、无幻灵）；实体掉落表未匹配（`loot_table=无`）；`entity_weakness` / `attacker_element` 无条目。
7. **`twilightforest:hydra`**：`bosses.json` 有；`c:bosses` + `twilightforest:bosses` 标签；`BossPhantomType.java:57` 枚举 `HYDRA`；`PhotographEffectRegistry.java:229`（描述+药水）；`Config.java:204` 默认黑名单命中但部署侧黑名单未命中（`config_live_list=无`）；FTB 章节 `39a3ef1816dd2d63.snbt`；jar 内 `loot_table/entities/hydra.json`。
8. **`confluence:caves` 结构集**：jar 原定义 2 个结构（`confluence:granite_cave`、`confluence:marble_cave`），放置 `minecraft:random_spread`，spacing 40 / separation 20，排斥 `minecraft:villages(chunk_count=8)`；`confluence_slimming` 覆盖为 `structures: []` → `slimming_status=置空`，`structure_count=0`，`original_structure_count=2`。
9. **`confluence:obsidian_castle` 结构**：类型 `minecraft:jigsaw`；所属结构集 `confluence:obsidian_castle`；放置 `minecraft:random_spread`，spacing 30 / separation 28，排斥 `confluence:nether_tower(chunk_count=5)`；结构集被精简置空 → 结构 `slimming_status=置空(所属结构集被精简置空)`。
10. **`terralith:alpine_grove` 群系**：维度 overworld；群系标签含 `c:is_overworld`、`c:is_mountain`、`c:is_cold` 等；汇流精简命中 3 个保留的特征修饰 + 14 个被置为 `neoforge:none` 的修饰 → `slimming_status=部分保留(保留3/置空14)`。对照 `confluence:the_corruption`：维度 overworld，`部分保留(保留1/置空8)`。

## 七、已做 / 未做

### 已做
- 只读扫描 238 个 `mods/*.jar`、`global_packs/`（306 个文件）、`config/champions-entities.toml`、`config/lensouls-common.toml`、`config/ftbquests/quests/`（35 个文件）、镜魂仓 `data/lensouls/`（93 个文件）与 5 张表源码（9 个文件），逐文件写入 `inputs.json` 的 SHA-256。
- 建立 Boss 宇宙并逐项核对 `bosses.json`、阶层表、削韧属性表、Config 默认/部署黑白名单、照片效果注册表、幻灵枚举、元素弱点/攻击者元素数据包、FTB 击杀任务、实体掉落表、Boss 标签、外部 Boss 名单、击败记录、镜魂 BGM。
- 建立结构 / 结构集 / 群系总表，解析群系标签嵌套、维度标签、结构集放置参数与排斥区、汇流精简覆盖（结构集置空、群系特征修饰保留/置空）。
- 两次重跑校验 CSV 字节一致。

### 未做（原因见 `unresolved.md`）
- 未解析模组原生数值（血量、伤害、阶段阈值等）与召唤方式：统一 `待核`。
- 未做模组自带 Boss 音乐到实体的映射（仅镜魂 3 个 BGM 有源码证据）。
- 未纳入原版 jar 的结构/群系/维度标签（扫描范围不含原版 jar），维度列有 82 个结构、71 个群系为「未判定」。
- 未解析 `item_element_activity` 到 Boss 实体（该表按物品登记）。
- 未读取 `.dsh-meow/memory.db`，未 commit/push。
- 派工书 `DS-0`、`DS-2` 两个 md 文件不存在，未能按原文规范执行。

## 八、发现的数据漂移（仅记录，未改任何文件）

1. `lensouls:twilight_harbinger`：两张硬编码表有登记，但 `bosses.json` 无、实体注册表无（见锚点 1）。
2. `bosses.json` 195 条中有 125 条对应命名空间未安装（多为上游模板遗留），已安装 Boss 只有 70 条在 `bosses.json` 里；35 个已安装 Boss 不在 `bosses.json`（thedecay 21、confluence 2、radiation_zone_reborn 2、netherman 2、dog 1、lensouls 1、eternal_starlight 1、legendary_monsters 1、the_sift 1、wrathofpaimon 1、twilightforest 1、minecraft:warden 1 等）。
3. 已安装 Boss 中 51/105 在五张平行表里完全空白（阶层 0、无削韧覆盖、无黑白名单、无照片效果、无幻灵）。
4. `Config.java` 默认黑名单 13 条，部署侧 `lensouls-common.toml` 只有 5 条命中 Boss 行（部署侧还包含 `dummmmmmy:target_dummy`、`gytrinket:*_construct`、`minecraft:player`、`minecraft:wolf` 等非 Boss 排除项），两处不一致属预期（NeoForge 不更新已存在配置默认值）。
5. `eternal_starlight:solar_creeper` 在 `c:bosses` 标签里，但语言文件与实体类均未验证到（`entity_verified=待核`）。
