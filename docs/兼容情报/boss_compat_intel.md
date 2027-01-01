# 摄影奇境 · Boss 兼容情报（未深度兼容目标批）

> 采集日期：2026-12-31（工作区时间）
> 范围：主线已进入、尚未完成 LenSouls 深度兼容的 7 个模组 / 23 个 Boss。
> 方法：只读实例 `mods/` 里的实际 JAR，用 Vineflower 1.10.1 反编译到 `.scratch/compat_intel/src/<mod>/`（临时，不交付），逐类静态核对；HP/护甲取 `createAttributes()` 或 `BossEntities` 注册块的属性基值（Config 覆盖另注明）；查不到的写 `unknown`，不做推测。
> 反编译源码中的行号可用于复核；本文件不修改任何代码、实例或数据包。

## 总览

| 模组 | 命名空间 | Boss 数 | 主基调 |
|---|---|---|---|
| RadiationZoneReborn `[辐射荒原]` 1.2.3.1 | `radiation_zone_reborn` | 3 | 原版 AnimationState + MCreator 过程，状态机字段多 |
| CultOfAzazel `[阿撒泻勒]` 1.1.4.12 | `netherman` | 2（本体 + 人形） | GeckoLib |
| WrathOfPaimon `[派蒙之怒]` 0.0.4 | `wrathofpaimon` | 1 | GeckoLib + 独立招式/场地控制器 |
| ConfluenceOtherworld `[汇流来世]` 1.2.15 | `confluence` | 9 | 注册表统一属性 + 大部分 GeckoLib |
| HarshEncounters 1.0.2 | `harsh_encounters` | 2 | 原版 AnimationState（MCreator） |
| BlackeysBossBattle `[Blackey的Boss战]` 1.7.2 | `thedecay` | 5 | 原版层级模型 + 自研 animTime/攻击管理器 |
| DevourerOfGods `[神明吞噬者]` 1.2.0-hotfix2 | `dog` | 1（头 + 约 100 节体节 + 尾） | GeckoLib |

---

## 1. RadiationZoneReborn（`radiation_zone_reborn`）

| Boss | 实体类 / 注册 ID | 基础血量 / 护甲 | 阶段 / 无敌帧字段 | 部件结构 | 动画库 | 定身冻结风险 | 伤害免疫 | 召唤条件 | 攻略要点 |
|---|---|---|---|---|---|---|---|---|---|
| 腐朽图腾 | `net.mayoi.radiationzonereborn.entity.DecayedTotemEntity` / `radiation_zone_reborn:decayed_totem` | 180 / 4（击退抗性 0.4 档） | `DATA_in_sleep`、`DATA_start_tick`、`DATA_in_attack`、`DATA_attack_type`、`DATA_attack_tick`、`DATA_in_hurt`、`DATA_hurt_tick`、`DATA_can_range`、`DATA_recover_tick` | 单体 | 原版 `AnimationState`（11 个状态，过程驱动） | 中：睡眠/苏醒/攻击/受击全走数据字段，定身只停 AI 时 `hurt` 与过程仍会改字段；攻击型 2 的 tick 12–50 是免伤窗 | `FALL`、`DROWN` 直接免伤；其他伤害非镐 0.75×、镐 1.5×；攻击 2 的 12–50 tick 免伤；睡眠/起身期间 `hurt` 返回 false | 结构 `radiation_zone_reborn:totem_temple`；刷怪蛋；精确触发 unknown | 睡眠时先清周围；注意 `DATA_can_range` 的远程；镐伤害加成 |
| 砂岩凋零 | `...entity.SandstoneWitherEntity` / `radiation_zone_reborn:sandstone_wither` | 320 / 10（击退抗性 1.0） | `DATA_in_phase3`（血量 ≤50% 进入分支）、`DATA_attack_tick_mainhead/lefthead/righthead`、`DATA_attack_tick_eye`、`DATA_rush_cd/rush_type/attack_tick_rush`、`DATA_spawn_tick/in_spawn`、`DATA_death_tick/in_death`、`DATA_break_block/can_break`、`DATA_hurt_break` | 单实体多“头”（主/左/右 + 眼），无独立部件实体 | 原版 `AnimationState`（9 个） | 中：`bossInfo` 血条 + 多套攻击 tick 数据；定身可能卡在 `in_spawn`/`in_death`/`in_attack_rush` 等布尔状态 | 未重写 `isInvulnerableTo`；`hurt` 内置阶段/死亡挡伤（血量 ≤1/2 进入 phase3，致死时走 `DATA_death_tick`） | 在荒地砂岩上右键 `dustorm_eye`（`DustormEyeRightClickBlockProcedure`：目标格与下方为 `wasteland_sandstone` 且左侧为空气，生成 `sandstone_wither` 并销毁方块）；刷怪蛋 | 先清小头/眼；半血转阶段前留爆发；注意破方块与冲刺 |
| 荒地暴君 | `...entity.WastelandsTyrantEntity` / `radiation_zone_reborn:wastelands_tyrant` | 240 / 4（击退抗性 1.0） | `DATA_phase` / `DATA_phase_tick` / `DATA_in_phase`、`DATA_sleep` / `DATA_in_sleep_getup` / `DATA_sleep_tick`、`DATA_in_hurt` / `DATA_hurt_tick`、`DATA_jumpback_*`、`DATA_can_recover*`、`DATA_attack_type` / `DATA_attack_tick` | 单体 | 原版 `AnimationState`（19 个） | 高：`hurt` 在 `in_phase`、`sleep`、`in_sleep_getup` 时一律 `return false`；定身/卡 AI 时如果正处转阶段，会保持免伤；阶段切换用 `setHealth(1.0)` 强制续命两次 | 未重写 `isInvulnerableTo`；`hurt` 阶段免伤见左；无元素免疫 | 结构 `radiation_zone_reborn:wastelands_tyrant_nest`；刷怪蛋；精确触发 unknown | 三阶段（phase 1→2→3，致死伤害触发转阶段并锁 1 血）；睡眠可被唤醒（唤醒起身期间免伤）；跳砸/冲刺看 `DATA_in_jumpback`/`rush` |

要点：
- 三个 Boss 都继承原版 `Monster`，没有 `GeoEntity`；动画是 MCreator 的 `AnimationState.animateWhen(...)`，与实体 `tickCount` 绑定，**不是** AI 驱动。用「AI 停摆」做定身时动画仍会播放，反而可能出现「定身中做完整套攻击动作」——后续兼容需要把 `hurt`/过程里的攻击 tick 也停掉，或直接走白名单不做定身。
- 砂岩凋零的 `ServerBossEvent` 用 `BossBarColor.YELLOW`；荒原暴君 `GREEN`；图腾无 BossBar。
- 现有 LenSouls 覆盖（来自 `encounterable_mobs.csv` 统计）：`decayed_totem` 仅弱点、`sandstone_wither` 仅弱点、`wastelands_tyrant` 仅弱点；照片/攻击者元素/toughness 均空白。

---

## 2. CultOfAzazel（`netherman`）

| Boss | 实体类 / 注册 ID | 基础血量 / 护甲 | 阶段 / 无敌帧字段 | 部件结构 | 动画库 | 定身冻结风险 | 伤害免疫 | 召唤条件 | 攻略要点 |
|---|---|---|---|---|---|---|---|---|---|
| 阿撒泻勒（本体） | `com.benji.netherman.common.entity.AzazelEntity` / `netherman:azazel` | 800 / 无护甲属性（击退抗性 1.0）；`AzazelConfig.MAX_HEALTH` 运行期覆盖 | `IS_AGGRO`、`ATTACK_STATE`、`PHASE_STATE`、`MERCY_TICK`；`health <= maxHealth * 0.05` 且 `attackState < 9` 触发处决/怜悯分支（`isInstantKill` 例外） | 单体（GeckoLib 模型） | GeckoLib（`GeoEntity` + `AnimationController` + `RawAnimation`） | 中：GeckoLib 动画由实体 tick 驱动，冻结移动仍会播动画；`ATTACK_STATE`/`PHASE_STATE` 与怜悯 tick 独立于 AI，定身期间若血量跨 5% 会进处决分支 | 未重写 `isInvulnerableTo`；`hurt` 内仅在 `health <= 5% && attackState < 9` 有特判；无弹射物/火/爆炸专项免疫 | 祭坛事件 `AzazelAltarEvent`：在 `nether_spawner` 四周（北/南/东/西）放金块后触发 `checkAndSpawnAzazel`；刷怪蛋 | 血量压到 5% 以下会触发特殊分支，注意留击杀手段；无护甲属性，依赖血量与击退抵抗 |
| 阿撒泻勒（人形/二阶段） | `...entity.AzazelHumanEntity` / `netherman:azazel_human` | 1000 / 无护甲属性；`AzazelConfig.HUMAN_MAX_HEALTH` 覆盖 | `BOSS_STATE`、`DIALOGUE_TICK`、`ATTACK_TIMER`、`IS_PHASE_2`；`hpPct <= 0.3` 且未触发时进入二阶段（`phase2Triggered`） | 单体 | GeckoLib | 中：`IS_PHASE_2` + 目标选择器（`AzazelHumanPhase2Goal`）与 `ATTACK_TIMER`；定身可能卡在 `BOSS_STATE` 对话/演出态 | 未重写 `isInvulnerableTo` | 由 `AzazelEntity` 的演出流程切换/`ModGameEvents` 触发，精确条件 unknown；刷怪蛋 | 30% 血进二阶段；注意对话/演出期间状态机 |

要点：
- 两者都是 `GeoEntity`，`KNOCKBACK_RESISTANCE` 1.0；本体 `createAttributes()` 给 800 血、移速 0.2，运行期再用 Config 覆盖。
- 现有 LenSouls 覆盖：`azazel` 仅弱点（water:0.5）；`azazel_human` 弱点 + 攻击者元素。照片与 toughness 空白。

---

## 3. WrathOfPaimon（`wrathofpaimon`）

| Boss | 实体类 / 注册 ID | 基础血量 / 护甲 | 阶段 / 无敌帧字段 | 部件结构 | 动画库 | 定身冻结风险 | 伤害免疫 | 召唤条件 | 攻略要点 |
|---|---|---|---|---|---|---|---|---|---|
| 派蒙 | `com.github.wal_bos.wrathofpaimon.paimon.entity.PaimonEntity` / `wrathofpaimon:paimon` | 400 / 6（击退抗性 1.0）；运行期按 `encounterScale` 设 400 或 500，并多次重置（`setBaseValue(400/500 * encounterScale)`） | `PHASE2_AWAKEN = 26`；大量独立招式类（`PaimonCombatDirector`、`PaimonMoveFactory`、`moves/*`）与 `PaimonArenaController`；`RawAnimation` 含 `fakedeath`、`phase2_awaken`（播放并保持） | 单体（GeckoLib 模型）+ 场地/招式控制器/危险区（`PaimonHazards`、`PaimonHitboxes`、`PaimonBlockBreaking`） | GeckoLib（`GeoEntity`、多 `AnimationController`） | 高：招式由 `PaimonCombatDirector`/各 Handler tick 驱动，不依赖寻路；单纯冻结 AI 不会停招式，且 `fakedeath`/`phase2_awaken` 为 `thenPlayAndHold`，定身若不锁控制器会卡在持帧动作 | 未重写 `isInvulnerableTo`；无弹射物/火/爆炸专项免疫（未见专项） | 结构 `wrathofpaimon:paimons_castle`（下界，`nether_wastes`/`soul_sand_valley`）；刷怪蛋；精确触发 unknown | 注意 `encounterScale` 影响血量；二阶段唤醒（tick 26）与 `fakedeath` 演出；招式表含 BlackSunCollapse、FinalSentence、Kneel、Rampart 等（见 `moves/` 目录） |

要点：
- 该类是 `PathfinderMob` 而非 `Monster`，但注册 `MobCategory.MONSTER`；无 `isInvulnerableTo` 重写。
- 现有 LenSouls 覆盖：`paimon` 五表全空（`LS:blank`）。

---

## 4. ConfluenceOtherworld（`confluence`）

> 属性统一来自 `org.confluence.mod.common.init.entity.BossEntities` 的 `CreatureAttributeBuilder` 注册块（非实体类内 `createAttributes`）。舞台/专家难度另有 `CreatureDifficultyScaling` 倍率，下表写注册基值。

| Boss | 实体类 / 注册 ID | 基础血量 / 护甲 / 韧性 | 阶段 / 无敌帧字段 | 部件/克隆体 | 动画库 | 定身冻结风险 | 伤害免疫 | 召唤条件 | 攻略要点 |
|---|---|---|---|---|---|---|---|---|---|
| 史莱姆王 | `org.confluence.mod.common.entity.boss.KingSlime` / `confluence:king_slime` | 728 / 5 / 2（攻击 17） | `DATA_PHASE`（`CombatPhase`: NORMAL/SHRINKING/ENLARGING）、`DATA_PHASE_TICKS`；`Balance(85,3,4)` | 分裂小史莱姆（`spawnSplitSlimes`，基础 20 份，`KING_SLIME_LARGE_MINIONS` 配置可改）；王冠模型实体 `crown_of_king_slime_model`（纯视觉） | 原版 `MobRenderer` + `BaseSlimeModel`（挤压动画走原版） | 低-中：挤压动画走原版 limbSwing，冻结自然；但分裂/缩放阶段用 `clientPhaseTicks` 与 `DATA_PHASE`，定身若打断 `SHRINKING/ENLARGING` 可能卡相位 | 未重写 `isInvulnerableTo` | 史莱姆雨事件（`SlimeRainGameEvent`：杀够史莱姆后生成，`spawn_during_slime_rain` 标签）；刷怪蛋 | 清小史莱姆；半血以下更凶（`belowHealth(0.5F)` 攻击次数） |
| 克苏鲁之眼 | `...boss.EyeOfCthulhu` / `confluence:eye_of_cthulhu` | 947 / 6 / 2（攻击 8） | `DATA_COMBAT_STATE`（IDLE/STARING/DASH_WINDUP/DASHING/TRANSFORMING/LEAVING）、`DATA_COMBAT_STAGE`、`DefenseState`（WOUNDED/CRITICAL）、`stateTicks`；`getTransformationHealthThreshold` 判转阶段；`isExpert() && health < 30%` 低血增伤 | 小怪 `servant_of_cthulhu`（`ServantOfCthulhu`）；`BossProjectileReflection` | GeckoLib（`BossGeoRenderer`） | 中：状态机 + `stateTicks`；空中 `noGravity/noPhysics` 写死（`setNoGravity(true); noPhysics=true`），定身若改重力/碰撞需回滚 | 未重写 `isInvulnerableTo`；`canAttack` 排除 DemonEye/ServantOfCthulhu | 夜间自然生成（`BossDelaySpawner.spawnEyeOfCthulhu`：`EYE_OF_CTHULHU_NATURE_SPAWNING` 开、无事件进行、未击败、33% 概率）；刷怪蛋 | 一阶段绕圈观察后冲撞，二阶段（低血转换）无护甲；注意月亮事件抑制自然刷新 |
| 世界吞噬怪 | `...boss.EaterOfWorlds` / `confluence:eater_of_worlds` | 单节基值 55 / 2 / 0（攻击 13）；总血 `getMaxHealth() + segmentMaxHealth()*60`；尾节攻击 5、护甲 5、韧性 2；`Balance(0.3, 100, 120, 0.62, 300.0)` | `restructuring`、`headDeathRuleHandled`、`PRIMARY_HEAD`、`ENCOUNTER_UUID`；`BodySection.TAIL`；`MovementPhase` WANDER/ALIGN/DASH；`splitAt(index)` 被击断后分裂成新头（`spawnSplitHead`） | 体节实体 `confluence:boss_worm_segment`（`BossWormPart`，由 `EaterOfWorlds` 持有 `segments` 列表）；断节会分裂/重组 | GeckoLib（`BossWormPartRenderer` 为 `BossGeoRenderer`） | 高：多节独立实体 + 每节跟随插值（`clientLerp*`）；定身只停头会让体节继续跟随/弯曲，且 `restructuring` 重组标记可能卡死免伤判断 | 未重写 `isInvulnerableTo`；段级 `hurtSegment` 处理受伤与 `segment.isInvulnerableTo(source)`；`Y` 轴/重生期状态见 `restructuring` | 击碎腐化之地暗影珠（`ShadowOrbBlock`，计数达标后 `ModUtils.summonBoss`）；刷怪蛋 | 60 节链条（`*60`），断节分裂；毒液喷吐、对齐后冲刺 |
| 克苏鲁之脑 | `...boss.BrainOfCthulhu` / `confluence:brain_of_cthulhu` | 553 / 7 / 2（攻击 15，击退 2.5） | `DATA_PHASE_TWO`、`DATA_PHASE_ONE_STATE`（SUMMONING/APPROACHING/FADING_OUT/FADING_IN）、`DATA_PHASE_TWO_STATE`（TRANSFORMING/STALKING/DASHING/FADING_OUT/FADING_IN/APPROACHING）、`neuronHealth` 映射、`isInvulnerableTo`：`!isPhase2() || super...` → 一阶段无敌 | 3 个 `BrainFake` 幻象（`illusions[3]`，`brain_fake`）；神经元小怪（`neuronCount` 等计数） | GeckoLib（`BossGeoRenderer`） | 高：一阶段靠幻象/神经元，`isPhase2` 与幻象实体绑定；定身停 AI 后神经元仍存在会永久一阶段无敌；二阶段 `noPhysics` 飞行 | 一阶段对所有伤害免疫（`isInvulnerableTo` 返回 true，除 `super` 放行项）；二阶段正常 | 击碎猩红之地猩红之心（`CrimsonHeartBlock`，与暗影珠同逻辑 `ModUtils.summonBoss`）；刷怪蛋 | 先清神经元打破一阶段无敌；二阶段分身/闪现+冲刺 |
| 血肉墙 | `...boss.WallOfFlesh` / `confluence:wall_of_flesh` | 2912 / 9 / 3（攻击 39，击退 2.0） | `DATA_PHASE_TWO`（血量 < 50% 触发）、`CombatState.WOUNDED`、`BodySection.EYE`、`FORWARD`、`PART_TARGETS`；`hurtFromPart` 汇总部件伤害 | `parts` 数组 = `eyeAnchors + mouthAnchors`（`WallOfFleshEye` / `WallOfFleshMouth` / `WallOfFleshPart` 父类）；`the_hungry` 小怪（`MonsterEntities.THE_HUNGRY`） | GeckoLib（`GeoEntityRenderer`） | 高：部件实体独立存在且 `PART_TARGETS` 同步；`noGravity/noPhysics` 写死；定身若停主实体，眼睛/嘴巴仍可能跟位；`hurtFromPart` 需保留来源 | 免疫火焰（`isInvulnerableTo`: `IS_FIRE` 直接 true，除 `super`）；其他类型未屏蔽 | 向导巫毒娃娃（`GuideVooDooDollItem`）在下界熔岩中销毁触发 `summon`（要求 `OverworldUtils.inUnderworld` 或配置 `ALLOW_FLESH_BOSSES_OUTSIDE_UNDERWORLD`）；刷怪蛋 | 50% 进二阶段（移速倍率 1.45）；注意 `the_hungry` 和眼/口部件；被推线时保持距离 |
| 血肉山 | `...boss.HillOfFlesh` / `confluence:hill_of_flesh` | 3824 / 3 / 1（基础攻击 1） | `DATA_INITIALIZING`、`DATA_OUTER_RADIUS`、`DATA_INNER_RADIUS`；`phase2`（血量 <50%）；`DamageZone`（ATTACHED 攻击 10 / INNER 40 / OUTER 40）；`EncounterTicks`/`expandingTicks`/`damageTimer` | `parts[10]`：前 5 个 `HillOfFleshEye`、后 5 个 `HillOfFleshMouth`（内部类，独立子实体） | GeckoLib（`BossGeoRenderer`） | 高：`noPhysics=true` 写死，多部件 + 半径扩张；本体 `isInitializing()` 时无法被攻击，定身/卡 tick 若停在 `INITIALIZING` 会永久免伤 | 部件 `Part.hurt` 转发到本体且伤害 ×2.0，要求本体 `!isInitializing()`、`!isInvulnerableTo(source)`、`!EnemyDamageRules.blocks(...)`；无元素专项免疫 | 向导巫毒娃娃且 `IsWall=false`（`GuideVooDooDollItem.summon(... , isWall=false)`）在下界熔岩销毁；刷怪蛋 | 巨型多部件，先打部件/靠近内圈；50% 进二阶段 |
| 蜂王 | `...boss.QueenBee` / `confluence:queen_bee` | 1238 / 4 / 1（攻击 15，击退 2.0） | `DATA_COMBAT_STATE`（INITIALIZING/IDLE/SUMMONING_BEES/SUMMONING_STINGERS/PRE_DASH_IDLE/PRE_DASH/DASHING）、`DATA_ANGRY`、`Temperament` CALM/ENRAGED；专家低血时护甲 4→9、韧性 1→4（`healthLoss()`） | 召唤蜜蜂/毒刺小怪（`maxOwnedHornets`，`Balance(20,10,1.0)`） | GeckoLib（`BossGeoRenderer`） | 中：`noGravity/noPhysics` 写死，状态机 + `stateTicks`；定身停 AI 时召唤物仍存在 | 未重写 `isInvulnerableTo` | 破坏蜂巢内幼虫块（`LarvaBlock.onRemove`：基座部分被动后 `ModUtils.summonBoss`）；刷怪蛋 | 低血更硬（专家），清蜜蜂；冲刺前有 `PRE_DASH` 预兆 |
| 骷髅王 | `...boss.Skeletron` / `confluence:skeletron` | 2288 / 5 / 2（攻击 19） | `CombatState`：FLOATING/SPINNING/ENRAGED（ENRAGED 状态 `attackDamage=9999`、`armor=9999`）；`phase2`、`destroyedHands`、`combatCycle`、`DATA_SPINNING`；专家：血量 <75% 或剩手 <2 进 SPINNING/相位 | 2 只 `SkeletronHand`（`skeletron_hand`，`HandMaxHealth` 存档字段），`onHandDestroyed` | GeckoLib（`BossGeoRenderer`） | 高：头 + 双手三实体，手被毁/定身时相位转换与 `SPINNING` 判定可能卡；`noGravity/noPhysics` 写死 | 未重写 `isInvulnerableTo`；ENRAGED 状态属性极端（9999） | 地牢入口 `OldManNPC.summonSkeletron`（对话交互）；或夜间击杀 `ClothierNPC` 且玩家带 `CLOTHIER$KILLER` 饰品；刷怪蛋 | 先拆手（<75% 或 <2 只手触发 SPINNING）；ENRAGED 阶段极危险 |
| 独眼巨鹿 | `...boss.DeerClops` / `confluence:deerclops` | 3094 / 5 / 2（攻击 11，体型 3×7） | `DATA_COMBAT_STATE`（IDLE/ROAR/ROARING/CHASE/ATTACK）、`AttackPattern`（THROWN_ICE/SHADOW_HAND/ICE_PILLAR）、`DATA_FAR_INVULNERABLE`；`isInvulnerableTo`：远距离（`isFarForInvulnerable`）免疫（除 `BYPASSES_INVULNERABILITY`） | 单体（投掷冰/阴影手/冰柱为投射物） | GeckoLib（`BossGeoRenderer`） | 中：`Phasing` 存 `noPhysics`/`setNoGravity`（`addAdditionalSaveData` 写 `Phasing`）；定身需同时清 `Phasing`，否则穿墙/悬空 | `isFarForInvulnerable()` 时免疫（与 `super` 合并）；无火/爆炸专项 | 下雨天自然生成（`BossDelaySpawner.spawnDeerClops`：`DEERCLOPS_NATURE_SPAWNING` 开、`level.isRaining()`）；刷怪蛋 | 保持距离会被远距无敌限制，需要贴近输出；三种攻击模式 |

要点：
- 9 个 Boss 的 `BossEntities` 都在属性构建器里带 `bossBalance(...)`（具体数值见各 `Balance` record），改数值时注意 `CreatureDifficultyScaling` 会再乘世界/专家系数。
- 动画：除史莱姆王走原版 `BaseSlimeModel` 外，其余 8 个均为 GeckoLib（`BossGeoRenderer` / `GeoEntityRenderer`）；体节与骨架类（`BossWormPart`、`WallOfFleshPart`、`HillOfFlesh.Part`、`SkeletronHand`）各自独立注册。
- 现有 LenSouls 覆盖：9 个 Boss 全部 `LS:blank`（五表全空，见 `bosses.csv` 与 `encounterable_mobs.csv`）。

---

## 5. HarshEncounters（`harsh_encounters`）

| Boss | 实体类 / 注册 ID | 基础血量 / 护甲 | 阶段 / 无敌帧字段 | 部件结构 | 动画库 | 定身冻结风险 | 伤害免疫 | 召唤条件 | 攻略要点 |
|---|---|---|---|---|---|---|---|---|---|
| 雷电风暴元素 | `net.mcreator.harshencounters.entity.VoltaicStormElementalEntity` / `harsh_encounters:voltaic_storm_elemental` | 280 / 10 / 韧性 4（击退抗性 10.0） | `PHASE`（`<=1` 且血量 ≤50% 且 `getActionState()==0` 进 2 阶段）；`IAnimatedMiniboss` 基类自带 action state；`bossInfo` 血条 | 单体 | 原版 `AnimationState`（12 个：idle/basic1/basic2/rumble/spin/summon/enraged/jump/land/asleep/wake/death） | 中-高：行动由独立 goal（`VSEPhase2Goal`、`VSESummonGoal`、`VSESpinGoal`、`VSERumbleGoal`、`VSEJumpGoal` 等）驱动；定身停 goal 后 attack state 可能不推进；血量转阶段在 `hurt` 外由 tick 触发 | 未重写 `isInvulnerableTo` | 只查到刷怪蛋（`HarshEncountersModItems.VOLTAIC_STORM_ELEMENTAL_SPAWN_EGG`）；自然来源 unknown；结构 `harsh_encounters:thunderous_tower`（`stony_peaks`/`windswept_hills`）关联待核 | 半血进二阶段并召唤（`VSESummonGoal`）；电系攻击为主 |
| 设计者（Deviser） | `net.mcreator.harshencounters.entity.DeviserEntity` / `harsh_encounters:deviser` | 440 / 13 / 韧性 4（击退抗性 10.0） | `PHASE`（`<=1` 且血量 ≤50%、`actionState==0` 进 2 阶段）；`hurt` 里 `heal(maxHealth * 0.05F)`（回血/格挡类招式）；`enableRain`；`phase2` AnimationState；`IAnimatedBoss` | 单体 | 原版 `AnimationState`（18+ 状态） | 高：`Deviser*Goal` 系列（Parry/Evade/Counter/Beam/Dash/Skyfall/SpearRain/Ultimate）各自驱动；定身停 AI 会把 `block/counter/evade` 等状态锁在半途，且 `heal(5%)` 可能重复触发 | 未重写 `isInvulnerableTo`；`hurt` 内回血（5% maxHealth） | 结构 `harsh_encounters:thunderous_tower` 中的 `voltaic_storm_pedestal`（`VoltaicStormPedestalBlockEntity.tick`：激活后 `summonTimer` 倒计时归零 → `destroyBlock` → 生成 `DeviserEntity` 并 `MobSpawnType.STRUCTURE`）；刷怪蛋 | 半血二阶段；有格挡/闪避/反击，注意光束与空降 |

要点：
- 两个 Boss 都是 MCreator 风格的「原版 AnimationState + Goal 列表」，没有 GeckoLib；`KNOCKBACK_RESISTANCE` 直接给 10.0（实际免疫击退）。
- 现有 LenSouls 覆盖：两者均有弱点 + 攻击者元素；照片与 toughness 空白。

---

## 6. BlackeysBossBattle（`thedecay`）

| Boss | 实体类 / 注册 ID | 基础血量 / 护甲 | 阶段 / 无敌帧字段 | 部件结构 | 动画库 | 定身冻结风险 | 伤害免疫 | 召唤条件 | 攻略要点 |
|---|---|---|---|---|---|---|---|---|---|
| 腐朽（The Decay） | `com.thedecay.entity.TheDecayEntity` / `thedecay:the_decay` | 450 / 12（击退抗性 1.0）；常量 `MAX_HEALTH=450` | `DATA_ACTION`、`DATA_PHASE`（`DecayPhase`）、`DATA_STAGE`、`DATA_STRENGTH`（力量层数）、`DATA_DORMANT`、`DATA_ANIM`、`DATA_ANIM_TIME`；`phase2Sequence`（`Phase2Sequence`）；`isInvulnerableTo`：`isCinematic()` 时免疫（除 `BYPASSES_INVULNERABILITY`）；`isPhase3Transitioning() || isDying() || isDormant() || awakenTicks > 0 || phase2Sequence.isActive()` 期间免疫 | 单体（原版层级模型 `TheDecayModel extends HierarchicalModel`）；`MirrorIllusionRenderer` 可克隆渲染 | 原版层级模型 + 自研 `animTime` 插值（`getAnimTime(partial)`，`DecayAnim` 枚举） | 高：整个攻击/阶段由 `attackManager` 与 `phase2Sequence` 驱动，定身若只停 AI 不会停 `phase2Sequence`（会继续推进并进入 `completePhase2Entry`），可能卡在免伤窗 | `isCinematic()` 时免疫（除 `BYPASSES_INVULNERABILITY`）；转阶段/濒死/休眠/醒来/演出期间免疫 | 结构 `thedecay:ancient_citadel`/`temple_of_the_first_hero` 等；`TheDecayMod` 注册；精确触发/事件 unknown（`DecayEvents`、`PlayerButcherManager` 负责伤害事件）；刷怪蛋 | 注意阶段免伤窗与力量层数（`strengthMultiplier`），力量层数会放大攻击 |
| 希尔瓦纳（Sylvaneth） | `com.thedecay.entity.sylvaneth.SylvanethEntity` / `thedecay:sylvaneth` | 600 / 无护甲属性（击退抗性 1.0）；`DecayConfig.SYLVANETH_MAX_HEALTH` / `SYLVANETH_AWAKENED_MAX_HEALTH` 运行期覆盖 | `DATA_STATE`（State: SLEEPING/WAKING/BATTLE/TRANSITION/HEART/DYING）、`DATA_ANIM`、`DATA_ANIM_START`、`DATA_DRAGON`（龙形态）、`DATA_DEFENSELESS`、`DATA_MUSIC_PLAYERS`；字段 `guardPhase`、`defenseless`、`ultUsed`、`mirrorOwner`、`minionTarget`；`isInvulnerableTo`：`mirrorOwner == null && state == BATTLE` 时 `super`（`skill == 11` 例外免疫），否则 true（镜中召唤体不可被普通伤害） | 单体 + 小怪（`minionTarget`、`SilverbloodSpearItem` 投矛）；可被 `MirrorOfRancor` 镜像召唤 | 自研 `animTime` 插值 + 原版模型 | 高：`State` 与 `skill`、`guardPhase`、`thrownSpear`、`mirrorOwner` 联动；定身若停在 `TRANSITION/HEART`，免伤会保持 | `state != BATTLE`（且 `mirrorOwner == null`）时免疫；`skill == 11` 时免疫（除 `BYPASSES_INVULNERABILITY`）；`mirrorOwner != null` 时免疫普通伤害 | 结构/祭坛类事件；`TheDecayMod`；精确条件 unknown；刷怪蛋 | 睡眠→苏醒→战斗→心脏阶段；有「无防备」窗口（`DATA_DEFENSELESS`） |
| 怨毒之镜 | `com.thedecay.entity.mirror.MirrorOfRancorEntity` / `thedecay:mirror_of_rancor` | 600 / 14（击退抗性 1.0）；`DecayConfig.MIRROR_MAX_HEALTH/MIRROR_ARMOR` 覆盖；`TARGET_MAX_HEALTH_RATIO = 0.1F` | `DATA_STATE`（`MirrorState`: PHASE1/PHASE2/PHASE3/…）、`DATA_ANIM`、`DATA_ANIM_START`、`DATA_MUSIC_PLAYERS`；阶段血线 `phase2Health()=max*0.6667`、`phase3Health()=max*0.3333`；`hurt` 在阶段切换时把血钳到血线（`health = phase2Health()` 等）；`isInvulnerableTo`：`state.vulnerable()` 才走 `super`，否则 true | 单体 + 镜像分身（`mirrorOwner`，可召唤 Sylvaneth 等）；`MirrorPhase2Brain`/`MirrorPhase1Brain` | 自研 `animTime` 插值 | 高：阶段由 `MirrorState` 驱动，只有 `vulnerable()` 状态可受伤；定身若停 state tick 会卡无敌 | 非 `vulnerable()` 状态完全免疫（除 `BYPASSES_INVULNERABILITY`）；阶段血线钳制 | 结构 `thedecay:mirror_rift`（末地）；命令 `MirrorCommands`；刷怪蛋；精确条件 unknown | 三阶段（66.7%/33.3% 血线），注意镜子分身 |
| 露娜（Luna） | `com.thedecay.entity.boss.luna.LunaEntity` / `thedecay:luna` | 300 / 12（击退抗性 0.9）；`MAX_HEALTH=300` | `DATA_PHASE`（`LunaPhase`：含 isInvulnerable、BULLET_0 等）、`DATA_DYING`、`DATA_ANIM`、`DATA_ANIM_TIME`、`DATA_MUSIC_PLAYERS`；字段 `anchor`、`introTimer`、`phaseTimer`、`vulnerableTicks`、`healthFloor`、`deathStage`；`isInvulnerableTo`：`isFightInvulnerable() || IS_DROWNING` 免疫 | 单体（部分招式召唤/弹幕由 `attacks` 对象管理） | 自研 `animTime` + 原版模型 | 高：`LunaPhase` 决定无敌与弹幕序列；定身若停 `phaseTimer` 会卡在无敌阶段 | `isFightInvulnerable()` 时免疫；溺水免疫；`healthFloor` 限制血线 | 命令 `LunaCommands`；`TheDecayMod`；常规获取 unknown；刷怪蛋 | 阶段序列循环（`BULLET_0`…），有 `vulnerableTicks` 输出窗口；注意 `healthFloor` 保护 |
| 布莱克（Black） | `com.thedecay.entity.boss.black.BlackEntity` / `thedecay:black` | 200 / 15（击退抗性 1.0）；`MAX_HEALTH=200`、`BASE_ARMOR=15`、`LAST_PHASE_ARMOR=0` | `DATA_STATE`（`BlackState`: PHASE_1_TRANSITION/PHASE_2/PHASE_3/…）、`DATA_CORRUPTED`、`DATA_ANIM`、`DATA_ANIM_TIME`、`DATA_MUSIC_PLAYERS`；字段 `anchor`、`stateTimer`、`deathStage`、`deathSwordDropped`、`healthFloor`、`ignoreFloor`；`isInvulnerableTo`：`state.isInvulnerable() || IS_DROWNING` 免疫 | 单体（`PHASE2_LINES`/`BlackLine` 时间表驱动演出） | 自研 `animTime` + 原版模型 | 高：`BlackState` 时间线 + 固定 `PHASE2_TICKS`（100/148/192/236）动画；定身停 stateTimer 会卡无敌/演出 | 阶段状态无敌 + 溺水免疫；`healthFloor` 限制 | 命令 `BlackCommands`；`TheDecayMod`；主流程入口 unknown；刷怪蛋 | 多阶段（P1→P2 转换演出→P3），`LAST_PHASE_ARMOR=0`（最后一阶段无护甲）；注意 `CORRUPTED` 机制 |

要点：
- 5 个 Boss 全部是自研 `animTime`（`getAnimTime(partial)`）与原版层级模型，不是 GeckoLib；定身兼容必须同步停 `attackManager`/`phase2Sequence`/`stateTimer`，否则动画与阶段会各自走。
- 现有 LenSouls 覆盖：5 个均 `LS:blank`。

---

## 7. DevourerOfGods（`dog`）

| Boss / 部件 | 实体类 / 注册 ID | 基础血量 / 护甲 | 阶段 / 无敌帧字段 | 部件结构 | 动画库 | 定身冻结风险 | 伤害免疫 | 召唤条件 | 攻略要点 |
|---|---|---|---|---|---|---|---|---|---|
| 吞噬者头部 | `it.yuruni.dog.entity.boss.DevourerHeadEntity` / `dog:devourer_head`（常量 `HEAD`） | 500 / Config（`DogConfig.COMMON.maxHealth`×`healthScale`、`armor`、`armorToughness`、`knockbackResistance` 运行期覆盖） | `DATA_PHASE`、`DATA_ENRAGED`、`DATA_PHASE2`、`DATA_VORTEX_X/Y/Z`、`DATA_DEATH_BUDGET`、`DATA_CHARGE_TELL`（`ChargeTell.NONE/SURGE/LOCK`）；`DevourerPhase`：IDLE/PASSIVE/AGGRESSIVE/LASER/TRANSITION/MAELSTROM/INTRO/DYING/DEVOUR/DEPARTING；血量 <25% 分支；无 `isInvulnerableTo` 重写 | 体节链：`segmentCount = 102`（含尾节，Config `segmentCount`）、`segmentSpacing = 3.28125`；尾节类型 `dog:devourer_tail`；每节 `setHeadUUID`、`segmentIndex`；`isBossPart(Entity)` | GeckoLib（`GeoEntity` + `AnimatableInstanceCache` + `AnimationController("attack_controller")`，`phaseAnimationPredicate` 用 `RawAnimation.thenLoop`；`triggerableAnim("attack")`） | 高：头部 `noGravity/noPhysics` 写死；102 节独立实体由 `spawnSegmentChain` 按历史路径（`history`）跟随；定身只停头会让体节继续滑动/挤在一起；`ChargeTell`/`phase2` 状态机独立 | 无 `isInvulnerableTo` 重写；`isBossPart` 用于排除体节；具体弹射物/火免疫 unknown | 召唤物品：`dog:cosmic_worm`（`DevourerSummonItem`，创建 `CosmicWormRitualEntity`，`RIP_AT=360`、`HEAD_SPAWN_AT=410`，头在 `SPAWN_HEIGHT=90` 处生成；`consumeSummonItem` 配置）；命令 `DogCommands` | 二阶段（`DATA_PHASE2`/`DATA_ENRAGED`）、血量 25% 以下、`tauntHealthThreshold` 等 Config 阈值；注意虚空（VORTEX）与死亡预算 |
| 体节 | `it.yuruni.dog.entity.segment.DevourerSegmentEntity` / `dog:devourer_segment`（`SEGMENT`） | 与头连接时属性基值由头写入（`maxHealth.setBaseValue(head.getMaxHealth())`、`setHealth(head.getHealth())`） | `SEGMENT_INDEX`、`headUUID`、`followTargetPos` 等；`noPhysics=true; setNoGravity(true)` | 每节 `LivingEntity`，通过 `followTargetPos`/`followTargetYRot` 跟随头部路径 | GeckoLib（`GeoEntity`） | 高：体节自己的 tick 跟随逻辑；定身若只冻结头，体节仍会按历史位置排队；需把整条链一起停或整体视为一个冻结单元 | 未重写 `isInvulnerableTo`；头侧 `isBossPart` 用于过滤 | 由 `spawnSegmentChain` 随头生成 | 头部的 `DEVOUR`/`MAELSTROM` 阶段会改变体节行为 |
| 尾节 | `it.yuruni.dog.entity.segment.DevourerTailEntity` / `dog:devourer_tail`（`TAIL`） | 继承 `DevourerSegmentEntity`（`createAttributes` 同基类） | 仅 `extends DevourerSegmentEntity`（21 行，无额外字段） | 链尾 1 节 | GeckoLib（继承） | 同体节 | 同体节 | 随头部生成 | 同体节 |

要点：
- `DevourerHeadEntity.spawnSegmentChain()` 按 `requiredPathLength() = (segmentCount + 2) * segmentSpacing` 预计算盘绕起点；默认 102 节 × 3.28125 格。
- 头部、体节、尾节分别注册实体类型（`ModEntities.HEAD/SEGMENT/TAIL`），不是单实体的子部件；LenSouls 的定身/韧性如按「单实体」处理，需要把整条链视为一个 Boss。
- 现有 LenSouls 覆盖：`dog:devourer_head` 五表全空（`LS:blank`）。

---

## 附：证据精度与待核

1. 血量/护甲均为代码内属性基值；Config 覆盖（Azazel 的 `AzazelConfig`、Paimon 的 `encounterScale`、TheDecay 的 `DecayConfig`、Dog 的 `DogConfig`）以 JAR 默认值为准，实例配置未逐项读取。
2. 「召唤条件」只列查到的代码路径；标 `unknown` 的（辐射图腾/暴君精确触发、Harsh 雷电风暴元素的自然来源、TheDecay 各 Boss 的主流程入口、Paimon 精确触发）未在反编译源码中找到直接入口。
3. 「伤害免疫」仅列 `isInvulnerableTo` / `hurt` 中明确写出的分支；原版伤害标签（弹射物、爆炸）经由父类逻辑的默认行为未逐项展开，写为「未重写/无专项免疫」。
4. 定身风险基于代码里「被谁驱动」的判断（AI goal / tick 状态机 / 自研攻击管理器 / GeckoLib 控制器），未做实机定身测试。