# DS-6-02 · Sift 与汇流深度融合情报

> 只读提取。Sift：`mods/MielonsTheSift-2.0.8-1.21.1-NeoForge.jar`。汇流：`mods/[汇流来世] ConfluenceOtherworld-1.2.15-1.21.1-NeoForge.jar`（内嵌 `org.confluence.lib.confluence_magic_lib-1.3.4.jar`）。数据包：实例 `global_packs/required_data/confluence_slimming/`。脚本：实例 `kubejs/server_scripts/lensouls_flow_recipes.js`。KubeJS：`kubejs-neoforge-2101.7.2-build.368.jar`。

## 1. Sift 维度（`data/the_sift/dimension/the_sift.json`）

- `type`: `the_sift:the_sift`；`generator.type`: `minecraft:noise`；`biome_source.type`: `minecraft:multi_noise`；`settings`: `the_sift:the_sift`。
- multi_noise 共 **11 个群系**，6 维参数（temperature / humidity / continentalness / erosion / weirdness / depth）+ offset=0.0：

| 群系 | temperature | humidity | continentalness | erosion | weirdness | depth |
|---|---|---|---|---|---|---|
| `the_sift:sift_wastes` | -1.0..0.1 | -1.0..-0.2 | -1..0.64 | -1..1 | -1..1 | -1..0 |
| `the_sift:overgrown_clearing` | -1..1 | 0.2..1 | -1..0.64 | -1..1 | -1..0.18 | -1..0 |
| `the_sift:overgrown_forest` | -1..1 | 0.2..1 | -1..0.64 | -1..1 | 0.18..1 | -1..0 |
| `the_sift:ichor_snowy_peaks` | -1..1 | -1..1 | 0.64..1 | -1..1 | -1..1 | -1..0 |
| `the_sift:corrupted_sift` | -1..1 | -1..1 | 0.6..1 | -1..1 | -1..1 | 0..1 |
| `the_sift:siftslate_caves` | -1..-0.18 | -1..1 | -1..0.6 | -1..1 | -1..1 | 0..1 |
| `the_sift:soulshale_caves` | -0.18..0.22 | -1..1 | -1..0.6 | -1..1 | -1..1 | 0..1 |
| `the_sift:overgrown_caves` | 0.22..1 | -1..1 | -1..0.6 | -1..1 | -1..1 | 0..1 |
| `the_sift:coral_meadow` | -1..1 | -0.2..0.2 | -1..0.64 | -1..1 | -1..0.18 | -1..0 |
| `the_sift:coral_forest` | -1..1 | -0.2..0.2 | -1..0.64 | -1..1 | 0.18..1 | -1..0 |
| `the_sift:organic_desert` | 0.1..1 | -1..-0.2 | -1..0.64 | -1..1 | -1..1 | -1..0 |

（以上所有条目 `offset` 均为 0.0；`erosion` 除 ichor_snowy_peaks 写 `-1..1` 外均为 `-1.0..1.0`。）

### 1.1 `dimension_type/the_sift.json`

`ambient_light=0.0`、`coordinate_scale=1.0`、`has_ceiling=false`、`has_skylight=true`、`height=256`、`logical_height=256`、`min_y=0`、`infiniburn=#minecraft:infiniburn_overworld`、`monster_spawn_block_light_limit=0`、`monster_spawn_light_level=uniform(0..7)`、`ultrawarm=false`、`natural=true`、`bed_works=true`、`respawn_anchor_works=false`、`piglin_safe=false`、`has_raids=true`、`effects=the_sift:the_sift`。

### 1.2 `noise_settings/the_sift.json`

`noise.min_y=0`、`noise.height=256`、`sea_level=0`、`default_block=the_sift:siftslate`、`aquifers_enabled=false`；`surface_rule` 按 `minecraft:biome` 条件为 Sift 自有群系（organic_desert 等）写专属地表，未匹配群系走后续默认序列（`%TEMP%/ds6_sift_out.txt` 有完整 JSON 摘录；本次只核到结构字段与首个条件段）。

### 1.3 Sift 结构（`worldgen/structure/`，共 21 个）与 structure_set（3 个）

| 结构 ID | type | biomes | terrain_adaptation / step |
|---|---|---|---|
| `the_sift:abandoned_camp_coral` / `_overgrown` / `_wastes` | jigsaw | `#the_sift:has_structure/abandoned_camp_coral`（coral_meadow/coral_forest）；`_overgrown`（overgrown_clearing/forest）；`_wastes`（sift_wastes） | beard_thin |
| `the_sift:ichor_dome_coral` / `_overgrown` / `_organic_desert` | jigsaw | 对应 has_structure 标签（coral / overgrown / organic_desert） | beard_thin |
| `the_sift:sculkers_lair` | `the_sift:sculkers_lair` | `#the_sift:has_structure/sculkers_lair` = `corrupted_sift` | encapsulate；spawn_overrides 全类别空 |
| `the_sift:abandoned_main_portal`、`main_portal` | buried_treasure | overgrown_forest / overgrown_clearing / sift_wastes / ichor_snowy_peaks | — |
| `the_sift:abandoned_main_portal_*`（coral_forest / coral_meadow / corrupted_sift / ichor_snowy_peaks / organic_desert / overgrown_caves / overgrown_clearing / overgrown_forest / sift_wastes / siftslate_caves / soulshale_caves） | buried_treasure | 各自单个群系 | — |
| `the_sift:soulshale_shelter` | buried_treasure | soulshale_caves | — |

structure_set：`abandoned_camp_coral`（3 结构，random_spread spacing 26 / separation 7 / salt 91231127）、`ichor_dome`（3 结构，spacing 30 / separation 9 / salt 175391481）、`sculkers_lair`（1 结构，spacing 48 / separation 24 / linear / salt 196728431）。

## 2. 汇流群系与结构（Confluence 1.2.15）

### 2.1 群系（20 个）及维度归属（按 Confluence 自带标签）

- **Overworld 组（`#c:is_overworld` + `#minecraft:is_overworld`，10 个）**：`the_corruption`、`the_corruption_desert`、`the_corruption_tundra`、`the_crimson`、`the_crimson_desert`、`the_crimson_tundra`、`the_hallow`、`the_hallow_desert`、`the_hallow_tundra`、`glowing_mushroom`。
- **Nether 组（`#c:is_nether`，2 个）**：`ash_forest`、`ash_wasteland`。
- **End 组（`#minecraft:is_end`，8 个）**：`chorus_forest`、`chorus_plains`、`inverse_forest`、`inverse_plains`、`moonblight_forest`、`moonblight_plains`、`moonlit_dry_sea`、`dark_moon_flats`。

**肉前保留 / 适合迁入 Sift 的候选**：腐化三件套（`confluence:the_corruption`、`the_corruption_desert`、`the_corruption_tundra`）、猩红三件套（`confluence:the_crimson`、`the_crimson_desert`、`the_crimson_tundra`）、发光蘑菇（`confluence:glowing_mushroom`）——共 7 个，和阶段二「世界吞噬怪 / 克苏鲁之脑二选一、克苏鲁之眼、血肉墙/血肉山」的肉前口径一致。`the_hallow` 三件套在原版 Terraria 是肉后群系，是否随肉前迁入需拍板（本次只列出，不默认迁入）。`ash_*` 属 Nether 组、End 8 个属 End 组，不建议作为 Sift 肉前注入对象。

### 2.2 与上述群系相关的结构 ID 与放置约束（JAR 原始 JSON）

| 结构 ID | 类型 | biomes | 高度 / 地表约束 |
|---|---|---|---|
| `confluence:ebony_stone_thorn` | `minecraft:jigsaw` | `confluence:the_corruption` | `start_height.absolute=-10`，`project_start_to_heightmap=WORLD_SURFACE_WG`，size 7，max_distance 116，`step=top_layer_modification`，`use_expansion_hack=false`，无 terrain_adaptation |
| `confluence:crimson_fossil` | `minecraft:jigsaw` | `confluence:the_crimson` | 同上（`start_pool=confluence:crimson_fossil/start`） |
| `confluence:crimson_cave` | `confluence:crimson_cave` | `confluence:the_crimson` | 自定义结构类型，`step=top_layer_modification`；JSON 无 start_height，高度范围由类型代码决定（本次未反编译该类，unknown） |
| `confluence:dungeon_altar` | `minecraft:jigsaw` | `#c:is_overworld` 且非 `#c:is_aquatic` | `start_height.absolute=0` + `WORLD_SURFACE_WG`，size 7，max_distance 116，`terrain_adaptation=beard_thin`，`step=top_layer_modification` |
| `confluence:air` | `minecraft:jigsaw` | `#c:is_overworld` | `start_height=uniform(absolute 64..80)`，size 7，max_distance 116，`step=surface_structures` |
| `confluence:dungeon` | `confluence:dungeon` | `#c:is_overworld` 且非 `#c:is_aquatic` | 自定义类型；spawn_overrides 有怪物表（anger_bones 等）；JSON 无高度字段（类型代码决定，unknown） |
| `confluence:queen_bee_hive` | `confluence:queen_bee_hive` | `minecraft:jungle` | `step=vegetal_decoration`，自定义类型 |
| `confluence:spider_nest` / `confluence:shimmer_lake` | 自定义 | `#c:is_overworld` | 各自 spawn_overrides；当前 `spider_nest` / `shimmer_lake` 的 structure_set 已被 `confluence_slimming` 置空（不生成） |

`#c:is_overworld` 由 Confluence 在 `data/c/tags/worldgen/biome/is_overworld.json` 里扩展为上述 10 个 Overworld 群系（同时写入 `minecraft:is_overworld`）；因此只要这些群系出现在 Sift 的 multi_noise 里，所有 biomes 匹配 `#c:is_overworld` 的结构（air、dungeon、dungeon_altar 等）都会把 Sift 当作可生成维度，除非对应 structure_set 被置空或改成维度/群系受限。

### 2.3 `confluence_slimming` 当前生效的结构集

实例包共 96 个文件；其中 21 个 `data/confluence/worldgen/structure_set/*.json` 被改成 `structures: []`（caves、desert_underground_cabins、enchanted_sword_shrine、glowing_mushroom_underground_cabins、heaven_islands、ice_thorn、ice_underground_cabins、jungle_shrine、jungle_underground_cabins、living_mahogany_tree、living_tree、mine_tunnels、nether_tower、oasis、obsidian_castle、obsidian_pillar、shimmer_lake、sky_village、small_living_mahogany_tree、spider_nest、underground_cabins）。
**仍然生效的 7 个结构集**：`air`（concentric_rings）、`crimson_cave`（random_spread）、`crimson_fossil`（random_spread）、`dungeon`（concentric_rings，preferred_biomes=`#minecraft:stronghold_biased_to`）、`dungeon_altar`（random_spread）、`ebony_stone_thorn`（random_spread）、`queen_bee_hive`（random_spread）。

## 3. 纯数据包覆写 `the_sift.json` 注入汇流群系/结构的可行性与冲突

**可行性（纯数据包，不改代码）**：可行。数据包在 `data/the_sift/dimension/the_sift.json` 放完整文件即可覆盖 mod 的同名维度（1.21.1 datapack 文件级覆盖，不合并）。multi_noise 的 `biomes` 是显式数组，可把 Confluence 群系连同参数区间直接追加；Sift 的 11 个群系必须原样保留，否则会被替换掉。结构侧：结构按自己的 `biomes` 字段在「出现该群系的任何维度」里生成，不需要额外维度字段；Confluence 的 structure_set placement 是维度无关的。群系标签/结构标签可再用数据包覆盖。

**必须同时处理/注意的冲突点**：

1. **Confluence 的群系区域注入不覆盖 Sift**：`BiomeRegionType.byDimensionType(Holder<DimensionType>)` 只在维度类型 `is(minecraft:overworld)` 时返回 OVERWORLD、`is(minecraft:the_nether)` 时返回 NETHER，否则 null；`ConfluenceBiomeInjector.install()` 按此给维度装 handler。Sift 的维度类型是 `the_sift:the_sift`，不会获得 Confluence 的腐化/猩红/发光蘑菇区域噪声注入。所以注入必须靠覆写 `the_sift.json` 的 multi_noise 参数区间（或改维度类型——那会改变 Sift 全部维度行为，不建议）。
2. **multi_noise 参数重叠**：Confluence 群系没有现成 Sift 6 维参数；若直接给宽区间会与 Sift 原有 11 群系盒重叠，`multi_noise` 按最近点取胜，结果不可预测。需要把现有区间切片、为每个新增群系分配互不重叠的参数盒（并保留 Sift 原群系的覆盖面积）。
3. **地表规则与高度基准不同**：Sift `min_y=0`、`height=256`、`sea_level=0`、`aquifers=false`、默认方块 `the_sift:siftslate`，`noise_settings/the_sift.json` 的 `surface_rule` 只给 Sift 自有群系写专属地表；Confluence 群系进入 Sift 后会落到 Sift 的默认地表规则（不会自动获得 Confluence 在主世界的地表/石层规则——Confluence 的地表注入同样受 `byDimensionType` 主世界/下界门禁限制）。若要保留汇流观感，需要同时覆写 `the_sift:the_sift` 的 noise_settings `surface_rule`（数据包可做），或接受 siftslate 基底。
4. **结构高度/放置重标定**：`ebony_stone_thorn`、`crimson_fossil` 是 `WORLD_SURFACE_WG - 10`；`dungeon_altar` 是 `WORLD_SURFACE_WG + 0`；`air` 是绝对 Y 64..80。在 Sift 的 0..256 高度里这些数值仍落在范围内，但 Sift 地表高度分布与主世界不同，需要按 Sift `noise_settings` 实测（尤其 `air` 的绝对 64..80 可能埋进地下或悬空）；`crimson_cave`、`dungeon`、`queen_bee_hive` 是自定义结构类型，可能硬编码 Y 范围（unknown，需反编译类型类或实测）。
5. **残留结构集会自动跟进**：`air`、`dungeon_altar` 等仍生效的 `#c:is_overworld` 结构会在 Sift 的汇流群系中生成（`dungeon` 的 concentric_rings 还要求 preferred_biomes=`#minecraft:stronghold_biased_to`，Sift 群系不在该标签里则不会放置）；`ebony_stone_thorn`/`crimson_fossil`/`crimson_cave` 直接在 corruption/crimson 群系生成。若只想迁入群系不想迁入这些结构，需要在同一数据包里把这些 structure_set 覆盖为 `structures: []` 或把结构 `biomes` 改成不含 Sift 的标签。
6. **结构集间距与 Sift 自有结构冲突**：Confluence 的 random_spread spacing/separation（如 ebony_stone_thorn spacing 10/sep 2、crimson_fossil spacing 34/sep 8）与 Sift 的 abandoned_camp/ichor_dome/sculkers_lair（26/30/48）会在同一维度内叠加；需要实测密度与互斥。
7. **群系特性与刷怪**：Confluence 群系的 `features`/`spawners` 随 biome JSON 生效，但其中依赖主世界高度/地形的 configured feature（树木、矿脉、地表装饰）在 Sift 的 siftslate 基底与高度基准下表现未知；Sift 的 `SiftChunkGenerationMixin` 边缘混合与新增群系是否冲突本次未实测（unknown）。
8. **维度入口/王冠闭环不受该覆写影响**：`confluence:slime_crown` 的祭坛配方仍存在，王冠召唤物是否限制维度、原祭坛/微光是否可绕过，属另一批（本报告只核配方删除，见 §4）。

**结论**：纯数据包覆写 `the_sift.json` 在技术上可行，但不是“追加两行”——需要同时设计互不重叠的 6 维参数盒、决定是否覆写 `noise_settings` 的地表规则、逐项处理仍生效的 Confluence 结构集与高度重标定。建议先做一个只加 1 个测试群系（如 `confluence:the_corruption`）的最小数据包原型实测，再扩展。

## 4. 史莱姆王冠祭坛配方是否会被 KubeJS 删除

**结论：会被 `event.remove({ output: 'confluence:slime_crown' })` 删除，当前配置下不残留双配方。**

证据链：

1. `global_packs/required_data/confluence_slimming/data/confluence/recipe/altar/slime_crown.json`：`type=confluence:altar`，材料 `confluence_magic_lib:amount_ingredient`（`confluence:gel` ×20）+ `confluence:gold_crown`，`result = {count:1, id:'confluence:slime_crown'}`。JAR 内同路径 `data/confluence/recipe/altar/slime_crown.json` 是同 id 的原配方，被该数据包覆盖；全模组/全包扫描只找到这 2 份同名 id 定义（无第三份）。
2. `kubejs/server_scripts/lensouls_flow_recipes.js:17`：`event.remove({ output: 'confluence:slime_crown' })`，随后第 18–27 行新增 `event.shaped('confluence:slime_crown', …).id('lensouls:flow_slime_crown')`。
3. KubeJS 2101.7.2 字节码：`RecipesKubeEvent.remove(Context, RecipeFilter)` → `forEachRecipe(filter, consumer)`（对全部配方类型遍历）；`OutputFilter.test` → `RecipeLikeKJS.hasOutput`；`UnknownKubeRecipe.hasOutput` 先看 `CommonProperties.matchJsonRecipes`（`CommonProperties` 字节码：`match_json_recipes` 默认值 `iconst_1` = true），为真时取 `getOriginalRecipe().getResultItem(registries.access())` 做 `ItemMatch`。
4. Confluence `AltarRecipe extends org.confluence.lib.common.recipe.AbstractAmountRecipe`；`AbstractAmountRecipe` 有 `public final ItemStack getResultItem(HolderLookup.Provider)`（javap 确认），返回其 `result` 字段；因此 `getResultItem` 返回 `confluence:slime_crown`，与 output 过滤匹配，祭坛配方被移除。
5. 删除后只剩 KubeJS 新增的 shaped 配方 `lensouls:flow_slime_crown`，无原祭坛双配方。

**唯一的配置级漏洞**：KubeJS 的 `match_json_recipes` 若被设为 false，`UnknownKubeRecipe.hasOutput` 对未知类型（`confluence:altar` 不在 KubeJS 内置 schema 中）直接返回 false，`event.remove({output})` 不会命中祭坛配方，于是原祭坛配方与 shaped 新配方并存 → 双配方。当前实例无该配置覆盖，默认 true，故不触发。另：该结论依赖 `lensouls_flow_recipes.js` 正常加载（无语法/运行时报错）。

## 5. 本次未核 / unknown

- `confluence:crimson_cave`、`confluence:dungeon`、`confluence:queen_bee_hive` 自定义结构类型的高度/地表硬编码范围（未反编译对应类）。
- Sift `SiftChunkGenerationMixin` 与新增群系的边缘混合实测。
- Confluence `the_corruption` 等群系 JSON 的完整 features/spawners 在 Sift 基底下的实际表现。
- 原祭坛、微光强启、召唤物维度白名单（属第 4 批服务端校验，不在本次范围）。
