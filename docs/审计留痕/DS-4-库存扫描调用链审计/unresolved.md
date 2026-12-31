# DS-4 · 异常与待核清单（unresolved）

本清单记录静态审计中未能闭环的点；`scan.py` 不吞异常（任何读取/解析失败会以非 0 退出并打印原因），本轮运行成功，无读取失败文件。

## 1. 待核（需要后续静态或运行期证据）

1. **BD 菜单 `IStackHandler` 字段来源未逐一核对**：`BeyondDimensionsBridge#rememberOpenMenu` 反射抓取菜单类及父类所有可赋给 `IStackHandler` 的字段（`javap/BeyondDimensionsBridge.javap.txt:235-288, 605-653`）。本次只核对了 `DimensionsNetMenu.storage`（终端传 `net.getUnifiedStorage()`，`javap_ext/NetTerminalItem.javap.txt:140-161`）。未逐一反汇编 `NetMagnetMenu`、`NetFeederMenu`、`NetRestockerMenu`、`NetPumpMenu`、`NetFurnaceMenu`、`NetHopperMenu`、`NetInterfaceBaseMenu` 等，无法确认它们是否把设备过滤槽（`StackHandler`）也纳入 `recentHandlers`；若纳入，FTB 任务会把过滤槽当作存储读取/扣除（`risks.csv` R-04、R-06）。
2. **FTB `getSubmitTasks()` 过滤谓词未展开**：`BaseQuestFile.getSubmitTasks` 用 `getAllTasks().stream().filter(lambda)`（`javap_ext/BaseQuestFile.javap.txt:4230-4245`），对应 lambda（InvokeDynamic #69）未读取；`getCraftingTasks` 谓词已核实为 `ItemTask && isOnlyFromCrafting()`（`4822-4836`）。
3. **FTB 任务配置未读取**：未解析实例任务数据，无法确认是否存在 `autoSubmitOnPlayerTick() > 0` 的 ItemTask（若有，则 `FTBQuestsEventHandler#playerTick` 会每 N tick 调用 `submitTask(EMPTY)` → `ItemTaskMixin` 扣物，形成周期轮询），也未统计 `submitTasks`/`craftingTasks` 实际数量。
4. **超越维度权限语义未运行期验证**：字节码已确认 `NetedItem.getNet`（`javap_ext/NetedItem.javap.txt:74-90`）与 `NetTerminalItem.createMenu`（`javap_ext/NetTerminalItem.javap.txt:101-162`）不校验成员；`DimensionsNet.getPlayers()` 仅返回 Set（`javap_ext/DimensionsNet.javap.txt:710-714`）。是否在别处（命令/事件/网络层）另有校验，需运行期或继续反汇编确认；绑定物品的获取途径（交易/掉落）未核对。
5. **精妙背包/精妙存储细节未逐方法展开**：`BackpackWrapper.fromStack`（`javap_ext/BackpackWrapper.javap.txt:111-142`）在无 `STORAGE_UUID` 时 new `BackpackWrapper` 并（若构造后存在 UUID）调用 `StorageWrapperRepository.setStorageWrapper`；`getInventoryHandler` 惰性创建并缓存 `BackpackInventoryHandler`（`189-...`）。`BackpackItem` 的 Capability 注册未逐方法核对；精妙存储哪些物品带 `Capabilities.ItemHandler.ITEM`（`ShulkerBoxItem`、`StorageItem` 等）未逐类展开。
6. **Curios 顶层 `CopySoulItem` 的封印覆盖**：`CopySoulSealHandler.sweep` 只对 `Inventory` 41 格调 `applySeal`（`CopySoulSealHandler.java:238-241`），carriers 只用于容器内容物与 BD 压缩球（`244-252`）。饰品槽顶层的复制之魂是否由 `CopySoulItem.inventoryTick`（`CopySoulItem.java:41`）在 Curios 环境下调用，未核实。
7. **`PlayerInventorySummary` 静态字段重入覆盖**：`nonEmptyStacks`/`stacksByItem` 为全局静态（`javap_ext/PlayerInventorySummary.javap.txt:3-5`），`markTaskCompleted` 对每个在线成员调用 `detect`（`javap_ext/TeamData.javap.txt:1939-1954`），而 `detect` 内 `build` 会清空并重建（`javap_ext/PlayerInventorySummary.javap.txt:13-24`）；嵌套调用是否真实发生、是否导致外层读到其他玩家库存，需运行期验证（R-10）。
8. **`ItemTaskMixin` 扣物与进度的非事务性**：`submitOnce` 先 `consumeFromInventory`/`extractMatching` 后 `addProgress`（`javap/ItemTaskMixin.javap.txt:112-166`），若 `addProgress` 异常/TeamData 被锁，扣物不回滚；需运行期注入故障验证（R-07）。
9. **`BeyondDimensionsCompat` 反射异常静默降级**：`invoke` 捕获 `ReflectiveOperationException | RuntimeException` 返回 null（`BeyondDimensionsCompat.java:463-469`）；`ensureReady` 失败永久 `available=false`（`472-524`）。运行期 API 变化/反射失败无日志，静态无法覆盖（R-13 附带）。
10. **实机数据未采集**：未启动游戏，所有耗时、MSPT、误扣率、重复计数率均为待测；`benchmark_plan.md` 仅为采集方案。

## 2. 已确认但不构成“静默吞错”的异常处理（供审计员核对）

- `StorageBridges.collectAll` / `extractMatching` 对每个 bridge 捕获 `Throwable` 并 `LOGGER.warn`（`javap/StorageBridges.javap.txt:89-100, 137-143`）——记录但不中断其他桥。
- `BeyondDimensionsBridge#collect` 内层 `Throwable` 捕获后跳过当前条目（`javap/BeyondDimensionsBridge.javap.txt:487-499`），无日志；`readOnlyStack` 失败返回 `ItemStack.EMPTY`（`322-334`）。
- `CopySoulSealHandler#sophisticatedBackpackHandler` 捕获 `Throwable` 返回 null（`CopySoulSealHandler.java:219-221`）；`sweep` 中 BD 异常记 warn（`259-261`）。
- `ReinforceMenu#broadcastChanges` 对 `sendCounts` 捕获 `Throwable` 后 `countsDisabled=true` 并记 error（`ReinforceMenu.java:174-181`）。

## 3. 本轮未读取的内容（红线/范围）

- 未读取 `.dsh-meow/memory.db`（遵守 DS-0 红线）。
- 未修改实例任何文件、未修改镜魂仓库代码/JAR、未 commit/push。
- 未反汇编 `sophisticatedstorage` 与 `curios` 的全部类，只按关键词扫描了类名引用（`javap_ext` 未包含它们）。
