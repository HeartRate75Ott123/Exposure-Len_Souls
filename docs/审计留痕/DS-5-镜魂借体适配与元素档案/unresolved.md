# DS-5 未决与异常清单

- 生成时间：2027-01-01T15:28:47+08:00
- 脚本版本：1.0.0
- phantom_compat.csv：61 行（目标 61）
- phantom_elements.csv：74 行（目标 74）

## 1. 读取 / 解析异常（无静默吞错）

- 本轮运行未捕获读取/解析异常（工具返回码均为 0，或已在此逐条列出）。

## 2. 实体映射未决

- 无。74 只白名单实体均已定位到实体类（原版 4 只为固定类名）。

## 3. 原生属性待核清单（hp 为 待核）

- 'confluence:brain_of_cthulhu'（org.confluence.mod.common.entity.boss.BrainOfCthulhu）：attrs={}；原因见 evidence/source 与 notes。
- 'confluence:deerclops'（org.confluence.mod.common.entity.boss.DeerClops）：attrs={}；原因见 evidence/source 与 notes。
- 'confluence:eater_of_worlds'（org.confluence.mod.common.entity.boss.EaterOfWorlds）：attrs={}；原因见 evidence/source 与 notes。
- 'confluence:eye_of_cthulhu'（org.confluence.mod.common.entity.boss.EyeOfCthulhu）：attrs={}；原因见 evidence/source 与 notes。
- 'confluence:hill_of_flesh'（org.confluence.mod.common.entity.boss.HillOfFlesh）：attrs={}；原因见 evidence/source 与 notes。
- 'confluence:king_slime'（org.confluence.mod.common.entity.boss.KingSlime）：attrs={}；原因见 evidence/source 与 notes。
- 'confluence:queen_bee'（org.confluence.mod.common.entity.boss.QueenBee）：attrs={}；原因见 evidence/source 与 notes。
- 'confluence:skeletron'（org.confluence.mod.common.entity.boss.Skeletron）：attrs={}；原因见 evidence/source 与 notes。
- 'confluence:wall_of_flesh'（org.confluence.mod.common.entity.boss.WallOfFlesh）：attrs={}；原因见 evidence/source 与 notes。
- 'eternal_starlight:lunar_monstrosity'（cn.leolezury.eternalstarlight.common.entity.living.boss.monstrosity.LunarMonstrosity）：attrs={"MAX_HEALTH": "待核", "ARMOR": "待核", "ATTACK_DAMAGE": "5", "FOLLOW_RANGE": "待核", "MOVEMENT_SPEED": "0.35", "KNOCKBACK_RESISTANCE": "1"}；原因见 evidence/source 与 notes。
- 'eternal_starlight:starlight_golem'（cn.leolezury.eternalstarlight.common.entity.living.boss.golem.StarlightGolem）：attrs={"MAX_HEALTH": "待核", "ARMOR": "待核", "FOLLOW_RANGE": "待核", "MOVEMENT_SPEED": "0", "ATTACK_DAMAGE": "0", "KNOCKBACK_RESISTANCE": "1"}；原因见 evidence/source 与 notes。
- 'eternal_starlight:the_gatekeeper'（cn.leolezury.eternalstarlight.common.entity.living.boss.gatekeeper.TheGatekeeper）：attrs={"MAX_HEALTH": "待核", "ARMOR": "待核", "ATTACK_DAMAGE": "待核", "FOLLOW_RANGE": "待核", "MOVEMENT_SPEED": "0.6", "ARMOR_TOUGHNESS": "5", "KNOCKBACK_RESISTANCE": "0.8"}；原因见 evidence/source 与 notes。

### 3.1 属性未声明但已读取属性方法（输出为「未声明」）

- 'dog:devourer_head'、'fdbosses:chesed'、'fdbosses:geburah'、'fdbosses:malkuth'、'minecraft:elder_guardian'、'minecraft:ender_dragon'、'minecraft:warden'、'minecraft:wither'、'netherman:azazel'、'netherman:azazel_human'、'the_sift:monarch'、'thedecay:sylvaneth'、'twilightforest:alpha_yeti'、'twilightforest:hydra'、'twilightforest:knight_phantom'、'twilightforest:lich'、'twilightforest:minoshroom'、'twilightforest:naga'、'twilightforest:snow_queen'、'twilightforest:ur_ghast'
- 说明：属性方法已静态读取，这些属性未在自身 Builder.add 中显式声明，运行期继承原版/父类默认值；未按 0 猜测。

## 4. 贴图 / 中文名待核

- 主贴图待核：'thedecay:mirror_of_rancor'
- 中文名待核：无

## 5. 元素数据包冲突 / 缺失

- 未发现同 ID 跨文件值冲突。
- attacker_element 未配置：新增 27 只，原有 0 只（完整名单见 AUDIT.md 第 3 节）。

## 6. legendary_monsters:mossy_golem 与 overgrown_colossus 核实

- 'legendary_monsters:mossy_golem'：中文名 '覆藓傀儡'；实体类 'net.miauczel.legendary_monsters.entity.AnimatedMonster.Mobs.Pets.MossyGolemEntity'；父类 'net.miauczel.legendary_monsters.entity.ai.goal.ITamableMonster.IAnimatedTamableMob'；attrs={"MAX_HEALTH": "60", "KNOCKBACK_RESISTANCE": "0.5", "FOLLOW_RANGE": "14", "ARMOR": "6", "MOVEMENT_SPEED": "0.1", "ATTACK_KNOCKBACK": "0.5", "ATTACK_DAMAGE": "16"}；行为列 sleep=未检出 / home=未检出 / cooldown=f:IAnimatedTamableMob.attackCooldown；f:cropGrowthCooldown；attacker=未配置；tier=C-需每tick干预。
- 'legendary_monsters:overgrown_colossus'：中文名 '蔓生巨像'；实体类 'net.miauczel.legendary_monsters.entity.AnimatedMonster.Mobs.Overgrown_colossusEntity'；父类 'net.miauczel.legendary_monsters.entity.AnimatedMonster.OriginClasses.IAnimatedMiniBoss'；attrs={"MAX_HEALTH": "170", "KNOCKBACK_RESISTANCE": "1", "FOLLOW_RANGE": "30", "ARMOR": "10", "MOVEMENT_SPEED": "0.1", "ATTACK_KNOCKBACK": "1.5", "ATTACK_DAMAGE": "14"}；行为列 sleep=f:IAnimatedMiniBoss.INACTIVE_TICKS；f:IAnimatedMiniBoss.RETURN_TO_SPAWN_TICKS；f:awakeAnimationState；f:IAnimatedMiniBoss.inActiveTicks；f:IAnimatedMiniBoss.return_to_spawn_ticks；f:sleepAnimationState；m:Overgrown_colossusEntity.isSleep；m:Overgrown_colossusEntity.setSleep / home=f:SMASH_ANCHOR2_COOLDOWN；f:SMASH_ANCHOR_COOLDOWN / cooldown=f:CHARGE_COOLDOWN；f:SMASH_ANCHOR2_COOLDOWN；f:SMASH_ANCHOR_COOLDOWN；f:SMASH_COOLDOWN；f:STUN_COOLDOWN_DURATION；f:IAnimatedMonster.attackCooldown；f:IAnimatedMonster.attackDelayTicks；f:bigsmash2Cooldown；f:bigsmashCooldown；f:chargeCooldown；f:smashCooldown；f:stunCooldown；…(+1)；attacker=earth:2；tier=C-需每tick干预。
- 结论：'覆藓傀儡' 的中文名与贴图归属 legendary_monsters:mossy_golem（entity.legendary_monsters.mossy_golem = 覆藓傀儡，贴图 assets/legendary_monsters/textures/entity/mossy_golem.png）；legendary_monsters:overgrown_colossus 的中文名为 蔓生巨像，贴图在 assets/legendary_monsters/textures/entity/overgrown_colosuss/overgrown_colossus.png。
- 注意：mossy_golem 在原模组内是继承 IAnimatedTamableMob 的可驯服宠物（MossyGolemEntity，含 SITTING/STANDING/COMMAND/cropGrowthCooldown），并非 Boss AI；overgrown_colossus 才是 Boss（Overgrown_colossusEntity）。两者血量、AI、注册项均独立，手绘贴图匹配时不要把两者混用。

## 7. 原版 4 只 JAR 查找情况

- 使用映射后的 NeoForge 编译产物：'C:/Users/volans/.gradle/caches/neoformruntime/intermediate_results/compiledWithNeoForge_070b39927ff6149b306fe74b75cf6be0476c843b_output.jar'（含 Mojang 命名类与 NeoForge 补丁；从 Gradle neoformruntime 缓存只读取得）。
- 另：minecraft_1.21.1_client.jar 为混淆类名，未用于 javap；原版 zh_cn 名称从 neoformruntime assets index 17.json → minecraft/lang/zh_cn.json 对象读取。

## 8. confluence（候选(汇流)）静态属性与困难模式/击杀板线索

- 9 只 confluence Boss 的 native_*_static 均为 待核：属性定义在 BossEntities 静态 CreatureAttributeBuilder.Definition lambda（bossBalance/creatureAttributes/StateBuilder）中运行期构建，本次只读静态扫描未逐 lambda 求值，不猜值。
- 'confluence:brain_of_cthulhu'：grief='BrainOfCthulhu.die->KillBoard.defeat；BaseMonster.tick->KillBoard.getGamePhase'；progression='BrainOfCthulhu.die->KillBoard.defeat；BaseMonster.tick->KillBoard.getGamePhase'；forced_return='BrainOfCthulhu.spawnNeuron->VisualNeuron.setHomeOffset；BrainOfCthulhu.spawnNeuron->VisualNeuron.setHomePosition；BrainOfCthulhu.updateNeuronHomes->VisualNeuron.setHomeOffset；BrainOfCthulhu.updateNeuronHomes->VisualNeuron.setHomePosition'；long_cooldown='未检出'。
- 'confluence:deerclops'：grief='DeerClops.die->KillBoard.defeat；BaseMonster.tick->KillBoard.getGamePhase'；progression='DeerClops.die->KillBoard.defeat；BaseMonster.tick->KillBoard.getGamePhase'；forced_return='未检出'；long_cooldown='未检出'。
- 'confluence:eater_of_worlds'：grief='EaterOfWorlds.die->KillBoard.defeat；BaseMonster.tick->KillBoard.getGamePhase'；progression='EaterOfWorlds.die->KillBoard.defeat；BaseMonster.tick->KillBoard.getGamePhase'；forced_return='未检出'；long_cooldown='未检出'。
- 'confluence:eye_of_cthulhu'：grief='EyeOfCthulhu.die->KillBoard.defeat；BaseMonster.tick->KillBoard.getGamePhase'；progression='EyeOfCthulhu.die->KillBoard.defeat；BaseMonster.tick->KillBoard.getGamePhase'；forced_return='未检出'；long_cooldown='未检出'。
- 'confluence:hill_of_flesh'：grief='HillOfFlesh.die->KillBoard.defeat；BaseMonster.tick->KillBoard.getGamePhase'；progression='HillOfFlesh.die->KillBoard.defeat；BaseMonster.tick->KillBoard.getGamePhase'；forced_return='未检出'；long_cooldown='TRACK_INTERVAL=64'。
- 'confluence:king_slime'：grief='KingSlime.die->KillBoard.defeat；BaseMonster.tick->KillBoard.getGamePhase'；progression='KingSlime.die->KillBoard.defeat；BaseMonster.tick->KillBoard.getGamePhase'；forced_return='未检出'；long_cooldown='未检出'。
- 'confluence:queen_bee'：grief='QueenBee.die->KillBoard.defeat；BaseMonster.tick->KillBoard.getGamePhase'；progression='QueenBee.die->KillBoard.defeat；BaseMonster.tick->KillBoard.getGamePhase'；forced_return='未检出'；long_cooldown='未检出'。
- 'confluence:skeletron'：grief='Skeletron.die->KillBoard.defeat；BaseMonster.tick->KillBoard.getGamePhase'；progression='Skeletron.die->KillBoard.defeat；BaseMonster.tick->KillBoard.getGamePhase'；forced_return='未检出'；long_cooldown='未检出'。
- 'confluence:wall_of_flesh'：grief='WallOfFlesh.die->KillBoard.defeat；WallOfFlesh.buildRewardSite->Level.setBlock；BaseMonster.tick->KillBoard.getGamePhase'；progression='WallOfFlesh.die->KillBoard.defeat；BaseMonster.tick->KillBoard.getGamePhase'；forced_return='未检出'；long_cooldown='未检出'。
- 困难模式/击杀板相关调用若在上列未出现，说明它们位于本次未展开的关联类（如击杀板/事件/队伍逻辑）中，需按上述线索进游戏或继续静态追踪；本报告不把未检出写成「不存在」。

## 9. 其他静态局限

- 行为列来源：实体类 + 其内部类 $* + 同 JAR 父类链 + 被引用的 Part/Segment 等类（最多 36 个）的 javap -v -p -c；未展开第三方前置库（如 lionfishapi、geckolib）与全部 AI Goal 传递调用。
- 未检出 表示在本次扫描的类范围内没有匹配到字段/调用，不等于运行时绝对不存在；继承自原版/前置库的行为未逐级展开。
- native_*_static 为属性 Builder 的静态常量；Config/数据包/事件在运行期覆盖的值不在静态范围。
- 原版 WitherBoss/EnderDragon 等实体的 BossBar、阶段与世界副作用部分位于 EndDragonFight、ServerBossEvent 管理类（未全部入列），按实际检出填列。
- borrow_risk_tier 为按施工书 A/B/C/D 定义、基于静态标记的判定；D-多体/高危 优先于 C，再有 C 优先于 B。人工复核项在 notes 标「定级复核」。
