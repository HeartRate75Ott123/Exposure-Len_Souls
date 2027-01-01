# 摄影奇境 · 流程改写第 0 批独立审计（DeepSeek）

**批号**：0（独立审计）  
**写入范围**：仅主仓 `docs/流程改写/DeepSeek/`  
**结论**：静态只读审计已完成；本批开始时新节点表未到，结批时已取得 GPT `nodes.csv`（137 行）、`首单契约.md`、`待决项.md`，并据此做静态依赖演算。192 条用例全部标为 `未测（新图静态；无运行时）`，不声称通过；新图本身多为提案/待制作，未进旧 FTB。未改生产代码、任务书、实例、存档或其他人目录；未构建、未启动游戏、未提交推送。

## 0. 结论摘要

1. **旧图实数**：19 个活动章节、1000 个任务、1259 个检测项（task）、312 个奖励（reward）；主线章 141 个任务；终焉任务 `2471A7D495B2053A` 的严格祖先 61 个、含自身 62 个。任务/检测/奖励 ID 无重复，依赖无悬空，无环。
2. **历史对照**：`141` 与主线章任务数一致；`62` 与“终焉自身 + 61 个严格祖先”一致；严格祖先为 61。
3. **旧路线硬链**：旧八战 → 深板岩之末（石之心）→ 次元锤 → 阶段1完成证明 → 阶段2完成证明 → 阶段3完成证明 → 末地五战 → 湮灭构造体 → 终焉。上述全部是旧终焉硬祖先。
4. **旧图标签与结构不一致**：标题带“（可选Boss）”的 `62A638DEFBA0A1D4` 实际是终焉硬祖先；旧相机分支 `29D294EAA7C52F3B` 不是终焉祖先。旧路线实际是“钻石/钩爪硬前置、相机可选”，与新路线“拍立得首单在钻石/钩爪之前”相反。
5. **旧图免费钩爪组件**：`5B3CCEF0023D1D1C` 的 `4C905522AAAAA6B6` 由根 checkmark 解锁，奖励 `hooked:diamond_hook`，可绕过旧配方 4 颗钻石的成本；它不是终焉祖先，但会影响开局钩爪经济。
6. **新路线尚未进入旧 FTB，但新节点表已到**：19 个活动章节中，`dwarfs_tyranny`、`the_sift`、`confluence`、`radiation_zone`、`azazel`、`paimon`、`deeperdarker`、`thedecay`、`harsh_encounters` 的引用数为 0；GPT `nodes.csv` 已有 137 个新节点（41 设计已定、28 沿用提案、27 开放时点提案、26 待制作、10 提案、3 引导提案、1 待接入、1 待定）。新图可做静态依赖演算，但未实现、未接入 FTB。
7. **复制之魂**：两条掉落路径（`CopySoulDropHandler` 的 LivingDrops 与 `GatekeeperSoulDropMixin` 的挑战胜利注入），5~20 个/次，铁序·厄运反转 ×1.5；复制黑名单 77 项。FTB 只有 4 个任务引用（商店 3 个：40/2/1；游玩须知 1 个：1），0 个奖励。停旧来源需同时停两条掉落路径，并迁移商店货币、游玩须知展示、诅咒、滤镜、封印/网络与合成消费者。
8. **主要阻塞**：批 1 首单缺普通国王/地下村的实际入口、拍立得与相纸、服务端取景/交片、木钩锁验证；批 4 的 Sift 王冠与次元锤新配方未落地；批 5–7 的新路线首领/结构未进 FTB；A/B 支线的旧魂替代未定；新图 `final.end` 等 26 个节点仍待制作；批 8 整跑未做。
9. **新图静态演算**：`nodes.csv` 137 行；以主线/战内/任选为活动节点，固定三组任选后每组 81 个生效节点；8 种任选组合 × 2 种末地先后 = 16 条顺序标记路径全部可达 `final.end`；逐节点禁用 648 次（8×81；若按 16 条计 1296 次）均不可达 `final.end`。这是静态设计演算，不是运行验证。
10. **新图与旧图的硬差异**：新图把旧八战、深板岩、石之心、旧锤全部改为 `early.join`/`stage.*` 的 `opt.*` 可选节点；首单前不再要求钻石；基础钩索改为 `hook.craft` 木钩锁；Sift 王冠/史莱姆王成为阶段一主链。新图有 3 组 ANY：`terra.evil`（吞/脑）、`stage.two`（墙/山）、`decay.luna`（Sylvaneth/Mirror）；任务书写的“两处二选一”与设计表不一致，需设计方确认是否漏列第三组。

## 1. 输入、版本与复跑

### 1.1 复跑命令

```powershell
Set-Location 'E:/volans/Documents/GitHub/lensouls/lensouls-template-1.21.1'
python 'docs/流程改写/DeepSeek/scan.py' --root 'E:/volans/Documents/GitHub/lensouls' --out 'docs/流程改写/DeepSeek'
```

脚本只读：实例 `config/ftbquests/quests/`、`kubejs/server_scripts/`、`global_packs/required_data/photo_wanderer/`、`config/reliable_remover/`、`config/lensouls-common.toml`、`mods/*.jar`；主仓 `git` 状态、`gradle.properties`、`src/main/` 指定文件。脚本只写 `--out` 目录。输出：`old_edges.csv`、`rewards.csv`、`cases.csv`、`inputs.json`、`summary.json`。

### 1.2 版本与哈希

| 项 | 值 |
| --- | --- |
| 主仓 HEAD | `b9c89cf6c5f8f29f2e89991b72da58789bdc13f2` |
| `mod_version` | `1.8.376` |
| 实例 `lensouls-1.8.376.jar` SHA-256 | `f8b611358d6824807481d7a5bd3ad3347da28dcd1898a768d4ef20ef06832f98` |
| FTB Quests jar | `ftb-quests-neoforge-2101.1.36.jar`，SHA-256 `6a39982c4b3afc00b1e788041a4f0d394e1659e3b3a6e5d078cd790bc36d0018` |
| KubeJS jar | `kubejs-neoforge-2101.7.2-build.368.jar`，SHA-256 `28867299e7a9f02cfd74e34745fdbbb073fe4887fddbc98fd6c1ed2e87b01482` |
| 抓钩 | `hooked-neoforge-2.0.2.jar`，SHA-256 `93789765b76c6be6c560993fb1359a9e0e4a9779d3f1ed0872e7020ac7a31b5d` |
| 拾光定影 | `exposure-neoforge-1.21.1-1.9.18.jar`，SHA-256 `674c537a99f69b2bae53521c95dae59bc5f4eb2eb15418eec0ecbaf36b53d888` |
| 拍立得 | `exposure_polaroid-neoforge-1.21.1-1.1.5.jar`，SHA-256 `6585f7c8764d798ec05a5dce09dec6cd6b9a8367b4529169de98d42b5190dcea` |
| 汇流来世 | `ConfluenceOtherworld-1.2.15-1.21.1-NeoForge.jar`，SHA-256 `3269b27304b512dbe6631a7c7850c4ebfbb86e56c00ff9ad71c37b175a462b6a` |
| 矮人王国 | `DwarfsTyranny-1.0.9-1.21.1-NeoForge.jar`，SHA-256 `8c395e8ce0a080041cd6c6fd6e2b5226f9969181497a577a05996f657823fc44` |
| Sift | `MielonsTheSift-2.0.8-1.21.1-NeoForge.jar`，SHA-256 `a47a9d70036050daab6aa7ec0871ee80f0c543a6657a15b7ade644f766405328` |
| 灾变 | `L_Ender's Cataclysm 1.21.1-3.33.jar`，SHA-256 `371956d0c2e3b56729ee93b955e936875d210e372fe734cdb74326d89ef79875` |
| Blackey | `BlackeysBossBattle-1.7.2-1.21.1-NeoForge.jar`，SHA-256 `5e060a9e88a91497684df13599d1ad17d3cb1e0cffc47660e07947d7e73a1576` |

`inputs.json` 共记录 440 个输入文件、240 个 mod jar、19 个嵌套 jar；含 GPT `nodes.csv`/`首单契约.md`/`待决项.md` 与 Gemini `首单与Sift.md`/`entrances.csv`。完整路径与 SHA-256 见该文件。工作树差异已按 `git status --porcelain` 记录，过滤了本目录；审计期间未改其他路径。  
未读/未验证：240 个 jar 的完整反汇编；游戏日志、存档、运行时注册表；KubeJS 动态执行结果；FTB 实际取物范围（`plumes_ftb_compat` 运行时桥接）。

### 1.3 两次复跑

同一命令连续执行两次，机器输出文件字节一致：

| 文件 | 行数 | SHA-256 |
| --- | --- | --- |
| `old_edges.csv` | 2054 | `35265ac933e9d51035fffd5b19f9222cb3dd35a9bb29762d1cd0d7b8e98a40df` |
| `rewards.csv` | 313 | `84294466015d276f846aac871d8ba399cd1e3a7f19e9c0eeecc53c259a292642` |
| `cases.csv` | 193 | `0a244df66c8837ecaacaa0aa11d59877f6b53687b34072abc3b24c082dcae342` |
| `inputs.json` | 2835 | `093ff8c603b08e68621069d7cc8b4023cad560b4f92fe44c32aa61d8531201a8` |
| `summary.json` | 2694 | `d849389418c8ad14a401d269333dacff2a2e5d85eff9b92e1579aec8795a4e00` |
| `scan.py` | 1385 | `2c24c2af9bf8dae83da9076d8192eb5bdacc8b6903cc5e1afa016e10e9724c13` |

`inputs.json` 的 `git.status_porcelain_filtered` 过滤了 `docs/流程改写/DeepSeek`，因此两次复跑不会因本目录输出而漂移。

## 2. 旧 FTB 图实数

### 2.1 活动章节

全部 19 个 `chapters/*.snbt` 均有任务；`.bak` 未计入。章节标题取自 `lang/zh_cn.snbt` 的 `chapter.<ID>.title`。

| chapter_id | 中文标题 | 任务 | 检测项 | 奖励 |
| --- | --- | ---: | ---: | ---: |
| `5B3CCEF0023D1D1C` | 游玩须知 | 39 | 39 | 9 |
| `5E4CE66B2C28ACAB` | 相机 | 49 | 54 | 0 |
| `6E8A8A0F6DAF81D5` | 口袋中的田园 | 1 | 1 | 0 |
| `39A3EF1816DD2D63` | 主线 | 141 | 226 | 167 |
| `3E980E58B78856E1` | 成为厨神 | 101 | 116 | 123 |
| `7D7E3C1656CBBA02` | 照片套装 | 54 | 191 | 0 |
| `1375342873391CC6` | 套装效果 | 22 | 25 | 0 |
| `3F8AFC959BA37B48` | 商店 | 9 | 9 | 8 |
| `5F9AAD77729E55A4` | 多人须知 | 3 | 3 | 2 |
| `69F8CB4711ECC16F` | 元素装备 | 16 | 16 | 0 |
| `23CDC25B85C011E7` | 鸣谢 | 4 | 4 | 0 |
| `6D176BA9B3D47CE2` | 武器图鉴 | 98 | 98 | 0 |
| `5E9F4B8BE32E28C9` | 莱特兰：弓艺 | 46 | 46 | 0 |
| `6BA43D21294A2E53` | 剧情（不影响游玩） | 3 | 3 | 0 |
| `239649A9E1FAC2C5` | 武器附魔与升级 | 4 | 18 | 0 |
| `00B2554C6C48F4A8` | `&7光点：护盾` | 17 | 17 | 3 |
| `3A8E81BF227893EE` | 饰品图鉴 | 275 | 275 | 0 |
| `2C40650CCE0A8E58` | 精妙! | 14 | 14 | 0 |
| `7D9344DEFF03F3FC` | 莱特兰：扩充 | 104 | 104 | 0 |
| **合计** |  | **1000** | **1259** | **312** |

全局配置（`instance/config/ftbquests/quests/data.snbt`）：`default_autoclaim_rewards: "disabled"`（:2）、`default_consume_items: false`（:3）、`default_reward_team: false`（:6）、`detection_delay: 20`（:7）、`progression_mode: "linear"`（:46）。

### 2.2 任务、检测项、奖励分离

- 任务 ID：1000 个，唯一；检测项 ID：1259 个，唯一；奖励 ID：312 个，唯一。
- 检测项类型：`item 1132`、`checkmark 63`、`kill 35`、`advancement 17`、`observation 6`、`dimension 3`、`stat 2`、`structure 1`。
- 奖励类型：`item 266`、`xp 27`、`command 12`、`choice 4`、`random 3`。
- 奖励作用域：`personal 306`、`world 6`、`team 0`。world 6 条为 `/gamerule` 或 `/tellraw @a` 一类命令奖励；旧数据默认个人奖励（`default_reward_team: false`），队伍共享显示不产生个人权限。
- `old_edges.csv` 共 2053 行：`dependency 307`、`cross_chapter_dependency 1`、`task 1259`、`reward 312`、`reward_table_item 90`、`text_link 29`、`cross_chapter_text_link 55`。
- 检测项中 63 个是 checkmark（含阶段证明），6 个是 observation（含 4 个猪/僵尸/唤魔者/绵羊能力窃取演示）；这些是 FTB 展示/观察，不是服务端进度事实。
- 奖励表：8 个文件，7 个被任务引用；孤立表 `40E44FEB3760B5F5`（4 种羽毛）未被任务引用。`5A0CD255ED42173B` 的两条奖励是 `/curios add accessory @s 1` 与 `/curios add head @s 1`，不是照片栏位；`3402E12182B11193` 含 `/gamerule keepInventory true/false` 与 `lensouls:phantom_core`。

### 2.3 跨章引用

- 唯一跨章依赖：商店 `071CA657F08ED71D` 依赖主线 `34D6E99F8FB360FA`（阶段2完成证明）。证据：`instance/config/ftbquests/quests/chapters/3f8afc959ba37b48.snbt:224`。
- 章节级 `quest_links`：0。
- 文本 `change_page` 链接：84 条，其中跨章 55、同章 29、目标缺失 0；均从 `lang/zh_cn.snbt` 的 `quest.<ID>.*` 文本提取，已写入 `old_edges.csv`。
- 跨章文本链接示例：`5B3CCEF0023D1D1C` 的 `0740D434059A896B` 指向 `26805D89F7C0632B`（复制之魂展示任务），证据 `instance/config/ftbquests/quests/lang/zh_cn.snbt:244`。

### 2.4 主线与终焉祖先

- 主线章：`39A3EF1816DD2D63`，141 个任务。
- 终焉任务：`2471A7D495B2053A`，任务内检测 ID `40A69737CD24F9FA`，标题键 `task.40A69737CD24F9FA.title = 终焉`；该任务自身是 checkmark，奖励 `gytrinket:token` 与 `enchantment_custom_table:enchantment_conversion_table`。
- 严格祖先：61；含终焉自身：62；主线非祖先：79。
- 历史对照：主线 141 一致；终焉 62 与“含自身”一致；严格祖先 61。完整 61 个祖先 ID 与 79 个非祖先 ID 见 `summary.json` 的 `terminal_ancestor_ids` / `mainline_non_ancestor_ids`。
- 关键祖先链（由终焉向上）：
  - `2471A7D495B2053A` → `634AA6362098A7E7`（湮灭构造体，kill `legendary_monsters:the_obliterator`）→ 5 个末地任务（`45DB7A4925A2A6C2` 末影守卫、`06B86195BAAD3905` 潜影拟态者、`6369B60E752501D4` 紫颂遣使、`0D0066F8A3A09534` 湮灭猎影、`628401B487F46A3A` 末影龙）；这 5 个任务都依赖 `5EB314BE7B53E192`（阶段3完成证明）。
  - `5EB314BE7B53E192` → `34D6E99F8FB360FA`（阶段2完成证明）与 7 个阶段三首领任务（`148F5FE76FC242BA` 堕落圣骑、`43F8C75DC242A024` 冥界骑士、`76CA3093884B8B31` 焰魔、`7833F1DB5D62178F` 监守者、`51C35435B052BA52` 利维坦、`09447C87CB5CECE8` 云筑魔像、`56D6A4DBCAC2AAD4` 凋灵）。
  - `34D6E99F8FB360FA` → `02E0979C9B6A9B07`（阶段1完成证明）与 5 个灾变任务（`684CD9729EE41099` 斯库拉、`17DECDBEDD58229E` 咒翼灵骸、`5D18D2FF90696498` 远古遗魂、`01E791AD98524D2F` 下界合金巨兽、`050556A45CCED5D8` 先驱者）。
  - `02E0979C9B6A9B07` → `7692F14552281D4F`（次元锤）→ `4447FC31E7927AB9`（深板岩之末）→ 8 个旧首领任务 → `02F9142B19D8A0C8` → `783C1488853B6423` / `42956B508EE275BC` → 暮色/永恒星光双线 → `62A638DEFBA0A1D4`（标题“可选Boss”）→ `4BE86C2A95BFCB10`（附魔台）→ `4BD631CE25F9070E`（末影钩爪）→ `0D32AF6E70249005`（群系与结构）→ `2B9E0E7A0FC9E998`（伤害不对，需钻石）/ `379A97767D1BC297`（下矿时间）→ `287DBE9558648D8F`（新手装备）→ `195E771E22A15A12`（随身洞天）。
- 旧八战（全部是终焉硬祖先）：`46751D949B91319B` overgrown_colossus（:1432）、`4240FBA74ABA06B0` dune_sentinel（:1462）、`6712223863F2C2C7` skeletosaurus（:1492）、`110708EDA49E5F28` lava_eater（:1522）、`37DA3C214A00B793` frostbitten_golem（:1557）、`6BF6EE4DEBC36A9C` ancient_guardian（:1592）、`62BBFCAFDABC2457` yeti（:1622）、`07A20774149F443B` withered_abomination（:1645）。证据文件均为 `instance/config/ftbquests/quests/chapters/39a3ef1816dd2d63.snbt`。
- 旧“可选Boss” `62A638DEFBA0A1D4` 位于 :3630，标题为 `&d奇怪的咔嚓声（可选Boss）`；它经 `4EB334EE113CFA25`（:799）/ `7D56A75FDB6E55E2`（:839）/ `73BA012FCBD96612`（:879）→ `61D5301601C2B83C`（:1317）→ `23FBDD1091AF6B19`（:4041）进入主线，实际是终焉硬祖先。
- 旧相机 `29D294EAA7C52F3B`（:3066）不是终焉祖先；它只依赖 `287DBE9558648D8F`。

### 2.5 新图（GPT `nodes.csv`）静态核查

`docs/流程改写/GPT/nodes.csv` 于本批结批前出现；本报告读取时 SHA-256 为 `15190c9d0caa51d93e7947973dd14f281b6157b673cb7b3895226a36b7088b3c`，137 行数据、14 列。该表是设计/提案表，不是已实现任务表：状态分布为 `设计已定 41`、`沿用提案 28`、`开放时点提案 27`、`待制作 26`、`提案 10`、`引导提案 3`、`待接入 1`、`待定 1`；其中 `final.end`、`final.shadow`、五个终战阶段、`outpost.start`、`a.*` 与 `b.*` 多数尚未制作/接入。

**节点类型与依赖口径**：`主线 71`、`可选 30`、`B 10`、`战内 7`、`任选 6`、`A 6`、`引导 3`、`普遍 2`、`验证 1`、`世界事件 1`。本次静态演算只把 `主线`/`战内`/`任选` 作为终焉可达的活动节点；`验证`（`hook.craft`）与`世界事件`（`ore.enabled`）另行作为首单/矿物事件检查，不混入终焉祖先。

**可达性与必需性演算**：

- 新图有 3 组 `ANY` 任选：`terra.evil=ANY(terra.worm,terra.brain)`（:65）、`stage.two=ANY(terra.wall,terra.mountain)`（:68）、`decay.luna=ANY(decay.sylvaneth,decay.mirror)`（:78）。按 `decay.first` 的 grant 说明“两战均必打待确认”（:75），本演算按三组各选一个、共 8 种组合计算；若设计方确认 `decay.first` 后两战都要打，则该组不再任选，组合数会变化。
- 每组固定后 81 个生效节点；末影龙后神吞/猎影的两种先后不影响节点集合，得到 8×2=16 条顺序标记路径，全部可达 `final.end`（:92）。
- 对每组 81 个生效节点逐一禁用，共 648 次（若按 16 条顺序标记计为 1296 次），`final.end` 均不可达，失败 0。也就是说，在固定任选下，这 81 个节点全部是终焉的静态必经节点；这是依赖图演算，不代表游戏内已能走通。
- `hook.craft`（:8）与 `ore.enabled`（:14）不是终焉静态必经节点：禁用它们终焉仍可达；但它们是首单“木钩锁验证”和“新区域矿脉”的关键门，必须单独验收。

**新图首单链**（`nodes.csv` 行号）：

1. `start.rift`（:2，随身洞天，ROOT）→ `start.kit`（:3，新手装备/铁镐火把等）→ `start.camera`（:4，服务端核实摄魂 I 拍立得与相纸；grant `king.accept|steal.expand`）。`start.camera` 的奖励一栏写的是“旧包两机、黑白相纸 32、胶卷 4、夺魂/窃取/见微球”，即旧相机分支被并入首单发机，不再是旧图的终焉无关旁路。
2. `king.accept`（:5，本人向普通国王出示拍立得）→ `king.record`（:6，本人接单后拍主世界地表鸡或羊并成功出片）→ `king.wish1`（:7，国王验收并扣一张；grant `hook.craft|king.wish2|side.a.item|side.b.item`）。
3. `hook.craft`（:8）是验证节点：本人工作台成功取件，grant 木钩锁；它不要求交片以外的钻石或末影钩。`king.wish2`（:12，战后的人烟）在第二单后给进阶钩锁系列合成权；`king.wish3`（:13，最后的嘱托）给 `ore.enabled|king.repeat|early.mine|early.enhance`。
4. `early.mine`（:16，取得升级宝珠）与 `early.enhance`（:17，装备与材料检查含钻石）都依赖 `king.wish3`；所以新图把钻石需求放到第三单“最后的嘱托”之后，而不是首单前。`early.explore`（:18）为 `ALL(early.mine,early.enhance)`。

**新图后续主链**：`early.explore` → `early.hook`（:19，末影钩爪）→ `early.enchant`（:20）→ `early.click`（:21，旧教学不查员工击杀）→ `early.drake|early.worm|early.kraken`（:22-24，三战）→ `early.meet`（:25，`ALL` 三战）→ `early.mist`（:26）→ `tw.enter` 与 `star.orb` 双线 → `tw.castle`/`star.done` → `early.join`（:43，`ALL(tw.castle,star.done)`；grant `sift.enter` 与 `opt.colossus` … `opt.deepslate`）→ `sift.enter`（:44，进入 `the_sift:the_sift`）→ `sift.material`（:45）→ `sift.crown`（:46，专属材料制作王冠）→ `sift.king_slime`（:47，Sift 内合法终胜）→ `sift.hammer`（:48）→ `stage.one`（:49，`outpost.start` 与 `opt.maledictus` 等）。

后续：`outpost.start`（:50，待制作）→ `outpost.gunner`/`outpost.sword`（:51-52，战内）→ `outpost.won`（:53，`ALL`）→ `waste.enter`（:54）→ `waste.totem`/`wither`/`dragon`（:55-57）→ `waste.done`（:58，`ALL` 三战）→ `azazel.won`（:59）→ `paimon.enter`（:60）→ `paimon.won`（:61，第二形态终胜）→ `terra.eye`（:62）→ `terra.worm`/`brain`（:63-64，任选）→ `terra.evil`（:65，`ANY`）→ `terra.wall`/`mountain`（:66-67，任选）→ `stage.two`（:68，`ANY`）→ `dark.warden`（:70）→ `dark.enter`（:71）→ `dark.tower`（:72）→ `dark.storm`/`dark.deviser`（:73-74）→ `decay.first`（:75，`ALL`，提案）→ `decay.sylvaneth`/`mirror`（:76-77，任选）→ `decay.luna`（:78，`ANY`）→ `decay.black`（:79）→ `stage.three`（:80）→ `end.enter`（:81）→ `end.dragon`（:82）→ `end.devourer`/`end.hunter`（:83-84，均需）→ `end.construct`（:85，`ALL`）→ `final.shadow`（:86）→ `final.elder1`/`elder2`/`elder3`/`beast1`/`beast2`（:87-91，战内五阶段）→ `final.end`（:92，终焉，待制作，legacy_id `2471A7D495B2053A`）。

**可选节点**：旧八战/深板岩/石之心在 `early.join` 之后以 `opt.colossus` … `opt.deepslate` 开放（:111-119，状态 `开放时点提案`）；阶段一后的灾变四战为 `opt.maledictus` 等（:120-123）；阶段二后的 `opt.wither`、`opt.cloud`、`opt.paladin`、`opt.leviathan`、`opt.helvar`、`opt.ignis`、`opt.blackey`、`opt.postwall`（:127-135，`opt.postwall` 为待定）；末地三战为 `opt.chorus`/`opt.shulker`/`opt.ender`（:136-138）。按当前表，这些都不在终焉静态必经节点中。

**与旧图的冲突/待核对**：新图把 `decay.first` 设为 `ALL(dark.storm,dark.deviser)`，但 grant 又写 `decay.sylvaneth|decay.mirror` 且备注“两战均必打待确认”（:75）；若两战都要打，`decay.luna` 的 `ANY` 就是冗余/误导。新图把旧八战与石之心降为可选，但旧 FTB 仍把它们作为终焉硬祖先；新图 `opt.deepslate` 仍写“原支线激活与配方独立复查”，并未给出旧图 `4447FC`/`7692`/`02E097` 的迁移算法。新图的 `sift.enter`、`end.enter` 都写“保留合法返程，重进与补物待实测”，说明入口/返程尚未验证。

## 3. 三处样例复核

### 3.1 相机分支与钻石、钩爪的先后

**旧图事实**：

- `29D294EAA7C52F3B`“相机相关（可领取）”（`39a3...:3066`）是 checkmark，奖励 `exposure:camera`（:3070-3083，带 `lensouls:soul_photography` 1 级与 `exposure:camera_id` 组件）、`exposure_polaroid:instant_camera`（:3086-3105，同附魔/相机 ID）、`exposure_expanded:hicap_black_and_white_film` ×4（:3107-3115）、`exposure_polaroid:instant_black_and_white_slide` ×32（:3116-3124）、`lensouls:soul_sever_ball` / `ability_steal_ball` / `wild_glimpse_ball` 各 1（:3125-3148）。该任务依赖 `287DBE9558648D8F`，不是终焉祖先。
- `4BD631CE25F9070E`“制作一个末影钩爪”（`39a3...:3996`）检测 `hooked:ender_hook`（:4025-4029），依赖 `0D32AF6E70249005`“群系与结构”（:137）；`0D32` 依赖 `379A97767D1BC297`“下矿时间”（:176）与 `2B9E0E7A0FC9E998`“伤害不对？？”（:3897）；`2B9E` 检测 `minecraft:diamond`（:3936）；`379A` 奖励 `minecraft:diamond_block` ×3（:181）；`4BD631` 是终焉祖先。
- 抓钩 jar 配方：`...!data/hooked/recipe/wood_hook.json`（木棍、木镐、线 → `hooked:wood_hook`，无钻石）、`...!data/hooked/recipe/iron_hook.json`（铁锭、铁镐、锁链 → `hooked:iron_hook`，无钻石）、`...!data/hooked/recipe/diamond_hook.json`（4 钻石 + `hooked:iron_hook` → `hooked:diamond_hook`）、`...!data/hooked/recipe/ender_hook.json`（末影珍珠、烈焰棒、末影之眼、`hooked:diamond_hook`、烈焰粉 → `hooked:ender_hook`）。
- 旧指南 `5B3CCEF0023D1D1C` 的 `4C905522AAAAA6B6`（:246）依赖根 checkmark `2B9A60D517CAD303`（:362），奖励 `hooked:diamond_hook`（:252），检测项为 checkmark（:258）。该任务不是终焉祖先，但可在开局拿到免费钻石钩组件。

**结论**：旧路线是“钻石/末影钩爪硬前置，相机可选”；新路线是“拍立得/首单在钻石与钩爪之前，首单后立刻合成木钩锁”。大方向已被新图确认：`hook.craft`（`nodes.csv:8`）= 木钩锁，`king.wish3`（:13）后才开放 `early.mine`/`early.enhance`（:16-17，含钻石）。新图还把旧相机 `29D294` 并入 `start.camera`，相机/拍立得从“旧图终焉无关旁路”变为新图终焉静态必经节点。但旧图仍有两条旁路必须处理：`5B3C` 指南的免费 `hooked:diamond_hook`（:252），以及旧 `29D294` 的一次性两机/32 相纸/4 胶卷/3 能力球。新图 `start.camera` 的奖励直接写“旧包两机…”，等于把旧相机包并入首单发机；`4C905` 免费钻石钩未被新图覆盖，仍可从旧游玩须知根节点领取。批 1 需决定旧指南钩爪是后移到第二单后还是停用；旧领取者不删物。

### 3.2 旧锤的前驱、配方与阶段证明

**旧图链**：

- `4447FC31E7927AB9`“深板岩之末”（`39a3...:3685`）：kill `archaion:last_of_deepslate`（:3690）+ item `lensouls:heart_of_stone`（:3697）；依赖 8 个旧首领（见 2.4）。
- `7692F14552281D4F`（:4053）检测 `lensouls:dimensional_hammer`（:4058），依赖 `4447FC31E7927AB9`（:4051）。
- `02E0979C9B6A9B07` 阶段1完成证明（:2420）依赖 `7692F14552281D4F`；检测项为 checkmark；奖励含 `lensouls:lens_tier_2`（:2424）、`minecraft:nether_star`、`lensouls:vital_strike_ball`、`/curios add photograph @s 1` 等。
- `34D6E99F8FB360FA` 阶段2完成证明（:2498）依赖 5 个灾变首领（`684CD9729EE41099`、`17DECDBEDD58229E`、`5D18D2FF90696498`、`01E791AD98524D2F`、`050556A45CCED5D8`）；奖励含 `lensouls:lens_tier_3`（:2502）、`/curios add photograph @s 3`。
- `5EB314BE7B53E192` 阶段3完成证明（:2577）依赖 7 个阶段三首领任务；奖励含 `lensouls:lens_tier_4`（:2581）、`/curios add photograph @s 3`、`lensouls:photo_album`。
- `634AA6362098A7E7`（:2393）依赖 5 个末地任务；`2471A7D495B2053A`（:3320）依赖 `634AA6362098A7E7`。

**配方**：

- `instance/kubejs/server_scripts/recipes.js:456-466`：石之心 = 自然水晶 ×3（`legendary_monsters:nature_crystal`）、噬焰蜥皮 ×2（`lava_eaters_skin`）、凋零骨 ×2（`withered_bone`）、沙暴水晶（`crystal_of_sandstorm`）、骸骨巨龙骨 ×2（`dinosaur_bone`）。这些材料来自旧八战中的 5 个任务；旧八战全部是 `4447FC` 的依赖。
- `instance/kubejs/server_scripts/recipes.js:469-477`：次元锤 = 自然水晶 ×3、回响充能（`archaion:echo_charge`）、锚把手 ×4（`anchor_handle`）。
- `archaion:echo_charge` 来源：`instance/mods/archaion-1.21.1-1.4.3.jar!data/archaion/loot_table/chests/deepslate_vault.json:21` 与 `...!data/archaion/loot_table/entities/last_of_deepslate.json:51`。
- 旧配方在实例 `recipes.js` 中为静态 KubeJS 配方；`recipes.js:3` 起为 `ServerEvents.recipes`，没有看到移除/条件包裹。

**结论**：旧锤依赖旧八战（自然水晶、锚把手）与 Archaion 回响充能；新图主链为 `sift.enter` → `sift.material` → `sift.crown` → `sift.king_slime` → `sift.hammer`（`nodes.csv:44-48`），并让前哨在 `sift.hammer` 后才放行。当前实例仍是旧配方，新配方未出现；只断任务连线会留下旧材料路径。阶段1/2/3完成证明在旧图中是 checkmark；新图 `stage.one`/`stage.two`/`stage.three`/`final.end` 以事件结算，但 `outpost.start`、`final.*` 仍待制作。

### 3.3 复制之魂在 `3F8AFC959BA37B48` 与 `5B3CCEF0023D1D1C` 两章的用途

| 章节 | 任务 | 任务内检测 | 数量 | 章节/任务属性 | 奖励 |
| --- | --- | --- | ---: | --- | --- |
| 商店 `3F8AFC959BA37B48` | `37E0EF9549A8D764` 能力球抽奖 | item `lensouls:copy_soul` | 40 | 章节 `consume_items: true`（:2）、`default_repeatable_quest: true`（:5） | random 表 `287A0D7702D31CFA`（8 个能力球） |
| 商店 | `571DCF6A6B17D809` 稀有僵尸强敌刷怪蛋 | item `lensouls:copy_soul` | 2 | `can_repeat: false` | item `champions:champion_egg`（Tier 2 僵尸） |
| 商店 | `3CAC721BFF4F5038` 刷怪蛋 | item `lensouls:copy_soul` | 1 | 章节默认可重复 | choice 表 `21E23ECD4DEBE9C3`（5 种刷怪蛋） |
| 游玩须知 `5B3CCEF0023D1D1C` | `26805D89F7C0632B`（无标题） | item `lensouls:copy_soul` | 1 | 章节未设 `consume_items`，沿用全局 `false`（`data.snbt:3`） | 无 |

证据：`instance/config/ftbquests/quests/chapters/3f8afc959ba37b48.snbt:127,173,217`；`.../5b3ccef0023d1d1c.snbt:595`；`old_edges.csv` 中 4 条 `blocked_old_source` task 行。旧魂没有 FTB 奖励行；它只作为任务提交物/商店货币出现。`3F8A` 的 3 个任务依赖旧魂掉落；`5B3C` 的 1 个任务是指南展示（无奖励，默认不消耗）。

### 3.4 首单入口与契约复核

- **首单链已定**：`start.rift` → `start.kit` → `start.camera` → `king.accept` → `king.record` → `king.wish1`（`nodes.csv:2-7`）；`king.wish1` 后立即开放 `hook.craft`（:8）木钩锁、`king.wish2`（:12）与 A/B 线索物。`king.record` 的目标是“主世界地表鸡或羊”，不是任何动物、不是结构、不是胶卷能力。`king.wish1` 的验收会扣 1 张合格记录片；契约要求只扣 1 张、不拆相册/照片堆、不扫整背包或维度网络（`GPT/首单契约.md:31`）。
- **普通国王与地下村**：DwarfsTyranny 的 `worldgen/structure_set/village.json` 中普通村/废弃村权重为 2/1；普通村起始高度 −32 至 −20，是地下结构；普通村 `village_chief.json` 指向 `structure/village_chief_house_1.nbt`，其中是 `dwarfs_tyranny:dwarf_king`；废弃版是骷髅王。骷髅王没有任务 GUI，不适合作为首单 NPC。`DwarfKingEntity.mobInteract` 先读 `DwarfReputationReaction.getReputation(Player)`，声望 ≤ −5 时回绝；正常分支才调用 `QuestGuiMenu.open`；声望恢复事件每 24000 tick 一次。证据：`GPT/首单契约.md:19-20`、`Gemini/首单与Sift.md` 与 `Gemini/entrances.csv` 的矮人村行。
- **拍立得与奖励**：GPT 契约把旧奖励 `7F3B78A7E6F9AC2F` 描述为“含 `lensouls:soul_photography` I 与预填 `exposure:camera_id` 的拍立得”，`0DD985029BF5FED7` 为 32 张黑白相纸；旧包没有 `record` 能力。新图 `start.camera` 的奖励栏直接写“旧包两机、黑白相纸 32、胶卷 4、夺魂/窃取/见微球”，并写“按首单契约补领、重拍或换村，重交不重扣”。这与旧 `29D294` 的一次性相机包一致，但是否在首单前发两机、是否保留胶卷/能力球，契约正文与节点奖励栏口径不完全一致，需在批 1 落地前统一。
- **交片接口风险**：契约要求主手槽、物品、轮次、服务器凭证、目标一致；单主线程一次只收 1 张；重复/队友/旧轮次不扣；`lensouls:flow` 持久化并 Clone 复制；FTB 展示同步但不作为发权依据；`MindWorldUnlockService` 休眠 false 不得当作交片失败；快门临时表按存档会话/玩家/曝光 ID 关联，有上限、超时、停服清理；待交不静默淘汰有效片；扣前全部校验、快照、串行、异常恢复；不扫描整背包/维度网络、不拆相册/照片堆（`GPT/首单契约.md:24-46`）。这些服务端契约在当前旧 FTB/旧代码中均未实现，是批 1 的主要工作量。
- **交互风险**：`PlayerInteractEvent.EntityInteract` 只应有一个触发点；仅主手、潜行、普通国王、手持拍立得或照片时触发；反射桥接失败必须不扣片、不发权，且保留骷髅王/普通右键原行为（`GPT/首单契约.md:20-23`）。旧 `DwarfKingEntity` 的原右键已走 `QuestGuiMenu.open`，新链路必须确认不会出现“先扣片后失败”或“右键原 GUI 仍开出旧任务”。
- **国王死亡/换村**：普通国王死亡后可用 `king_dwarf_egg`（4 个下界合金锭）补救，但首单前不可能有下界合金；契约的恢复口径是“按首单契约补领、重拍或换村”。普通村权重 2/1，换村可作补救，但必须确认换村不会把已交首单玩家的权限重置，也不会无限刷首单奖励。
- **基础钩锁**：新图 `hook.craft` 已定为木钩锁；GPT 契约写木镐 1、木棍 4、线 2 的工作台配方（`GPT/首单契约.md:7`），旧指南 `4C905` 仍可免费领钻石钩（`5b3c...:246-258`）。批 1 只开放木钩锁；第二单后开放其余四类（铁、钻、末影、红石）；旧指南免费钻石钩要么后移、要么停用；旧领取者不删物（`GPT/待决项.md` 与 `GPT/首单契约.md:48-50`）。

**首单结论**：新图与契约已把“先拍鸡/羊 → 交片 → 木钩锁 → 三单 → 钻石/矿”的顺序写清，但“地下普通村找王”与“地表拍鸡/羊”的空间关系、`start.rift` 的“旧引导完成”事件是否会把旧钻石/钩爪/窃取/调查重新带回前置、`start.camera` 奖励栏与契约正文的发放口径、旧指南免费钻石钩、普通国王右键冲突、服务端记录能力/凭证尚未实现，仍是批 1 的硬阻塞。

## 4. 关键去向与旧新差异

| 项目 | 旧出处/证据 | 新路线建议去向 | 状态与阻塞 |
| --- | --- | --- | --- |
| 开局钻石 | `2B9E...:3936` 需 `minecraft:diamond`；`379A...:181` 给 `diamond_block` ×3；`hooked:diamond_hook` 配方 4 钻石；旧八战/深板岩/旧锤均以它为前提 | 新图 `king.wish3` 后才开放 `early.mine`/`early.enhance`；`ore.enabled` 为世界事件（`nodes.csv:13-17`）；旧 `diamond_block` 奖励后移或移除；首单前不出现钻石需求 | 旧图仍要求；`ore.enabled` 世界事件未实现；批 3/4 阻塞 |
| 钩爪 | 旧主线 `4BD631` 任务 `hooked:ender_hook`（:4027），配方经 `hooked:diamond_hook`；旧指南 `4C905` 免费给 `hooked:diamond_hook`（:252） | 新图 `hook.craft`（`nodes.csv:8`）定为木钩锁；第二单后开放其余四类；旧指南免费钻石钩后移/停用，旧领取者不删物 | 旧钩爪链仍为硬前置；旧指南 bypass 未改；批 1 阻塞 |
| 相机/拍立得/耗材 | `29D294`（:3066）给两机 + 4 胶卷 + 32 拍立得相纸 + 3 能力球；该任务不是终焉祖先；配方见 exposure/拍立得 jar | 新图 `start.camera`（:4）直接给旧包两机/相纸/胶卷/能力球，并进入 `king.accept`；首单用拍立得“记录”目标鸡/羊（`king.record` :6） | 旧相机包并入首单；记录能力/凭证未实现；批 1 阻塞 |
| 旧八战 | 8 个任务均为终焉硬祖先；`02F914` → 8 战 → `4447FC` → `7692` → `02E097` | 新图 `early.join` 后以 `opt.colossus`…`opt.abom` 为可选支线（`nodes.csv:111-118`）；主链改为 Sift + 史莱姆王；不再作为终焉前置 | 旧依赖仍存在；批 4 阻塞 |
| 石之心 | `4447FC...:3697` 任务物；配方 `recipes.js:456-466`；材料来自旧八战 | 新图 `opt.deepslate`（`nodes.csv:119`，开放时点提案）保留“原支线激活与配方独立复查”；主线不要求 | 旧配方仍被主线深板岩任务要求；批 4 阻塞 |
| 次元锤 | `7692...:4058` 任务物；配方 `recipes.js:469-477`；旧前置 `4447FC` | 新图 `sift.material` → `sift.crown` → `sift.king_slime` → `sift.hammer`（:45-48）；领到才放行前哨；旧配方移出主线 | 新配方未出现；旧配方仍存在；批 4 阻塞 |
| 阶段证明 | `02E097` / `34D6` / `5EB314` 均为 checkmark；奖励含摄魂升级、照片栏位、能力球、过滤器等 | 新图 `stage.one`（:49）/`stage.two`（:68）/`stage.three`（:80）为事件节点；FTB 只展示；旧档只作映射线索 | 旧图为 checkmark；新事件/节点接入未落实；批 4–6 阻塞 |
| 商店 | `3F8A` 9 任务；3 个旧魂任务 40/2/1；`consume_items: true`；可重复；`071CA` 依赖阶段2证明；7 个奖励表 | 新图 `shop.experimental`（`nodes.csv:69`，可选，`stage.two` 后，仅解锁资格，legacy `071CA`）；保留商店与旧附带权益；旧魂货币改为支线 B 交易货币 | 旧魂停掉后 3 个任务与对应奖励会断；批 A/B 阻塞 |
| 四档摄魂 | `lens_tier_1` ← `02F914`（:946）；`lens_tier_2` ← `02E097`（:2424）；`lens_tier_3` ← `34D6`（:2502）；`lens_tier_4` ← `5EB314`（:2581）；消费者 `ToughnessPhotoHandler.java:65-88`、`VitalStrikeHandler.java:96-101` | 新图 tier1 ← `early.join`（:43）；tier2 ← `stage.one`（:49）；tier3 ← `stage.two`（:68）；tier4 ← `stage.three`（:80）；旧八战不得独占 tier2 | 旧八战仍是 tier2 上游；批 4 阻塞 |
| 永久栏位 | 5 个任务共 9 个 `/curios add photograph @s`：`783C` +1、`42956` +1、`02E097` +1、`34D6` +3、`5EB314` +3 | 新图对应 `tw.castle`（:37）+1、`star.done`（:42）+1、`stage.one`（:49）+1、`stage.two`（:68）+3、`stage.three`（:80）+3；旧沿路合计 9，去重与旧档去重仍需做 | 旧来源与主线绑定；批 3/4 与 V12 阻塞 |
| 复制之魂 | 掉落 5~20、≥200 HP 或首领名单、守门人另发、×1.5；77 项复制黑名单；消费者见第 5 节 | 新图 A/B 线在 `nodes.csv:93-110`；B 线 `b.start` → `b.shelter` → `b.shop` → `b.temple` → `b.enter` → `b.negative` → `b.energy` → `b.print`/`b.clone`（:102-110），但表中没有旧 `copy_soul` 货币/拓印的新物品 ID；旧魂停掉后只能按 B 交易重写；商店/指南/诅咒/滤镜/网络逐项迁移 | 两条掉落路径仍在；B 交易/拓印未落地；批 A/B 阻塞 |
| 老国王/首单 | 旧 FTB 0 个 `dwarfs_tyranny` 引用；DwarfsTyranny jar 有 `DwarfKingEntity`、`SkeletonDwarfKingEntity`、`DwarfVillageStructure` | GPT 首单契约已定：普通国王、地下村、拍主世界地表鸡/羊、交片扣 1 张、木钩锁、服务端凭证/配方锁；需按批 1 实现 | 入口与契约已给出，但服务端/FTB 未实现；批 1 阻塞 |
| Sift/王冠 | 旧王冠配方在 Confluence jar：`confluence:gel` ×20 + `gold_crown` 或 `platinum_crown`；`slime_hook` 不在 ReliableRemover 白名单且在宝藏袋移除表；`slime_crown`/`gel`/`gold_crown`/`ruby` 在白名单 | 新图 `sift.crown`（:46）改吃 Sift 专属材料；`sift.king_slime`（:47）限定 Sift 内终胜；主世界召唤无效；王冠/钩爪/材料需可恢复 | 新配方未出现；`platinum_crown` 与 `slime_hook` 被清理；批 4 阻塞 |

## 5. 复制之魂专题

### 5.1 掉落

- `CopySoulDropHandler.onLivingDrops`（`repo/src/main/java/com/plumejade/lensouls/handler/CopySoulDropHandler.java`）：
  - 条件：`entity.getMaxHealth() < 200f && !BossEntityLoader.isBoss(entity)` 时返回（:33）；即 ≥200 HP 或首领名单豁免（含 `the_gatekeeper` 175 HP、`lensouls:level2_staff_boss` 等）。
  - 过滤：`CopySoulFilter.isDropAllowed`（:39）；实例 `drop_whitelist.json = ["all"]`、`drop_blacklist.json = []`。
  - 数量：`5 + level.random.nextInt(16)`，即 5~20（:59）。
  - 倍率：击杀者为玩家且 `CurseManager.rev(sp, TIMECORE, 14)` 时 ×1.5（:71-78）。
- `GatekeeperSoulDropMixin`（`repo/src/main/java/com/plumejade/lensouls/mixin/compat/GatekeeperSoulDropMixin.java`）：
  - 目标 `cn.leolezury.eternalstarlight.common.entity.living.boss.gatekeeper.TheGatekeeper`（:30）；
  - 注入 `die` 中 `abortFight()` 调用前（:33-40）；
  - 挑战胜利时直接 `spawnCopySoulDrop`（:50-53），因为该路径不走 `LivingDropsEvent`。
- 结论：只关闭 `LivingDropsEvent` 会留下守门人挑战胜利的掉落；两条路径需一起处理。旧魂停掉后，旧存档里已有的魂仍会保留，迁移需单独处理。

### 5.2 消费者

| 消费者 | 行为 | 证据 |
| --- | --- | --- |
| `CopySoulRecipe` | 1 魂 + 任意非魂物品 → 原物品完整副本；原物品保留，只消耗魂；挡下封印魂、魂本身、黑名单物品 | `repo/src/main/java/com/plumejade/lensouls/recipe/CopySoulRecipe.java:30-51,63-88` |
| `ZeroforgeCurse` e1 誓约·燃魂 | 每 30 秒吞噬 1 个魂（物品栏/精妙背包/维度网络）；无魂时饥饿 V + 虚弱 III；反转后停止吞噬与 debuff | `repo/src/main/java/com/plumejade/lensouls/handler/curse/ZeroforgeCurse.java:356-386,389-407` |
| `FilterDamageHandler` bits 滤镜 | 每 64 个魂 +3 伤害；只统计物品栏/盔甲/副手，不统计背包/网络 | `repo/src/main/java/com/plumejade/lensouls/damage/FilterDamageHandler.java:68-72,98-109` |
| `CopySoulSealHandler` / `BeyondDimensionsCompat` | ④折翼沉渊未反转时，给物品栏、背包内容物、维度网络里的魂打 `copy_soul_sealed`；配方层拦截；击杀末影龙反转后解封 | `repo/src/main/java/com/plumejade/lensouls/handler/CopySoulSealHandler.java:32-49,90-108`；`.../reinforce/BeyondDimensionsCompat.java:221-245,377-409` |
| `ResultSlotMixin` | 合成消耗魂时，若佩戴羽·扭曲之人，按魂槽数累加 twist | `repo/src/main/java/com/plumejade/lensouls/mixin/ResultSlotMixin.java:40-55` |
| `CopySoulItem` | 物品栏 tick 中按玩家状态打/摘封印 | `repo/src/main/java/com/plumejade/lensouls/item/CopySoulItem.java:41-47` |
| FTB 商店 | 40/2/1 个魂换能力球抽奖、Tier 2 僵尸刷怪蛋、刷怪蛋选择 | `3f8a...:127,173,217` |
| FTB 游玩须知 | 1 个魂的展示任务（无奖励、默认不消耗） | `5b3c...:595` |
| 复制黑名单 | 77 项；含两机、魂、代币、背包、潜影盒、相册、转换器、Bundle、`#gytrinket:random_build_pool` 等 | `instance/global_packs/required_data/photo_wanderer/data/lensouls/copysoul_filter/copy_blacklist.json` |

未列入的引用：`LensoulsCommand` 的 `/lensouls copysoul` 诊断、创造标签页展示；它们是查询/展示，不是生存消费者。

### 5.3 停旧来源的前置条件

1. 同时停 `CopySoulDropHandler.onLivingDrops` 与 `GatekeeperSoulDropMixin` 的挑战胜利注入；只停一条会留下另一条。
2. 商店 `3F8A` 的 3 个任务（40/2/1）在旧魂停掉后提交不成功；需换成支线 B 交易货币或改任务。否则能力球抽奖、Tier 2 僵尸刷怪蛋、刷怪蛋选择三个奖励会断。
3. 游玩须知 `5B3C` 的 `26805D89F7C0632B` 是旧魂展示任务；旧魂停掉后需改为新交易物或删除。
4. 诅咒 `ZeroforgeCurse` 的 e1 每 30 秒吞噬旧魂；旧魂停掉后，未反转玩家会持续饥饿/虚弱，需迁移到新物品或调整诅咒。`FilterDamageHandler` 的 bits 滤镜按旧魂计数，需改为新物品或新计数。`CopySoulSealHandler` / `BeyondDimensionsCompat` 的封印与网络迁移需按新物品重做或停用。`ResultSlotMixin` 的 twist 计数需按新物品迁移。
5. 旧存档里已有的旧魂与 `copy_soul_sealed` 组件需保留/迁移；不得删物品注册或清背包。

## 6. ID、注册表类型、嵌套包与动态脚本

### 6.1 同名不同类型 / 命名空间漂移

- `confluence:slime_hook`：Confluence jar 同时有 `entity.confluence.slime_hook` 与 `item.confluence.slime_hook`（`assets/confluence/lang/zh_cn.json`）。它还在 `confluence_slimming.js:86` 的宝藏袋移除列表里；`config/reliable_remover/confluence_purge.json:7-91` 的白名单没有它。结论：物品侧会被清理，实体侧仍可能存在；新路线若要用“史莱姆钩”，需按注册表类型分别核对，不应只凭字符串命中。
- `confluence:slime_crown`：在 ReliableRemover 白名单（`confluence_purge.json:9`），配方 `data/confluence/recipe/altar/slime_crown.json` 使用 `confluence:gel` ×20 + `gold_crown` 或 `platinum_crown`。`gold_crown` 在白名单（:64），`platinum_crown` 不在（白名单读取结果：false）；旧配方仍有可用路径，但新路线要改吃 Sift 材料。
- `thedecay:silverblood_heart`：Blackey jar 有 `data/thedecay/dimension/silverblood_heart.json` 与 `dimension_type/silverblood_heart.json`；结构是 `data/thedecay/structure/silverblood_ruins/ruins.nbt` 与 `worldgen/structure/silverblood_ruins.json`。方案里的 `silverblood_heart` 是维度名，不是结构名；阶段三的 Sylvaneth 站点需同时核对维度、结构、实体与入口。
- `plume_summoner` 的 `data/plume_summoner/summon_limits/bosses.json:93-100` 使用 `terra_entity:king_slime`、`terra_entity:eye_of_cthulhu` 等；Confluence 1.2.15 的语言键是 `entity.confluence.king_slime`。这是旧命名空间残留还是另一个实体的别名，需运行时注册表核对；静态审计只能确认字符串不一致。
- 旧图里 `plumestweaks:rift`（`6e8a8a0f6daf81d5.snbt:16`）是随身洞天，不是 `the_sift` 维度；新路线“进入 Sift”不得用旧随身洞天裂隙代替（`docs/流程改写/验收表.md:53`）。
- `dwarfs_tyranny:heart_of_the_stone_music_disc` 与 `lensouls:heart_of_stone` 名称相近、ID 不同；石之心任务/配方只认 `lensouls:heart_of_stone`，不要用矮人音乐碟充数。

### 6.2 嵌套包

`scan.py` 递归读取关键 jar 的 `META-INF/jarjar/` 与 `META-INF/jars/`，共发现 19 个嵌套 jar。包括：

- Confluence 9 个：`DataTip`、`LanguageFixer`、`OpalLight`、`ParticleStorm`、`TheTrackers`、`ThreeDimensionParticle`、`confluence_magic_lib`、`TerraCurio`、`TerraFurniture`；
- lensouls 5 个：`l2core`、`l2library`、`l2menustacker`、`l2serial`、`l2tabs`；
- exposure / exposure_polaroid 各 1 个 `mixinextras`；
- kubejs 3 个：`animated-gif-lib`、`better-advanced-tooltips`、`tiny-java-server`。

因此 `terra_curio:*` 属于 Confluence 嵌套包，不应因顶层 jar 未直接列出就判为缺失。嵌套 jar 的完整名称/大小/SHA-256 见 `summary.json` 与 `inputs.json`。

### 6.3 动态脚本与条件配方

- `confluence_slimming.js`：`ServerEvents.recipes`（:99）、`LootJS.lootTables`（:191）、`EntityEvents.drops`（:200）；它负责白名单外的 confluence 物品清理、宝藏袋剔除与配方补充。静态扫描只确认脚本存在与文本引用，不足以证明运行时注册表最终状态。
- `crystal_forging.js`：`ServerEvents.tags`（:17）、`ServerEvents.recipes`（:32）、`ServerEvents.modifyRecipeResult`（:41）；动态遍历所有有耐久物品，静态扫描不足以枚举最终配方。
- `loot_modifications.js`：`EntityEvents.drops`（:2,177）、`LootJS.lootTables`（:18）、`LootJS.modifiers`（:83）；含随机概率，静态扫描不足以给出确定掉落。
- `terra_curio_acquisition.js`：`LootJS.lootTables`（:51,220）、`LootJS.modifiers`（:90,211）、`EntityEvents.drops`（:181）；含随机概率与村民职业判断。
- 条件配方示例：lensouls jar 的 `data/lensouls/recipe/converter.json` 使用 `neoforge:conditions` 的 `lensouls:config: enableConverterRecipe`；实例 `config/lensouls-common.toml:177` 为 `true`。静态解析需区分“配方存在”与“条件启用”。
- 未验证：KubeJS 事件在运行时的最终增删、ReliableRemover 的最终清理结果、LootJS 概率、FTB 任务对背包/网络物品的取物范围。相关结论在 `summary.json` 中标为 `unknown` 或只在静态层成立。

## 7. 测试输入（cases.csv）

共 192 条，全部 `未测（新图静态；无运行时）`。分布：旧场景 95 条（首单 17、能力窃取 5、委托1/2/3 各 1、三单 5、旧八战 4、阶段一 6、阶段二 16、阶段三 15、末地 10、终焉 2、支线A 1、支线B 2、复制之魂 2、旧档 2、四档摄魂 1、永久栏位 1、商店 1、游玩须知 1、世界矿 1）；新图 81 条逐节点缺失（N001–N081）+ 16 条任选组合与末地先后（K01–K16）。

覆盖：

- **首单反例**：错片、空目标、错能力（胶卷调查）、非鸡/羊目标（牛马猪僵尸）、仅人站结构未拍目标、坏标签、改显示名、未拿相机/耗材耗尽、重复交片/双击/断线/背包满、旧引导抢先要求钻石/钩爪、旧相机/旧钩爪分支、普通国王缺失/死亡/换村、骷髅王/低声望回绝、交互冲突、未交片玩家合成木钩锁、进阶仍锁、工作台/终端/自动合成器取件、同预填 camera_id 的两机、只扣 1 张不拆堆、FTB 离线/换队、重登。
- **任一必需事件缺失**：27 条 gate 用例覆盖首单、三单、Sift/史莱姆王/次元锤、双守卫、荒原三战、阿撒泻勒、派蒙、克眼、吞/脑、墙/山、监守者/深渊之心/幽邃、雷霆之塔两战、The Decay、Sylvaneth/Mirror、Luna、Black、末影龙、神吞/猎影、构造体、心魔、第五阶段；另加 N001–N081 对固定组合下 81 个生效节点逐一禁用，期望终焉不可达。
- **全跳支线**：主线全通但跳过 A/B、旧八战、深板岩、石之心、旧锤、商店、`opt.*` 可选首领、旧魂；新图静态表把这些都列为 `可选`/`opt.*`，期望终焉仍可达。
- **两处二选一**：新图实际有 3 组 ANY（`terra.evil` 吞/脑、`stage.two` 墙/山、`decay.luna` Sylvaneth/Mirror）；旧 gate 覆盖了“整组缺”，K01–K16 覆盖 8 种任选 × 2 种末地先后。任务书写的“两处”与表不一致，需设计方确认是笔误还是 `decay.first` 后两战均必打。
- **末地双顺序**：K01–K16 含龙 → 神吞 → 猎影 → 构造体，与龙 → 猎影 → 神吞 → 构造体；`end.construct` 是 `ALL`，缺任一不可达（旧 gate 的缺神吞/缺猎影用例仍保留）。
- **终章**：`final.shadow` → `final.elder1`/`elder2`/`elder3`/`beast1`/`beast2`，前四阶段/转场不结算，只有第五阶段真胜到 `final.end`。
- **旧魂/商店/旧档**：停旧掉落、旧消费者、商店货币、游玩须知展示、旧档迁移、四档摄魂、9 个永久栏位。

**未做**：新图静态演算只到依赖图；没有启动游戏，没有验证服务端事件/注册表/FTB 实际取物，没有做旧档到新图的运行时迁移，没有做批 8 整跑。

## 8. 各批阻塞与建议

| 批次 | 阻塞/缺证据 | 影响 |
| --- | --- | --- |
| 0 | 本报告完成静态审计；GPT `nodes.csv` 已取得并做静态演算；无运行时数据 | 可交旧图实数、首单反例、新图静态检查；未达到 V0 运行签收 |
| 1 第一单 | 旧 FTB 0 个 `dwarfs_tyranny` 引用；普通国王在地下村、骷髅王无任务 GUI；`start.camera` 旧包两机与契约正文发放口径需统一；拍立得/相纸/记录能力/交片凭证未实现；木钩锁配方与验证未实现；旧 `2B9E`/`379A`/`4BD631` 链仍在；旧指南免费 `hooked:diamond_hook` 未后移 | V1/V2 未测；首单尚未开工 |
| 2 权限 | 实例 `config/lensouls-common.toml:185-187` `mindWorld.enabled = false`；结构分类与运行时搜索未验 | V3 未测；批 2 尚未放行 |
| 3 开局完整段 | 三单、矿物锁、循环委托未进 FTB；旧 `diamond_block` 奖励仍可早领 | V4 未测；批 3 阻塞 |
| 4 阶段一 | 新图给出 `sift.enter`→`sift.material`→`sift.crown`→`sift.king_slime`→`sift.hammer`，但王冠仍是 `confluence:altar` 旧配方（gel + gold/platinum crown）；`slime_hook` 被清理；次元锤新配方未出现；旧八战/石之心/旧锤仍为终焉祖先；`opt.deepslate` 仅“开放时点提案” | V6 未测；批 4 阻塞 |
| 5 阶段二 | 旧 FTB 无 radiation/azazel/paimon/confluence 节点；旧阶段2证明是 checkmark | V7/V8 未测；批 5 阻塞 |
| 6 阶段三 | 旧 FTB 无 deeperdarker/thedecay/harsh_encounters 节点；`silverblood_heart` 维度与 `silverblood_ruins` 结构需分开；新图 `decay.first` 为提案且“两战均必打待确认”；Black/首次末地事件未接 | V9 未测；批 6 阻塞 |
| 7 末地 | 旧终焉要求 5 个末地任务（含紫颂遣使/潜影拟态者/末影守卫）；新图把三战改为 `opt.chorus`/`opt.shulker`/`opt.ender`，但旧图仍为硬前置；`end.construct` 为双前置 `ALL`；`final.shadow`/五阶段/`final.end` 均待制作 | V10 未测；批 7 阻塞 |
| A/B 支线 | 旧魂两条掉落路径仍在；无 B 交易/拓印实现；商店 3 个旧魂任务与游玩须知展示会断；诅咒/滤镜/封印/网络消费者未迁移 | V5/V11 未测；A/B 阻塞 |
| 8 整跑 | 新图静态演算完成：16 条顺序标记路径可达、648 次逐节点禁用失败 0；但无运行时，旧图与新路线未合并 | V12 未测；未达签收 |

### 8.1 待决项（与批 0 相关）

- 批 2 权限：GPT `待决项.md` 标出 Config `273–275`、实例 `lensouls-common.toml:185-187` 的 `mindWorld.enabled = false`；本报告只确认实例值，未改 Config。
- 首单/批 3/4：普通村与地表目标的空间关系、`start.camera` 旧包两机 vs 契约正文、木钩锁配方、旧 `4C905` 免费钻石钩、矿石种类/标签、A/B 线索物补发、同站换地点、Sift 入口/维度可召唤/祭坛/前哨原白取物/双守卫/派蒙终态/墙山副作用均在 P1 列表；本报告只做了静态映射，未替设计拍板。
- 批 6/7：`wenjing/mirage/MirageServer.java:62-80` 的 LOWEST 事件可能在首次末地幻境处取消并转入幻境；Black 资格判定在旧逻辑前；幻境不是终章心魔；双形态/五阶段只按最终胜利；这些是运行时/事件优先级问题，不在批 0 静态结案。
- 复制之魂：GPT `待决项.md` 已注意 `CopySoulDropHandler` 的高血量/名单过滤与 `GatekeeperSoulDropMixin` 挑战胜利另调；`lensouls.compat.mixins.json` 已列 mixin；永恒星光 0.9.0 的 `TheGatekeeper.die` 偏移 99 `abortFight` 与混合包是否命中仍待实测。
- `lensouls.compat.mixins.json` 与 `GatekeeperSoulDropMixin` 的运行时命中率、B 交易/拓印物品 ID、旧魂停掉后的商店/指南/诅咒/滤镜/封印/网络迁移，是批 A/B 的前置。上述待决项关闭前，192 条用例保持 `未测`。

### 建议下一步

1. **GPT**：`nodes.csv` 已交；下一步请把 `提案/沿用提案/开放时点提案/待制作/待接入/待定` 冻结成可实施状态，优先关闭 `decay.first`（两战是否均必打）、`decay.luna`（ANY 是否冗余）、`opt.postwall`（待定）、`final.*`（待制作），并统一 `start.camera` 奖励栏与首单契约正文的发放口径、普通国王/地下村与地表鸡羊目标、旧 `4C905` 免费钻石钩、木钩锁配方、A/B 线索物补发。
2. **Gemini**：继续核实 DwarfsTyranny 的 `DwarfKingEntity`/`SkeletonDwarfKingEntity` 与两座村庄、Exposure 拍立得/相纸、Sift 入口/群系/结构、Confluence 王冠祭坛与 `slime_hook` 物品/实体清理、Radiation/Azazel/Paimon/Blackey 的真实入口与终态；本批已引用其 `首单与Sift.md`/`entrances.csv`，未逐行复核全部外部证据。
3. **DeepSeek 下一轮**：本批已完成新图静态演算；下一轮需在游戏内验证 16 条顺序标记路径、81 个生效节点的服务端事件、旧档迁移去重、复制之魂停源后的消费者全表、旧 FTB 免费钻石钩与相机包时序；在此之前 192 条用例保持 `未测`。

## 9. 证据索引

- 旧图原始文件：`instance/config/ftbquests/quests/chapters/*.snbt`（19 个）、`lang/zh_cn.snbt`、`data.snbt`、`reward_tables/*.snbt`。
- 机器可读：`old_edges.csv`（2053 行事实）、`rewards.csv`（312 行顶层奖励）、`cases.csv`（192 行用例）、`summary.json`（统计、祖先 ID、jar 命中、ID 漂移、动态脚本、新图可达性）、`inputs.json`（输入路径/SHA-256/工作树）。
- 新图输入：`docs/流程改写/GPT/nodes.csv`（137 行，SHA `15190c9d…7088b3c`）、`GPT/首单契约.md`、`GPT/待决项.md`、`Gemini/首单与Sift.md`、`Gemini/entrances.csv`。
- 关键代码：`repo/src/main/java/com/plumejade/lensouls/handler/CopySoulDropHandler.java`、`.../mixin/compat/GatekeeperSoulDropMixin.java`、`.../config/CopySoulFilter.java`、`.../recipe/CopySoulRecipe.java`、`.../handler/CopySoulSealHandler.java`、`.../handler/curse/ZeroforgeCurse.java`、`.../damage/FilterDamageHandler.java`、`.../mixin/ResultSlotMixin.java`、`.../boss/ToughnessPhotoHandler.java`、`.../ability/handler/VitalStrikeHandler.java`。
- 关键实例脚本：`instance/kubejs/server_scripts/recipes.js:456-477`、`.../confluence_slimming.js:86,99-207`、`.../crystal_forging.js:17-56`、`.../loot_modifications.js`、`.../terra_curio_acquisition.js`。
- 关键配置/数据：`instance/config/reliable_remover/confluence_purge.json:7-91`、`instance/global_packs/required_data/photo_wanderer/data/lensouls/copysoul_filter/*.json`、`instance/config/lensouls-common.toml:177,185-187`。

**实际耗时**：单会话内完成，未单独计时；脚本单次复跑约数十秒（含 240 个 jar 哈希与关键 jar 递归扫描）。  
**预计**：第 0 批静态审计 2–3 小时；本轮以实际完成为准。  
**停止点**：批 0 交付完成，未进入批 1。
