# DS-4 · 库存扫描调用链静态梳理

范围：实例 `mods/plumes_ftb_compat-1.0.3.jar`（20 个类，全部 `javap -p -c -constants`）、`beyonddimensions-1.21.1-neoforge-0.7.24.jar`、`sophisticatedbackpacks-1.21.1-3.25.73.2020.jar`、`sophisticatedstorage-1.21.1-1.5.83.2017.jar`、`ftb-quests-neoforge-2101.1.36.jar` 关键类，以及镜魂源码 `reinforce/`、`CopySoulSealHandler`、`ReinforceMenu`、`ZeroforgeCurse`。

证据约定：`javap/`、`javap_ext/`、`javap_v/` 为本目录 `scan.py` 生成的原始反汇编（行号可直接复核）；源码行号相对 `lensouls-template-1.21.1/`。本报告全部为静态结论，未启动游戏、未实测。

---

## 1. 总调用图（按触发源）

```mermaid
flowchart LR
  subgraph FTB[FTB 任务 / plumes_ftb_compat]
    A[玩家物品栏槽位变化] --> L[FTBQuestsInventoryListener#slotChanged]
    L -->|detectionDelay==0| D[FTBQuestsInventoryListener#detect]
    L -->|delay>0| Q[DeferredInventoryDetection#scheduleInventoryCheck]
    Q --> T[DeferredInventoryDetection#tick 每 server tick]
    T --> D
    B[PlayerContainerEvent.Close] --> D
    B --> M[PlumesFTBCompat#lambda$new$0 → rememberOpenMenu]
    C[PlayerContainerEvent.Open] --> M
    D --> S[PlayerInventorySummary#build]
    S --> R[PlayerInventorySummaryMixin TAIL → StorageBridges#collectAll]
    R --> IC[ItemCapabilityBridge#collect]
    R --> BD[BeyondDimensionsBridge#collect]
    D --> TS[Task#submitTask]
    TS --> IT[ItemTaskMixin#submitOnce 仅 consumesResources && stack.isEmpty]
    IT --> CI[consumeFromInventory 41格]
    IT --> EX[StorageBridges#extractMatching]
    EX --> IE[ItemCapabilityBridge#extractMatching]
    EX --> BE[BeyondDimensionsBridge#extractMatching]
    TS -->|非消耗任务| PI[PlayerInventorySummary#getRelevantItems]
  end
  subgraph LS[镜魂]
    RM[ReinforceMenu#broadcastChanges 每20 tick] --> RS[ReinforceInventoryScanner#tally]
    RS --> BDT[BeyondDimensionsCompat#tally]
    RS --> SC[consume 时 Curios 容器 extract]
    RM -->|点击强化| CS[ReinforceInventoryScanner#consume]
    CS --> BDC[BeyondDimensionsCompat#consume]
    ZC[ZeroforgeCurse#onPlayerTick 每tick] --> ZD[tickDevour → hasCopySoul 40tick 缓存 → tally]
    ZD --> RS
    ZD --> CS
    CSS[CopySoulSealHandler#onPlayerTick 每tick/20tick sweep] --> SW[sweep]
    SW --> BS[BeyondDimensionsCompat#sealCopySouls]
  end
```

### 1.1 plumes_ftb_compat 事件注册（`javap/PlumesFTBCompat.javap.txt:7-40`，构造器）

| 事件 | 处理 | 证据 |
| --- | --- | --- |
| `PlayerContainerEvent.Open` | `StorageBridges.rememberOpenMenu(player, menu)` | `javap/PlumesFTBCompat.javap.txt:63-78`（`lambda$new$1`） |
| `PlayerContainerEvent.Close` | `StorageBridges.rememberOpenMenu(player, menu)` **再** `FTBQuestsInventoryListener.detect(player, EMPTY, 0L)` | `javap/PlumesFTBCompat.javap.txt:80-99`（`lambda$new$0`，偏移 17-25、30） |
| `PlayerLoggedInEvent` | `StorageBridges.forget(uuid)` | `javap/PlumesFTBCompat.javap.txt:47-53` |
| `PlayerLoggedOutEvent` | `StorageBridges.forget(uuid)` | `javap/PlumesFTBCompat.javap.txt:55-61` |
| `ServerStoppedEvent` | `StorageBridges.forgetAll()` | `javap/PlumesFTBCompat.javap.txt:42-45` |

注：`PlumesFTBCompat` 的 NeoForge 事件注册在 `ModList.isLoaded("ftbquests")` 为真时执行（`javap/PlumesFTBCompat.javap.txt:17-35`）。

### 1.2 FTB 侧触发源

| 触发 | 频率 | 行为 | 缓存/节流 | 证据 |
| --- | --- | --- | --- | --- |
| 玩家物品栏槽位变化 `slotChanged` | 每次槽位变更（仅 container==`player.getInventory()` 且 slot<41） | `detectionDelay==0` 立即 `detect(player, EMPTY, 0)`；否则 `scheduleInventoryCheck(player, delay)`（delay clamp 0..200） | 延迟按玩家 UUID 记 `System.currentTimeMillis()+delay*50`，`putIfAbsent` 合并同一玩家的重复排队 | `javap_ext/FTBQuestsInventoryListener.javap.txt:53-98`（偏移 58-98）；`javap_ext/DeferredInventoryDetection.javap.txt:66-79` |
| `DeferredInventoryDetection#tick` | 每 server tick（由 FTBQuestsEventHandler 注册的 `TickEvent.SERVER_POST` lambda 调用） | `playerMap` 为空直接返回；到期玩家调用 `detect(player, EMPTY, 0)` 并移出 | 仅在有待检玩家时遍历；每玩家合并为一个到期时间 | `javap_ext/DeferredInventoryDetection.javap.txt:13-64`；`javap_ext/FTBQuestsEventHandler.javap.txt:110-118` |
| `PlayerContainerEvent.Close`（plumes 注册） | 每次关闭容器 | `rememberOpenMenu` + `detect(player, EMPTY, 0)` | 无节流 | `javap/PlumesFTBCompat.javap.txt:80-99` |
| 制作 / 烧炼 | 每次制作/烧炼产出 | `detect(player, stack, 0)`（非空 stack → craftingTasks 分支） | 无节流 | `javap_ext/FTBQuestsEventHandler.javap.txt:287-315` |
| 任务完成 `TeamData.markTaskCompleted` | 每完成一个任务 | 对每个在线成员 `detect(player, EMPTY, task.id)`；`detect` 排除该 task 后遍历其余任务 | 无去重；可能连锁触发新完成 | `javap_ext/TeamData.javap.txt:1911-1979`（偏移 1939-1954 调用 detect） |
| 任务界面提交 `SubmitTaskMessage` | 玩家点击提交（网络包） | `Task#submitTask(teamData, player)` 两参 → 转调三参并传 `ItemStack.EMPTY` | 无节流；服务端 `withPlayerContext` 执行 | `javap_ext/SubmitTaskMessage.javap.txt:23-39, 66-119`；`javap_ext/Task.javap.txt:446-457` |
| 每玩家每 tick `FTBQuestsEventHandler#playerTick` | 每 tick（`TickEvent.PLAYER_POST`） | 若 `autoSubmitTasks` 非空，遍历并仅在 `gameTime % autoSubmitOnPlayerTick()==0` 时 `Task#submitTask(teamData, player)`（EMPTY）；`Task#autoSubmitOnPlayerTick` 默认 0（`Task.javap.txt:436-439`），ItemTask 未覆盖 | 列表懒构建并缓存；默认无任务时每 tick 仅判空返回 | `javap_ext/FTBQuestsEventHandler.javap.txt:244-285, 469-520`；`javap_ext/Task.javap.txt:436-439` |
| `detect` 内部 | 每次触发 | 取 `getSubmitTasks()`（stack 空）或 `getCraftingTasks()`（stack 非空）；`PlayerInventorySummary#build(player)`；遍历任务，跳过 `task.id==传入 id` 且 `canStartTasks` 为真时调用 `task.submitTask(teamData, player, stack)` | 任务列表在 `BaseQuestFile` 懒构建缓存（`clearCachedData` 置空）；`PlayerInventorySummary` 每次 build 清空重建，无跨次缓存 | `javap_ext/FTBQuestsInventoryListener.javap.txt:14-47, 123-153`；`javap_ext/BaseQuestFile.javap.txt:4230-4262`；`javap_ext/PlayerInventorySummary.javap.txt:13-24` |

`getSubmitTasks()` / `getCraftingTasks()` 的过滤谓词（`BaseQuestFile.javap.txt:4230-4262`）：前者对 `getAllTasks()` 流过滤（谓词 lambda 未在本次逐条展开，见 `unresolved.md`）；后者已核实为 `ItemTask && isOnlyFromCrafting()`（`BaseQuestFile.javap.txt:4822-4836`）。

### 1.3 库存摘要与远程存储枚举

- `PlayerInventorySummary#build`（`javap_ext/PlayerInventorySummary.javap.txt:13-24`）：先 `nonEmptyStacks.clear()` / `stacksByItem.clear()`，仅遍历 `player.getInventory().items`（41 格）。
- `PlayerInventorySummaryMixin` 注入点：`@Inject(method="build", at=@At("TAIL"))`（`javap_v/PlayerInventorySummaryMixin.javap_v.txt`）；方法体 `javap/PlayerInventorySummaryMixin.javap.txt:13-40` 调用 `StorageBridges.collectAll(player, consumer)`，consumer 把每个非空 stack 追加进静态 `nonEmptyStacks` 与 `stacksByItem`（`javap/PlayerInventorySummaryMixin.javap.txt:42-68`）。
- `StorageBridges.collectAll`（`javap/StorageBridges.javap.txt:77-105`）：遍历 `getBridges()`（懒初始化，`javap/StorageBridges.javap.txt:11-41`）：恒有 `ItemCapabilityBridge.INSTANCE`；`BeyondDimensionsBridge.create()` 非空时加入。对每个 bridge 调 `collect(player, consumer)`，捕获 `Throwable` 记 warn。无缓存。
- `ItemCapabilityBridge#collect`（`javap/ItemCapabilityBridge.javap.txt:58-102`）：`getCarriers` = `Inventory.items` + `Inventory.offhand` + `CuriosBridge#getEquippedStacks(player)`（`javap/ItemCapabilityBridge.javap.txt:30-56`）；对每个非空 carrier 取 `Capabilities.ItemHandler.ITEM`，遍历 `handler.getSlots()` 对每个非空 stack 调 consumer。**只展开一层**，不递归嵌套背包。
- `CuriosBridge#getEquippedStacks`（`javap/CuriosBridge.javap.txt:111-179`）：`CuriosApi.getCuriosInventory(player)` → `getCurios()` Map → 每个 `ICurioStacksHandler#getStacks()` → 遍历槽位非空 stack；每次新建 `ArrayList`，无缓存。
- `BeyondDimensionsBridge#getStorages`（`javap/BeyondDimensionsBridge.javap.txt:336-415`）：
  1. `DimensionsNet.getNetFromPlayer(player)` → `getUnifiedStorage()`（`javap_ext/DimensionsNet.javap.txt:202-206` 是 `getPrimaryNetFromPlayer` 别名；`208-233` 通过 `PlayerNetIndex.getPrimaryNetId(uuid)` 取主网络 ID；`981-985` 返回字段 `unifiedStorage`，同一网络同一实例）；
  2. 遍历 `player.getInventory().items` 中 `NetedItem` 实例 → `NetedItem.getNet(stack)`（`javap_ext/NetedItem.javap.txt:74-90`：读 `NET_ID_DATA` → `DimensionsNet.getNetFromId(id)`，无权限校验）→ `getUnifiedStorage()`；
  3. `recentHandlers.get(player.getUUID())`（菜单抓取的 `IStackHandler`，见 1.4）。
  去重：`IdentityHashMap` + `Collections.newSetFromMap`（`javap/BeyondDimensionsBridge.javap.txt:338-342`），按对象身份去重。
- `BeyondDimensionsBridge#collect`（`javap/BeyondDimensionsBridge.javap.txt:421-492`）：对每个 storage 调 `IStackHandler#getStorage()`（`javap_ext/IStackHandler.javap.txt:3`，返回 `List<KeyAmount>` 活视图），跳过非 `ItemStackKey`、amount<=0、空 stack，`getReadOnlyStack(key)` 后 `copyWithCount(min(amount, Integer.MAX_VALUE))` 交给 consumer。
- `BeyondDimensionsBridge#extractMatching`（`javap/BeyondDimensionsBridge.javap.txt:501-600`）：同 `getStorages` 遍历；匹配后 `IStackHandler.extract(key, min(amount, remaining), false)`（MethodHandle 签名 `extract(IStackKey,long,boolean)`，`javap/BeyondDimensionsBridge.javap.txt:186-201`），按返回 `KeyAmount.amount` 累计直到达到请求量。
- `ItemCapabilityBridge#extractMatching`（`javap/ItemCapabilityBridge.javap.txt:104-188`）：同 `getCarriers`，对每个匹配槽 `extractItem(slot, min(stackCount, remaining, Integer.MAX_VALUE), false)`，累计返回。

### 1.4 菜单 handler 缓存（recentHandlers）

- `BeyondDimensionsBridge#rememberOpenMenu`（`javap/BeyondDimensionsBridge.javap.txt:235-276`）：`findStorageFields(menu.getClass())` → 反射读取每个字段值，若 `handlerClass.isInstance(value)` 则加入 `recentHandlers.computeIfAbsent(uuid, ...)` 的 Identity 集合。
- `findStorageFields`（`javap/BeyondDimensionsBridge.javap.txt:278-288` + lambda `605-653`）：沿类与父类遍历 `getDeclaredFields()`，收集字段类型可赋给 `IStackHandler` 的字段（`setAccessible(true)`）；结果按 `Class` 缓存在 `menuFieldCache`（无 TTL）。
- `forget(uuid)` / `forgetAll()`（`javap/BeyondDimensionsBridge.javap.txt:290-306`）：分别移除某 UUID 条目 / 清空全部。调用点只有 `PlumesFTBCompat` 的登录/登出/服务器停止（`javap/PlumesFTBCompat.javap.txt:42-61`）。**菜单关闭不清理**（Close 反而再次 `rememberOpenMenu`）。
- 对 BD 终端：`NetTerminalItem#createMenu` 把 `net.getUnifiedStorage()` 传给 `DimensionsCraftMenuTerminal`（`javap_ext/NetTerminalItem.javap.txt:101-162`，偏移 140-161），`DimensionsNetMenu` 的 `storage` 字段类型为 `AbstractUnorderedStackHandler`（`javap_ext/DimensionsNetMenu.javap.txt:25-105`），与 `getStorages` 第 1 步的 `getUnifiedStorage()` 为同一实例 → Identity 去重有效。其它 BD 菜单（如磁铁/馈送器/补货器等）的 `IStackHandler` 字段是否指向设备过滤槽而非网络存储，本次未逐一核对（见 `unresolved.md`）。

### 1.5 任务提交与扣物（ItemTaskMixin）

- 注入：`@Inject(method="submitTask", at=@At("HEAD"), cancellable=true)`（`javap_v/ItemTaskMixin.javap_v.txt`；方法体 `javap/ItemTaskMixin.javap.txt:9-128`）。
- 接管条件（`javap/ItemTaskMixin.javap.txt:11-20`）：仅 `consumesResources()==true && stack.isEmpty()` 时继续；其余情况直接 `return`（不 cancel，走原版）。
- 前置校验（`javap/ItemTaskMixin.javap.txt:21-60`）：`isTaskScreenOnly()` 为真、`checkTaskSequence` 为假、`TeamData.isCompleted` 为真、`TeamData.isLocked` 为真、目标物品或传入物品为 `MissingItem` → `CallbackInfo.cancel()` 后返回。
- 剩余量 `remaining = getMaxProgress() - TeamData.getProgress(task)`（偏移 47-60）；`remaining <= 0` → cancel 返回（`javap/ItemTaskMixin.javap.txt:61-60` 区域，偏移 54-60）。
- 扣物：`consumeFromInventory(player, predicate, remaining)` 只遍历 `Inventory.items`（`javap/ItemTaskMixin.javap.txt:164-235`，偏移 3-10 取 `Inventory.items`）；不足部分 `StorageBridges.extractMatching(player, predicate, remaining - taken)`（偏移 69-78）；累计 `total`（偏移 79-82）；`total>0` → `TeamData.addProgress(task, total)`、`inventory.setChanged()`、`containerMenu.broadcastChanges()`（偏移 87-96）。
- 非消耗任务（`consumesResources()==false`）：mixin 不接管，原版 `ItemTask#submitTask`（`javap_ext/ItemTask.javap.txt:863-978`，偏移 47-124）走 `PlayerInventorySummary.getRelevantItems(itemStack)` → `countMatchingItems` → `TeamData.setProgress`（只检测、不扣物）。由于 `PlayerInventorySummary` 已被 mixin 追加远程 stacks，检测阶段会计入远程存储（背包内容物 + BD 网络）。
- 原版对消耗型任务（`consumesResources()==true` 且非空 stack）走 `insert` 逐槽扣 `Inventory.items`（`javap_ext/ItemTask.javap.txt:772-824`、`863-978` 偏移 127-246），仅主背包；plumes 的 mixin 在 stack 为空（检测/提交）时接管并扩展到远程桥。

### 1.6 镜魂：强化界面与材料统计/扣除

- `ReinforceMenu#broadcastChanges`（`ReinforceMenu.java:167-183`）：服务端每 tick 被容器菜单调用；当 `countsDirty || --refreshTimer <= 0`（`refreshTimer=20`，`ReinforceMenu.java:171-172`）调用 `sendCounts()`。
- `sendCounts`（`ReinforceMenu.java:191-212`）：`ReinforceInventoryScanner.tally(player, materialSet())`（`ReinforceMenu.java:192`）；结果与 `lastSentCounts` 相同则不下发；材料集合按 `ReinforceDataLoader.version()` 缓存（`ReinforceMenu.java:215-230`）。
- `ReinforceInventoryScanner#tally`（`ReinforceInventoryScanner.java:48-69`）：
  - 物品栏 41 格 `add`（`48-55`）；`counts.size() >= wanted.size()` 提前返回（`56`）；
  - `equippedCurios(player)`（`115-125`，遍历 Curios 全部槽位非空 stack）→ 每个 curio 先 `add(counts, curio, wanted)`（顶层物品，`60`）再 `addHandler(curio.getCapability(Capabilities.ItemHandler.ITEM), wanted)`（内容物，`61`）；同样早退（`62`）；
  - `BeyondDimensionsCompat.tally(player, counts, carried(player, inventory, curios), wanted)`（`65-67`）；
  - **不展开物品栏（41 格）里普通容器物品的内容物**，只展开 Curios 槽位物品的 ITEM 能力。
- `ReinforceInventoryScanner#consume`（`ReinforceInventoryScanner.java:76-100`）：物品栏逐槽 `stack.is(item)` → `shrink(1)` → `setChanged()`（`80-88`）；`equippedCurios` 逐个 curio 的 ITEM handler `extract(handler, item)`（`91-95`；`extract` 逐槽 `extractItem(i,1,false)`，`127-135`）；`BeyondDimensionsCompat.consume(player, item, carried)`（`98-99`）。**不扣 Curios 顶层材料本身**。
- `BeyondDimensionsCompat#tally`（`BeyondDimensionsCompat.java:111-127`）：`unifiedStorage(player)`（`440-444` = `getPrimaryNetFromPlayer(player).getUnifiedStorage()`）；遍历 `getStorage()` 活视图，命中 `wanted` 累加；`addKeyAmount` 返回 true 且 `counts.size() >= wanted.size()` 立即 return（`118`）；再遍历 `carried` 中每个 stack 的 `componentEntriesView`（仅 `matter_compress_ball` 的 `ISTACK_SLOTS`，`372-391`），同样早退（`124`）。
- `BeyondDimensionsCompat#consume`（`BeyondDimensionsCompat.java:130-151`）：先网络：按 `slot` 递增调用 `extractBySlot(unified, slot, 1L, false)`（`136-144`），返回量 >0 即 true；再 `carried` 中压缩球 `consumeFromComponent`（`410-429`，复制 entries、扣 1、`setComponentEntries` 回写）。
- `BeyondDimensionsCompat#sealCopySouls`（`BeyondDimensionsCompat.java:174-284`）：`SEALING` 全局可重入保护（`178-181`）；`allNets(player)` = `getAllNetFromPlayer(player)`（`287-299`）；解封方向 `!seal && netHasFeatherMember(player, net)` 跳过（`196`）；网络每条 KeyAmount：快照 → 写前重读 oldLive/newLive → `setAmountByKey(newKey,newLive+moved)` → 回读 gained → `setAmountByKey(oldKey,max(0,oldLive-gained))` → 回读 oldAfter → 失败回滚（`208-255`）；压缩球 entries 重建回写（`259-282`）。

### 1.7 镜魂：CopySoulSealHandler

- `onPlayerTick`（`CopySoulSealHandler.java:114-135`）：每 tick；`phase = tickCount % 20`（`117`）；`phase==0` 计算并写 `SEAL_FLAG`；`phase%10==0`（即 10）再算；其余读 `shouldSeal` 缓存（`119-129`）；`phase!=0` 返回（`131`）；`phase==0` 且 `!seal && !SEALED_IN_CONTAINERS.contains(uuid)` 返回（`133`）；否则 `sweep(player, seal)`（`134`）。
- `onCurioChanged`（`148-155`）：Curios 槽位变化时 `computeSeal` → `SEAL_FLAG.put` 返回 previous → 仅当 previous 非空且与 seal 相同则 return，否则立即 `sweep`。
- `sweep`（`229-272`）：`SWEEPING` 全局可重入保护（`233`）；遍历 `Inventory` 41 格 `applySeal`（`238-241`）；carriers = 41 格非空 + 饰品非空（`244-249`）；每个 carrier `applyInsideHandler`（`250-252`；`handlerOf` `181-189`：优先 Capability，0 槽且命名空间为 `sophisticatedbackpacks` 时反射 `BackpackWrapper.fromStack(stack).getInventoryHandler()`，`202-222`；逐槽仅处理 `CopySoulItem`，copy 后 set/remove 组件，`IItemHandlerModifiable` 走 `setStackInSlot`，`308-340`）；`BeyondDimensionsCompat.sealCopySouls(player, seal, carriers)`（`256`）；finally 维护 `SEALED_IN_CONTAINERS` 与 `SWEEPING`（`262-271`）。
- `onLoggedIn`（`282-287`）：未戴羽毛 → `sweep(player, false)`；`onLoggedOut`/`onClone` → `clear(uuid)`（`137-161`）。

### 1.8 镜魂：ZeroforgeCurse 与 CopySoulItem

- `ZeroforgeCurse#onPlayerTick`（`ZeroforgeCurse.java:1478-1490`）：每 tick，`active(player)` 为真才执行；`tickDevour(player)`（`361-386`）。
- `tickDevour`：`hasSoul = hasCopySoul(player)`（`362`）；有魂且诅咒 e1 激活且 `gameTime % 600 == 0`（`DEVOUR_INTERVAL_TICKS=600`，`98`）→ `consumeCopySoul(player)`（`367-369`）→ `ReinforceInventoryScanner.consume`（`411-413`）。
- `hasCopySoul`（`389-402`）：读 `persisted(player)` 的 `KEY_HAS_SOUL` 缓存，40 tick（`SOUL_CACHE_INTERVAL=40`，`102`）内直接返回；过期调用 `countCopySoul` → `ReinforceInventoryScanner.tally(player, Set.of(COPY_SOUL))`（`405-408`）。
- `CopySoulItem.inventoryTick` 每 tick 调 `CopySoulSealHandler.shouldSeal(player)`（`CopySoulItem.java:41`，来自 `source_refs.csv`）。

---

## 2. 是否证实存在持续轮询（逐模块结论）

| 模块 | 结论 | 依据 |
| --- | --- | --- |
| `plumes_ftb_compat` + FTB 任务库存检测 | **未证实**存在每 tick 全量库存轮询；已证实为事件驱动（槽位变化/容器关闭/制作/烧炼/任务完成连锁/界面提交）触发 `detect` → `build` → `collectAll` 全量远程遍历 | `javap_ext/FTBQuestsInventoryListener.javap.txt:53-98`、`123-153`；`javap/PlumesFTBCompat.javap.txt:80-99`；`javap/PlayerInventorySummaryMixin.javap.txt:13-40` |
| FTB `FTBQuestsEventHandler#playerTick` | **已证实**每玩家每 tick 存在方法调用；但仅当 `autoSubmitTasks`（`autoSubmitOnPlayerTick()>0`）非空才进入循环，`Task` 默认返回 0（ItemTask 未覆盖）→ 默认配置下不触发库存扫描/扣物 | `javap_ext/FTBQuestsEventHandler.javap.txt:244-285, 469-520`；`javap_ext/Task.javap.txt:436-439` |
| FTB `DeferredInventoryDetection#tick` | **已证实**每 server tick 调用；`playerMap` 为空即返回，仅待检玩家到期时 `detect`；每玩家合并排队 | `javap_ext/DeferredInventoryDetection.javap.txt:13-64` |
| 镜魂强化界面 `ReinforceMenu` | **已证实**界面打开期间每 20 tick（或 dirty）一次 `tally`（全三容器）；无界面时不运行 | `ReinforceMenu.java:167-183, 191-212`；`ReinforceInventoryScanner.java:48-69` |
| 镜魂 `CopySoulSealHandler` | **已证实**每 tick 读缓存；每 10 tick 刷新 `SEAL_FLAG`；每 20 tick（且戴羽毛或曾封过容器）`sweep` 全容器 + 所有网络；Curios 变化即时触发 | `CopySoulSealHandler.java:114-135, 148-155, 229-272` |
| 镜魂 `ZeroforgeCurse` | **已证实**每 tick 入口；40 tick 缓存过期后一次 `tally`（含 BD 网络）；每 600 tick 一次 `consume`（有魂且诅咒激活） | `ZeroforgeCurse.java:98, 102, 361-402, 1478-1490` |
| 超越维度自身 `DimensionsNet#onServerTick` | 存在每 tick 方法（增加 `currentTime`、按 `crystalGenerateTime*20` 生成水晶、`setDirty`），与库存扫描无关；本次未发现 BD 自身每 tick 遍历 `getStorage()` | `javap_ext/DimensionsNet.javap.txt:987-1014`（`onServerTick` 起始段） |

---

## 3. 重复遍历 / 重复计数判定

1. **同一网络在 `BeyondDimensionsBridge#getStorages` 内**：主网络、同网络的 `NetedItem`、终端菜单的 `UnifiedStorage` 都指向 `DimensionsNet.unifiedStorage` 同一实例（`DimensionsNet.javap.txt:981-985`；`NetTerminalItem.javap.txt:140-161`），`IdentityHashMap` 去重有效，**同一网络不会被重复计数**。但 `recentHandlers` 若抓到设备菜单的其它 `IStackHandler`（非 `UnifiedStorage`），会作为额外存储被计入/扣除（未逐一核对 BD 全部菜单，见 `unresolved.md`；`risks.csv` R-04/R-06）。
2. **同一精妙背包**：`ItemCapabilityBridge#getCarriers` 只列出顶层 carrier（物品栏 41 格 + 副手 + Curios 顶层），对每个 carrier 只读一层内容物，不递归；同一背包实例不会同时出现在两处（不重复）。嵌套背包内容物不被计入（漏计，R-09）。
3. **FTB 检测 vs 镜魂强化**：`PlayerInventorySummary` 原版只 41 格，mixin 追加远程 stacks（不含 41 格重复）；镜魂 `tally` 另走 41 格 + Curios 顶层 + Curios 内容物 + BD；两者是**不同模块的独立遍历**，不在同一调用栈内重复计数，但同一玩家同一网络会在不同触发源下被多次遍历（R-19）。
4. **FTB 提交 vs 检测**：非消耗任务检测走 `PlayerInventorySummary`（含远程）；消耗型任务提交走 `ItemTaskMixin`（41 格 + 桥）；两套口径不同（R-08/R-09）。
5. **同一网络在镜魂内部**：`tally` 与 `consume` 都各自重新获取 `unifiedStorage` 并扫描 `getStorage()`；无缓存，属独立调用（R-16/R-17）。

---

## 4. 权限与扣物要点（摘要，明细见 `risks.csv`）

- **超越维度网络权限**：`NetedItem.getNet` 与 `NetTerminalItem.createMenu` 只按 `NET_ID_DATA` 取 `DimensionsNet.getNetFromId(id)`，无成员/权限校验（`NetedItem.javap.txt:74-90`、`NetTerminalItem.javap.txt:101-162`）；`BeyondDimensionsBridge#getStorages` 用该网络读取/扣除（`BeyondDimensionsBridge.javap.txt:336-415, 501-600`）。`DimensionsNet.getPlayers()` 仅返回 `players` Set（`DimensionsNet.javap.txt:710-714`）。
- **recentHandlers 持久化**：菜单关闭不清（Close 反而 `rememberOpenMenu`），仅登录/登出/服务器停止清理（`PlumesFTBCompat.javap.txt:42-99`；`BeyondDimensionsBridge.javap.txt:290-306`）。
- **镜魂封印共享网络**：`sealCopySouls` 遍历 `getAllNetFromPlayer` 的所有网络直接按键迁移；解封时 `netHasFeatherMember` 只检查在线成员（`BeyondDimensionsCompat.java:194-196, 302-318`）；多步读-改-写非原子（`224-255`）。
- **任务扣物**：`ItemTaskMixin#submitOnce` 先扣后 `addProgress`（`ItemTaskMixin.javap.txt:112-166`），无回滚；`consumeFromInventory` 只 41 格（`164-235`）。

