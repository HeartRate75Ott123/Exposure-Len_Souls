package com.plumejade.lensouls.entity;

import com.plumejade.lensouls.LenSouls;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.Zombie;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 模组实体类型注册表。
 */
public class ModEntities {

    private static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, LenSouls.MODID);

    /** BOSS 虚影幻灵（纯视觉效果，无 AI 无碰撞） */
    public static final DeferredHolder<EntityType<?>, EntityType<BossPhantomEntity>> BOSS_PHANTOM =
            ENTITIES.register("boss_phantom", () -> EntityType.Builder.<BossPhantomEntity>of(
                            BossPhantomEntity::new, MobCategory.MISC)
                    .sized(0.6f, 1.8f)
                    .clientTrackingRange(64)
                    .updateInterval(2)
                    .noSave()
                    .noSummon()
                    .build("boss_phantom"));

    /** 次元枪子弹 */
    public static final DeferredHolder<EntityType<?>, EntityType<GunBulletEntity>> GUN_BULLET =
            ENTITIES.register("gun_bullet", () -> EntityType.Builder.<GunBulletEntity>of(
                            GunBulletEntity::new, MobCategory.MISC)
                    .sized(0.25f, 0.25f)
                    .clientTrackingRange(64)
                    .updateInterval(1)
                    .build("gun_bullet"));

    /** 引力枪子弹 */
    public static final DeferredHolder<EntityType<?>, EntityType<GravityBulletEntity>> GRAVITY_BULLET =
            ENTITIES.register("gravity_bullet", () -> EntityType.Builder.<GravityBulletEntity>of(
                            GravityBulletEntity::new, MobCategory.MISC)
                    .sized(1.0f, 1.0f)
                    .clientTrackingRange(64)
                    .updateInterval(1)
                    .build("gravity_bullet"));

    /** 扭曲者（惩罚性怪物，僵尸 AI 只攻击归属玩家） */
    public static final DeferredHolder<EntityType<?>, EntityType<TwitcherEntity>> TWITCHER =
            ENTITIES.register("twitcher", () -> EntityType.Builder.<TwitcherEntity>of(
                            TwitcherEntity::new, MobCategory.MONSTER)
                    .sized(0.6f, 1.95f)
                    .clientTrackingRange(8)
                    .build("twitcher"));

    /** N公司2级员工（重制版双阶段 GeckoLib Boss，1.2x 实战体型） */
    public static final DeferredHolder<EntityType<?>, EntityType<Level2StaffBossEntity>> LEVEL2_STAFF_BOSS =
            ENTITIES.register("level2_staff_boss", () -> EntityType.Builder.<Level2StaffBossEntity>of(
                            Level2StaffBossEntity::new, MobCategory.MONSTER)
                    .sized(0.96f, 2.40f)
                    .clientTrackingRange(24)
                    .updateInterval(1)
                    .build("level2_staff_boss"));

    /** N公司2级员工二阶段假身（同模型贴图与 1.2x 体型，不进 bosses.json，无独立血条） */
    public static final DeferredHolder<EntityType<?>, EntityType<com.plumejade.lensouls.ncorp.entity.Level2StaffCloneEntity>> LEVEL2_STAFF_CLONE =
            ENTITIES.register("level2_staff_clone", () -> EntityType.Builder.<com.plumejade.lensouls.ncorp.entity.Level2StaffCloneEntity>of(
                            com.plumejade.lensouls.ncorp.entity.Level2StaffCloneEntity::new, MobCategory.MONSTER)
                    .sized(0.96f, 2.40f)
                    .clientTrackingRange(24)
                    .updateInterval(1)
                    .build("level2_staff_clone"));

    /** 虚影残像：死亡掉落托管容器（永存的 ItemEntity 子类，仅所有者可拾取） */
    public static final DeferredHolder<EntityType<?>, EntityType<PhantomRemnantEntity>> PHANTOM_REMNANT =
            ENTITIES.register("phantom_remnant", () -> EntityType.Builder.<PhantomRemnantEntity>of(
                            PhantomRemnantEntity::new, MobCategory.MISC)
                    .sized(0.5f, 0.5f)
                    .clientTrackingRange(10)
                    .updateInterval(20)
                    .build("phantom_remnant"));

    public static void register(IEventBus modEventBus) {
        ENTITIES.register(modEventBus);
        modEventBus.addListener(ModEntities::registerAttributes);
    }

    /** 扭曲者属性：基于僵尸基础属性（后续生成时按玩家状态覆写） */
    private static void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(TWITCHER.get(), Zombie.createAttributes().build());
        event.put(LEVEL2_STAFF_BOSS.get(), Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 520.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.36D)
                .add(Attributes.ATTACK_DAMAGE, 10.0D)
                .add(Attributes.FOLLOW_RANGE, 40.0D)
                .add(Attributes.ARMOR, 10.0D)
                .add(Attributes.ARMOR_TOUGHNESS, 5.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.65D)
                .build());
        event.put(LEVEL2_STAFF_CLONE.get(), Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 145.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.36D)
                .add(Attributes.ATTACK_DAMAGE, 8.0D)
                .add(Attributes.FOLLOW_RANGE, 40.0D)
                .add(Attributes.ARMOR, 6.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.50D)
                .build());
    }
}
