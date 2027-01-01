# 摄影奇境 · 第 0 批跨模组核查报告（首单与 Sift）

> 批号：第 0 批（Gemini 跨模组核查）
> 核查日期：2027-01-01
> 写入范围：仅 `lensouls-template-1.21.1/docs/流程改写/Gemini/`
> 证据口径：仅以实例运行 `mods/*.jar` 解包数据、`javap -p -c` 字节码、实例覆盖层（`kubejs/server_scripts/`、`global_packs/required_data/`、`config/ftbquests/quests/`、`config/lensouls-common.toml`）与主仓源码为准。**本批未构建、未启动游戏、未修改源码/配置/实例/第三方包，未读取 `.dsh-meow/memory.db`。**

---

## 一、输入基线与 SHA-256

### 1.1 主仓基线

- **工作树路径**：`E:/volans/Documents/GitHub/lensouls/lensouls-template-1.21.1/`
- **HEAD**：`b9c89cf6c5f8f29f2e89991b72da58789bdc13f2`
- **模组版本**：`mod_version=1.8.376`、`minecraft_version=1.21.1`、`neo_version=21.1.244`（`gradle.properties`）
- **开工时已有未提交改动**（未触碰）：`docs/AGENTS-索引与纠正清单.md`、`docs/流程重做.md`、`docs/独特武装·EA16离线验收摘要.md`、`docs/长期开发规划.md`、`gradle.properties`、`src/main/java/com/plumejade/lensouls/LenSoulsClient.java`、`client/menu/ScreenTransition.java`、`client/menu/WandererTitle.java`、`entity/Level2StaffBossEntity.java`、`src/main/resources/lensouls.mixins.json`，以及未跟踪的 `docs/流程改写/`、`docs/流程改写执行方案.md`、`docs/长期规划细化清单.md`、`docs/首领制作与验收规范.md`。

### 1.2 实例关键 JAR（全量共索引 240 个 JAR）

| 文件名 | modId=version | SHA-256 |
| --- | --- | --- |
| `lensouls-1.8.376.jar` | `lensouls=1.8.376` | `f8b611358d6824807481d7a5bd3ad3347da28dcd1898a768d4ef20ef06832f98` |
| `DwarfsTyranny-1.0.9-1.21.1-NeoForge.jar` | `dwarfs_tyranny=1.0.9` | `8c395e8ce0a080041cd6c6fd6e2b5226f9969181497a577a05996f657823fc44` |
| `[玩法][拾光定影] exposure-neoforge-1.21.1-1.9.18.jar` | `exposure=1.9.18` | `674c537a99f69b2bae53521c95dae59bc5f4eb2eb15418eec0ecbaf36b53d888` |
| `exposure_polaroid-neoforge-1.21.1-1.1.5.jar` | `exposure_polaroid=1.1.5` | `6585f7c8764d798ec05a5dce09dec6cd6b9a8367b4529169de98d42b5190dcea` |
| `exposure_expanded-neoforge-1.0.1.jar` | `exposure_expanded=1.0.1` | `41b872bfdbac1adf02fe44c31515c7f620364aecb65303b5f9b434859d1ddf8c` |
| `[抓钩] hooked-neoforge-2.0.2.jar` | `hooked=2.0.2` | `93789765b76c6be6c560993fb1359a9e0e4a9779d3f1ed0872e7020ac7a31b5d` |
| `[魔改][FTB 任务] ftb-quests-neoforge-2101.1.36.jar` | `ftbquests=2101.1.36` | `6a39982c4b3afc00b1e788041a4f0d394e1659e3b3a6e5d078cd790bc36d0018` |
| `plumes_ftb_compat-1.0.4.jar` | `plumes_ftb_compat=1.0.4` | `043e75f0050376eb1ebdb2f2910a96b0a4b7483016d1e23c73ae79c7090dc326` |
| `plumestweaks-1.0.3.jar` | `plumestweaks=1.0.3` | `59c96810212fdfd7fbe563a80d52e71b718888600ecfd009166333c8ccd97d11` |
| `plume_summoner-1.1.3-1.21.1-neoforge.jar` | `plume_summoner=1.1.3` | `2c7b84356e91a29e0c798ab1945a2a585eb9a98ef2d20cd85e7a42756fa934a9` |
| `MielonsTheSift-2.0.8-1.21.1-NeoForge.jar` | `the_sift=2.0.8` | `a47a9d70036050daab6aa7ec0871ee80f0c543a6657a15b7ade644f766405328` |
| `[汇流来世] ConfluenceOtherworld-1.2.15-1.21.1-NeoForge.jar` | `confluence=1.2.15` | `3269b27304b512dbe6631a7c7850c4ebfbb86e56c00ff9ad71c37b175a462b6a` |
| `[辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar` | `radiation_zone_reborn=1.2.3.1` | `959ba96d6e03194dce5d8492f04af08fc93836883189bcbbbc5e0740f90c054a` |
| `[阿撒泻勒] CultOfAzazel-1.1.4.12-1.21.1-NeoForge.jar` | `netherman=1.1.4.12` | `e633ff5fd6ecf5dd36eccfdddb8ded606fbb33ba3ea9e5730f11446b18aa351a` |
| `[派蒙之怒] WrathOfPaimon-0.0.4-1.21.1-NeoForge.jar` | `wrathofpaimon=0.0.4neoforge` | `545cf0ac9bdc94ca0a0d43d23f40688bc5e826a5648c8784e03d21a3147e029e` |
| `[幽邃黑暗] DeeperAndDarker-1.4.1-1.21.1-NeoForge.jar` | `deeperdarker=1.4.1` | `eee3f51222b0bcc714def002ff089ac9e131d3cae4575b542fd0a7dd101fe0af` |
| `HarshEncounters-1.0.2-1.21.1-NeoForge.jar` | `harsh_encounters=1.0.2` | `a5c4dc5d0dfc787d7afe441f05c5ea14ba179728e6c2005e17d8820cd2cfd4d4` |
| `[Blackey的Boss战] BlackeysBossBattle-1.7.2-1.21.1-NeoForge.jar` | `thedecay=1.7.2` | `5e060a9e88a91497684df13599d1ad17d3cb1e0cffc47660e07947d7e73a1576` |
| `[神明吞噬者] DevourerOfGods-1.2.0-hotfix2-1.21.1-NeoForge.jar` | `dog=1.2.0` | `cb254f8a6a2d7481e8612bcaf23097657648b9dadeedac452fb96f3944ceaac9` |
| `[暮色森林] twilightforest-1.21.1-4.8.3345-universal.jar` | `twilightforest=4.8.3345` | `493da16d10210f9f53a3c33b3d8fcb4ae9b14016ee420d753c894562bd9aba35` |
| `[永恒星光] eternalstarlight-0.9.0+1.21.1+neoforge.jar` | `eternal_starlight=0.9.0+1.21.1+neoforge` | `73e1b5e0f07c4e7962351250c2e597e735930df6e9161cd366469f8603146f38` |
| `[首领崛起] block_factorys_bosses-2.1.2-neo-1.21.1.jar` | `block_factorys_bosses=2.1.2` | `9e230bd509e7aeb3af4c08125db0340734c0179d83483649a16e45c0ea085e8c` |
| `[传奇怪物] legendary_monsters-2.2.4 MC 1.21.1.jar` | `legendary_monsters=1.21.1` | `5a659453d7f439f36a1cdf0cb74eb29cfa98d2b6c693424157e2b67ecb16e136` |
| `archaion-1.21.1-1.4.3.jar` | `archaion=1.21.1-1.4.3` | `86e7e9a0b8911b2a38fb8227ecf1b06e65cfaff5710068a3c01086293b14a521` |
| `[灾变] L_Ender's Cataclysm 1.21.1-3.33.jar` | `cataclysm=3.33` | `371956d0c2e3b56729ee93b955e936875d210e372fe734cdb74326d89ef79875` |
| `CosmicEntropy-0.0.6-1.21.1-NeoForge.jar` | `cosmicentropy=0.0.6` | `a16d6790a5a424b2136458ccce4e69aa6cac3e90057fec4898983230226c0913` |
| `portableworkstations-1.2.0.jar` | `portableworkstations=1.2.0` | `8c5a645ef55e96e51a6c90f4acc686ffbdeab0a498318895a391b5b5a47e7aa1` |
| `[精妙背包] sophisticatedbackpacks-1.21.1-3.25.73.2020.jar` | `sophisticatedbackpacks=3.25.73` | `e2608ff671b38937ae4f92195be1393bd421a262dc6ca2bfacc735fe5ec2928b` |
| `[超越维度] beyonddimensions-1.21.1-neoforge-0.7.24.jar` | `beyonddimensions=0.7.24` | `eb58c522f3ed76cbdf71ad8d1f8c6831ed21b28aeaf8d180877b7e1431c1143d` |
| `[探险者指南针] ExplorersCompass-1.21.1-3.4.0-neoforge.jar` | `explorerscompass=1.21.1-3.4.0-neoforge` | `71e7b47bd88c9c210d7c06fe5276736fc2e225e869778216537d584e6d1faf24` |

> **未装确认**：全量 240 个 JAR 中未发现「凋灵：重生（Wither Reborn）」模组（唯一含 `reborn` 的模组为 `radiation_zone_reborn`）。

### 1.3 非 JAR 关键输入哈希

| 文件 | 大小 (B) | SHA-256 |
| --- | ---: | --- |
| `kubejs/server_scripts/recipes.js` | 24097 | `242916c55ed6608a78b5aa39dc3266a7df36f9a5189428cb2019d4543e0285f9` |
| `kubejs/server_scripts/confluence_slimming.js` | 8652 | `a498188cf4a2f05010cb6064bb9e9fa367015bcedd6571467f9c79559d5ca929` |
| `kubejs/server_scripts/loot_modifications.js` | 9816 | `64792b5f7b12a8042c0ba23844ac3c72b389806a7e78d2bd6695462fa35f1be7` |
| `kubejs/server_scripts/terra_curio_acquisition.js` | 11930 | `d3692e241b92a684bede4e0054c05e5dd482f3c88baab162fa482b403c6ba81c` |
| `config/ftbquests/quests/chapters/39a3ef1816dd2d63.snbt` | 85407 | `cdbcc32ca0b13642f465fa8c353da7e2c4ce85c9009ce0f1b19fbe345800ddb7` |
| `config/ftbquests/quests/lang/zh_cn.snbt` | 147956 | `d8799c714951c288339210a8806068b86b66eb6610793540e7f9b41ef9ff2a98` |
| `config/lensouls-common.toml` | 7259 | `9b629e753c2e1d85c64340a9364c6aa20f887e8136fd1f001ea483e075ede76c` |
| `gradle.properties` | 2087 | `59dd4241125acb9f8779b9d726a9997ada2174d1c4e1d57b2a45d95e92ce76da` |
| `src/main/resources/lensouls.mixins.json` | 2219 | `1ee2a68a981359b9b8e0b4bebb09ed81c4de5829491fe5ecdb4896dfd583240f` |
| `src/main/resources/data/lensouls/boss_entities/bosses.json` | 9868 | `5bba0de8a1c95abb7f9de0df7b31f72097973ff638541a7a8078e1251a683712` |

### 1.4 复跑命令参考

```powershell
# 主仓基线
git -C E:/volans/Documents/GitHub/lensouls/lensouls-template-1.21.1 rev-parse HEAD
git -C E:/volans/Documents/GitHub/lensouls/lensouls-template-1.21.1 status --short

# 示例 javap 核查（路径含中文与空格需加引号）
javap -p -c -cp "E:/programs/PCL2/.minecraft/versions/【摄影奇境】Photo Wanderer/mods/DwarfsTyranny-1.0.9-1.21.1-NeoForge.jar" net.nyra.dwarfstyranny.entity.DwarfKingEntity
javap -p -c -cp "E:/programs/PCL2/.minecraft/versions/【摄影奇境】Photo Wanderer/mods/plumes_ftb_compat-1.0.4.jar" com.plumejade.plumesftbcompat.PlumesFTBCompat
javap -p -c -cp "E:/programs/PCL2/.minecraft/versions/【摄影奇境】Photo Wanderer/mods/MielonsTheSift-2.0.8-1.21.1-NeoForge.jar" mielon.thesift.portal.PortalIgnition
```

---

## 二、首单（第一单）跨模组核查

### 2.1 DwarfsTyranny（`1.0.9`）：国王、骷髅国王、村落与死亡补救

- **静态已证实（数据 + `javap -p -c`）**：
  1. **两种村庄均为地下洞穴结构（非地表村庄）**：
     - `data/dwarfs_tyranny/worldgen/structure/village.json` 与 `abandoned_village.json` 均为 `type: dwarfs_tyranny:dwarf_village`，`biomes: #minecraft:is_overworld`，`start_height: trapezoid min=-32 max=-20`，`cave_margin=32`，`cave_height=24`，`surface_clearance=10`。
     - `structure_set/village.json`：`spacing=18`、`separation=10`、`salt=1891645366`，`dwarfs_tyranny:village` 权重 `2`，`dwarfs_tyranny:abandoned_village` 权重 `1`。
     - 制图师交易地图（`DwarfVillageMaps.addTrades`）：`filled_map.dwarfs_tyranny.village`（`PLAINS_VILLAGE` 图标）与 `filled_map.dwarfs_tyranny.abandoned_village`（`RED_X` 图标）。
  2. **老国王 vs 骷髅国王严格区分**：
     - `village_chief_house_1.nbt` 仅含 `dwarfs_tyranny:dwarf_king`（与 `dwarf_guard`）。`DwarfKingEntity.mobInteract` 在玩家声望 `> -5.0` 时调用 `QuestGuiMenu.open(ServerPlayer, DwarfKingEntity)`（声望 `<= -5.0` 时播放拒绝动作和音效）；`removeWhenFarAway` 返回 `false`（不会因远离刷没）；无 `loot_table/entities/dwarf_king.json`。
     - `abandoned_village_chief_house_1.nbt` 仅含 `dwarfs_tyranny:skeleton_dwarf_king`（与 `skeleton_dwarf_guard`）。`SkeletonDwarfKingEntity` 继承 `Monster`，主动攻击玩家与非骷髅矮人，**无 `mobInteract` 任务菜单**，死亡掉落 `dwarfs_tyranny:broken_crown`（权重 1/11）与骨头。
  3. **死亡补救风险（开局不可用）**：
     - 原模组重生国王蛋 `dwarfs_tyranny:king_dwarf_egg` 的委托 `data/dwarfs_tyranny/quests/king_dwarf_egg_commission.json` 要求上交 **`4 × minecraft:netherite_ingot`**（下界合金锭），早期完全无法作为死亡补救。
     - 玩家若误杀或国王死于怪物袭击（`DwarfKingEntity` 目标含 `Monster` 与 `NearestAttackableTargetGoal(DwarfKingEntity)`），原模组内唯一早期路径是另寻一座 `dwarfs_tyranny:village`（`spacing=18` 区块，地下 Y=-32..-20）。
  4. **原交互冲突提示**：`DwarfKingEntity.mobInteract` 会直接打开原模组的 `QuestGuiMenu`。第 1 批接入首单交片时，必须明确是「拦截原右键（如持记录照片右键走 Lensouls 验货，空手/潜行走原菜单）」还是「替换/扩建菜单」。

### 2.2 Exposure（`1.9.18`）+ Polaroid（`1.1.5`）+ Expanded（`1.0.1`）+ LenSouls

- **取得与耗材（真实配方）**：
  - `exposure_polaroid:instant_camera`（`data/exposure_polaroid/recipe/instant_camera.json`）：需要 `c:ingots/iron` ×5、`#minecraft:buttons`、`c:glass_panes/colorless`、`#exposure:flashes`（`data/exposure/tags/item/flashes.json` 仅含 `minecraft:redstone_lamp`，可选 `immersiveengineering:light_bulb` 未装）、**`minecraft:crafter`**（原版需铁×5 + 红石×2 + 投掷器 + 工作台）。**无钻石，但合成需萤石粉（下界/女巫/流浪商人）与红石。**
  - `exposure_polaroid:instant_black_and_white_slide` ×3（`data/exposure_polaroid/recipe/instant_black_and_white_slide.json`）：`bone_meal` ×2 + `black_dye` ×1 + `paper` ×3（**无需钻石、铁或下界材料**）。
  - `exposure:camera`（`data/exposure/recipe/camera.json`）：`c:ingots/iron` ×5 + `lever` + `button` + `glass_pane`。
  - **现行 FTB 发放路径**：主线章 `39a3ef1816dd2d63.snbt` 任务 `29D294EAA7C52F3B`（「相机相关（可领取）」，依赖 `287DBE9558648D8F`）**直接发放** `exposure:camera`（附 `lensouls:soul_photography: 1`）、`exposure_polaroid:instant_camera`（附 `lensouls:soul_photography: 1`）、`exposure_expanded:hicap_black_and_white_film` ×4、`exposure_polaroid:instant_black_and_white_slide` ×32 以及 3 颗初始能力球。**该任务当前是侧支，未接回通关链。**
- **取景与服务端元数据**：
  - `Frame.java` 已自带完整 `ExtraData` 字段：`DIMENSION`、`BIOME`、`STRUCTURES`、`POSITION`、`PITCH`、`YAW`、`LIGHT_LEVEL`、`DAY_TIME`、`WEATHER`、`IN_CAVE`、`UNDERWATER`、`entitiesInFrame`。
  - `FrameAddedEvent` 提供 `getCameraHolderEntity()`、`getCamera()`、`getFrame()`、`getPositionsInFrame()`、`getEntitiesInFrame()`。
  - **关键缺口（LenSouls）**：`AbilityType.java` 目前仅有 8 项枚举（`WEAKNESS_LENS`..`WILD_GLIMPSE`），`CameraAbilityRules.java` 当前按 4+4 互斥。新增 `RECORD`（拍立得）与 `INVESTIGATE`（胶卷相机）**必须追加在枚举末尾**，避免旧存档 `currentOrdinal` 与解锁位图错位；`PhotoInjector.java` 当前仅向照片写入 `lensouls:element_entity`、`lensouls:stolen_entity`、`lensouls:is_boss`、`lensouls:ability_type` 等，**尚未写入记录照片所需的结构/群系/维度/实体注册 ID 列表**。

### 2.3 抓钩各级与旧「末影钩爪」

- **真实 ID 与合成链**（`[抓钩] hooked-neoforge-2.0.2.jar`，`data/hooked/recipe/*.json`）：
  | 等级 | 物品 ID | 合成材料 | 是否需钻石/下界 |
  | --- | --- | --- | --- |
  | 木钩 | `hooked:wood_hook` | 木棍×4 + 木镐×1 + 线×2 | 否 |
  | 铁钩 | `hooked:iron_hook` | 铁锭×3 + 铁镐×1 + 锁链×2 | 否 |
  | 钻石钩 | `hooked:diamond_hook` | 钻石×4 + `hooked:iron_hook` | **是（钻石×4）** |
  | 红石钩 | `hooked:redstone_hook` | 活塞×2 + 红石×2 + 红石块×1 + 比较器×1 + `hooked:diamond_hook` | **是（继承钻石钩）** |
  | 末影钩爪 | `hooked:ender_hook` | 末影珍珠×2 + 烈焰棒×2 + 末影之眼×1 + 烈焰粉×1 + `hooked:diamond_hook` | **是（钻石+下界+末影）** |
- **旧任务互锁**：主线章 `39a3ef1816dd2d63.snbt:3993` 任务 `4BD631CE25F9070E`（「制作一个末影钩爪」）直接要求持有 `hooked:ender_hook`，**把基础钩锁路线彻底卡死在钻石与下界之后**。
- **替代工作站提醒（第 1 批动态锁配方必查）**：实例内存在 `portableworkstations-1.2.0.jar`、`sophisticatedbackpacks-1.21.1-3.25.73.2020.jar`（合成升级）、`beyonddimensions-1.21.1-neoforge-0.7.24.jar` 等可能提供非原版工作台合成入口的模组，动态锁不可仅靠隐藏配方或拦截 `CraftingMenu`。

### 2.4 FTB Quests（`2101.1.36`）与 `plumes_ftb_compat`（`1.0.4`）能否复用

- **结论：不能直接复用现有 `plumes_ftb_compat` 做首单/能力窃取/调查查验。**
- **字节码证据**（全包 21 个类已 `javap -p -c` 核实）：
  - `IndexedQuest` / `WrappedQuestCacheMixin`：把任务奖励（含随机表）索引进 JEI/REI 配方查询。
  - `ClientSetup` / `CachedTextOverlay`：在 FTB 侧边栏按钮上绘制可领取数量红点。
  - `StorageBridges` / `BeyondDimensionsBridge` / `CuriosBridge` / `ItemCapabilityBridge` / `TeamDataMixin` / `ItemTaskMixin` / `PlayerInventorySummaryMixin`：在关闭容器时调用 `FTBQuestsInventoryListener.detect(...)` 以支持从 Curios/超越维度网络/物品能力存储检测**物品任务**。
- `ftb-quests-neoforge-2101.1.36.jar` 本身提供 `CustomTask`、`StageTask`、`ObservationTask`、`StructureTask`、`BiomeTask`、`KillTask`、`ItemTask` 等；第 1 批建议由 `lensouls` Java 服务端裁定进度，再通过 `CustomTask` 回调或 `TeamData` 进度推送给 FTB 展示。

### 2.5 无需钻石、无需钩锁即可完成首单的生存路径与缺口

**理论可达路径（依赖第 1 批补齐缺口）**：
1. 出生 → 砍树做木镐/石镐 → 挖煤、铁、纸/甘蔗、骨头/黑墨囊（全程无钻石、无钩锁）。
2. 通过老国王（或改版后的开局发放）取得 `exposure_polaroid:instant_camera`（带 `soul_photography` 附魔）与 `instant_black_and_white_slide`（后续补制黑白相纸仅需 `bone_meal + black_dye + paper`，无钻石/下界门槛）。
3. 挖掘至主世界 Y=-32..-20（或使用改版后的定位/指南针/制图师地图）找到 **`dwarfs_tyranny:village`**（**避开 `abandoned_village`**）中的 `dwarfs_tyranny:dwarf_king`。
4. 切换拍立得新增的「记录」能力（待制作）拍摄合格地表生物/景物 → 实体照片携带结构化 ID。
5. 返回右键 `dwarfs_tyranny:dwarf_king` 交片（需拦截原 `QuestGuiMenu` 冲突）→ 服务端验收扣片 1 张 → 解锁基础钩锁（`hooked:wood_hook` 或 `hooked:iron_hook`，两者均无需钻石）并同步 FTB 展示。

**当前阻断该路径的 5 个实缺口（缺证据不猜）**：
1. **地下找王无早期定位手段**：老国王在地下 Y=-32..-20 洞穴村落，且目前未接 `mindWorld` 指南针或新开局指引。
2. **拍立得配方含下界/萤石材料**：若不改由老国王/开局直发，玩家自制 `instant_camera` 需 `redstone_lamp`（萤石粉）与 `crafter`（红石）。
3. **国王死亡补救缺口**：原模组 `king_dwarf_egg` 需 4 个下界合金锭，首单期无法使用；必须由 `lensouls` 设计早期补救或保护。
4. **`RECORD` 能力与交片/动态锁配方尚未实现**：`AbilityType` 仍为 8 项，`PhotoInjector` 未写结构/群系/维度 ID，`hooked:wood_hook`/`iron_hook` 未挂动态合成锁。
5. **旧 FTB 互锁未断**：`4BD631CE25F9070E` 仍强制要求 `hooked:ender_hook`（钻石+下界），`29D294EAA7C52F3B` 仍是侧支。

---

## 三、The Sift 与汇流史莱姆王跨模组核查

### 3.1 严格区分两个「裂隙」

| 概念 | 模组与版本 | 真实 ID | 用途 |
| --- | --- | --- | --- |
| 开局「随身洞天 · 时空裂隙」 | `plumestweaks=1.0.3` | 物品 `plumestweaks:dimensional_rift` / 维度 `plumestweaks:rift` | 个人随身岛屿与传送界面（FTB `195E771E22A15A12`），与阶段一无关 |
| 阶段一「Rift / The Sift」 | `the_sift=2.0.8` | 维度 `the_sift:the_sift` / 传送门方块 `the_sift:sift_portal` | 深板岩末期主线维度 |

### 3.2 `MielonsTheSift`（`2.0.8`）进出、群系源与重大冲突

- **入口机制（重大跨模组冲突预警）**：
  - `PortalFrameScanner.scan` 与 `PortalIgnition.tryIgnite` 检测的是原版 **`Blocks.REINFORCED_DEEPSLATE`（强化深板岩）** 门框——**与 `DeeperAndDarker` 的 `otherside` 传送门完全共用同一种远古城市门框！**
  - 点火方式为 `SonorousDeepslate`（`the_sift:sonorous_deepslate`）音阶序列（`SonorousConsoles` → `PortalAutoActivation.tryActivateNearNotes` → `SonorousIgnition` → `PortalIgnition.tryIgnite`），**不依赖史莱姆王冠**。
  - **重要未核清项**：本次解包在 `data/the_sift/recipe/` 与 `loot_table/` 中未搜到 `sonorous_deepslate` 或 `sift_rift` 的配方/战利品表（`sonorous_deepslate` 在 `SnifferCaveFeature`、`SingerEntity` 中有类引用），玩家在主世界如何稳定获取/触发第一组 `sonorous_deepslate` 需在后续批补充反编译或实机验证。
- **出口与防困机制**：
  - 正常返回经 `the_sift:sift_portal` → `SiftTeleportManager` 返回主世界。
  - 若进入时使用的门被关闭，`RiftManager.returnFromPortal` 会输出 `message.the_sift.portal_closed` 并尝试寻找出口；另有 `the_sift:sift_rift` 物品（`SiftRiftItem.useOn`）可尝试开裂隙（无空间报 `rift_no_space`）。是否会在闭门后困死需**必须实测**。
- **群系源与地形参数**：
  - `data/the_sift/dimension/the_sift.json` 使用 **`minecraft:multi_noise`**，包含 11 个自有群系：`coral_forest`、`coral_meadow`、`corrupted_sift`、`ichor_snowy_peaks`、`organic_desert`、`overgrown_caves`、`overgrown_clearing`、`overgrown_forest`、`sift_wastes`、`siftslate_caves`、`soulshale_caves`。
  - `noise_settings/the_sift.json`：`min_y=0`、`height=256`、`sea_level=0`、`default_block=the_sift:siftslate`、`has_ceiling=false`、`has_skylight=true`。
  - **兼容风险**：汇流结构/群系若直接挂入 `the_sift:the_sift`，必须避开 `min_y=0` 地下深度差异及 `siftslate` 地表替换问题（建议实测放置高度与群系注入后是否干扰 Sift 自身的 `SiftChunkGenerationMixin` 边缘混合）。
- **可用于新王冠 / 次元锤的 Sift 专属材料**（已在 `data/the_sift/recipe/` 确认）：
  - `the_sift:siftite_nugget` / `the_sift:siftite_ingot`（来自 `siftslate_siftite_ore`、`soulshale_siftite_ore`）
  - `the_sift:charoite`（来自 `siftslate_charoite_ore`、`soulshale_charoite_ore`）
  - `the_sift:ichor_bucket` / `the_sift:ichor_glass` / `the_sift:soulshale` / `the_sift:cobbled_siftslate` 等。

### 3.3 `ConfluenceOtherworld`（`1.2.15`）王冠、召唤限制、绕路与次元锤

- **现行王冠配方**：
  - `data/confluence/recipe/altar/slime_crown.json`（`type: confluence:altar`，由 `AltarRecipe` 解析）：`20 × confluence:gel` + `[confluence:gold_crown | confluence:platinum_crown]` → `1 × confluence:slime_crown`。
  - `kubejs/server_scripts/confluence_slimming.js` 补充了 `confluence:ruby` 配方（紫水晶碎片 + 红石×4），但**尚未改造 `slime_crown` 配方**，也未移除主世界祭坛合成。
  - `config/reliable_remover/confluence_purge.json`（3135 B）保留了 `slime_crown`、`ruby`、`gold_crown`、`gel`。
- **现行绕路与维度限制**：
  1. **主世界可提前召唤**：`ConsumableItems.SLIME_CROWN` 为 `BossSummoningItem` 实例，未见针对 `the_sift:the_sift` 的维度白名单拦截（需第 4 批服务端补维度校验）。
  2. **微光绕路**：`ItemEvents.shimmerItemTransmutation$Pre`（字节码第 91–158 行）检测到丢入微光的 `SLIME_CROWN` 会调用 **`SlimeRainGameEvent.INSTANCE.forceStart()`** 强开史莱姆雨并刷出史莱姆王。
  3. **自然史莱姆雨**：主仓 `lensouls` 已有 `ConfluenceGameEventMixin` + `ConfluenceMixinPlugin` 拦截 `GameEvent.canStart()`（静态确认）；是否同时拦截 `forceStart()` 需核实并实测。
- **旧石之心与次元锤配方（阻断阶段一解耦）**：
  - `kubejs/server_scripts/recipes.js:456`：`lensouls:heart_of_stone` 仍需 `legendary_monsters:nature_crystal`×2 + `lava_eaters_skin`×2 + `withered_bone`×2 + `crystal_of_sandstorm`×1 + `dinosaur_bone`×2（旧八战材料）。
  - `kubejs/server_scripts/recipes.js:469`：`lensouls:dimensional_hammer` 仍需 `nature_crystal`×2 + `archaion:echo_charge`×1 + `legendary_monsters:anchor_handle`×2。
  - **若不同步修改这两个配方与 FTB `4447FC31E7927AB9`/`7692F14552281D4F`/`02E0979C9B6A9B07`，玩家仍会被迫回头清旧八战与深板岩之末。**

---

## 四、静态推断 vs 必须实测

| 类别 | 项 | 理由 |
| --- | --- | --- |
| **静态已证实** | 地下矮人村 Y=-32..-20、国王/骷髅国王区别、`king_dwarf_egg` 需 4 下界合金锭 | JSON 与 `javap` 直接读出 |
| **静态已证实** | 拍立得/黑白相纸/抓钩全部配方、`hooked:ender_hook` 依赖钻石与下界 | JSON 直接读出 |
| **静态已证实** | `plumes_ftb_compat-1.0.4` 无拍摄/NPC 查验 API | 全 21 类 `javap -p -c` 核实 |
| **静态已证实** | Sift 与 DeeperAndDarker 共用 `REINFORCED_DEEPSLATE` 门框 | `PortalFrameScanner` 与 `OthersidePortalBlock` 核实 |
| **静态已证实** | 前哨遗迹 `radiation_zone_portal_ruin` 含 `radiance_crystal` 与 `big_old_crate`（可白嫖 `radiance_crystal_shard`） | NBT 与战利品表直接读出 |
| **静态已证实** | `thunderous_tower` 现为地表 `WORLD_SURFACE_WG`；`ancient_temple` 为 `otherside` Y=18..28 | 结构 JSON 直接读出 |
| **静态已证实** | `thedecay:silverblood_heart` 为维度，`thedecay:silverblood_ruins` 为结构 | JAR 路径直接区分 |
| **必须实测** | `sonorous_deepslate` 在自然生成的远古城市/主世界是否稳定出现、闭门后 Sift 回返是否卡死 | 动态特征生成与存档状态 |
| **必须实测** | 汇流结构注入 `the_sift` 后高度/地形混合表现 | 世界生成与 Mixin 交互 |
| **必须实测** | `ConfluenceGameEventMixin` 是否同时拦住微光 `forceStart()` 史莱姆雨 | 运行时 Mixin 生效验证 |
| **必须实测** | `WallOfFlesh.die` / `HillOfFlesh.die` 击杀后 `HardmodeConvertor` 与 `KillBoard` 状态 | 运行时反射桥与世界存档 |
| **必须实测** | 派蒙、Black 4 阶段、世吞分裂、神明吞噬者、湮灭构造体克隆体的真实死亡事件触发时机 | 多阶段/多实体转场 |

---

## 五、V0 交付记录

| 批次 / 用例 | 版本与输入 | 玩家、档与操作 | 预期 / 实际 | 证据位置 | 状态、复核人、剩余问题 |
| --- | --- | --- | --- | --- | --- |
| 0 / V0 (Gemini) | 主仓 `b9c89cf` (`1.8.376`)；实例 240 JAR | 未启动游戏（纯静态/字节码核查） | 完成首单、Sift 与全后续站入口/绕路核查并交 3 文件 | `docs/流程改写/Gemini/entrances.csv`、`首单与Sift.md`、`待核.md` | 静态通过（待 GPT 合并 V0 复核；各批实测项见 `待核.md`） |
