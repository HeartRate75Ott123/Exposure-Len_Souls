package com.plumejade.lensouls.jicanggui.client.shader;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.plumejade.lensouls.LenSouls;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

import java.io.IOException;

/**
 * 季沧癸三套自定义核心着色器注册器（刀光 / 地面判定预警阵 / 冰火动态 Boss 血条）。
 */
public final class JicangguiShaders {

    public static ShaderInstance slashShader;
    public static ShaderInstance telegraphShader;
    public static ShaderInstance bossBarShader;
    public static ShaderInstance flameShader;
    public static ShaderInstance arenaSkyShader;
    public static ShaderInstance dawnCoreShader;
    public static ShaderInstance arenaBarrierShader;

    private JicangguiShaders() {
    }

    public static void register(RegisterShadersEvent event) {
        try {
            event.registerShader(
                    new ShaderInstance(event.getResourceProvider(),
                            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "jicanggui_slash"),
                            DefaultVertexFormat.POSITION_TEX_COLOR),
                    s -> slashShader = s);
            event.registerShader(
                    new ShaderInstance(event.getResourceProvider(),
                            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "jicanggui_telegraph"),
                            DefaultVertexFormat.POSITION_TEX_COLOR),
                    s -> telegraphShader = s);
            event.registerShader(
                    new ShaderInstance(event.getResourceProvider(),
                            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "jicanggui_bossbar"),
                            DefaultVertexFormat.POSITION_TEX_COLOR),
                    s -> bossBarShader = s);
            event.registerShader(
                    new ShaderInstance(event.getResourceProvider(),
                            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "jicanggui_flame"),
                            DefaultVertexFormat.POSITION_TEX_COLOR),
                    s -> flameShader = s);
            event.registerShader(
                    new ShaderInstance(event.getResourceProvider(),
                            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "five_finger_sky"),
                            DefaultVertexFormat.POSITION),
                    s -> arenaSkyShader = s);
            event.registerShader(
                    new ShaderInstance(event.getResourceProvider(),
                            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "dawn_core"),
                            DefaultVertexFormat.POSITION_TEX_COLOR),
                    s -> dawnCoreShader = s);
            event.registerShader(
                    new ShaderInstance(event.getResourceProvider(),
                            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "arena_barrier"),
                            DefaultVertexFormat.POSITION_TEX_COLOR),
                    s -> arenaBarrierShader = s);
        } catch (IOException e) {
            throw new RuntimeException("Failed to load Jicanggui custom shaders", e);
        }
    }
}
