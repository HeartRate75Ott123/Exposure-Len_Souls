# DS-3 · Champions N1 只读诊断与历史报错大扫除施工书

执行前请先读 [DS-0 总纲与审计留痕规范](DS-0-总纲与审计留痕规范.md) 及 [武器套装与生物数值·施工指南](../武器套装与生物数值·施工指南.md) 第 5 节（N1）。

- **输出目录**：`E:/volans/Documents/GitHub/lensouls/lensouls-template-1.21.1/docs/审计留痕/DS-3-冠军N1与历史报错审计/`
- **目标**：严格只读，做一次系统性静态体检，把 Champions N1 异常、日志报错/配方解析失败、FTB 失效引用、全模组按键冲突全部归类立账，供后期审计后再批量修复。**本轮不改任何游戏文件、配置、脚本或任务书**。

## 1. 扫描范围（严格只读）

1. **Champions 配置与全包引用**：
   - `config/champions-entities.toml`（基线约 224 条，已知存在约 42 条 `minTier > maxTier` 倒置，包括 `cataclysm:ignis` 的 4 与 3）
   - `config/champions-common.toml`、`config/champions-server.toml`、`config/champions-ranks.toml`
   - 全包对 `champions:` 的引用扫描：`config/ftbquests/`、`kubejs/`、`global_packs/`、`datapacks/`（已知章节 `3f8afc959ba37b48` 任务 `571DCF6A6B17D809` 涉及 `champions:champion_egg`，务必复核）
   - 交叉比对全部 238 JAR 中静态可见的 `entity_type` 注册线索（如 `data/*/loot_table/entities/*`、`lang` 键 `entity.<ns>.<path>`、`bosses.json`），标记疑似失效/已删模组 ID，并**统一注明「待运行时注册表复验」**（因为静态 lang/loot 不能替代运行时 `BuiltInRegistries.ENTITY_TYPE`）。
2. **启动日志报错归档**：
   - `logs/latest.log`（当前基线约 4957 行、505 条错误/解析类行；注意记录文件 `mtime` 和 `inputs.json` SHA-256）
   - 如存在历史 `debug.log` 或 `crash-reports/`，仅在 `AUDIT.md` 简要注明文件名与时间，主分析以 `logs/latest.log` 为准。
   - **必须归类的 7 大类别**（严格使用以下枚举值）：
     1. `明确失效的旧 ID`
     2. `已删除模组残留`
     3. `配方格式错误`
     4. `重复配方`
     5. `无效任务引用`
     6. `第三方模组自身问题`
     7. `不影响运行的警告`
   - 重点核查已观测线索：农夫乐事/菠萝乐事/玉米乐事/森罗厨房配方错误、Dungeons Arise 进度加载失败、`ParticleStorm` 粒子定义失败（如 `exception_armorer` / `emx_re` / `tacz`）、`GeckoLib` 动画解析失败、`ModelManager` 模型加载失败、`PathPackResources: Invalid path ''`、`EntityIconLoader` 旧贴图提示、`Access transformer` 缺失提示。
3. **FTB 任务书失效引用核查**：
   - `config/ftbquests/quests/chapters/*.snbt`（20 章节）
   - `config/ftbquests/quests/reward_tables/*.snbt`
   - `config/ftbquests/quests/data.snbt`
   - 提取全部 `item` / `id` / `entity` / `structure` / `advancement` 引用，核查其命名空间是否仍在当前 `mods/`、`kubejs/startup_scripts/` 或 `minecraft` 中；区分「命名空间已删除」与「命名空间存在但具体路径待运行时注册表确认」。
4. **全模组按键冲突核查**：
   - `options.txt` 中全部 `key_*` 当前绑定
   - 核心战斗/交互模组（`lensouls`、`tacz`、`irons_artifice`、`confluence`、`DwarfsTyranny`、`bettercombat`、`explorerscompass`、`curios`、`sophisticatedbackpacks`、`ftbquests`、`ftbultimine`、`beyonddimensions`）在 `assets/*/lang/zh_cn.json` 或默认值中的按键名
   - 重点标出高频战斗冲突键：`R`、`G`、`Q`、`Tab`、`H`、`V`、`C`、`X`、`Z`、`B`、`K`、`Alt`、鼠标侧键等。

## 2. 输出文件与精确列名

输出目录：`docs/审计留痕/DS-3-冠军N1与历史报错审计/`

除 `scan.py`、`inputs.json`、`unresolved.md`、`AUDIT.md` 外，必须产出以下 4 张 CSV（UTF-8-SIG）：

### ① `champions_n1.csv`
`issue_type,entity_or_ref_id,min_tier,max_tier,source_file,location,static_mod_present,suggestion_note,evidence_source`
- `issue_type` 枚举：`TIER_INVERTED` / `DUPLICATE_ENTRY` / `POSSIBLE_MISSING_ENTITY` / `FTB_OR_SCRIPT_REF` / `CONFIG_NOTE`
- **禁止**对 `TIER_INVERTED` 擅自自动互换或写成「已修复」，`suggestion_note` 只客观陈述「上下限倒置，需人工决定是否互换或纳入镜魂接管」。

### ② `log_errors.csv`
`category,logger,error_signature,occurrence_count,first_timestamp,first_line_no,suspected_mod_or_file,sample_message,recommended_action,evidence_source`
- 同一错误模板去重聚合，`occurrence_count` 之和必须与 `AUDIT.md` 中原始命中行数对账。

### ③ `ftb_broken_refs.csv`
`chapter_or_table_file,quest_id,field_path,ref_type,target_id,namespace,namespace_loaded,status,evidence_source,notes`
- `status` 枚举：`MISSING_MOD_NAMESPACE` / `POSSIBLE_INVALID_ID` / `CONFLUENCE_CANDIDATE` / `NEEDS_RUNTIME_CHECK`

### ④ `keybind_conflicts.csv`
`physical_key,is_combat_priority,conflict_count,bound_keys,source_mods,current_options_values,notes,evidence_source`

## 3. `AUDIT.md` 必含专项统计
- Champions 统计：总条目数、倒置条目数、重复条目数、疑似未注册实体数、FTB/脚本引用数。
- 日志报错按 7 大类聚合计数表 + 原始错误行总数对账（确认没有漏行）。
- FTB 失效引用 Top 问题章节清单。
- 战斗高优先级键位（`R/G/Q/Tab/H` 等）冲突速览表（特别注明汇流精简已解绑的 12 项当前状态）。
- 10 条人工抽检锚点（必须含 `cataclysm:ignis` 倒置项、`champions:champion_egg` 引用项、1 条配方报错、1 条 ParticleStorm 报错、1 条按键冲突）。
