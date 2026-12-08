package com.plumejade.lensouls.wenjing.registry;

import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.wenjing.entity.PhantomWolfEntity;
import com.plumejade.lensouls.wenjing.entity.WenJingBarrageEntity;
import com.plumejade.lensouls.wenjing.entity.WenJingBoltEntity;
import com.plumejade.lensouls.wenjing.entity.WenJingDroneEntity;
import com.plumejade.lensouls.wenjing.entity.WenJingEntity;
import com.plumejade.lensouls.wenjing.entity.WenJingHazardEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 文镜·机誓·秘法·a面的残响 — 实体注册中心（主 Boss + 弹幕控制器 + 光弹 + 幽灵流光狼 + 浮游无人机/六翼 + 延时判定区）。
 */
public final class WenJingEntities {

    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, LenSouls.MODID);

    /** 主 Boss：1.25x 烘焙几何体型（碰撞箱 1.0 × 2.50 格） */
    public static final DeferredHolder<EntityType<?>, EntityType<WenJingEntity>> WEN_JING =
            ENTITIES.register("wen_jing", () -> EntityType.Builder
                    .<WenJingEntity>of(WenJingEntity::new, MobCategory.MONSTER)
                    .sized(1.0F, 2.50F)
                    .clientTrackingRange(80)
                    .updateInterval(1)
                    .fireImmune()
                    .build("wen_jing"));

    /** 单控制器数学弹幕阵列（花瓣双螺旋 / 折线追踪光矢 / 正弦波双链幕墙） */
    public static final DeferredHolder<EntityType<?>, EntityType<WenJingBarrageEntity>> BARRAGE =
            ENTITIES.register("wen_jing_barrage", () -> EntityType.Builder
                    .<WenJingBarrageEntity>of(WenJingBarrageEntity::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F)
                    .clientTrackingRange(96)
                    .updateInterval(2)
                    .noSave()
                    .build("wen_jing_barrage"));

    /** 高速科技手枪光弹 / 残影延迟补射弹 / 背身猩红蓄力处决弹 */
    public static final DeferredHolder<EntityType<?>, EntityType<WenJingBoltEntity>> BOLT =
            ENTITIES.register("wen_jing_bolt", () -> EntityType.Builder
                    .<WenJingBoltEntity>of(WenJingBoltEntity::new, MobCategory.MISC)
                    .sized(0.35F, 0.35F)
                    .clientTrackingRange(72)
                    .updateInterval(1)
                    .noSave()
                    .build("wen_jing_bolt"));

    /** 生物改造：幽灵流光狼（独立实体 + 原版狼骨骼流光渲染） */
    public static final DeferredHolder<EntityType<?>, EntityType<PhantomWolfEntity>> PHANTOM_WOLF =
            ENTITIES.register("wen_jing_phantom_wolf", () -> EntityType.Builder
                    .<PhantomWolfEntity>of(PhantomWolfEntity::new, MobCategory.MONSTER)
                    .sized(0.6F, 0.85F)
                    .clientTrackingRange(64)
                    .updateInterval(2)
                    .noSave()
                    .build("wen_jing_phantom_wolf"));

    /** 独立可受击浮游单位：棱镜无人机 / 护盾发生器 / 供能节点 & 三阶段六翼 */
    public static final DeferredHolder<EntityType<?>, EntityType<WenJingDroneEntity>> DRONE =
            ENTITIES.register("wen_jing_drone", () -> EntityType.Builder
                    .<WenJingDroneEntity>of(WenJingDroneEntity::new, MobCategory.MONSTER)
                    .sized(0.95F, 0.95F)
                    .clientTrackingRange(80)
                    .updateInterval(2)
                    .noSave()
                    .build("wen_jing_drone"));

    /** 延时场地判定区：符文爆破柱 / 轨道炮网格 / 矩阵斩舰炮横扫 / 坠星地面冲击波 */
    public static final DeferredHolder<EntityType<?>, EntityType<WenJingHazardEntity>> HAZARD =
            ENTITIES.register("wen_jing_hazard", () -> EntityType.Builder
                    .<WenJingHazardEntity>of(WenJingHazardEntity::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F)
                    .clientTrackingRange(96)
                    .updateInterval(1)
                    .noSave()
                    .build("wen_jing_hazard"));

    private WenJingEntities() {
    }

    public static void register(IEventBus modEventBus) {
        ENTITIES.register(modEventBus);
        modEventBus.addListener(WenJingEntities::registerAttributes);
    }

    private static void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(WEN_JING.get(), WenJingEntity.createAttributes().build());
        event.put(PHANTOM_WOLF.get(), PhantomWolfEntity.createAttributes().build());
        event.put(DRONE.get(), WenJingDroneEntity.createAttributes().build());
    }
}
