# DS-7 · 全武器真实面板与核心数值常数审计施工书

> 开工前必须先完整阅读 [DS-0-总纲与审计留痕规范.md](./DS-0-总纲与审计留痕规范.md)。本任务为**严格只读**静态审计与建表任务，不改任何模组源码、数据文件或整合包实例文件。

## 0. 任务背景与基线

| 项目 | 现行值 |
| --- | --- |
| 任务编号 | `DS-7` |
| 镜魂现行部署版本 | `lensouls-1.8.393.jar`（已核对 `gradle.properties:35` `mod_version=1.8.393`） |
| 整合包实例根目录 | `E:/programs/PCL2/.minecraft/versions/【摄影奇境】Photo Wanderer` |
| 镜魂主仓库根目录 | `E:/volans/Documents/GitHub/lensouls/lensouls-template-1.21.1` |
| 参考输入基表（武器） | `docs/数值模型/weapons_master.csv`（共 `495` 行：`mod: 247` / `tacz: 232` / `minecraft: 16`） |
| 参考输入基表（防具） | `docs/数值模型/armors_master.csv`（共 `222` 行） |
| 唯一允许写入目录 | `E:/volans/Documents/GitHub/lensouls/lensouls-template-1.21.1/docs/审计留痕/DS-7-武器面板与数值公式审计/` |

**要解决的两处数据缺口**：
1. `weapons_master.csv` 当前只有名义系数（`white_board_nominal` `0.9–1.1`），缺少各把武器与防具的真实静态面板（伤害、弹丸数、射速/攻速、弹匣、换弹、破甲/穿甲、暴击/爆头倍率、护甲/韧性/击退抗性及 `config/`、`kubejs/` 覆写）。
2. 镜魂仓库内部分核心战斗公式与常数仍分散在 Java 类中（`K_A/K_T`、元素活性曲线、73 只借体角色/阶级倍率、旧弹幕倍率、流派与软上限常数等），需要拉出完整行号级清册，便于后续统筹平衡与评估外部化优先级。

**前置关系**：本任务在 `DS-1` 与 `DS-5` 基础上补全真实静态数值，不重做 `DS-1` 登记筛选；`weapons_master.csv` 的 `495` 行与 `armors_master.csv` 的 `222` 行就是本次的精确覆盖分母。

---

## 1. 扫描白名单与数据源

### 1.1 TaCZ 枪包与近战扩展（精确覆盖 `232` 行：`原枪包 227` + `原枪包(index/melee) 5`）

实例 `tacz/` 目录下现行 7 个源：
- `tacz/tacz_default_gun/`（目录）
- `tacz/[NPGP3.2]Release-universal.zip`
- `tacz/cataclysm_guns_1.0-universal.zip`
- `tacz/Cyber Armorer-1.1.5_for114-universal.zip`
- `tacz/ExceptionArmorer-EA16-v1.0.23-PhotoWanderer.zip`
- `tacz/T.R.O.L-The Roar Of Loong V4-universal.zip`
- `tacz/Tacz1.2.0-EMXRE-Refactor-Gunspack-v1.0.0-universal.zip`

实例 `tacz-converted/` 目录下另有 5 个转换包 zip（`NPGP3.2`、`cataclysm_guns`、`Cyber Armorer`、`T.R.O.L`、`EMXRE`）。

提取规则：
- 按 `weapons_master.csv` 的 `source_file` 定位对应 `index/guns/*.json` 或 `index/melee/*.json`（注意 `trol:jc`、`trol:jc2`、`trol:katana_k1`、`trol:katana_k1s`、`trol:katana_k1x` 位于 `index/melee/`），再经其 `data` 字段追踪到 `data/<ns>/data/guns/*_data.json` 或 `data/<ns>/data/melee/*_data.json`。
- 若存在 `compat_1_21_1` 覆写层或 `tacz-converted/` 同名 zip 中**mtime 更新或存在对应转换数据**，必须比对两层数值差异：有差异时以实际生效层为准并在 `notes` 记明原值与覆写来源，同时登记进 `unresolved.md`（若无法静态判定哪层生效，填入主包值并标 `待核`）。
- JSON 解析必须兼容 UTF-8 BOM（`utf-8-sig`）及 TaCZ 常见的 `//` 行注释、`/* */` 块注释，且**不得误删字符串字面量内的 `//`**。
- 关键提取字段（视 JSON 实际结构按路径记录）：
  - `bullet.damage`、`bullet.bullet_amount`（默认 `1`）、`bullet.extra_damage.armor_ignore`、`bullet.extra_damage.head_shot_multiplier`、`bullet.extra_damage.damage_adjust`（若含距离衰减，摘要写入 `notes`）
  - `rpm`（折算 `rate_per_sec = rpm / 60`）、`fire_mode`、`burst_data`
  - `ammo_amount`、`reload.feed.empty`、`reload.feed.tactical`、`reload.cooldown.empty`、`reload.cooldown.tactical`
  - 近战/弓箭/多形态武器：提取 `melee` 伤害/冷却/距离或 `draw`/蓄力字段；若伤害逻辑写在 Lua 脚本中，**不得猜测或粘贴脚本正文**，数值列填 `待核` 并在 `notes` 与 `unresolved.md` 标明脚本路径。
- **付费资源红线（`ExceptionArmorer-EA16-v1.0.23-PhotoWanderer.zip`）**：仅允许输出武器 ID、文件路径、字节数、SHA-256、计数与纯数值面板字段。严禁把 Lua 脚本、模型 JSON、贴图、音频正文粘贴进脚本注释、CSV、`unresolved.md` 或 `AUDIT.md`。

### 1.2 模组武器（精确覆盖 `247` 行）

仅扫描 `weapons_master.csv` 中 `source_system == "mod"` 的 `source_file` 字段所指向的 JAR，以及实例 `config/*.toml`、`kubejs/` 中涉及这些 `weapon_id` 或命名空间的覆写脚本/配置。

主要命名空间分布参考：`eternal_starlight`（61）、`legendary_monsters`（29）、`cataclysm`（22）、`l2archery`（19）、`thedecay`（18）、`radiation_zone_reborn`（17）、`twilightforest`（16）、`l2complements`（10）、`block_factorys_bosses`（9）、`irons_artifice`（7）、`confluence`（5）、`kaleidoscope_cookery`（5）、`deeperdarker`（4）、`dwarfs_tyranny`（4）、`kaleidoscope_twilight`（4）、`lensouls`（4）、`harsh_encounters`（3）、`archaion`（2）、`netherman`（2）、`simple_enhancement`（2）、`the_sift`（2）、`lrtactical`（1）、`quark`（1）。

提取方式（按优先级）：
1. **JAR 内数据包 JSON**（例如 `data/<ns>/...` 中的弓/武器参数定义）与 `config/*.toml` / `kubejs/` 覆写；
2. **`javap -p -c -cp <jar> <class>`** 读取物品构造器与 `createAttributes` / `ItemAttributeModifiers` / `Tiers` / `ArmorMaterials` 常量（注意：运行时以实例 `mods/` 内 JAR 为准，如灾变运行时为 `3.33` 而编译库可能是 `3.32`，**必须读实例 `mods/` 下实际部署的 JAR**）；
3. 重点关照特殊类型：
   - `irons_artifice`（7 把枪械）：伤害、装填、弹丸、射速或属性修饰符；
   - `l2archery`（19 把弓）：基础伤害、拉弓时间（`pull_time` / `speed`）、矢速/倍率、特殊箭效果；
   - 近战/多段特效武器（`cataclysm`、`eternal_starlight`、`legendary_monsters`、`thedecay` 等）：区分「属性面板单次攻击伤害」与「技能/特效附加伤害」，特效简述写入 `special_mechanic_summary`，不可静态求值的运行期公式填 `待核`。
4. **严禁凭武器名/翻译名/阶位推测白板值**；反编译字节码若走动态公式、外部表未命中或找不到注册项，一律填 `待核` 并写入 `unresolved.md`。

### 1.3 原版武器（精确覆盖 `16` 行）

`weapons_master.csv` 中 `source_system == "minecraft"` 的 16 把原版武器，按 Minecraft `1.21.1` 精确静态数值填报（如剑/斧/三叉戟/锤/弓/弩的攻速、单次伤害、蓄力时间、装填时间等），`evidence_source` 注明对应类/字段或 MC `1.21.1` 标准表（可结合实例/客户端 JAR 中 `net.minecraft.world.item.*` `javap` 核对）。

### 1.4 整合包防具（精确覆盖 `222` 行）

基于 `armors_master.csv` 全量 `222` 行，读取各行 `source_mod` 对应实例 `mods/` JAR（及 `minecraft` 原版材质表）与 `config/*.toml`、`kubejs/` 覆写，提取：
- `armor_value`（护甲值）
- `toughness_value`（护甲韧性）
- `kb_resist_value`（击退抗性）
- `set_or_special_effect`（套装/被动简述，纯静态可见部分）
- 若材质参数来自 `javap` `ArmorMaterials` 或动态覆写，注明精确类与方法；静态无法确认填 `待核`。

### 1.5 镜魂核心战斗公式与数值常数（主仓库 `1.8.393`）

必须逐文件扫描以下 **18 个 Java 文件 + 2 个 JSON 数据文件**，列出所有硬编码常数、倍率、阈值、软上限、公式表达式及其精确行号：

Java 文件（相对 `lensouls-template-1.21.1/`）：
1. `src/main/java/com/plumejade/lensouls/damage/DualDefenseHandler.java`
2. `src/main/java/com/plumejade/lensouls/damage/ElementDamage.java`
3. `src/main/java/com/plumejade/lensouls/damage/DamageHandler.java`
4. `src/main/java/com/plumejade/lensouls/handler/SuppressHandler.java`
5. `src/main/java/com/plumejade/lensouls/boss/MistHealSoftCapHandler.java`
6. `src/main/java/com/plumejade/lensouls/combat/EntityStatScaler.java`
7. `src/main/java/com/plumejade/lensouls/combat/TierSuppressionHandler.java`
8. `src/main/java/com/plumejade/lensouls/integration/BossPhotoProjHelper.java`
9. `src/main/java/com/plumejade/lensouls/barrage/BarrageArchetypeExecutor.java`
10. `src/main/java/com/plumejade/lensouls/handler/SoulDotHandler.java`
11. `src/main/java/com/plumejade/lensouls/entity/PhantomDamageHandler.java`
12. `src/main/java/com/plumejade/lensouls/entity/BossPhantomType.java`
13. `src/main/java/com/plumejade/lensouls/combat/ronin/RoninSwordArtsHandler.java`
14. `src/main/java/com/plumejade/lensouls/combat/xuyushi/XuYuShiHandler.java`
15. `src/main/java/com/plumejade/lensouls/item/DimensionalGunItem.java`
16. `src/main/java/com/plumejade/lensouls/reinforce/ReinforceHelper.java`
17. `src/main/java/com/plumejade/lensouls/integration/GytrinketPhotoHandler.java`
18. `src/main/java/com/plumejade/lensouls/Config.java`

JSON 文件（相对 `lensouls-template-1.21.1/`）：
19. `src/main/resources/data/lensouls/combat_tiers/stage_baselines.json`
20. `src/main/resources/data/lensouls/reinforcement/materials.json`

重点核查点：
- `DualDefenseHandler.java`：护甲/魔抗常数 `K_A`、`K_T`、减伤公式、下限/上限及 `phantom_inherit_pen` 等路径。
- `ElementDamage.java`：元素活性/增伤曲线、克制/弱点倍率、元素等级映射。
- `BossPhotoProjHelper.java`：19 条旧弹幕实际倍率、触发概率、ICD、精力消耗、反射分支（含 Cataclysm 3.33 兼容路径）。
- `PhantomDamageHandler.java` 与 `BossPhantomType.java`：73 只借体的 `role`/`tier` 伤害倍率、持续时间、冷却、面板继承（`PHANTOM_PANEL_RATIO`）与 `phase2_sync` 相关常数。
- `Config.java`：默认值与外部配置键名（只读登记，不修改）。
- `externalize_priority` 建议按 `P0`（直接影响全局 TTK/平衡统筹）/ `P1`（流派核心倍率）/ `P2`（次要或已外部化）标注。

---

## 2. 交付产物（严格遵循 DS-0 强制 5 件套）

全部写入：`E:/volans/Documents/GitHub/lensouls/lensouls-template-1.21.1/docs/审计留痕/DS-7-武器面板与数值公式审计/`

1. **`scan.py`**
   - 仅使用 Python 3 标准库（可调用系统 `javap`，失败须记录到 `unresolved.md` 而不得静默吞错）。
   - 支持命令行参数（或顶部明确常量）指定 `instance_root`、`repo_root`、`out_dir`。
   - 连续运行两次除 `inputs.json` 的 `scanned_at` 外其余文件字节一致。
   - 禁用 `try: ... except: pass`。

2. **`inputs.json`**
   - 完整列出所有参与扫描的文件（`weapons_master.csv`、`armors_master.csv`、全部 TaCZ 源与 `tacz-converted/` 包、命中的 `mods/*.jar`、相关 `config/*.toml`/`kubejs/`、上述 18 个 Java + 2 个 JSON 文件），每项含 `rel_path`、`size_bytes`、`sha256`、`mtime_iso`。禁止用「共 N 个文件」省略。

3. **3 张 UTF-8-SIG 结构化 CSV（统一 LF 或 CRLF，不混用）**

   - **`weapons_real_stats.csv`**（**精确 `495` 行**，按 `weapon_id` 字典序排序）
     表头：
     `weapon_id,name_zh,source_system,namespace,faction,weapon_type,stage,element,element_level,single_hit_damage,pellet_count,rate_per_sec,rpm_or_swing_speed,mag_size,reload_sec,armor_ignore_or_pen,crit_or_headshot_mult,burst_dps_static,sustained_dps_static,special_mechanic_summary,config_or_kjs_override,confluence_candidate,evidence_source,notes`
     DPS 计算口径（写进脚本注释与 `AUDIT.md`）：
     - 若数值齐全：
       - 枪械/弹匣类：`burst_dps_static = single_hit_damage * pellet_count * rate_per_sec`；`sustained_dps_static = (single_hit_damage * pellet_count * mag_size) / (mag_size / rate_per_sec + reload_sec)`（当 `mag_size > 0` 且 `rate_per_sec > 0` 且 `reload_sec >= 0`）；
       - 近战/弓箭无弹匣类：`burst_dps_static = sustained_dps_static = single_hit_damage * pellet_count * rate_per_sec`。
     - 缺任一必填数值时，对应 DPS 列填 `待核`，不得用 0 或估算值硬填。
     - `confluence` / `terra_curio` 相关条目在 `confluence_candidate` 填 `候选(汇流)`，其余留空。

   - **`armors_real_stats.csv`**（**精确 `222` 行**，按 `item_id` 字典序排序）
     表头：
     `item_id,name_zh,namespace,armor_slot,stage,element,element_level,armor_value,toughness_value,kb_resist_value,set_or_special_effect,config_or_kjs_override,confluence_candidate,evidence_source,notes`
     - `confluence` 相关条目在 `confluence_candidate` 填 `候选(汇流)`，其余留空。

   - **`combat_formulas_audit.csv`**（按 `system,file_path,line_no` 稳定排序）
     表头：
     `system,file_path,line_no,constant_or_formula,current_value,storage_layer,affected_archetypes,externalize_priority,evidence_source,notes`
     - `storage_layer` 统一取：`java_hardcoded` / `config_default` / `json_data`。

4. **`unresolved.md`**
   - 分类列出：TaCZ Lua 动态伤害武器、`tacz/` 与 `tacz-converted/` 差异项、`javap` 未能静态还原的模组武器/防具、解析异常或缺少字段的条目、以及具体报错信息。

5. **`AUDIT.md`**（一页纸交接验收单，必须包含以下 5 节）
   1. **重跑命令与预期退出码**（完整 PowerShell 命令）。
   2. **总数守恒核对**：
      - 武器：`495` = `mod 247` + `tacz 232` + `minecraft 16` = 完整提取数 + 部分待核数 + 全待核数（严禁丢行或增行）；
      - 防具：`222` = 完整提取数 + 部分待核数 + 全待核数；
      - 核心公式：扫描文件 `20` 个（18 Java + 2 JSON），汇总提取常数/公式条数及各 `storage_layer` 分布；
      - 分阶段（`S0`–`S5`）真实静态 DPS 分布摘要（中位数、P25/P75、最小/最大值）与明显离群条目。
   3. **10 条人工抽检锚点**（必须全部给出目标字段值 + 原文件精确路径/字段或行号，方便 3 分钟反查）：
      1. TaCZ 默认枪包：`tacz:aa12`
      2. 付费枪包 Exception Armorer（只写数值/路径/哈希，严禁脚本正文）：`exception_armorer:arc_maul`（或 `exception_armorer:tactical_bow`）
      3. T.R.O.L 弓：`trol:compound_bow`（另在 `unresolved.md` 说明 5 把 `index/melee` 的解析状态）
      4. 灾变近战（运行时 3.33 JAR）：`cataclysm:ancient_spear`
      5. 永恒星光：`eternal_starlight:amaramber_axe`
      6. 传奇怪物：`legendary_monsters:axe_of_lightning`
      7. L2Archery 弓：`l2archery:eagle_bow`
      8. Iron's Artifice 枪械：`irons_artifice:arquebus`
      9. 汇流来世候选（须标 `候选(汇流)`）：`confluence:bee_keeper`
      10. 镜魂核心公式常数：`DualDefenseHandler.java` 中的护甲/魔抗常数 `K_A` 或 `K_T`（附精确行号与表达式）
   4. **已知静态局限**：明确标注未计算游戏内附魔/药水/饰品/照片词条/弹道散布/距离衰减/护甲动态交互/Lua 脚本运行期分支等局限。
   5. **已做 / 未做清单**：如实汇报，不得把静态扫描写成实机验证通过。

---

## 3. 明确排除与红线

- 严格遵守 `DS-0` 全部 7 条红线。
- 禁止读取、检索或参考 `E:/volans/Documents/GitHub/lensouls/.dsh-meow/memory.db`。
- 禁止把 Exception Armorer 的 Lua、模型、贴图、音频正文写入任何输出文件。
- 禁止修改 `weapons_master.csv`、`armors_master.csv` 或 `docs/数值模型/` 下任何现有文件。
- 禁止修改任何 Java、JSON、TOML、KubeJS、`gradle.properties` 或实例 `mods/` / `tacz/` 文件；禁止运行 Gradle 构建。
- 禁止 `git commit`、`git push`、`git checkout --`、`git reset --hard`。
- PowerShell 访问含 `[` / `]` 的路径必须使用 `-LiteralPath`。
- `confluence` / `terra_curio` 条目一律标 `候选(汇流)`。
- 静态无法确认的数值一律填 `待核`，不得猜测。
- 文案平实陈述，禁用夸张形容词；阈值使用符号写法（如 `mag_size > 0`）；「一次命中」写作「单次」。
