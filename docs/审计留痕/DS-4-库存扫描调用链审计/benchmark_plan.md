# DS-4 · 实机测速与对照方案

本方案只设计采集与判定口径；本次审计未启动游戏、未改任何 JAR/源码、未采集运行期数据。所有“已证实”均为字节码/源码静态结论。

## 1. 场景与对照组

四个场景各跑 4 个库存基线（A→D），每个基线 3 轮、每轮 ≥300 次操作、先预热 100 次：

| 基线 | 内容 | 用途 |
| --- | --- | --- |
| A 空载 | 41 格空（仅快捷栏 1 个无关物品）、无背包、无网络、无任务提交 | 底噪/基线 |
| B 精妙背包满载 | 佩戴/持有精妙背包 2 个（每个满槽、含 1 层嵌套背包测试），Curios 饰品槽 8 件 | 背包内容物遍历 |
| C 超越维度网络满载 | 主网络 + 1 个 NetedItem 绑定网络 + 1 个压缩球；条目 1 万与 5 万两档 | 网络 `getStorage()` 遍历/扣除 |
| D 组合 | B + C + 打开终端菜单 + 多个任务（含消耗/非消耗/自动提交） | 最坏情况 |

## 2. 场景操作脚本

1. **空闲站立**：进入世界后静止 120 s（A/B/C/D 各一次）；记录 MSPT（`/tick query` 或 Spark）、GC、`FTBQuestsEventHandler#playerTick`、`DeferredInventoryDetection#tick`、`CopySoulSealHandler#onPlayerTick`、`ZeroforgeCurse#onPlayerTick` 的调用次数。
2. **开包 / 打开超越维度终端**：每 2 s 打开/关闭一次，持续 60 s（30 次开关）；含 10 次整理（shift 点击移动 1 组物品）。记录 `slotChanged`、`PlayerContainerEvent.Open/Close`、`detect`、`PlayerInventorySummary#build`、`StorageBridges#collectAll`、`ItemCapabilityBridge#collect`、`BeyondDimensionsBridge#collect` 的调用次数与每次耗时。
3. **FTB 任务检测与提交**：准备 3 个 ItemTask：非消耗（持有即完成）、消耗（`consumesResources=true`，需求 64）、`submitItemsOnInventoryChange=false` 的界面提交任务；分别执行：① 仅持有（检测）② 点击提交（界面）③ 移动物品触发 `slotChanged` 检测 ④ 材料不足（库存 32/需求 64）⑤ 重复点击提交 ⑥ 关闭容器（Close 事件）。记录每次 `submitTask`、`consumeFromInventory`、`StorageBridges#extractMatching`、`addProgress` 的调用与库存前后差值。
4. **镜魂次元强化界面**：右键次元锤打开界面，选中目标，放置 3 种强化材料（分别在物品栏、Curios 背包内容物、超越维度网络、压缩球）；静止 60 s 观察每 20 tick 的 `ReinforceMenu#broadcastChanges` → `tally`；点击强化 30 次（材料足够/不足/重复材料各 10 次）；记录 `tally`、`consume`、`BeyondDimensionsCompat#consume`、`extractBySlot` 调用次数与耗时。

## 3. 采集指标

| 指标 | 定义 | 采集方式 |
| --- | --- | --- |
| 调用次数 | 每场景每基线的 `detect` / `build` / `collectAll` / `collect` / `extractMatching` / `tally` / `consume` / `sweep` 调用次数 | JFR `jdk.ExecutionSample` 方法采样 + `jfr print` 统计；plumes 的 DEBUG 日志 `item task {} submitted {} from inventory, {} from remote storage`（`javap/ItemTaskMixin.javap.txt:190-231`） |
| 扫描槽位数 | 单次调用的槽位/条目数：`41 + 副手 1 + Curios 槽位数 + Σcarrier 的 handler.getSlots() + Σ网络 getStorage().size() + Σ压缩球 entries`（按方法分别记） | JFR 采样结合库存快照手工核算；`/data get` 或容器界面截图计数 |
| 单次耗时 p50/p95 | 每次 `collectAll` / `build` / `tally` / `sweep` 的 wall-clock 耗时，取 p50、p95、p99 | JFR `jdk.ExecutionSample` 仅给采样占比；精确单次耗时需在测试分支加 `System.nanoTime()` 探针（不在本次只读改动范围），或用 async-profiler `--wall` 采样 |
| MSPT | 每 tick 服务器耗时（ms）与 95 分位 | `/tick query`（NeoForge 1.21.1 自带）、Spark `/spark profiler`、`/spark tickmonitor` |
| 误扣率 | `|实际库存扣除量 - TeamData 进度增量| > 0` 的提交次数 / 总提交次数 | 每次提交前后快照主背包、Curios 顶层、背包内容物、网络条目、压缩球；用 `/data get` 或日志导出 |
| 漏扣率 | 库存足够但进度增量 < 需求、或任务未完成的比例 | 同上 |
| 重扣率 | 库存扣除量 > 进度增量、或同一材料被多次扣除的比例 | 同上 |
| 重复计数率 | 检测显示持有量 > 实际唯一物品总数（跨容器求和）的比例 | 检测前手动汇总各容器数量与 `PlayerInventorySummary`/`tally` 结果比对 |

## 4. 采集命令（PowerShell 7 / 游戏内）

```powershell
# JFR 采集（在游戏进程运行时，记录 60 秒）
jcmd <PID> JFR.start name=ds4 settings=profile duration=60s filename=E:/tmp/ds4.jfr
jcmd <PID> JFR.stop name=ds4
jfr summary E:/tmp/ds4.jfr
jfr print --events jdk.ExecutionSample E:/tmp/ds4.jfr | Select-String 'plumesftbcompat|ReinforceInventoryScanner|BeyondDimensionsCompat|CopySoulSealHandler|FTBQuestsInventoryListener|PlayerInventorySummary'
```

```text
# 游戏内
/tick query
/spark profiler start --timeout 60
/spark tickmonitor --threshold 0.5
```

日志：将 `plumes_ftb_compat` 的 logger 级别调为 DEBUG（log4j2 配置，不改 JAR），可看到 `ItemTaskMixin` 的远程提交日志（`item task {} submitted {} from inventory, {} from remote storage`）。镜魂侧无对应统计日志，需靠 JFR/Spark 与库存快照核算。

## 5. 判定门槛（是否值得合包）

以 `20 ms/tick` 为预算、单次调用 `p95` 与 tick 占比为准（需同一基线 3 轮一致）：

| 实测结果 | 建议 |
| --- | --- |
| `p95(collectAll/detect) <= 0.5 ms` 且每秒触发 <= 5 次、tick 占比 < 2% | 不值得合包；保持现状，只修风险（权限/一致性） |
| `0.5 ms < p95 <= 2 ms` 或每秒触发 6–20 次，或 tick 占比 2%–5% | 原地优化：同 tick 合并 detect、Close 时 forget、缓存 `PlayerInventorySummary`、早退/按需查询修正 |
| `2 ms < p95 <= 5 ms` 或 tick 占比 5%–10%，或多个模块（plumes/镜魂强化/封印）各自扫描同一网络 | 抽出共用「按玩家枚举容器」Java 接口与只读统计缓存，保留任务与强化各自规则 |
| `p95 > 5 ms` 或 tick 占比 > 10%，且跨模块重复遍历占总扫描耗时 >= 50% | 评估合并模组/重写桥接（需同时核算版本适配与维护成本）；未达此门槛不合并 |

误扣/漏扣/重扣判定：任意一项 > 0 次即不通过（无论耗时）；重复计数率 > 0 即不通过。所有门槛以 `A` 基线为对照、`D` 组合为上限。

## 6. 记录模板

| 场景 | 基线 | 轮次 | 操作次数 | 调用次数 | 扫描槽位/条目 | p50(ms) | p95(ms) | MSPT p95 | 误扣 | 漏扣 | 重扣 | 重复计数 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 空闲 | A/B/C/D | 1-3 | - | | | | | | - | - | - | - |
| 开包 | A/B/C/D | 1-3 | 30 开关 + 10 整理 | | | | | | - | - | - | - |
| 任务 | A/B/C/D | 1-3 | 6 子场景 ×50 | | | | | | | | | |
| 强化 | A/B/C/D | 1-3 | 30 次点击 + 60s 静止 | | | | | | | | | - |

结果表需保存原始 JFR/日志与快照（不入本审计目录亦可，路径记录在实验记录中）。
