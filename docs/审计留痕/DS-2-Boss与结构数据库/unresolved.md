# DS-2 待核项与口径限制（unresolved）

本文件记录静态扫描拿不到、或口径上无法由扫描器判定的项目。CSV 中对应的值统一写「待核」。

## 一、派工书缺失

- `docs/DS派工/DS-0-总纲与审计留痕规范.md`：不存在（已在本仓库与 `E:\volans\Documents` 递归查找 `DS-2-*.md` 均未命中）。
- `docs/DS派工/DS-2-全整合包Boss与结构群系数据库施工书.md`：不存在。
- 本次按任务消息给出的五件套要求执行；如后续补入派工书，需要按原文校对列定义与口径。

## 二、Boss 表待核项

1. **原生数值（`native_max_health`）**：所有行均为「待核」。静态扫描未解析各模组实体类的属性注册（血量、伤害、阶段阈值等），需要逐模组 `javap`/反编译才能拿到可靠值。
2. **召唤方式（`summon_method`）**：所有行均为「待核」。结构生成、召唤物、Boss 召唤方块/物品的对应关系不在本次静态扫描范围。
3. **专属音乐（`boss_music`）**：仅镜魂自有 3 个 BGM 能从源码确认：
   - `lensouls:level2_staff_boss` → `Level2StaffBossBgmHandler`
   - `lensouls:twilight_twisted_jicanggui` → `JicangguiBgmHandler`（`lensouls:jicanggui.bgm_boss`）
   - `lensouls:wen_jing` → `WenJingBgmHandler`（`lensouls:wen_jing.bgm_boss`）
   其余模组的 Boss 音乐需要解析各自 jar 的音效/音乐事件与实体类的绑定关系，未做；CSV 写「待核」。
4. **实体验证 `entity_verified=待核`**：126 行（其中 125 行是 `bosses.json` 里命名空间未安装的遗留条目，1 行为已安装的 `eternal_starlight:solar_creeper`）。
   - `eternal_starlight:solar_creeper` 在 `c:bosses` 标签里，但 jar 内语言文件无 `entity.eternal_starlight.solar_creeper`、Entity 类里也未搜到该注册名字符串；无法静态确认它是否仍是注册实体。
5. **`lensouls:twilight_harbinger`**：两张硬编码表有、`bosses.json` 无、实体注册表无。按「静态证据」列为 Boss 行并标 `entity_verified=待核`；是否为已删除/未注册的旧登记，需要人工确认。
6. **元素活性 `item_element_activity`**：该数据包按**物品**登记（如 `l2complements:totemic_gold_sword` → `lensouls:fire: 5`），不按实体登记，因此 Boss 行没有该列；`entity_weakness` / `attacker_element` 已按实体登记并写入 CSV。
7. **实体掉落表 `loot_table=无`**：脚本只匹配 `loot_table/entities/<id>.json`、`loot_tables/entities/<id>.json`、`loot_table/bosses/*` 以及镜魂仓内同名表。汇流（confluence）的 Boss 掉落表在 `loot_table/treasure_bag/<boss>/*.json`，不会命中，因此 confluence Boss 行显示「无」并不代表没有掉落表；需要按宝藏袋路径另行解析。
8. **外部 Boss 名单过滤**：`boss_checklist` / `plume_summoner` / `plumestweaks` 只保留已安装命名空间且 lang/class 可验证的实体；若某 Boss 既无 lang 也无 class 证据，会被过滤掉。
9. **`class_bossbar` 启发式**：只扫描引用 `ServerBossEvent` 的非内部类，并按「类名转 snake_case + 去 `_entity`」映射 lang 实体名；可能漏掉类名与注册名不一致的 Boss，也可能多收非 Boss 的血条实体（已用「仅在 Config 黑名单且无其它 Boss 来源则剔除」过滤掉 `dummmmmmy:target_dummy`）。
10. **`bosses.json` 未安装条目**：195 条中有 125 条命名空间在 238 个 jar 的 `[[mods]]` 中找不到（上游模板遗留）；保留在表里便于对照，`mod_installed=no`。

## 三、结构 / 结构集 / 群系待核项

1. **原版 jar 不在扫描范围**：`structures.csv` / `structure_sets.csv` / `biomes.csv` 只覆盖 238 个 mod jar、`global_packs/` 与镜魂仓 `data/lensouls/` 里的定义；原版 `minecraft:` 结构（村庄、要塞等）与群系定义不在表中（jar 内出现的 `data/minecraft/...` 覆盖文件仍会被收录）。
2. **维度「未判定」**：82 个结构、71 个群系为「未判定」。原因：
   - 原版维度标签（`minecraft:is_overworld` 等）定义在原版 jar，扫描不到；jar 里出现的同名标签只是模组追加项（例如 terralith 只追加 `#terralith:all_terralith_biomes`）。
   - 群系自身没有维度字段，只能靠维度标签反查；没有标签证据的模组群系只能标「未判定」。
   - 已内置原版 1.21.1 群系维度名单作兜底（`scan.py` 的 `VANILLA_BIOME_DIM`），只覆盖 `minecraft:` 命名空间的原版群系。
3. **群系标签 `biome_tags` 截断**：超过 20 个标签时只列前 20 个并附 `…(+N)`，完整列表可按 `evidence_source` 与标签文件复查。
4. **汇流精简群系归属**：`confluence_slimming` 的 `neoforge:none` 覆盖文件本身不带 `biomes` 选择器，脚本回落到 jar 内原定义的 `biomes` 选择器再展开标签；若原定义也不存在（例如纯删除型修饰），该修饰无法归属到具体群系。
5. **结构集「不涉及」**：159 个结构集中 138 个在 `confluence_slimming` 无覆盖文件，标「不涉及」；这不代表它们不会被其它数据包覆盖（其它数据包的文件已作为定义来源记录在 `evidence_source`）。
6. **`original_structures`**：被精简覆盖的结构集保留 jar 内原成员；同一结构集在 jar 内出现多份定义时取并集。

## 四、只读与范围声明

- 未修改实例或仓库中的任何游戏代码、配置、数据包；只写了本目录的 7 个文件（`scan.py`、`inputs.json`、4 个 CSV、`unresolved.md`、`AUDIT.md`）。
- 未读取 `.dsh-meow/memory.db`。
- 未 commit、未 push。
- 含 `[ ]` 的路径（如 `[摄影奇境]`、`[汇流来世]`）在 PowerShell 中均使用 `-LiteralPath`；脚本内用 Python 路径处理。
