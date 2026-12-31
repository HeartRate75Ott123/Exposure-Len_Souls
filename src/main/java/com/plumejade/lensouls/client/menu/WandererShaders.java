package com.plumejade.lensouls.client.menu;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.plumejade.lensouls.LenSouls;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

import java.io.IOException;

/**
 * Registers Photo Wanderer's 2D animated watercolor & mirror-water UI shader.
 * Always falls back cleanly if called before initial resource reload completes.
 */
public final class WandererShaders {

    public static final ResourceLocation WATER_ID =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "wanderer_water");

    private static ShaderInstance waterShader;
    private static boolean registered;

    private WandererShaders() {
    }

    public static ShaderInstance water() {
        return waterShader;
    }

    public static void register(IEventBus modEventBus) {
        if (registered) return;
        registered = true;
        modEventBus.addListener(WandererShaders::onRegisterShaders);
    }

    private static void onRegisterShaders(RegisterShadersEvent event) {
        try {
            ShaderInstance shader = new ShaderInstance(
                    event.getResourceProvider(), WATER_ID, DefaultVertexFormat.POSITION_TEX);
            event.registerShader(shader, loaded -> {
                waterShader = loaded;
                LenSouls.LOGGER.info("[WandererUI] 动态水镜着色器加载完成：{}", WATER_ID);
            });
        } catch (IOException e) {
            LenSouls.LOGGER.error("[WandererUI] 动态水镜着色器加载失败：{}", WATER_ID, e);
        } catch (Throwable t) {
            LenSouls.LOGGER.error("[WandererUI] 注册动态水镜着色器异常", t);
        }
    }
}
