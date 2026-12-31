# DS-4 · 审计交接单（AUDIT）

任务：精妙背包 / 超越维度 / Curios / FTB 任务 / 镜魂强化 的库存扫描调用链只读静态审计。
输出目录：`E:/volans/Documents/GitHub/lensouls/lensouls-template-1.21.1/docs/审计留痕/DS-4-库存扫描调用链审计/`。

## 1. 重跑命令与预期退出码

```powershell
pwsh -NoProfile -Command "python 'E:/volans/Documents/GitHub/lensouls/lensouls-template-1.21.1/docs/审计留痕/DS-4-库存扫描调用链审计/scan.py'"
# 或显式传参：
pwsh -NoProfile -Command "python 'E:/volans/Documents/GitHub/lensouls/lensouls-template-1.21.1/docs/审计留痕/DS-4-库存扫描调用链审计/scan.py' --instance 'E:/programs/PCL2/.minecraft/versions/【摄影奇境】Photo Wanderer' --repo 'E:/volans/Documents/GitHub/lensouls/lensouls-template-1.21.1' --out 'E:/volans/Documents/GitHub/lensouls/lensouls-template-1.21.1/docs/审计留痕/DS-4-库存扫描调用链审计'"
```

预期退出码 `0`；任一输入 JAR/源码缺失、javap 失败会打印 `SCAN FAILED: ...` 并以 `1` 退出。脚本只读实例 `mods/` 与仓库源码，只写本输出目录；输出按主键排序；`inputs.json` 的 `scanned_at` 为唯一时间戳字段（重跑会变）。

`scan.py` 生成：`inputs.json`、`javap/*.javap.txt`（plumes 20 类）、`javap_v/*.javap_v.txt`（8 个 Mixin 的 `-v` 注解）、`javap_ext/*.javap.txt`（17 个第三方关键类）、`javap_signatures.csv`、`mixin_annotations.csv`、`source_refs.csv`、`risk_anchor_check.csv`、`scan_summary.json`。手写交付物：`risks.csv`、`inventory_callgraph.md`、`benchmark_plan.md`、`unresolved.md`、本文件。

## 2. 总数守恒核对（本轮实际运行值）

- 输入指纹：`inputs.json` 共 36 条 = 5 个 JAR（plumes_ftb_compat、beyonddimensions、sophisticatedbackpacks、sophisticatedstorage、ftb-quests）+ 31 个镜魂源码文件（reinforce 目录 26 个 `.java` + CopySoulSealHandler、ReinforceMenu、ZeroforgeCurse、LenSouls、CopySoulItem）；缺失 0。
- plumes 类：20 = 8 个 Mixin（ItemTaskMixin、PlayerInventorySummaryMixin、TeamDataMixin、QuestCompletionContextMixin、WrappedQuestCacheMixin、ChapterPanelMixin、RewardButtonMixin、EditObjectMessageMixin）+ 5 个存储桥接/接口（StorageBridge、StorageBridges、BeyondDimensionsBridge、CuriosBridge、ItemCapabilityBridge）+ 7 个辅助（IndexedQuest、AutoClaimContext、PlumesFTBCompat、MixinPlugin、CachedTextOverlay、ClientSetup、RegisteredSidebarButtonAccessor）；未分类 0。
- plumes `javap` 解析：74 个方法、2115 条指令行；Mixin `@Inject` 注解 12 条（8 个 Mixin 共 12 个注入点，与注解提取一致）。
- 源码引用扫描：`src/main/java` 全部 786 个 `.java` 文件，命中 219 条 `source_refs.csv`（未命中的文件/行不参与本审计结论）。
- 风险：`risks.csv` 20 条（R-01..R-20）；`risk_anchor_check.csv` 共 61 个锚点，通过 61、失败 0（`scan_summary.json` 的 `anchors_failed=0`）。
- 未决：`unresolved.md` 10 条待核 + 4 条已确认异常处理记录；锚点缺失 0。

## 3. 人工抽检锚点（10 条）

| # | 风险 ID | 目标字段值 | 原文件精确位置 |
| --- | --- | --- | --- |
| 1 | R-01 | `slotChanged` 在 `detectionDelay==0` 立即 `detect(player, EMPTY, 0)`；否则 `scheduleInventoryCheck(player, clamp(delay,0,200))` | `javap_ext/FTBQuestsInventoryListener.javap.txt:53-98`（偏移 58-98） |
| 2 | R-01 | `PlayerInventorySummaryMixin` 在 `build` 的 `TAIL` 注入，调 `StorageBridges.collectAll(player, consumer)` | `javap_v/PlayerInventorySummaryMixin.javap_v.txt`（`@Inject(method=["build"], at=[@At(value="TAIL")])`）；`javap/PlayerInventorySummaryMixin.javap.txt:13-40` |
| 3 | R-02 | `PlayerContainerEvent.Close` 处理调 `StorageBridges.rememberOpenMenu` 后再调 `FTBQuestsInventoryListener.detect(player, EMPTY, 0L)` | `javap/PlumesFTBCompat.javap.txt:80-99`（偏移 17-30） |
| 4 | R-04 | `getStorages` 用 `IdentityHashMap` + `Collections.newSetFromMap` 按对象身份去重 | `javap/BeyondDimensionsBridge.javap.txt:336-415`（偏移 0-10，行 338-342） |
| 5 | R-05 | `NetedItem.getNet(stack)` 只读 `NET_ID_DATA` → `DimensionsNet.getNetFromId(id)`，无成员/权限校验 | `javap_ext/NetedItem.javap.txt:74-90` |
| 6 | R-06 | `findStorageFields` 沿类与父类遍历 `getDeclaredFields()`，收集可赋给 `IStackHandler` 的字段并 `setAccessible(true)`；`recentHandlers` 仅在登出/登录/服务器停止清理 | `javap/BeyondDimensionsBridge.javap.txt:605-653`；`javap/PlumesFTBCompat.javap.txt:42-61` |
| 7 | R-07 | `submitOnce` 先 `consumeFromInventory`/`StorageBridges.extractMatching`，再 `TeamData.addProgress`；无回滚 | `javap/ItemTaskMixin.javap.txt:9-128`（偏移 112-166） |
| 8 | R-11 | 解封时 `!seal && netHasFeatherMember(player, net)` 跳过；`netHasFeatherMember` 只遍历 `getPlayers()` 中在线玩家（`playerList.getPlayer(uuid)`） | `BeyondDimensionsCompat.java:194-196`；`BeyondDimensionsCompat.java:302-318` |
| 9 | R-13 | `consume` 按递增 `slot` 调用 `extractBySlot(unified, slot, 1L, false)`，遍历 `getStorage()` 活视图 | `BeyondDimensionsCompat.java:136-144` |
| 10 | R-14 | `tally` 在 `counts.size() >= wanted.size()` 时提前返回（物品栏后/Curios 后/BD 每个条目后） | `ReinforceInventoryScanner.java:56, 62`；`BeyondDimensionsCompat.java:118, 124` |

附加核对点：`ReinforceMenu.java:171-176`（`refreshTimer=20` 周期 `tally`）；`ZeroforgeCurse.java:389-402`（40 tick 缓存后 `tally`）；`javap_ext/DimensionsNet.javap.txt:710-714`（`getPlayers()` 仅返回 `players` Set）；`javap_ext/DimensionsNet.javap.txt:981-985`（`getUnifiedStorage()` 返回字段实例）。

## 4. 已知静态局限

- 运行期数据未采集：未启动游戏，所有耗时/MSPT/误扣率/重复计数率为待测；`benchmark_plan.md` 仅方案。
- 反射与运行期 API 变化：BD 与精妙背包通过反射/MethodHandle 调用，`invoke` 捕获异常返回 null（`BeyondDimensionsCompat.java:463-469`），静态无法确认运行期符号与行为。
- BD 菜单字段来源未逐一核对：`recentHandlers` 抓取的 `IStackHandler` 字段除 `DimensionsNetMenu`（`UnifiedStorage`）外，其它设备菜单（磁铁/馈送器/补货器/泵/接口/熔炉/漏斗）未反汇编，过滤槽是否被当作存储待核。
- FTB 任务配置未读：`autoSubmitOnPlayerTick>0` 的 ItemTask 是否存在、`submitTasks`/`craftingTasks` 实际数量未统计。
- 精妙存储与 Curios 未逐类反汇编：只按关键词扫描类名引用；`ItemCapabilityBridge` 走通用 `Capabilities.ItemHandler.ITEM`，哪些物品作为 carrier 由运行期能力决定。
- 未核实 Curios 槽位顶层 `CopySoulItem` 的 `inventoryTick` 是否被调用（封印覆盖边界）。
- 未读 `.dsh-meow/memory.db`（红线）。

## 5. 已做 / 未做清单

**已做**
- 读取并遵守 DS-0、DS-4、开发纲领末尾「精妙背包、超越维度与 FTB 任务」节。
- 对 `plumes_ftb_compat-1.0.3.jar` 全部 20 个类执行 `javap -p -c -constants`；对 8 个 Mixin 额外执行 `javap -p -v` 提取 `@Inject` 注解；保存原始输出到 `javap/`、`javap_v/`。
- 反汇编并保存 17 个第三方关键类（FTB 9、超越维度 6、精妙背包 2）到 `javap_ext/`，核对 `slotChanged`、`detect`、`build`、`submitTask`、`markTaskCompleted`、`getStorages`、`NetedItem.getNet`、`NetTerminalItem.createMenu`、`BackpackWrapper.fromStack/getInventoryHandler` 等。
- 逐行核对镜魂 `ReinforceInventoryScanner`、`BeyondDimensionsCompat`、`ReinforceSearchContext`、`ReinforceHelper`、`CopySoulSealHandler`、`ReinforceMenu`、`ZeroforgeCurse` 相关段落。
- 产出 `inventory_callgraph.md`（调用链/触发时机/缓存/重复遍历/权限/轮询结论）、`risks.csv`（20 条，含类名方法名与证据锚点）、`benchmark_plan.md`（4 场景 + 门槛）、`unresolved.md`、`AUDIT.md`、`scan.py`、`inputs.json`。
- 运行 `scan.py` 两次：第一次无 risks 时生成输入与证据；第二次校验 20 条风险的 61 个锚点，全部通过（`anchors_ok=61, anchors_failed=0`）。

**未做**
- 未修改任何代码/JAR/配置，未 commit/push，未启动或杀死游戏/Java 进程，未读 `.dsh-meow/memory.db`。
- 未实机测速、未采集 JFR/Spark 数据、未做误扣/漏扣/重复计数的运行期验证。
- 未反汇编 `sophisticatedstorage`、`Curios`、BD 其余设备菜单类的完整方法体（仅关键词类名扫描）。
- 未解析 FTB 任务数据包（实例任务配置）与存档 NBT。
- 未对 `plumes_ftb_compat` 以外的 JAR 做全类 `javap`（只覆盖施工书点名的关键类）。
