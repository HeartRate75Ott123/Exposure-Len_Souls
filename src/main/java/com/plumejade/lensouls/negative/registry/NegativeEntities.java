package com.plumejade.lensouls.negative.registry;

import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.negative.entity.MisterNegativeEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 底片先生相关实体注册表（Batch 0 骨架）。
 */
public final class NegativeEntities {

    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, LenSouls.MODID);

    /** 底片先生战斗本体（目标身高约 2.15 格） */
    public static final DeferredHolder<EntityType<?>, EntityType<MisterNegativeEntity>> MISTER_NEGATIVE =
            ENTITIES.register("mister_negative", () -> EntityType.Builder
                    .<MisterNegativeEntity>of(MisterNegativeEntity::new, MobCategory.MONSTER)
                    .sized(0.85F, 2.15F)
                    .clientTrackingRange(72)
                    .updateInterval(1)
                    .fireImmune()
                    .build("mister_negative"));

    private NegativeEntities() {}

    public static void register(IEventBus modEventBus) {
        ENTITIES.register(modEventBus);
        modEventBus.addListener(NegativeEntities::registerAttributes);
    }

    private static void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(MISTER_NEGATIVE.get(), MisterNegativeEntity.createAttributes().build());
    }
}
