package com.plumejade.lensouls.entity;

import com.plumejade.lensouls.damage.ElementDamage;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.neoforged.fml.ModList;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * BOSS 虚影幻灵类型枚举（73 只：原有 13 只 ordinal 0..12 严禁变动 + 新增 60 只末尾追加 13..72）。
 * <p>
 * 全部借体生成统一走 {@link net.minecraft.core.registries.BuiltInRegistries#ENTITY_TYPE}，
 * 数值由 {@link PhantomRole}（定位原型）× {@link PhantomTier}（主线阶层）双轴决定。
 */
public enum BossPhantomType {

    // ========== 原有 13 只（ordinal 0..12，严禁调整顺序以防网络同步错位） ==========

    // 常规 BOSS（观察位：往后 7.5 格，往上 8.5 格）
    IGNIS("cataclysm", "ignis", ElementDamage.FIRE, 3.0f, false, 0xFF4500, 30, 7.5, 8.5, 8.0f, 6.0f,
            "com.github.L_Ender.cataclysm.entity.AnimationMonster.BossMonsters.Ignis_Entity",
            "com.github.L_Ender.cataclysm.init.ModEntities", "IGNIS",
            "cataclysm:textures/entity/ignis/ignis_idle_0.png",
            PhantomRole.BURST, PhantomTier.T3),
    CLOUD_GOLEM("legendary_monsters", "cloud_golem", ElementDamage.WATER, 1.5f, true, 0x87CEEB, 28, 7.5, 8.5, 6.0f, 5.0f,
            "net.miauczel.legendary_monsters.entity.AnimatedMonster.IAnimatedBoss.CloudGolem.Cloud_GolemEntity",
            "net.miauczel.legendary_monsters.entity.ModEntities", "Cloud_golem",
            "legendary_monsters:textures/entity/cloud_golem/cloud_golem.png",
            PhantomRole.CONTROLLER, PhantomTier.T3),
    POSSESSED_PALADIN("legendary_monsters", "posessed_paladin", ElementDamage.EARTH, 1.5f, false, 0x8B4513, 32, 7.5, 8.5, 10.0f, 5.0f,
            "net.miauczel.legendary_monsters.entity.AnimatedMonster.IAnimatedBoss.PossessedPaladin.PossessedPaladinEntity",
            "net.miauczel.legendary_monsters.entity.ModEntities", "Posessed_Paladin",
            "legendary_monsters:textures/entity/posessed_paladin/new_posessed_paladin.png",
            PhantomRole.BRAWLER, PhantomTier.T3),
    ENDER_GUARDIAN("cataclysm", "ender_guardian", ElementDamage.ENDER, 2.0f, false, 0x660099, 30, 7.5, 8.5, 12.0f, 7.0f,
            "com.github.L_Ender.cataclysm.entity.AnimationMonster.BossMonsters.Ender_Guardian_Entity",
            "com.github.L_Ender.cataclysm.init.ModEntities", "ENDER_GUARDIAN",
            "cataclysm:textures/entity/ender_guardian/new_ender_guardian.png",
            PhantomRole.BURST, PhantomTier.T4),
    // 大体型 BOSS（观察位：往后 12 格，往上 14 格）
    OBLITERATOR("legendary_monsters", "the_obliterator", ElementDamage.ENDER, 3.0f, false, 0x9933CC, 35, 12.0, 14.0, 15.0f, 8.0f,
            "net.miauczel.legendary_monsters.entity.AnimatedMonster.IAnimatedBoss.TheObliterator.TheObliteratorEntity",
            "net.miauczel.legendary_monsters.entity.ModEntities", "THE_OBLITERATOR",
            "legendary_monsters:textures/entity/the_warped_one/the_warped_one.png",
            PhantomRole.APEX, PhantomTier.T4),
    NETHERITE_MONSTROSITY("cataclysm", "netherite_monstrosity", ElementDamage.EARTH, 1.2f, false, 0xCC6600, 34, 12.0, 14.0, 20.0f, 8.0f,
            "com.github.L_Ender.cataclysm.entity.InternalAnimationMonster.IABossMonsters.NewNetherite_Monstrosity.Netherite_Monstrosity_Entity",
            "com.github.L_Ender.cataclysm.init.ModEntities", "NETHERITE_MONSTROSITY",
            "cataclysm:textures/entity/monstrosity/netherite_monstrosity.png",
            PhantomRole.BURST, PhantomTier.T2),
    HYDRA("twilightforest", "hydra", ElementDamage.FIRE, 1.0f, false, 0xFF4500, 30,
            12.0, 14.0, 6.0f, 5.0f,
            "twilightforest.entity.boss.Hydra",
            "twilightforest.init.TFEntities", "HYDRA",
            "twilightforest:textures/entity/hydra4.png",
            PhantomRole.BURST, PhantomTier.T1),
    KNIGHT_PHANTOM("twilightforest", "knight_phantom", ElementDamage.ENDER, 1.0f, false, 0x888888, 30,
            7.5, 8.5, 6.0f, 5.0f,
            "twilightforest.entity.boss.KnightPhantom",
            "twilightforest.init.TFEntities", "KNIGHT_PHANTOM",
            "twilightforest:textures/entity/phantomskeleton.png",
            PhantomRole.SKIRMISHER, PhantomTier.T1),
    ALPHA_YETI("twilightforest", "alpha_yeti", ElementDamage.WATER, 1.0f, false, 0x4fc3f7, 30,
            7.5, 8.5, 6.0f, 5.0f,
            "twilightforest.entity.boss.AlphaYeti",
            "twilightforest.init.TFEntities", "ALPHA_YETI",
            "twilightforest:textures/entity/yetialpha.png",
            PhantomRole.CONTROLLER, PhantomTier.T1),
    NAGA("twilightforest", "naga", ElementDamage.EARTH, 1.0f, false, 0xCC6600, 30,
            7.5, 8.5, 6.0f, 5.0f,
            "twilightforest.entity.boss.Naga",
            "twilightforest.init.TFEntities", "NAGA",
            "twilightforest:textures/entity/nagahead.png",
            PhantomRole.BRAWLER, PhantomTier.T1),
    LAVA_EATER("legendary_monsters", "lava_eater", ElementDamage.FIRE, 1.2f, false, 0xFF4500, 28,
            7.5, 8.5, 8.0f, 5.0f,
            "net.miauczel.legendary_monsters.entity.AnimatedMonster.Mobs.Lava_eaterEntity",
            "net.miauczel.legendary_monsters.entity.ModEntities", "Lava_eater",
            "legendary_monsters:textures/entity/lava_eater.png",
            PhantomRole.BRAWLER, PhantomTier.T1),
    THE_LEVIATHAN("cataclysm", "the_leviathan", ElementDamage.ENDER, 2.5f, false, 0x660099, 35,
            12.0, 14.0, 15.0f, 8.0f,
            "com.github.L_Ender.cataclysm.entity.AnimationMonster.BossMonsters.The_Leviathan.The_Leviathan_Entity",
            "com.github.L_Ender.cataclysm.init.ModEntities", "THE_LEVIATHAN",
            "cataclysm:textures/entity/leviathan/the_leviathan.png",
            PhantomRole.APEX, PhantomTier.T3),
    SCYLLA("cataclysm", "scylla", ElementDamage.WATER, 1.8f, false, 0x4fc3f7, 32,
            7.5, 8.5, 10.0f, 6.0f,
            "com.github.L_Ender.cataclysm.entity.InternalAnimationMonster.IABossMonsters.Scylla.Scylla_Entity",
            "com.github.L_Ender.cataclysm.init.ModEntities", "SCYLLA",
            "cataclysm:textures/entity/scylla/scylla_no_snake.png",
            PhantomRole.CONTROLLER, PhantomTier.T2),

    // ========== 新增 60 只（ordinal 13..72，统一 BuiltInRegistries.ENTITY_TYPE 直造） ==========

    // -- 灾变（cataclysm, 3） --
    THE_HARBINGER("cataclysm", "the_harbinger", ElementDamage.FIRE,
            "com.github.L_Ender.cataclysm.entity.AnimationMonster.BossMonsters.The_Harbinger_Entity",
            "cataclysm:textures/entity/harbinger/the_harbinger.png",
            PhantomRole.BURST, PhantomTier.T2),
    ANCIENT_REMNANT("cataclysm", "ancient_remnant", ElementDamage.EARTH,
            "com.github.L_Ender.cataclysm.entity.InternalAnimationMonster.IABossMonsters.Ancient_Remnant.Ancient_Remnant_Entity",
            "cataclysm:textures/entity/ancient_remnant/ancient_remnant.png",
            PhantomRole.BRAWLER, PhantomTier.T2),
    MALEDICTUS("cataclysm", "maledictus", ElementDamage.EARTH,
            "com.github.L_Ender.cataclysm.entity.InternalAnimationMonster.IABossMonsters.Maledictus.Maledictus_Entity",
            "cataclysm:textures/entity/maledictus/maledictus_armor.png",
            PhantomRole.BRAWLER, PhantomTier.T2),

    // -- 暮色森林（twilightforest, 4） --
    LICH("twilightforest", "lich", ElementDamage.ENDER,
            "twilightforest.entity.boss.Lich",
            "twilightforest:textures/entity/twilightlich64.png",
            PhantomRole.CONTROLLER, PhantomTier.T1),
    MINOSHROOM("twilightforest", "minoshroom", ElementDamage.EARTH,
            "twilightforest.entity.boss.Minoshroom",
            "twilightforest:textures/entity/minoshroomtaur.png",
            PhantomRole.BRAWLER, PhantomTier.T1),
    UR_GHAST("twilightforest", "ur_ghast", ElementDamage.FIRE,
            "twilightforest.entity.boss.UrGhast",
            "twilightforest:textures/entity/towerboss.png",
            PhantomRole.BURST, PhantomTier.T1),
    SNOW_QUEEN("twilightforest", "snow_queen", ElementDamage.WATER,
            "twilightforest.entity.boss.SnowQueen",
            "twilightforest:textures/entity/snowqueen.png",
            PhantomRole.CONTROLLER, PhantomTier.T1),

    // -- 永恒星光（eternal_starlight, 3） --
    THE_GATEKEEPER("eternal_starlight", "the_gatekeeper", ElementDamage.ENDER,
            "cn.leolezury.eternalstarlight.common.entity.living.boss.gatekeeper.TheGatekeeper",
            "eternal_starlight:textures/entity/the_gatekeeper.png",
            PhantomRole.SKIRMISHER, PhantomTier.T1),
    STARLIGHT_GOLEM("eternal_starlight", "starlight_golem", ElementDamage.EARTH,
            "cn.leolezury.eternalstarlight.common.entity.living.boss.golem.StarlightGolem",
            "eternal_starlight:textures/entity/starlight_golem/starlight_golem.png",
            PhantomRole.CONTROLLER, PhantomTier.T1),
    LUNAR_MONSTROSITY("eternal_starlight", "lunar_monstrosity", ElementDamage.ENDER,
            "cn.leolezury.eternalstarlight.common.entity.living.boss.monstrosity.LunarMonstrosity",
            "eternal_starlight:textures/entity/lunar_monstrosity.png",
            PhantomRole.BRAWLER, PhantomTier.T1),

    // -- 传奇怪物（legendary_monsters, 12） --
    WITHERED_ABOMINATION("legendary_monsters", "withered_abomination", ElementDamage.FIRE,
            "net.miauczel.legendary_monsters.entity.AnimatedMonster.Mobs.Withered_AbominationEntity",
            "legendary_monsters:textures/entity/withered_abomination/withered_abomination.png",
            PhantomRole.BRAWLER, PhantomTier.T1),
    RESURRECTED_KNIGHT("legendary_monsters", "resurrected_knight", ElementDamage.ENDER,
            "net.miauczel.legendary_monsters.entity.AnimatedMonster.Mobs.CollapsedKingdom.ResurrectedKnight.ResurrectedKnightEntity",
            "legendary_monsters:textures/entity/resurrected_knight/helmet.png",
            PhantomRole.BRAWLER, PhantomTier.T2),
    OVERGROWN_COLOSSUS("legendary_monsters", "overgrown_colossus", ElementDamage.EARTH,
            "net.miauczel.legendary_monsters.entity.AnimatedMonster.Mobs.Overgrown_colossusEntity",
            "legendary_monsters:textures/entity/overgrown_colosuss/overgrown_colossus.png",
            PhantomRole.CONTROLLER, PhantomTier.T1),
    SKELETOSAURUS("legendary_monsters", "skeletosaurus", ElementDamage.EARTH,
            "net.miauczel.legendary_monsters.entity.AnimatedMonster.Mobs.SkeletosaurusEntity",
            "legendary_monsters:textures/entity/skeletosaurus_new5.png",
            PhantomRole.BRAWLER, PhantomTier.T1),
    ANCIENT_GUARDIAN("legendary_monsters", "ancient_guardian", ElementDamage.EARTH,
            "net.miauczel.legendary_monsters.entity.AnimatedMonster.Mobs.AncientStronghold.Ancient_GuardianEntity",
            "legendary_monsters:textures/entity/ancient_guardian/ancient_guardian.png",
            PhantomRole.BRAWLER, PhantomTier.T1),
    SHULKER_MIMIC("legendary_monsters", "shulker_mimic", ElementDamage.ENDER,
            "net.miauczel.legendary_monsters.entity.AnimatedMonster.Mobs.ShulkerTower.Shulker_MimicEntity",
            "legendary_monsters:textures/entity/shulker_mimic/shulker_mimic.png",
            PhantomRole.CONTROLLER, PhantomTier.T4),
    DUNE_SENTINEL("legendary_monsters", "dune_sentinel", ElementDamage.EARTH,
            "net.miauczel.legendary_monsters.entity.AnimatedMonster.Mobs.RuinedPyramid.DuneSentinelEntity",
            "legendary_monsters:textures/entity/dune_sentinel/dune_sentinel.png",
            PhantomRole.SKIRMISHER, PhantomTier.T1),
    FROSTBITTEN_GOLEM("legendary_monsters", "frostbitten_golem", ElementDamage.WATER,
            "net.miauczel.legendary_monsters.entity.AnimatedMonster.Mobs.Frostbitten_GolemEntity",
            "legendary_monsters:textures/entity/frostbitten_golem/frostbitten_golem.png",
            PhantomRole.CONTROLLER, PhantomTier.T1),
    BEHEADED_KNIGHT("legendary_monsters", "beheaded_knight", ElementDamage.ENDER,
            "net.miauczel.legendary_monsters.entity.AnimatedMonster.Mobs.CollapsedKingdom.BeheadedKnight.BeheadedKnightEntity",
            "legendary_monsters:textures/entity/beheaded_knight/beheaded_knight.png",
            PhantomRole.SKIRMISHER, PhantomTier.T2),
    ANNIHILATION_PURSUER("legendary_monsters", "annihilation_pursuer", ElementDamage.ENDER,
            "net.miauczel.legendary_monsters.entity.AnimatedMonster.Mobs.SpaceStation.Flameborn.AnnihilationPursuer.AnnihilationPursuerEntity",
            "legendary_monsters:textures/entity/flameborn/annihilation_pursuer/annihilation_pursuer.png",
            PhantomRole.BURST, PhantomTier.T4),
    ENDERSENT("legendary_monsters", "endersent", ElementDamage.ENDER,
            "net.miauczel.legendary_monsters.entity.AnimatedMonster.Mobs.Chorusling.EndersentEntity",
            "legendary_monsters:textures/entity/endersent6.png",
            PhantomRole.BRAWLER, PhantomTier.T4),
    FRACTURED_APOSTLE("legendary_monsters", "fractured_apostle", ElementDamage.ENDER,
            "net.miauczel.legendary_monsters.entity.AnimatedMonster.Mobs.CollapsedKingdom.Fractured.FracturedApostleEntity",
            "legendary_monsters:textures/entity/fractured_apostle/fractured_apostle.png",
            PhantomRole.SKIRMISHER, PhantomTier.T2),

    // -- The Sift（the_sift, 1） --
    MONARCH("the_sift", "monarch", ElementDamage.ENDER,
            "mielon.thesift.entity.MonarchEntity",
            "the_sift:textures/entity/monarch/monarch.png",
            PhantomRole.BRAWLER, PhantomTier.T1),

    // -- 汇流来世（confluence, 9） --
    KING_SLIME("confluence", "king_slime", ElementDamage.WATER,
            "org.confluence.mod.common.entity.boss.KingSlime",
            "confluence:textures/entity/slime/slime_blue.png",
            PhantomRole.SKIRMISHER, PhantomTier.T1),
    EYE_OF_CTHULHU("confluence", "eye_of_cthulhu", ElementDamage.ENDER,
            "org.confluence.mod.common.entity.boss.EyeOfCthulhu",
            "confluence:textures/entity/boss/eye_of_cthulhu.png",
            PhantomRole.SKIRMISHER, PhantomTier.T2),
    EATER_OF_WORLDS("confluence", "eater_of_worlds", ElementDamage.EARTH,
            "org.confluence.mod.common.entity.boss.EaterOfWorlds",
            "confluence:textures/entity/boss/eater_of_worlds.png",
            PhantomRole.BRAWLER, PhantomTier.T2),
    BRAIN_OF_CTHULHU("confluence", "brain_of_cthulhu", ElementDamage.ENDER,
            "org.confluence.mod.common.entity.boss.BrainOfCthulhu",
            "confluence:textures/entity/boss/brain_of_cthulhu.png",
            PhantomRole.CONTROLLER, PhantomTier.T2),
    WALL_OF_FLESH("confluence", "wall_of_flesh", ElementDamage.FIRE,
            "org.confluence.mod.common.entity.boss.WallOfFlesh",
            "confluence:textures/entity/boss/wall_of_flesh.png",
            PhantomRole.BURST, PhantomTier.T2),
    HILL_OF_FLESH("confluence", "hill_of_flesh", ElementDamage.FIRE,
            "org.confluence.mod.common.entity.boss.HillOfFlesh",
            "confluence:textures/entity/boss/hill_of_flesh.png",
            PhantomRole.BURST, PhantomTier.T2),
    QUEEN_BEE("confluence", "queen_bee", ElementDamage.EARTH,
            "org.confluence.mod.common.entity.boss.QueenBee",
            "confluence:textures/entity/boss/queen_bee.png",
            PhantomRole.SKIRMISHER, PhantomTier.T2),
    SKELETRON("confluence", "skeletron", ElementDamage.ENDER,
            "org.confluence.mod.common.entity.boss.Skeletron",
            "confluence:textures/entity/boss/skeletron.png",
            PhantomRole.BRAWLER, PhantomTier.T2),
    DEERCLOPS("confluence", "deerclops", ElementDamage.WATER,
            "org.confluence.mod.common.entity.boss.DeerClops",
            "confluence:textures/entity/boss/deerclops.png",
            PhantomRole.CONTROLLER, PhantomTier.T2),

    // -- 辐射荒原（radiation_zone_reborn, 3） --
    DECAYED_TOTEM("radiation_zone_reborn", "decayed_totem", ElementDamage.EARTH,
            "net.mayoi.radiationzonereborn.entity.DecayedTotemEntity",
            "radiation_zone_reborn:textures/entities/decayed_totem.png",
            PhantomRole.CONTROLLER, PhantomTier.T2),
    SANDSTONE_WITHER("radiation_zone_reborn", "sandstone_wither", ElementDamage.EARTH,
            "net.mayoi.radiationzonereborn.entity.SandstoneWitherEntity",
            "radiation_zone_reborn:textures/entities/sandstone_wither.png",
            PhantomRole.BRAWLER, PhantomTier.T2),
    WASTELANDS_TYRANT("radiation_zone_reborn", "wastelands_tyrant", ElementDamage.FIRE,
            "net.mayoi.radiationzonereborn.entity.WastelandsTyrantEntity",
            "radiation_zone_reborn:textures/entities/wastelands_tyrant.png",
            PhantomRole.BURST, PhantomTier.T2),

    // -- 阿撒泻勒（netherman, 2） --
    AZAZEL("netherman", "azazel", ElementDamage.FIRE,
            "com.benji.netherman.common.entity.AzazelEntity",
            "netherman:textures/entity/azazel.png",
            PhantomRole.BURST, PhantomTier.T2),
    AZAZEL_HUMAN("netherman", "azazel_human", ElementDamage.FIRE,
            "com.benji.netherman.common.entity.AzazelHumanEntity",
            "netherman:textures/entity/azazel_human.png",
            PhantomRole.BRAWLER, PhantomTier.T2),

    // -- 派蒙之怒（wrathofpaimon, 1） --
    PAIMON("wrathofpaimon", "paimon", ElementDamage.FIRE,
            "com.github.wal_bos.wrathofpaimon.paimon.entity.PaimonEntity",
            "wrathofpaimon:textures/entity/paimon.png",
            PhantomRole.CONTROLLER, PhantomTier.T2),

    // -- 幽邃黑暗（deeperdarker, 1） --
    STALKER("deeperdarker", "stalker", ElementDamage.ENDER,
            "com.kyanite.deeperdarker.content.entities.Stalker",
            "deeperdarker:textures/entity/stalker.png",
            PhantomRole.SKIRMISHER, PhantomTier.T3),

    // -- Harsh Encounters（harsh_encounters, 2） --
    VOLTAIC_STORM_ELEMENTAL("harsh_encounters", "voltaic_storm_elemental", ElementDamage.FIRE,
            "net.mcreator.harshencounters.entity.VoltaicStormElementalEntity",
            "harsh_encounters:textures/entities/voltaicstormelemental.png",
            PhantomRole.CONTROLLER, PhantomTier.T3),
    DEVISER("harsh_encounters", "deviser", ElementDamage.FIRE,
            "net.mcreator.harshencounters.entity.DeviserEntity",
            "harsh_encounters:textures/entities/devisertexture2.png",
            PhantomRole.APEX, PhantomTier.T3),

    // -- Blackey 主线（thedecay, 5） --
    THE_DECAY("thedecay", "the_decay", ElementDamage.ENDER,
            "com.thedecay.entity.TheDecayEntity",
            "thedecay:textures/entity/the_decay.png",
            PhantomRole.BRAWLER, PhantomTier.T3),
    SYLVANETH("thedecay", "sylvaneth", ElementDamage.WATER,
            "com.thedecay.entity.sylvaneth.SylvanethEntity",
            "thedecay:textures/entity/sylvaneth.png",
            PhantomRole.CONTROLLER, PhantomTier.T3),
    MIRROR_OF_RANCOR("thedecay", "mirror_of_rancor", ElementDamage.ENDER,
            "com.thedecay.entity.mirror.MirrorOfRancorEntity",
            "thedecay:textures/entity/mirror_butterfly.png",
            PhantomRole.CONTROLLER, PhantomTier.T3),
    LUNA("thedecay", "luna", ElementDamage.WATER,
            "com.thedecay.entity.boss.luna.LunaEntity",
            "thedecay:textures/entity/luna.png",
            PhantomRole.BRAWLER, PhantomTier.T3),
    BLACK("thedecay", "black", ElementDamage.FIRE,
            "com.thedecay.entity.boss.black.BlackEntity",
            "thedecay:textures/entity/black.png",
            PhantomRole.APEX, PhantomTier.T4),

    // -- 神明吞噬者（dog, 1） --
    DEVOURER_HEAD("dog", "devourer_head", ElementDamage.ENDER,
            "it.yuruni.dog.entity.boss.DevourerHeadEntity",
            "dog:textures/entity/devourer_of_gods.png",
            PhantomRole.APEX, PhantomTier.T4),

    // -- 原版（minecraft, 4） --
    ENDER_DRAGON("minecraft", "ender_dragon", ElementDamage.ENDER,
            "net.minecraft.world.entity.boss.enderdragon.EnderDragon",
            "minecraft:textures/entity/enderdragon/dragon.png",
            PhantomRole.APEX, PhantomTier.T4),
    WARDEN("minecraft", "warden", ElementDamage.ENDER,
            "net.minecraft.world.entity.monster.warden.Warden",
            "minecraft:textures/entity/warden/warden.png",
            PhantomRole.CONTROLLER, PhantomTier.T3),
    WITHER("minecraft", "wither", ElementDamage.ENDER,
            "net.minecraft.world.entity.boss.wither.WitherBoss",
            "minecraft:textures/entity/wither/wither.png",
            PhantomRole.BURST, PhantomTier.T3),
    ELDER_GUARDIAN("minecraft", "elder_guardian", ElementDamage.WATER,
            "net.minecraft.world.entity.monster.ElderGuardian",
            "minecraft:textures/entity/guardian_elder.png",
            PhantomRole.CONTROLLER, PhantomTier.T2),

    // -- 首领崛起（block_factorys_bosses, 5） --
    INFERNAL_DRAGON("block_factorys_bosses", "infernal_dragon", ElementDamage.FIRE,
            "net.unusual.block_factorys_bosses.entity.boss.dragon.boss.InfernalDragonEntity",
            "block_factorys_bosses:textures/entity/dragon_phase1.png",
            PhantomRole.BURST, PhantomTier.T2),
    SANDWORM("block_factorys_bosses", "sandworm", ElementDamage.EARTH,
            "net.unusual.block_factorys_bosses.entity.boss.sandworm.SandwormEntity",
            "block_factorys_bosses:textures/entity/sandworm.png",
            PhantomRole.BRAWLER, PhantomTier.T2),
    KRAKEN("block_factorys_bosses", "kraken", ElementDamage.WATER,
            "net.unusual.block_factorys_bosses.entity.boss.kraken.KrakenEntity",
            "block_factorys_bosses:textures/entity/kraken.png",
            PhantomRole.CONTROLLER, PhantomTier.T2),
    YETI("block_factorys_bosses", "yeti", ElementDamage.WATER,
            "net.unusual.block_factorys_bosses.entity.boss.yeti.YetiEntity",
            "block_factorys_bosses:textures/entity/yeti_boss.png",
            PhantomRole.BRAWLER, PhantomTier.T1),
    UNDERWORLD_KNIGHT("block_factorys_bosses", "underworld_knight", ElementDamage.EARTH,
            "net.unusual.block_factorys_bosses.entity.boss.knight.UnderworldKnightEntity",
            "block_factorys_bosses:textures/entity/knight_boss.png",
            PhantomRole.BRAWLER, PhantomTier.T3),

    // -- 逆卡巴拉：觉醒（fdbosses, 3） --
    CHESED("fdbosses", "chesed", ElementDamage.WATER,
            "com.finderfeed.fdbosses.content.entities.chesed_boss.ChesedEntity",
            "fdbosses:textures/entities/chesed.png",
            PhantomRole.APEX, PhantomTier.T4),
    MALKUTH("fdbosses", "malkuth", ElementDamage.EARTH,
            "com.finderfeed.fdbosses.content.entities.malkuth_boss.MalkuthEntity",
            "fdbosses:textures/entities/malkuth/malkuth.png",
            PhantomRole.APEX, PhantomTier.T4),
    GEBURAH("fdbosses", "geburah", ElementDamage.FIRE,
            "com.finderfeed.fdbosses.content.entities.geburah.GeburahEntity",
            "fdbosses:textures/entities/geburah/geburah.png",
            PhantomRole.APEX, PhantomTier.T4),

    // -- Archaion（archaion, 1） --
    LAST_OF_DEEPSLATE("archaion", "last_of_deepslate", ElementDamage.ENDER,
            "com.ratrod.archaion.entities.LastOfDeepslate",
            "archaion:textures/entity/last_of_deepslate.png",
            PhantomRole.BRAWLER, PhantomTier.T3);

    // ========== 定位原型 × 主线阶层 ==========

    public enum PhantomRole {
        BURST(18, 135, 1.40f, 90.0f, 12.0f, "tooltip.lensouls.phantom.role.burst"),
        BRAWLER(28, 105, 1.10f, 60.0f, 10.0f, "tooltip.lensouls.phantom.role.brawler"),
        CONTROLLER(36, 85, 0.85f, 45.0f, 14.0f, "tooltip.lensouls.phantom.role.controller"),
        SKIRMISHER(20, 60, 0.90f, 40.0f, 8.0f, "tooltip.lensouls.phantom.role.skirmisher"),
        APEX(35, 165, 1.55f, 130.0f, 16.0f, "tooltip.lensouls.phantom.role.apex");

        private final int durationSeconds;
        private final int cooldownSeconds;
        private final float dmgMult;
        private final float aoeBase;
        private final float aoeRadius;
        private final String translationKey;

        PhantomRole(int durationSeconds, int cooldownSeconds, float dmgMult, float aoeBase, float aoeRadius, String translationKey) {
            this.durationSeconds = durationSeconds;
            this.cooldownSeconds = cooldownSeconds;
            this.dmgMult = dmgMult;
            this.aoeBase = aoeBase;
            this.aoeRadius = aoeRadius;
            this.translationKey = translationKey;
        }

        public int durationSeconds() { return durationSeconds; }
        public int cooldownSeconds() { return cooldownSeconds; }
        public float dmgMult() { return dmgMult; }
        public float aoeBase() { return aoeBase; }
        public float aoeRadius() { return aoeRadius; }
        public String translationKey() { return translationKey; }
    }

    public enum PhantomTier {
        T1(0.85f, 0.85f, 1.0f),
        T2(1.00f, 1.00f, 1.2f),
        T3(1.18f, 1.20f, 1.5f),
        T4(1.35f, 1.40f, 2.5f);

        private final float dmgMult;
        private final float aoeMult;
        private final float defaultSoulMult;

        PhantomTier(float dmgMult, float aoeMult, float defaultSoulMult) {
            this.dmgMult = dmgMult;
            this.aoeMult = aoeMult;
            this.defaultSoulMult = defaultSoulMult;
        }

        public float dmgMult() { return dmgMult; }
        public float aoeMult() { return aoeMult; }
        public float defaultSoulMult() { return defaultSoulMult; }
    }

    // ========== 字段 ==========

    private final String modId;
    private final String entityRegistryName;
    private final ResourceLocation entityTypeId;
    private final ElementDamage element;
    private final float damageMultiplier;
    private final boolean applySlowness;
    private final int color;
    private final int skillTick;
    private final double spectatorBack;
    private final double spectatorUp;
    private final float skillDamage;
    private final float skillRadius;
    private final String className;
    private final String modEntitiesClass;
    private final String entityTypeFieldName;
    private final String texturePath;
    private final PhantomRole role;
    private final PhantomTier tier;
    private final String itemId;
    private final String descriptionId;

    // ========== 静态查询映射 ==========

    private static final Map<String, BossPhantomType> CLASS_NAME_TO_TYPE = new ConcurrentHashMap<>();
    private static final Map<String, ResourceLocation> CLASS_NAME_TO_TEXTURE = new HashMap<>();
    private static final Map<String, Integer> CLASS_NAME_TO_COLOR = new HashMap<>();
    private static final Map<ResourceLocation, BossPhantomType> ENTITY_ID_TO_TYPE = new HashMap<>();
    private static final Map<String, BossPhantomType> DESC_ID_TO_TYPE = new HashMap<>();

    private static volatile boolean mapsInitialized = false;

    private static void initMaps() {
        if (mapsInitialized) return;
        synchronized (BossPhantomType.class) {
            if (mapsInitialized) return;
            for (BossPhantomType t : values()) {
                ENTITY_ID_TO_TYPE.put(t.entityTypeId, t);
                DESC_ID_TO_TYPE.put(t.descriptionId, t);
                if (!t.className.isEmpty()) {
                    CLASS_NAME_TO_TYPE.put(t.className, t);
                    CLASS_NAME_TO_TEXTURE.put(t.className, ResourceLocation.parse(t.texturePath));
                    CLASS_NAME_TO_COLOR.put(t.className, t.color);
                }
            }
            mapsInitialized = true;
        }
    }

    private static int defaultColorFor(ElementDamage element) {
        return switch (element) {
            case FIRE -> 0xFF4500;
            case WATER -> 0x4FC3F7;
            case EARTH -> 0x8B6B3F;
            case ENDER -> 0x9933CC;
            default -> 0xFFFFFF;
        };
    }

    // ========== 构造器 ==========

    /** 新增 60 只简写构造器（统一 BuiltInRegistries.ENTITY_TYPE 直造） */
    BossPhantomType(String modId, String entityRegistryName, ElementDamage element,
                    String className, String texturePath,
                    PhantomRole role, PhantomTier tier) {
        this(modId, entityRegistryName, element, tier.defaultSoulMult(),
                role == PhantomRole.CONTROLLER && element == ElementDamage.WATER,
                defaultColorFor(element), 30,
                role == PhantomRole.APEX ? 12.0 : 7.5,
                role == PhantomRole.APEX ? 14.0 : 8.5,
                role.aoeBase(), role.aoeRadius(),
                className, "", "", texturePath,
                role, tier);
    }

    BossPhantomType(String modId, String entityRegistryName, ElementDamage element,
                    float damageMultiplier, boolean applySlowness, int color, int skillTick,
                    double spectatorBack, double spectatorUp, float skillDamage, float skillRadius,
                    String className, String modEntitiesClass, String entityTypeFieldName, String texturePath,
                    PhantomRole role, PhantomTier tier) {
        this.modId = modId;
        this.entityRegistryName = entityRegistryName;
        this.entityTypeId = ResourceLocation.fromNamespaceAndPath(modId, entityRegistryName);
        this.element = element;
        this.damageMultiplier = damageMultiplier;
        this.applySlowness = applySlowness;
        this.color = color;
        this.skillTick = skillTick;
        this.spectatorBack = spectatorBack;
        this.spectatorUp = spectatorUp;
        this.skillDamage = skillDamage;
        this.skillRadius = skillRadius;
        this.className = className;
        this.modEntitiesClass = modEntitiesClass;
        this.entityTypeFieldName = entityTypeFieldName;
        this.texturePath = texturePath;
        this.role = role;
        this.tier = tier;
        this.itemId = this.name().toLowerCase(Locale.ROOT) + "_soul";
        this.descriptionId = "item.lensouls." + this.itemId;
    }

    // ========== 属性查询 ==========

    public String getModId()                   { return modId; }
    public String getEntityRegistryName()      { return entityRegistryName; }
    public ResourceLocation getEntityTypeId()  { return entityTypeId; }
    public ElementDamage getElement()          { return element; }
    public float getDamageMultiplier()         { return damageMultiplier; }
    public boolean shouldApplySlowness()       { return applySlowness; }
    public int getColor()                      { return color; }
    public int getSkillTick()                  { return skillTick; }
    public double getSpectatorBack()           { return spectatorBack; }
    public double getSpectatorUp()             { return spectatorUp; }
    public float getSkillDamage()              { return skillDamage; }
    public float getSkillRadius()              { return skillRadius; }
    public String getClassName()               { return className; }
    public String getModEntitiesClass()        { return modEntitiesClass; }
    public String getEntityTypeFieldName()     { return entityTypeFieldName; }
    public String getTexturePath()             { return texturePath; }
    public PhantomRole getRole()               { return role; }
    public PhantomTier getTier()               { return tier; }
    public int getBaseDurationSeconds()        { return role.durationSeconds(); }
    public int getBaseCooldownSeconds()        { return role.cooldownSeconds(); }
    public String getItemId()                  { return itemId; }
    public String getDescriptionId()           { return descriptionId; }

    /** 该 BOSS 的所属模组是否已加载（原版 minecraft 恒为 true） */
    public boolean isModLoaded() {
        return "minecraft".equals(modId) || ModList.get().isLoaded(modId);
    }

    /** 获取对应元素的镜魂 DoT 效果 Holder（BOSS 镜魂激活施加的效果） */
    public Holder<MobEffect> getEffectHolder() {
        return com.plumejade.lensouls.effect.SoulDotEffect.getEffectForElement(element);
    }

    public int getAmplifier() {
        if (damageMultiplier >= 2.5f) return 4;
        if (damageMultiplier >= 2.0f) return 3;
        if (damageMultiplier >= 1.5f) return 2;
        if (damageMultiplier >= 1.2f) return 1;
        return 0;
    }

    // ========== 静态工具方法 ==========

    public static boolean isPhantomClassName(String className) {
        initMaps();
        return CLASS_NAME_TO_TYPE.containsKey(className);
    }

    public static ResourceLocation getTextureForClass(String className) {
        initMaps();
        return CLASS_NAME_TO_TEXTURE.get(className);
    }

    public static int getColorForClass(String className) {
        initMaps();
        Integer c = CLASS_NAME_TO_COLOR.get(className);
        return c != null ? (0xFF << 24) | c : 0xFFFFFFFF;
    }

    public static BossPhantomType getTypeForClass(String className) {
        initMaps();
        return CLASS_NAME_TO_TYPE.get(className);
    }

    public static BossPhantomType fromEntityId(ResourceLocation id) {
        if (id == null) return null;
        initMaps();
        return ENTITY_ID_TO_TYPE.get(id);
    }

    public static BossPhantomType fromEntityId(String id) {
        if (id == null || id.isEmpty()) return null;
        return fromEntityId(ResourceLocation.tryParse(id));
    }

    /** 根据物品 descriptionId（如 item.lensouls.ignis_soul）查找 BOSS 类型 */
    public static BossPhantomType fromDescriptionId(String descId) {
        if (descId == null) return null;
        initMaps();
        return DESC_ID_TO_TYPE.get(descId);
    }

    public static BossPhantomType fromNameSafe(String name) {
        if (name == null || name.isEmpty()) return null;
        try {
            return valueOf(name);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    public static BossPhantomType fromSoulItem(float damageMultiplier, boolean applySlowness, ElementDamage element) {
        for (BossPhantomType type : values()) {
            if (type.element == element
                    && Math.abs(type.damageMultiplier - damageMultiplier) < 0.01f
                    && type.applySlowness == applySlowness) {
                return type;
            }
        }
        return null;
    }

    // ========== 实体初始化钩子（委托 PhantomCompatHooks） ==========

    public void initEntity(Entity entity, ServerLevel level) {
        PhantomCompatHooks.onInit(this, entity, level, entity.getX(), entity.getY(), entity.getZ());
    }
}
