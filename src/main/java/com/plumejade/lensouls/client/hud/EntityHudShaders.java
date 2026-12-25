package com.plumejade.lensouls.client.hud;

import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.plumejade.lensouls.LenSouls;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

import javax.annotation.Nullable;
import java.io.IOException;

/**
 * 特化实体信息 HUD 所需的 3 个 CoreShader 注册与 Uniform 设置工具。
 */
public final class EntityHudShaders {

    @Nullable
    public static ShaderInstance panelShader;
    @Nullable
    public static ShaderInstance barShader;
    @Nullable
    public static ShaderInstance elementShader;

    private EntityHudShaders() {}

    public static void register(RegisterShadersEvent event) {
        var provider = event.getResourceProvider();
        registerOne(event, provider, "entity_hud_panel", s -> panelShader = s);
        registerOne(event, provider, "entity_hud_bar", s -> barShader = s);
        registerOne(event, provider, "entity_hud_element", s -> elementShader = s);
    }

    private static void registerOne(RegisterShadersEvent event,
                                    net.minecraft.server.packs.resources.ResourceProvider provider,
                                    String name,
                                    java.util.function.Consumer<ShaderInstance> setter) {
        try {
            event.registerShader(
                    new ShaderInstance(provider,
                            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, name),
                            DefaultVertexFormat.POSITION_TEX_COLOR),
                    setter
            );
        } catch (IOException e) {
            LenSouls.LOGGER.error("[EntityHud] 着色器加载失败: {}", name, e);
        }
    }

    public static void setFloat(@Nullable ShaderInstance shader, String name, float v) {
        if (shader == null) return;
        Uniform u = shader.getUniform(name);
        if (u != null) u.set(v);
    }

    public static void setVec2(@Nullable ShaderInstance shader, String name, float x, float y) {
        if (shader == null) return;
        Uniform u = shader.getUniform(name);
        if (u != null) u.set(x, y);
    }

    public static void setVec4(@Nullable ShaderInstance shader, String name, float x, float y, float z, float w) {
        if (shader == null) return;
        Uniform u = shader.getUniform(name);
        if (u != null) u.set(x, y, z, w);
    }
}
