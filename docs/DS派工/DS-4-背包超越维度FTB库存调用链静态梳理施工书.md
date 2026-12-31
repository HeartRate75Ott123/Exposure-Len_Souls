# DS-4 · 背包 / 超越维度 / FTB 库存调用链静态梳理施工书

执行前请先读 [DS-0 总纲与审计留痕规范](DS-0-总纲与审计留痕规范.md) 及 [摄影奇境·近期开发纲领](../摄影奇境·近期开发纲领.md) 末尾「精妙背包、超越维度与 FTB 任务」节。

- **输出目录**：`E:/volans/Documents/GitHub/lensouls/lensouls-template-1.21.1/docs/审计留痕/DS-4-库存扫描调用链审计/`
- **目标**：通过真实字节码（`javap -p -c`）与源码核查，厘清精妙背包、超越维度、Curios、FTB 任务与镜魂强化之间的真实调用链与触发时机，判定是否**真存在**重复轮询/重复遍历/多人权限越界风险，并给出可执行的实机测速方案。**禁止在无证据时断言存在持续轮询**。

## 1. 扫描范围（严格只读）

### A. 实例模组 JAR（必须用 `javap -p -c` 核对真实字节码）
1. `mods/plumes_ftb_compat-1.0.3.jar` 全部 20 个类（重点）：
   - Mixin：`ItemTaskMixin`、`PlayerInventorySummaryMixin`、`TeamDataMixin`、`QuestCompletionContextMixin`、`WrappedQuestCacheMixin`、`ChapterPanelMixin`、`RewardButtonMixin`、`EditObjectMessageMixin`
   - 存储桥接：`StorageBridge`、`StorageBridges`、`BeyondDimensionsBridge`、`CuriosBridge`、`ItemCapabilityBridge`
   - 辅助：`IndexedQuest`、`AutoClaimContext`、`PlumesFTBCompat`
2. 对照被调目标签名：
   - `mods/[超越维度] beyonddimensions-1.21.1-neoforge-0.7.24.jar`
   - `mods/[精妙背包] sophisticatedbackpacks-1.21.1-3.25.73.2020.jar`
   - `mods/[精妙存储] sophisticatedstorage-1.21.1-1.5.83.2017.jar`
   - `mods/[魔改][FTB 任务] ftb-quests-neoforge-2101.1.36.jar`

### B. 镜魂主仓库源码（逐行引用文件与行号）
1. `src/main/java/com/plumejade/lensouls/reinforce/`（全部文件，重点 `ReinforceInventoryScanner.java`、`BeyondDimensionsCompat.java`、`ReinforceHelper.java`、`ReinforceSearchContext.java`）
2. `src/main/java/com/plumejade/lensouls/handler/CopySoulSealHandler.java`
3. 任何其他检索到 `sophisticated` / `beyonddimensions` / `Capabilities.ItemHandler` / `ItemStackHandler` / `inventoryMenu` 的类（用 `scan.py` 自动扫出清单）。

## 2. 必须查清的 5 个核心问题

1. **真实触发时机**：每条入口分别挂在什么事件/回调上（`ServerTickEvent` 周期扫描？每 N tick？容器变更？打开 GUI？FTB 任务检测？任务提交？强化扣除？）。给出精确类名、方法名与频率。
2. **缓存与节流现状**：各自是否已有缓存、TTL、搜索上下文复用或脏标记？什么时候失效？
3. **重复遍历 / 重复计数风险**：同一个精妙背包或超越维度网络是否会同时被 `ItemCapabilityBridge`、`BeyondDimensionsBridge`、`CuriosBridge`、`ReinforceInventoryScanner`、`CopySoulSealHandler` 重复枚举槽位？
4. **多人权限与共享网络隔离**：超越维度网络读取/提取时是否校验当前玩家 UUID / 队伍权限？是否存在串用他人网络或绕过权限的风险？
5. **检测 vs 实扣一致性**：任务提交、强化扣除时是否重新按当前库存和权限核验？在嵌套背包、切换背包、材料不足、重复提交时是否存在重扣、漏扣或复制风险？

## 3. 输出文件与要求

输出目录：`docs/审计留痕/DS-4-库存扫描调用链审计/`

除 `scan.py`（自动运行 `javap` 提取签名并扫描源码关键引用，汇总统计）、`inputs.json`（含上述各 JAR 与源码文件哈希）、`unresolved.md`、`AUDIT.md` 外，必须产出：

### ① `inventory_callgraph.md`
- 按触发源分组画 Mermaid `flowchart LR` 或缩进调用树（注明每个节点的类、方法、触发频率、缓存策略）。
- 明确给出「**是否证实存在持续轮询**」的逐模块结论（`已证实` / `未证实` / `需运行时验证`）。

### ② `risks.csv`
固定列顺序：
`risk_id,module,category,severity,trigger,class_and_method,finding,evidence_source,suggested_fix_direction,needs_runtime_verify`
- `category` 枚举：`POLLING_OVERHEAD` / `DUPLICATE_TRAVERSAL` / `DUPLICATE_COUNT` / `PERMISSION_CHECK` / `CONSUME_CONSISTENCY` / `CACHE_INVALIDATION` / `OTHER`
- 每条风险**必须**引用真实类名 + 方法名 + 行号或字节码指令证据，禁止空谈建议。

### ③ `benchmark_plan.md`
- 设计 4 个场景的实机对照采集方案：
  1. 空闲站立（含/不含满载精妙背包与超越维度网络）
  2. 打开背包 / 超越维度终端
  3. FTB 任务检测与提交（含可重复提交 / 材料不足）
  4. 镜魂次元强化界面打开与扣除
- 明确记录指标（调用次数 / 扫描槽位数 / 单次耗时 p50 & p95 / 误扣率）、以及**在什么数据门槛下建议原地优化 vs 抽出共用接口 vs 合并模组**。
