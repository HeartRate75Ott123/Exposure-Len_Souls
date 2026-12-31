# DS-2 · 全整合包 Boss 与结构/群系数据库施工书

执行前请先读 [DS-0 总纲与审计留痕规范](DS-0-总纲与审计留痕规范.md) 及 [首领清单](../首领清单.md)。

- **输出目录**：`E:/volans/Documents/GitHub/lensouls/lensouls-template-1.21.1/docs/审计留痕/DS-2-Boss与结构数据库/`
- **目标**：升级现有首领清单为可重跑的「整合包 Boss 兼容进度表」，并建立全模组「结构 / 结构集 / 群系」总表，供后续「一切唯心」结构分级直接复用。

## 1. 扫描范围（严格只读）

### A. 镜魂主仓库现状（逐项核对 5 张平行硬编码表）
1. 唯一事实源：`src/main/resources/data/lensouls/boss_entities/bosses.json`（注意：汇流精简刚将 8 条 `terra_entity:*` 替换为 17 个 `confluence:*`，一律按实时文件读取）
2. 平行表 1：`src/main/java/com/plumejade/lensouls/boss/BossTierLoader.java`
3. 平行表 2：`src/main/java/com/plumejade/lensouls/boss/BossToughnessAttributes.java`
4. 平行表 3：`src/main/java/com/plumejade/lensouls/Config.java`（`TOUGHNESS_BLACKLIST`、`TOUGHNESS_WHITELIST`、`TOUGHNESS_HITS_OVERRIDES`）
5. 平行表 4：`src/main/java/com/plumejade/lensouls/integration/PhotographEffectRegistry.java`（及 `PhotoSpecialEffects.java` 引用）
6. 平行表 5：`src/main/java/com/plumejade/lensouls/entity/BossPhantomType.java`
7. 元素配置：`src/main/resources/data/lensouls/entity_weakness/` 与 `src/main/resources/data/lensouls/attacker_element/`

### B. 整合包实例（`E:/programs/PCL2/.minecraft/versions/【摄影奇境】Photo Wanderer`）
1. **全部 238 个 `mods/*.jar`**：
   - Boss 候选发现（**多源交叉，禁止只靠单一来源**）：
     - 实体标签：`data/*/tags/entity_type/*boss*.json`、`data/*/tags/entity_types/*boss*.json`（含 `c:bosses`、`forge:bosses`）
     - `ServerBossEvent` / `BossEvent` 字节码信号（可用 `javap` 或扫描 class 常量池字符串 `ServerBossEvent` / `BossInfoServer`；明确标注仅为静态候选线索，最终以实际类为准）
     - 实体战利品表：`data/*/loot_table/entities/*.json`（及 1.20 旧名 `loot_tables` 兜底检查）
     - 专属音乐：`assets/*/sounds.json` 中含 `music` / `boss` / 实体名的条目
     - 语言文件：`assets/*/lang/zh_cn.json`（及 `en_us.json`）中的 `entity.<modid>.<name>`
   - **重点核查新增模组**：`DwarfsTyranny`、`ConfluenceOtherworld`、`The Sift`、`RadiationZoneReborn`、`CultOfAzazel`、`WrathOfPaimon`、`DeeperAndDarker`、`HarshEncounters`、`BlackeysBossBattle`、`DevourerOfGods`，以及既有 Boss 模组（`cataclysm`、`legendary_monsters`、`twilightforest`、`eternal_starlight`、`block_factorys_bosses` 等）。
   - 世界生成资源：
     - `data/*/worldgen/structure/*.json`
     - `data/*/worldgen/structure_set/*.json`（重点提取 `placement.type`、`spacing`、`separation`、`exclusion_zone.other_set`、`exclusion_zone.chunk_count`、全部成员及 `weight` 总和）
     - `data/*/worldgen/biome/*.json`
     - `data/*/tags/worldgen/structure/*.json`（用于核对排斥标签展开）
2. **汇流精简数据包**：
   - `global_packs/required_data/confluence_slimming/`（核对哪些 `structure_set` 保留/置空，哪些群系修改器改为 `neoforge:none` 或保留）
3. **FTB 任务书**：
   - `config/ftbquests/quests/chapters/*.snbt`（当前 20 个章节），检查是否有提及实体 ID（击杀任务、观察任务、拍照任务或文本描述）。
4. **Champions 配置交叉参照**：
   - `config/champions-entities.toml`（仅标注是否出现在冠军配置中，深度异常诊断交 `DS-3`）。

## 2. 输出文件与精确列名

输出目录：`docs/审计留痕/DS-2-Boss与结构数据库/`

除 `scan.py`、`inputs.json`、`unresolved.md`、`AUDIT.md` 外，必须产出以下 4 张 CSV（UTF-8-SIG）：

### ① `bosses.csv`
固定列顺序：
`entity_id,zh_cn_name,mod_id,source_jar,in_bosses_json,boss_tier,toughness_override,config_filter_state,has_photo_effect,has_phantom_type,has_element_weakness,has_attacker_element,has_ftb_quest,ftb_quest_refs,loot_table_path,native_hp_static,native_armor_static,summon_method,linked_structures,linked_dimensions,multi_phase_or_multipart,bossbar_detected,can_photo_static,repeatable_summon,has_dedicated_music,confluence_candidate,evidence_source,notes`

规则：
- `native_hp_static`、`native_armor_static`、`summon_method`、`multi_phase_or_multipart`、`can_photo_static`、`repeatable_summon` 若静态数据/代码无法直接读出，一律填 **`待核`**，禁止凭记忆填经验血量。
- `in_bosses_json` 等布尔字段填 `true` / `false`；`boss_tier` 缺省填 `0(缺省)`；`config_filter_state` 区分 `默认(按HP>=200)` / `白名单` / `黑名单`。
- `confluence_candidate`：命名空间为 `confluence` / `terra_entity` 的填 `候选(汇流)`，否则留空。

### ② `structures.csv`
`structure_id,mod_id,source_jar,structure_type,biomes_ref,step,terrain_adaptation,confluence_slim_state,evidence_source,notes`

### ③ `structure_sets.csv`
`structure_set_id,mod_id,source_jar,placement_type,spacing,separation,exclusion_zone_other_set,exclusion_zone_chunk_count,member_structures,member_count,total_weight,confluence_slim_state,evidence_source,notes`

### ④ `biomes.csv`
`biome_id,mod_id,source_jar,confluence_slim_state,evidence_source,notes`

## 3. `AUDIT.md` 必含专项统计
- `bosses.json` 现有条目数 + 与 5 张平行硬编码表的逐表覆盖率矩阵（例如：`BossTierLoader` 覆盖 X/Y，`PhotographEffectRegistry` 覆盖 X/Y，缺漏名单）。
- 新增模组（`DwarfsTyranny` 等 10 个）各自发现了多少 Boss 候选、多少结构、多少群系。
- 汇流 `confluence_slimming` 中保留 vs 置空结构集计数对账。
- 10 条人工抽检锚点：至少包含 1 个汇流 Boss、1 个已全表登记 Boss（如 `cataclysm:ignis`）、1 个漏登记平行表的 Boss、1 个新增模组 Boss、1 个含 `exclusion_zone` 的结构集（例如灾变 `burning_arena` 对应结构集）。
