# 摄影奇境 · 流程改写第 1 批独立审计（DeepSeek）

**批号**：1（老国王的第一单 / 独立审计）  
**可写范围**：仅 `tools/flow-audit/wish1.py`、`docs/流程改写/DeepSeek/1/cases.csv`、`docs/流程改写/DeepSeek/1/AUDIT.md`。  
**结果**：离线扫描与用例重制已交付。未改游戏、实例、其他两方交付物或旧 `scan.py`；未运行 Gradle、游戏；未升版、未提交、未派其他模型。本批所有新行为均为静态核对，**实机未测**。

## 0. 结论摘要

1. **全量扫描**：实例 `mods/` 240 个外层 JAR + 227 个嵌套 JAR（深度 1/2/3 = 174/21/32），另扫 7 个数据包（4 目录 + 3 zip）、KubeJS 14 份脚本与 FTB 19 章。目标相关命中 229 条（按对象汇总 228 条 + KubeJS 1 条 related），无截断，不限于前 20 个命中。
2. **五种钩锁来源**：只有 Hooked 2.0.2 的 5 个 `data/hooked/recipe/*.json` 实际产物，无 FTB 给木/铁/红石/末影钩的奖励；唯一直接赠品是旧 `30AFBD60C7EDD03B` 的 `hooked:diamond_hook`×1（仍在旧版发，候选应停发）。FTB 中 `hooked:iron_hook` 只是图标，`hooked:ender_hook` 只是制作检测项。
3. **拍立得与相纸**：拍立得唯一 FTB 直接赠品是 `29D294EAA7C52F3B`（相机包）内 `7F3B78A7E6F9AC2F`（带预填 `exposure:camera_id` 与摄魂 I）；黑白相纸有 29D2 的 32 张（`0DD985029BF5FED7`）与后期 `4E93AB619E9E6AD7` 的 10 张（`4112133E4661067A`）两个赠品；两者均有原版配方结果，未发现 KubeJS 覆盖或移除。
4. **相机包**：29D2 的七项开局直接赠品（胶卷机、拍立得、高容黑白胶卷×4、黑白相纸×32、夺魂索命/能力窃取/见微知著球各1）已逐项核对。29D2 的依赖闭包只有 `195E771E22A15A12` 与 `287DBE9558648D8F`，**闭包内无 diamond、无 hooked 物品**；钻石矿不是首批条件。
5. **旧链核对**：`195E → 287D → 29D2` 边与闭包成立；`315C3163CD69E8C1` 是 `0D32AF6E70249005`「群系与结构」的探索者指南针奖励（保留，不提前）；`30AFBD60C7EDD03B` 是 5B3C 章 `4C905522AAAAA6B6`「钩爪」的钻石钩奖励（旧版仍发；候选停发未合入）；`4BD631CE25F9070E`「制作一个&d末影钩爪」依赖 `0D32AF6E70249005`，其闭包含 `2B9E0E7A0FC9E998`（需要钻石/钻石剑）与 `379A97767D1BC297`（下矿时间，奖励钻石块×3），旧末影钩爪链不替代首单；`4C905` 的描述链接仍指向 `4BD631`。
6. **国王蛋与普通村**：`dwarfs_tyranny:king_dwarf_egg` 来自国王委托（4 个下界合金锭换 1 个）与方块掉落；`dwarf_king_spawn_egg` 仅注册/语言，无配方/掉落/FTB。普通村 `dwarfs_tyranny:village` 权重 2、废弃村 1；`village.nbt` 解压含 `village_chief` 池引用，`village_chief_house_1.nbt` 解压含 `dwarfs_tyranny:dwarf_king`，废弃村同名模板含 `skeleton_dwarf_king`；`on_village_maps` 只含普通村；另有一个 0.1 概率的地牢/废弃矿井 `village_maps` 战利品修饰器与制图师第 3 级交易。
7. **换村恢复与候选状态**：当前旧版实例无 `VillageMapService` / `lensouls_wish_map` / `wish_map`（`flow_markers_in_instance=0`）；主仓候选源码无 `VillageMapService`、无 `lensouls_wish_map`、无 `SophisticatedCraftingMixin.java`；Gemini/1 的 7 份候选文件已出现但未合入。GPT/1 验收记录称主仓 `compileJava` 通过；这不等于已打包、已部署、已实测，实例仍为 `lensouls-1.8.376.jar`。所有实机行为未测。
8. **用例**：`cases.csv` 共 49 条：重制 C28–C35；新增 C36–C76 反例，覆盖多人、错片、重复、满包、掉线、跨村、临时借机、堆叠、缓存工作台、自动化、未启用兼容。每条状态分列「当前旧版 / 候选版 / 实机」。

## 1. 交付文件与复跑

| 文件 | 备注 | SHA-256 / 大小 |
| --- | --- | --- |
| `tools/flow-audit/wish1.py` | 只读扫描器，stdout 输出确定性 JSON，默认内部跑两份稳定输入比对 | `beb65babbdd85f2856c5c127fbfdcf45f5aec592aaff00fe75d3aba198380ff8` |
| `docs/流程改写/DeepSeek/1/cases.csv` | 49 行数据（含表头 50 行），UTF-8，列头按交接格式 | 27121 bytes，`45d38a9eb0717307236919ed068b9d975400f3f097b581049f2d3163ec5a2c6b` |
| `docs/流程改写/DeepSeek/1/AUDIT.md` | 本报告 | 见文件本身（不写入自身快照） |

复跑命令（在 `E:/volans/Documents/GitHub/lensouls/lensouls-template-1.21.1` 下）：

```powershell
python -B tools/flow-audit/wish1.py --root E:/volans/Documents/GitHub/lensouls
```

- 默认运行：一次命令内对稳定输入完整扫描两次（`rerun`）并输出差异；`--once` 只跑一次。
- 脚本只读实例（`mods/*.jar` 及嵌套 jar、`global_packs/required_data`、`moonlight-global-datapacks`、`datapacks`、`kubejs`、`config/ftbquests/quests`），只读主仓候选源码与两份交付目录存在性；不写任何文件。
- **外部独立复跑两次**（同一命令，两次独立进程）：退出码均 0，各约 18 秒（合计 36.2 秒）；两次 stdout 均为 476132 bytes，SHA-256 均为 `b18f5b9b1aa2c983bfe369a86baf90a276dbff5bd180f53e6bf670183d4e236f`，**逐字节一致**。
- **脚本内部两次稳定扫描**：`rerun.identical = true`，`run1_sha256 = run2_sha256 = fdd088aa317e6192ba8e47ddea2e59b662eb99c6c9f7aa3a77c6dca21f9cea0d`，`diff_line_count = 0`，`diff = []`。
- 说明：`candidate_snapshot`（其他两方交付目录/主仓候选源码）只取一次、不参与两次稳定比对；本次两份外部运行之间其他方文件未变，所以连含快照的 stdout 也逐字节一致。

## 2. 扫描范围、输入哈希与计数

### 2.1 扫描计数

| 项 | 数值 |
| --- | --- |
| 外层模组 JAR | 240 |
| 嵌套 JAR | 227（深度 1: 174；2: 21；3: 32） |
| 模组归档条目总数 | 191142 |
| 扫描文本条目（含嵌套） | 61214 |
| 扫描 JSON 条目 | 60481 |
| 扫描 class 条目（关键模组） | 6540 |
| 数据包 | 7 个包（4 目录 + 3 zip）；扫描文件 291、JSON 288、zip 内条目 18 |
| KubeJS | 14 份脚本（server/startup/client） |
| FTB | 19 章、1000 任务、1259 检测项、312 奖励、8 奖励表 |
| 目标相关命中 | 229 条（mod 210 / FTB 16 / datapack 2 / KubeJS 1）；按对象合计 228 + KubeJS related 1 |

命中按角色计数：`recipe_result 12`、`recipe_input 4`、`ftb_reward 9`、`ftb_task 4`、`ftb_icon 3`、`model_icon 17`、`i18n 72`、`tag_entry 16`、`advancement_recipe_unlock 11`、`advancement_condition 22`、`advancement_icon 2`、`loot_output 1`、`loot_ref 2`、`quest_reward 1`、`worldgen 10`、`worldgen_file 13`、`tag_file 2`、`data_ref 2`、`class_const 25`、`kubejs_line 1`。

各对象命中数：木钩 7、铁钩 10、钻石钩 12、红石钩 7、末影钩 8、拍立得 33、黑白相纸 14、彩色/高敏相纸 38、胶卷机 31、高容黑白胶卷 7、三能力球 12、国王蛋 17、普通村 32。

> 角色含义：`recipe_result`=实际产物；`recipe_input`=配方输入；`ftb_reward`=FTB 直接赠品；`ftb_task`=FTB 检测项（不是赠品）；`ftb_icon`/`model_icon`/`advancement_icon`=图标；`advancement_recipe_unlock`=原版配方解锁进度（不是赠品）；`advancement_condition`=进度条件；`tag_entry`=标签成员；`class_const`=class 常量命中的未展开动态引用；`i18n`=语言键匹配，仅显示名。

### 2.2 固定输入哈希

| 输入 | SHA-256 |
| --- | --- |
| 外层模组聚合（240 个 `name\tsha256` 拼接后哈希） | `b13432c260a4aba7c4ad3a56f9101394da8ed862bf76b7f6a1097d593ebb5fb4` |
| 嵌套 JAR 聚合（227 个 `path\tsha256` 拼接后哈希） | `876c533269570bb406487d8b80a61736eff8df479ebcf661d3d564d53d0a64f8` |
| `mods/[抓钩] hooked-neoforge-2.0.2.jar` | `93789765b76c6be6c560993fb1359a9e0e4a9779d3f1ed0872e7020ac7a31b5d` |
| `mods/[玩法][拾光定影] exposure-neoforge-1.21.1-1.9.18.jar` | `674c537a99f69b2bae53521c95dae59bc5f4eb2eb15418eec0ecbaf36b53d888` |
| `mods/exposure_polaroid-neoforge-1.21.1-1.1.5.jar` | `6585f7c8764d798ec05a5dce09dec6cd6b9a8367b4529169de98d42b5190dcea` |
| `mods/exposure_expanded-neoforge-1.0.1.jar` | `41b872bfdbac1adf02fe44c31515c7f620364aecb65303b5f9b434859d1ddf8c` |
| `mods/DwarfsTyranny-1.0.9-1.21.1-NeoForge.jar` | `8c395e8ce0a080041cd6c6fd6e2b5226f9969181497a577a05996f657823fc44` |
| `mods/[魔改][FTB 任务] ftb-quests-neoforge-2101.1.36.jar` | `6a39982c4b3afc00b1e788041a4f0d394e1659e3b3a6e5d078cd790bc36d0018` |
| `mods/[魔改]kubejs-neoforge-2101.7.2-build.368.jar` | `28867299e7a9f02cfd74e34745fdbbb073fe4887fddbc98fd6c1ed2e87b01482` |
| `mods/lensouls-1.8.376.jar`（当前实例旧版） | `f8b611358d6824807481d7a5bd3ad3347da28dcd1898a768d4ef20ef06832f98` |
| `config/ftbquests/quests/chapters/39a3ef1816dd2d63.snbt`（主章） | `cdbcc32ca0b13642f465fa8c353da7e2c4ce85c9009ce0f1b19fbe345800ddb7` |
| `config/ftbquests/quests/chapters/5b3ccef0023d1d1c.snbt`（游玩须知） | `340082e4956c6ee2fe9e581bafb88f8fce03a4811bf0124e3da6669a53ffd389` |
| `config/ftbquests/quests/lang/zh_cn.snbt` | `d8799c714951c288339210a8806068b86b66eb6610793540e7f9b41ef9ff2a98` |
| `config/ftbquests/quests/data.snbt` | `07d660aeec76416ff14d1e2117c377af862965e7f8f7ceab900e15492c46db56` |

完整输入清单（240 个外层模组逐个哈希、227 个嵌套包逐个哈希、30 个 FTB 文件、14 个 KubeJS 文件、数据包 294 个文件/zip）在脚本 stdout 的 `report.inputs` 中。

### 2.3 候选版快照（脚本运行时的只读快照）

- `docs/流程改写/GPT/1/验收记录.md`：6330 bytes，`6636fe8cc786eae0fe6d97066059aa5c28ce4753d8525888c60d127d3f03491c`（记录称主仓 `compileJava` 通过、未打包、未改实例、T0–T7 待实机）。
- `docs/流程改写/Gemini/1/` 7 个文件已出现且未合入：

| 文件 | 字节 | SHA-256 |
| --- | --- | --- |
| `ftb-test.snbt` | 1544 | `ade081aa06cdb4473ce2d375f8b92ea1ece5d810664c3788aaeaa7724193c815` |
| `king_wish1.json` | 144 | `3cdb70265d2baa25579ba62a6370fa64542112bf0f3b313fef982794b19b57ef` |
| `wish1_surface.json` | 89 | `3e52ca97fc9dc5f449413c78824e2bc967c8e9c2ac6a84dd9040a65273f42131` |
| `工作站核查.md` | 17838 | `bc3a244bbdbf29632a87ecedf6d163a2d1c7dbdacca2f9e011ddb0bc3393d8c0` |
| `旧奖励候选.patch` | 6159 | `a6eed12d07ad466d8cc02098987427487e36df62ca7efb7ff214341175213320` |
| `村落地图候选.patch` | 52882 | `f12551b5a16b216efd92d593cfdc53518cc88445b3ff53cf45306149c30dfedc` |
| `精妙工作台候选.patch` | 13943 | `f8c7d78deb3b5d5abece92dc68bd537bc80e42aa297bea1ce5bc46d9e86239ba` |

- 主仓候选源码快照：`flow/` 6 个类（CommissionBridge、CommissionCamera、FlowProgress、HookPermission、KingCommission、RecordCapture），`mixin/flow/` 4 个类，`mixin/compat/DimensionsCraftMenuMixin.java`（`a293b00b1e51dd039b30a06d29a4047701c30bca8bccedce7b6d148264f3299c`），资源 `king_wish1.json`（`386be40b041defbcbae4f72a67a21de76057d981042b09ffcfd8db2e8c87a7d8`）与 `wish1_surface.json`（`3e52ca97fc9dc5f449413c78824e2bc967c8e9c2ac6a84dd9040a65273f42131`）。
- 主仓候选标记计数：`HookPermission 21`、`CommissionCamera 3`、`lensouls:flow 4`、`king_wish1 1`、`wish1_surface 1`、`wish1_enabled 1`（在代码中引用）；`VillageMapService 0`、`lensouls_wish_map 0`、`wish_map 0`、`SophisticatedCraftingMixin 0`。`src/main/resources/.../wish1_enabled.json` 不存在（正式资源不应含标记）；`src/main/java/.../mixin/compat/SophisticatedCraftingMixin.java` 不存在（Gemini 候选未合入）。`mod_version` 仍为 `1.8.376`。
- 本批 DeepSeek 的 `cases.csv` 快照为 27121 bytes / `45d38a9e…`；本报告写入前 `DeepSeek/1/` 仅含 `cases.csv`。
- 本次运行开始时 `docs/流程改写/GPT/1/` 与 `Gemini/1/` 尚不存在；运行期间两方文件陆续出现，上述快照记录的是到齐后的状态。两方文件只读、未合入、未改。

## 3. 逐项来源（图标 / 配方输入 / 实际产物 / 直接赠品）

### 3.1 五种 Hooked 钩锁

| 目标 | 实际产物（配方结果） | 配方输入命中 | FTB 图标 | FTB 任务 | FTB 直接赠品 | 其他非获取引用 |
| --- | --- | --- | --- | --- | --- | --- |
| `hooked:wood_hook` | `hooked-neoforge-2.0.2.jar!data/hooked/recipe/wood_hook.json:15`（木镐1+木棍4+线2→1） | 无 | 无 | 无 | 无 | Curios 标签 `data/curios/tags/item/hooked_hook.json:4`；配方解锁进度 `data/hooked/advancement/wood_hook.json:4`；模型图标；`HookItems.class` 常量；en/ja 语言 |
| `hooked:iron_hook` | `data/hooked/recipe/iron_hook.json:15`（铁锭4+铁镐1+锁链2→1） | `diamond_hook.json:11` 输入 | 5B3C 章 `4C905…`「钩爪」:244（`hooked:iron_hook`） | 无 | 无 | Curios 标签；进度解锁与钻石钩进度条件；模型图标；`HookItems.class`；语言 |
| `hooked:diamond_hook` | `data/hooked/recipe/diamond_hook.json:14`（钻石4+铁钩1→1） | `ender_hook.json:13`、`redstone_hook.json:13` | 无 | 无 | **5B3C 章 `4C905…` 奖励 `30AFBD60C7EDD03B`：`hooked:diamond_hook`×1**（旧版发；候选应停发） | Curios 标签；进度解锁+两个条件；模型图标；`HookItems.class`；语言 |
| `hooked:redstone_hook` | `data/hooked/recipe/redstone_hook.json:17`（钻石钩1+活塞2+红石2+红石块1+比较器1→1） | 无 | 无 | 无 | 无 | Curios 标签；进度解锁；模型图标；`HookItems.class`；语言 |
| `hooked:ender_hook` | `data/hooked/recipe/ender_hook.json:17`（钻石钩1+末影珍珠2+烈焰棒2+末影之眼1+烈焰粉1→1） | 无 | 无 | **主章 `4BD631CE25F9070E`「制作一个&d末影钩爪」:4027 检测 `hooked:ender_hook`×1** | 无 | Curios 标签；进度解锁；模型图标；`HookItems.class`；语言 |

要点：五种钩锁没有其他模组/数据包/KubeJS/FTB 的可替代产物或直接赠品（除旧 30AF 钻石钩）。`confluence_create` 的 3 个 `diamond_hook.json` 使用的是 `confluence:diamond_hook`（汇流来世同名物品），不是 `hooked:diamond_hook`；且实例未安装 Create，`neoforge:mod_loaded create` 条件不成立，已按同名不同类型 ID 排除。

### 3.2 拍立得、相纸与相机包

- **拍立得 `exposure_polaroid:instant_camera`**
  - 实际产物：`exposure_polaroid-neoforge-1.21.1-1.1.5.jar!data/exposure_polaroid/recipe/instant_camera.json:27`，配方输入：铁锭×5（`#c:ingots/iron`）、按钮×1（`#minecraft:buttons`）、无色玻璃板×1（`#c:glass_panes/colorless`）、闪光灯标签×1（`#exposure:flashes`，其值含 `minecraft:redstone_lamp`，`immersiveengineering:light_bulb` 为 required=false）、`minecraft:crafter`×1。
  - 直接赠品：主章 `29D294EAA7C52F3B`「相机相关（可领取）」:3103 奖励 `7F3B78A7E6F9AC2F`，含预填 `exposure:camera_id=[2066494489,250758405,-1318395670,-542140996]`、`lensouls:soul_photography:1`、`repair_cost:1`，数量 1。FTB 中没有第二个拍立得赠品。
  - 图标：模型 `assets/exposure_polaroid/models/item/instant_camera.json`；进度图标 `data/exposure_polaroid/advancement/adventure/instant_classic.json:8`；FTB 图标无。
  - 其他引用（非获取）：标签 `data/lensouls/tags/item/enchantable/cameras.json:4`、`data/curios/tags/item/curio.json:10`；`data/lensouls/copysoul_filter/copy_blacklist.json:2`；`exposure`/`exposure_polaroid` 多个配方解锁进度的条件（7 条）；`class_const` 11 处（含 `exposure_polaroid` 注册类与镜魂旧版 `CameraStacks`、`CameraLoginHandler`、`SoulSeverHandler`、`VitalStrikeHandler`、`TimecoreCurse` 等）；语言 7 条。
- **黑白相纸 `exposure_polaroid:instant_black_and_white_slide`**
  - 实际产物：`exposure_polaroid-neoforge-1.21.1-1.1.5.jar!data/exposure_polaroid/recipe/instant_black_and_white_slide.json:20`：骨粉×2 + 黑色染料×1 + 纸×3 → 3 张。
  - 直接赠品（2 处）：29D2 `0DD985029BF5FED7`:3121 给 32 张；主章 `4E93AB619E9E6AD7`:257（后期/暗房相关任务，奖励 `4112133E4661067A`）给 10 张。
  - 图标：模型 `assets/exposure_polaroid/models/item/instant_black_and_white_slide.json`；无 FTB 图标。
  - 其他引用：`data/exposure_polaroid/advancement/recipes/tools/instant_black_and_white_slide.json:18`（条件+配方解锁各 1）；`ExposurePolaroid$Items.class` 常量；语言 7 条。
  - 相关彩色/高敏相纸（`film.color` 38 条）：3 个配方结果（彩色/高敏黑白/高敏彩色，各 3 张）、3 个背包检测任务（5E4CE 章）、3 个配方解锁进度、3 个进度条件、3 个模型、语言 21 条、class 2 条。FTB 中它们是任务检测项，不是赠品。
- **胶卷机 `exposure:camera`（相机包内）**
  - 实际产物：`exposure-neoforge-1.21.1-1.9.18.jar!data/exposure/recipe/camera.json:25`：铁锭×6、拉杆×1、按钮×1、无色玻璃板×1（无闪光灯/合成器，契约中“铁、按钮、玻璃板、闪光灯、合成器”是拍立得配方）。
  - 直接赠品：29D2 `4E03E3D41D9142A5`:3081 给 1 台（带摄魂 I 与 `repair_cost:1`）。FTB 图标 2 处：`3F8AFC959BA37B48` 章 `6947E197C2C9C730`「摄影之魂！」:35 与 `5B3CCEF0023D1D1C` 章 `7851A2B92608FCF7`「韧性系统」:457。不是赠品。
  - 其他：模型图标、进度图标/解锁（`data/exposure/advancement/recipes/tools/camera.json:18` 等）、标签 2、复制黑名单 1、语言 14。
- **高容黑白胶卷 `exposure_expanded:hicap_black_and_white_film`**
  - 实际产物：`exposure_expanded-neoforge-1.0.1.jar!data/exposure_expanded/recipe/hicap_black_and_white_film.json:26`：铁粒×1、骨粉×2、铁锭×2、火药×2、干海带块×2 → 1 个。
  - 直接赠品：29D2 `337511FEB9C289B0`:3112 给 4 个。
  - 其它：标签 `data/exposure/tags/item/film_rolls.json:8`、`data/exposure/tags/item/black_and_white_film_rolls.json:4`；Create 序列装配加工配方以它为输入（`data/create/recipe/sequenced_assembly/hicap_black_and_white_film_developing.json:4`；实例未装 Create，不生效）；模型/语言。
- **相机包（29D2 `29D294EAA7C52F3B`，共 7 项，全部为 FTB 直接赠品）**

| 奖励 ID | 物品 | 数量 | 行号 |
| --- | --- | --- | --- |
| `4E03E3D41D9142A5` | `exposure:camera`（摄魂 I） | 1 | 3081 |
| `7F3B78A7E6F9AC2F` | `exposure_polaroid:instant_camera`（摄魂 I，预填 camera_id） | 1 | 3103 |
| `337511FEB9C289B0` | `exposure_expanded:hicap_black_and_white_film` | 4 | 3112 |
| `0DD985029BF5FED7` | `exposure_polaroid:instant_black_and_white_slide` | 32 | 3121 |
| `64E4CA0FCDB6F8D7` | `lensouls:soul_sever_ball` | 1 | 3129 |
| `69BBE1966E31B039` | `lensouls:ability_steal_ball` | 1 | 3137 |
| `4437EF1040994BBE` | `lensouls:wild_glimpse_ball` | 1 | 3145 |

三能力球只有 FTB 赠品（`pack.balls` 12 条 = 3 条 ftb_reward + 3 模型 + 6 语言），无配方结果/无掉落表来源；其余 4 项都有原版可合成路径（见 3.2/3.7）。

### 3.3 国王蛋（区分两类）

- `dwarfs_tyranny:king_dwarf_egg`（方块蛋）：
  - 国王委托 `data/dwarfs_tyranny/quests/king_dwarf_egg_commission.json:7`：`item_reward` 为 `dwarfs_tyranny:king_dwarf_egg`×1；需求 `minecraft:netherite_ingot`×4（不是新手救济；权 Weight 2、difficulty 4）。
  - 方块掉落表 `data/dwarfs_tyranny/loot_table/blocks/king_dwarf_egg.json:15`：`survives_explosion` 条件下掉落自身（先有方块才有）。
  - 标签：`data/dwarfs_tyranny/tags/block/eggs.json:4`、`data/minecraft/tags/block/mineable/pickaxe.json:32`。
  - 模型 `assets/dwarfs_tyranny/models/item/king_dwarf_egg.json` 与注册类 `DwarfsTyrannyModBlocks.class` 常量。
- `dwarfs_tyranny:dwarf_king_spawn_egg`（刷怪蛋）：只有注册/语言（en/fr）、模型与 `DwarfsTyrannyModItems.class` 常量，无配方、无掉落表、无 FTB；不属于国王委托奖励。
- 实体 `dwarfs_tyranny:dwarf_king`：`data/dwarfs_tyranny/tags/entity_type/dwarves.json:7`、语言 `entity.dwarfs_tyranny.dwarf_king`、`DwarfsTyrannyModEntities.class`、`DwarfWorkplaceStrollGoal.class`；普通村 chief house 模板解压后含该实体 ID。
- FTB 中 `dwarfs_tyranny` 引用为 0（语言值、章节与奖励表均无），不把国王蛋当作新手来源。

### 3.4 普通村

- 结构：`data/dwarfs_tyranny/worldgen/structure/village.json`：`start_pool=dwarfs_tyranny:village`，`start_height` 梯形 `[-32,-20]`（绝对高度），`biomes=#minecraft:is_overworld`，`surface_clearance=10`。
- 结构集：`data/dwarfs_tyranny/worldgen/structure_set/village.json`：`dwarfs_tyranny:village` 权重 2、`dwarfs_tyranny:abandoned_village` 权重 1；`random_spread spacing=18 separation=10 salt=1891645366`（两结构共用；因此 1/3 概率为废弃村）。
- 地图标签：`on_village_maps.json` 只有 `dwarfs_tyranny:village`；`on_abandoned_village_maps.json` 只有 `dwarfs_tyranny:abandoned_village`。
- 模板 NBT（gzip 解压后字节串检索）：
  - `data/dwarfs_tyranny/structure/village.nbt`（1,201,027 解压字节）含 `village_chief` 池引用；`template_pool/village_chief.json` 指向 `dwarfs_tyranny:village_chief_house_1`；
  - `data/dwarfs_tyranny/structure/village_chief_house_1.nbt`（110,882 解压字节）含 `dwarfs_tyranny:dwarf_king`（普通村有普通国王）；
  - `data/dwarfs_tyranny/structure/abandoned_village_chief_house_1.nbt`（110,220 解压字节）含 `skeleton_dwarf_king`（废弃村是骷髅王，不是普通国王）。
- 其他来源：`data/dwarfs_tyranny/loot_modifiers/village_maps.json`（`simple_dungeon`/`abandoned_mineshaft` 箱、0.1 概率，生成普通/废村地图，动态类 `DwarfVillageMaps`）；`DwarfVillageMaps.class` 常量含 `village_maps`、`village`、`addTrades`（制图师第 3 级交易，工作核查报告已核对 `addTrades` 与 `on_village_maps` 标签）；`DwarfWorkplaceStrollGoal.class` 引用 `village_chief_house_1`；`global_loot_modifiers.json:3` 注册 `dwarfs_tyranny:village_maps`。
- 排除项：`[灾变] L_Ender's Cataclysm` 的 `abandoned_village.json` 是灾变自己的结构，已按命名空间过滤，不计入普通村。

### 3.5 替代合成路径（扫描到的全部非原配方或相关路径）

- **KubeJS**：14 个脚本中与目标 ID 有关的命中只有 1 条 related：`kubejs/server_scripts/recipes.js:865` 的 `sophisticatedbackpacks:backpack`；无 `hooked:`/`exposure_polaroid:`/`dwarfs_tyranny:` 的目标配方注册或 `event.remove` 目标配方。其余 151 行动态入口（`ServerEvents.recipes`/`event.shaped`/`event.remove`/`LootJS` 等）未命中目标。
- **数据包**：`global_packs/required_data/photo_wanderer` 等 7 个包的 2 条目标命中都在 `data/lensouls/copysoul_filter/copy_blacklist.json:1-2`（`exposure:camera`、`exposure_polaroid:instant_camera`），是复制黑名单，不是合成/掉落来源。无数据包新增目标配方、战利品或标签。
- **模组配方**：`recipes_related` 13 条（Hooked 5 条、Exposure 相机 1 条、Exposure Polaroid 5 条、Exposure Expanded 高容胶卷配方 1 条、Create 序列装配显影配方 1 条）。无其它模组给上述目标的合成产物；同名 `confluence:diamond_hook` 的 3 条 Create 配方（crushing/milling 给钻石、mechanical_crafting 由钻石链与钻石块制）不属于 Hooked，且 Create 未装、条件不满足，已排除。
- **FTB**：直接赠品 9 条（29D2 七项 + 4E93 相纸×10 + 4C905 钻石钩×1）；FTB 没有木钩/铁钩/红石钩/末影钩的奖励。检测项 4 条（4BD631 末影钩；5E4CE 三个彩色/高敏相纸任务）只是检测，不是赠品；图标 3 条只是图标。
- **原版配方解锁进度**：`advancement_recipe_unlock` 11 条（每个配方一个），属于配方书显示解锁，不是物品发放；`advancement_condition` 22 条是条件（如拥有相机/材料）。

### 3.6 未展开的动态来源与限制

- `dynamic_sources.kubejs_dynamic_lines`：151 行（脚本富文本事件入口），无目标 ID；KubeJS 未执行。
- `dynamic_sources.ftb_command_rewards`：12 条 FTB 命令奖励，原文保留：
  - 287D `2DF079F4DF778BFD`：`/give @s lensouls:heal_potion 1`（非本批目标，但属动态赠品）；
  - `783C1488853B6423`、`42956B508EE275BC`、`02E0979C9B6A9B07` 各 `/curios add photograph @s 1`，`34D6E99F8FB360FA`、`5EB314BE7B53E192` 各 `@s 3`（照片永久栏位，非目标）；
  - 5 条 tellraw（4 条拍立得提示 + 1 条驯服提示，无物品）；`2D40E206952B3C09` `/function photo_wanderer:complete_then_reset.mcfunction`（4 级权限，未展开）。
- `class_const` 25 条（Hooked 5、Exposure/Polaroid/镜魂相机相关、DwarfsTyranny 5、Village 2 等）只是 class 常量命中；未反编译展开 Java 事件（制图师交易 `DwarfVillageMaps.addTrades`、委托生成、掉落注入、GUI、条件配方等）。
- `village_maps` 战利品修饰器与普通村委托都是动态；`village_chief_house_1.nbt` 已做解压检查，其余结构模板未逐个解压。
- 解析失败：**目标相关 JSON/SNBT 解析失败 0**（`parse_failures=[]`）；zip/嵌套包读取错误 0；超 4MB 文本跳过 2 个（均非目标：Blackey `lionheart.animation.json`、eternal_starlight `starlight.json`）；非 UTF-8 跳过 1 个（fabric loader `Messages.properties`，非目标）。目标命名空间语言文件与目标模型之外的无关语言/模型文件按预筛未解析。

## 4. 旧链核对

### 4.1 `195E → 287D → 29D2`

| 节点 | 标题 | 行 | 依赖 | 关键奖励 |
| --- | --- | --- | --- | --- |
| `195E771E22A15A12` | 随身洞天 | `39a3…snbt:3552` | `[]` | `plumestweaks:dimensional_rift`×1；樱花小屋蓝图×1 |
| `287DBE9558648D8F` | 新手装备与一些重要信息 | `39a3…snbt:19` | `[195E]` | 链甲胸甲、铁镐、铁剑、`plumestweaks:teleport_len`、面包×32、下界合金背包、临时重生点、反射盾、火把×32、橡木原木×16；command `/give @s lensouls:heal_potion 1`（`2DF0…`） |
| `29D294EAA7C52F3B` | 相机相关（可领取） | `39a3…snbt:3066`（deps 3062） | `[287D]` | 相机包 7 项（见 3.2） |

- 边校验：`deps(287D)==[195E]`、`deps(29D2)==[287D]` 均为 true；29D2 的依赖闭包 = `[195E, 287D]`；闭包内任务/奖励/图标枚举 0 条 diamond、0 条 `hooked:*`（`no_diamond_no_hook=true`）。
- 结论：无钻石、无钩、无后续维度物品时，旧相机包在开局即可领取；旧引导的钻石/钩链不在 29D2 闭包内。

### 4.2 `315C3163CD69E8C1`（保留）

- 所属：`0D32AF6E70249005`「群系与结构」:149（奖励）；物品 `explorerscompass:explorerscompass`×1。
- 其依赖：`379A97767D1BC297`「下矿时间」（task `simple_enhancement:upgrade_orb`；reward `minecraft:diamond_block`×3 等）与 `2B9E0E7A0FC9E998`「伤害不对？？」（task `minecraft:diamond`、`minecraft:diamond_sword`）→ 即指南针仍在旧钻石引导之后，不提前到新手装备。
- 结论：**保留**；旧版存在，候选不得移动/删除/提前。

### 4.3 `30AFBD60C7EDD03B`（停发）

- 所属：`5B3CCEF0023D1D1C`（游玩须知）的 `4C905522AAAAA6B6`「钩爪」:249（奖励），物品 `hooked:diamond_hook`×1。依赖 `2B9A60D517CAD303`「便利！」（闭包无主线/无钻石要求）。
- 结论：**旧版仍发放**（静态核对；不是终焉祖先，但可绕过钻石成本）；本批要求**停发**，旧物不回收。主仓候选尚未包含该改动（Gemini `旧奖励候选.patch` 未合入），所以候选版在此项仍是未合入。

### 4.4 后续旧链与相关任务

- `4BD631CE25F9070E`「制作一个&d末影钩爪」（`39a3…:3996`）：deps `[0D32AF6E70249005]`；task `hooked:ender_hook`×1（4027）；奖励末影珍珠×6、末影之眼×1、`beyonddimensions:net_creater`×1；successor `4BE86C2A95BFCB10`「附魔 镜魂 与照片」。closure = `{0D32, 195E, 287D, 2B9E, 379A}`，含 `minecraft:diamond`、`minecraft:diamond_sword`（2B9E tasks）与 `minecraft:diamond_block`×3（379A reward）→ 旧末影钩爪链自身仍依赖钻石链，不替代首单。
- `4C905522AAAAA6B6` 的 lang desc 中含 `change_page 4BD631CE25F9070E/1`（`desc_links_to_4BD631=true`）→ 旧游玩须知「钩爪」描述仍链到末影钩爪任务。
- `4E93AB619E9E6AD7`（主章，无标题）：奖励 `exposure_polaroid:instant_black_and_white_slide`×10（257）、`twilightforest:magic_map`、`lensouls:spatial_warp_ball`、附魔书；依赖 `23FBDD1091AF6B19`；属于后期来源，不在首单闭包。
- `data.snbt`: `default_consume_items=false`、`default_reward_team=false`（旧版团队默认不共享奖励；新批次仍按个人处理）。

## 5. 无钻石无钩开局材料与换村恢复

### 5.1 无钻石无钩开局材料

- 相机包（`29D2`）七项直接赠品在 `[195E, 287D]` 依赖后即可领：胶卷机 1、拍立得 1、高容黑白胶卷 4、黑白相纸 32、三球各 1；不含钻石/钩锁。
- 木钩（首单终点）：`hooked:wood_hook` 配方 = 木镐×1 + 木棍×4 + 线×2；无需钻石/旧钩。
- 相纸补给：`instant_black_and_white_slide` = 骨粉×2 + 黑色染料×1 + 纸×3 → 3 张；材料来源为普通骨粉/墨囊/甘蔗，无钻石/钩。
- 拍立得重制（若不用开局包）：铁锭×5 + 按钮 + 无色玻璃板 + 闪光灯标签（含红石灯）+ 合成器；无钻石/钩，但需要红石灯与合成器（开局包会直接给，故不构成首单前置）。
- 国王蛋委托要 4 个下界合金锭；不是新手救济，也不能替代开局相机包。
- 结论：首批条件**不依赖钻石矿**，也不依赖钻石、旧钩锁、旧末影钩爪；C28 的相机只在 29D2 开局发放，交片不再发相机/相纸/钻石。

### 5.2 换村恢复

- 当前旧版：实例 jar/FTB/KubeJS/数据包中未发现 `VillageMapService`、`lensouls_wish_map`、`wish_map`、`wish1_surface`、`wish1_enabled`、`king_wish1`（`flow_markers_in_instance=0`）；普通村仅靠原版制图师第 3 级交易与 `village_maps` 随机战利品修饰器（0.1，地牢/废弃矿井），无定向补图/换村恢复服务。
- 候选：`docs/流程改写/Gemini/1/村落地图候选.patch` 已交付但未合入主仓；主仓 `src/main` 中 `VillageMapService`/`lensouls_wish_map`/`wish_map` 计数为 0；GPT 主仓的 `FlowProgress` 只有 `lensouls:flow/king_wish1` 与 `lensouls:flow/wish1_enabled`/`wish1_surface` 引用，没有村落地图服务。
- 实机：未测。换村/丢图/死王/废村恢复的候选断言不能当作已测结论。

## 6. C28–C35 重制与反例（cases.csv）

`docs/流程改写/DeepSeek/1/cases.csv` 共 49 条数据行：

| 编号 | 主题 | 要点 |
| --- | --- | --- |
| C28 | 首单正常路径 | 无钻石/无钩新档；29D2 开局相机包；看图找普通国王；潜行主手拍立得接单；主世界露天鸡/羊；单片交付；木钩解锁；**禁止把钻石矿当首批条件** |
| C29 | 错片-目标/能力 | 牛/猪/僵尸等非鸡羊、空目标、错能力、仅站结构/群系、改名、坏标签 |
| C30 | 开局材料/缺料 | 无拍立得且有/无借机；相纸为 0 可接单；补领只补缺项；借机不配相纸 |
| C31 | 重复与恢复 | 双击、重放、断线重连、重启、满包、换队、FTB 离线 |
| C32 | 旧引导与钻石 | 旧下矿/伤害/群系引导不挡首单；不拿钻石矿/钻石剑/升级宝珠 |
| C33 | 多人 | 甲乙各自领取各自预填 camera_id 的拍立得，不继承/不串片/不替他领 |
| C34 | 首单后仍锁 | 只开木钩；铁/钻石/红石/末影钩、钻石矿、循环委托仍锁 |
| C35 | 旧链核对 | 195E→287D→29D2、315C 保留、30AF 停发、4BD631/4C905 旧链 |
| C36–C44 | 错片反例 | 显示名改名、暗房重印/复制、队友片/窃取片、旧轮次、仅站结构/群系、坏标签、非鸡羊、头顶遮挡、非主世界 |
| C45–C49 | 掉线/重复/满包 | 交片时断线回滚、满包领包、满包交片、重连重启死亡复制、双击/网络重放 |
| C50–C51 | 堆叠 | 多张合格片整堆、相册/背包/容器内不自动拆堆 |
| C52–C54, C59, C76 | 跨村 | 无王/死王/废村、丢图补图、换村后旧图/旧借机失效、已交片跨村重交 |
| C55–C58 | 临时借机 | 接单前后丢机、转手、拆解/永久附魔/其它能力、归还与找回原机 |
| C60–C63 | 缓存/工作站 | 精妙背包缓存/重选/Shift/补料、多结果切换、便携工作台、超越维度终端 |
| C64–C65 | 自动化 | 原版 Crafter、其它自动工作站/虚拟玩家；不借用最近玩家权限 |
| C66–C68 | 未启用兼容 | 无 wish1_enabled 时旧行为/T0、测试标记与 surface 标签、队伍与 FTB 离线 |
| C69–C70, C75 | 旧版/旧链 | 旧免费钻石钩已领不回收、旧 4C905/4BD631 链、30AF 停发但旧任务保留 |
| C71–C74 | 交互/恢复/地图 | 声望与手势、死亡/跨维/重生、地图不越级、多人并发与主线程 |

每条 `status` 字段均写明三段：`当前旧版=…; 候选版=…; 实机=未测`。旧版行为能静态确认的标「静态通过/旧行为」；候选新交互标「主仓已编译未打包/未合入」；实机一律未测。

## 7. 当前旧版 / 候选版 / 实机待测

| 层 | 现状 | 证据 |
| --- | --- | --- |
| 当前旧版 | 实例 `mods/lensouls-1.8.376.jar`（`f8b611…`）；旧 FTB/旧数据包/KubeJS；`flow_markers_in_instance=0`；29D2 开局可领相机包；旧 30AF 仍发钻石钩；旧 `195E→287D→29D2` 与 `315C`/`4BD631`/`4C905` 链存在 | 第 2.2、4 节；`scan_counts`/`ftb.checks` |
| 候选版（主仓工作树） | GPT 流程类 6 个、mixin/flow 4 个、DimensionsCraftMenuMixin、资源 `king_wish1.json`/`wish1_surface.json`；GPT/1 验收记录称 `compileJava` 通过（26 秒，退出 0）；**未打包、未升版、未部署**；实例未替换 | `candidate_snapshot`；`docs/流程改写/GPT/1/验收记录.md` |
| 候选版（Gemini） | 7 份文件已交付（`村落地图候选.patch`、`精妙工作台候选.patch`、`旧奖励候选.patch`、`ftb-test.snbt`、`wish1_surface.json`、`king_wish1.json`、`工作站核查.md`）；**未合入**：主仓无 `SophisticatedCraftingMixin.java`、无 `VillageMapService`、无 `lensouls_wish_map`/`wish_map` | `candidate_snapshot.deliverables` 与 `files`；`candidate_snapshot.marker_counts` |
| 实机 | 未启动游戏、未读日志、未存档测试；T0–T7 / V1 / V2 均为未测；任何行为以玩家后续实机日志与 GPT 读日志为准 | 本报告与 `cases.csv` 的 status |

## 8. 限制与未测项（不得当作已通过）

- 未执行游戏，未读 `logs/latest.log`、`debug.log`；所有新交互（接单、借机、交片、扣片、合成拦截、地图换村）均为静态或候选文本层结论。
- 未反编译 240 个模组 JAR 的 Java 源码；Hooked/Exposure/Polaroid/DwarfsTyranny 的运行时行为（制图师交易、委托刷取、GUI、掉落注入、条件配方）只列 class 常量与 JSON，未展开为最终来源结论。
- 未展开所有结构 NBT（只查了 `village.nbt`、`village_chief_house_1.nbt`、`abandoned_village_chief_house_1.nbt`）；未执行 KubeJS；未解释 FTB command 效果；其他两方交付物只读，未修改；补丁正文未合入也未执行。
- 嵌套 JAR 扫到深度 3（共 227 个），深度 4 未继续；`.class` 常量只扫关键模组名（Hooked/Exposure/Dwarfs/Lensouls/FTB/KubeJS/PortableWorkstations/Sophisticated/BeyondDimensions）。
- 未跑 Gradle、未改版本、未提交/推送；未运行旧 `scan.py`；未改动其他两方交付物。

## 9. 复跑与验收命令

```powershell
# 稳定输入两次内部比对（默认）；退出码应为 0
python -B tools/flow-audit/wish1.py --root E:/volans/Documents/GitHub/lensouls
# 单次运行（不计两个内部 hash 对比）
python -B tools/flow-audit/wish1.py --root E:/volans/Documents/GitHub/lensouls --once
```

- 期望：退出码 0；`rerun.identical=true`、`rerun.diff_line_count=0`；`scan_counts.mods_outer=240`、`nested_jars=227`、`ftb_chapters=19`、`ftb_quests=1000`、`hit_counts.total=229`；`flow_markers_in_instance=[]`。
- 本批外部两次复跑 stdout 哈希：`b18f5b9b1aa2c983bfe369a86baf90a276dbff5bd180f53e6bf670183d4e236f`（两次相同）；内部稳定哈希：`fdd088aa317e6192ba8e47ddea2e59b662eb99c6c9f7aa3a77c6dca21f9cea0d`。

