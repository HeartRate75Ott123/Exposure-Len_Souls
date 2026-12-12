package com.plumejade.lensouls.wenjing.client.shader;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.plumejade.lensouls.LenSouls;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

import java.io.IOException;

/**
 * 文镜专属 6 套 3A 级 GLSL 核心着色器注册器：
 * <ol>
 *   <li>{@code holoGhostShader}：真视角菲涅尔全息残影 &amp; 幽灵流光狼同源着色器；</li>
 *   <li>{@code plasmaBeamShader}：矩阵斩舰炮 / 轨道炮 / 处决弹 / 符文能量柱高能等离子光束；</li>
 *   <li>{@code arcaneSigilShader}：秘仪几何齿轮法阵 / 坠星冲击波 / 护盾六角能量波纹；</li>
 *   <li>{@code barrageOrbShader}：高密度几何弹幕体素晶体辉光着色器；</li>
 *   <li>{@code ribbonTrailShader}：双推进器尾焰 / 瞬步流光丝带 / 钩锁高压电弧索 / 光矢与流光狼残带；</li>
 *   <li>{@code bossBarShader}：188×32 机誓×秘仪专属动态能量流 Boss 血条着色器。</li>
 * </ol>
 */
public final class WenJingShaders {

    public static ShaderInstance holoGhostShader;
    public static ShaderInstance plasmaBeamShader;
    public static ShaderInstance arcaneSigilShader;
    public static ShaderInstance barrageOrbShader;
    public static ShaderInstance ribbonTrailShader;
    public static ShaderInstance bossBarShader;

    private WenJingShaders() {
    }

    public static void register(RegisterShadersEvent event) {
        try {
            event.registerShader(
                    new ShaderInstance(event.getResourceProvider(),
                            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "wenjing_holo_ghost"),
                            DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL),
                    s -> holoGhostShader = s);
            event.registerShader(
                    new ShaderInstance(event.getResourceProvider(),
                            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "wenjing_plasma_beam"),
                            DefaultVertexFormat.POSITION_TEX_COLOR),
                    s -> plasmaBeamShader = s);
            event.registerShader(
                    new ShaderInstance(event.getResourceProvider(),
                            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "wenjing_arcane_sigil"),
                            DefaultVertexFormat.POSITION_TEX_COLOR),
                    s -> arcaneSigilShader = s);
            event.registerShader(
                    new ShaderInstance(event.getResourceProvider(),
                            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "wenjing_barrage_orb"),
                            DefaultVertexFormat.POSITION_TEX_COLOR),
                    s -> barrageOrbShader = s);
            event.registerShader(
                    new ShaderInstance(event.getResourceProvider(),
                            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "wenjing_ribbon_trail"),
                            DefaultVertexFormat.POSITION_TEX_COLOR),
                    s -> ribbonTrailShader = s);
            event.registerShader(
                    new ShaderInstance(event.getResourceProvider(),
                            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "wenjing_bossbar"),
                            DefaultVertexFormat.POSITION_TEX_COLOR),
                    s -> bossBarShader = s);
        } catch (IOException e) {
            throw new RuntimeException("Failed to load WenJing custom shaders", e);
        }
    }

    public static void setUniform(ShaderInstance shader, String name, float value) {
        if (shader == null) return;
        var u = shader.getUniform(name);
        if (u != null) u.set(value);
    }
}
