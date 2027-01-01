# DS-5 · 镜魂 61 只 Boss 借体适配与元素档案 · 审计验收单

## 1. 重跑命令与预期退出码

~~~powershell
Set-Location 'E:\volans\Documents\GitHub\lensouls\lensouls-template-1.21.1'
python 'docs\审计留痕\DS-5-镜魂借体适配与元素档案\scan.py'
echo "exit=$LASTEXITCODE"   # 预期 exit=0
~~~
- 可选显式参数：--instance-root "..." --repo-root "..." --output-dir "..." --vanilla-jar "..."。
- 脚本仅标准库 + javap；输出文件名与列顺序固定；全部 CSV 以主键 entity_id 字典序排序、utf-8-sig 编码、LF 换行。

## 2. 总数守恒核对

| 项 | 数量 | 目标 | 结果 |
| --- | ---: | ---: | --- |
| phantom_compat.csv | 61 | 61 | 通过 |
| phantom_elements.csv | 74 | 74 (13 原有 + 61 新增) | 通过 |
| 排除清单命中数 | 0 | 0 | 通过 |
| 白名单新增去重数 | 61 | 61 | 通过 |
| 原有 13 去重数 | 13 | 13 | 通过 |

- 以上计数由本次扫描实时生成；输入文件（JAR、数据包 JSON、bosses.json、BossTierLoader.java）全部指纹记录在 inputs.json。

## 3. 风险分级与元素缺口统计

| borrow_risk_tier | 数量 |
| --- | ---: |
| A-直连 | 2 |
| B-需init | 12 |
| C-需每tick干预 | 33 |
| D-多体/高危 | 14 |

### attacker_elements_datapack == 未配置 的完整名单

- 原有 13（0）：无
- 新增 61（27）：'confluence:brain_of_cthulhu'、'confluence:deerclops'、'confluence:eater_of_worlds'、'confluence:eye_of_cthulhu'、'confluence:hill_of_flesh'、'confluence:king_slime'、'confluence:queen_bee'、'confluence:skeletron'、'confluence:wall_of_flesh'、'deeperdarker:stalker'、'dog:devourer_head'、'eternal_starlight:the_gatekeeper'、'fdbosses:chesed'、'fdbosses:geburah'、'fdbosses:malkuth'、'legendary_monsters:mossy_golem'、'netherman:azazel'、'radiation_zone_reborn:decayed_totem'、'radiation_zone_reborn:sandstone_wither'、'radiation_zone_reborn:wastelands_tyrant'、'the_sift:monarch'、'thedecay:black'、'thedecay:luna'、'thedecay:mirror_of_rancor'、'thedecay:sylvaneth'、'thedecay:the_decay'、'wrathofpaimon:paimon'

## 4. 10 条人工抽检锚点

### 1. 'minecraft:ender_dragon'
- 借体：class='net.minecraft.world.entity.boss.enderdragon.EnderDragon'；ctor='是'；texture='minecraft:textures/entity/enderdragon/dragon.png'；tier='D-多体/高危'；sleep='未检出'；home='f:fightOrigin'；multipart='类:EnderDragonPart'；grief='EnderDragon.aiStep->ServerLevel.getDragonFight；EnderDragon.aiStep->EndDragonFight.getDragonUUID；EnderDragon.aiStep->EndDragonFight.updateDragon；EnderDragon.checkWalls->Level.removeBlock；EnderDragon.kill->EndDragonFight.updateDragon；EnderDragon.kill->EndDragonFight.setDragonKilled；EnderDragon.tickDeath->EndDragonFight.updateDragon；EnderDragon.tickDeath->EndDragonFight.hasPreviouslyKilledDragon；EnderDragon.tickDeath->EndDragonFight.setDragonKilled；EnderDragon.findClosestNode->EndDragonFight.getCrystalsAlive；EnderDragon.findPath->EndDragonFight.getCrystalsAlive'
- compat 证据：'compiledWithNeoForge_070b39927ff6149b306fe74b75cf6be0476c843b_output.jar!net/minecraft/world/entity/boss/enderdragon/EnderDragon.class; javap -v net.minecraft.world.entity.boss.enderdragon.EnderDragon; tex:renderer:net/minecraft/client/renderer/entity/EnderDragonRenderer.class'
- 元素：attacker='ender:5'；weakness='ender:0.5'；hp='200'；armor='未声明'；attack='未声明'；tier=4；in_bosses_json=是
- elements 证据：'4stage.json; 9tier.json; compiledWithNeoForge_070b39927ff6149b306fe74b75cf6be0476c843b_output.jar!net.minecraft.world.entity.boss.enderdragon.EnderDragon#createAttributes; assets/minecraft/lang/zh_cn.json#entity.minecraft.ender_dragon; BossTierLoader.java; bosses.json'

### 2. 'dog:devourer_head'
- 借体：class='it.yuruni.dog.entity.boss.DevourerHeadEntity'；ctor='是'；texture='dog:textures/entity/devourer_of_gods.png'；tier='D-多体/高危'；sleep='未检出'；home='f:DevourerSegmentEntity.followTargetPos'；multipart='类:DevourerHeadEntity；DevourerSegmentEntity'；grief='DevourerHeadEntity.seizeTheSun->ServerLevel.setDayTime；DevourerHeadEntity.setWeather->ServerLevel.setWeatherParameters'
- compat 证据：'[神明吞噬者] DevourerOfGods-1.2.0-hotfix2-1.21.1-NeoForge.jar!it/yuruni/dog/registry/ModEntities.class#HEAD; javap -v it.yuruni.dog.entity.boss.DevourerHeadEntity; tex:cp:it/yuruni/dog/client/render/DevourerHeadModel.class!textures/entity/devourer_of_gods.png'
- 元素：attacker='未配置'；weakness='未配置'；hp='500'；armor='未声明'；attack='10'；tier=0；in_bosses_json=是
- elements 证据：'未配置; 未配置; [神明吞噬者] DevourerOfGods-1.2.0-hotfix2-1.21.1-NeoForge.jar!it.yuruni.dog.entity.boss.DevourerHeadEntity#createAttributes; resourcepack:Translation Plus!assets/dog/lang/zh_cn.json#entity.dog.devourer_head; BossTierLoader.java; bosses.json'

### 3. 'confluence:wall_of_flesh'
- 借体：class='org.confluence.mod.common.entity.boss.WallOfFlesh'；ctor='是'；texture='confluence:textures/entity/boss/wall_of_flesh.png'；tier='D-多体/高危'；sleep='m:BaseBoss.spawnPhaseTransitionParticles'；home='f:BaseBoss.RETREAT_TICKS；f:BaseBoss.disengageRetreating；f:eyeAnchors；f:hungryAnchors；f:mouthAnchors；f:BaseBoss.noPhysicsBeforeRetreat'；multipart='类:WallOfFleshPart；字段:f:wallParts'；grief='WallOfFlesh.die->KillBoard.defeat；WallOfFlesh.buildRewardSite->Level.setBlock；BaseMonster.tick->KillBoard.getGamePhase'
- compat 证据：'[汇流来世] ConfluenceOtherworld-1.2.15-1.21.1-NeoForge.jar!org/confluence/mod/common/init/entity/BossEntities.class#WALL_OF_FLESH; javap -v org.confluence.mod.common.entity.boss.WallOfFlesh; tex:renderer:org/confluence/mod/client/renderer/entity/WallOfFleshRenderer.class'
- 元素：attacker='未配置'；weakness='未配置'；hp='待核'；armor='待核'；attack='待核'；tier=0；in_bosses_json=是
- elements 证据：'未配置; 未配置; [汇流来世] ConfluenceOtherworld-1.2.15-1.21.1-NeoForge.jar!org.confluence.mod.common.entity.boss.WallOfFlesh#属性方法待核; jar:assets/confluence/lang/zh_cn.json#entity.confluence.wall_of_flesh; BossTierLoader.java; bosses.json'

### 4. 'thedecay:black'
- 借体：class='com.thedecay.entity.boss.black.BlackEntity'；ctor='是'；texture='thedecay:textures/entity/black.png'；tier='B-需init'；sleep='m:BlackEntity.tickAwakening'；home='f:ARENA_RADIUS；f:anchor'；multipart='未检出'；grief='未检出'
- compat 证据：'[Blackey的Boss战] BlackeysBossBattle-1.7.2-1.21.1-NeoForge.jar!com/thedecay/registry/ModEntities.class#BLACK; javap -v com.thedecay.entity.boss.black.BlackEntity; tex:renderer:com/thedecay/client/BlackRenderer.class'
- 元素：attacker='未配置'；weakness='未配置'；hp='200'；armor='15'；attack='7'；tier=0；in_bosses_json=是
- elements 证据：'未配置; 未配置; [Blackey的Boss战] BlackeysBossBattle-1.7.2-1.21.1-NeoForge.jar!com.thedecay.entity.boss.black.BlackEntity#createAttributes; resourcepack:Translation Plus!assets/thedecay/lang/zh_cn.json#entity.thedecay.black; BossTierLoader.java; bosses.json'

### 5. 'radiation_zone_reborn:wastelands_tyrant'
- 借体：class='net.mayoi.radiationzonereborn.entity.WastelandsTyrantEntity'；ctor='是'；texture='radiation_zone_reborn:textures/entities/wastelands_tyrant.png'；tier='B-需init'；sleep='f:DATA_in_sleep_getup；f:DATA_sleep；f:DATA_sleep_tick'；home='未检出'；multipart='未检出'；grief='未检出'
- compat 证据：'[辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar!net/mayoi/radiationzonereborn/init/RadiationZoneRebornModEntities.class#WASTELANDS_TYRANT; javap -v net.mayoi.radiationzonereborn.entity.WastelandsTyrantEntity; tex:renderer:net/mayoi/radiationzonereborn/client/renderer/WastelandsTyrantRenderer.class'
- 元素：attacker='未配置'；weakness='water:0.5'；hp='240'；armor='4'；attack='16'；tier=0；in_bosses_json=是
- elements 证据：'未配置; 4tier.json; [辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar!net.mayoi.radiationzonereborn.entity.WastelandsTyrantEntity#createAttributes; jar:assets/radiation_zone_reborn/lang/zh_cn.json#entity.radiation_zone_reborn.wastelands_tyrant; BossTierLoader.java; bosses.json'

### 6. 'netherman:azazel_human'
- 借体：class='com.benji.netherman.common.entity.AzazelHumanEntity'；ctor='是'；texture='netherman:textures/entity/azazel_human.png'；tier='C-需每tick干预'；sleep='未检出'；home='未检出'；multipart='未检出'；grief='AzazelHumanEntity.tick->ServerLevel.setBlockAndUpdate；AzazelHumanEntity.tick->ServerLevel.destroyBlock'
- compat 证据：'[阿撒泻勒] CultOfAzazel-1.1.4.12-1.21.1-NeoForge.jar!com/benji/netherman/init/ModEntities.class#AZAZEL_HUMAN; javap -v com.benji.netherman.common.entity.AzazelHumanEntity; tex:cp:com/benji/netherman/client/model/AzazelHumanModel.class!textures/entity/azazel_human.png'
- 元素：attacker='fire:2'；weakness='water:0.5'；hp='1000'；armor='未声明'；attack='未声明'；tier=0；in_bosses_json=是
- elements 证据：'all_mobs.json; all_mobs.json; [阿撒泻勒] CultOfAzazel-1.1.4.12-1.21.1-NeoForge.jar!com.benji.netherman.common.entity.AzazelHumanEntity#createAttributes; jar:assets/netherman/lang/zh_cn.json#entity.netherman.azazel_human; BossTierLoader.java; bosses.json'

### 7. 'legendary_monsters:mossy_golem'
- 借体：class='net.miauczel.legendary_monsters.entity.AnimatedMonster.Mobs.Pets.MossyGolemEntity'；ctor='是'；texture='legendary_monsters:textures/entity/mossy_golem.png'；tier='C-需每tick干预'；sleep='未检出'；home='未检出'；multipart='未检出'；grief='MossyGolemEntity.accelerateCropGrowth->Level.setBlock'
- compat 证据：'[传奇怪物] legendary_monsters-2.2.4 MC 1.21.1.jar!net/miauczel/legendary_monsters/entity/ModEntities.class#Mossy_Golem; javap -v net.miauczel.legendary_monsters.entity.AnimatedMonster.Mobs.Pets.MossyGolemEntity; tex:renderer:net/miauczel/legendary_monsters/entity/client/Render/MossyGolemRenderer.class'
- 元素：attacker='未配置'；weakness='未配置'；hp='60'；armor='6'；attack='16'；tier=0；in_bosses_json=否
- elements 证据：'未配置; 未配置; [传奇怪物] legendary_monsters-2.2.4 MC 1.21.1.jar!net.miauczel.legendary_monsters.entity.AnimatedMonster.Mobs.Pets.MossyGolemEntity#createAttributes; jar:assets/legendary_monsters/lang/zh_cn.json#entity.legendary_monsters.mossy_golem; BossTierLoader.java; bosses.json'

### 8. 'legendary_monsters:overgrown_colossus'
- 借体：class='net.miauczel.legendary_monsters.entity.AnimatedMonster.Mobs.Overgrown_colossusEntity'；ctor='是'；texture='legendary_monsters:textures/entity/overgrown_colosuss/overgrown_colossus.png'；tier='C-需每tick干预'；sleep='f:IAnimatedMiniBoss.INACTIVE_TICKS；f:IAnimatedMiniBoss.RETURN_TO_SPAWN_TICKS；f:awakeAnimationState；f:IAnimatedMiniBoss.inActiveTicks；f:IAnimatedMiniBoss.return_to_spawn_ticks；f:sleepAnimationState；m:Overgrown_colossusEntity.isSleep；m:Overgrown_colossusEntity.setSleep'；home='f:SMASH_ANCHOR2_COOLDOWN；f:SMASH_ANCHOR_COOLDOWN'；multipart='未检出'；grief='Overgrown_colossusEntity.destroy->Level.destroyBlock；IAnimatedMiniBoss.breakCheeseBlocks->Level.destroyBlock'
- compat 证据：'[传奇怪物] legendary_monsters-2.2.4 MC 1.21.1.jar!net/miauczel/legendary_monsters/entity/ModEntities.class#Overgrown_colossus; javap -v net.miauczel.legendary_monsters.entity.AnimatedMonster.Mobs.Overgrown_colossusEntity; tex:renderer:net/miauczel/legendary_monsters/entity/client/Render/Overgrown_colossusRenderer.class'
- 元素：attacker='earth:2'；weakness='fire:0.5'；hp='170'；armor='10'；attack='14'；tier=1；in_bosses_json=是
- elements 证据：'1stage.json; 3tier.json; [传奇怪物] legendary_monsters-2.2.4 MC 1.21.1.jar!net.miauczel.legendary_monsters.entity.AnimatedMonster.Mobs.Overgrown_colossusEntity#createAttributes; jar:assets/legendary_monsters/lang/zh_cn.json#entity.legendary_monsters.overgrown_colossus; BossTierLoader.java; bosses.json'

### 9. 'fdbosses:malkuth'
- 借体：class='com.finderfeed.fdbosses.content.entities.malkuth_boss.MalkuthEntity'；ctor='是'；texture='fdbosses:textures/entities/malkuth/malkuth.png'；tier='B-需init'；sleep='未检出'；home='f:oldTargetPos；f:spawnPosition'；multipart='未检出'；grief='未检出'
- compat 证据：'[逆卡巴拉：觉醒] fdbosses-3.2-1.21.1.jar!com/finderfeed/fdbosses/init/BossEntities.class#MALKUTH; javap -v com.finderfeed.fdbosses.content.entities.malkuth_boss.MalkuthEntity; tex:asset-entry:assets/fdbosses/textures/entities/malkuth/malkuth.png'
- 元素：attacker='未配置'；weakness='water:0.5'；hp='20'；armor='未声明'；attack='未声明'；tier=0；in_bosses_json=是
- elements 证据：'未配置; 6tier.json; [逆卡巴拉：觉醒] fdbosses-3.2-1.21.1.jar!com.finderfeed.fdbosses.content.entities.malkuth_boss.MalkuthEntity#com.finderfeed.fdbosses.init.BossEntities#registerAttributes; jar:assets/fdbosses/lang/zh_cn.json#entity.fdbosses.malkuth; BossTierLoader.java; bosses.json'

### 10. 'cataclysm:the_harbinger'
- 借体：class='com.github.L_Ender.cataclysm.entity.AnimationMonster.BossMonsters.The_Harbinger_Entity'；ctor='是'；texture='cataclysm:textures/entity/harbinger/the_harbinger.png'；tier='C-需每tick干预'；sleep='m:AwakenGoal.com.github.L_Ender.cataclysm.entity.AnimationMonster.BossMonsters.The_Harbinger_Entity$AwakenGoal'；home='f:LLibrary_Boss_Monster.HOME_COOLDOWN；f:LLibrary_Boss_Monster.HOME_POS'；multipart='未检出'；grief='The_Harbinger_Entity.blockbreak->Level.destroyBlock；The_Harbinger_Entity.destoryblock2->Level.destroyBlock；The_Harbinger_Entity.destroyBlock->Level.destroyBlock；The_Harbinger_Entity.onDeathAIUpdate->Level.explode；The_Harbinger_Entity.AfterDefeatBoss->ServerLevel.setBlock'
- compat 证据：'[灾变] L_Ender's Cataclysm 1.21.1-3.33.jar!com/github/L_Ender/cataclysm/init/ModEntities.class#THE_HARBINGER; javap -v com.github.L_Ender.cataclysm.entity.AnimationMonster.BossMonsters.The_Harbinger_Entity; tex:renderer:com/github/L_Ender/cataclysm/client/render/entity/The_Harbinger_Renderer.class'
- 元素：attacker='fire:3'；weakness='earth:0.5'；hp='390'；armor='12'；attack='9'；tier=2；in_bosses_json=是
- elements 证据：'2stage.json; 5tier.json; [灾变] L_Ender's Cataclysm 1.21.1-3.33.jar!com.github.L_Ender.cataclysm.entity.AnimationMonster.BossMonsters.The_Harbinger_Entity#harbinger; jar:assets/cataclysm/lang/zh_cn.json#entity.cataclysm.the_harbinger; BossTierLoader.java; bosses.json'

## 5. 已知静态局限 & 已做 / 未做清单

### 已知静态局限

- 仅静态读取：javap（运行期 JAR 字节码）+ 实时数据包 JSON + bosses.json + BossTierLoader.java；未进游戏、未调用运行期注册表、未读 NBT。
- Config 运行期覆盖（如 eternal_starlight ESConfig）与 confluence CreatureAttributeBuilder 运行期构建的属性记 待核，不猜值。
- AI Goal/前置库（lionfishapi、geckolib 等）行为未逐级展开；未检出 只代表本次扫描类范围未命中。
- 原版 4 只的 javap 来自 Gradle neoformruntime 缓存中映射后的 compiledWithNeoForge_*_output.jar；若缓存缺失，脚本会在 unresolved 记录。
- 无运行期实机验证；不得把本报告当作「已实测通过」。

### 已做

- 61 只新增白名单实体的注册类/实体类定位、构造器 (EntityType, Level) 检查、主贴图、字段与调用级行为线索（sleep/dormant、home/anchor、cooldown、multipart/segment、phase/invuln、grief/world、bossbar/music、movement/water）。
- 74 只白名单实体的 attacker_element / entity_weakness 实时数据包值、原生 MAX_HEALTH/ARMOR/ATTACK_DAMAGE 静态值、boss 阶层与 bosses.json 命中情况。
- mossy_golem 与 overgrown_colossus 的中文名、注册类、血量/AI 区分；azazel 与 azazel_human 分开逐项核查。
- 白名单与排除清单校验（排除命中 0）。

### 未做

- 未扫描任何 lensouls 自制 Boss、eternal_starlight:permafrost/solar_creeper、twilightforest:plateau_boss、terra_entity:*、汇流肉后/非首版实体、Blackey 自由支线 16 只、Archaion 其余 6 只、实例中未安装的历史模组。
- 未修改实例文件、主仓代码或 gradle.properties；未读 .dsh-meow/memory.db；未展开付费枪包；未 commit/push。
