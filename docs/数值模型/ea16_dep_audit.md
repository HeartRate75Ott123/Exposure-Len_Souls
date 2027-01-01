# 独特武装 Exception Armorer · 16 把授权依赖预检

> 工具 tools/weapon-registry/audit_ea16_deps.py 只读生成。只输出路径、哈希与计数，不复制付费资源正文。

## 0. 来源与核对口径

- 选留表: docs/独特武装·16把授权选留表.md（保留 16、排除 34）
- 选留表记录的原包: 独特武装]Exception Armorer_v1.0.23-hotfix_for_tacz1.2.0-neoforge.zip
- 选留表记录的原包 SHA-256: fc4ad28f8b3848145ab568e19b1729fb7641ae3253a855f7e5057336fa0d1e95
- 实例当前 EA 包: tacz/ExceptionArmorer-EA16-v1.0.23-PhotoWanderer.zip
- 实例当前 EA 包 SHA-256: 926dc6ee44b3685333dc752522d202cfd0d32d96e28129bb0d7be55388de077a
- 与选留表原包 SHA-256 一致: 否（当前实例为已裁剪的 EA16 包，原 50 项包不在实例）
- tacz-converted 相关文件: 无

- 当前包枪械索引: 16 个（选留表保留 16 / 排除 34）
- 索引与保留名单差集: 缺 无
- 当前包弹药 9 / 配件 28 / 配方结果 43 / 脚本 32 / 显示 54 / 总文件 804

> 说明：当前实例包只有 16 个枪械索引与 16 把配方，34 个排除项的索引/定义/配方已不在包内；因此「仅排除」只能列出包内仍残留的排除项资源，「共用」按保留集内 ≥2 把武器共享或包级公共资源统计。相对排除项的共用/仅排除状态需原 50 项包，列为未解析。

## 1. 保留 16 把逐项依赖

| 序 | 武器 | 索引 | 数据 | 配方(枪/弹/配件) | 配件数 | 脚本 | 模型 | 贴图 | 声音 | 缺失/未解析 |
| ---: | --- | --- | --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 2 | 电弧槌 arc_maul | 是 | 是 | 30 | 23 | 1 | 11 | 37 | 60 | 2 |
| 7 | 炙焰力场巨剑 blaze_force_greatsword | 是 | 是 | 30 | 23 | 1 | 11 | 37 | 63 | 2 |
| 9 | 突破（霰弹炮） breakthrough_mk1 | 是 | 是 | 32 | 24 | 1 | 12 | 39 | 63 | 1 |
| 11 | 百机伞 centumbrella_mk1 | 是 | 是 | 30 | 13 | 1 | 1 | 17 | 62 | 3 |
| 13 | 断面剑 composite_sword_mk1 | 是 | 是 | 30 | 13 | 1 | 2 | 18 | 57 | 0 |
| 14 | 新月玫瑰 crescent_rose | 是 | 是 | 4 | 0 | 1 | 1 | 4 | 27 | 3 |
| 15 | 碎骨棍 cruncher_mk1 | 是 | 是 | 30 | 23 | 1 | 11 | 37 | 61 | 3 |
| 19 | 喷火器 flame_thrower_mk1 | 是 | 是 | 36 | 26 | 1 | 11 | 40 | 79 | 3 |
| 20 | 流电步枪 galvanic_rifle | 是 | 是 | 4 | 10 | 1 | 11 | 24 | 36 | 3 |
| 25 | 十文字枪 jumonji_yari_mk1 | 是 | 是 | 30 | 13 | 1 | 2 | 18 | 47 | 1 |
| 29 | 肩扛式火箭弹发射器 losat_mk1 | 是 | 是 | 4 | 0 | 1 | 2 | 5 | 15 | 2 |
| 33 | 双持超声战刀 paired_transonic_blades | 是 | 是 | 30 | 23 | 1 | 12 | 38 | 58 | 1 |
| 35 | 过载型霰弹枪 pump_shotgun_mk1 | 是 | 是 | 30 | 13 | 1 | 2 | 18 | 43 | 0 |
| 46 | 战术弓 tactical_bow | 是 | 是 | 30 | 13 | 1 | 2 | 18 | 33 | 13 |
| 47 | 热能武士刀 thermal_katana_mk1 | 是 | 是 | 30 | 13 | 1 | 1 | 17 | 43 | 3 |
| 49 | 双联重机枪 twin_linked_hmg | 是 | 是 | 4 | 10 | 1 | 11 | 24 | 39 | 2 |

### 1.1 逐武器缺失 / 外部引用

- arc_maul（电弧槌）
  - 缺失 [model] exception_armorer:gun/lod/arc_maul_lod
  - 缺失 [texture] exception_armorer:gun/lod/arc_maul
  - 无工作台配方(获取途径待核): exception_armorer:trinket_bullet_totem
  - 无工作台配方(获取途径待核): exception_armorer:trinket_explosive_reactive_armor
  - 无工作台配方(获取途径待核): exception_armorer:trinket_feather
  - 无工作台配方(获取途径待核): exception_armorer:trinket_gear
  - 无工作台配方(获取途径待核): exception_armorer:trinket_gold_coin
  - 无工作台配方(获取途径待核): exception_armorer:trinket_koei
  - 无工作台配方(获取途径待核): exception_armorer:trinket_ossuary_charm
  - 无工作台配方(获取途径待核): exception_armorer:trinket_rossette_inquisitorius
  - 无工作台配方(获取途径待核): exception_armorer:trinket_saint_skull
  - 无工作台配方(获取途径待核): exception_armorer:trinket_templum_keys
  - 空声占位 misc/empty（包内无文件，待核）
- blaze_force_greatsword（炙焰力场巨剑）
  - 缺失 [model] exception_armorer:gun/lod/blaze_force_greatsword_lod
  - 缺失 [texture] exception_armorer:gun/lod/blaze_force_greatsword
  - 无工作台配方(获取途径待核): exception_armorer:trinket_bullet_totem
  - 无工作台配方(获取途径待核): exception_armorer:trinket_explosive_reactive_armor
  - 无工作台配方(获取途径待核): exception_armorer:trinket_feather
  - 无工作台配方(获取途径待核): exception_armorer:trinket_gear
  - 无工作台配方(获取途径待核): exception_armorer:trinket_gold_coin
  - 无工作台配方(获取途径待核): exception_armorer:trinket_koei
  - 无工作台配方(获取途径待核): exception_armorer:trinket_ossuary_charm
  - 无工作台配方(获取途径待核): exception_armorer:trinket_rossette_inquisitorius
  - 无工作台配方(获取途径待核): exception_armorer:trinket_saint_skull
  - 无工作台配方(获取途径待核): exception_armorer:trinket_templum_keys
  - 空声占位 misc/empty（包内无文件，待核）
- breakthrough_mk1（突破（霰弹炮））
  - 缺失 [sound] exception_armorer:misc/shield_hit
  - 无工作台配方(获取途径待核): exception_armorer:trinket_bullet_totem
  - 无工作台配方(获取途径待核): exception_armorer:trinket_explosive_reactive_armor
  - 无工作台配方(获取途径待核): exception_armorer:trinket_feather
  - 无工作台配方(获取途径待核): exception_armorer:trinket_gear
  - 无工作台配方(获取途径待核): exception_armorer:trinket_gold_coin
  - 无工作台配方(获取途径待核): exception_armorer:trinket_koei
  - 无工作台配方(获取途径待核): exception_armorer:trinket_ossuary_charm
  - 无工作台配方(获取途径待核): exception_armorer:trinket_rossette_inquisitorius
  - 无工作台配方(获取途径待核): exception_armorer:trinket_saint_skull
  - 无工作台配方(获取途径待核): exception_armorer:trinket_templum_keys
  - 空声占位 misc/empty（包内无文件，待核）
- centumbrella_mk1（百机伞）
  - 缺失 [model] exception_armorer:gun/lod/centumbrella_mk1_lod
  - 缺失 [texture] exception_armorer:gun/lod/centumbrella_mk1
  - 缺失 [sound] exception_armorer:centumbrella_mk1/melee_3p
  - 空声占位 misc/empty（包内无文件，待核）
- composite_sword_mk1（断面剑）
  - 空声占位 misc/empty（包内无文件，待核）
- crescent_rose（新月玫瑰）
  - 缺失 [model] exception_armorer:gun/lod/crescent_rose_lod
  - 缺失 [texture] exception_armorer:gun/lod/crescent_rose
  - 缺失 [sound] exception_armorer:crescent_rose/melee_3p
  - 空声占位 misc/empty（包内无文件，待核）
- cruncher_mk1（碎骨棍）
  - 缺失 [model] exception_armorer:gun/lod/cruncher_mk1_lod
  - 缺失 [texture] exception_armorer:gun/lod/cruncher_mk1
  - 缺失 [sound] exception_armorer:cruncher_mk1/melee_3p
  - 无工作台配方(获取途径待核): exception_armorer:trinket_bullet_totem
  - 无工作台配方(获取途径待核): exception_armorer:trinket_explosive_reactive_armor
  - 无工作台配方(获取途径待核): exception_armorer:trinket_feather
  - 无工作台配方(获取途径待核): exception_armorer:trinket_gear
  - 无工作台配方(获取途径待核): exception_armorer:trinket_gold_coin
  - 无工作台配方(获取途径待核): exception_armorer:trinket_koei
  - 无工作台配方(获取途径待核): exception_armorer:trinket_ossuary_charm
  - 无工作台配方(获取途径待核): exception_armorer:trinket_rossette_inquisitorius
  - 无工作台配方(获取途径待核): exception_armorer:trinket_saint_skull
  - 无工作台配方(获取途径待核): exception_armorer:trinket_templum_keys
  - 空声占位 misc/empty（包内无文件，待核）
- flame_thrower_mk1（喷火器）
  - 缺失 [model] exception_armorer:gun/lod/flame_thrower_mk1_lod
  - 缺失 [texture] exception_armorer:gun/lod/flame_thrower_mk1
  - 缺失 [sound] exception_armorer:flame_thrower_mk1/shoot
  - 无工作台配方(获取途径待核): exception_armorer:trinket_bullet_totem
  - 无工作台配方(获取途径待核): exception_armorer:trinket_explosive_reactive_armor
  - 无工作台配方(获取途径待核): exception_armorer:trinket_feather
  - 无工作台配方(获取途径待核): exception_armorer:trinket_gear
  - 无工作台配方(获取途径待核): exception_armorer:trinket_gold_coin
  - 无工作台配方(获取途径待核): exception_armorer:trinket_koei
  - 无工作台配方(获取途径待核): exception_armorer:trinket_ossuary_charm
  - 无工作台配方(获取途径待核): exception_armorer:trinket_rossette_inquisitorius
  - 无工作台配方(获取途径待核): exception_armorer:trinket_saint_skull
  - 无工作台配方(获取途径待核): exception_armorer:trinket_templum_keys
  - 空声占位 misc/empty（包内无文件，待核）
- galvanic_rifle（流电步枪）
  - 缺失 [model] exception_armorer:gun/lod/galvanic_rifle_lod
  - 缺失 [texture] exception_armorer:gun/lod/galvanic_rifle
  - 缺失 [sound] exception_armorer:galvanic_rifle/dry
  - 无工作台配方(获取途径待核): exception_armorer:trinket_bullet_totem
  - 无工作台配方(获取途径待核): exception_armorer:trinket_explosive_reactive_armor
  - 无工作台配方(获取途径待核): exception_armorer:trinket_feather
  - 无工作台配方(获取途径待核): exception_armorer:trinket_gear
  - 无工作台配方(获取途径待核): exception_armorer:trinket_gold_coin
  - 无工作台配方(获取途径待核): exception_armorer:trinket_koei
  - 无工作台配方(获取途径待核): exception_armorer:trinket_ossuary_charm
  - 无工作台配方(获取途径待核): exception_armorer:trinket_rossette_inquisitorius
  - 无工作台配方(获取途径待核): exception_armorer:trinket_saint_skull
  - 无工作台配方(获取途径待核): exception_armorer:trinket_templum_keys
  - 空声占位 misc/empty（包内无文件，待核）
- jumonji_yari_mk1（十文字枪）
  - 缺失 [sound] exception_armorer:jumonji_yari_mk1/melee_3p
  - 空声占位 misc/empty（包内无文件，待核）
- losat_mk1（肩扛式火箭弹发射器）
  - 缺失 [model] exception_armorer:gun/lod/losat_mk1_lod
  - 缺失 [texture] exception_armorer:gun/lod/losat_mk1
  - 空声占位 misc/empty（包内无文件，待核）
- paired_transonic_blades（双持超声战刀）
  - 缺失 [sound] exception_armorer:paired_transonic_blades/melee_3p
  - 无工作台配方(获取途径待核): exception_armorer:trinket_bullet_totem
  - 无工作台配方(获取途径待核): exception_armorer:trinket_explosive_reactive_armor
  - 无工作台配方(获取途径待核): exception_armorer:trinket_feather
  - 无工作台配方(获取途径待核): exception_armorer:trinket_gear
  - 无工作台配方(获取途径待核): exception_armorer:trinket_gold_coin
  - 无工作台配方(获取途径待核): exception_armorer:trinket_koei
  - 无工作台配方(获取途径待核): exception_armorer:trinket_ossuary_charm
  - 无工作台配方(获取途径待核): exception_armorer:trinket_rossette_inquisitorius
  - 无工作台配方(获取途径待核): exception_armorer:trinket_saint_skull
  - 无工作台配方(获取途径待核): exception_armorer:trinket_templum_keys
  - 空声占位 misc/empty（包内无文件，待核）
- pump_shotgun_mk1（过载型霰弹枪）
  - 空声占位 misc/empty（包内无文件，待核）
- tactical_bow（战术弓）
  - 缺失 [model] exception_armorer:gun/lod/tactical_bow_lod
  - 缺失 [texture] exception_armorer:gun/lod/tactical_bow
  - 缺失 [sound] exception_armorer:tactical_bow/shoot_3p
  - 缺失 [texture] exception_armorer:skill_book_1
  - 缺失 [model] exception_armorer:skill_book_1
  - 缺失 [sound] exception_armorer:skill_book_1
  - 缺失 [animation] exception_armorer:skill_book_1
  - 缺失 [script] exception_armorer:skill_book_1
  - 缺失 [texture] exception_armorer:skill_book_1
  - 缺失 [model] exception_armorer:skill_book_1
  - 缺失 [sound] exception_armorer:skill_book_1
  - 缺失 [animation] exception_armorer:skill_book_1
  - 缺失 [script] exception_armorer:skill_book_1
  - Lua 引用未解析或动态: exception_armorer:skill_book_1
  - 空声占位 misc/empty（包内无文件，待核）
- thermal_katana_mk1（热能武士刀）
  - 缺失 [model] exception_armorer:gun/lod/thermal_katana_mk1_lod
  - 缺失 [texture] exception_armorer:gun/lod/thermal_katana_mk1
  - 缺失 [sound] exception_armorer:thermal_katana_mk1/melee_3p
  - 空声占位 misc/empty（包内无文件，待核）
- twin_linked_hmg（双联重机枪）
  - 缺失 [model] exception_armorer:gun/lod/twin_linked_hmg_lod
  - 缺失 [texture] exception_armorer:gun/lod/twin_linked_hmg
  - 无工作台配方(获取途径待核): exception_armorer:trinket_bullet_totem
  - 无工作台配方(获取途径待核): exception_armorer:trinket_explosive_reactive_armor
  - 无工作台配方(获取途径待核): exception_armorer:trinket_feather
  - 无工作台配方(获取途径待核): exception_armorer:trinket_gear
  - 无工作台配方(获取途径待核): exception_armorer:trinket_gold_coin
  - 无工作台配方(获取途径待核): exception_armorer:trinket_koei
  - 无工作台配方(获取途径待核): exception_armorer:trinket_ossuary_charm
  - 无工作台配方(获取途径待核): exception_armorer:trinket_rossette_inquisitorius
  - 无工作台配方(获取途径待核): exception_armorer:trinket_saint_skull
  - 无工作台配方(获取途径待核): exception_armorer:trinket_templum_keys
  - 空声占位 misc/empty（包内无文件，待核）

## 2. 依赖四表（按文件状态）

### 仅保留（555 个文件）

| 文件 | SHA-256 前 12 | 引用/说明 |
| --- | --- | --- |
| assets/exception_armorer/animations/arc_maul.animation.json | 498bb2c0fe1e | 保留武器依赖 ← arc_maul |
| assets/exception_armorer/animations/blaze_force_greatsword.animation.json | 4a9f8015f51f | 保留武器依赖 ← blaze_force_greatsword |
| assets/exception_armorer/animations/breakthrough.animation.json | 1530dab6cdb1 | 保留武器依赖 ← breakthrough_mk1 |
| assets/exception_armorer/animations/centumbrella_mk1.animation.json | 259d984f4f32 | 保留武器依赖 ← centumbrella_mk1 |
| assets/exception_armorer/animations/composite_sword_mk1.animation.json | 7b6f135023cc | 保留武器依赖 ← composite_sword_mk1 |
| assets/exception_armorer/animations/crescent_rose.animation.json | f5cbd16a1d93 | 保留武器依赖 ← crescent_rose |
| assets/exception_armorer/animations/cruncher_mk1.animation.json | 62c66db0be3d | 保留武器依赖 ← cruncher_mk1 |
| assets/exception_armorer/animations/flame_thrower_mk1.animation.json | bfc849bead27 | 保留武器依赖 ← flame_thrower_mk1 |
| assets/exception_armorer/animations/galvanic_rifle.animation.json | 2d5e19e745ab | 保留武器依赖 ← galvanic_rifle |
| assets/exception_armorer/animations/jumonji_yari_mk1.animation.json | b1f155f1bf27 | 保留武器依赖 ← jumonji_yari_mk1 |
| assets/exception_armorer/animations/losat_mk1.animation.json | 00bc0ba90db4 | 保留武器依赖 ← losat_mk1 |
| assets/exception_armorer/animations/paired_transonic_blades.animation.json | d3a8d8fb1994 | 保留武器依赖 ← paired_transonic_blades |
| assets/exception_armorer/animations/pump_shotgun_mk1.animation.json | ea7fb608ccf6 | 保留武器依赖 ← pump_shotgun_mk1 |
| assets/exception_armorer/animations/tactical_bow.animation.json | c7a14c43b93a | 保留武器依赖 ← tactical_bow |
| assets/exception_armorer/animations/thermal_katana_mk1.animation.json | 828f6979d051 | 保留武器依赖 ← thermal_katana_mk1 |
| assets/exception_armorer/animations/twin_linked_hmg.animation.json | 600f5259d5d8 | 保留武器依赖 ← twin_linked_hmg |
| assets/exception_armorer/display/ammo/arrow_display.json | 568d10e70c6f | 保留武器依赖 ← tactical_bow |
| assets/exception_armorer/display/ammo/electrical_buckshot_display.json | e92bf0ad206a | 保留武器依赖 ← pump_shotgun_mk1 |
| assets/exception_armorer/display/ammo/fuel_tank_display.json | 2532ca1f206a | 保留武器依赖 ← flame_thrower_mk1 |
| assets/exception_armorer/display/ammo/grenade_small_display.json | 4093d6ecb7a3 | 保留武器依赖 ← breakthrough_mk1 |
| assets/exception_armorer/display/ammo/hmg_ammo_display.json | 339839a4ea6a | 保留武器依赖 ← twin_linked_hmg |
| assets/exception_armorer/display/ammo/rifle_bullet_display.json | 4bbda0554666 | 保留武器依赖 ← galvanic_rifle |
| assets/exception_armorer/display/ammo/rocket_display.json | 033739f90ee9 | 保留武器依赖 ← losat_mk1 |
| assets/exception_armorer/display/attachments/extended_soul_capacity_1_display.json | 6221e2f0f6de | 保留武器依赖 ← flame_thrower_mk1 |
| assets/exception_armorer/display/attachments/extended_soul_capacity_2_display.json | 602270ab21dd | 保留武器依赖 ← flame_thrower_mk1 |
| assets/exception_armorer/display/attachments/extended_soul_capacity_3_display.json | 921f75f26659 | 保留武器依赖 ← flame_thrower_mk1 |
| assets/exception_armorer/display/attachments/sound_mod_display.json | 668e7aa10350 | 保留武器依赖 ← breakthrough_mk1 |
| assets/exception_armorer/display/guns/arc_maul_display.json | 2c99be0ceeb0 | 保留武器依赖 ← arc_maul |
| assets/exception_armorer/display/guns/blaze_force_greatsword_display.json | c9db8dbf46ec | 保留武器依赖 ← blaze_force_greatsword |
| assets/exception_armorer/display/guns/breakthrough_mk1_display.json | 6bce3f4adb3c | 保留武器依赖 ← breakthrough_mk1 |
| assets/exception_armorer/display/guns/centumbrella_mk1_display.json | ca3c5d0c2baa | 保留武器依赖 ← centumbrella_mk1 |
| assets/exception_armorer/display/guns/composite_sword_mk1_display.json | 50b686949135 | 保留武器依赖 ← composite_sword_mk1 |
| assets/exception_armorer/display/guns/crescent_rose_display.json | 06ab58f840fe | 保留武器依赖 ← crescent_rose |
| assets/exception_armorer/display/guns/cruncher_mk1_display.json | 7825dd798622 | 保留武器依赖 ← cruncher_mk1 |
| assets/exception_armorer/display/guns/flame_thrower_mk1_display.json | 2e8dca63a651 | 保留武器依赖 ← flame_thrower_mk1 |
| assets/exception_armorer/display/guns/galvanic_rifle_display.json | 3b77ee65d109 | 保留武器依赖 ← galvanic_rifle |
| assets/exception_armorer/display/guns/jumonji_yari_mk1_display.json | 69da4e12c904 | 保留武器依赖 ← jumonji_yari_mk1 |
| assets/exception_armorer/display/guns/losat_mk1_display.json | 78ef6239e9ed | 保留武器依赖 ← losat_mk1 |
| assets/exception_armorer/display/guns/paired_transonic_blades_display.json | 27513f8e11bc | 保留武器依赖 ← paired_transonic_blades |
| assets/exception_armorer/display/guns/pump_shotgun_mk1_display.json | eea4c9d605bb | 保留武器依赖 ← pump_shotgun_mk1 |
| assets/exception_armorer/display/guns/tactical_bow_display.json | 6af76f9f5dd4 | 保留武器依赖 ← tactical_bow |
| assets/exception_armorer/display/guns/thermal_katana_mk1_display.json | c618f2ce1a89 | 保留武器依赖 ← thermal_katana_mk1 |
| assets/exception_armorer/display/guns/twin_linked_hmg_display.json | db2fbb7c4ee4 | 保留武器依赖 ← twin_linked_hmg |
| assets/exception_armorer/geo_models/ammo_entity/arrow_entity_geo.json | fb59ebc9be05 | 保留武器依赖 ← tactical_bow |
| assets/exception_armorer/geo_models/ammo_entity/rocket_geo.json | 4fca4de20266 | 保留武器依赖 ← losat_mk1 |
| assets/exception_armorer/geo_models/gun/arc_maul_geo.json | b5c1b1803f47 | 保留武器依赖 ← arc_maul |
| assets/exception_armorer/geo_models/gun/blaze_force_greatsword_geo.json | 9679d9cb8ec5 | 保留武器依赖 ← blaze_force_greatsword |
| assets/exception_armorer/geo_models/gun/breakthrough_mk1_geo.json | 8ded2ebec892 | 保留武器依赖 ← breakthrough_mk1 |
| assets/exception_armorer/geo_models/gun/centumbrella_mk1_geo.json | e1b1b128d1bd | 保留武器依赖 ← centumbrella_mk1 |
| assets/exception_armorer/geo_models/gun/composite_sword_mk1_geo.json | 3ad5b1943581 | 保留武器依赖 ← composite_sword_mk1 |
| assets/exception_armorer/geo_models/gun/crescent_rose_geo.json | ac654da32dbc | 保留武器依赖 ← crescent_rose |
| assets/exception_armorer/geo_models/gun/cruncher_mk1_geo.json | 264d4941ae2b | 保留武器依赖 ← cruncher_mk1 |
| assets/exception_armorer/geo_models/gun/flame_thrower_mk1_geo.json | 1544280de2db | 保留武器依赖 ← flame_thrower_mk1 |
| assets/exception_armorer/geo_models/gun/galvanic_rifle_geo.json | be33b538ca7a | 保留武器依赖 ← galvanic_rifle |
| assets/exception_armorer/geo_models/gun/jumonji_yari_mk1_geo.json | 99c6e53a836c | 保留武器依赖 ← jumonji_yari_mk1 |
| assets/exception_armorer/geo_models/gun/lod/breakthrough_mk1_lod.json | 7c7fe0841482 | 保留武器依赖 ← breakthrough_mk1 |
| assets/exception_armorer/geo_models/gun/lod/composite_sword_mk1_lod.json | 0d79095410a8 | 保留武器依赖 ← composite_sword_mk1 |
| assets/exception_armorer/geo_models/gun/lod/jumonji_yari_mk1_lod.json | 1988d8ad1e60 | 保留武器依赖 ← jumonji_yari_mk1 |
| assets/exception_armorer/geo_models/gun/lod/paired_transonic_blades_lod.json | 7c5f0a33e9ec | 保留武器依赖 ← paired_transonic_blades |
| assets/exception_armorer/geo_models/gun/lod/pump_shotgun_mk1_lod.json | d7553afc37ac | 保留武器依赖 ← pump_shotgun_mk1 |
| assets/exception_armorer/geo_models/gun/losat_mk1_geo.json | a86e10afa299 | 保留武器依赖 ← losat_mk1 |
| assets/exception_armorer/geo_models/gun/paired_transonic_blades_geo.json | 6d6adcf3d4af | 保留武器依赖 ← paired_transonic_blades |
| assets/exception_armorer/geo_models/gun/pump_shotgun_mk1_geo.json | 96158ceddc12 | 保留武器依赖 ← pump_shotgun_mk1 |
| assets/exception_armorer/geo_models/gun/tactical_bow_geo.json | e34b1fa2fd58 | 保留武器依赖 ← tactical_bow |
| assets/exception_armorer/geo_models/gun/thermal_katana_mk1_geo.json | bdf9a6e8aa32 | 保留武器依赖 ← thermal_katana_mk1 |
| assets/exception_armorer/geo_models/gun/twin_linked_hmg_geo.json | e1af3a2cce0f | 保留武器依赖 ← twin_linked_hmg |
| assets/exception_armorer/scripts/arc_maul_state_machine.lua | fff5e0e4c1c5 | 保留武器依赖 ← arc_maul |
| assets/exception_armorer/scripts/blaze_force_greatsword_state_machine.lua | 2b2fae8ca75d | 保留武器依赖 ← blaze_force_greatsword |
| assets/exception_armorer/scripts/breakthrough_state_machine.lua | 4d0a326492d5 | 保留武器依赖 ← breakthrough_mk1 |
| assets/exception_armorer/scripts/centumbrella_mk1_state_machine.lua | 3be0e3d3d249 | 保留武器依赖 ← centumbrella_mk1 |
| assets/exception_armorer/scripts/composite_sword_mk1_state_machine.lua | d162e7fae80d | 保留武器依赖 ← composite_sword_mk1 |
| assets/exception_armorer/scripts/crescent_rose_state_machine.lua | b38a425295b1 | 保留武器依赖 ← crescent_rose |
| assets/exception_armorer/scripts/cruncher_mk1_state_machine.lua | 7196c310e575 | 保留武器依赖 ← cruncher_mk1 |
| assets/exception_armorer/scripts/flame_thrower_mk1_state_machine.lua | 6058e7a7a382 | 保留武器依赖 ← flame_thrower_mk1 |
| assets/exception_armorer/scripts/galvanic_rifle_state_machine.lua | cb0b70d5042f | 保留武器依赖 ← galvanic_rifle |
| assets/exception_armorer/scripts/jumonji_yari_mk1_state_machine.lua | d6ca5bbe1a90 | 保留武器依赖 ← jumonji_yari_mk1 |
| assets/exception_armorer/scripts/losat_mk1_state_machine.lua | 6c12c6c704cf | 保留武器依赖 ← losat_mk1 |
| assets/exception_armorer/scripts/paired_transonic_blades_state_machine.lua | 4a1674de8224 | 保留武器依赖 ← paired_transonic_blades |
| assets/exception_armorer/scripts/pump_shotgun_mk1_state_machine.lua | c97d9bc014ba | 保留武器依赖 ← pump_shotgun_mk1 |
| assets/exception_armorer/scripts/tactical_bow_state_machine.lua | d905ad18c4fc | 保留武器依赖 ← tactical_bow |
| assets/exception_armorer/scripts/thermal_katana_mk1_state_machine.lua | c730e83c5967 | 保留武器依赖 ← thermal_katana_mk1 |
| assets/exception_armorer/scripts/twin_linked_hmg_state_machine.lua | 87b67785c173 | 保留武器依赖 ← twin_linked_hmg |
| assets/exception_armorer/tacz_sounds/arc_maul/arc_blast.ogg | 98b6bbd61f81 | 保留武器依赖 ← arc_maul |
| assets/exception_armorer/tacz_sounds/arc_maul/charge_in.ogg | a89591fc894a | 保留武器依赖 ← arc_maul |
| assets/exception_armorer/tacz_sounds/arc_maul/charge_out.ogg | 765b51bbc94b | 保留武器依赖 ← arc_maul |
| assets/exception_armorer/tacz_sounds/arc_maul/draw.ogg | 68dab56d3d9e | 保留武器依赖 ← arc_maul |
| assets/exception_armorer/tacz_sounds/arc_maul/hit_charged.ogg | 6e23cf93ba69 | 保留武器依赖 ← arc_maul |
| assets/exception_armorer/tacz_sounds/arc_maul/inspect_1.ogg | 11b27dc26a1d | 保留武器依赖 ← arc_maul |
| assets/exception_armorer/tacz_sounds/arc_maul/inspect_2.ogg | 69a1999062ea | 保留武器依赖 ← arc_maul |
| assets/exception_armorer/tacz_sounds/arc_maul/inspect_3.ogg | 9252bb01ad5d | 保留武器依赖 ← arc_maul |
| assets/exception_armorer/tacz_sounds/arc_maul/melee_1.ogg | 119f1add4b2f | 保留武器依赖 ← arc_maul |
| assets/exception_armorer/tacz_sounds/arc_maul/melee_2.ogg | 4a3a72634664 | 保留武器依赖 ← arc_maul |
| assets/exception_armorer/tacz_sounds/arc_maul/melee_3.ogg | b97b7d86052f | 保留武器依赖 ← arc_maul |
| assets/exception_armorer/tacz_sounds/arc_maul/melee_3p.ogg | dcd85973021a | 保留武器依赖 ← arc_maul |
| assets/exception_armorer/tacz_sounds/arc_maul/melee_4.ogg | 272037910fbe | 保留武器依赖 ← arc_maul |
| assets/exception_armorer/tacz_sounds/blaze_force_greatsword/charge.ogg | 460e57958b71 | 保留武器依赖 ← blaze_force_greatsword |
| assets/exception_armorer/tacz_sounds/blaze_force_greatsword/charged_loop_1.ogg | 8a062205d887 | 保留武器依赖 ← blaze_force_greatsword |
| assets/exception_armorer/tacz_sounds/blaze_force_greatsword/charged_loop_2.ogg | 26ffe9bfcc8d | 保留武器依赖 ← blaze_force_greatsword |
| assets/exception_armorer/tacz_sounds/blaze_force_greatsword/draw.ogg | 7b68f7dc1e81 | 保留武器依赖 ← blaze_force_greatsword |
| assets/exception_armorer/tacz_sounds/blaze_force_greatsword/hit.ogg | ee592bca7e4d | 保留武器依赖 ← blaze_force_greatsword |
| assets/exception_armorer/tacz_sounds/blaze_force_greatsword/inspect_end.ogg | d1b9ccf4b264 | 保留武器依赖 ← blaze_force_greatsword |
| assets/exception_armorer/tacz_sounds/blaze_force_greatsword/inspect_finish.ogg | d3c7da6bc7a1 | 保留武器依赖 ← blaze_force_greatsword |
| assets/exception_armorer/tacz_sounds/blaze_force_greatsword/inspect_intro.ogg | ebeb8d0b4156 | 保留武器依赖 ← blaze_force_greatsword |
| assets/exception_armorer/tacz_sounds/blaze_force_greatsword/inspect_rotate.ogg | 013e58f70e6f | 保留武器依赖 ← blaze_force_greatsword |
| assets/exception_armorer/tacz_sounds/blaze_force_greatsword/inspect_rotate_2.ogg | 4818ba7740bb | 保留武器依赖 ← blaze_force_greatsword |
| assets/exception_armorer/tacz_sounds/blaze_force_greatsword/kill.ogg | 56a42695855e | 保留武器依赖 ← blaze_force_greatsword |
| assets/exception_armorer/tacz_sounds/blaze_force_greatsword/melee_1.ogg | 210546bbc86a | 保留武器依赖 ← blaze_force_greatsword |
| assets/exception_armorer/tacz_sounds/blaze_force_greatsword/melee_2.ogg | 736c6bf762db | 保留武器依赖 ← blaze_force_greatsword |
| assets/exception_armorer/tacz_sounds/blaze_force_greatsword/melee_heavy_wave.ogg | d6b5c3ce557d | 保留武器依赖 ← blaze_force_greatsword |
| assets/exception_armorer/tacz_sounds/breakthrough_mk1/bullet_in.ogg | b3281492adfd | 保留武器依赖 ← breakthrough_mk1 |
| assets/exception_armorer/tacz_sounds/breakthrough_mk1/draw.ogg | 323d043c54a7 | 保留武器依赖 ← breakthrough_mk1 |
| assets/exception_armorer/tacz_sounds/breakthrough_mk1/gun_stuck.ogg | d163b9f7371f | 保留武器依赖 ← breakthrough_mk1 |
| assets/exception_armorer/tacz_sounds/breakthrough_mk1/inspect_rotate.ogg | d163b9f7371f | 保留武器依赖 ← breakthrough_mk1 |
| assets/exception_armorer/tacz_sounds/breakthrough_mk1/man.ogg | dbc37cdd3c7f | 保留武器依赖 ← breakthrough_mk1 |
| assets/exception_armorer/tacz_sounds/breakthrough_mk1/melee.ogg | 2661c183f043 | 保留武器依赖 ← breakthrough_mk1 |
| assets/exception_armorer/tacz_sounds/breakthrough_mk1/reload_collapse.ogg | 66332abe239c | 保留武器依赖 ← breakthrough_mk1 |
| assets/exception_armorer/tacz_sounds/breakthrough_mk1/reload_end.ogg | 2aad7a5e9db7 | 保留武器依赖 ← breakthrough_mk1 |
| assets/exception_armorer/tacz_sounds/breakthrough_mk1/reload_intro.ogg | d382fdd41fc4 | 保留武器依赖 ← breakthrough_mk1 |
| assets/exception_armorer/tacz_sounds/breakthrough_mk1/reload_out.ogg | 319f29830426 | 保留武器依赖 ← breakthrough_mk1 |
| assets/exception_armorer/tacz_sounds/breakthrough_mk1/reload_rotate.ogg | 2d75553357e1 | 保留武器依赖 ← breakthrough_mk1 |
| assets/exception_armorer/tacz_sounds/breakthrough_mk1/shoot_1.ogg | 845afeaf5760 | 保留武器依赖 ← breakthrough_mk1 |
| assets/exception_armorer/tacz_sounds/breakthrough_mk1/shoot_2.ogg | 2e83938f3653 | 保留武器依赖 ← breakthrough_mk1 |
| assets/exception_armorer/tacz_sounds/breakthrough_mk1/shoot_3.ogg | d75edbeb3ddf | 保留武器依赖 ← breakthrough_mk1 |
| assets/exception_armorer/tacz_sounds/breakthrough_mk1/shoot_3p.ogg | 3482b4df4969 | 保留武器依赖 ← breakthrough_mk1 |
| assets/exception_armorer/tacz_sounds/centumbrella_mk1/attack_blade_1.ogg | 67a9381e4349 | 保留武器依赖 ← centumbrella_mk1 |
| assets/exception_armorer/tacz_sounds/centumbrella_mk1/attack_blade_2.ogg | 7d7762b2a8f7 | 保留武器依赖 ← centumbrella_mk1 |
| assets/exception_armorer/tacz_sounds/centumbrella_mk1/attack_blade_stab.ogg | 5e5f10cceba6 | 保留武器依赖 ← centumbrella_mk1 |
| assets/exception_armorer/tacz_sounds/centumbrella_mk1/attack_spear_1.ogg | 5e5f10cceba6 | 保留武器依赖 ← centumbrella_mk1 |
| assets/exception_armorer/tacz_sounds/centumbrella_mk1/attack_spear_2.ogg | 3a8e3ca9b7cb | 保留武器依赖 ← centumbrella_mk1 |
| assets/exception_armorer/tacz_sounds/centumbrella_mk1/attack_spear_blade_wave_1.ogg | 0941cef211c9 | 保留武器依赖 ← centumbrella_mk1 |
| assets/exception_armorer/tacz_sounds/centumbrella_mk1/attack_spear_blade_wave_2.ogg | 1823111f318b | 保留武器依赖 ← centumbrella_mk1 |
| assets/exception_armorer/tacz_sounds/centumbrella_mk1/attack_spear_blade_wave_3.ogg | f724e2d94485 | 保留武器依赖 ← centumbrella_mk1 |
| assets/exception_armorer/tacz_sounds/centumbrella_mk1/attack_spear_end.ogg | e9ef5bbf491c | 保留武器依赖 ← centumbrella_mk1 |
| assets/exception_armorer/tacz_sounds/centumbrella_mk1/attack_spear_stick_wave_1.ogg | 3a8e3ca9b7cb | 保留武器依赖 ← centumbrella_mk1 |
| assets/exception_armorer/tacz_sounds/centumbrella_mk1/attack_spear_stick_wave_2.ogg | 741aa2bddd72 | 保留武器依赖 ← centumbrella_mk1 |
| assets/exception_armorer/tacz_sounds/centumbrella_mk1/attack_spear_stick_wave_3.ogg | 54a89f26169f | 保留武器依赖 ← centumbrella_mk1 |
| assets/exception_armorer/tacz_sounds/centumbrella_mk1/draw_lancer_end.ogg | 2fe986578c83 | 保留武器依赖 ← centumbrella_mk1 |
| assets/exception_armorer/tacz_sounds/centumbrella_mk1/draw_spear_cloth_1.ogg | f98d20248c40 | 保留武器依赖 ← centumbrella_mk1 |
| assets/exception_armorer/tacz_sounds/centumbrella_mk1/draw_spear_machine_lock.ogg | 08a13758708d | 保留武器依赖 ← centumbrella_mk1 |
| assets/exception_armorer/tacz_sounds/centumbrella_mk1/draw_spear_silk_wave.ogg | ccd160d7f212 | 保留武器依赖 ← centumbrella_mk1 |
| assets/exception_armorer/tacz_sounds/centumbrella_mk1/inspect_lancer_cloth_1.ogg | ce5ca44c3b27 | 保留武器依赖 ← centumbrella_mk1 |
| assets/exception_armorer/tacz_sounds/centumbrella_mk1/inspect_lancer_end.ogg | 3cb9835707cc | 保留武器依赖 ← centumbrella_mk1 |
| assets/exception_armorer/tacz_sounds/centumbrella_mk1/inspect_lancer_hand_1.ogg | 44ff3f9ac5f8 | 保留武器依赖 ← centumbrella_mk1 |
| assets/exception_armorer/tacz_sounds/centumbrella_mk1/inspect_lancer_hand_2.ogg | 481823409849 | 保留武器依赖 ← centumbrella_mk1 |
| assets/exception_armorer/tacz_sounds/centumbrella_mk1/inspect_lancer_hand_rotate.ogg | e1e56e3d92f4 | 保留武器依赖 ← centumbrella_mk1 |
| assets/exception_armorer/tacz_sounds/centumbrella_mk1/inspect_spear_cloth_1.ogg | 3f0ee942d089 | 保留武器依赖 ← centumbrella_mk1 |
| assets/exception_armorer/tacz_sounds/centumbrella_mk1/inspect_spear_finish_hand.ogg | dc760f37bd9f | 保留武器依赖 ← centumbrella_mk1 |
| assets/exception_armorer/tacz_sounds/centumbrella_mk1/inspect_spear_finish_silk.ogg | cd53e6cdbc73 | 保留武器依赖 ← centumbrella_mk1 |
| assets/exception_armorer/tacz_sounds/centumbrella_mk1/inspect_spear_rotate.ogg | 1aa4d3876465 | 保留武器依赖 ← centumbrella_mk1 |
| assets/exception_armorer/tacz_sounds/centumbrella_mk1/inspect_spear_rotate_hand.ogg | b33f86c76718 | 保留武器依赖 ← centumbrella_mk1 |
| assets/exception_armorer/tacz_sounds/centumbrella_mk1/inspect_spear_silk_wave_1.ogg | 45ee7e2a579c | 保留武器依赖 ← centumbrella_mk1 |
| assets/exception_armorer/tacz_sounds/centumbrella_mk1/switch_blade_to_spear_hit.ogg | c6f49dea7980 | 保留武器依赖 ← centumbrella_mk1 |
| assets/exception_armorer/tacz_sounds/centumbrella_mk1/switch_blade_to_spear_in.ogg | 9bfdcae35e96 | 保留武器依赖 ← centumbrella_mk1 |
| assets/exception_armorer/tacz_sounds/centumbrella_mk1/switch_spear_to_blade_move_1.ogg | d80e039d9a8e | 保留武器依赖 ← centumbrella_mk1 |
| assets/exception_armorer/tacz_sounds/centumbrella_mk1/switch_spear_to_blade_move_2.ogg | dbdac7ac504a | 保留武器依赖 ← centumbrella_mk1 |
| assets/exception_armorer/tacz_sounds/centumbrella_mk1/switch_spear_to_blade_out.ogg | a51c411e08d3 | 保留武器依赖 ← centumbrella_mk1 |
| assets/exception_armorer/tacz_sounds/centumbrella_mk1/switch_spear_to_blade_start.ogg | 6504e7204cef | 保留武器依赖 ← centumbrella_mk1 |
| assets/exception_armorer/tacz_sounds/centumbrella_mk1/swith_lancer_to_spear_silk_wave.ogg | 9d5d867b0d61 | 保留武器依赖 ← centumbrella_mk1 |
| assets/exception_armorer/tacz_sounds/centumbrella_mk1/swith_lancer_to_tonfa_lock.ogg | a1bad2d66257 | 保留武器依赖 ← centumbrella_mk1 |
| assets/exception_armorer/tacz_sounds/composite_sword_mk1/draw_1.ogg | 0e067dc42f26 | 保留武器依赖 ← composite_sword_mk1 |
| assets/exception_armorer/tacz_sounds/composite_sword_mk1/draw_2.ogg | d3251d0abc40 | 保留武器依赖 ← composite_sword_mk1 |
| assets/exception_armorer/tacz_sounds/composite_sword_mk1/inspect_end_1.ogg | 0b1cc8b43219 | 保留武器依赖 ← composite_sword_mk1 |
| assets/exception_armorer/tacz_sounds/composite_sword_mk1/inspect_end_2.ogg | dc9a136b2214 | 保留武器依赖 ← composite_sword_mk1 |
| assets/exception_armorer/tacz_sounds/composite_sword_mk1/inspect_move_1.ogg | 3f0ee942d089 | 保留武器依赖 ← composite_sword_mk1 |
| assets/exception_armorer/tacz_sounds/composite_sword_mk1/inspect_move_2.ogg | 6fd08d071623 | 保留武器依赖 ← composite_sword_mk1 |
| assets/exception_armorer/tacz_sounds/composite_sword_mk1/inspect_move_3.ogg | 6c3e2dc91729 | 保留武器依赖 ← composite_sword_mk1 |
| assets/exception_armorer/tacz_sounds/composite_sword_mk1/inspect_swing_1.ogg | e6c9b62d86cc | 保留武器依赖 ← composite_sword_mk1 |
| assets/exception_armorer/tacz_sounds/composite_sword_mk1/inspect_swing_2.ogg | 57a09ed741bc | 保留武器依赖 ← composite_sword_mk1 |
| assets/exception_armorer/tacz_sounds/composite_sword_mk1/melee_1_end_1.ogg | d7ce3f5f3943 | 保留武器依赖 ← composite_sword_mk1 |
| assets/exception_armorer/tacz_sounds/composite_sword_mk1/melee_1_end_2.ogg | 1163565e86ec | 保留武器依赖 ← composite_sword_mk1 |
| assets/exception_armorer/tacz_sounds/composite_sword_mk1/melee_1_swing_1.ogg | e6c9b62d86cc | 保留武器依赖 ← composite_sword_mk1 |
| assets/exception_armorer/tacz_sounds/composite_sword_mk1/melee_1_swing_2.ogg | c579cda6092f | 保留武器依赖 ← composite_sword_mk1 |
| assets/exception_armorer/tacz_sounds/composite_sword_mk1/melee_1_swing_blade.ogg | 8fd3c83caf13 | 保留武器依赖 ← composite_sword_mk1 |
| assets/exception_armorer/tacz_sounds/composite_sword_mk1/melee_2_end_1.ogg | 3b7b36d4bff6 | 保留武器依赖 ← composite_sword_mk1 |
| assets/exception_armorer/tacz_sounds/composite_sword_mk1/melee_2_end_2.ogg | 4d98c8eaed08 | 保留武器依赖 ← composite_sword_mk1 |
| assets/exception_armorer/tacz_sounds/composite_sword_mk1/melee_2_swing_1.ogg | 57a09ed741bc | 保留武器依赖 ← composite_sword_mk1 |
| assets/exception_armorer/tacz_sounds/composite_sword_mk1/melee_2_swing_blade.ogg | c8d073d56fa2 | 保留武器依赖 ← composite_sword_mk1 |
| assets/exception_armorer/tacz_sounds/composite_sword_mk1/melee_3_end_1.ogg | dc9a136b2214 | 保留武器依赖 ← composite_sword_mk1 |
| assets/exception_armorer/tacz_sounds/composite_sword_mk1/melee_3_end_2.ogg | 1b8ed8292e87 | 保留武器依赖 ← composite_sword_mk1 |
| assets/exception_armorer/tacz_sounds/composite_sword_mk1/melee_3_swing_1.ogg | 67ff92a88783 | 保留武器依赖 ← composite_sword_mk1 |
| assets/exception_armorer/tacz_sounds/composite_sword_mk1/melee_3_swing_2.ogg | bf3c92d68e16 | 保留武器依赖 ← composite_sword_mk1 |
| assets/exception_armorer/tacz_sounds/composite_sword_mk1/melee_3_swing_blade.ogg | 8fd3c83caf13 | 保留武器依赖 ← composite_sword_mk1 |
| assets/exception_armorer/tacz_sounds/composite_sword_mk1/melee_3p.ogg | deea67a535b7 | 保留武器依赖 ← composite_sword_mk1 |
| assets/exception_armorer/tacz_sounds/composite_sword_mk1/melee_4_end_1.ogg | 625d251f9b7a | 保留武器依赖 ← composite_sword_mk1 |
| assets/exception_armorer/tacz_sounds/composite_sword_mk1/melee_4_end_2.ogg | 0b1cc8b43219 | 保留武器依赖 ← composite_sword_mk1 |
| assets/exception_armorer/tacz_sounds/composite_sword_mk1/melee_4_swing_1.ogg | 9cb514d7fda6 | 保留武器依赖 ← composite_sword_mk1 |
| assets/exception_armorer/tacz_sounds/composite_sword_mk1/melee_4_swing_2.ogg | bc04190bbd5f | 保留武器依赖 ← composite_sword_mk1 |
| assets/exception_armorer/tacz_sounds/composite_sword_mk1/melee_4_swing_blade.ogg | c8d073d56fa2 | 保留武器依赖 ← composite_sword_mk1 |
| assets/exception_armorer/tacz_sounds/crescent_rose/bolt_close_push.ogg | 74227855e3e0 | 保留武器依赖 ← crescent_rose |
| assets/exception_armorer/tacz_sounds/crescent_rose/bolt_close_rotate.ogg | 73218db2ac9b | 保留武器依赖 ← crescent_rose |
| assets/exception_armorer/tacz_sounds/crescent_rose/bolt_open_pull.ogg | a2c8ec8b9ace | 保留武器依赖 ← crescent_rose |
| assets/exception_armorer/tacz_sounds/crescent_rose/bolt_open_rotate.ogg | 27d015e01c42 | 保留武器依赖 ← crescent_rose |
| assets/exception_armorer/tacz_sounds/crescent_rose/fire.ogg | 3f6943c56f03 | 保留武器依赖 ← crescent_rose |
| assets/exception_armorer/tacz_sounds/crescent_rose/inspect_grab.ogg | 27b9dac93ccf | 保留武器依赖 ← crescent_rose |
| assets/exception_armorer/tacz_sounds/crescent_rose/inspect_move_1.ogg | 3a96ba754586 | 保留武器依赖 ← crescent_rose |
| assets/exception_armorer/tacz_sounds/crescent_rose/inspect_move_2.ogg | 4d7f54289cbe | 保留武器依赖 ← crescent_rose |
| assets/exception_armorer/tacz_sounds/crescent_rose/inspect_move_3.ogg | 2c6b8a3bae7c | 保留武器依赖 ← crescent_rose |
| assets/exception_armorer/tacz_sounds/crescent_rose/inspect_touch_1.ogg | de90c8a0d2fe | 保留武器依赖 ← crescent_rose |
| assets/exception_armorer/tacz_sounds/crescent_rose/inspect_touch_2.ogg | 237998df724b | 保留武器依赖 ← crescent_rose |
| assets/exception_armorer/tacz_sounds/crescent_rose/melee_blade_1.ogg | ee795084cbb4 | 保留武器依赖 ← crescent_rose |
| assets/exception_armorer/tacz_sounds/crescent_rose/melee_blade_2.ogg | 762d44aba560 | 保留武器依赖 ← crescent_rose |
| assets/exception_armorer/tacz_sounds/crescent_rose/melee_blade_end_1.ogg | be2a37d091ac | 保留武器依赖 ← crescent_rose |
| assets/exception_armorer/tacz_sounds/crescent_rose/melee_sickle_1.ogg | 516402e3f3db | 保留武器依赖 ← crescent_rose |
| assets/exception_armorer/tacz_sounds/crescent_rose/melee_sickle_2.ogg | f99a5fbedda7 | 保留武器依赖 ← crescent_rose |
| assets/exception_armorer/tacz_sounds/crescent_rose/melee_sickle_end_1.ogg | e75d181706b8 | 保留武器依赖 ← crescent_rose |
| assets/exception_armorer/tacz_sounds/crescent_rose/melee_sickle_end_2.ogg | ef5e23cbb7e3 | 保留武器依赖 ← crescent_rose |
| assets/exception_armorer/tacz_sounds/crescent_rose/run_1.ogg | 7826733cdc33 | 保留武器依赖 ← crescent_rose |
| assets/exception_armorer/tacz_sounds/crescent_rose/run_2.ogg | 3226187f730e | 保留武器依赖 ← crescent_rose |
| assets/exception_armorer/tacz_sounds/crescent_rose/run_3.ogg | 9d7598996fad | 保留武器依赖 ← crescent_rose |
| assets/exception_armorer/tacz_sounds/crescent_rose/shell.ogg | 3cd3d1df038a | 保留武器依赖 ← crescent_rose |
| assets/exception_armorer/tacz_sounds/crescent_rose/switch_extend.ogg | e74ff2b81a7b | 保留武器依赖 ← crescent_rose |
| assets/exception_armorer/tacz_sounds/crescent_rose/switch_fold.ogg | 81cb48099995 | 保留武器依赖 ← crescent_rose |
| assets/exception_armorer/tacz_sounds/crescent_rose/switch_lock_1.ogg | 07bbcea4d09f | 保留武器依赖 ← crescent_rose |
| assets/exception_armorer/tacz_sounds/crescent_rose/switch_lock_2.ogg | 3a7aa914dcde | 保留武器依赖 ← crescent_rose |
| assets/exception_armorer/tacz_sounds/cruncher_mk1/collapse.ogg | b44db9fa6c32 | 保留武器依赖 ← cruncher_mk1 |
| assets/exception_armorer/tacz_sounds/cruncher_mk1/draw.ogg | 25a15a58da1f | 保留武器依赖 ← cruncher_mk1 |
| assets/exception_armorer/tacz_sounds/cruncher_mk1/hit_1.ogg | c0080b2543c8 | 保留武器依赖 ← cruncher_mk1 |
| assets/exception_armorer/tacz_sounds/cruncher_mk1/hit_2.ogg | b5a0b59e5287 | 保留武器依赖 ← cruncher_mk1 |
| assets/exception_armorer/tacz_sounds/cruncher_mk1/inspect_in_collapse.ogg | 73875c7eb48f | 保留武器依赖 ← cruncher_mk1 |
| assets/exception_armorer/tacz_sounds/cruncher_mk1/inspect_in_end.ogg | f6b444efcc94 | 保留武器依赖 ← cruncher_mk1 |
| assets/exception_armorer/tacz_sounds/cruncher_mk1/inspect_out_collapse.ogg | 8db2d33ed0cc | 保留武器依赖 ← cruncher_mk1 |
| assets/exception_armorer/tacz_sounds/cruncher_mk1/inspect_out_end.ogg | 151deae5aa54 | 保留武器依赖 ← cruncher_mk1 |
| assets/exception_armorer/tacz_sounds/cruncher_mk1/melee_1_attack.ogg | ca3bf7a9bf81 | 保留武器依赖 ← cruncher_mk1 |
| assets/exception_armorer/tacz_sounds/cruncher_mk1/melee_1_start.ogg | 5b27da312a3f | 保留武器依赖 ← cruncher_mk1 |
| assets/exception_armorer/tacz_sounds/cruncher_mk1/melee_2_attack.ogg | d0daaefc7f84 | 保留武器依赖 ← cruncher_mk1 |
| assets/exception_armorer/tacz_sounds/cruncher_mk1/melee_2_start.ogg | 1b9e1e5a5a24 | 保留武器依赖 ← cruncher_mk1 |
| assets/exception_armorer/tacz_sounds/flame_thrower_mk1/button_collapse.ogg | 97cec523d163 | 保留武器依赖 ← flame_thrower_mk1 |
| assets/exception_armorer/tacz_sounds/flame_thrower_mk1/button_intro.ogg | 1532d3cd54c0 | 保留武器依赖 ← flame_thrower_mk1 |
| assets/exception_armorer/tacz_sounds/flame_thrower_mk1/cloth_1.ogg | 669a9d737346 | 保留武器依赖 ← flame_thrower_mk1 |
| assets/exception_armorer/tacz_sounds/flame_thrower_mk1/cloth_2.ogg | 478139af96ab | 保留武器依赖 ← flame_thrower_mk1 |
| assets/exception_armorer/tacz_sounds/flame_thrower_mk1/down.ogg | 13854e4653b4 | 保留武器依赖 ← flame_thrower_mk1 |
| assets/exception_armorer/tacz_sounds/flame_thrower_mk1/draw.ogg | 6d6a4b3b0897 | 保留武器依赖 ← flame_thrower_mk1 |
| assets/exception_armorer/tacz_sounds/flame_thrower_mk1/dry_fire.ogg | 25c0e6b1a73c | 保留武器依赖 ← flame_thrower_mk1 |
| assets/exception_armorer/tacz_sounds/flame_thrower_mk1/inspect_end.ogg | d4278b59295d | 保留武器依赖 ← flame_thrower_mk1 |
| assets/exception_armorer/tacz_sounds/flame_thrower_mk1/inspect_raise.ogg | bca37991c79b | 保留武器依赖 ← flame_thrower_mk1 |
| assets/exception_armorer/tacz_sounds/flame_thrower_mk1/inspect_rotate_1.ogg | 1532d3cd54c0 | 保留武器依赖 ← flame_thrower_mk1 |
| assets/exception_armorer/tacz_sounds/flame_thrower_mk1/inspect_rotate_2.ogg | beb31fad3c18 | 保留武器依赖 ← flame_thrower_mk1 |
| assets/exception_armorer/tacz_sounds/flame_thrower_mk1/put_down.ogg | 16fbe86cf409 | 保留武器依赖 ← flame_thrower_mk1 |
| assets/exception_armorer/tacz_sounds/flame_thrower_mk1/raise.ogg | 688bb2abd102 | 保留武器依赖 ← flame_thrower_mk1 |
| assets/exception_armorer/tacz_sounds/flame_thrower_mk1/reload_end.ogg | e3773c719025 | 保留武器依赖 ← flame_thrower_mk1 |
| assets/exception_armorer/tacz_sounds/flame_thrower_mk1/reload_insert.ogg | 3a50cea1b581 | 保留武器依赖 ← flame_thrower_mk1 |
| assets/exception_armorer/tacz_sounds/flame_thrower_mk1/shoot_1.ogg | 3ccf1964c4a0 | 保留武器依赖 ← flame_thrower_mk1 |
| assets/exception_armorer/tacz_sounds/flame_thrower_mk1/shoot_2.ogg | 043546a65e5c | 保留武器依赖 ← flame_thrower_mk1 |
| assets/exception_armorer/tacz_sounds/flame_thrower_mk1/shoot_3.ogg | 525868753bcb | 保留武器依赖 ← flame_thrower_mk1 |
| assets/exception_armorer/tacz_sounds/flame_thrower_mk1/shoot_3p.ogg | de3d2bf392f3 | 保留武器依赖 ← flame_thrower_mk1 |
| assets/exception_armorer/tacz_sounds/flame_thrower_mk1/shoot_aim_1.ogg | 6ed37b9efa75 | 保留武器依赖 ← flame_thrower_mk1 |
| assets/exception_armorer/tacz_sounds/flame_thrower_mk1/shoot_aim_2.ogg | d5128d348bcc | 保留武器依赖 ← flame_thrower_mk1 |
| assets/exception_armorer/tacz_sounds/flame_thrower_mk1/shoot_aim_3.ogg | 1752f7299111 | 保留武器依赖 ← flame_thrower_mk1 |
| assets/exception_armorer/tacz_sounds/flame_thrower_mk1/shoot_first.ogg | 34755c127dd7 | 保留武器依赖 ← flame_thrower_mk1 |
| assets/exception_armorer/tacz_sounds/galvanic_rifle/draw.ogg | 39dd15c5dbef | 保留武器依赖 ← galvanic_rifle |
| assets/exception_armorer/tacz_sounds/galvanic_rifle/move_1.ogg | fdf908046269 | 保留武器依赖 ← galvanic_rifle |
| assets/exception_armorer/tacz_sounds/galvanic_rifle/move_2.ogg | e9dd0a890326 | 保留武器依赖 ← galvanic_rifle |
| assets/exception_armorer/tacz_sounds/galvanic_rifle/move_3.ogg | c5afa3aef0df | 保留武器依赖 ← galvanic_rifle |
| assets/exception_armorer/tacz_sounds/galvanic_rifle/reload_bullet_in.ogg | f0e960cdfe96 | 保留武器依赖 ← galvanic_rifle |
| assets/exception_armorer/tacz_sounds/galvanic_rifle/reload_clip_drop.ogg | 6c718b0c334f | 保留武器依赖 ← galvanic_rifle |
| assets/exception_armorer/tacz_sounds/galvanic_rifle/reload_handle_release.ogg | 65b567bb0b7b | 保留武器依赖 ← galvanic_rifle |
| assets/exception_armorer/tacz_sounds/galvanic_rifle/reload_hanlde_pull.ogg | 6f37bb236189 | 保留武器依赖 ← galvanic_rifle |
| assets/exception_armorer/tacz_sounds/galvanic_rifle/reload_raise.ogg | 3c84d5bc7f3d | 保留武器依赖 ← galvanic_rifle |
| assets/exception_armorer/tacz_sounds/galvanic_rifle/shoot.ogg | f33270d9241a | 保留武器依赖 ← galvanic_rifle |
| assets/exception_armorer/tacz_sounds/galvanic_rifle/shoot_3p.ogg | a216dbec8476 | 保留武器依赖 ← galvanic_rifle |
| assets/exception_armorer/tacz_sounds/jumonji_yari_mk1/draw.ogg | aeb775cc452b | 保留武器依赖 ← jumonji_yari_mk1 |
| assets/exception_armorer/tacz_sounds/jumonji_yari_mk1/inspect1.ogg | a298e7c2a017 | 保留武器依赖 ← jumonji_yari_mk1 |
| assets/exception_armorer/tacz_sounds/jumonji_yari_mk1/inspect2.ogg | d77bb2a3ae5a | 保留武器依赖 ← jumonji_yari_mk1 |
| assets/exception_armorer/tacz_sounds/jumonji_yari_mk1/inspect3.ogg | 7e0cd7ff011c | 保留武器依赖 ← jumonji_yari_mk1 |
| assets/exception_armorer/tacz_sounds/jumonji_yari_mk1/inspect4.ogg | 3cb9835707cc | 保留武器依赖 ← jumonji_yari_mk1 |
| assets/exception_armorer/tacz_sounds/jumonji_yari_mk1/inspect5.ogg | c1b0da439b30 | 保留武器依赖 ← jumonji_yari_mk1 |
| assets/exception_armorer/tacz_sounds/jumonji_yari_mk1/inspect6.ogg | a289ecccbe39 | 保留武器依赖 ← jumonji_yari_mk1 |
| assets/exception_armorer/tacz_sounds/jumonji_yari_mk1/inspect7.ogg | 4b40fcd8ce1a | 保留武器依赖 ← jumonji_yari_mk1 |
| assets/exception_armorer/tacz_sounds/jumonji_yari_mk1/melee_heavy_2_1_1.ogg | 3a8e3ca9b7cb | 保留武器依赖 ← jumonji_yari_mk1 |
| assets/exception_armorer/tacz_sounds/jumonji_yari_mk1/melee_heavy_2_1_2.ogg | 5e5f10cceba6 | 保留武器依赖 ← jumonji_yari_mk1 |
| assets/exception_armorer/tacz_sounds/jumonji_yari_mk1/melee_heavy_2_2_1.ogg | 741aa2bddd72 | 保留武器依赖 ← jumonji_yari_mk1 |
| assets/exception_armorer/tacz_sounds/jumonji_yari_mk1/melee_heavy_2_2_2.ogg | 67a9381e4349 | 保留武器依赖 ← jumonji_yari_mk1 |
| assets/exception_armorer/tacz_sounds/jumonji_yari_mk1/melee_heavy_move_1.ogg | 3f0ee942d089 | 保留武器依赖 ← jumonji_yari_mk1 |
| assets/exception_armorer/tacz_sounds/jumonji_yari_mk1/melee_heavy_move_2.ogg | d95cf1e9d564 | 保留武器依赖 ← jumonji_yari_mk1 |
| assets/exception_armorer/tacz_sounds/jumonji_yari_mk1/melee_heavy_swing_1.ogg | ab988d2186bc | 保留武器依赖 ← jumonji_yari_mk1 |
| assets/exception_armorer/tacz_sounds/jumonji_yari_mk1/melee_heavy_swing_2.ogg | 38457f86c153 | 保留武器依赖 ← jumonji_yari_mk1 |
| assets/exception_armorer/tacz_sounds/jumonji_yari_mk1/melee_heavy_swing_3.ogg | 0c329c867ab4 | 保留武器依赖 ← jumonji_yari_mk1 |
| assets/exception_armorer/tacz_sounds/jumonji_yari_mk1/melee_heavy_swing_4.ogg | 6c5c26b3be49 | 保留武器依赖 ← jumonji_yari_mk1 |
| assets/exception_armorer/tacz_sounds/jumonji_yari_mk1/stab_1.ogg | e9ef5bbf491c | 保留武器依赖 ← jumonji_yari_mk1 |
| assets/exception_armorer/tacz_sounds/jumonji_yari_mk1/stab_2.ogg | 88302dcbfc6f | 保留武器依赖 ← jumonji_yari_mk1 |
| assets/exception_armorer/tacz_sounds/losat_mk1/mode_select_left.ogg | 342dcb38c279 | 保留武器依赖 ← losat_mk1 |
| assets/exception_armorer/tacz_sounds/losat_mk1/mode_select_right.ogg | 9db8105c265d | 保留武器依赖 ← losat_mk1 |
| assets/exception_armorer/tacz_sounds/losat_mk1/reload_load_1.ogg | f90ba1cb5275 | 保留武器依赖 ← losat_mk1 |
| assets/exception_armorer/tacz_sounds/losat_mk1/reload_load_2.ogg | 27a5d02c82de | 保留武器依赖 ← losat_mk1 |
| assets/exception_armorer/tacz_sounds/losat_mk1/reload_mechanical_lock.ogg | 04c98d9498b9 | 保留武器依赖 ← losat_mk1 |
| assets/exception_armorer/tacz_sounds/losat_mk1/reload_mechanical_unlock.ogg | 694e619a707f | 保留武器依赖 ← losat_mk1 |
| assets/exception_armorer/tacz_sounds/losat_mk1/reload_rotate_back.ogg | 156b738ac6cb | 保留武器依赖 ← losat_mk1 |
| assets/exception_armorer/tacz_sounds/losat_mk1/reload_rotate_fast.ogg | c75abbea915b | 保留武器依赖 ← losat_mk1 |
| assets/exception_armorer/tacz_sounds/losat_mk1/reload_rotate_front.ogg | 05fc6e337d75 | 保留武器依赖 ← losat_mk1 |
| assets/exception_armorer/tacz_sounds/losat_mk1/reload_rotate_small.ogg | eaeb3fc7a6ce | 保留武器依赖 ← losat_mk1 |
| assets/exception_armorer/tacz_sounds/losat_mk1/shoot_3p.ogg | aa8d9206f304 | 保留武器依赖 ← losat_mk1 |
| assets/exception_armorer/tacz_sounds/losat_mk1/shoot_all.ogg | ed8cd7c70e2c | 保留武器依赖 ← losat_mk1 |
| assets/exception_armorer/tacz_sounds/losat_mk1/shoot_left.ogg | e4f041540928 | 保留武器依赖 ← losat_mk1 |
| assets/exception_armorer/tacz_sounds/losat_mk1/shoot_right.ogg | 65c404aa4e63 | 保留武器依赖 ← losat_mk1 |
| assets/exception_armorer/tacz_sounds/misc/capa_off.ogg | 0a044af31f2c | 保留武器依赖 ← flame_thrower_mk1 |
| assets/exception_armorer/tacz_sounds/misc/capa_on.ogg | 7f8e640163f6 | 保留武器依赖 ← flame_thrower_mk1 |
| assets/exception_armorer/tacz_sounds/misc/sound_mod_on.ogg | 797799ce7037 | 保留武器依赖 ← breakthrough_mk1 |
| assets/exception_armorer/tacz_sounds/paired_transonic_blades/draw.ogg | 78eed626b9ac | 保留武器依赖 ← paired_transonic_blades |
| assets/exception_armorer/tacz_sounds/paired_transonic_blades/inspect_1.ogg | 11b27dc26a1d | 保留武器依赖 ← paired_transonic_blades |
| assets/exception_armorer/tacz_sounds/paired_transonic_blades/inspect_2.ogg | 69a1999062ea | 保留武器依赖 ← paired_transonic_blades |
| assets/exception_armorer/tacz_sounds/paired_transonic_blades/inspect_3.ogg | 9252bb01ad5d | 保留武器依赖 ← paired_transonic_blades |
| assets/exception_armorer/tacz_sounds/paired_transonic_blades/inspect_4.ogg | 5fe4a029f0ad | 保留武器依赖 ← paired_transonic_blades |
| assets/exception_armorer/tacz_sounds/paired_transonic_blades/inspect_5.ogg | 56127e6ef7f9 | 保留武器依赖 ← paired_transonic_blades |
| assets/exception_armorer/tacz_sounds/paired_transonic_blades/melee_h1.ogg | 31128523c730 | 保留武器依赖 ← paired_transonic_blades |
| assets/exception_armorer/tacz_sounds/paired_transonic_blades/melee_h2.ogg | 2c46b90e22a9 | 保留武器依赖 ← paired_transonic_blades |
| assets/exception_armorer/tacz_sounds/paired_transonic_blades/melee_m_l1.ogg | dd93e9a3bb53 | 保留武器依赖 ← paired_transonic_blades |
| assets/exception_armorer/tacz_sounds/paired_transonic_blades/melee_m_l2.ogg | a1d7b8dd67be | 保留武器依赖 ← paired_transonic_blades |
| assets/exception_armorer/tacz_sounds/paired_transonic_blades/melee_m_l3.ogg | 299e867bf79d | 保留武器依赖 ← paired_transonic_blades |
| assets/exception_armorer/tacz_sounds/paired_transonic_blades/reload.ogg | bf994aec7dd5 | 保留武器依赖 ← paired_transonic_blades |
| assets/exception_armorer/tacz_sounds/pump_shotgun_mk1/bolt_in.ogg | e8d52bf2d3cf | 保留武器依赖 ← pump_shotgun_mk1 |
| assets/exception_armorer/tacz_sounds/pump_shotgun_mk1/bolt_out.ogg | d60c5d58caed | 保留武器依赖 ← pump_shotgun_mk1 |
| assets/exception_armorer/tacz_sounds/pump_shotgun_mk1/draw.ogg | 4d2d21f04c65 | 保留武器依赖 ← pump_shotgun_mk1 |
| assets/exception_armorer/tacz_sounds/pump_shotgun_mk1/move1.ogg | 5638a0fe860b | 保留武器依赖 ← pump_shotgun_mk1 |
| assets/exception_armorer/tacz_sounds/pump_shotgun_mk1/move2.ogg | 60fb70c25e1f | 保留武器依赖 ← pump_shotgun_mk1 |
| assets/exception_armorer/tacz_sounds/pump_shotgun_mk1/move3.ogg | 48d217f506a9 | 保留武器依赖 ← pump_shotgun_mk1 |
| assets/exception_armorer/tacz_sounds/pump_shotgun_mk1/put_away.ogg | 78e18e2f46f0 | 保留武器依赖 ← pump_shotgun_mk1 |
| assets/exception_armorer/tacz_sounds/pump_shotgun_mk1/reload_bullet_in.ogg | da5c9add2368 | 保留武器依赖 ← pump_shotgun_mk1 |
| assets/exception_armorer/tacz_sounds/pump_shotgun_mk1/reload_exit.ogg | 323bff5275e3 | 保留武器依赖 ← pump_shotgun_mk1 |
| assets/exception_armorer/tacz_sounds/pump_shotgun_mk1/shoot_1.ogg | c079d9bc3a55 | 保留武器依赖 ← pump_shotgun_mk1 |
| assets/exception_armorer/tacz_sounds/pump_shotgun_mk1/shoot_2.ogg | 29093f1fd5d5 | 保留武器依赖 ← pump_shotgun_mk1 |
| assets/exception_armorer/tacz_sounds/pump_shotgun_mk1/shoot_3.ogg | 8e95f1d14503 | 保留武器依赖 ← pump_shotgun_mk1 |
| assets/exception_armorer/tacz_sounds/pump_shotgun_mk1/shoot_3p.ogg | 028ee2af1b48 | 保留武器依赖 ← pump_shotgun_mk1 |
| assets/exception_armorer/tacz_sounds/tactical_bow/bolt_collapse.ogg | 01869a001c32 | 保留武器依赖 ← tactical_bow |
| assets/exception_armorer/tacz_sounds/tactical_bow/bolt_move.ogg | 6c3e2dc91729 | 保留武器依赖 ← tactical_bow |
| assets/exception_armorer/tacz_sounds/tactical_bow/draw.ogg | f5430c168ca7 | 保留武器依赖 ← tactical_bow |
| assets/exception_armorer/tacz_sounds/tactical_bow/pull_1.ogg | 3884f4b47346 | 保留武器依赖 ← tactical_bow |
| assets/exception_armorer/tacz_sounds/tactical_bow/pull_2.ogg | fe579fc73133 | 保留武器依赖 ← tactical_bow |
| assets/exception_armorer/tacz_sounds/tactical_bow/shoot.ogg | 2ec1b40313e9 | 保留武器依赖 ← tactical_bow |
| assets/exception_armorer/tacz_sounds/thermal_katana_mk1/attack_1.ogg | d9167f8d69f6 | 保留武器依赖 ← thermal_katana_mk1 |
| assets/exception_armorer/tacz_sounds/thermal_katana_mk1/attack_2.ogg | 72dbcc4dd15d | 保留武器依赖 ← thermal_katana_mk1 |
| assets/exception_armorer/tacz_sounds/thermal_katana_mk1/attack_3.ogg | d048f2653613 | 保留武器依赖 ← thermal_katana_mk1 |
| assets/exception_armorer/tacz_sounds/thermal_katana_mk1/defence_1.ogg | d2a87aaa7424 | 保留武器依赖 ← thermal_katana_mk1 |
| assets/exception_armorer/tacz_sounds/thermal_katana_mk1/defence_2.ogg | e8ec87a418ae | 保留武器依赖 ← thermal_katana_mk1 |
| assets/exception_armorer/tacz_sounds/thermal_katana_mk1/defence_3.ogg | b7dac19a4363 | 保留武器依赖 ← thermal_katana_mk1 |
| assets/exception_armorer/tacz_sounds/thermal_katana_mk1/defence_4.ogg | f9247dec2fd6 | 保留武器依赖 ← thermal_katana_mk1 |
| assets/exception_armorer/tacz_sounds/thermal_katana_mk1/defence_5.ogg | f2ff59c1926c | 保留武器依赖 ← thermal_katana_mk1 |
| assets/exception_armorer/tacz_sounds/thermal_katana_mk1/defence_6.ogg | f7499e5627bb | 保留武器依赖 ← thermal_katana_mk1 |
| assets/exception_armorer/tacz_sounds/thermal_katana_mk1/draw_blade.ogg | 3c774707f402 | 保留武器依赖 ← thermal_katana_mk1 |
| assets/exception_armorer/tacz_sounds/thermal_katana_mk1/draw_end.ogg | de5ca5bacc83 | 保留武器依赖 ← thermal_katana_mk1 |
| assets/exception_armorer/tacz_sounds/thermal_katana_mk1/inspect_end.ogg | deb0a75594e2 | 保留武器依赖 ← thermal_katana_mk1 |
| assets/exception_armorer/tacz_sounds/thermal_katana_mk1/inspect_hit.ogg | 7f1a07540f2c | 保留武器依赖 ← thermal_katana_mk1 |
| assets/exception_armorer/tacz_sounds/thermal_katana_mk1/inspect_off.ogg | f9411e3a4a09 | 保留武器依赖 ← thermal_katana_mk1 |
| assets/exception_armorer/tacz_sounds/thermal_katana_mk1/inspect_out.ogg | c390185f1dfd | 保留武器依赖 ← thermal_katana_mk1 |
| assets/exception_armorer/tacz_sounds/thermal_katana_mk1/inspect_touch.ogg | 0f1ad954c5ef | 保留武器依赖 ← thermal_katana_mk1 |
| assets/exception_armorer/tacz_sounds/twin_linked_hmg/charge.ogg | ee8c3f47d345 | 保留武器依赖 ← twin_linked_hmg |
| assets/exception_armorer/tacz_sounds/twin_linked_hmg/charge_exit.ogg | 93689f78d7f8 | 保留武器依赖 ← twin_linked_hmg |
| assets/exception_armorer/tacz_sounds/twin_linked_hmg/draw.ogg | 8bf2c2f50ed2 | 保留武器依赖 ← twin_linked_hmg |
| assets/exception_armorer/tacz_sounds/twin_linked_hmg/handle_extend.ogg | 5331f6e27bce | 保留武器依赖 ← twin_linked_hmg |
| assets/exception_armorer/tacz_sounds/twin_linked_hmg/handle_fold.ogg | e24a5c75a6d7 | 保留武器依赖 ← twin_linked_hmg |
| assets/exception_armorer/tacz_sounds/twin_linked_hmg/handle_grab.ogg | 0ebacc8b487c | 保留武器依赖 ← twin_linked_hmg |
| assets/exception_armorer/tacz_sounds/twin_linked_hmg/handle_rattle.ogg | 1ca4905957c2 | 保留武器依赖 ← twin_linked_hmg |
| assets/exception_armorer/tacz_sounds/twin_linked_hmg/mag_in.ogg | 55eb910cc149 | 保留武器依赖 ← twin_linked_hmg |
| assets/exception_armorer/tacz_sounds/twin_linked_hmg/mag_out.ogg | 5a9039496418 | 保留武器依赖 ← twin_linked_hmg |
| assets/exception_armorer/tacz_sounds/twin_linked_hmg/melee.ogg | e4e7a4caa061 | 保留武器依赖 ← twin_linked_hmg |
| assets/exception_armorer/tacz_sounds/twin_linked_hmg/reload_bolt.ogg | 4d6d64ed7a41 | 保留武器依赖 ← twin_linked_hmg |
| assets/exception_armorer/tacz_sounds/twin_linked_hmg/reload_handle_grab.ogg | fbd8b7229d3f | 保留武器依赖 ← twin_linked_hmg |
| assets/exception_armorer/tacz_sounds/twin_linked_hmg/shoot.ogg | 169c7dbdab44 | 保留武器依赖 ← twin_linked_hmg |
| assets/exception_armorer/tacz_sounds/twin_linked_hmg/shoot_3p.ogg | 2083c570f2a5 | 保留武器依赖 ← twin_linked_hmg |
| assets/exception_armorer/textures/ammo/slot/arrow.png | 05065cb87c08 | 保留武器依赖 ← tactical_bow |
| assets/exception_armorer/textures/ammo/slot/electrical_buckshot.png | 9391bf0701a6 | 保留武器依赖 ← pump_shotgun_mk1 |
| assets/exception_armorer/textures/ammo/slot/fuel_tank.png | c3afefc09bcb | 保留武器依赖 ← flame_thrower_mk1 |
| assets/exception_armorer/textures/ammo/slot/grenade_small.png | d7beeb902d9c | 保留武器依赖 ← breakthrough_mk1 |
| assets/exception_armorer/textures/ammo/slot/hmg_ammo.png | 32762d5761ed | 保留武器依赖 ← twin_linked_hmg |
| assets/exception_armorer/textures/ammo/slot/rifle_bullet.png | 5931edfab965 | 保留武器依赖 ← galvanic_rifle |
| assets/exception_armorer/textures/ammo/slot/rocket.png | b2311264daad | 保留武器依赖 ← losat_mk1 |
| assets/exception_armorer/textures/ammo_entity/arrow_entity.png | be7ff8b38407 | 保留武器依赖 ← tactical_bow |
| assets/exception_armorer/textures/ammo_entity/rocket.png | 27b598e85b69 | 保留武器依赖 ← losat_mk1 |
| assets/exception_armorer/textures/attachment/slot/extended_soul_capacity_1.png | 4316877be630 | 保留武器依赖 ← flame_thrower_mk1 |
| assets/exception_armorer/textures/attachment/slot/extended_soul_capacity_2.png | d19d0a0abc4d | 保留武器依赖 ← flame_thrower_mk1 |
| assets/exception_armorer/textures/attachment/slot/extended_soul_capacity_3.png | 08d40fb8d9b5 | 保留武器依赖 ← flame_thrower_mk1 |
| assets/exception_armorer/textures/attachment/slot/sound_mod.png | 4a8633492313 | 保留武器依赖 ← breakthrough_mk1 |
| assets/exception_armorer/textures/gun/hud/arc_maul.png | 06a35995071a | 保留武器依赖 ← arc_maul |
| assets/exception_armorer/textures/gun/hud/blaze_force_greatsword.png | 8faac00502e1 | 保留武器依赖 ← blaze_force_greatsword |
| assets/exception_armorer/textures/gun/hud/breakthrough_mk1.png | c5678637d32a | 保留武器依赖 ← breakthrough_mk1 |
| assets/exception_armorer/textures/gun/hud/centumbrella_mk1.png | 47f61d92315a | 保留武器依赖 ← centumbrella_mk1 |
| assets/exception_armorer/textures/gun/hud/composite_sword_mk1.png | c13bd8423cba | 保留武器依赖 ← composite_sword_mk1 |
| assets/exception_armorer/textures/gun/hud/crescent_rose.png | 97c5527f0d5d | 保留武器依赖 ← crescent_rose |
| assets/exception_armorer/textures/gun/hud/cruncher_mk1.png | c2a48d68b175 | 保留武器依赖 ← cruncher_mk1 |
| assets/exception_armorer/textures/gun/hud/flame_thrower_mk1.png | 7081a5440784 | 保留武器依赖 ← flame_thrower_mk1 |
| assets/exception_armorer/textures/gun/hud/galvanic_rifle.png | e9e4efde16a6 | 保留武器依赖 ← galvanic_rifle |
| assets/exception_armorer/textures/gun/hud/jumonji_yari_mk1.png | 8e07af0b1704 | 保留武器依赖 ← jumonji_yari_mk1 |
| assets/exception_armorer/textures/gun/hud/losat_mk1.png | a3b94b2d6b96 | 保留武器依赖 ← losat_mk1 |
| assets/exception_armorer/textures/gun/hud/paired_transonic_blades.png | 8fc103b5610b | 保留武器依赖 ← paired_transonic_blades |
| assets/exception_armorer/textures/gun/hud/pump_shotgun_mk1.png | d698ba0b4f03 | 保留武器依赖 ← pump_shotgun_mk1 |
| assets/exception_armorer/textures/gun/hud/tactical_bow.png | a71e695db637 | 保留武器依赖 ← tactical_bow |
| assets/exception_armorer/textures/gun/hud/thermal_katana_mk1.png | 737219dd1161 | 保留武器依赖 ← thermal_katana_mk1 |
| assets/exception_armorer/textures/gun/hud/twin_linked_hmg.png | be1c1d16ad30 | 保留武器依赖 ← twin_linked_hmg |
| assets/exception_armorer/textures/gun/lod/breakthrough_mk1.png | 6cdceb623fe1 | 保留武器依赖 ← breakthrough_mk1 |
| assets/exception_armorer/textures/gun/lod/composite_sword_mk1.png | 7d4868b7ace0 | 保留武器依赖 ← composite_sword_mk1 |
| assets/exception_armorer/textures/gun/lod/jumonji_yari_mk1.png | f553a2e31c4a | 保留武器依赖 ← jumonji_yari_mk1 |
| assets/exception_armorer/textures/gun/lod/paired_transonic_blades.png | 705cfa722f48 | 保留武器依赖 ← paired_transonic_blades |
| assets/exception_armorer/textures/gun/lod/pump_shotgun_mk1.png | d0070cb8782c | 保留武器依赖 ← pump_shotgun_mk1 |
| assets/exception_armorer/textures/gun/slot/arc_maul.png | cb0a6e3f05f8 | 保留武器依赖 ← arc_maul |
| assets/exception_armorer/textures/gun/slot/blaze_force_greatsword.png | 362fe0c46946 | 保留武器依赖 ← blaze_force_greatsword |
| assets/exception_armorer/textures/gun/slot/breakthrough_mk1.png | 16d578145c58 | 保留武器依赖 ← breakthrough_mk1 |
| assets/exception_armorer/textures/gun/slot/centumbrella_mk1.png | 34693a64e365 | 保留武器依赖 ← centumbrella_mk1 |
| assets/exception_armorer/textures/gun/slot/composite_sword_mk1.png | 324f4a4ebcd9 | 保留武器依赖 ← composite_sword_mk1 |
| assets/exception_armorer/textures/gun/slot/crescent_rose.png | 341224629beb | 保留武器依赖 ← crescent_rose |
| assets/exception_armorer/textures/gun/slot/cruncher_mk1.png | 00cf9c48ea24 | 保留武器依赖 ← cruncher_mk1 |
| assets/exception_armorer/textures/gun/slot/flame_thrower_mk1.png | 2f9b661b8039 | 保留武器依赖 ← flame_thrower_mk1 |
| assets/exception_armorer/textures/gun/slot/galvanic_rifle.png | be44f3d375d7 | 保留武器依赖 ← galvanic_rifle |
| assets/exception_armorer/textures/gun/slot/jumonji_yari_mk1.png | 30e92daf9f8e | 保留武器依赖 ← jumonji_yari_mk1 |
| assets/exception_armorer/textures/gun/slot/losat_mk1.png | d42089ddc0f9 | 保留武器依赖 ← losat_mk1 |
| assets/exception_armorer/textures/gun/slot/paired_transonic_blades.png | 5cb7be7125c4 | 保留武器依赖 ← paired_transonic_blades |
| assets/exception_armorer/textures/gun/slot/pump_shotgun_mk1.png | 10d9e1241a2d | 保留武器依赖 ← pump_shotgun_mk1 |
| assets/exception_armorer/textures/gun/slot/tactical_bow.png | 607139458ff5 | 保留武器依赖 ← tactical_bow |
| assets/exception_armorer/textures/gun/slot/thermal_katana_mk1.png | 3d016c3f3433 | 保留武器依赖 ← thermal_katana_mk1 |
| assets/exception_armorer/textures/gun/slot/twin_linked_hmg.png | 2aebd69dd7a2 | 保留武器依赖 ← twin_linked_hmg |
| assets/exception_armorer/textures/gun/uv/arc_maul.png | 7b61e8a64a82 | 保留武器依赖 ← arc_maul |
| assets/exception_armorer/textures/gun/uv/blaze_force_greatsword.png | 0c133788ec93 | 保留武器依赖 ← blaze_force_greatsword |
| assets/exception_armorer/textures/gun/uv/breakthrough_mk1.png | 6cdceb623fe1 | 保留武器依赖 ← breakthrough_mk1 |
| assets/exception_armorer/textures/gun/uv/centumbrella_mk1.png | ae5f1c54c30a | 保留武器依赖 ← centumbrella_mk1 |
| assets/exception_armorer/textures/gun/uv/composite_sword_mk1.png | 7d4868b7ace0 | 保留武器依赖 ← composite_sword_mk1 |
| assets/exception_armorer/textures/gun/uv/crescent_rose.png | caea8b0f5379 | 保留武器依赖 ← crescent_rose |
| assets/exception_armorer/textures/gun/uv/cruncher_mk1.png | 0c080b2c2fff | 保留武器依赖 ← cruncher_mk1 |
| assets/exception_armorer/textures/gun/uv/flame_thrower_mk1.png | 4efb3c56bf5a | 保留武器依赖 ← flame_thrower_mk1 |
| assets/exception_armorer/textures/gun/uv/galvanic_rifle.png | c82903772926 | 保留武器依赖 ← galvanic_rifle |
| assets/exception_armorer/textures/gun/uv/jumonji_yari_mk1.png | f553a2e31c4a | 保留武器依赖 ← jumonji_yari_mk1 |
| assets/exception_armorer/textures/gun/uv/losat_mk1.png | 0b03c3adf9e7 | 保留武器依赖 ← losat_mk1 |
| assets/exception_armorer/textures/gun/uv/paired_transonic_blades.png | 705cfa722f48 | 保留武器依赖 ← paired_transonic_blades |
| assets/exception_armorer/textures/gun/uv/pump_shotgun_mk1.png | d0070cb8782c | 保留武器依赖 ← pump_shotgun_mk1 |
| assets/exception_armorer/textures/gun/uv/tactical_bow.png | 61fa290ae67e | 保留武器依赖 ← tactical_bow |
| assets/exception_armorer/textures/gun/uv/thermal_katana_mk1.png | a6d672e2a68a | 保留武器依赖 ← thermal_katana_mk1 |
| assets/exception_armorer/textures/gun/uv/twin_linked_hmg.png | 71e70fbb28fc | 保留武器依赖 ← twin_linked_hmg |
| compat_1_21_1/data/exception_armorer/recipe/ammo/arrow.json | f29c81a233bd | 保留武器依赖 ← tactical_bow |
| compat_1_21_1/data/exception_armorer/recipe/ammo/electrical_buckshot.json | aadf34e6baf1 | 保留武器依赖 ← pump_shotgun_mk1 |
| compat_1_21_1/data/exception_armorer/recipe/ammo/fuel_tank.json | a64e5a35fa07 | 保留武器依赖 ← flame_thrower_mk1 |
| compat_1_21_1/data/exception_armorer/recipe/ammo/grenade_small.json | 889b654f2be7 | 保留武器依赖 ← breakthrough_mk1 |
| compat_1_21_1/data/exception_armorer/recipe/ammo/hmg_ammo.json | 46b1c01a9bf8 | 保留武器依赖 ← twin_linked_hmg |
| compat_1_21_1/data/exception_armorer/recipe/ammo/rifle_bullet.json | 6035efcf83e6 | 保留武器依赖 ← galvanic_rifle |
| compat_1_21_1/data/exception_armorer/recipe/ammo/rocket.json | 4fb9d460647c | 保留武器依赖 ← losat_mk1 |
| compat_1_21_1/data/exception_armorer/recipe/attachments/extended_soul_capacity_1.json | d6085d7db62e | 保留武器依赖 ← flame_thrower_mk1 |
| compat_1_21_1/data/exception_armorer/recipe/attachments/extended_soul_capacity_2.json | e9e8b325ce62 | 保留武器依赖 ← flame_thrower_mk1 |
| compat_1_21_1/data/exception_armorer/recipe/attachments/extended_soul_capacity_3.json | fc3345ed60a1 | 保留武器依赖 ← flame_thrower_mk1 |
| compat_1_21_1/data/exception_armorer/recipe/attachments/sound_mod.json | b4c1fc7d0bca | 保留武器依赖 ← breakthrough_mk1 |
| compat_1_21_1/data/exception_armorer/recipe/gun/arc_maul.json | 293b1fc75175 | 保留武器依赖 ← arc_maul |
| compat_1_21_1/data/exception_armorer/recipe/gun/blaze_force_greatsword.json | 053d76d3010d | 保留武器依赖 ← blaze_force_greatsword |
| compat_1_21_1/data/exception_armorer/recipe/gun/breakthrough_mk1.json | 6d0f5d6c4e6d | 保留武器依赖 ← breakthrough_mk1 |
| compat_1_21_1/data/exception_armorer/recipe/gun/centrumbrella_mk1.json | 92f9143d4e64 | 保留武器依赖 ← centumbrella_mk1 |
| compat_1_21_1/data/exception_armorer/recipe/gun/composite_sword_mk1.json | 049c907cb392 | 保留武器依赖 ← composite_sword_mk1 |
| compat_1_21_1/data/exception_armorer/recipe/gun/crescent_rose.json | 62e04da6f61a | 保留武器依赖 ← crescent_rose |
| compat_1_21_1/data/exception_armorer/recipe/gun/cruncher_mk1.json | 6a5485ab1ca0 | 保留武器依赖 ← cruncher_mk1 |
| compat_1_21_1/data/exception_armorer/recipe/gun/flame_thrower_mk1.json | 62096282b667 | 保留武器依赖 ← flame_thrower_mk1 |
| compat_1_21_1/data/exception_armorer/recipe/gun/galvanic_rifle.json | 664fb101bede | 保留武器依赖 ← galvanic_rifle |
| compat_1_21_1/data/exception_armorer/recipe/gun/jumonji_yari_mk1.json | 96f23012ed86 | 保留武器依赖 ← jumonji_yari_mk1 |
| compat_1_21_1/data/exception_armorer/recipe/gun/losat_mk1.json | 6b7fe7d1235e | 保留武器依赖 ← losat_mk1 |
| compat_1_21_1/data/exception_armorer/recipe/gun/paired_transonic_blades.json | 0f66231f26f2 | 保留武器依赖 ← paired_transonic_blades |
| compat_1_21_1/data/exception_armorer/recipe/gun/pump_shotgun_mk1.json | 790fdd67357f | 保留武器依赖 ← pump_shotgun_mk1 |
| compat_1_21_1/data/exception_armorer/recipe/gun/tactical_bow.json | d114f97f8b88 | 保留武器依赖 ← tactical_bow |
| compat_1_21_1/data/exception_armorer/recipe/gun/thermal_katana_mk1.json | ee3501493598 | 保留武器依赖 ← thermal_katana_mk1 |
| compat_1_21_1/data/exception_armorer/recipe/gun/twin_linked_hmg.json | a22e8e5c240f | 保留武器依赖 ← twin_linked_hmg |
| data/exception_armorer/data/attachments/extended_soul_capacity_1_data.json | 7bf9dc6f46e3 | 保留武器依赖 ← flame_thrower_mk1 |
| data/exception_armorer/data/attachments/extended_soul_capacity_2_data.json | 28998a6a13db | 保留武器依赖 ← flame_thrower_mk1 |
| data/exception_armorer/data/attachments/extended_soul_capacity_3_data.json | ea78b07efa84 | 保留武器依赖 ← flame_thrower_mk1 |
| data/exception_armorer/data/attachments/sound_mod_data.json | bac6a76645c4 | 保留武器依赖 ← breakthrough_mk1 |
| data/exception_armorer/data/guns/arc_maul_data.json | 4a57a487a977 | 保留武器依赖 ← arc_maul |
| data/exception_armorer/data/guns/blaze_force_greatsword_data.json | bb6e09cda1ce | 保留武器依赖 ← blaze_force_greatsword |
| data/exception_armorer/data/guns/breakthrough_mk1_data.json | f2c4faf4f63c | 保留武器依赖 ← breakthrough_mk1 |
| data/exception_armorer/data/guns/centumbrella_mk1_data.json | 6988ab8568a1 | 保留武器依赖 ← centumbrella_mk1 |
| data/exception_armorer/data/guns/composite_sword_mk1_data.json | 71aec03a4b55 | 保留武器依赖 ← composite_sword_mk1 |
| data/exception_armorer/data/guns/crescent_rose_data.json | 54ae03bb365d | 保留武器依赖 ← crescent_rose |
| data/exception_armorer/data/guns/cruncher_mk1_data.json | 635f155f41c6 | 保留武器依赖 ← cruncher_mk1 |
| data/exception_armorer/data/guns/flame_thrower_mk1_data.json | 11dadb5f46f5 | 保留武器依赖 ← flame_thrower_mk1 |
| data/exception_armorer/data/guns/galvanic_rifle_data.json | b2fd96c9b7b4 | 保留武器依赖 ← galvanic_rifle |
| data/exception_armorer/data/guns/jumonji_yari_mk1_data.json | 54a9a2133a8c | 保留武器依赖 ← jumonji_yari_mk1 |
| data/exception_armorer/data/guns/losat_mk1_data.json | c33e74bb7bd9 | 保留武器依赖 ← losat_mk1 |
| data/exception_armorer/data/guns/paired_transonic_blades_data.json | a815703f775e | 保留武器依赖 ← paired_transonic_blades |
| data/exception_armorer/data/guns/pump_shotgun_mk1_data.json | c01796222a01 | 保留武器依赖 ← pump_shotgun_mk1 |
| data/exception_armorer/data/guns/tactical_bow_data.json | aa4b52b2d4f8 | 保留武器依赖 ← tactical_bow |
| data/exception_armorer/data/guns/thermal_katana_mk1_data.json | c2313cc994ca | 保留武器依赖 ← thermal_katana_mk1 |
| data/exception_armorer/data/guns/twin_linked_hmg_data.json | 1729fea045fd | 保留武器依赖 ← twin_linked_hmg |
| data/exception_armorer/index/ammo/arrow.json | c3c94f121706 | 保留武器依赖 ← tactical_bow |
| data/exception_armorer/index/ammo/electrical_buckshot.json | 9052f997b116 | 保留武器依赖 ← pump_shotgun_mk1 |
| data/exception_armorer/index/ammo/fuel_tank.json | 737a1c9ce5dc | 保留武器依赖 ← flame_thrower_mk1 |
| data/exception_armorer/index/ammo/grenade_small.json | 261a0fa9bb01 | 保留武器依赖 ← breakthrough_mk1 |
| data/exception_armorer/index/ammo/hmg_ammo.json | 46deda66fd9b | 保留武器依赖 ← twin_linked_hmg |
| data/exception_armorer/index/ammo/rifle_bullet.json | 249f1a20499d | 保留武器依赖 ← galvanic_rifle |
| data/exception_armorer/index/ammo/rocket.json | 3d6cc461eb61 | 保留武器依赖 ← losat_mk1 |
| data/exception_armorer/index/attachments/extended_soul_capacity_1.json | fb84592b17a8 | 保留武器依赖 ← flame_thrower_mk1 |
| data/exception_armorer/index/attachments/extended_soul_capacity_2.json | 40c05bdbf551 | 保留武器依赖 ← flame_thrower_mk1 |
| data/exception_armorer/index/attachments/extended_soul_capacity_3.json | 55f7ef2059ab | 保留武器依赖 ← flame_thrower_mk1 |
| data/exception_armorer/index/attachments/sound_mod.json | ef8caa098691 | 保留武器依赖 ← breakthrough_mk1 |
| data/exception_armorer/index/guns/arc_maul.json | b0ce34e00d88 | 保留武器依赖 ← arc_maul |
| data/exception_armorer/index/guns/blaze_force_greatsword.json | 26d6b67b1d50 | 保留武器依赖 ← blaze_force_greatsword |
| data/exception_armorer/index/guns/breakthrough_mk1.json | 33b603e65b04 | 保留武器依赖 ← breakthrough_mk1 |
| data/exception_armorer/index/guns/centumbrella_mk1.json | 7e88239c625e | 保留武器依赖 ← centumbrella_mk1 |
| data/exception_armorer/index/guns/composite_sword_mk1.json | 9300b020e234 | 保留武器依赖 ← composite_sword_mk1 |
| data/exception_armorer/index/guns/crescent_rose.json | 857eac1ae470 | 保留武器依赖 ← crescent_rose |
| data/exception_armorer/index/guns/cruncher_mk1.json | 1e6b657db8c8 | 保留武器依赖 ← cruncher_mk1 |
| data/exception_armorer/index/guns/flame_thrower_mk1.json | 89ed51a69753 | 保留武器依赖 ← flame_thrower_mk1 |
| data/exception_armorer/index/guns/galvanic_rifle.json | 34947b5c837b | 保留武器依赖 ← galvanic_rifle |
| data/exception_armorer/index/guns/jumonji_yari_mk1.json | 3ff724d3be6b | 保留武器依赖 ← jumonji_yari_mk1 |
| data/exception_armorer/index/guns/losat_mk1.json | 6a70a862070e | 保留武器依赖 ← losat_mk1 |
| data/exception_armorer/index/guns/paired_transonic_blades.json | 24831240014a | 保留武器依赖 ← paired_transonic_blades |
| data/exception_armorer/index/guns/pump_shotgun_mk1.json | 8910022f7468 | 保留武器依赖 ← pump_shotgun_mk1 |
| data/exception_armorer/index/guns/tactical_bow.json | fe8fa761a1f5 | 保留武器依赖 ← tactical_bow |
| data/exception_armorer/index/guns/thermal_katana_mk1.json | 24a043a837bb | 保留武器依赖 ← thermal_katana_mk1 |
| data/exception_armorer/index/guns/twin_linked_hmg.json | 4ffed20d39bb | 保留武器依赖 ← twin_linked_hmg |
| data/exception_armorer/recipes/ammo/arrow.json | 67aadcc23758 | 保留武器依赖 ← tactical_bow |
| data/exception_armorer/recipes/ammo/electrical_buckshot.json | ecb748381928 | 保留武器依赖 ← pump_shotgun_mk1 |
| data/exception_armorer/recipes/ammo/fuel_tank.json | 8a9321151c13 | 保留武器依赖 ← flame_thrower_mk1 |
| data/exception_armorer/recipes/ammo/grenade_small.json | 87ebd1580ecb | 保留武器依赖 ← breakthrough_mk1 |
| data/exception_armorer/recipes/ammo/hmg_ammo.json | 06062c1e3302 | 保留武器依赖 ← twin_linked_hmg |
| data/exception_armorer/recipes/ammo/rifle_bullet.json | 5c1bdd414339 | 保留武器依赖 ← galvanic_rifle |
| data/exception_armorer/recipes/ammo/rocket.json | deaf88c399cd | 保留武器依赖 ← losat_mk1 |
| data/exception_armorer/recipes/attachments/extended_soul_capacity_1.json | 74e57b9b7191 | 保留武器依赖 ← flame_thrower_mk1 |
| data/exception_armorer/recipes/attachments/extended_soul_capacity_2.json | 3de647ded47f | 保留武器依赖 ← flame_thrower_mk1 |
| data/exception_armorer/recipes/attachments/extended_soul_capacity_3.json | a2307d2533e8 | 保留武器依赖 ← flame_thrower_mk1 |
| data/exception_armorer/recipes/attachments/sound_mod.json | 9417b1d7fd07 | 保留武器依赖 ← breakthrough_mk1 |
| data/exception_armorer/recipes/gun/arc_maul.json | c1ad4a1dc3b6 | 保留武器依赖 ← arc_maul |
| data/exception_armorer/recipes/gun/blaze_force_greatsword.json | c596d34bad90 | 保留武器依赖 ← blaze_force_greatsword |
| data/exception_armorer/recipes/gun/breakthrough_mk1.json | 53c514c85ab7 | 保留武器依赖 ← breakthrough_mk1 |
| data/exception_armorer/recipes/gun/centrumbrella_mk1.json | 886b4e6c7b4d | 保留武器依赖 ← centumbrella_mk1 |
| data/exception_armorer/recipes/gun/composite_sword_mk1.json | a23159f9ad96 | 保留武器依赖 ← composite_sword_mk1 |
| data/exception_armorer/recipes/gun/crescent_rose.json | 265ef37c993f | 保留武器依赖 ← crescent_rose |
| data/exception_armorer/recipes/gun/cruncher_mk1.json | 57c9849d9edb | 保留武器依赖 ← cruncher_mk1 |
| data/exception_armorer/recipes/gun/flame_thrower_mk1.json | ef5d7524a148 | 保留武器依赖 ← flame_thrower_mk1 |
| data/exception_armorer/recipes/gun/galvanic_rifle.json | d14e0138bc06 | 保留武器依赖 ← galvanic_rifle |
| data/exception_armorer/recipes/gun/jumonji_yari_mk1.json | bb30bc09866d | 保留武器依赖 ← jumonji_yari_mk1 |
| data/exception_armorer/recipes/gun/losat_mk1.json | 69088a511cf4 | 保留武器依赖 ← losat_mk1 |
| data/exception_armorer/recipes/gun/paired_transonic_blades.json | bc2018b36832 | 保留武器依赖 ← paired_transonic_blades |
| data/exception_armorer/recipes/gun/pump_shotgun_mk1.json | c7ad4d8d9e41 | 保留武器依赖 ← pump_shotgun_mk1 |
| data/exception_armorer/recipes/gun/tactical_bow.json | b60845bc9d82 | 保留武器依赖 ← tactical_bow |
| data/exception_armorer/recipes/gun/thermal_katana_mk1.json | ccddaa286d8c | 保留武器依赖 ← thermal_katana_mk1 |
| data/exception_armorer/recipes/gun/twin_linked_hmg.json | 3282b1f9b51c | 保留武器依赖 ← twin_linked_hmg |
| data/exception_armorer/scripts/arc_maul_logic.lua | c0494a383390 | 保留武器依赖 ← arc_maul |
| data/exception_armorer/scripts/blaze_force_greatsword_logic.lua | d1d6f482bba3 | 保留武器依赖 ← blaze_force_greatsword |
| data/exception_armorer/scripts/breakthrough_logic.lua | 4a80476c1919 | 保留武器依赖 ← breakthrough_mk1 |
| data/exception_armorer/scripts/centumbrella_mk1_logic.lua | 1d5a2400eecf | 保留武器依赖 ← centumbrella_mk1 |
| data/exception_armorer/scripts/composite_sword_mk1_logic.lua | ccfad0362f7d | 保留武器依赖 ← composite_sword_mk1 |
| data/exception_armorer/scripts/crescent_rose_logic.lua | 5cf8e4850a5b | 保留武器依赖 ← crescent_rose |
| data/exception_armorer/scripts/cruncher_mk1_logic.lua | a9d308a3f88c | 保留武器依赖 ← cruncher_mk1 |
| data/exception_armorer/scripts/flame_thrower_mk1_logic.lua | 40fb2912bcad | 保留武器依赖 ← flame_thrower_mk1 |
| data/exception_armorer/scripts/galvanic_rifle_logic.lua | 2625425c1971 | 保留武器依赖 ← galvanic_rifle |
| data/exception_armorer/scripts/jumonji_yari_mk1_logic.lua | 6c8f43f162dd | 保留武器依赖 ← jumonji_yari_mk1 |
| data/exception_armorer/scripts/losat_mk1_logic.lua | ddc446a5e1a2 | 保留武器依赖 ← losat_mk1 |
| data/exception_armorer/scripts/paired_transonic_blades_logic.lua | 769698effc76 | 保留武器依赖 ← paired_transonic_blades |
| data/exception_armorer/scripts/pump_shotgun_mk1_logic.lua | 20f7a21c785e | 保留武器依赖 ← pump_shotgun_mk1 |
| data/exception_armorer/scripts/tactical_bow_logic.lua | b82c32122ca2 | 保留武器依赖 ← tactical_bow |
| data/exception_armorer/scripts/thermal_katana_mk1_logic.lua | 6b5b4314bfd6 | 保留武器依赖 ← thermal_katana_mk1 |
| data/exception_armorer/scripts/twin_linked_hmg_logic.lua | c5c3fe9de3b6 | 保留武器依赖 ← twin_linked_hmg |
| data/exception_armorer/tacz_tags/attachments/allow_attachments/arc_maul.json | 7dc31cb6fbe9 | 保留武器依赖 ← arc_maul |
| data/exception_armorer/tacz_tags/attachments/allow_attachments/blaze_force_greatsword.json | 7dc31cb6fbe9 | 保留武器依赖 ← blaze_force_greatsword |
| data/exception_armorer/tacz_tags/attachments/allow_attachments/breakthrough_mk1.json | c6af9e840e53 | 保留武器依赖 ← breakthrough_mk1 |
| data/exception_armorer/tacz_tags/attachments/allow_attachments/composite_sword_mk1.json | 17b8dc882a69 | 保留武器依赖 ← composite_sword_mk1 |
| data/exception_armorer/tacz_tags/attachments/allow_attachments/cruncher_mk1.json | 7dc31cb6fbe9 | 保留武器依赖 ← cruncher_mk1 |
| data/exception_armorer/tacz_tags/attachments/allow_attachments/flame_thrower_mk1.json | b15a52427dc5 | 保留武器依赖 ← flame_thrower_mk1 |
| data/exception_armorer/tacz_tags/attachments/allow_attachments/galvanic_rifle.json | 3ce4703c0f8e | 保留武器依赖 ← galvanic_rifle |
| data/exception_armorer/tacz_tags/attachments/allow_attachments/jumonji_yari_mk1.json | cf5261ccd485 | 保留武器依赖 ← jumonji_yari_mk1 |
| data/exception_armorer/tacz_tags/attachments/allow_attachments/paired_transonic_blades.json | 7dc31cb6fbe9 | 保留武器依赖 ← paired_transonic_blades |
| data/exception_armorer/tacz_tags/attachments/allow_attachments/pump_shotgun_mk1.json | 6676dd736f50 | 保留武器依赖 ← pump_shotgun_mk1 |
| data/exception_armorer/tacz_tags/attachments/allow_attachments/tactical_bow.json | 11d6a25dc86a | 保留武器依赖 ← tactical_bow |
| data/exception_armorer/tacz_tags/attachments/allow_attachments/thermal_katana_mk1.json | 5427bb292d4c | 保留武器依赖 ← thermal_katana_mk1 |
| data/exception_armorer/tacz_tags/attachments/allow_attachments/twin_linked_hmg.json | 3ce4703c0f8e | 保留武器依赖 ← twin_linked_hmg |
| data/exception_armorer/tacz_tags/attachments/extended_soul_capacity.json | afe975df4039 | 保留武器依赖 ← flame_thrower_mk1 |

### 仅排除（19 个文件）

| 文件 | SHA-256 前 12 | 引用/说明 |
| --- | --- | --- |
| assets/exception_armorer/animations/relic_blade_mk1.animation.json | 4150af3c80fc | 命名命中已排除武器 ID，当前包残留 |
| assets/exception_armorer/tacz_sounds/bolt_pistol_mk1/inspect_raise.ogg | de08943cfe4d | 命名命中已排除武器 ID，当前包残留 |
| assets/exception_armorer/tacz_sounds/relic_blade_mk1/attack_charged_1.ogg | 230a74dc2cf5 | 命名命中已排除武器 ID，当前包残留 |
| assets/exception_armorer/tacz_sounds/relic_blade_mk1/attack_charged_2.ogg | e2339eaf3a98 | 命名命中已排除武器 ID，当前包残留 |
| assets/exception_armorer/tacz_sounds/relic_blade_mk1/attack_charged_3.ogg | 09bd9e72bc88 | 命名命中已排除武器 ID，当前包残留 |
| assets/exception_armorer/tacz_sounds/relic_blade_mk1/charge.ogg | 460e57958b71 | 命名命中已排除武器 ID，当前包残留 |
| assets/exception_armorer/tacz_sounds/relic_blade_mk1/charge_exit.ogg | dd5ebf2f75c5 | 命名命中已排除武器 ID，当前包残留 |
| assets/exception_armorer/tacz_sounds/relic_blade_mk1/charged_loop_1.ogg | 8a062205d887 | 命名命中已排除武器 ID，当前包残留 |
| assets/exception_armorer/tacz_sounds/relic_blade_mk1/charged_loop_2.ogg | 26ffe9bfcc8d | 命名命中已排除武器 ID，当前包残留 |
| assets/exception_armorer/tacz_sounds/relic_blade_mk1/cooling_1.ogg | 4a369be2ba33 | 命名命中已排除武器 ID，当前包残留 |
| assets/exception_armorer/tacz_sounds/relic_blade_mk1/cooling_2.ogg | 260bf39746fa | 命名命中已排除武器 ID，当前包残留 |
| assets/exception_armorer/tacz_sounds/relic_blade_mk1/draw.ogg | 7b68f7dc1e81 | 命名命中已排除武器 ID，当前包残留 |
| assets/exception_armorer/tacz_sounds/relic_blade_mk1/inspect_end.ogg | d1b9ccf4b264 | 命名命中已排除武器 ID，当前包残留 |
| assets/exception_armorer/tacz_sounds/relic_blade_mk1/inspect_intro.ogg | ebeb8d0b4156 | 命名命中已排除武器 ID，当前包残留 |
| assets/exception_armorer/tacz_sounds/relic_blade_mk1/melee_light_1.ogg | acd19c79a702 | 命名命中已排除武器 ID，当前包残留 |
| assets/exception_armorer/tacz_sounds/relic_blade_mk1/melee_light_2.ogg | b44692b60c77 | 命名命中已排除武器 ID，当前包残留 |
| assets/exception_armorer/tacz_sounds/relic_blade_mk1/melee_light_3.ogg | 4767abe72382 | 命名命中已排除武器 ID，当前包残留 |
| assets/exception_armorer/tacz_sounds/relic_blade_mk1/melee_light_end.ogg | e36963076b82 | 命名命中已排除武器 ID，当前包残留 |
| assets/exception_armorer/tacz_sounds/relic_blade_mk1/run_end.ogg | 3334d30ef7d2 | 命名命中已排除武器 ID，当前包残留 |

### 共用（168 个文件）

| 文件 | SHA-256 前 12 | 引用/说明 |
| --- | --- | --- |
| assets/exception_armorer/display/ammo/core_centumbrella_display.json | fcf08e5321d6 | 被 5 把保留武器引用 ← arc_maul,blaze_force_greatsword,centumbrella_mk1,crescent_rose,paired_transonic_blades |
| assets/exception_armorer/display/ammo/melee_display.json | cfbacb13cfc0 | 被 4 把保留武器引用 ← composite_sword_mk1,cruncher_mk1,jumonji_yari_mk1,thermal_katana_mk1 |
| assets/exception_armorer/display/attachments/book_ap_2_display.json | 0667101fa7df | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| assets/exception_armorer/display/attachments/book_ap_display.json | 3c936c33371f | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| assets/exception_armorer/display/attachments/book_burn_display.json | de6e49f327de | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| assets/exception_armorer/display/attachments/book_cleave_2_display.json | be1238493c38 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| assets/exception_armorer/display/attachments/book_cleave_display.json | c80ec4699f7e | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| assets/exception_armorer/display/attachments/book_dmg_2_display.json | c37425b8e25b | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| assets/exception_armorer/display/attachments/book_dmg_display.json | 301f85271a98 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| assets/exception_armorer/display/attachments/book_fire_display.json | 2d4be62fe67c | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| assets/exception_armorer/display/attachments/book_knockback_display.json | d55a6cf87d77 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| assets/exception_armorer/display/attachments/book_speed_2_display.json | 9d1515f85bd7 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| assets/exception_armorer/display/attachments/book_speed_display.json | c860f0329372 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| assets/exception_armorer/display/attachments/book_zenith_display.json | 51155d4442c4 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| assets/exception_armorer/display/attachments/skill_book_1_display.json | c33c1d12eb1d | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| assets/exception_armorer/display/attachments/trinket_bullet_totem_display.json | 2bcefdf6b181 | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| assets/exception_armorer/display/attachments/trinket_explosive_reactive_armor_display.json | c0c5de68a20f | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| assets/exception_armorer/display/attachments/trinket_feather_display.json | a28840141e19 | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| assets/exception_armorer/display/attachments/trinket_gear_display.json | b8f96403ccad | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| assets/exception_armorer/display/attachments/trinket_gold_coin_display.json | 6a8e931e86ac | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| assets/exception_armorer/display/attachments/trinket_koei_display.json | b376c70a5b0a | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| assets/exception_armorer/display/attachments/trinket_ossuary_charm_display.json | 67c5d52e1859 | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| assets/exception_armorer/display/attachments/trinket_rossette_inquisitorius_display.json | f2b0b5536a9d | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| assets/exception_armorer/display/attachments/trinket_saint_skull_display.json | b5584372fe10 | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| assets/exception_armorer/display/attachments/trinket_templum_keys_display.json | e9c927fe721f | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| assets/exception_armorer/display/blocks/weapon_workbench_display.json | 055812712d16 | 包级公共资源 |
| assets/exception_armorer/geo_models/attachment/trinket_bullet_totem_geo.json | 61b8a96c203a | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| assets/exception_armorer/geo_models/attachment/trinket_explosive_reactive_armor_geo.json | d21073b8d12b | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| assets/exception_armorer/geo_models/attachment/trinket_feather_geo.json | 6ff06d3d6e6e | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| assets/exception_armorer/geo_models/attachment/trinket_gear_geo.json | 58d9124f1bd9 | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| assets/exception_armorer/geo_models/attachment/trinket_gold_coin_geo.json | 86f49dd2745e | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| assets/exception_armorer/geo_models/attachment/trinket_koei_geo.json | 55bb7e92b678 | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| assets/exception_armorer/geo_models/attachment/trinket_ossuary_charm_geo.json | d31b27c7e28e | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| assets/exception_armorer/geo_models/attachment/trinket_rossette_inquisitorius_geo.json | ddf3f8c1f1e2 | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| assets/exception_armorer/geo_models/attachment/trinket_saint_skull_geo.json | 5f9b11525240 | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| assets/exception_armorer/geo_models/attachment/trinket_templum_keys_geo.json | b43ef21ef6b8 | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| assets/exception_armorer/geo_models/block/weapon_workbench.json | f3596aa5ccfc | 包级公共资源 |
| assets/exception_armorer/gunpack_info.json | 557c438da00e | 包级公共资源 |
| assets/exception_armorer/lang/en_us.json | e0d3a5e46620 | 包级公共资源 |
| assets/exception_armorer/lang/zh_cn.json | 14c5d3709a11 | 包级公共资源 |
| assets/exception_armorer/tacz_sounds/misc/blade_kill.ogg | 1a3267912340 | 被 5 把保留武器引用 ← centumbrella_mk1,composite_sword_mk1,crescent_rose,jumonji_yari_mk1,thermal_katana_mk1 |
| assets/exception_armorer/tacz_sounds/misc/book_off.ogg | 223cf9a66594 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| assets/exception_armorer/tacz_sounds/misc/book_on.ogg | c78aaa0ffa93 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| assets/exception_armorer/tacz_sounds/misc/dry_fire.ogg | 5fbd592a79ba | 被 2 把保留武器引用 ← pump_shotgun_mk1,twin_linked_hmg |
| assets/exception_armorer/tacz_sounds/misc/trinket_off.ogg | 49af51c4c1ab | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| assets/exception_armorer/tacz_sounds/misc/trinket_on.ogg | 0ae43ad7d04e | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| assets/exception_armorer/textures/ammo/slot/core_centumbrella.png | e9bf84ce250f | 被 5 把保留武器引用 ← arc_maul,blaze_force_greatsword,centumbrella_mk1,crescent_rose,paired_transonic_blades |
| assets/exception_armorer/textures/ammo/slot/melee.png | db9187037580 | 被 4 把保留武器引用 ← composite_sword_mk1,cruncher_mk1,jumonji_yari_mk1,thermal_katana_mk1 |
| assets/exception_armorer/textures/attachment/slot/book_ap.png | 47097c2de4c7 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| assets/exception_armorer/textures/attachment/slot/book_ap_2.png | 65288fa879aa | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| assets/exception_armorer/textures/attachment/slot/book_burn.png | 9010c6473e1a | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| assets/exception_armorer/textures/attachment/slot/book_cleave.png | 54ac4f4763dc | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| assets/exception_armorer/textures/attachment/slot/book_cleave_2.png | 1b11c20776be | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| assets/exception_armorer/textures/attachment/slot/book_dmg.png | 722a2428c597 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| assets/exception_armorer/textures/attachment/slot/book_dmg_2.png | ec1ae6476879 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| assets/exception_armorer/textures/attachment/slot/book_fire.png | f317953ee515 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| assets/exception_armorer/textures/attachment/slot/book_knockback.png | 70f54babff90 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| assets/exception_armorer/textures/attachment/slot/book_speed.png | 08dae4e1b4b1 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| assets/exception_armorer/textures/attachment/slot/book_speed_2.png | 67f7d6ac32fe | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| assets/exception_armorer/textures/attachment/slot/book_zenith.png | b8e5e32daeb1 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| assets/exception_armorer/textures/attachment/slot/skill_book_1.png | 687b2209a7aa | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| assets/exception_armorer/textures/attachment/slot/trinket_bullet_totem.png | f1e45756fcca | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| assets/exception_armorer/textures/attachment/slot/trinket_explosive_reactive_armor.png | 3431f90b0a6a | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| assets/exception_armorer/textures/attachment/slot/trinket_feather.png | a11d56baac03 | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| assets/exception_armorer/textures/attachment/slot/trinket_gear.png | 19b7da0bfe70 | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| assets/exception_armorer/textures/attachment/slot/trinket_gold_coin.png | f2d09b49f2e0 | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| assets/exception_armorer/textures/attachment/slot/trinket_koei.png | 29d84d2e57a5 | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| assets/exception_armorer/textures/attachment/slot/trinket_ossuary_charm.png | d70362bffc1a | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| assets/exception_armorer/textures/attachment/slot/trinket_rossette_inquisitorius.png | 35aff3be2d09 | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| assets/exception_armorer/textures/attachment/slot/trinket_saint_skull.png | 27e83afbcf51 | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| assets/exception_armorer/textures/attachment/slot/trinket_templum_keys.png | df9072222b99 | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| assets/exception_armorer/textures/attachment/uv/trinket_bullet_totem.png | 154eef937030 | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| assets/exception_armorer/textures/attachment/uv/trinket_explosive_reactive_armor.png | 211faaa6f5f0 | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| assets/exception_armorer/textures/attachment/uv/trinket_feather.png | 3c949f4a9d58 | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| assets/exception_armorer/textures/attachment/uv/trinket_gear.png | 1af0c6332fbd | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| assets/exception_armorer/textures/attachment/uv/trinket_gold_coin.png | efe302412b58 | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| assets/exception_armorer/textures/attachment/uv/trinket_koei.png | 435addbaf178 | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| assets/exception_armorer/textures/attachment/uv/trinket_ossuary_charm.png | 79acdf0b95f9 | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| assets/exception_armorer/textures/attachment/uv/trinket_rossette_inquisitorius.png | 08de96100652 | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| assets/exception_armorer/textures/attachment/uv/trinket_saint_skull.png | 3d3cbf2ab39a | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| assets/exception_armorer/textures/attachment/uv/trinket_templum_keys.png | b58f8a6a6181 | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| assets/exception_armorer/textures/block/uv/weapon_workbench.png | 8080834f8b9c | 包级公共资源 |
| compat_1_21_1/data/exception_armorer/recipe/ammo/core_centumbrella.json | 89531e8797cf | 被 5 把保留武器引用 ← arc_maul,blaze_force_greatsword,centumbrella_mk1,crescent_rose,paired_transonic_blades |
| compat_1_21_1/data/exception_armorer/recipe/ammo/melee.json | 1cce1422e529 | 被 4 把保留武器引用 ← composite_sword_mk1,cruncher_mk1,jumonji_yari_mk1,thermal_katana_mk1 |
| compat_1_21_1/data/exception_armorer/recipe/attachments/book_ap.json | 6dea431129ef | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| compat_1_21_1/data/exception_armorer/recipe/attachments/book_ap_2.json | c93449c12f7d | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| compat_1_21_1/data/exception_armorer/recipe/attachments/book_burn.json | fd08d120ed2c | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| compat_1_21_1/data/exception_armorer/recipe/attachments/book_cleave.json | 746c5d102439 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| compat_1_21_1/data/exception_armorer/recipe/attachments/book_cleave_2.json | ca7376e57142 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| compat_1_21_1/data/exception_armorer/recipe/attachments/book_dmg.json | b97f25b889b6 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| compat_1_21_1/data/exception_armorer/recipe/attachments/book_dmg_2.json | ce9e15c8f7e9 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| compat_1_21_1/data/exception_armorer/recipe/attachments/book_fire.json | b1d07778b2e9 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| compat_1_21_1/data/exception_armorer/recipe/attachments/book_knockback.json | 970947eaf9c8 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| compat_1_21_1/data/exception_armorer/recipe/attachments/book_speed.json | d653d4ceb725 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| compat_1_21_1/data/exception_armorer/recipe/attachments/book_speed_2.json | f3c15da83ac1 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| compat_1_21_1/data/exception_armorer/recipe/attachments/book_zenith.json | 9556b6828a64 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| compat_1_21_1/data/exception_armorer/recipe/attachments/skill_book_1.json | 48fb0980ce76 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| data/exception_armorer/data/attachments/book_ap_2_data.json | 0c0057f549d4 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| data/exception_armorer/data/attachments/book_ap_data.json | a77c01c73a5d | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| data/exception_armorer/data/attachments/book_burn_data.json | 898cb1207c2b | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| data/exception_armorer/data/attachments/book_cleave_2_data.json | 8f5424d565b5 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| data/exception_armorer/data/attachments/book_cleave_data.json | fdf33c77a031 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| data/exception_armorer/data/attachments/book_dmg_2_data.json | cd7b3c827578 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| data/exception_armorer/data/attachments/book_dmg_data.json | c292ef7fa2e5 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| data/exception_armorer/data/attachments/book_fire_data.json | 9261cce4a07c | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| data/exception_armorer/data/attachments/book_knockback_data.json | 3ed71e51f78d | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| data/exception_armorer/data/attachments/book_speed_2_data.json | dec45cfbb60d | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| data/exception_armorer/data/attachments/book_speed_data.json | fb63d8c270b0 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| data/exception_armorer/data/attachments/book_zenith_data.json | 3e53e4cfe51c | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| data/exception_armorer/data/attachments/skill_book_1_data.json | ccd56b4065fd | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| data/exception_armorer/data/attachments/trinket_bullet_totem_data.json | c292ef7fa2e5 | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| data/exception_armorer/data/attachments/trinket_explosive_reactive_armor_data.json | 58dbc801fc3f | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| data/exception_armorer/data/attachments/trinket_feather_data.json | 1246a3f2ed0c | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| data/exception_armorer/data/attachments/trinket_gear_data.json | 58dbc801fc3f | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| data/exception_armorer/data/attachments/trinket_gold_coin_data.json | 68f0aa7e26a9 | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| data/exception_armorer/data/attachments/trinket_koei_data.json | a45337777623 | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| data/exception_armorer/data/attachments/trinket_ossuary_charm_data.json | a45337777623 | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| data/exception_armorer/data/attachments/trinket_rossette_inquisitorius_data.json | a45337777623 | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| data/exception_armorer/data/attachments/trinket_saint_skull_data.json | 58dbc801fc3f | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| data/exception_armorer/data/attachments/trinket_templum_keys_data.json | 58dbc801fc3f | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| data/exception_armorer/data/blocks/weapon_workbench.json | b623ccb8aca9 | 包级公共资源 |
| data/exception_armorer/index/ammo/core_centumbrella.json | 49a1dd24a45c | 被 5 把保留武器引用 ← arc_maul,blaze_force_greatsword,centumbrella_mk1,crescent_rose,paired_transonic_blades |
| data/exception_armorer/index/ammo/melee.json | 58948358f8ec | 被 4 把保留武器引用 ← composite_sword_mk1,cruncher_mk1,jumonji_yari_mk1,thermal_katana_mk1 |
| data/exception_armorer/index/attachments/book_ap.json | 157304bdf1f4 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| data/exception_armorer/index/attachments/book_ap_2.json | 270db762b721 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| data/exception_armorer/index/attachments/book_burn.json | fcbed4502790 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| data/exception_armorer/index/attachments/book_cleave.json | 19532ad4ab8d | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| data/exception_armorer/index/attachments/book_cleave_2.json | 4d736cc0d5e5 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| data/exception_armorer/index/attachments/book_dmg.json | c041b63f1139 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| data/exception_armorer/index/attachments/book_dmg_2.json | c0daead4fdfb | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| data/exception_armorer/index/attachments/book_fire.json | 4e2580f46cc2 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| data/exception_armorer/index/attachments/book_knockback.json | 17eb630e87ad | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| data/exception_armorer/index/attachments/book_speed.json | 937d0cb933b2 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| data/exception_armorer/index/attachments/book_speed_2.json | 82000bbdcb60 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| data/exception_armorer/index/attachments/book_zenith.json | 18bf7ef0c994 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| data/exception_armorer/index/attachments/skill_book_1.json | 1c19020d28cb | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| data/exception_armorer/index/attachments/trinket_bullet_totem.json | d81126f06103 | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| data/exception_armorer/index/attachments/trinket_explosive_reactive_armor.json | 8736c7c38b40 | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| data/exception_armorer/index/attachments/trinket_feather.json | 633873eb4dc7 | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| data/exception_armorer/index/attachments/trinket_gear.json | 5e7077a2c504 | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| data/exception_armorer/index/attachments/trinket_gold_coin.json | 4fbea82472e3 | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| data/exception_armorer/index/attachments/trinket_koei.json | adf18ebdface | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| data/exception_armorer/index/attachments/trinket_ossuary_charm.json | 2b7b141ce0d1 | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| data/exception_armorer/index/attachments/trinket_rossette_inquisitorius.json | 81490e2279fb | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| data/exception_armorer/index/attachments/trinket_saint_skull.json | d319c23582f9 | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| data/exception_armorer/index/attachments/trinket_templum_keys.json | ef6f5281e931 | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| data/exception_armorer/index/blocks/weapon_workbench.json | c2f5100f6edb | 包级公共资源 |
| data/exception_armorer/recipe_filters/default.json | ed64fc0b0469 | 包级公共资源 |
| data/exception_armorer/recipes/ammo/core_centumbrella.json | 29c89ad6302d | 被 5 把保留武器引用 ← arc_maul,blaze_force_greatsword,centumbrella_mk1,crescent_rose,paired_transonic_blades |
| data/exception_armorer/recipes/ammo/melee.json | 63620389bf67 | 被 4 把保留武器引用 ← composite_sword_mk1,cruncher_mk1,jumonji_yari_mk1,thermal_katana_mk1 |
| data/exception_armorer/recipes/attachments/book_ap.json | cf43e74d00df | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| data/exception_armorer/recipes/attachments/book_ap_2.json | a1ee21efa2fd | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| data/exception_armorer/recipes/attachments/book_burn.json | 1dcee882642d | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| data/exception_armorer/recipes/attachments/book_cleave.json | 78b485a9ef1e | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| data/exception_armorer/recipes/attachments/book_cleave_2.json | 72b8d9111751 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| data/exception_armorer/recipes/attachments/book_dmg.json | 22a731ba8f65 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| data/exception_armorer/recipes/attachments/book_dmg_2.json | 56c403a37341 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| data/exception_armorer/recipes/attachments/book_fire.json | 790d857803d0 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| data/exception_armorer/recipes/attachments/book_knockback.json | b02dcc01479b | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| data/exception_armorer/recipes/attachments/book_speed.json | c7c2bf22f44a | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| data/exception_armorer/recipes/attachments/book_speed_2.json | c4b38efb371d | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| data/exception_armorer/recipes/attachments/book_zenith.json | c44167b3da42 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| data/exception_armorer/recipes/attachments/skill_book_1.json | 6e5206522253 | 被 12 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,centumbrella_mk1,composite_sword_mk1,cruncher_mk1,flame_thrower_mk1,jumonji_yari_mk1,paired_transonic_blades,pump_shotgun_mk1,tactical_bow,thermal_katana_mk1 |
| data/exception_armorer/tacz_tags/attachments/melee_book.json | d32413bf8a9c | 被 6 把保留武器引用 ← arc_maul,blaze_force_greatsword,composite_sword_mk1,cruncher_mk1,jumonji_yari_mk1,paired_transonic_blades |
| data/exception_armorer/tacz_tags/attachments/range_book.json | adbbf4f51cf8 | 被 4 把保留武器引用 ← breakthrough_mk1,flame_thrower_mk1,pump_shotgun_mk1,tactical_bow |
| data/exception_armorer/tacz_tags/attachments/trinket.json | 8a2549ced721 | 被 8 把保留武器引用 ← arc_maul,blaze_force_greatsword,breakthrough_mk1,cruncher_mk1,flame_thrower_mk1,galvanic_rifle,paired_transonic_blades,twin_linked_hmg |
| data/tacz/recipe_filters/default.json | 4cf8210e025f | 包级公共资源 |
| gunpack.meta.json | 27fbb2934656 | 包级公共资源 |

### 未解析（62 个文件）

| 文件 | SHA-256 前 12 | 引用/说明 |
| --- | --- | --- |
| assets/exception_armorer/display/attachments/scope_small_infantry_laser_sight_display.json | 63084f6ac03f | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/geo_models/attachment/scope_small_infantry_laser_sight_geo.json | 9014cdcebf0e | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/geo_models/shell/grenade_small_shell.json | b628279e4a72 | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/geo_models/shell/hmg_ammo_shell.json | 0eb8471f5f25 | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/geo_models/shell/rifle_bullet_shell.json | bc55aebaa298 | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/particle_definitions/fire.particle.json | f55f855a093a | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/particle_definitions/smoke.particle.json | 43e570e93a16 | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/tacz_sounds/arc_maul/arc_loop_1.ogg | 174c654d5f4a | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/tacz_sounds/arc_maul/arc_loop_2.ogg | 92ba8211f0a8 | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/tacz_sounds/arc_maul/arc_loop_3.ogg | efd77a2cafc5 | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/tacz_sounds/arc_maul/arc_loop_4.ogg | 8e0ae64d44d1 | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/tacz_sounds/centumbrella_mk1/draw_spear_cloth_2.ogg | 5cfd3be57bdb | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/tacz_sounds/centumbrella_mk1/silk_wave_1.ogg | eb7f7e4d538c | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/tacz_sounds/centumbrella_mk1/silk_wave_2.ogg | 8e0059cb2992 | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/tacz_sounds/centumbrella_mk1/silk_wave_3.ogg | f9c9d1afd304 | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/tacz_sounds/centumbrella_mk1/silk_wave_4.ogg | 414be4451489 | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/tacz_sounds/crescent_rose/melee_blade_end_2.ogg | d26d1926b3bb | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/tacz_sounds/jumonji_yari_mk1/melee_heavy_move_3.ogg | fa689eef1dd1 | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/tacz_sounds/jumonji_yari_mk1/melee_heavy_move_4.ogg | ed26e4ff3178 | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/tacz_sounds/jumonji_yari_mk1/melee_heavy_swing_bkup.ogg | c8a71ae1a1e9 | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/tacz_sounds/losat_mk1/rpg_shoot.ogg | 0587f0fb6625 | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/tacz_sounds/misc/saw_kill.ogg | 31bb7d0b56a2 | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/tacz_sounds/misc/scope_off.ogg | 8511951a5db9 | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/tacz_sounds/misc/scope_on.ogg | aa5009174919 | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/tacz_sounds/misc/small_knife_hit.ogg | fc635f1c1e43 | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/tacz_sounds/misc/staff_hit.ogg | b058d3da5e0a | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/tacz_sounds/thermal_katana_mk1/inspect_wo1.ogg | dc7a1638042f | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/textures/attachment/slot/scope_small_infantry_laser_sight.png | 3e47db827ae9 | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/textures/attachment/uv/scope_small_infantry_laser_sight.png | affdf516d0b2 | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/textures/attachment/uv/trinket_bullet_totem_s.png | 1dde164a8957 | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/textures/attachment/uv/trinket_explosive_reactive_armor_s.png | ab8944d69710 | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/textures/attachment/uv/trinket_feather_s.png | 07f3329f385f | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/textures/attachment/uv/trinket_gear_s.png | 5c6be437360a | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/textures/attachment/uv/trinket_gold_coin_s.png | 8d3a85c040c5 | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/textures/attachment/uv/trinket_koei_s.png | e7cc4f647fd1 | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/textures/attachment/uv/trinket_ossuary_charm_s.png | 0bf7dc9c2ba0 | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/textures/attachment/uv/trinket_rossette_inquisitorius_s.png | 1c3389172cfe | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/textures/attachment/uv/trinket_saint_skull_s.png | 4b076bc5018d | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/textures/attachment/uv/trinket_templum_keys_s.png | 054025177106 | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/textures/gun/lod/composite_sword_mk1_s.png | 548cf58c3c62 | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/textures/gun/lod/jumonji_yari_mk1_s.png | 66ad7f001c8c | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/textures/gun/lod/pump_shotgun_mk1_s.png | 08b322c539ce | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/textures/gun/uv/arc_maul_s.png | bad75c2695c1 | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/textures/gun/uv/centumbrella_mk1_s.png | 19b5642f8678 | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/textures/gun/uv/composite_sword_mk1_s.png | 548cf58c3c62 | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/textures/gun/uv/flame_thrower_mk1_s.png | 1df95af994cc | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/textures/gun/uv/jumonji_yari_mk1_s.png | 66ad7f001c8c | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/textures/gun/uv/pump_shotgun_mk1_s.png | 08b322c539ce | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/textures/gun/uv/tactical_bow_s.png | 7a9ac10e456a | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/textures/gun/uv/thermal_katana_mk1_s.png | 218f72fa85b1 | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/textures/misc/elec_flash.png | a0e1688415ff | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/textures/misc/pixel_flash.png | 909403ba36e4 | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/textures/shell/grenade_small_shell.png | 108388ea619b | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/textures/shell/hmg_ammo_shell.png | ee64e013f30b | 无静态引用/未解析（待原 50 项包核对） |
| assets/exception_armorer/textures/shell/rifle_bullet_shell.png | ee64e013f30b | 无静态引用/未解析（待原 50 项包核对） |
| compat_1_21_1/data/exception_armorer/data/blocks/weapon_workbench.json | f15bfd687b3f | 无静态引用/未解析（待原 50 项包核对） |
| compat_1_21_1/data/exception_armorer/recipe/attachments/scope_small_infantry_laser_sight.json | 518952aa2e8f | 无静态引用/未解析（待原 50 项包核对） |
| data/exception_armorer/data/attachments/scope_small_infantry_laser_sight_data.json | 44136fa355b3 | 无静态引用/未解析（待原 50 项包核对） |
| data/exception_armorer/index/attachments/scope_small_infantry_laser_sight.json | 0290a751483d | 无静态引用/未解析（待原 50 项包核对） |
| data/exception_armorer/recipes/attachments/scope_small_infantry_laser_sight.json | a087436d1638 | 无静态引用/未解析（待原 50 项包核对） |
| data/exception_armorer/tacz_tags/attachments/scope.json | 96560366a19f | 无静态引用/未解析（待原 50 项包核对） |
| data/exception_armorer/tacz_tags/attachments/staff_book.json | 7d42afd1d3a4 | 无静态引用/未解析（待原 50 项包核对） |

## 3. 排除 34 项状态

| 序 | 中文名 | 武器路径 | 当前包索引 | 当前包残留文件数 |
| ---: | --- | --- | --- | ---: |
| 1 | 阿卡特兰侦查激光枪 | accatran_xii | 已移除 | 0 |
| 3 | 电弧步枪 | arc_rifle | 已移除 | 0 |
| 4 | 竹竿 | bamboo_mk1 | 已移除 | 0 |
| 5 | 战斗剑 | battle_sword_mk1 | 已移除 | 0 |
| 6 | 虚空打击力场杖 | blast_staff_mk1 | 已移除 | 0 |
| 8 | 爆弹手枪 | bolt_pistol_mk1 | 已移除 | 1 |
| 10 | 突破（榴弹炮） | breakthrough_mk2 | 已移除 | 0 |
| 12 | 链锯 | chainsaw_mk1 | 已移除 | 0 |
| 16 | 仿制型 海豚99 | dolphin99_mk1 | 已移除 | 0 |
| 17 | 大小对刀 | double_blade_mk1 | 已移除 | 0 |
| 18 | 双持自动手枪 | dual_autopistols_mk1 | 已移除 | 0 |
| 21 | 黄金雨法杖 | golden_rain_staff_mk1 | 已移除 | 0 |
| 22 | 重型爆矢步枪 | heavy_bolt_rifle_mk1 | 已移除 | 0 |
| 23 | 狱火法杖 | inferno_staff_mk1 | 已移除 | 0 |
| 24 | 铁质厨刀 | iron_knife_mk1 | 已移除 | 0 |
| 26 | 战斗砍刀 | kastham_knife_mk1 | 已移除 | 0 |
| 27 | 击退者（霰弹） | kickback | 已移除 | 0 |
| 28 | 骑枪 | lance_mk1 | 已移除 | 0 |
| 30 | 机械神教动力剑 | mechanicus_power_sword | 已移除 | 0 |
| 31 | 多管热熔 | multi_melta_mk1 | 已移除 | 0 |
| 32 | 机械大斧 | omnissian_axe_mk1 | 已移除 | 0 |
| 34 | 磷光爆能手枪 | phosphor_blast_rifle | 已移除 | 0 |
| 36 | 圣物剑 | relic_blade_mk1 | 已移除 | 18 |
| 37 | 圣物剑 - 火葬之刃 | relic_blade_mk2 | 已移除 | 0 |
| 38 | 低吼者（榴弹） | rumbler | 已移除 | 0 |
| 39 | 链锯剑 | saw_sword_mk1 | 已移除 | 0 |
| 40 | 格斗防盾 与 单手斧 | shield_axe_mk1 | 已移除 | 0 |
| 41 | 双刀 | shivs_mk1 | 已移除 | 0 |
| 42 | 粉碎者自动手枪 | shredder_autopistol_mk1 | 已移除 | 0 |
| 43 | 战斗镰刀 | sickle_mk1 | 已移除 | 0 |
| 44 | 爆裂矛 | spear_mk1 | 已移除 | 0 |
| 45 | 神圣尖桩发射器 | stake_thrower_mk1 | 已移除 | 0 |
| 48 | 恶棍（独头弹） | thugshot | 已移除 | 0 |
| 50 | 雷霆锤 | war_hammer_mk1 | 已移除 | 0 |

## 4. 结论与未决

- 保留 16 把静态依赖：存在缺失，见 1.1
- 仅排除残留 19 个文件（按排除武器 ID 命名）；共用 168 个；未解析 62 个（需原 50 项包或实机验证）。
- 附件依赖取 tacz_tags/attachments/allow_attachments/<gun>.json 与 data 的 allow_attachment_types 并集；未见 allow 文件的枪按类型匹配，属保守口径。
- Lua 动态拼接/运行时引用、声音事件间接映射、排除项共享资源无法静态确认，已列为未解析。
- 未修改实例、未生成候选包、未复制付费资源正文。

