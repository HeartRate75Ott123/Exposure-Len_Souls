# DS-7 未决与异常清单

由 `scan.py` 自动生成；静态无法确认的条目一律在 CSV 中填 `待核`，不猜测。

| 分类 | 条数 | 说明 |
| --- | --- | --- |
| 合计 | 416 | 所有未决/异常记录 |
| armor_defense_map_unresolved | 15 | 防具材质防御值 Map 未静态还原 |
| armor_no_material_field | 103 | 防具构造体未引用 ArmorMaterial 静态字段 |
| armor_no_registration_lambda | 24 | 防具未在字节码中定位到注册 lambda |
| mod_attribute_partial | 160 | 模组武器仅部分属性可静态还原（伤害或攻速缺失） |
| mod_jar_version_fallback | 1 | weapons_master 指向的镜魂 JAR 版本与实例不一致，已按实例实际部署 JAR 解析 |
| mod_no_registration_lambda | 22 | 模组武器未在字节码中定位到物品注册 lambda（javap 静态未命中） |
| tacz_converted_mirror | 5 | tacz-converted 同名 zip 与 tacz/ 原包 SHA-256 相同（镜像副本，无差异） |
| tacz_lua_script | 86 | TaCZ 武器数据引用 Lua 脚本（正文未读取/未执行，数值为 JSON 静态面板，运行期可能被脚本改写） |

## armor_defense_map_unresolved（15）

防具材质防御值 Map 未静态还原

- `deeperdarker:resonarium_boots` — com.kyanite.deeperdarker.util.DDArmorMaterials.RESONARIUM
- `deeperdarker:resonarium_chestplate` — com.kyanite.deeperdarker.util.DDArmorMaterials.RESONARIUM
- `deeperdarker:resonarium_helmet` — com.kyanite.deeperdarker.util.DDArmorMaterials.RESONARIUM
- `deeperdarker:resonarium_leggings` — com.kyanite.deeperdarker.util.DDArmorMaterials.RESONARIUM
- `deeperdarker:warden_boots` — com.kyanite.deeperdarker.util.DDArmorMaterials.WARDEN
- `deeperdarker:warden_chestplate` — com.kyanite.deeperdarker.util.DDArmorMaterials.WARDEN
- `deeperdarker:warden_helmet` — com.kyanite.deeperdarker.util.DDArmorMaterials.WARDEN
- `deeperdarker:warden_leggings` — com.kyanite.deeperdarker.util.DDArmorMaterials.WARDEN
- `legendary_monsters:atmospheric_boots` — net.miauczel.legendary_monsters.item.custom.customArmor.ModArmorMaterials.CLOUDY
- `legendary_monsters:blastproof_helmet` — net.miauczel.legendary_monsters.item.custom.customArmor.ModArmorMaterials.BLASTPROOF
- `legendary_monsters:chorus_mask` — net.miauczel.legendary_monsters.item.custom.customArmor.ModArmorMaterials.CHORUS
- `legendary_monsters:fiery_boots` — net.miauczel.legendary_monsters.item.custom.customArmor.ModArmorMaterials.BURNT
- `legendary_monsters:mossy_chestplate` — net.miauczel.legendary_monsters.item.custom.customArmor.ModArmorMaterials.MOSSY
- `legendary_monsters:shulker_helmet` — net.miauczel.legendary_monsters.item.custom.customArmor.ModArmorMaterials.SHULKER
- `legendary_monsters:withered_ribcage` — net.miauczel.legendary_monsters.item.custom.customArmor.ModArmorMaterials.WITHER

## armor_no_material_field（103）

防具构造体未引用 ArmorMaterial 静态字段

- `artifacts:anglers_hat` — [奇异饰品] artifacts-neoforge-13.2.3.jar!artifacts.registry.ModItems.lambda$static$13
- `artifacts:cowboy_hat` — [奇异饰品] artifacts-neoforge-13.2.3.jar!artifacts.registry.ModItems.lambda$static$12
- `artifacts:novelty_drinking_hat` — [奇异饰品] artifacts-neoforge-13.2.3.jar!artifacts.registry.ModItems.lambda$static$7
- `artifacts:plastic_drinking_hat` — [奇异饰品] artifacts-neoforge-13.2.3.jar!artifacts.registry.ModItems.lambda$static$6
- `artifacts:rooted_boots` — [奇异饰品] artifacts-neoforge-13.2.3.jar!artifacts.registry.ModItems.lambda$static$49
- `artifacts:superstitious_hat` — [奇异饰品] artifacts-neoforge-13.2.3.jar!artifacts.registry.ModItems.lambda$static$11
- `artifacts:villager_hat` — [奇异饰品] artifacts-neoforge-13.2.3.jar!artifacts.registry.ModItems.lambda$static$10
- `block_factorys_bosses:dragon_bones_boots` — [首领崛起] block_factorys_bosses-2.1.2-neo-1.21.1.jar!net.unusual.block_factorys_bosses.item.DragonBonesItem$Boots.<init>
- `block_factorys_bosses:dragon_bones_chestplate` — [首领崛起] block_factorys_bosses-2.1.2-neo-1.21.1.jar!net.unusual.block_factorys_bosses.item.DragonBonesItem$Chestplate.<init>
- `block_factorys_bosses:dragon_bones_leggings` — [首领崛起] block_factorys_bosses-2.1.2-neo-1.21.1.jar!net.unusual.block_factorys_bosses.item.DragonBonesItem$Leggings.<init>
- `block_factorys_bosses:dragon_skull` — [首领崛起] block_factorys_bosses-2.1.2-neo-1.21.1.jar!net.unusual.block_factorys_bosses.block.DragonSkullBlock.<init>
- `block_factorys_bosses:knight_boots` — [首领崛起] block_factorys_bosses-2.1.2-neo-1.21.1.jar!net.unusual.block_factorys_bosses.item.KnightItem$Boots.<init>
- `block_factorys_bosses:knight_chestplate` — [首领崛起] block_factorys_bosses-2.1.2-neo-1.21.1.jar!net.unusual.block_factorys_bosses.item.KnightItem$Chestplate.<init>
- `block_factorys_bosses:knight_helmet` — [首领崛起] block_factorys_bosses-2.1.2-neo-1.21.1.jar!net.unusual.block_factorys_bosses.item.KnightItem$Helmet.<init>
- `block_factorys_bosses:knight_leggings` — [首领崛起] block_factorys_bosses-2.1.2-neo-1.21.1.jar!net.unusual.block_factorys_bosses.item.KnightItem$Leggings.<init>
- `cataclysm:bloom_stone_pauldrons` — [灾变] L_Ender's Cataclysm 1.21.1-3.33.jar!com.github.L_Ender.cataclysm.init.ModItems.lambda$static$204
- `cataclysm:bone_reptile_chestplate` — [灾变] L_Ender's Cataclysm 1.21.1-3.33.jar!com.github.L_Ender.cataclysm.init.ModItems.lambda$static$191
- `cataclysm:bone_reptile_helmet` — [灾变] L_Ender's Cataclysm 1.21.1-3.33.jar!com.github.L_Ender.cataclysm.init.ModItems.lambda$static$190
- `cataclysm:cursium_boots` — [灾变] L_Ender's Cataclysm 1.21.1-3.33.jar!com.github.L_Ender.cataclysm.init.ModItems.lambda$static$200
- `cataclysm:cursium_chestplate` — [灾变] L_Ender's Cataclysm 1.21.1-3.33.jar!com.github.L_Ender.cataclysm.init.ModItems.lambda$static$198
- `cataclysm:cursium_helmet` — [灾变] L_Ender's Cataclysm 1.21.1-3.33.jar!com.github.L_Ender.cataclysm.init.ModItems.lambda$static$197
- `cataclysm:cursium_leggings` — [灾变] L_Ender's Cataclysm 1.21.1-3.33.jar!com.github.L_Ender.cataclysm.init.ModItems.lambda$static$199
- `cataclysm:ignitium_boots` — [灾变] L_Ender's Cataclysm 1.21.1-3.33.jar!com.github.L_Ender.cataclysm.init.ModItems.lambda$static$196
- `cataclysm:ignitium_chestplate` — [灾变] L_Ender's Cataclysm 1.21.1-3.33.jar!com.github.L_Ender.cataclysm.init.ModItems.lambda$static$193
- `cataclysm:ignitium_elytra_chestplate` — [灾变] L_Ender's Cataclysm 1.21.1-3.33.jar!com.github.L_Ender.cataclysm.init.ModItems.lambda$static$194
- `cataclysm:ignitium_helmet` — [灾变] L_Ender's Cataclysm 1.21.1-3.33.jar!com.github.L_Ender.cataclysm.init.ModItems.lambda$static$192
- `cataclysm:ignitium_leggings` — [灾变] L_Ender's Cataclysm 1.21.1-3.33.jar!com.github.L_Ender.cataclysm.init.ModItems.lambda$static$195
- `cataclysm:sturdy_boots` — [灾变] L_Ender's Cataclysm 1.21.1-3.33.jar!com.github.L_Ender.cataclysm.init.ModItems.lambda$static$154
- `confluence:crystal_assassin_chestplate` — [汇流来世] ConfluenceOtherworld-1.2.15-1.21.1-NeoForge.jar!org.confluence.mod.common.init.item.ArmorItems.lambda$static$278
- `confluence:crystal_assassin_helmet` — [汇流来世] ConfluenceOtherworld-1.2.15-1.21.1-NeoForge.jar!org.confluence.mod.common.init.item.ArmorItems.lambda$static$277
- `confluence:crystal_assassin_leggings` — [汇流来世] ConfluenceOtherworld-1.2.15-1.21.1-NeoForge.jar!org.confluence.mod.common.init.item.ArmorItems.lambda$static$279
- `confluence:ninja_boots` — [汇流来世] ConfluenceOtherworld-1.2.15-1.21.1-NeoForge.jar!org.confluence.mod.common.init.item.ArmorItems.lambda$static$56
- `confluence:ninja_chestplate` — [汇流来世] ConfluenceOtherworld-1.2.15-1.21.1-NeoForge.jar!org.confluence.mod.common.init.item.ArmorItems.lambda$static$54
- `confluence:ninja_helmet` — [汇流来世] ConfluenceOtherworld-1.2.15-1.21.1-NeoForge.jar!org.confluence.mod.common.init.item.ArmorItems.lambda$static$53
- `confluence:ninja_leggings` — [汇流来世] ConfluenceOtherworld-1.2.15-1.21.1-NeoForge.jar!org.confluence.mod.common.init.item.ArmorItems.lambda$static$55
- `dwarfs_tyranny:dwarf_armor_boots` — DwarfsTyranny-1.0.9-1.21.1-NeoForge.jar!net.nyra.dwarfstyranny.item.DwarfArmorItem$Boots.<init>
- `dwarfs_tyranny:dwarf_armor_chestplate` — DwarfsTyranny-1.0.9-1.21.1-NeoForge.jar!net.nyra.dwarfstyranny.item.DwarfArmorItem$Chestplate.<init>
- `dwarfs_tyranny:dwarf_armor_helmet` — DwarfsTyranny-1.0.9-1.21.1-NeoForge.jar!net.nyra.dwarfstyranny.item.DwarfArmorItem$Helmet.<init>
- `dwarfs_tyranny:dwarf_armor_leggings` — DwarfsTyranny-1.0.9-1.21.1-NeoForge.jar!net.nyra.dwarfstyranny.item.DwarfArmorItem$Leggings.<init>
- `dwarfs_tyranny:dwarf_netherite_armor_boots` — DwarfsTyranny-1.0.9-1.21.1-NeoForge.jar!net.nyra.dwarfstyranny.item.DwarfNetheriteArmorItem$Boots.<init>
- `dwarfs_tyranny:dwarf_netherite_armor_chestplate` — DwarfsTyranny-1.0.9-1.21.1-NeoForge.jar!net.nyra.dwarfstyranny.item.DwarfNetheriteArmorItem$Chestplate.<init>
- `dwarfs_tyranny:dwarf_netherite_armor_helmet` — DwarfsTyranny-1.0.9-1.21.1-NeoForge.jar!net.nyra.dwarfstyranny.item.DwarfNetheriteArmorItem$Helmet.<init>
- `dwarfs_tyranny:dwarf_netherite_armor_leggings` — DwarfsTyranny-1.0.9-1.21.1-NeoForge.jar!net.nyra.dwarfstyranny.item.DwarfNetheriteArmorItem$Leggings.<init>
- `dwarfs_tyranny:mythril_armor_boots` — DwarfsTyranny-1.0.9-1.21.1-NeoForge.jar!net.nyra.dwarfstyranny.item.MythrilArmorItem$Boots.<init>
- `dwarfs_tyranny:mythril_armor_chestplate` — DwarfsTyranny-1.0.9-1.21.1-NeoForge.jar!net.nyra.dwarfstyranny.item.MythrilArmorItem$Chestplate.<init>
- `dwarfs_tyranny:mythril_armor_helmet` — DwarfsTyranny-1.0.9-1.21.1-NeoForge.jar!net.nyra.dwarfstyranny.item.MythrilArmorItem$Helmet.<init>
- `dwarfs_tyranny:mythril_armor_leggings` — DwarfsTyranny-1.0.9-1.21.1-NeoForge.jar!net.nyra.dwarfstyranny.item.MythrilArmorItem$Leggings.<init>
- `dwarfs_tyranny:rusty_dwarf_armor_boots` — DwarfsTyranny-1.0.9-1.21.1-NeoForge.jar!net.nyra.dwarfstyranny.item.RustyDwarfArmorItem$Boots.<init>
- `dwarfs_tyranny:rusty_dwarf_armor_chestplate` — DwarfsTyranny-1.0.9-1.21.1-NeoForge.jar!net.nyra.dwarfstyranny.item.RustyDwarfArmorItem$Chestplate.<init>
- `dwarfs_tyranny:rusty_dwarf_armor_helmet` — DwarfsTyranny-1.0.9-1.21.1-NeoForge.jar!net.nyra.dwarfstyranny.item.RustyDwarfArmorItem$Helmet.<init>
- `dwarfs_tyranny:rusty_dwarf_armor_leggings` — DwarfsTyranny-1.0.9-1.21.1-NeoForge.jar!net.nyra.dwarfstyranny.item.RustyDwarfArmorItem$Leggings.<init>
- `irons_artifice:cowboy_hat` — irons_artifice-1.21.1-1.2.0.jar!io.redspace.irons_artifice.item.CowboyHatItem.<init>
- `irons_artifice:tricorne` — irons_artifice-1.21.1-1.2.0.jar!io.redspace.irons_artifice.item.TricorneItem.<init>
- `kaleidoscope_cookery:straw_hat` — [森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar!com.github.ysbbbbbb.kaleidoscopecookery.init.ModItems.lambda$static$17
- `kaleidoscope_cookery:straw_hat_flower` — [森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar!com.github.ysbbbbbb.kaleidoscopecookery.init.ModItems.lambda$static$18
- `legendary_monsters:annihilator_boots` — [传奇怪物] legendary_monsters-2.2.4 MC 1.21.1.jar!net.miauczel.legendary_monsters.item.ModItems.lambda$static$123
- `legendary_monsters:annihilator_chestplate` — [传奇怪物] legendary_monsters-2.2.4 MC 1.21.1.jar!net.miauczel.legendary_monsters.item.ModItems.lambda$static$121
- `legendary_monsters:annihilator_helmet` — [传奇怪物] legendary_monsters-2.2.4 MC 1.21.1.jar!net.miauczel.legendary_monsters.item.ModItems.lambda$static$120
- `legendary_monsters:annihilator_leggings` — [传奇怪物] legendary_monsters-2.2.4 MC 1.21.1.jar!net.miauczel.legendary_monsters.item.ModItems.lambda$static$122
- `quark:forgotten_hat` — [玩法][夸克] Quark-4.1-481.jar!org.violetmoon.quark.content.mobs.client.model.ForgottenHatModel.createBodyLayer
- `radiation_zone_reborn:copper_filter_mask_helmet` — [辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar!net.mayoi.radiationzonereborn.item.CopperFilterMaskItem$Helmet.<init>
- `radiation_zone_reborn:dustorm_chestplate_chestplate` — [辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar!net.mayoi.radiationzonereborn.item.DustormChestplateItem$Chestplate.<init>
- `radiation_zone_reborn:giantrock_armor_boots` — [辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar!net.mayoi.radiationzonereborn.item.GiantrockArmorItem$Boots.<init>
- `radiation_zone_reborn:giantrock_armor_chestplate` — [辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar!net.mayoi.radiationzonereborn.item.GiantrockArmorItem$Chestplate.<init>
- `radiation_zone_reborn:giantrock_armor_helmet` — [辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar!net.mayoi.radiationzonereborn.item.GiantrockArmorItem$Helmet.<init>
- `radiation_zone_reborn:giantrock_armor_leggings` — [辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar!net.mayoi.radiationzonereborn.item.GiantrockArmorItem$Leggings.<init>
- `radiation_zone_reborn:giantrock_protective_helmet` — [辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar!net.mayoi.radiationzonereborn.item.GiantrockProtectiveItem$Helmet.<init>
- `radiation_zone_reborn:golden_filter_mask_helmet` — [辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar!net.mayoi.radiationzonereborn.item.GoldenFilterMaskItem$Helmet.<init>
- `radiation_zone_reborn:protective_boots` — [辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar!net.mayoi.radiationzonereborn.item.ProtectiveItem$Boots.<init>
- `radiation_zone_reborn:protective_chestplate` — [辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar!net.mayoi.radiationzonereborn.item.ProtectiveItem$Chestplate.<init>
- `radiation_zone_reborn:protective_helmet` — [辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar!net.mayoi.radiationzonereborn.item.ProtectiveItem$Helmet.<init>
- `radiation_zone_reborn:protective_leggings` — [辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar!net.mayoi.radiationzonereborn.item.ProtectiveItem$Leggings.<init>
- `radiation_zone_reborn:sedisilver_armor_boots` — [辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar!net.mayoi.radiationzonereborn.item.SedisilverArmorItem$Boots.<init>
- `radiation_zone_reborn:sedisilver_armor_chestplate` — [辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar!net.mayoi.radiationzonereborn.item.SedisilverArmorItem$Chestplate.<init>
- `radiation_zone_reborn:sedisilver_armor_helmet` — [辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar!net.mayoi.radiationzonereborn.item.SedisilverArmorItem$Helmet.<init>
- `radiation_zone_reborn:sedisilver_armor_leggings` — [辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar!net.mayoi.radiationzonereborn.item.SedisilverArmorItem$Leggings.<init>
- `radiation_zone_reborn:sedisilver_protective_helmet` — [辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar!net.mayoi.radiationzonereborn.item.SedisilverProtectiveItem$Helmet.<init>
- `radiation_zone_reborn:tyrant_skin_armor_boots` — [辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar!net.mayoi.radiationzonereborn.item.TyrantSkinArmorItem$Boots.<init>
- `radiation_zone_reborn:tyrant_skin_armor_chestplate` — [辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar!net.mayoi.radiationzonereborn.item.TyrantSkinArmorItem$Chestplate.<init>
- `radiation_zone_reborn:tyrant_skin_armor_helmet` — [辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar!net.mayoi.radiationzonereborn.item.TyrantSkinArmorItem$Helmet.<init>
- `radiation_zone_reborn:tyrant_skin_armor_leggings` — [辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar!net.mayoi.radiationzonereborn.item.TyrantSkinArmorItem$Leggings.<init>
- `radiation_zone_reborn:wastefur_armor_boots` — [辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar!net.mayoi.radiationzonereborn.item.WastefurArmorItem$Boots.<init>
- `radiation_zone_reborn:wastefur_armor_chestplate` — [辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar!net.mayoi.radiationzonereborn.item.WastefurArmorItem$Chestplate.<init>
- `radiation_zone_reborn:wastefur_armor_helmet` — [辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar!net.mayoi.radiationzonereborn.item.WastefurArmorItem$Helmet.<init>
- `radiation_zone_reborn:wastefur_armor_leggings` — [辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar!net.mayoi.radiationzonereborn.item.WastefurArmorItem$Leggings.<init>
- `simple_enhancement:netherite_diamond_boots` — simple_enhancement-1.1.11.jar!net.mcreator.simpleenhancement.item.NetheriteDiamondItem$Boots.<init>
- `simple_enhancement:netherite_diamond_chestplate` — simple_enhancement-1.1.11.jar!net.mcreator.simpleenhancement.item.NetheriteDiamondItem$Chestplate.<init>
- `simple_enhancement:netherite_diamond_helmet` — simple_enhancement-1.1.11.jar!net.mcreator.simpleenhancement.item.NetheriteDiamondItem$Helmet.<init>
- `simple_enhancement:netherite_diamond_leggings` — simple_enhancement-1.1.11.jar!net.mcreator.simpleenhancement.item.NetheriteDiamondItem$Leggings.<init>
- `the_sift:siftite_boots` — MielonsTheSift-2.0.8-1.21.1-NeoForge.jar!mielon.thesift.item.ModItems.lambda$static$11
- `the_sift:siftite_chestplate` — MielonsTheSift-2.0.8-1.21.1-NeoForge.jar!mielon.thesift.item.ModItems.lambda$static$9
- `the_sift:siftite_helmet` — MielonsTheSift-2.0.8-1.21.1-NeoForge.jar!mielon.thesift.item.ModItems.lambda$static$8
- `the_sift:siftite_leggings` — MielonsTheSift-2.0.8-1.21.1-NeoForge.jar!mielon.thesift.item.ModItems.lambda$static$10
- `thedecay:durasteel_boots` — [Blackey的Boss战] BlackeysBossBattle-1.7.2-1.21.1-NeoForge.jar!com.thedecay.registry.ModItems.lambda$static$50
- `thedecay:durasteel_leggings` — [Blackey的Boss战] BlackeysBossBattle-1.7.2-1.21.1-NeoForge.jar!com.thedecay.registry.ModItems.lambda$static$50
- `thedecay:nihilium_boots` — [Blackey的Boss战] BlackeysBossBattle-1.7.2-1.21.1-NeoForge.jar!com.thedecay.item.NihiliumUpgradeTemplate.create
- `thedecay:nihilium_leggings` — [Blackey的Boss战] BlackeysBossBattle-1.7.2-1.21.1-NeoForge.jar!com.thedecay.item.NihiliumUpgradeTemplate.create
- `twilightforest:travellers_belt` — [暮色森林] twilightforest-1.21.1-4.8.3345-universal.jar!twilightforest.init.TFItems.lambda$static$52
- `twilightforest:travellers_boots` — [暮色森林] twilightforest-1.21.1-4.8.3345-universal.jar!twilightforest.init.TFItems.lambda$static$53
- `twilightforest:travellers_gloves` — [暮色森林] twilightforest-1.21.1-4.8.3345-universal.jar!twilightforest.init.TFItems.lambda$static$50
- `twilightforest:travellers_goggles` — [暮色森林] twilightforest-1.21.1-4.8.3345-universal.jar!twilightforest.init.TFItems.lambda$static$48
- `twilightforest:travellers_vest` — [暮色森林] twilightforest-1.21.1-4.8.3345-universal.jar!twilightforest.init.TFItems.lambda$static$49
- `twilightforest:travellers_wings` — [暮色森林] twilightforest-1.21.1-4.8.3345-universal.jar!twilightforest.init.TFItems.lambda$static$51

## armor_no_registration_lambda（24）

防具未在字节码中定位到注册 lambda

- `l2complements:eternium_boots` — [莱特兰-扩充] l2complements-3.1.3.jar
- `l2complements:eternium_chestplate` — [莱特兰-扩充] l2complements-3.1.3.jar
- `l2complements:eternium_helmet` — [莱特兰-扩充] l2complements-3.1.3.jar
- `l2complements:eternium_leggings` — [莱特兰-扩充] l2complements-3.1.3.jar
- `l2complements:poseidite_boots` — [莱特兰-扩充] l2complements-3.1.3.jar
- `l2complements:poseidite_chestplate` — [莱特兰-扩充] l2complements-3.1.3.jar
- `l2complements:poseidite_helmet` — [莱特兰-扩充] l2complements-3.1.3.jar
- `l2complements:poseidite_leggings` — [莱特兰-扩充] l2complements-3.1.3.jar
- `l2complements:sculkium_boots` — [莱特兰-扩充] l2complements-3.1.3.jar
- `l2complements:sculkium_chestplate` — [莱特兰-扩充] l2complements-3.1.3.jar
- `l2complements:sculkium_helmet` — [莱特兰-扩充] l2complements-3.1.3.jar
- `l2complements:sculkium_leggings` — [莱特兰-扩充] l2complements-3.1.3.jar
- `l2complements:shulkerate_boots` — [莱特兰-扩充] l2complements-3.1.3.jar
- `l2complements:shulkerate_chestplate` — [莱特兰-扩充] l2complements-3.1.3.jar
- `l2complements:shulkerate_helmet` — [莱特兰-扩充] l2complements-3.1.3.jar
- `l2complements:shulkerate_leggings` — [莱特兰-扩充] l2complements-3.1.3.jar
- `l2complements:totemic_gold_boots` — [莱特兰-扩充] l2complements-3.1.3.jar
- `l2complements:totemic_gold_chestplate` — [莱特兰-扩充] l2complements-3.1.3.jar
- `l2complements:totemic_gold_helmet` — [莱特兰-扩充] l2complements-3.1.3.jar
- `l2complements:totemic_gold_leggings` — [莱特兰-扩充] l2complements-3.1.3.jar
- `thedecay:durasteel_chestplate` — [Blackey的Boss战] BlackeysBossBattle-1.7.2-1.21.1-NeoForge.jar
- `thedecay:durasteel_helmet` — [Blackey的Boss战] BlackeysBossBattle-1.7.2-1.21.1-NeoForge.jar
- `thedecay:nihilium_chestplate` — [Blackey的Boss战] BlackeysBossBattle-1.7.2-1.21.1-NeoForge.jar
- `thedecay:nihilium_helmet` — [Blackey的Boss战] BlackeysBossBattle-1.7.2-1.21.1-NeoForge.jar

## mod_attribute_partial（160）

模组武器仅部分属性可静态还原（伤害或攻速缺失）

- `archaion:echo_mace` — mods/archaion-1.21.1-1.4.3.jar!com.ratrod.archaion.item.ACSmithingTemplateItem.maceUpgrade :: no attribute pattern
- `archaion:echos_grace` — mods/archaion-1.21.1-1.4.3.jar!com.ratrod.archaion.item.ACSmithingTemplateItem.echosGraceUpgrade :: no attribute pattern
- `block_factorys_bosses:ice_gauntlet` — mods/[首领崛起] block_factorys_bosses-2.1.2-neo-1.21.1.jar!net.unusual.block_factorys_bosses.item.IceGauntletItem.<init> :: no attribute pattern
- `block_factorys_bosses:kraken_cannon_item` — mods/[首领崛起] block_factorys_bosses-2.1.2-neo-1.21.1.jar!net.unusual.block_factorys_bosses.init.BossesRiseItems.lambda$static$6 :: ctor_refs=BossesRiseEntities.KRAKEN_CANNON
- `block_factorys_bosses:kraken_trident` — mods/[首领崛起] block_factorys_bosses-2.1.2-neo-1.21.1.jar!net.unusual.block_factorys_bosses.init.BossesRiseItems.lambda$static$20 :: ctor_refs=DataComponents.TOOL
- `block_factorys_bosses:pirate_saber` — mods/[首领崛起] block_factorys_bosses-2.1.2-neo-1.21.1.jar!net.unusual.block_factorys_bosses.item.PirateSaberItem.<init> :: createAttributes(Tier,...) tier bonus unresolved; ctor_refs=Tiers.IRON
- `block_factorys_bosses:sandworm_gauntlet` — mods/[首领崛起] block_factorys_bosses-2.1.2-neo-1.21.1.jar!net.unusual.block_factorys_bosses.item.SandwormGauntletItem.<init> :: no attribute pattern
- `block_factorys_bosses:warrior_sword` — mods/[首领崛起] block_factorys_bosses-2.1.2-neo-1.21.1.jar!net.unusual.block_factorys_bosses.item.WarriorSwordItem.<init> :: createAttributes(Tier,...) tier bonus unresolved
- `cataclysm:athame` — mods/[灾变] L_Ender's Cataclysm 1.21.1-3.33.jar!com.github.L_Ender.cataclysm.init.ModItems.lambda$static$132 :: no attribute pattern
- `cataclysm:black_steel_axe` — mods/[灾变] L_Ender's Cataclysm 1.21.1-3.33.jar!com.github.L_Ender.cataclysm.init.ModItems.lambda$static$137 :: createAttributes(Tier,...) tier bonus unresolved; ctor_refs=Tooltier.BLACK_STEEL
- `cataclysm:black_steel_sword` — mods/[灾变] L_Ender's Cataclysm 1.21.1-3.33.jar!com.github.L_Ender.cataclysm.init.ModItems.lambda$static$134 :: createAttributes(Tier,...) tier bonus unresolved; ctor_refs=Tooltier.BLACK_STEEL
- `cataclysm:brontes` — mods/[灾变] L_Ender's Cataclysm 1.21.1-3.33.jar!com.github.L_Ender.cataclysm.init.ModItems.lambda$static$161 :: createAttributes(Tier,...) tier bonus unresolved; ctor_refs=Tooltier.MONSTROSITY
- `cataclysm:bulwark_of_the_flame` — mods/[灾变] L_Ender's Cataclysm 1.21.1-3.33.jar!com.github.L_Ender.cataclysm.init.ModItems.lambda$static$141 :: no attribute pattern
- `cataclysm:coral_bardiche` — mods/[灾变] L_Ender's Cataclysm 1.21.1-3.33.jar!com.github.L_Ender.cataclysm.init.ModItems.lambda$static$131 :: no attribute pattern
- `cataclysm:coral_spear` — mods/[灾变] L_Ender's Cataclysm 1.21.1-3.33.jar!com.github.L_Ender.cataclysm.init.ModItems.lambda$static$130 :: no attribute pattern
- `cataclysm:cursed_bow` — mods/[灾变] L_Ender's Cataclysm 1.21.1-3.33.jar!com.github.L_Ender.cataclysm.init.ModItems.lambda$static$155 :: no attribute pattern
- `cataclysm:infernal_forge` — mods/[灾变] L_Ender's Cataclysm 1.21.1-3.33.jar!com.github.L_Ender.cataclysm.init.ModItems.lambda$static$169 :: createAttributes(Tier,...) tier bonus unresolved; ctor_refs=Tooltier.MONSTROSITY
- `cataclysm:void_forge` — mods/[灾变] L_Ender's Cataclysm 1.21.1-3.33.jar!com.github.L_Ender.cataclysm.init.ModItems.lambda$static$167 :: createAttributes(Tier,...) tier bonus unresolved; ctor_refs=Tooltier.MONSTROSITY
- `confluence:bee_keeper` — mods/[汇流来世] ConfluenceOtherworld-1.2.15-1.21.1-NeoForge.jar!org.confluence.mod.common.item.sword.BeeKeeperItem.<init> :: ctor_refs=LibEffects.CONFUSED,ModTiers.UNBREAKABLE
- `confluence:breaker_blade` — mods/[汇流来世] ConfluenceOtherworld-1.2.15-1.21.1-NeoForge.jar!org.confluence.mod.common.item.sword.BreakerBladeItem.<init> :: ctor_refs=AttributeModifier$Operation.ADD_VALUE,Attributes.ATTACK_KNOCKBACK,Attributes.ENTITY_INTERACTION_RANGE
- `confluence:lucy_the_axe` — mods/[汇流来世] ConfluenceOtherworld-1.2.15-1.21.1-NeoForge.jar!org.confluence.mod.common.item.axe.LucyTheAxe.<init> :: ctor_refs=Tiers.IRON
- `confluence:the_axe` — mods/[汇流来世] ConfluenceOtherworld-1.2.15-1.21.1-NeoForge.jar!org.confluence.mod.common.init.item.HamaxeItems.lambda$static$8 :: org.confluence.mod.common.item.common.BaseHamaxeItem#<init>:createAttributes(Tier,...) tier bonus unresolved; ctor_refs=ModTiers.CHLOROPHYTE
- `confluence:the_bees_knees` — mods/[汇流来世] ConfluenceOtherworld-1.2.15-1.21.1-NeoForge.jar!org.confluence.mod.common.item.bow.TheBeesKnees.<init> :: ctor_refs=ConfluenceMagicLib.MOD_RARITY
- `dwarfs_tyranny:grapple_gun` — mods/DwarfsTyranny-1.0.9-1.21.1-NeoForge.jar!net.nyra.dwarfstyranny.item.GrappleGunItem.<init> :: no attribute pattern
- `dwarfs_tyranny:mythril_axe` — mods/DwarfsTyranny-1.0.9-1.21.1-NeoForge.jar!net.nyra.dwarfstyranny.item.MythrilAxeItem.<init> :: createAttributes(Tier,...) tier bonus unresolved
- `dwarfs_tyranny:mythril_sword` — mods/DwarfsTyranny-1.0.9-1.21.1-NeoForge.jar!net.nyra.dwarfstyranny.item.MythrilSwordItem.<init> :: createAttributes(Tier,...) tier bonus unresolved
- `dwarfs_tyranny:nail_gun` — mods/DwarfsTyranny-1.0.9-1.21.1-NeoForge.jar!net.nyra.dwarfstyranny.item.NailGunItem.<init> :: no attribute pattern
- `eternal_starlight:battleaxe_pendant` — mods/[永恒星光] eternalstarlight-0.9.0+1.21.1+neoforge.jar!cn.leolezury.eternalstarlight.common.registry.ESItems.lambda$static$868 :: ; AttributeModifier(ATTACK_SPEED=0.15); ctor_refs=AttributeModifier$Operation.ADD_MULTIPLIED_TOTAL,Attributes.ATTACK_SPEED,ChatFormatting.BLUE
- `eternal_starlight:bow_of_blood` — mods/[永恒星光] eternalstarlight-0.9.0+1.21.1+neoforge.jar!cn.leolezury.eternalstarlight.common.registry.ESItems.lambda$static$972 :: no attribute pattern
- `eternal_starlight:crescent_spear` — mods/[永恒星光] eternalstarlight-0.9.0+1.21.1+neoforge.jar!cn.leolezury.eternalstarlight.common.registry.ESItems.lambda$static$952 :: ctor_refs=DataComponents.TOOL,ESPlatform.INSTANCE
- `eternal_starlight:crystal_crossbow` — mods/[永恒星光] eternalstarlight-0.9.0+1.21.1+neoforge.jar!cn.leolezury.eternalstarlight.common.registry.ESItems.lambda$static$900 :: no attribute pattern
- `eternal_starlight:dagger_of_hunger` — mods/[永恒星光] eternalstarlight-0.9.0+1.21.1+neoforge.jar!cn.leolezury.eternalstarlight.common.registry.ESItems.lambda$static$859 :: ctor_refs=DaggerOfHungerItem.DEFAULT_ATTRIBUTE,ESItemTiers.TOOTH_OF_HUNGER
- `eternal_starlight:flowglaze_bow` — mods/[永恒星光] eternalstarlight-0.9.0+1.21.1+neoforge.jar!cn.leolezury.eternalstarlight.common.registry.ESItems.lambda$static$731 :: no attribute pattern
- `eternal_starlight:glistering_bow` — mods/[永恒星光] eternalstarlight-0.9.0+1.21.1+neoforge.jar!cn.leolezury.eternalstarlight.common.registry.ESItems.lambda$static$888 :: no attribute pattern
- `eternal_starlight:mechanical_crossbow` — mods/[永恒星光] eternalstarlight-0.9.0+1.21.1+neoforge.jar!cn.leolezury.eternalstarlight.common.registry.ESItems.lambda$static$896 :: no attribute pattern
- `eternal_starlight:moonring_bow` — mods/[永恒星光] eternalstarlight-0.9.0+1.21.1+neoforge.jar!cn.leolezury.eternalstarlight.common.registry.ESItems.lambda$static$947 :: no attribute pattern
- `eternal_starlight:seeds_launcher` — mods/[永恒星光] eternalstarlight-0.9.0+1.21.1+neoforge.jar!cn.leolezury.eternalstarlight.common.registry.ESItems.lambda$static$684 :: no attribute pattern
- `eternal_starlight:shattered_sword_blade` — mods/[永恒星光] eternalstarlight-0.9.0+1.21.1+neoforge.jar!cn.leolezury.eternalstarlight.common.registry.ESItems.lambda$static$857 :: no attribute pattern
- `eternal_starlight:starfall_longbow` — mods/[永恒星光] eternalstarlight-0.9.0+1.21.1+neoforge.jar!cn.leolezury.eternalstarlight.common.registry.ESItems.lambda$static$551 :: no attribute pattern
- `eternal_starlight:starfire_crossbow` — mods/[永恒星光] eternalstarlight-0.9.0+1.21.1+neoforge.jar!cn.leolezury.eternalstarlight.common.registry.ESItems.lambda$static$716 :: no attribute pattern
- `eternal_starlight:unrealium_axe` — mods/[永恒星光] eternalstarlight-0.9.0+1.21.1+neoforge.jar!cn.leolezury.eternalstarlight.common.registry.ESItems.lambda$static$652 :: ctor_refs=ESItemTiers.UNREALIUM
- `eternal_starlight:unrealium_crossbow` — mods/[永恒星光] eternalstarlight-0.9.0+1.21.1+neoforge.jar!cn.leolezury.eternalstarlight.common.registry.ESItems.lambda$static$656 :: no attribute pattern
- `eternal_starlight:unrealium_sickle` — mods/[永恒星光] eternalstarlight-0.9.0+1.21.1+neoforge.jar!cn.leolezury.eternalstarlight.common.registry.ESItems.lambda$static$655 :: ctor_refs=ESItemTiers.UNREALIUM,ESPlatform.INSTANCE
- `eternal_starlight:unrealium_sword` — mods/[永恒星光] eternalstarlight-0.9.0+1.21.1+neoforge.jar!cn.leolezury.eternalstarlight.common.registry.ESItems.lambda$static$650 :: ctor_refs=ESItemTiers.UNREALIUM
- `eternal_starlight:warhammer_pendant` — mods/[永恒星光] eternalstarlight-0.9.0+1.21.1+neoforge.jar!cn.leolezury.eternalstarlight.common.registry.ESItems.lambda$static$869 :: ; AttributeModifier(ATTACK_SPEED=0.15); ctor_refs=AttributeModifier$Operation.ADD_MULTIPLIED_TOTAL,Attributes.ATTACK_SPEED,ChatFormatting.BLUE
- `eternal_starlight:wilted_crossbow` — mods/[永恒星光] eternalstarlight-0.9.0+1.21.1+neoforge.jar!cn.leolezury.eternalstarlight.common.registry.ESItems.lambda$static$946 :: no attribute pattern
- `irons_artifice:arquebus` — mods/irons_artifice-1.21.1-1.2.0.jar!io.redspace.irons_artifice.registry.IronsArtificeItems.lambda$static$5 :: ctor_refs=Guns.ARQUEBUS
- `irons_artifice:blackpowder_revolver` — mods/irons_artifice-1.21.1-1.2.0.jar!io.redspace.irons_artifice.registry.IronsArtificeItems.lambda$static$3 :: ctor_refs=Guns.BLACKPOWDER_REVOLVER
- `irons_artifice:blunderbuss` — mods/irons_artifice-1.21.1-1.2.0.jar!io.redspace.irons_artifice.registry.IronsArtificeItems.lambda$static$2 :: ctor_refs=Guns.BLUNDERBUSS
- `irons_artifice:clockwork_rifle` — mods/irons_artifice-1.21.1-1.2.0.jar!io.redspace.irons_artifice.registry.IronsArtificeItems.lambda$static$6 :: ctor_refs=Guns.CLOCKWORK_RIFLE
- `irons_artifice:flintlock` — mods/irons_artifice-1.21.1-1.2.0.jar!io.redspace.irons_artifice.registry.IronsArtificeItems.lambda$static$0 :: ctor_refs=Guns.FLINTLOCK_PISTOL
- `irons_artifice:musket` — mods/irons_artifice-1.21.1-1.2.0.jar!io.redspace.irons_artifice.registry.IronsArtificeItems.lambda$static$1 :: ctor_refs=Guns.MUSKET
- `irons_artifice:six_shooter` — mods/irons_artifice-1.21.1-1.2.0.jar!io.redspace.irons_artifice.registry.IronsArtificeItems.lambda$static$4 :: ctor_refs=Guns.SIX_SHOOTER
- `kaleidoscope_cookery:diamond_kitchen_knife` — mods/[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar!com.github.ysbbbbbb.kaleidoscopecookery.init.ModItems.lambda$static$15 :: com.github.ysbbbbbb.kaleidoscopecookery.item.KitchenKnifeItem#<init>:createAttributes(Tier,...) tier bonus unresolved; ctor_refs=Tiers.DIAMOND
- `kaleidoscope_cookery:gold_kitchen_knife` — mods/[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar!com.github.ysbbbbbb.kaleidoscopecookery.init.ModItems.lambda$static$14 :: com.github.ysbbbbbb.kaleidoscopecookery.item.KitchenKnifeItem#<init>:createAttributes(Tier,...) tier bonus unresolved; ctor_refs=Tiers.GOLD
- `kaleidoscope_cookery:iron_kitchen_knife` — mods/[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar!com.github.ysbbbbbb.kaleidoscopecookery.init.ModItems.lambda$static$13 :: com.github.ysbbbbbb.kaleidoscopecookery.item.KitchenKnifeItem#<init>:createAttributes(Tier,...) tier bonus unresolved; ctor_refs=Tiers.IRON
- `kaleidoscope_cookery:netherite_kitchen_knife` — mods/[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar!com.github.ysbbbbbb.kaleidoscopecookery.init.ModItems.lambda$static$16 :: com.github.ysbbbbbb.kaleidoscopecookery.item.KitchenKnifeItem#<init>:createAttributes(Tier,...) tier bonus unresolved; ctor_refs=Tiers.NETHERITE
- `kaleidoscope_cookery:sickle` — mods/[森罗物语：厨房] kaleidoscopecookery-1.4.1-neoforge+mc1.21.1.jar!com.github.ysbbbbbb.kaleidoscopecookery.item.SickleItem.<init> :: no attribute pattern
- `kaleidoscope_twilight:blazing_iron_kitchen_knife` — mods/[森罗物语：暮色] kaleidoscope_twilight-1.0.6-neoforge+mc1.21.1.jar!com.bmt.kaleidoscope_twilight.init.KTItems.lambda$static$53 :: createAttributes(Tier,...) tier bonus unresolved
- `kaleidoscope_twilight:ironwood_kitchen_knife` — mods/[森罗物语：暮色] kaleidoscope_twilight-1.0.6-neoforge+mc1.21.1.jar!com.bmt.kaleidoscope_twilight.init.KTItems.lambda$static$55 :: createAttributes(Tier,...) tier bonus unresolved
- `kaleidoscope_twilight:knight_kitchen_knife` — mods/[森罗物语：暮色] kaleidoscope_twilight-1.0.6-neoforge+mc1.21.1.jar!com.bmt.kaleidoscope_twilight.init.KTItems.lambda$static$54 :: createAttributes(Tier,...) tier bonus unresolved
- `kaleidoscope_twilight:steelleaf_kitchen_knife` — mods/[森罗物语：暮色] kaleidoscope_twilight-1.0.6-neoforge+mc1.21.1.jar!com.bmt.kaleidoscope_twilight.init.KTItems.lambda$static$56 :: createAttributes(Tier,...) tier bonus unresolved
- `l2archery:eagle_bow` — mods/[莱特兰-弓艺] l2archery-3.0.4.jar!dev.xkmc.l2archery.init.registrate.ArcheryItems.lambda$static$6 :: ctor_refs=LangData.FEATURE_PIERCE_ARMOR
- `l2archery:earth_bow` — mods/[莱特兰-弓艺] l2archery-3.0.4.jar!dev.xkmc.l2archery.init.registrate.ArcheryItems.lambda$static$15 :: no attribute pattern
- `l2archery:ender_aim_bow` — mods/[莱特兰-弓艺] l2archery-3.0.4.jar!dev.xkmc.l2archery.init.registrate.ArcheryItems.lambda$static$3 :: no attribute pattern
- `l2archery:explosion_bow` — mods/[莱特兰-弓艺] l2archery-3.0.4.jar!dev.xkmc.l2archery.init.registrate.ArcheryItems.lambda$static$7 :: no attribute pattern
- `l2archery:flame_bow` — mods/[莱特兰-弓艺] l2archery-3.0.4.jar!dev.xkmc.l2archery.init.registrate.ArcheryItems.lambda$static$8 :: no attribute pattern
- `l2archery:gaia_bow` — mods/[莱特兰-弓艺] l2archery-3.0.4.jar!dev.xkmc.l2archery.init.registrate.ArcheryItems.lambda$static$21 :: no attribute pattern
- `l2archery:glow_aim_bow` — mods/[莱特兰-弓艺] l2archery-3.0.4.jar!dev.xkmc.l2archery.init.registrate.ArcheryItems.lambda$static$1 :: no attribute pattern
- `l2archery:magnify_bow` — mods/[莱特兰-弓艺] l2archery-3.0.4.jar!dev.xkmc.l2archery.init.registrate.ArcheryItems.lambda$static$2 :: no attribute pattern
- `l2archery:master_bow` — mods/[莱特兰-弓艺] l2archery-3.0.4.jar!dev.xkmc.l2archery.init.registrate.ArcheryItems.lambda$static$1 :: no attribute pattern
- `l2archery:slow_bow` — mods/[莱特兰-弓艺] l2archery-3.0.4.jar!dev.xkmc.l2archery.init.registrate.ArcheryItems.lambda$static$9 :: no attribute pattern
- `l2archery:storm_bow` — mods/[莱特兰-弓艺] l2archery-3.0.4.jar!dev.xkmc.l2archery.init.registrate.ArcheryItems.lambda$static$9 :: no attribute pattern
- `l2archery:sun_bow` — mods/[莱特兰-弓艺] l2archery-3.0.4.jar!dev.xkmc.l2archery.init.registrate.ArcheryItems.lambda$static$25 :: no attribute pattern
- `l2archery:turtle_bow` — mods/[莱特兰-弓艺] l2archery-3.0.4.jar!dev.xkmc.l2archery.init.registrate.ArcheryItems.lambda$static$12 :: no attribute pattern
- `l2archery:void_bow` — mods/[莱特兰-弓艺] l2archery-3.0.4.jar!dev.xkmc.l2archery.init.registrate.ArcheryItems.lambda$static$24 :: ctor_refs=LangData.FEATURE_PIERCE_INVUL
- `l2archery:wind_bow` — mods/[莱特兰-弓艺] l2archery-3.0.4.jar!dev.xkmc.l2archery.init.registrate.ArcheryItems.lambda$static$17 :: no attribute pattern
- `l2archery:winter_bow` — mods/[莱特兰-弓艺] l2archery-3.0.4.jar!dev.xkmc.l2archery.init.registrate.ArcheryItems.lambda$static$18 :: no attribute pattern
- `legendary_monsters:axe_of_lightning` — mods/[传奇怪物] legendary_monsters-2.2.4 MC 1.21.1.jar!net.miauczel.legendary_monsters.item.ModItems.lambda$static$61 :: dynamic_config_formula(net.miauczel.legendary_monsters.item.custom.Axe_Of_LightningItem#getDefaultAttributeModifiers): 12*ModConfig$MobConfig.AxeOfLightningDamageMultiplier,-2.8*ModConfig$MobConfig.AxeOfLightningSpeedMultiplier; ctor_refs=ModToolTiers.Lightning
- `legendary_monsters:chorus_blade` — mods/[传奇怪物] legendary_monsters-2.2.4 MC 1.21.1.jar!net.miauczel.legendary_monsters.item.ModItems.lambda$static$0 :: no attribute pattern
- `legendary_monsters:chorus_cannon` — mods/[传奇怪物] legendary_monsters-2.2.4 MC 1.21.1.jar!net.miauczel.legendary_monsters.item.ModItems.lambda$static$35 :: no attribute pattern
- `legendary_monsters:dinosaur_bone_club` — mods/[传奇怪物] legendary_monsters-2.2.4 MC 1.21.1.jar!net.miauczel.legendary_monsters.item.ModItems.lambda$static$21 :: dynamic_config_formula(net.miauczel.legendary_monsters.item.custom.DinosaurBoneClubItem#getDefaultAttributeModifiers): 8*ModConfig$MobConfig.DinosaurBoneClubDamageMultiplier,-3*ModConfig$MobConfig.DinosaurBoneClubSpeedMultiplier
- `legendary_monsters:enderitium_axe` — mods/[传奇怪物] legendary_monsters-2.2.4 MC 1.21.1.jar!net.miauczel.legendary_monsters.item.ModItems.lambda$static$104 :: createAttributes(Tier,...) tier bonus unresolved; ctor_refs=ModToolTiers.ENDIRITIUM
- `legendary_monsters:enderitium_sword` — mods/[传奇怪物] legendary_monsters-2.2.4 MC 1.21.1.jar!net.miauczel.legendary_monsters.item.ModItems.lambda$static$101 :: createAttributes(Tier,...) tier bonus unresolved; ctor_refs=ModToolTiers.ENDIRITIUM
- `legendary_monsters:fiery_jaw` — mods/[传奇怪物] legendary_monsters-2.2.4 MC 1.21.1.jar!net.miauczel.legendary_monsters.item.ModItems.lambda$static$23 :: dynamic_config_formula(net.miauczel.legendary_monsters.item.custom.FieryJawItem#getDefaultAttributeModifiers): 5*ModConfig$MobConfig.FieryJawDamageMultiplier,-3*ModConfig$MobConfig.FieryJawSpeedMultiplier
- `legendary_monsters:golden_halbert` — mods/[传奇怪物] legendary_monsters-2.2.4 MC 1.21.1.jar!net.miauczel.legendary_monsters.item.ModItems.lambda$static$70 :: dynamic_config_formula(net.miauczel.legendary_monsters.item.custom.GoldenHalbertItem#getDefaultAttributeModifiers): 5.5*ModConfig$MobConfig.GuardAxeDamageMultiplier,-3.1*ModConfig$MobConfig.GuardAxeSpeedMultiplier,0.7*ModConfig$MobConfig.GuardAxeRangeMultiplier
- `legendary_monsters:knights_sword` — mods/[传奇怪物] legendary_monsters-2.2.4 MC 1.21.1.jar!net.miauczel.legendary_monsters.item.ModItems.lambda$static$72 :: dynamic_config_formula(net.miauczel.legendary_monsters.item.custom.KnightsSwordsItem#getDefaultAttributeModifiers): 5*ModConfig$MobConfig.KnightsSwordDamageMultiplier,-2.3*ModConfig$MobConfig.KnightsSwordSpeedMultiplier
- `legendary_monsters:knights_sword_blade_half` — mods/[传奇怪物] legendary_monsters-2.2.4 MC 1.21.1.jar!net.miauczel.legendary_monsters.item.ModItems.lambda$static$74 :: no attribute pattern
- `legendary_monsters:monstrous_anchor` — mods/[传奇怪物] legendary_monsters-2.2.4 MC 1.21.1.jar!net.miauczel.legendary_monsters.item.ModItems.lambda$static$43 :: dynamic_config_formula(net.miauczel.legendary_monsters.item.custom.MonstrousAnchorItem#getDefaultAttributeModifiers): 13*ModConfig$MobConfig.MonstrousAnchorDamageMultiplier,-3.35*ModConfig$MobConfig.MonstrousAnchorSpeedMultiplier,0.75*ModConfig$MobConfig.MonstrousAnchorRangeMultiplier
- `legendary_monsters:mossy_hammer` — mods/[传奇怪物] legendary_monsters-2.2.4 MC 1.21.1.jar!net.miauczel.legendary_monsters.item.ModItems.lambda$static$16 :: dynamic_config_formula(net.miauczel.legendary_monsters.item.custom.MossyHammerItem#getDefaultAttributeModifiers): 8*ModConfig$MobConfig.MossyHammerDamageMultiplier,-3.2*ModConfig$MobConfig.MossyHammerSpeedMultiplier
- `legendary_monsters:sand_cannon` — mods/[传奇怪物] legendary_monsters-2.2.4 MC 1.21.1.jar!net.miauczel.legendary_monsters.item.ModItems.lambda$static$84 :: no attribute pattern
- `legendary_monsters:sharp_battle_axe` — mods/[传奇怪物] legendary_monsters-2.2.4 MC 1.21.1.jar!net.miauczel.legendary_monsters.item.ModItems.lambda$static$105 :: ctor_refs=ModToolTiers.ENDIRITIUM
- `legendary_monsters:shattered_greatsword` — mods/[传奇怪物] legendary_monsters-2.2.4 MC 1.21.1.jar!net.miauczel.legendary_monsters.item.ModItems.lambda$static$128 :: dynamic_config_formula(net.miauczel.legendary_monsters.item.custom.ShatteredGreatSwordItem#getDefaultAttributeModifiers): 11*ModConfig$MobConfig.ShatteredGreatSwordDamageMultiplier,-3*ModConfig$MobConfig.ShatteredGreatSwordSpeedMultiplier,-3*ModConfig$MobConfig.ShatteredGreatSwordRangeMultiplier
- `legendary_monsters:somber_key` — mods/[传奇怪物] legendary_monsters-2.2.4 MC 1.21.1.jar!net.miauczel.legendary_monsters.item.ModItems.lambda$static$124 :: dynamic_config_formula(net.miauczel.legendary_monsters.item.custom.SomberKeyItem#getDefaultAttributeModifiers): 6.5*ModConfig$MobConfig.SomberKeyDamageMultiplier,-2.5*ModConfig$MobConfig.SomberKeySpeedMultiplier
- `legendary_monsters:somber_key_blade` — mods/[传奇怪物] legendary_monsters-2.2.4 MC 1.21.1.jar!net.miauczel.legendary_monsters.item.ModItems.lambda$static$126 :: no attribute pattern
- `legendary_monsters:soul_great_sword` — mods/[传奇怪物] legendary_monsters-2.2.4 MC 1.21.1.jar!net.miauczel.legendary_monsters.item.ModItems.lambda$static$71 :: dynamic_config_formula(net.miauczel.legendary_monsters.item.custom.SoulGreatSwordItem#getDefaultAttributeModifiers): 12*ModConfig$MobConfig.TheTesseractDamageMultiplier,-2.8*ModConfig$MobConfig.TheTesseractSpeedMultiplier,-2.8*ModConfig$MobConfig.TheTesseractRangeMultiplier
- `legendary_monsters:the_great_frost` — mods/[传奇怪物] legendary_monsters-2.2.4 MC 1.21.1.jar!net.miauczel.legendary_monsters.item.ModItems.lambda$static$6 :: dynamic_config_formula(net.miauczel.legendary_monsters.item.custom.TheGreatFrostItem#getDefaultAttributeModifiers): 6*ModConfig$MobConfig.TheGreatFrostDamageMultiplier,-2.6*ModConfig$MobConfig.TheGreatFrostSpeedMultiplier
- `legendary_monsters:the_tesseract` — mods/[传奇怪物] legendary_monsters-2.2.4 MC 1.21.1.jar!net.miauczel.legendary_monsters.item.ModItems.lambda$static$116 :: dynamic_config_formula(net.miauczel.legendary_monsters.item.custom.TheTesseractItem#getDefaultAttributeModifiers): 14*ModConfig$MobConfig.TheTesseractDamageMultiplier,-2.8*ModConfig$MobConfig.TheTesseractSpeedMultiplier,-2.8*ModConfig$MobConfig.TheTesseractRangeMultiplier
- `legendary_monsters:void_sword` — mods/[传奇怪物] legendary_monsters-2.2.4 MC 1.21.1.jar!net.miauczel.legendary_monsters.item.ModItems.lambda$static$22 :: ctor_refs=ModToolTiers.VOID
- `legendary_monsters:withered_scythe` — mods/[传奇怪物] legendary_monsters-2.2.4 MC 1.21.1.jar!net.miauczel.legendary_monsters.item.ModItems.lambda$static$36 :: dynamic_config_formula(net.miauczel.legendary_monsters.item.custom.WitheredScytheItem#getDefaultAttributeModifiers): 9*ModConfig$MobConfig.WitheredScytheDamageMultiplier,-2.8*ModConfig$MobConfig.WitheredScytheSpeedMultiplier
- `lensouls:dimensional_gun` — mods/lensouls-1.8.395.jar!com.plumejade.lensouls.item.ModItems.lambda$static$34 :: no attribute pattern
- `lensouls:dimensional_hammer` — mods/lensouls-1.8.395.jar!com.plumejade.lensouls.item.ModItems.lambda$static$23 :: no attribute pattern
- `lensouls:gravity_gun` — mods/lensouls-1.8.395.jar!com.plumejade.lensouls.item.ModItems.lambda$static$35 :: no attribute pattern
- `lensouls:xu_yu_shi` — mods/lensouls-1.8.395.jar!com.plumejade.lensouls.item.ModItems.lambda$static$3 :: com.plumejade.lensouls.combat.xuyushi.XuYuShiItem#<init>:createAttributes(Tier,...) tier bonus unresolved
- `netherman:azazel_scythe` — mods/[阿撒泻勒] CultOfAzazel-1.1.4.12-1.21.1-NeoForge.jar!com.benji.netherman.init.ModItems.lambda$static$20 :: com.benji.netherman.common.item.AzazelScytheItem#<init>:createAttributes(Tier,...) tier bonus unresolved
- `netherman:azazel_spear` — mods/[阿撒泻勒] CultOfAzazel-1.1.4.12-1.21.1-NeoForge.jar!com.benji.netherman.init.ModItems.lambda$static$19 :: com.benji.netherman.common.item.AzazelSpearItem#<init>:createAttributes(Tier,...) tier bonus unresolved
- `radiation_zone_reborn:decayed_stone_axe` — mods/[辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar!net.mayoi.radiationzonereborn.item.DecayedStoneAxeItem.<init> :: createAttributes(Tier,...) tier bonus unresolved
- `radiation_zone_reborn:decayed_stone_dagger` — mods/[辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar!net.mayoi.radiationzonereborn.item.DecayedStoneDaggerItem.<init> :: createAttributes(Tier,...) tier bonus unresolved
- `radiation_zone_reborn:decayed_stone_hammer` — mods/[辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar!net.mayoi.radiationzonereborn.item.DecayedStoneHammerItem.<init> :: createAttributes(Tier,...) tier bonus unresolved
- `radiation_zone_reborn:decayed_stone_sword` — mods/[辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar!net.mayoi.radiationzonereborn.item.DecayedStoneSwordItem.<init> :: createAttributes(Tier,...) tier bonus unresolved
- `radiation_zone_reborn:dustorm_greatsword` — mods/[辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar!net.mayoi.radiationzonereborn.item.DustormGreatswordItem.<init> :: createAttributes(Tier,...) tier bonus unresolved
- `radiation_zone_reborn:dustorm_hammer` — mods/[辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar!net.mayoi.radiationzonereborn.item.DustormHammerItem.<init> :: createAttributes(Tier,...) tier bonus unresolved
- `radiation_zone_reborn:dustorm_sword` — mods/[辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar!net.mayoi.radiationzonereborn.item.DustormSwordItem.<init> :: createAttributes(Tier,...) tier bonus unresolved
- `radiation_zone_reborn:giantrock_axe` — mods/[辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar!net.mayoi.radiationzonereborn.item.GiantrockAxeItem.<init> :: createAttributes(Tier,...) tier bonus unresolved
- `radiation_zone_reborn:giantrock_dagger` — mods/[辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar!net.mayoi.radiationzonereborn.item.GiantrockDaggerItem.<init> :: createAttributes(Tier,...) tier bonus unresolved
- `radiation_zone_reborn:giantrock_hammer` — mods/[辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar!net.mayoi.radiationzonereborn.item.GiantrockHammerItem.<init> :: createAttributes(Tier,...) tier bonus unresolved
- `radiation_zone_reborn:giantrock_sword` — mods/[辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar!net.mayoi.radiationzonereborn.item.GiantrockSwordItem.<init> :: createAttributes(Tier,...) tier bonus unresolved
- `radiation_zone_reborn:radien_jawbone` — mods/[辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar!net.mayoi.radiationzonereborn.item.RadienJawboneItem.<init> :: createAttributes(Tier,...) tier bonus unresolved
- `radiation_zone_reborn:rat_tooth_dagger` — mods/[辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar!net.mayoi.radiationzonereborn.item.RatToothDaggerItem.<init> :: createAttributes(Tier,...) tier bonus unresolved
- `radiation_zone_reborn:sedisilver_axe` — mods/[辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar!net.mayoi.radiationzonereborn.item.SedisilverAxeItem.<init> :: createAttributes(Tier,...) tier bonus unresolved
- `radiation_zone_reborn:sedisilver_dagger` — mods/[辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar!net.mayoi.radiationzonereborn.item.SedisilverDaggerItem.<init> :: createAttributes(Tier,...) tier bonus unresolved
- `radiation_zone_reborn:sedisilver_hammer` — mods/[辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar!net.mayoi.radiationzonereborn.item.SedisilverHammerItem.<init> :: createAttributes(Tier,...) tier bonus unresolved
- `radiation_zone_reborn:sedisilver_sword` — mods/[辐射荒原] RadiationZoneReborn-1.2.3.1-1.21.1-NeoForge.jar!net.mayoi.radiationzonereborn.item.SedisilverSwordItem.<init> :: createAttributes(Tier,...) tier bonus unresolved
- `simple_enhancement:netherite_diamond_axe` — mods/simple_enhancement-1.1.11.jar!net.mcreator.simpleenhancement.item.NetheriteDiamondAxeItem.<init> :: createAttributes(Tier,...) tier bonus unresolved
- `simple_enhancement:netherite_diamond_sword` — mods/simple_enhancement-1.1.11.jar!net.mcreator.simpleenhancement.item.NetheriteDiamondSwordItem.<init> :: createAttributes(Tier,...) tier bonus unresolved
- `the_sift:siftite_axe` — mods/MielonsTheSift-2.0.8-1.21.1-NeoForge.jar!mielon.thesift.item.ModItems.lambda$static$6 :: createAttributes(Tier,...) tier bonus unresolved
- `the_sift:siftite_sword` — mods/MielonsTheSift-2.0.8-1.21.1-NeoForge.jar!mielon.thesift.item.ModItems.lambda$static$3 :: createAttributes(Tier,...) tier bonus unresolved
- `thedecay:blood_plasma_katana` — mods/[Blackey的Boss战] BlackeysBossBattle-1.7.2-1.21.1-NeoForge.jar!com.thedecay.registry.ModItems.lambda$static$85 :: ctor_refs=DataComponents.UNBREAKABLE
- `thedecay:burning_pan` — mods/[Blackey的Boss战] BlackeysBossBattle-1.7.2-1.21.1-NeoForge.jar!com.thedecay.registry.ModItems.lambda$static$15 :: ctor_refs=DataComponents.UNBREAKABLE
- `thedecay:butchers_knife` — mods/[Blackey的Boss战] BlackeysBossBattle-1.7.2-1.21.1-NeoForge.jar!com.thedecay.registry.ModItems.lambda$static$14 :: ctor_refs=DataComponents.UNBREAKABLE
- `thedecay:decay_gauntlet` — mods/[Blackey的Boss战] BlackeysBossBattle-1.7.2-1.21.1-NeoForge.jar!com.thedecay.registry.ModItems.lambda$static$43 :: no attribute pattern
- `thedecay:double` — mods/[Blackey的Boss战] BlackeysBossBattle-1.7.2-1.21.1-NeoForge.jar!com.thedecay.registry.ModItems.lambda$static$50 :: ctor_refs=DataComponents.UNBREAKABLE
- `thedecay:fire_dragon_blade` — mods/[Blackey的Boss战] BlackeysBossBattle-1.7.2-1.21.1-NeoForge.jar!com.thedecay.registry.ModItems.lambda$static$80 :: ctor_refs=DataComponents.UNBREAKABLE
- `thedecay:gungnir` — mods/[Blackey的Boss战] BlackeysBossBattle-1.7.2-1.21.1-NeoForge.jar!com.thedecay.registry.ModItems.lambda$static$108 :: ctor_refs=DataComponents.UNBREAKABLE
- `thedecay:joyful_scythe` — mods/[Blackey的Boss战] BlackeysBossBattle-1.7.2-1.21.1-NeoForge.jar!com.thedecay.registry.ModItems.lambda$static$13 :: ctor_refs=DataComponents.UNBREAKABLE
- `thedecay:labject` — mods/[Blackey的Boss战] BlackeysBossBattle-1.7.2-1.21.1-NeoForge.jar!com.thedecay.registry.ModItems.lambda$static$55 :: ctor_refs=DataComponents.ENCHANTMENT_GLINT_OVERRIDE,DataComponents.UNBREAKABLE
- `thedecay:lords_blade` — mods/[Blackey的Boss战] BlackeysBossBattle-1.7.2-1.21.1-NeoForge.jar!com.thedecay.registry.ModItems.lambda$static$25 :: ctor_refs=DataComponents.UNBREAKABLE
- `thedecay:mirror_sword` — mods/[Blackey的Boss战] BlackeysBossBattle-1.7.2-1.21.1-NeoForge.jar!com.thedecay.registry.ModItems.lambda$static$132 :: ctor_refs=DataComponents.UNBREAKABLE
- `thedecay:moonlight` — mods/[Blackey的Boss战] BlackeysBossBattle-1.7.2-1.21.1-NeoForge.jar!com.thedecay.registry.ModItems.lambda$static$84 :: ctor_refs=DataComponents.UNBREAKABLE
- `thedecay:nihility` — mods/[Blackey的Boss战] BlackeysBossBattle-1.7.2-1.21.1-NeoForge.jar!com.thedecay.registry.ModItems.lambda$static$40 :: ctor_refs=DataComponents.UNBREAKABLE
- `thedecay:silverblood_spear` — mods/[Blackey的Boss战] BlackeysBossBattle-1.7.2-1.21.1-NeoForge.jar!com.thedecay.registry.ModItems.lambda$static$107 :: no attribute pattern
- `thedecay:spike_thrower` — mods/[Blackey的Boss战] BlackeysBossBattle-1.7.2-1.21.1-NeoForge.jar!com.thedecay.registry.ModItems.lambda$static$42 :: ctor_refs=DataComponents.UNBREAKABLE
- `thedecay:star_sky_voyage` — mods/[Blackey的Boss战] BlackeysBossBattle-1.7.2-1.21.1-NeoForge.jar!com.thedecay.registry.ModItems.lambda$static$153 :: no attribute pattern
- `thedecay:starlight_sword` — mods/[Blackey的Boss战] BlackeysBossBattle-1.7.2-1.21.1-NeoForge.jar!com.thedecay.registry.ModItems.lambda$static$41 :: ctor_refs=DataComponents.UNBREAKABLE
- `twilightforest:diamond_minotaur_axe` — mods/[暮色森林] twilightforest-1.21.1-4.8.3345-universal.jar!twilightforest.init.TFItems.lambda$static$65 :: createAttributes(Tier,...) tier bonus unresolved; ctor_refs=Tiers.DIAMOND
- `twilightforest:ender_bow` — mods/[暮色森林] twilightforest-1.21.1-4.8.3345-universal.jar!twilightforest.init.TFItems.lambda$static$128 :: no attribute pattern
- `twilightforest:fiery_sword` — mods/[暮色森林] twilightforest-1.21.1-4.8.3345-universal.jar!twilightforest.init.TFItems.lambda$static$46 :: createAttributes(Tier,...) tier bonus unresolved; ctor_refs=TFToolMaterials.FIERY
- `twilightforest:giant_sword` — mods/[暮色森林] twilightforest-1.21.1-4.8.3345-universal.jar!twilightforest.init.TFItems.lambda$static$133 :: ctor_refs=TFToolMaterials.GIANT
- `twilightforest:glass_sword` — mods/[暮色森林] twilightforest-1.21.1-4.8.3345-universal.jar!twilightforest.init.TFItems.lambda$static$130 :: createAttributes(Tier,...) tier bonus unresolved; ctor_refs=TFToolMaterials.GLASS
- `twilightforest:gold_minotaur_axe` — mods/[暮色森林] twilightforest-1.21.1-4.8.3345-universal.jar!twilightforest.init.TFItems.lambda$static$64 :: createAttributes(Tier,...) tier bonus unresolved; ctor_refs=Tiers.GOLD
- `twilightforest:ice_bow` — mods/[暮色森林] twilightforest-1.21.1-4.8.3345-universal.jar!twilightforest.init.TFItems.lambda$static$127 :: no attribute pattern
- `twilightforest:ice_sword` — mods/[暮色森林] twilightforest-1.21.1-4.8.3345-universal.jar!twilightforest.init.TFItems.lambda$static$129 :: createAttributes(Tier,...) tier bonus unresolved; ctor_refs=TFToolMaterials.ICE
- `twilightforest:ironwood_axe` — mods/[暮色森林] twilightforest-1.21.1-4.8.3345-universal.jar!twilightforest.init.TFItems.lambda$static$30 :: createAttributes(Tier,...) tier bonus unresolved; ctor_refs=TFToolMaterials.IRONWOOD
- `twilightforest:ironwood_sword` — mods/[暮色森林] twilightforest-1.21.1-4.8.3345-universal.jar!twilightforest.init.TFItems.lambda$static$27 :: createAttributes(Tier,...) tier bonus unresolved; ctor_refs=TFToolMaterials.IRONWOOD
- `twilightforest:knightmetal_axe` — mods/[暮色森林] twilightforest-1.21.1-4.8.3345-universal.jar!twilightforest.init.TFItems.lambda$static$108 :: createAttributes(Tier,...) tier bonus unresolved; ctor_refs=TFToolMaterials.KNIGHTMETAL
- `twilightforest:knightmetal_sword` — mods/[暮色森林] twilightforest-1.21.1-4.8.3345-universal.jar!twilightforest.init.TFItems.lambda$static$106 :: createAttributes(Tier,...) tier bonus unresolved; ctor_refs=TFToolMaterials.KNIGHTMETAL
- `twilightforest:seeker_bow` — mods/[暮色森林] twilightforest-1.21.1-4.8.3345-universal.jar!twilightforest.init.TFItems.lambda$static$126 :: no attribute pattern
- `twilightforest:steeleaf_axe` — mods/[暮色森林] twilightforest-1.21.1-4.8.3345-universal.jar!twilightforest.init.TFItems.lambda$static$62 :: createAttributes(Tier,...) tier bonus unresolved; ctor_refs=TFToolMaterials.STEELEAF
- `twilightforest:steeleaf_sword` — mods/[暮色森林] twilightforest-1.21.1-4.8.3345-universal.jar!twilightforest.init.TFItems.lambda$static$59 :: createAttributes(Tier,...) tier bonus unresolved; ctor_refs=TFToolMaterials.STEELEAF
- `twilightforest:triple_bow` — mods/[暮色森林] twilightforest-1.21.1-4.8.3345-universal.jar!twilightforest.init.TFItems.lambda$static$125 :: no attribute pattern

## mod_jar_version_fallback（1）

weapons_master 指向的镜魂 JAR 版本与实例不一致，已按实例实际部署 JAR 解析

- `lensouls:dimensional_gun` — mods/lensouls-1.8.378.jar -> mods/lensouls-1.8.395.jar（按实例实际部署 JAR）

## mod_no_registration_lambda（22）

模组武器未在字节码中定位到物品注册 lambda（javap 静态未命中）

- `l2archery:froze_bow` — mods/[莱特兰-弓艺] l2archery-3.0.4.jar
- `l2archery:iron_bow` — mods/[莱特兰-弓艺] l2archery-3.0.4.jar
- `l2archery:starter_bow` — mods/[莱特兰-弓艺] l2archery-3.0.4.jar
- `l2complements:eternium_axe` — mods/[莱特兰-扩充] l2complements-3.1.3.jar
- `l2complements:eternium_sword` — mods/[莱特兰-扩充] l2complements-3.1.3.jar
- `l2complements:poseidite_axe` — mods/[莱特兰-扩充] l2complements-3.1.3.jar
- `l2complements:poseidite_sword` — mods/[莱特兰-扩充] l2complements-3.1.3.jar
- `l2complements:sculkium_axe` — mods/[莱特兰-扩充] l2complements-3.1.3.jar
- `l2complements:sculkium_sword` — mods/[莱特兰-扩充] l2complements-3.1.3.jar
- `l2complements:shulkerate_axe` — mods/[莱特兰-扩充] l2complements-3.1.3.jar
- `l2complements:shulkerate_sword` — mods/[莱特兰-扩充] l2complements-3.1.3.jar
- `l2complements:totemic_gold_axe` — mods/[莱特兰-扩充] l2complements-3.1.3.jar
- `l2complements:totemic_gold_sword` — mods/[莱特兰-扩充] l2complements-3.1.3.jar
- `legendary_monsters:axe_of_lightning1` — mods/[传奇怪物] legendary_monsters-2.2.4 MC 1.21.1.jar
- `legendary_monsters:axe_of_lightning2` — mods/[传奇怪物] legendary_monsters-2.2.4 MC 1.21.1.jar
- `legendary_monsters:axe_of_lightning3` — mods/[传奇怪物] legendary_monsters-2.2.4 MC 1.21.1.jar
- `legendary_monsters:ender_hammer` — mods/[传奇怪物] legendary_monsters-2.2.4 MC 1.21.1.jar
- `legendary_monsters:enderitium_sickle` — mods/[传奇怪物] legendary_monsters-2.2.4 MC 1.21.1.jar
- `legendary_monsters:sickle_of_harvest` — mods/[传奇怪物] legendary_monsters-2.2.4 MC 1.21.1.jar
- `legendary_monsters:spiky_spear` — mods/[传奇怪物] legendary_monsters-2.2.4 MC 1.21.1.jar
- `lrtactical:dagger` — mods/LesRaisins-Tactical-Equipements-1.21.1-0.4.3.jar
- `quark:hammer` — mods/[玩法][夸克] Quark-4.1-481.jar

## tacz_converted_mirror（5）

tacz-converted 同名 zip 与 tacz/ 原包 SHA-256 相同（镜像副本，无差异）

- `Cyber Armorer-1.1.5_for114-universal.zip` — 与 tacz/ 同名包 SHA-256 相同（镜像副本，无差异）
- `T.R.O.L-The Roar Of Loong V4-universal.zip` — 与 tacz/ 同名包 SHA-256 相同（镜像副本，无差异）
- `Tacz1.2.0-EMXRE-Refactor-Gunspack-v1.0.0-universal.zip` — 与 tacz/ 同名包 SHA-256 相同（镜像副本，无差异）
- `[NPGP3.2]Release-universal.zip` — 与 tacz/ 同名包 SHA-256 相同（镜像副本，无差异）
- `cataclysm_guns_1.0-universal.zip` — 与 tacz/ 同名包 SHA-256 相同（镜像副本，无差异）

## tacz_lua_script（86）

TaCZ 武器数据引用 Lua 脚本（正文未读取/未执行，数值为 JSON 静态面板，运行期可能被脚本改写）

- `cyber_armorer:carnage` — tacz/Cyber Armorer-1.1.5_for114-universal.zip!data/cyber_armorer/data/guns/carnage_data.json::script=cyber_armorer:carnage_logic
- `cyber_armorer:carnage_guts` — tacz/Cyber Armorer-1.1.5_for114-universal.zip!data/cyber_armorer/data/guns/carnage_guts_data.json::script=cyber_armorer:carnage_logic
- `cyber_armorer:grad` — tacz/Cyber Armorer-1.1.5_for114-universal.zip!data/cyber_armorer/data/guns/grad_data.json::script=cyber_armorer:grad_logic
- `cyber_armorer:grad_05` — tacz/Cyber Armorer-1.1.5_for114-universal.zip!data/cyber_armorer/data/guns/grad_05_data.json::script=cyber_armorer:grad_logic
- `cyber_armorer:grad_borzaya` — tacz/Cyber Armorer-1.1.5_for114-universal.zip!data/cyber_armorer/data/guns/grad_borzaya_data.json::script=cyber_armorer:grad_logic
- `cyber_armorer:grad_overwatch` — tacz/Cyber Armorer-1.1.5_for114-universal.zip!data/cyber_armorer/data/guns/grad_overwatch_data.json::script=cyber_armorer:grad_logic
- `cyber_armorer:grad_sparky` — tacz/Cyber Armorer-1.1.5_for114-universal.zip!data/cyber_armorer/data/guns/grad_sparky_data.json::script=cyber_armorer:grad_logic
- `cyber_armorer:m2038` — tacz/Cyber Armorer-1.1.5_for114-universal.zip!data/cyber_armorer/data/guns/m2038_data.json::script=cyber_armorer:m2038_logic
- `cyber_armorer:m2038_bloody_maria` — tacz/Cyber Armorer-1.1.5_for114-universal.zip!data/cyber_armorer/data/guns/m2038_bloody_maria_data.json::script=cyber_armorer:m2038_logic
- `cyber_armorer:m2038_the_headsman` — tacz/Cyber Armorer-1.1.5_for114-universal.zip!data/cyber_armorer/data/guns/m2038_the_headsman_data.json::script=cyber_armorer:m2038_logic
- `cyber_armorer:mantis_blade` — tacz/Cyber Armorer-1.1.5_for114-universal.zip!data/cyber_armorer/data/guns/mantis_blade_data.json::script=cyber_armorer:mantis_blade_logic
- `cyber_armorer:mantis_blade_maxtac` — tacz/Cyber Armorer-1.1.5_for114-universal.zip!data/cyber_armorer/data/guns/mantis_blade_maxtac_data.json::script=cyber_armorer:mantis_blade_logic
- `emx_re:draftsman` — tacz/Tacz1.2.0-EMXRE-Refactor-Gunspack-v1.0.0-universal.zip!data/emx_re/data/guns/draftsman_data.json::script=tacz:xmag_reload_logic
- `emx_re:pulse` — tacz/Tacz1.2.0-EMXRE-Refactor-Gunspack-v1.0.0-universal.zip!data/emx_re/data/guns/pulse_data.json::script=tacz:xmag_reload_logic
- `emx_re:re_ex416` — tacz/Tacz1.2.0-EMXRE-Refactor-Gunspack-v1.0.0-universal.zip!data/emx_re/data/guns/re_ex416_data.json::script=tacz:xmag_reload_logic
- `emx_re:rivet` — tacz/Tacz1.2.0-EMXRE-Refactor-Gunspack-v1.0.0-universal.zip!data/emx_re/data/guns/rivet_data.json::script=tacz:xmag_reload_logic
- `emx_re:umx32` — tacz/Tacz1.2.0-EMXRE-Refactor-Gunspack-v1.0.0-universal.zip!data/emx_re/data/guns/umx32_data.json::script=tacz:xmag_reload_logic
- `emx_re:xm07` — tacz/Tacz1.2.0-EMXRE-Refactor-Gunspack-v1.0.0-universal.zip!data/emx_re/data/guns/xm07_data.json::script=emx_re:noammo_xm07
- `exception_armorer:arc_maul` — tacz/ExceptionArmorer-EA16-v1.0.23-PhotoWanderer.zip!data/exception_armorer/data/guns/arc_maul_data.json::script=exception_armorer:arc_maul_logic
- `exception_armorer:blaze_force_greatsword` — tacz/ExceptionArmorer-EA16-v1.0.23-PhotoWanderer.zip!data/exception_armorer/data/guns/blaze_force_greatsword_data.json::script=exception_armorer:blaze_force_greatsword_logic
- `exception_armorer:breakthrough_mk1` — tacz/ExceptionArmorer-EA16-v1.0.23-PhotoWanderer.zip!data/exception_armorer/data/guns/breakthrough_mk1_data.json::script=exception_armorer:breakthrough_logic
- `exception_armorer:centumbrella_mk1` — tacz/ExceptionArmorer-EA16-v1.0.23-PhotoWanderer.zip!data/exception_armorer/data/guns/centumbrella_mk1_data.json::script=exception_armorer:centumbrella_mk1_logic
- `exception_armorer:composite_sword_mk1` — tacz/ExceptionArmorer-EA16-v1.0.23-PhotoWanderer.zip!data/exception_armorer/data/guns/composite_sword_mk1_data.json::script=exception_armorer:composite_sword_mk1_logic
- `exception_armorer:crescent_rose` — tacz/ExceptionArmorer-EA16-v1.0.23-PhotoWanderer.zip!data/exception_armorer/data/guns/crescent_rose_data.json::script=exception_armorer:crescent_rose_logic
- `exception_armorer:cruncher_mk1` — tacz/ExceptionArmorer-EA16-v1.0.23-PhotoWanderer.zip!data/exception_armorer/data/guns/cruncher_mk1_data.json::script=exception_armorer:cruncher_mk1_logic
- `exception_armorer:flame_thrower_mk1` — tacz/ExceptionArmorer-EA16-v1.0.23-PhotoWanderer.zip!data/exception_armorer/data/guns/flame_thrower_mk1_data.json::script=exception_armorer:flame_thrower_mk1_logic
- `exception_armorer:galvanic_rifle` — tacz/ExceptionArmorer-EA16-v1.0.23-PhotoWanderer.zip!data/exception_armorer/data/guns/galvanic_rifle_data.json::script=exception_armorer:galvanic_rifle_logic
- `exception_armorer:jumonji_yari_mk1` — tacz/ExceptionArmorer-EA16-v1.0.23-PhotoWanderer.zip!data/exception_armorer/data/guns/jumonji_yari_mk1_data.json::script=exception_armorer:jumonji_yari_mk1_logic
- `exception_armorer:losat_mk1` — tacz/ExceptionArmorer-EA16-v1.0.23-PhotoWanderer.zip!data/exception_armorer/data/guns/losat_mk1_data.json::script=exception_armorer:losat_mk1_logic
- `exception_armorer:paired_transonic_blades` — tacz/ExceptionArmorer-EA16-v1.0.23-PhotoWanderer.zip!data/exception_armorer/data/guns/paired_transonic_blades_data.json::script=exception_armorer:paired_transonic_blades_logic
- `exception_armorer:pump_shotgun_mk1` — tacz/ExceptionArmorer-EA16-v1.0.23-PhotoWanderer.zip!data/exception_armorer/data/guns/pump_shotgun_mk1_data.json::script=exception_armorer:pump_shotgun_mk1_logic
- `exception_armorer:tactical_bow` — tacz/ExceptionArmorer-EA16-v1.0.23-PhotoWanderer.zip!data/exception_armorer/data/guns/tactical_bow_data.json::script=exception_armorer:tactical_bow_logic
- `exception_armorer:thermal_katana_mk1` — tacz/ExceptionArmorer-EA16-v1.0.23-PhotoWanderer.zip!data/exception_armorer/data/guns/thermal_katana_mk1_data.json::script=exception_armorer:thermal_katana_mk1_logic
- `exception_armorer:twin_linked_hmg` — tacz/ExceptionArmorer-EA16-v1.0.23-PhotoWanderer.zip!data/exception_armorer/data/guns/twin_linked_hmg_data.json::script=exception_armorer:twin_linked_hmg_logic
- `pgp:ns20` — tacz/[NPGP3.2]Release-universal.zip!data/pgp/data/guns/ns20_data.json::script=pgp:scourge_logic
- `pgpre:z750` — tacz/[NPGP3.2]Release-universal.zip!data/pgpre/data/guns/z750_data.json::script=pgpre:z750_logic
- `tacz:ak12` — tacz/tacz_default_gun!data/tacz/data/guns/ak12_data.json::script=tacz:xmag_reload_logic
- `tacz:ak47` — tacz/tacz_default_gun!data/tacz/data/guns/ak47_data.json::script=tacz:xmag_reload_logic
- `tacz:ak74m` — tacz/tacz_default_gun!data/tacz/data/guns/ak74m_data.json::script=tacz:xmag_reload_logic
- `tacz:b93r` — tacz/tacz_default_gun!data/tacz/data/guns/b93r_data.json::script=tacz:xmag_reload_logic
- `tacz:db_short` — tacz/tacz_default_gun!data/tacz/data/guns/db_short_data.json::script=tacz:db_short_gun_logic
- `tacz:deagle` — tacz/tacz_default_gun!data/tacz/data/guns/deagle_data.json::script=tacz:xmag_reload_logic
- `tacz:deagle_golden` — tacz/tacz_default_gun!data/tacz/data/guns/deagle_golden_data.json::script=tacz:xmag_reload_logic
- `tacz:fn_fal` — tacz/tacz_default_gun!data/tacz/data/guns/fn_fal_data.json::script=tacz:xmag_reload_logic
- `tacz:g36k` — tacz/tacz_default_gun!data/tacz/data/guns/g36k_data.json::script=tacz:xmag_reload_logic
- `tacz:glock_17` — tacz/tacz_default_gun!data/tacz/data/guns/glock_17_data.json::script=tacz:xmag_reload_logic
- `tacz:hcar` — tacz/tacz_default_gun!data/tacz/data/guns/hcar_data.json::script=tacz:xmag_reload_logic
- `tacz:hk416d` — tacz/tacz_default_gun!data/tacz/data/guns/hk416d_data.json::script=tacz:xmag_reload_logic
- `tacz:hk_g3` — tacz/tacz_default_gun!data/tacz/data/guns/hk_g3_data.json::script=tacz:xmag_reload_logic
- `tacz:hk_mk23` — tacz/tacz_default_gun!data/tacz/data/guns/hk_mk23_data.json::script=tacz:hk_mk23_logic
- `tacz:hk_mp5a5` — tacz/tacz_default_gun!data/tacz/data/guns/hk_mp5a5_data.json::script=tacz:xmag_reload_logic
- `tacz:hk_mp7a1` — tacz/tacz_default_gun!data/tacz/data/guns/hk_mp7a1_data.json::script=tacz:xmag_reload_logic
- `tacz:kar98` — tacz/tacz_default_gun!data/tacz/data/guns/kar98_data.json::script=tacz:kar98_gun_logic
- `tacz:m1014` — tacz/tacz_default_gun!data/tacz/data/guns/m1014_data.json::script=tacz:m1014_gun_logic
- `tacz:m1866` — tacz/tacz_default_gun!data/tacz/data/guns/m1866_data.json::script=tacz:m1866_gun_logic
- `tacz:m1897` — tacz/tacz_default_gun!data/tacz/data/guns/m1897_data.json::script=tacz:m870_unload_gun_logic
- `tacz:m4a1` — tacz/tacz_default_gun!data/tacz/data/guns/m4a1_data.json::script=tacz:xmag_reload_logic
- `tacz:m870` — tacz/tacz_default_gun!data/tacz/data/guns/m870_data.json::script=tacz:m870_unload_gun_logic
- `tacz:mcx_spear_lt` — tacz/tacz_default_gun!data/tacz/data/guns/mcx_spear_lt_data.json::script=tacz:xmag_reload_logic
- `tacz:mk18` — tacz/tacz_default_gun!data/tacz/data/guns/mk18_data.json::script=tacz:xmag_reload_logic
- `tacz:qbz_191` — tacz/tacz_default_gun!data/tacz/data/guns/qbz_191_data.json::script=tacz:xmag_reload_logic
- `tacz:rpk` — tacz/tacz_default_gun!data/tacz/data/guns/rpk_data.json::script=tacz:xmag_reload_logic
- `tacz:scar_h` — tacz/tacz_default_gun!data/tacz/data/guns/scar_h_data.json::script=tacz:xmag_reload_logic
- `tacz:scar_l` — tacz/tacz_default_gun!data/tacz/data/guns/scar_l_data.json::script=tacz:xmag_reload_logic
- `tacz:scar_mk20` — tacz/tacz_default_gun!data/tacz/data/guns/scar_mk20_data.json::script=tacz:xmag_reload_logic
- `tacz:sks_tactical` — tacz/tacz_default_gun!data/tacz/data/guns/sks_tactical_data.json::script=tacz:xmag_reload_logic
- `tacz:spas_12` — tacz/tacz_default_gun!data/tacz/data/guns/spas_12_data.json::script=tacz:spas_12_gun_logic
- `tacz:spr15hb` — tacz/tacz_default_gun!data/tacz/data/guns/spr15hb_data.json::script=tacz:xmag_reload_logic
- `tacz:taurus943` — tacz/tacz_default_gun!data/tacz/data/guns/taurus943_data.json::script=tacz:taurus943_gun_logic
- `tacz:tec_9` — tacz/tacz_default_gun!data/tacz/data/guns/tec_9_data.json::script=tacz:xmag_reload_logic
- `tacz:timeless50` — tacz/tacz_default_gun!data/tacz/data/guns/timeless50_data.json::script=tacz:xmag_reload_logic
- `tacz:urgi` — tacz/tacz_default_gun!data/tacz/data/guns/urgi_data.json::script=tacz:xmag_reload_logic
- `tacz:vector45` — tacz/tacz_default_gun!data/tacz/data/guns/vector45_data.json::script=tacz:xmag_reload_logic
- `tacz_up:hk_g3_lv1` — tacz/T.R.O.L-The Roar Of Loong V4-universal.zip!data/tacz_up/data/guns/hk_g3_lv1_data.json::script=tacz:xmag_reload_logic
- `tacz_up:kar98_lv1` — tacz/T.R.O.L-The Roar Of Loong V4-universal.zip!data/tacz_up/data/guns/kar98_lv1_data.json::script=tacz:kar98_gun_logic
- `tacz_up:kar98_lv2` — tacz/T.R.O.L-The Roar Of Loong V4-universal.zip!data/tacz_up/data/guns/kar98_lv2_data.json::script=tacz:kar98_gun_logic
- `tacz_up:kar98_lv3` — tacz/T.R.O.L-The Roar Of Loong V4-universal.zip!data/tacz_up/data/guns/kar98_lv3_data.json::script=tacz:kar98_gun_logic
- `trol:ak47_lv1` — tacz/T.R.O.L-The Roar Of Loong V4-universal.zip!data/trol/data/guns/ak47_lv1_data.json::script=tacz:xmag_reload_logic
- `trol:djsq` — tacz/T.R.O.L-The Roar Of Loong V4-universal.zip!data/trol/data/guns/djsq_data.json::script=trol:safe
- `trol:djsq2` — tacz/T.R.O.L-The Roar Of Loong V4-universal.zip!data/trol/data/guns/djsq2_data.json::script=trol:safe
- `trol:m4a1_lv1` — tacz/T.R.O.L-The Roar Of Loong V4-universal.zip!data/trol/data/guns/m4a1_lv1_data.json::script=tacz:xmag_reload_logic
- `trol:m4a1_lv2` — tacz/T.R.O.L-The Roar Of Loong V4-universal.zip!data/trol/data/guns/m4a1_lv2_data.json::script=tacz:xmag_reload_logic
- `trol:m4a1_lv3` — tacz/T.R.O.L-The Roar Of Loong V4-universal.zip!data/trol/data/guns/m4a1_lv3_data.json::script=tacz:xmag_reload_logic
- `trol:m870s` — tacz/T.R.O.L-The Roar Of Loong V4-universal.zip!data/trol/data/guns/m870s_data.json::script=tacz:m870_gun_logic
- `trol:timeless50s` — tacz/T.R.O.L-The Roar Of Loong V4-universal.zip!data/trol/data/guns/timeless50s_data.json::script=tacz:xmag_reload_logic
- `trol:yb02` — tacz/T.R.O.L-The Roar Of Loong V4-universal.zip!data/trol/data/guns/yb02_data.json::script=tacz:vector45_gun_logic
