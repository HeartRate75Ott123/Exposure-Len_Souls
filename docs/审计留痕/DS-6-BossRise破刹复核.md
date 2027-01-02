# DS-6 · BossRise 破刹定身与转阶段复核

> 只读静态核查。主仓 `lensouls-template-1.21.1/` 为 1.8.391（工作树干净）；未改代码、实例，未跑 Gradle，未提交。
> 对照 JAR：`.../mods/[首领崛起] block_factorys_bosses-2.1.2-neo-1.21.1.jar`；实机镜魂 `.../mods/lensouls-1.8.391.jar`（内含本文 7 个 Mixin 类及 compat 清单条目）。
> 工具：`javap -p -c`（JDK 21.0.10）；Vineflower 1.10.1 反编译仅辅助阅读。
> 记号：`@N` = 字节码偏移；`javap L番` = javap 文本行号（同一 JDK 可复现）；`源码 文件:行`。

## 0. 结论

| Boss | 判定 | 要点 |
|---|---|---|
| 雪怪 yeti | **仍有真实漏口** | 阶段/1 血链已处理；出场期 `enrage 0/1` 可被拍照破刹后伤害全挡；护甲清零在定身期不执行；在途冰刺/延迟场地继续攻击。 |
| 冥界骑士 underworld_knight | **仍有真实漏口** | 假死/1 血/血线闸门已由免疫层清零 + 生命 <1 解定兜住；intro/resurrect 过场期仍可被拍照破刹后打不动；在途剑气/裂隙/标记继续存在。 |
| 飞龙 infernal_dragon | **仍有真实漏口** | 0.85/0.5/0.25 与死亡链解冻后按序补推，1 血由解定兜住；phase -1/1/4 过场期可被拍照破刹；护甲清零不执行；在途火球继续飞。 |
| 克拉肯 kraken | **仍有真实漏口** | 实机与代码默认都在韧性黑名单 → 从未挂上韧性，`isStunPaused` 恒 false（“破刹没被定住”在这只上成立）；passive 清的是只施加给玩家的抗性 255；触手独立攻击。 |
| 沙虫 sandworm | **仍有真实漏口** | 同在韧性黑名单 → 无韧性；passive 的 `isInvulnerable` 只反映 DYING 状态，真正的“未暴露”门在 `isAttackable/isPickable`。 |

**共性结论**：
- 2026-08 文档里的“破刹时卡转阶段/卡 1 血”已被现行链路处理：定身期整段取消这 5 只 Boss 自身重写的 tick；`BossToughnessManager.tick` 对破防中且 `health < 1.0f` 的实体直接 `onStunEnd`，另有 16% 最大生命伤害提前解定。
- 7 个 Mixin 的**类名、方法名、描述符在 2.1.2 JAR 上全部命中**（`require=0` 没有造成静默丢失）；没有任何一只属于“签名失配”。
- “破刹时其实没被定住”在现版有两个来源而非 Mixin 失配：① `Config.java:208-222` 默认韧性黑名单排除了 5 只中的 4 只（雪怪除外）；② 实机 `config/lensouls-common.toml:158` 的黑名单里仍保留 `kraken`、`sandworm`。这两只从未 `isBoss=true`，无韧性数据，`StunPauseHelper.isStunPaused` 恒 false。

## 1. 韧性与 Boss 登记链路

链路（现行源码）：
1. `data/lensouls/boss_entities/bosses.json:57,60,63,66,69`：5 只都有条目；该文件由 `BossEntityLoader` 读取（`config/BossEntityLoader.java:86-99`），服务于首领清单/镜魂/图鉴等，**不参与韧性注册判定**。
2. `data/lensouls/boss_toughness/all_bosses.json:44-73`：5 只都有 `tier/required_hits/stun_ticks/invincible_ticks`（雪怪/飞龙/克拉肯/沙虫 1/8/200/60，冥界骑士 3/20/200/60）；`BossToughnessLoader`（`boss/BossToughnessLoader.java:35-53`）加载后供 `BossToughnessAttributes` 与 `BossTierLoader` 使用。
3. 真正决定挂不挂韧性的是 `ToughnessDamageHandler.isBoss`（`boss/ToughnessDamageHandler.java:147-169`）：`TOUGHNESS_WHITELIST/BLACKLIST`（`Config.java:204-229`）优先于“`maxHealth >= 200`”默认；白名单先覆盖、黑名单最后覆盖（黑名单赢）。
4. `BossToughnessManager.onEntityJoinLevel`（`boss/BossToughnessManager.java:554-572`）在实体加入世界时调用 `isBoss` → `register`（`:67-73`）；`computeRequiredHits`（`:519-547`）按 配置 hits 覆盖 → 数据包/属性 → 默认 取数。
5. 破防：`BossToughnessData.hit`（`boss/BossToughnessData.java:116-131`）把 `broken=true`；`BossToughnessManager.hitEx` → `onToughnessBroken`（`:244-258`）写定身 tick 并 `setNoGravity(true)`。
6. `StunPauseHelper.isStunPaused`（`boss/StunPauseHelper.java:54-69`）：服务端 = `manager.get(living)` 非空且 `data.isBroken()`。这 5 只的根节点都是本体（沙虫多体节的 `SandwormEntityPart` 继承 `PartEntity`，会解析回本体）；`BossPartGroupResolver` 只处理 `PartEntity`、神明吞噬者、汇流（`BossPartGroupResolver.java:62-95`），`isExemptFromStun` 的外部名单（`StunPauseHelper.java:89-119`）无 block_factorys 条目，因此判定直接取决于上面的 `isBoss` 与破防状态。
7. 定身结束：`BossToughnessManager.tick`（`:375-427`）遍历 broken 条目，`stunRemaining <= 0 || health < 1.0f` → `onStunEnd`；`addStunDamage`（`:286-316`）按 `TOUGH_STUN_BREAK_DAMAGE_PERCENT`（实机 0.16，`lensouls-common.toml:138`）提前结束。定身期暂停本身由 `BlockFactorysBossStunMixin` 在 `tick` HEAD `ci.cancel()` 实现。

| Boss | 实体 ID | 默认 maxHP | isBoss（代码默认配置） | isBoss（实机配置） | 实机能否挂韧性 |
|---|---|---|---|---|---|
| 雪怪 | `block_factorys_bosses:yeti` | 250 | 是（不在默认黑名单） | 是 | **是**（8/200/60） |
| 冥界骑士 | `...:underworld_knight` | 280 | **否（默认黑名单 `Config.java:210`）** | 是 | **是**（20/200/60） |
| 飞龙 | `...:infernal_dragon` | 250 | **否（默认黑名单 `:212`）** | 是 | **是**（8/200/60） |
| 克拉肯 | `...:kraken` | 500 | **否（`:209`）** | **否（实机 `:158` 仍列）** | **否** |
| 沙虫 | `...:sandworm` | 200 | **否（`:211`）** | **否（实机 `:158` 仍列）** | **否** |

也就是说：**代码默认配置下 5 只只有雪怪能挂上韧性；实机当前配置下能挂上的是雪怪、冥界骑士、飞龙。** 克拉肯、沙虫在实机配置下处于破刹口径时 `StunPauseHelper.isStunPaused` 恒为 false（时停的逐实体冻结另算），`BlockFactorysBossStunMixin` 的 cancel 分支不会进入——这就是旧文档“破刹时仍然会攻击”在现版本仍成立的直接解释（与 Mixin 签名无关）。

## 2. 7 个 Mixin 的目标与签名核对

`src/main/templates/META-INF/neoforge.mods.toml:60-61` 声明加载 `lensouls.compat.mixins.json`；该清单在 `:38`（MobStun）与 `:51-56`（BossStun + 5 个 Passive）登记；`CompatMixinPlugin.shouldApplyMixin`（`:40-49`）的 REQUIRED_MODS 里无 block_factorys 条目，因此这 7 个始终参与。实机 `lensouls-1.8.391.jar` 内已确认包含这 7 个 `.class` 与清单条目。

| # | Mixin | 目标 | 注入/阴影点 | JAR 证据（javap -p -c 行号） | 注入结果 |
|---|---|---|---|---|---|
| 1 | `BlockFactorysBossStunMixin` | 5 个 Boss 类 | `@Inject(method="tick", at=HEAD, cancellable, remap=false, require=0)`，处理签名 `(CallbackInfo)V` | Yeti `L399`、UnderworldKnight `L1587`、InfernalDragon `L1032`、Kraken `L330`、Sandworm `L638`，5 个类都声明 `public void tick();`（`()V`） | **5/5 命中** |
| 2 | `BlockFactorysMobStunMixin` | 5 个召唤类 | 同上 | SoulSkeleton `L109`、SoulKnightWitherSkeleton `L109`、FlamingSkeletonGuardSword `L107`、FlamingSkeletonGuardFireball `L107`、DragonGuardSword `L107`，均声明 `tick()V` | **5/5 签名命中**（破刹守卫见下） |
| 3 | `UnderworldKnightStunPassiveMixin` | `UnderworldKnightEntity` | `@Shadow setImmuneStacks(I)V`；`@Inject hurt(DamageSource,float)` HEAD | 方法 `L412`、`hurt` `L583` | **命中** |
| 4 | `YetiStunPassiveMixin` | `YetiEntity` | `hurt` HEAD/RETURN、`tick` RETURN；反射 4 个 `EntityDataAccessor` | `hurt` `L2330`、`tick` `L399`；`AbstractBossEntity` 字段 `L7/L13`（SPAWN/HIT_ANIMTIME）、`YetiEntity` 字段 `L5/L7`（IS_ENRAGED/GROUNDSMASH） | **命中**（`tick` RETURN 分支定身期到不了） |
| 5 | `InfernalDragonStunPassiveMixin` | `InfernalDragonEntity` | `@Inject tick()V` RETURN | `L1032` | **命中**（定身期到不了） |
| 6 | `KrakenStunPassiveMixin` | `KrakenEntity` | `@Shadow INVULNERABILITY_EFFECT`（public static final）；`@Inject hurt` HEAD | 字段 `L3`、`hurt` `L2118` | **命中**（语义见下） |
| 7 | `SandwormStunPassiveMixin` | `SandwormEntity` | `@Inject isInvulnerable()Z` HEAD，cancellable | `L1201` | **命中**（语义见下） |

签名层面 0 个静默失配，`remap=false` 与 `require=0` 都没有吞掉注入（5 个 Boss 的 `tick`/对应 `hurt`、`isInvulnerable` 均在自身类中声明，方法名在 JAR 中就是 Mojang 名）。但“注入成功”不等于“有效”：
- **雪怪/飞龙护甲清零落空**：两个 Passive 的 `tick` RETURN 注入与 `BlockFactorysBossStunMixin` 的 tick HEAD cancel 作用于同一方法；定身时 HEAD 已 `ci.cancel()` 提前返回，RETURN 段整段跳过。定身期间雪怪护甲 5、飞龙护甲 25 原样保留。`YetiStunPassiveMixin.java:125-132` 的注释已承认；`InfernalDragonStunPassiveMixin.java:14-18` 仍写“zero it during stun”，与运行不符。
- **`BlockFactorysMobStunMixin` 对破刹不生效**：5 个目标 maxHP 为 20/30/20/30/20（均低于 200），默认与实机白名单都未收录 → 不注册韧性 → 破刹期 `isStunPaused(self)` false；签名命中但守卫永不成立（时停若单独冻结它们另论）。
- **`KrakenStunPassiveMixin` 清错对象**：`INVULNERABILITY_EFFECT` 是 `DAMAGE_RESISTANCE, 100t, amplifier 255`（`KrakenEntity` static init，javap `L2869-2885`），在 JAR 里只通过 `lambda$static$16(Player)` / `lambda$static$12(Player)` 对 64 格内**玩家** `addEffect`（`L2588-2594` / `L2667-2673`；`lambda$static$17/13` 在 `L2580/2659` 调 `getNearbyPlayers`）。克拉肯本体从不持有该效果，`hurt`（`L2118-2177`）也无任何无敌判断 → 该 Mixin 跑与不跑同效。
- **`SandwormStunPassiveMixin` 改错门**：`isInvulnerable()` 只做 `stateController.isStateActive(DYING_STATE) || super.isInvulnerable()`（javap `L1201`，偏移 `@0-@19`）；2.1.2 的“未暴露”门在 `isAttackable()`（`L1901`，`!isHiddenUnderground() && super`）与 `isPickable()`（`L1914`）上。HIDDEN 标志由状态机在 tick 内切换，`isInvulnerable` 与之无关。

## 3. 攻击 / 投射物 / 位移 / 受伤闸门

**冻结范围**：`BlockFactorysBossStunMixin` 取消的是 Boss 自己的 `tick()`，因此 `super.tick()` 链内的 `baseTick`、`aiStep/serverAiStep`、goal tick（沙虫与克拉肯的 `StateGoal` 就在 goalSelector 中）、状态机推进、动画、tick 内自减的计时器都会停。玩家普通命中走 `hurt()`，不在 tick 内；拍照削韧走 `FrameAddedEvent`（`boss/ToughnessPhotoHandler.java:25-26,49-92`），同样不经过 `hurt()`——因此**上游无敌/过场窗口**仍可被拍照破刹。

### 3.1 雪怪 YetiEntity
- `hurt` 闸门（`YetiEntity.hurt`，javap `L2330`）：`enrage==6` @18 → @290 `discard()`；`enrage==0/1` 且非 `BYPASSES_INVULNERABILITY` → `iconst_0; ireturn`（@295–@327，javap `L2463-2479`）；`enrage==3/4` 放过，但要求 `SPAWN_ANIMTIME<=0`（@404–@412，`L2508-2512`）、`HIT_ANIMTIME<=13`（@423–@425，`L2519-2520`）、`GROUNDSMASH_ANIMTIME<=0 || >=119`（@444–@465，`L2527-2535`），否则 @468 `iconst_0; ireturn`（`L2536-2537`）；命中成功时 `HIT_ANIMTIME==0` 写 27（@535–@538，`L2567-2568`）。
- 对应硬化：`YetiStunPassiveMixin.java:95-123` 在 hurt HEAD 将 `>13` 压 13、`1..118` 置 0、`>0` 的 spawn 置 0、3/4 临时改 5 并在 RETURN 还原；反射名与 JAR 字段一致（`BlockFactorysSyncData.java:68-71` ↔ `AbstractBossEntity` `L7/L13`、`YetiEntity` `L5/L7`）。
- 狂暴：50% 在 `hurt` 内 `enrage==2 && <=0.5` → `enrage=3`（javap `L2897-2898`）；`3→4` 在 `baseTick` @402–@441（javap `L3288-3306`，调用 `setState(ENRAGED)` 与 `enrage=4`），`4→5` 在 `baseTick` @478–@506（`L3321-3333`）。这几步都在 tick 链内，定身期暂停、解定后续推；3/4 期间由上面的临时 5 放行伤害，因此不卡。
- 死亡：`health-amount<=0` 的 `hurt` 分支先 `setState(DEATH)`、掉落、`setHealth(0.1f)`（@1216–@1219，javap `L2867-2868`）后直接 `return true`，**不经过** `super.hurt()` → 2.1.2 雪怪的 `DATA_DIE_ANIMTIME` 写入路径不成立（旧文档“dieAnimtime 递减→hurt(999) 真杀”已与 JAR 不符；`BossCancelDieProcedure` 的 Yeti 分支只在 dead/fake_dead 进入 maybeCancelDeath 时才走，雪怪 lethal 分支提前返回）。实际推进是 tick 的 DEATH 状态到 112t 时写 `enrage=6`、`setNoAi(true)`、隐藏血条（@4088–@4103，javap `L2291-2301`），之后再被命中走 `enrage==6 → discard()`；manager 的 `health<1.0f` 解定保证这 112t 能跑完。
- 漏口：`enrage 0/1` 不在 Passive 的 4 类处理里。拍照削韧不读 hurt 闸门，因此出场/冰封期同样能把韧性打空（8 击、每击 60t 无敌窗；金窗倍率最高 2.5×，最短 4 击≈180t，INTRO 持续 193t，理论上可达）；一旦发生，整个定身期 hurt 直接 `return false`，且 `addStunDamage` 收不到伤害、不会提前解定，只能等 200t 定身耗尽。`YetiStunPassiveMixin.java:53-54` 的“正常玩法不可能在出场期破刹”与拍照链不符。
- 在途实体：`IceSpikeProjectileEntity extends Projectile`、`IceSpikeEntity/IceSpikeClusterEntity/GlacialShoveEntity extends Entity`（javap 类头）；`GauntletAttachment.delayedBurst`（`attachment/entity/GauntletAttachment.java:369` 起）生成它们。定身期它们不归任何 Mixin 管，继续 tick 与结算伤害。

### 3.2 冥界骑士 UnderworldKnightEntity
- `isInvulnerable()`（javap `L422`）= `getImmuneStacks()>0 || super`；`UnderworldKnightStunPassiveMixin.java:23-28` 在 hurt HEAD 清 0 → `processHurt`（`L592`）里的两处 `isInvulnerable` 判断（javap `L668/L684`，偏移 @160/@197）放行。
- `shouldCancelDeath()`（javap `L954`，`tableswitch @38`）：phase 0 → phase=1 + `setImmuneStacks(1)` + `setState(fake_dead)`（@68–@108，`L984-1000`）；phase 1 → `return true`（@111，`L1002-1003`）；phase 2 → `jump_back` + phase=3 + `setImmuneStacks(1)`（@113–@150，`L1004-1022`）；phase 3 → `setState(dead)`（@153–@156，`L1023-1025`）；统一 `return true`（@174）。父类 `AbstractBossEntity.maybeCancelDeath`（javap `L717-738`）在取消后 `setHealth(0.1f)` → `BossToughnessManager.tick` 的 `health<1.0f` 条件满足 → 立刻解定。
- 假死不卡：解定后 tick 在 `fake_dead`（85t）到点转 `resurrect`，`resurrect`（440t）到点写 phase=2（@5473–@5483）、三个 hpGate 置 true（@5486–@5498）、`setImmuneStacks(1)`（@5503）、`setHealth(getMaxHealth())`（@5511）、`setState(idle)`（@5518）；javap `L3961-3983`。hpGate 75/50/25 只在 phase 2 内把单次伤害夹到阈值并触发 `jump_back`/RANGED_*（`processHurt`，javap `L592`），不会改动 phase，不会锁阶段。
- 真死：phase 3 → dead 后，tick 的 `dead` 分支每 tick 调 `hurt(PLAYER_ATTACK, 999)`（javap `L3911-3912 @5359/@5362`、`L3919-3920 @5377/@5380`），直到 `isTimerDone()` 后 `shouldCancelDeath` 返回 false 才让 `LivingEntity` 真正走 die。
- 漏口：`processHurt` 开头 `if (this.isCinematic()) return false`（`processHurt` javap `L616`，偏移 @39 调 `isCinematic`），而 `DATA_CINEMATIC=true` 出现在 intro（377t）与 resurrect（440t）的 tick 里。拍照削韧照常累计 → 过场期可被破刹，随后整段定身期伤害全被挡、过场被冻结至定身结束（不永久卡）。
- `DATA_UNDEAD_CINEMATIC` 在 JAR 中只有 NBT 读入与闸门读取（`processHurt` @425），无写入点，恒 0（死字段）；别把它当保险。
- 在途实体：`SwordWaveEntity extends Projectile`、`RiftEntity extends Entity`、`SoulShockwaveEntity extends AbstractArrow`、`KnightMarkEntity extends Entity`（javap 类头），定身期继续存在与结算。

### 3.3 飞龙 InfernalDragonEntity
- `hurt`（javap `L1719`）：phase `-1/1/4` → `iconst_0; ireturn`（@39–@56，`L1739-1749`）；`IN_FIRE/FALL/CACTUS` 免伤、`HIT_ANIMTIME<=0`（@100 `ifgt 119`，`L1762-1767`）、`SPAWN_ANIMTIME<=0`（@116 `ifle 121`，`L1768-1773`），否则 @119–@120 `iconst_0; ireturn`（`L1774-1775`）。
- 阶段全在 `manageState()`（javap `L1201`，由 tick @195 调用，`L1132`）：phase 0 依次判 0.85 → phase1/knocked_down（@291，`L1339`）、0.5 → phase3（@376，`L1376`）、0.25 → `performPhaseTransition`（@406/@414，`L1390-1394`）；phase 1/2/3 有对应分支（`@536/566/574/606/641`，`L1449-1500`）。解冻后从当前血量按此顺序补推，不会跳过 0.85 的 knocked_down 拦截。
- 死亡链：`shouldCancelDeath()`（javap `L1687`）非 dead → 播放龙死音效、`setState(dead)`、`setNoGravity(false)`、`onCinematicStarted(180)`、`return true`（@22–@60，`L1700-1717`）；`AbstractBossEntity.maybeCancelDeath` 锁 0.1 → manager `health<1` 解定。`manageState` 开头 `health<=0.1 || isDeath` 直接 return（@0–@19，`L1203-1212`）；`dead` 状态 180t 到点后 tick 调 `hurt(playerAttack, 999999.0f)`（@341/@344，`L1182-1194`）→ 允许的 phase 下 super.hurt → 真死。旧文档“解冻后 `!(health<=0.1)&&!isDeath()` 永久跳过转阶段”不成立：`health<=0.1` 只由“先进入 dead 状态”的取消路径产生。
- 漏口：phase -1/1/4 的 hurt 挡伤期同样可被拍照破刹（`ToughnessPhotoHandler` 不读 hurt），定身期无伤害累计、只能等定身到期；phase 4 内普通伤害永远返回 false。对飞龙而言 `HIT_ANIMTIME/SPAWN_ANIMTIME` 在本 JAR 中没有 >0 的写入点（Yeti 自己会写 HIT_ANIMTIME，但那是另一实体；procedures 的 onSpawn/onDying 无人调用），是死闸门；`DATA_DIE_ANIMTIME=88` 由 `BossCancelDieProcedure` 写入，飞龙的可达代码里没有读取点（真正推进用 dead 状态 180t timer）。
- 护甲清零的 tick RETURN 在定身期到不了 → 25 护甲照常生效。在途 `BlazingFireBallEntity extends AbstractArrow` 继续飞行与命中。

### 3.4 克拉肯 KrakenEntity
- 实机配置与代码默认都在韧性黑名单 → `isBoss=false` → 无 `BossToughnessData` → `isStunPaused` 服务端恒 false → `BlockFactorysBossStunMixin` 的 cancel 分支不进入。破刹功能在这只上没有生效路径，这是当前“仍然会攻击”的直接原因。
- 若挂上韧性：`tick`（javap `L330`）里的 phase 逻辑、`StateGoal` 状态机、`customServerAiStep` 的 runaway 触手生成都会随 tick cancel 冻结；`hurt`（javap `L2118-2177`）只做 `CannonballEntity` ×5 / 投射物 ×0.25、`super.hurt`、`damageTowardsKnockdown` 累加（≥100 push `KNOCKDOWN_STATE`），无无敌判定，不会打不动。`shouldCancelDeath`（javap `L2179`）非 dying → 置 phase=3 并 return true，由 tick phase 3 状态机收尾。
- 独立攻击体：`KrakenTentacleEntity extends Monster`，`registerGoals` 内 3 个 `KrakenTentacleAttackGoal` + crate/runaway goal（反编译源码 `KrakenTentacleEntity.java:236-255`），`createAttributes` maxHealth=50（反编译源码 `KrakenTentacleEntity.java:720-723`）。50 低于 200 且非白名单 → 不注册韧性；`BossPartGroupResolver` 也不把触手归到克拉肯（触手本体不是 `PartEntity`，其子件 `KrakenTentacleEntityPart` 才是 `PartEntity`）。因此即使给克拉肯本体加上定身，各条触手仍各自 tick 与攻击。phase 0/2 的 BossBar 还是按触手血量之和显示的（`tick` 中 `progress / 8.0F`）。
- 语义错位的 passive 见 §2（清的是只给玩家的抗性 255）。

### 3.5 沙虫 SandwormEntity
- 实机配置与代码默认都在韧性黑名单 → 无韧性 → `isStunPaused` 恒 false。
- 若挂上韧性：`tick`（javap `L638`）只做战斗时间/天气类逻辑与 `super.tick`；状态机由 `StateGoal`（反编译源码 `SandwormEntity.java:345`；`StateGoal.java:17-19` 在 goal tick 里调 `stateController.tick()`）驱动，随 aiStep 一起冻结；伤害路径 `hurt(DamageSource)` → `hurt(parts[1], ...)` → `reallyHurt` → `super.hurt`（javap `L1095/L1113/L1193`），没有 tick 计时伤害闸门。`serverBaseTick` 里的 `recentDamageResetTimer` 只影响体节破绽累计（`recentDamage>=25` → `makeSegmentDamaged`），不挡伤害。
- 暴露门：`isHiddenUnderground()` 读 `DATA_IS_HIDDEN`（synced），`isAttackable()`（javap `L1901`，@0–@19 `!isHiddenUnderground() && super`）与 `isPickable()`（`L1914`，@0–@19）才是实际的门；状态机在 tick 内切换该标志，定身冻结期间保持进入时的值。埋地时 `isPickable=false`，射线选不中，同样可能白给定身。`SandwormStunPassiveMixin` 的 `isInvulnerable()` 只覆盖 DYING → 改错门。
- 死亡/阶段：`shouldCancelDeath`（javap `L2566`）非 dying → `startDeathSequence()`（replaceStateAfterIdle(DYING)、phase=1）+ return true；否则 return `!stateController.isStateActive(DEAD_STATE)`。状态机冻结、解冻续跑；这部分与旧文档一致。

## 4. 2026-08 文档逐条状态

| 旧文档说法 | 现版（2.1.2 JAR + 1.8.391） |
|---|---|
| 统一根因：转阶段全在 `LivingEntity.tick` 链内推进，暂停 tick → 状态已设但推进不走 | 机制仍对（Boss 自己重写 tick，状态机在 tick/goal 内）；但现版 `BlockFactorysBossStunMixin` 在 5 个 Boss 的 tick HEAD cancel，且 `BossToughnessManager` 在 `health<1.0f` 时自动解定（`:411-422`），16% 伤害也可提前解定（`:286-316`），所以“卡住”不再成立。 |
| 破刹时没被定住，仍在攻击 | 对雪怪/冥界骑士/飞龙（实机已移出黑名单）不成立；对克拉肯/沙虫（实机仍在黑名单）成立；代码默认配置下对 4/5 成立。 |
| 飞龙：dieAnimtime=88，解冻后 health≤0.1 永久跳过转阶段 | 2.1.2 飞龙死亡走 `dead` 状态 180t timer + `hurt(999999)`；`DATA_DIE_ANIMTIME` 写入后没有可达读取点。`manageState` 的 `health<=0.1` 只在已进 dead 时出现，不是永久跳过。 |
| 雪怪：dieAnimtime 递减 → hurt(999) 真杀 | 2.1.2 雪怪 lethal 分支直接 `setHealth(0.1)` + `return true`，未写 DIE_ANIMTIME；走 `DEATH` 状态 112t → `enrage=6` → 再被命中 discard。`baseTick` 的 dieAnimtime 分支对雪怪是死代码。 |
| 冥界骑士：fake_dead / 1 血 | 解定后 85t fake_dead → resurrect 440t → 回满血 + phase 2 + hpGate 重置（javap `L3961-3983`）。不再卡。 |
| 修复方向 A/B/C | 现版采用 B 类的“按实体类名单专属处理”（`BlockFactorysBossStunMixin`）+ 通用生命 <1 / 16% 解定，未采用 A（tick 照跑停 AI）或 C（伤害 clamp）。 |

## 5. 建议（仅结论，未落盘）

1. 先对齐配置：`Config.java:208-222` 的默认黑名单与 5 只 Boss 的兼容代码自相矛盾；实机 `lensouls-common.toml:158` 里 `kraken`/`sandworm` 若确实想要韧性，需要移出黑名单。
2. 若要让“破刹=停手停阶段”彻底成立：把 5 只 Boss 的上游无敌窗（雪怪 enrage 0/1、冥界骑士 `isCinematic`、飞龙 phase -1/1/4、沙虫 hidden）纳入 `StunPauseHelper.isExemptFromStun`，使拍照削韧在这些窗口内不累计；否则拍照可在过场期触发定身后整段伤害被挡。
3. 修正 4 个“语义空转”的 Passive：雪怪/飞龙护甲清零改到 hurt/伤害事件；克拉肯改为清玩家抗性 255 或删除；沙虫改到 `isAttackable/isPickable`（或 hidden 标志）或删除。
4. 独立实体（已发射的冰刺/剑气/火球/灵魂冲击波/毒液、延迟爆、克拉肯触手、龙守卫）不在 tick 取消范围；若目标是“定身=完全停火”，需按 owner（`OwnableByAllEntity` / `getOwnerUUID`）额外冻结这些实体。
5. 注释漂移：`BossStunTickMixin.java:40-41` 写“改由 BlockFactorysBossStunMixin 选择性压制移动/攻击，tick 仍跑”，而后者实际是 HEAD 整段 cancel；`InfernalDragonStunPassiveMixin.java:14-18` 的“zero it during stun”在定身期不成立。

## 6. 复核命令（可复现）

```powershell
$jar = '.../mods/[首领崛起] block_factorys_bosses-2.1.2-neo-1.21.1.jar'
javap -p -c -cp $jar net.unusual.block_factorys_bosses.entity.boss.yeti.YetiEntity
javap -p -c -cp $jar net.unusual.block_factorys_bosses.entity.boss.knight.UnderworldKnightEntity
javap -p -c -cp $jar net.unusual.block_factorys_bosses.entity.boss.dragon.boss.InfernalDragonEntity
javap -p -c -cp $jar net.unusual.block_factorys_bosses.entity.boss.kraken.KrakenEntity
javap -p -c -cp $jar net.unusual.block_factorys_bosses.entity.boss.sandworm.SandwormEntity
javap -p -c -cp $jar net.unusual.block_factorys_bosses.entity.boss.AbstractBossEntity
# 文本行号在不同 JDK 可能偏移，用方法名+字节码偏移定位；本文行号基于 JDK 21.0.10
```
