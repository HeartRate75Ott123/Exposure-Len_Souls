package com.plumejade.lensouls.boss;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.plumejade.lensouls.ability.client.CaptureState;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;

/**
 * 定身红色脉冲闪烁 RenderType 工厂。
 * <p>
 * per-纹理方案：{@link #bodyGlint(int)} 每实体层一个类型（绑定该层纹理做
 * Sampler1 alpha 剔除），层切换即 flush——多纹理实体每层用自己纹理，互不误滤。
 */
public class StunGlintRenderTypes {

    private static final ResourceLocation STUN_TEXTURE =
            ResourceLocation.fromNamespaceAndPath("lensouls", "textures/misc/stun_glint_entity.png");

    // ========== 身体光效 RenderType（per-纹理） ==========

    private static final Map<Integer, RenderType> BODY_GLINT_BY_TEXTURE = new HashMap<>();

    public static void clearCache() {
        BODY_GLINT_BY_TEXTURE.clear();
    }

    public static RenderType bodyGlint(int textureId) {
        return BODY_GLINT_BY_TEXTURE.computeIfAbsent(textureId, StunGlintRenderTypes::createBodyGlint);
    }

    private static RenderType createBodyGlint(int textureId) {
        // 光影下用原版 armor entity glint shader（Iris 认识）；非光影用自定义双采样 shader。
        // 对齐原版 entity glint：EQUAL 深度测试（主模型 alpha 测试透明像素不写深度，
        // glint 只在深度相等处画 → 透明区域不发光）+ NO_CULL，无 layering（z 偏移会破坏 EQUAL）
        var shaderState   = new RenderStateShard.ShaderStateShard(() -> com.plumejade.lensouls.integration.IrisCompat.isShadersActive() ? net.minecraft.client.renderer.GameRenderer.getRendertypeArmorEntityGlintShader() : CaptureState.glintEntityShader);
        var textureState  = new RenderStateShard.TextureStateShard(STUN_TEXTURE, true, false);
        var blendState    = RenderStateShard.GLINT_TRANSPARENCY;
        var depthState    = RenderStateShard.EQUAL_DEPTH_TEST;
        var cullState     = RenderStateShard.NO_CULL;
        var lightmapState = RenderStateShard.NO_LIGHTMAP;
        var overlayState  = RenderStateShard.NO_OVERLAY;
        var outputState   = RenderStateShard.MAIN_TARGET;
        var texturingState = RenderStateShard.ENTITY_GLINT_TEXTURING;
        var writeState    = RenderStateShard.COLOR_WRITE;
        var colorLogicState = RenderStateShard.NO_COLOR_LOGIC;
        var lineState     = RenderStateShard.DEFAULT_LINE;

        return new RenderType(
                "lensouls_stun_glint_" + textureId,
                DefaultVertexFormat.POSITION_TEX,
                VertexFormat.Mode.QUADS,
                1536, false, false,
                () -> {
                    textureState.setupRenderState();
                    // 原版 glint fsh 乘 GlintAlpha（Iris glint 程序经 iris_GlintAlpha 转换）
                    RenderSystem.setShaderGlintAlpha(1.0F);
                    shaderState.setupRenderState();
                    if (CaptureState.glintEntityShader != null) {
                        var uTone = CaptureState.glintEntityShader.getUniform("GlintTone");
                        if (uTone != null) uTone.set(0.0F);
                        var uStr = CaptureState.glintEntityShader.getUniform("GlintStrength");
                        if (uStr != null) uStr.set(1.0F);
                    }
                    // Sampler1 = 本层实体纹理（alpha==0 剔除透明面；反射失败白像素兜底）
                    RenderSystem.setShaderTexture(1, textureId);
                    blendState.setupRenderState();
                    depthState.setupRenderState();
                    cullState.setupRenderState();
                    lightmapState.setupRenderState();
                    overlayState.setupRenderState();
                    outputState.setupRenderState();
                    texturingState.setupRenderState();
                    writeState.setupRenderState();
                    colorLogicState.setupRenderState();
                    lineState.setupRenderState();
                },
                () -> {
                    textureState.clearRenderState();
                    shaderState.clearRenderState();
                    RenderSystem.setShaderTexture(1, 0);
                    blendState.clearRenderState();
                    depthState.clearRenderState();
                    cullState.clearRenderState();
                    lightmapState.clearRenderState();
                    overlayState.clearRenderState();
                    outputState.clearRenderState();
                    texturingState.clearRenderState();
                    writeState.clearRenderState();
                    colorLogicState.clearRenderState();
                    lineState.clearRenderState();
                }
        ) {};
    }

    private StunGlintRenderTypes() {}
}
