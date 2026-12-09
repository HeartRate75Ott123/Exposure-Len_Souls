package com.plumejade.lensouls.jicanggui.registry;

import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.jicanggui.entity.DawnCoreEntity;
import com.plumejade.lensouls.jicanggui.entity.DelayedHazardEntity;
import com.plumejade.lensouls.jicanggui.entity.FakeDebrisEntity;
import com.plumejade.lensouls.jicanggui.entity.FireProjectileEntity;
import com.plumejade.lensouls.jicanggui.entity.IceSpikeEntity;
import com.plumejade.lensouls.jicanggui.entity.JicangguiEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 季沧癸·海洋族冒险家·扭曲 — 全部实体注册（主 Boss + 4 种无损地形辅助/弹幕实体）。
 * 实体 ID：{@code lensouls:twilight_twisted_jicanggui}，碰撞箱按 1.4x 模型严格匹配（1.1 × 2.75 格）。
 */
public final class JicangguiEntities {

    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, LenSouls.MODID);

    /** 主 Boss：季沧癸·海洋族冒险家·扭曲 */
    public static final DeferredHolder<EntityType<?>, EntityType<JicangguiEntity>> JICANGGUI =
            ENTITIES.register("twilight_twisted_jicanggui", () -> EntityType.Builder
                    .<JicangguiEntity>of(JicangguiEntity::new, MobCategory.MONSTER)
                    .sized(1.1F, 2.75F)
                    .clientTrackingRange(72)
                    .updateInterval(2)
                    .fireImmune()
                    .build("twilight_twisted_jicanggui"));

    /** 火焰弹幕 / 抛物线迫击火弹 */
    public static final DeferredHolder<EntityType<?>, EntityType<FireProjectileEntity>> FIRE_PROJECTILE =
            ENTITIES.register("jicanggui_fireball", () -> EntityType.Builder
                    .<FireProjectileEntity>of(FireProjectileEntity::new, MobCategory.MISC)
                    .sized(0.55F, 0.55F)
                    .clientTrackingRange(64)
                    .updateInterval(1)
                    .noSave()
                    .build("jicanggui_fireball"));

    /** 3D 破土极光冰刺（无损地形，带破土动画与深度冰冻） */
    public static final DeferredHolder<EntityType<?>, EntityType<IceSpikeEntity>> ICE_SPIKE =
            ENTITIES.register("jicanggui_ice_spike", () -> EntityType.Builder
                    .<IceSpikeEntity>of(IceSpikeEntity::new, MobCategory.MISC)
                    .sized(0.95F, 2.6F)
                    .clientTrackingRange(64)
                    .updateInterval(10)
                    .noSave()
                    .build("jicanggui_ice_spike"));

    /** 通用延时判定区实体（火柱 / 绯红爆破圈 / 灼烧火域 / 冲击波） */
    public static final DeferredHolder<EntityType<?>, EntityType<DelayedHazardEntity>> DELAYED_HAZARD =
            ENTITIES.register("jicanggui_hazard", () -> EntityType.Builder
                    .<DelayedHazardEntity>of(DelayedHazardEntity::new, MobCategory.MISC)
                    .sized(0.6F, 0.6F)
                    .clientTrackingRange(64)
                    .updateInterval(1)
                    .noSave()
                    .build("jicanggui_hazard"));

    /** 无损地表假方块碎石（仅视觉，零真实方块破坏） */
    public static final DeferredHolder<EntityType<?>, EntityType<FakeDebrisEntity>> FAKE_DEBRIS =
            ENTITIES.register("jicanggui_fake_debris", () -> EntityType.Builder
                    .<FakeDebrisEntity>of(FakeDebrisEntity::new, MobCategory.MISC)
                    .sized(0.35F, 0.35F)
                    .clientTrackingRange(40)
                    .updateInterval(2)
                    .noSave()
                    .build("jicanggui_fake_debris"));

    /** 朝之核（Core of Dawn）— 五指悬庭广场中央交互与演出核心（随区块持久化存档） */
    public static final DeferredHolder<EntityType<?>, EntityType<DawnCoreEntity>> DAWN_CORE =
            ENTITIES.register("dawn_core", () -> EntityType.Builder
                    .<DawnCoreEntity>of(DawnCoreEntity::new, MobCategory.MISC)
                    .sized(1.6F, 1.6F)
                    .clientTrackingRange(96)
                    .updateInterval(2)
                    .fireImmune()
                    .build("dawn_core"));

    private JicangguiEntities() {
    }

    public static void register(IEventBus modEventBus) {
        ENTITIES.register(modEventBus);
        modEventBus.addListener(JicangguiEntities::registerAttributes);
    }

    private static void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(JICANGGUI.get(), JicangguiEntity.createAttributes().build());
    }
}
