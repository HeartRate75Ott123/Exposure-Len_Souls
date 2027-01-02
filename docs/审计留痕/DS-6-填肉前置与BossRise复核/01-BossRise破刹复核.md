# DS-6-01 · BossRise 破刹复核

> 只读审计。输入：实机 JAR `E:/programs/PCL2/.minecraft/versions/【摄影奇境】Photo Wanderer/mods/[首领崛起] block_factorys_bosses-2.1.2-neo-1.21.1.jar`（下称 BossRise 2.1.2）；主仓源码 `lensouls-template-1.21.1`（实例 `lensouls-1.8.391.jar` 与 `build/libs/lensouls-1.8.391.jar` SHA-256 相同：`50A9D717…6B4502`）；实例 `config/lensouls-common.toml` 与 `logs/debug.log`（2027-01-01 运行）。
>
> 方法：对 BossRise 2.1.2 的 6 个类做 `javap -p -c`；用 Vineflower 1.10.1 反编译同一 JAR 辅助阅读；对照主仓 7 个 Mixin、`bosses.json`、`all_bosses.json`、`BossToughnessManager`/`StunPauseHelper`。

## 1. 7 个 Mixin 与实机 JAR 签名核对

| Mixin | 目标 | 注入点 | JAR 侧证据（javap） | 结论 |
|---|---|---|---|---|
| `BlockFactorysBossStunMixin` | 5 个 Boss 类 | `tick()` HEAD，`isStunPaused` 时 `ci.cancel()` | 5 类均声明 `public void tick()`：`YetiEntity`、`UnderworldKnightEntity`、`InfernalDragonEntity`、`KrakenEntity`、`SandwormEntity` | 签名命中；`debug.log:30182/30395/30593/30629/30718` 显示已 Mixin 进 5 类。`require=0`，当前无静默失配 |
| `BlockFactorysMobStunMixin` | `SoulSkeletonEntity`、`SoulKnightWitherSkeletonEntity`、`FlamingSkeletonGuardSwordEntity`、`FlamingSkeletonGuardFireballEntity`、`DragonGuardSwordEntity` | `tick()` HEAD | 5 类均声明 `tick()` | 签名命中；`debug.log:30671/30673/30678/30690/30697` 已应用。**但冻结判定对它们永远为 false**（见 §4） |
| `UnderworldKnightStunPassiveMixin` | `UnderworldKnightEntity` | `hurt` HEAD；`@Shadow setImmuneStacks(int)` | `public void setImmuneStacks(int)` 存在；`hurt(DamageSource,float)` 存在 | 命中；`debug.log:30630` |
| `YetiStunPassiveMixin` | `YetiEntity` | `hurt` HEAD/RETURN、`tick` RETURN | `hurt`、`tick` 存在；`BlockFactorysSyncData` 反射字段均为 `public static final`：`AbstractBossEntity.DATA_HIT_ANIMTIME`/`DATA_SPAWN_ANIMTIME`，`YetiEntity.DATA_GROUNDSMASH_ANIMTIME`/`DATA_IS_ENRAGED` | 命中；`debug.log:30396`。`tick` RETURN 的清甲在定身时不可达（见 §3） |
| `InfernalDragonStunPassiveMixin` | `InfernalDragonEntity` | `tick` RETURN 清甲 | `tick()` 存在 | 命中；`debug.log:30594`。定身时 `tick` 在 HEAD 被取消，RETURN 不执行 → 定身期护甲不清零 |
| `KrakenStunPassiveMixin` | `KrakenEntity` | `hurt` HEAD；`@Shadow static MobEffectInstance INVULNERABILITY_EFFECT` | `public static final MobEffectInstance INVULNERABILITY_EFFECT` 存在；`hurt` 存在 | 签名命中；`debug.log:30183`。**语义错位**：反编译显示该效果只施加给 64 格内玩家（`KrakenEntity.java:992/1012`），从未施加给 Boss 自己；从自己身上 `removeEffect` 是空操作 |
| `SandwormStunPassiveMixin` | `SandwormEntity` | `isInvulnerable` HEAD 强制 false | `public boolean isInvulnerable()` 存在（实现：`DYING_STATE ? true : super.isInvulnerable()`） | 命中；`debug.log:30719` |

`lensouls.compat.mixins.json` 已登记以上全部 7 个 Mixin；`CompatMixinPlugin` 未对这 7 个设置 modId 门禁（始终尝试应用）。`lensouls.mixins.json` 的 `BossStunTickMixin` 在 `LivingEntity.tick` HEAD 取消时**排除** `BossGuardHelper.isBlockFactorysBoss`（5 个真 Boss），小怪/召唤物走通用分支。

## 2. 数据文件与注册链核对

- `data/lensouls/boss_entities/bosses.json`：包含 `block_factorys_bosses:sandworm`、`yeti`、`underworld_knight`、`infernal_dragon`、`kraken`（第 57–69 行一带），只提供 Boss 实体清单。
- `data/lensouls/boss_toughness/all_bosses.json`：`infernal_dragon`/`kraken`/`sandworm`/`yeti` = tier 1、required_hits 8、stun_ticks 200、invincible_ticks 60；`underworld_knight` = tier 3、required_hits 20、stun_ticks 200、invincible_ticks 60。只被 `BossToughnessLoader`/`BossToughnessAttributes` 用作削韧次数、定身时长、无敌间隔。
- 韧性注册门禁：`ToughnessDamageHandler.isBoss()`（第 147–169 行）先看 `Config.TOUGHNESS_WHITELIST/BLACKLIST`（白名单/黑名单，`all` 语义对称），黑名单优先；两者都无 `all` 时按 `maxHealth >= 200` 默认。`BossToughnessManager.onEntityJoinLevel`（554–572）、`onLivingDamagePre`（58–60）、`ToughnessPhotoHandler`（76–80）都只在 `isBoss` 为真时注册。
- `StunPauseHelper.isStunPaused()`（54–69 行）：仅当 `BossToughnessManager.get(root) != null && data.isBroken()` 或时停冻结时返回 true。没有注册韧性数据的实体永远不进入暂停。
- 实机 `config/lensouls-common.toml`：`toughnessWhitelist = []`；`toughnessBlacklist` 含 `block_factorys_bosses:kraken`、`block_factorys_bosses:sandworm`（另有 `twilightforest:ur_ghast`、`minecraft:wither` 等）。
- 主仓 `Config.java` 的默认黑名单含 `block_factorys_bosses:kraken`、`underworld_knight`、`sandworm`、`infernal_dragon`（4/5），**默认不含 yeti**。新生成的配置会让 4 个 Boss 永远不触发韧性。

## 3. “破刹时没被定住、仍然攻击”的根因

1. 实例 `toughnessBlacklist` 拉黑了 **kraken** 与 **sandworm** → `isBoss=false` → 永不注册 `BossToughnessData` → `get()` 为 null → `isStunPaused()` 恒 false → `BlockFactorysBossStunMixin` 的 `ci.cancel()` 永不触发；这两个 Boss 实际上**连破刹都不会发生**，当然照常攻击。`bosses.json`/`all_bosses.json` 里虽有它们的条目，但不覆盖黑名单。
2. 新实例（采用 `Config.java` 默认值）会把 kraken、underworld_knight、sandworm、infernal_dragon 一起拉黑，仅 yeti 可破刹。
3. 所有 7 个 Mixin 的类/方法/字段在实机 JAR 都能解析，`debug.log` 也确认已应用 → **不存在静默签名失配**；症状来自配置门禁与冻结范围，不是 Mixin 丢失。
4. 另有第三方 `[跳过剧情等于跳过人生] bosses_rise_intro_skipper-1.0-neoforge.jar` 同时 Mixin 进这 5 个 Boss（`debug.log:30403-30408` 等，`*EntityMixin`），与本次 Mixin 的交互未实测（unknown）。

## 4. 冻结范围与残留攻击漏口（非黑名单部分）

`BlockFactorysBossStunMixin` 在 `tick` HEAD 整段取消 Boss 自己的 `tick`，所以 5 个 Boss 本体在破刹期间确实不跑 AI/移动/动画/转阶段（只要它们处于已注册且 broken 状态）。但同一模组里**重写 `tick()` 的小怪/弹幕/召唤物不在冻结链内**：

- 用 `javap -p` 扫 BossRise 2.1.2 全部 `entity/**/*Entity.class`（43 个实体类），声明 `tick()` 的除 5 Boss 外还有：`KnightMarkEntity`、`GlacialShoveEntity`、`IceSpikeClusterEntity`、`IceSpikeProjectileEntity`、`KrakenCinematicEntity`、`SandColumnEntity`、`SoulSkeletonEntity`、`SoulKnightWitherSkeletonEntity`、`FlamingSkeletonGuardSwordEntity`、`FlamingSkeletonGuardFireballEntity`、`DragonGuardSwordEntity`、`CratePileEntity`、`CannonEntity`、`CageEntity`、`AnchorEntity`、`PoisonAreaEntity`、`PoisonSpitPrEntity`、`SwordWaveEntity`、`CannonballEntity`、`BlazingFireBallEntity`、`ThrownCrateEntity`、`RiftProjectileEntity`、`SoulShockwaveEntity`、`FireAreaEntity` 等。
- `BlockFactorysMobStunMixin` 只覆盖其中 5 个类，且注入条件是 `StunPauseHelper.isStunPaused(self)`：这些实体既没有自己的 `BossToughnessData`，也不是 NeoForge `PartEntity`（`BossPartGroupResolver` 只解析 `PartEntity`、神吞/汇流 owner），解析根节点后仍是自身 → `isStunPaused` 恒 false → 即使被该 Mixin 注入也不会取消 tick。通用 `BossStunTickMixin` 同理。**结论：BossRise 的召唤物、已发射弹幕、场景实体不随 Boss 破刹冻结**（KnightMarkEntity 的爆炸、Yeti 的冰刺/GlacialShove、Dragon 的守卫与火球等都会继续行动/命中）。
- 多部件：`SandwormEntityPart extends AbstractEntityPart`（BossRise 自己的部件基类，非 NeoForge `PartEntity`），`BossPartGroupResolver.resolveRoot` 不会把它解析到 Sandworm 本体 → 虫体各节同样不随本体冻结（且 Sandworm 当前被黑名单排除）。

## 5. 逐只 Boss 结论

| Boss（实体 ID） | 实机配置下能否破刹 | 结论 | 依据 / 残留 |
|---|---|---|---|
| `block_factorys_bosses:underworld_knight` | 能（实例未拉黑；默认配置会拉黑） | **存在攻击漏口**（非签名失配） | 破刹期间 `tick` 冻结、`hurt` 被注入清免疫层；假死/转阶段由 `shouldCancelDeath` 在 `hurt` 路径置状态（`DATA_BOSS_PHASE` 0→1→2→3），解冻后 `tick` 续跑 `fake_dead`→`resurrect`→回满血（`UnderworldKnightEntity.java:1197-1227`）。但 `KnightMarkEntity` 等召唤物不冻结；默认黑名单会把该 Boss 排除 |
| `block_factorys_bosses:yeti` | 能（实例与默认配置均未拉黑） | **存在攻击漏口**（本体破刹与伤害闸门已处理） | `YetiStunPassiveMixin` 在 `hurt` HEAD 把 `DATA_HIT_ANIMTIME` 压到 13、`GROUNDSMASH` 置 0、`SPAWN` 置 0，并把狂暴 3/4 临时当 5（RETURN 还原），对应 `YetiEntity.hurt` 的闸门；死亡时 `setHealth(0.1)`、掉宝，解冻后 `baseTick` 的 `dieAnimtime`/`tick` 的 DEATH 状态推进（`YetiEntity.java:1115-1126,1352-1375`）。残留：`IceSpikeProjectileEntity`、`IceSpikeClusterEntity`、`GlacialShoveEntity` 不在冻结链；`tick` RETURN 清甲定身期不可达 |
| `block_factorys_bosses:infernal_dragon` | 能（实例未拉黑；默认配置会拉黑） | **存在攻击漏口**（转阶段/死亡链路本身未见永久卡死） | 转阶段 `manageState()` 全在 `tick`（636-836 行），定身时整体暂停，解冻后按 0.85→1/2、0.5→3、0.25→4→5 依次补做；`shouldCancelDeath` 把血量压 0.1 并置 `dead`（873-884 行），`BossToughnessManager.tick()` 检测 `health < 1` 后下一 tick 立即 `onStunEnd`（403-421 行），随后 `tick` 的 `dead` 分支 `hurt(999999)` 收尾（`InfernalDragonEntity.java:673-678`）。残留：`InfernalDragonStunPassiveMixin` 的清甲在定身期不执行（护甲保持 `DRAGON_ARMOR`）；龙守卫等小怪不冻结；默认黑名单会排除 |
| `block_factorys_bosses:kraken` | **不能** | **仍有攻击漏口**（根因：实例配置黑名单） | `toughnessBlacklist` 含 `block_factorys_bosses:kraken` → 无韧性数据 → 不破刹、不定身，正常攻击；`KrakenStunPassiveMixin` 清的是自己身上并不存在的 `INVULNERABILITY_EFFECT`（mod 只给玩家加）；触手/海盗召唤物不在冻结链 |
| `block_factorys_bosses:sandworm` | **不能** | **仍有攻击漏口**（根因：实例配置黑名单） | 同上；`SandwormStunPassiveMixin` 仅覆盖 `isInvulnerable`（DYING 状态判断），未解决未注册/不冻结；`SandwormEntityPart` 非 `PartEntity`，虫体节不随根解析 |

## 6. `docs/待处理-bossrise破刹卡阶段.md` 能否归档

**结论：暂不建议归档为“已解决”。** 该文 2026-11 补充所说的“卡 1 血 / 卡阶段”主线已由「破刹时整段取消 Boss tick + 韧性管理器在 health<1 时提前解除定身 + 解冻后 tick 状态机续跑」覆盖，且 7 个 Mixin 当前无签名失配；但文中「新发现（破刹时其实没被定住，仍然会攻击玩家）」并未解决——根因是 `toughnessBlacklist`（实例 kraken/sandworm；主仓默认 4/5），以及 BossRise 小怪/弹幕/多部件不在冻结链。建议先改写该文为两条待拍板项（① 是否把这 5 个 Boss 从默认黑名单移除并同步实例配置；② 是否冻结 BossRise 召唤物/弹幕），拍板并实测后再归档。

## 7. 复核清单（可复查）

- `javap -p -c` 输出：`%TEMP%/ds6_bfboss/*.txt`（本次生成，非仓库文件）。
- 关键源码：`mixin/compat/BlockFactorysBossStunMixin.java`、`BlockFactorysMobStunMixin.java`、`YetiStunPassiveMixin.java`、`InfernalDragonStunPassiveMixin.java`、`UnderworldKnightStunPassiveMixin.java`、`KrakenStunPassiveMixin.java`、`SandwormStunPassiveMixin.java`；`boss/StunPauseHelper.java`、`boss/BossToughnessManager.java`、`boss/ToughnessDamageHandler.java`、`boss/BossPartGroupResolver.java`、`mixin/BossStunTickMixin.java`、`mixin/BossStunHurtMixin.java`。
- 反编译参照（BossRise 2.1.2）：`YetiEntity.java:1115-1126,1138-1295,1352-1375`；`UnderworldKnightEntity.java:413-560,662-760,1197-1227`；`InfernalDragonEntity.java:636-905,1021-1030`；`KrakenEntity.java:281-350,423-520,880-915`；`SandwormEntity.java:401-470,543-600`；`AbstractBossEntity.java:214-240,315-390`。
