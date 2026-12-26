package com.plumejade.lensouls.ability.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.HashMap;
import java.util.Map;

/**
 * 时间定格蓝色（及蓝→红交接过渡）贴身能量包裹 RenderType 工厂。
 * <p>
 * 与破定红态 {@link com.plumejade.lensouls.boss.StunGlintRenderTypes} 同构：
 * <ul>
 *   <li>非光影：使用双层反向流光着色器 {@code rendertype_status_glint_entity}，通过
 *       {@code GlintTone}（0=红..1=蓝）和 {@code GlintStrength}（0..1）实现平滑淡出与蓝→红无缝混色；</li>
 *   <li>Iris 光影：沿用原版 {@code armor_entity_glint}，蓝态绑 {@code enchanted_glint_entity.png}、
 *       交接过半切红贴图 {@code stun_glint_entity.png}，并用 {@code setShaderGlintAlpha} 平滑过渡。</li>
 * </ul>
 */
public class FrozenBlueGlintRenderTypes {

    public static boolean enabled = false;

    private static final int STEPS = 8;

    private static final ResourceLocation FROZEN_BLUE_TEXTURE =
            ResourceLocation.fromNamespaceAndPath("lensouls", "textures/misc/enchanted_glint_entity.png");
    private static final ResourceLocation STUN_RED_TEXTURE =
            ResourceLocation.fromNamespaceAndPath("lensouls", "textures/misc/stun_glint_entity.png");

    private static final Map<Long, RenderType> CACHE = new HashMap<>();

    public static void clearCache() {
        CACHE.clear();
    }

    /** 无纹理调试版（白像素兜底）。 */
    public static RenderType bodyGlint() {
        return bodyGlint(CaptureState.whitePixelTextureId(), 1.0F, 1.0F);
    }

    /** 纯蓝满强度快捷入口。 */
    public static RenderType bodyGlint(int textureId) {
        return bodyGlint(textureId, 1.0F, 1.0F);
    }

    /**
     * 按 (实体纹理, 蓝红比例, 淡出强度) 返回缓存的 RenderType。
     * 比例与强度量化为 8 档以控制批次种类，同时保持肉眼顺滑的渐变。
     */
    public static RenderType bodyGlint(int textureId, float blueTone, float strength) {
        int toneStep = Mth.clamp(Math.round(blueTone * STEPS), 0, STEPS);
        int strStep = Mth.clamp(Math.round(strength * STEPS), 1, STEPS);
        long key = (((long) textureId) << 16) | ((long) toneStep << 8) | strStep;
        return CACHE.computeIfAbsent(key, k -> createBodyGlint(textureId, toneStep, strStep));
    }

    private static RenderType createBodyGlint(int textureId, int toneStep, int strStep) {
        final float tone = toneStep / (float) STEPS;
        final float strength = strStep / (float) STEPS;
        final boolean useBlueTex = tone >= 0.5F;
        final float irisAlpha = (toneStep > 0 && toneStep < STEPS && strStep == STEPS)
                ? Mth.clamp(0.28F + Math.abs(tone - 0.5F) * 1.44F, 0.28F, 1.0F)
                : strength;

        var shaderState = new RenderStateShard.ShaderStateShard(() ->
                com.plumejade.lensouls.integration.IrisCompat.isShadersActive()
                        ? net.minecraft.client.renderer.GameRenderer.getRendertypeArmorEntityGlintShader()
                        : CaptureState.glintEntityShader);
        var textureState = new RenderStateShard.TextureStateShard(
                useBlueTex ? FROZEN_BLUE_TEXTURE : STUN_RED_TEXTURE, true, false);
        var blendState = RenderStateShard.GLINT_TRANSPARENCY;
        var depthState = RenderStateShard.EQUAL_DEPTH_TEST;
        var cullState = RenderStateShard.NO_CULL;
        var lightmapState = RenderStateShard.NO_LIGHTMAP;
        var overlayState = RenderStateShard.NO_OVERLAY;
        var outputState = RenderStateShard.MAIN_TARGET;
        var texturingState = RenderStateShard.ENTITY_GLINT_TEXTURING;
        var writeState = RenderStateShard.COLOR_WRITE;
        var colorLogicState = RenderStateShard.NO_COLOR_LOGIC;
        var lineState = RenderStateShard.DEFAULT_LINE;

        return new RenderType(
                "lensouls_frozen_blue_glint_" + textureId + "_" + toneStep + "_" + strStep,
                DefaultVertexFormat.POSITION_TEX,
                VertexFormat.Mode.QUADS,
                1536, false, false,
                () -> {
                    textureState.setupRenderState();
                    RenderSystem.setShaderGlintAlpha(irisAlpha);
                    shaderState.setupRenderState();
                    if (CaptureState.glintEntityShader != null) {
                        var uTone = CaptureState.glintEntityShader.getUniform("GlintTone");
                        if (uTone != null) uTone.set(tone);
                        var uStr = CaptureState.glintEntityShader.getUniform("GlintStrength");
                        if (uStr != null) uStr.set(strength);
                    }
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
                    RenderSystem.setShaderGlintAlpha(1.0F);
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

    private FrozenBlueGlintRenderTypes() {}
}