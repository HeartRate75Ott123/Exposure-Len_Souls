package com.plumejade.lensouls.negative.client;

import com.plumejade.lensouls.negative.registry.NegativeEntities;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * 底片先生客户端事件与渲染器总入口。
 */
@OnlyIn(Dist.CLIENT)
public final class NegativeClientEvents {

    private NegativeClientEvents() {}

    public static void init(IEventBus modEventBus) {
        modEventBus.addListener(NegativeClientEvents::registerEntityRenderers);
        modEventBus.addListener(DarkforceDimensionEffects::register);
        modEventBus.addListener(DarkforceRenderer::register);
        com.plumejade.lensouls.flow.client.SiteLightRenderer.init(modEventBus);
        NeoForge.EVENT_BUS.register(DarkforceRenderer.class);
        NeoForge.EVENT_BUS.register(NegativeEnergyHudOverlay.class);
    }

    private static void registerEntityRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(NegativeEntities.MISTER_NEGATIVE.get(),
                MisterNegativeRenderer::new);
    }

    public static void reset() {
        DarkforceRenderer.reset();
        NegativeEnergyClientCache.clear();
    }
}
