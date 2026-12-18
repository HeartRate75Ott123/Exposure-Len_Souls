package com.plumejade.lensouls.wenjing.mirage;

import com.plumejade.lensouls.LenSouls;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.*;

public final class Mirage {
    private Mirage() {}
    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, path);
    }
    public static final ResourceKey<Level> KEY = ResourceKey.create(Registries.DIMENSION, id("awakening_mirage"));
    public static boolean in(Level level) { return level != null && KEY.equals(level.dimension()); }

    public static final int ROAD=1, FOLD=2, HALL=3, TALK=4, INTRO=5, FIGHT=6, POEM=7, EXIT=8, LEAVE=9;
    public static final int[] MARKS = {24,48,72,96,120,144,166};
    public static final int END_PAGE=8, CHOICE=6, REPLY=7;
    public static final int NEXT=0, CLOSE=1, RETRY=2;
    public static final double FLOOR=64, CENTRE=280, START=262, READY=264, GATE=308;
    public static final int SPACING=1024;
    // 23.5s musical intro-to-drums drop + ~0.35s OpenAL async stream startup compensation
    public static final double INTRO_SECONDS=23.85, OPEN_SECONDS=31.4;

    private static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, LenSouls.MODID);
    public static final DeferredHolder<EntityType<?>, EntityType<MirageGuide>> GUIDE =
        TYPES.register("wen_jing_guide", () -> EntityType.Builder.<MirageGuide>of(MirageGuide::new, MobCategory.MISC)
            .sized(1f,2.50f).noSave().noSummon().fireImmune().clientTrackingRange(8).updateInterval(2).build("wen_jing_guide"));

    public static void register(IEventBus bus) {
        TYPES.register(bus);
        bus.addListener(Mirage::attributes);
        NeoForge.EVENT_BUS.register(MirageServer.class);
    }
    private static void attributes(EntityAttributeCreationEvent event) {
        event.put(GUIDE.get(), Mob.createMobAttributes().build());
    }
}
