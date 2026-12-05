package com.plumejade.lensouls.jicanggui.client.hud;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.jicanggui.client.shader.JicangguiShaders;
import com.plumejade.lensouls.jicanggui.entity.JicangguiEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import org.joml.Matrix4f;

import java.util.List;

/**
 * 季沧癸专属冰火像素风 + GLSL 动态能量流 Boss 血条！
 * <p>
 * 拦截 {@link CustomizeGuiOverlayEvent.BossEventProgress}，仅针对季沧癸替换原版干瘪血条：
 * <ol>
 *   <li>在透明血条框内槽（精确测量 UV: {@code 0.207..0.793 × 0.491..0.736}）用自定义着色器
 *       {@code jicanggui_bossbar.fsh} 绘制流动能量血槽 + 受击延迟扣血金红残影条 + 50% 转阶段刻度；</li>
 *   <li>叠加绘制用户精修的 256×110 透明通道像素风堕落海洋族冒险家冰火血条边框 {@code jicanggui_bossbar.png}；</li>
 *   <li>支持阶段一（翠焰能量）→ 阶段二（极光冰蓝×黑曜熔岩交锋能量）丝滑着色器渐变与受击闪白脉冲！</li>
 * </ol>
 */
public final class JicangguiBossBarOverlay {

    private static final ResourceLocation FRAME_TEX =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "textures/gui/jicanggui_bossbar.png");

    // 实测 256×110 透明血条框精确内槽 UV（略微内扩 1px 藏在金属边框后防漏缝）
    private static final float TROUGH_U0 = 0.203F;
    private static final float TROUGH_V0 = 0.486F;
    private static final float TROUGH_U1 = 0.797F;
    private static final float TROUGH_V1 = 0.742F;

    private static final int DRAW_W = 124;
    private static final int DRAW_H = 53; // 保持 256:110 原始比例（原 248×106 的 0.5x）

    private static float ghostHp = 1.0F;
    private static float lastHp = 1.0F;
    private static float hurtFlash = 0.0F;
    private static float phaseMix = 0.0F;
    private static long lastFrameNanos = System.nanoTime();

    private JicangguiBossBarOverlay() {
    }

    public static void onBossEventProgress(CustomizeGuiOverlayEvent.BossEventProgress event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;

        LerpingBossEvent bar = event.getBossEvent();
        // 识别是否为季沧癸的 Boss 条（按附近实体或名称精确匹配）
        JicangguiEntity boss = findBossForBar(mc, bar);
        if (boss == null) return;

        // 取消原版丑血条绘制，换上我们的顶级定制血条！
        event.setCanceled(true);
        event.setIncrement(DRAW_H + 2);

        long now = System.nanoTime();
        float dt = Mth.clamp((now - lastFrameNanos) / 1.0E9F, 0.001F, 0.1F);
        lastFrameNanos = now;

        float hp = Mth.clamp(bar.getProgress(), 0.0F, 1.0F);
        if (hp < lastHp - 0.002F) {
            hurtFlash = 1.0F;
        }
        lastHp = hp;

        // 受击残影血条平滑追赶（魂系延迟扣血手感）
        if (ghostHp > hp) {
            ghostHp = Math.max(hp, ghostHp - dt * 0.28F);
        } else {
            ghostHp = hp;
        }
        hurtFlash = Math.max(0.0F, hurtFlash - dt * 4.5F);

        float targetPhase = boss.getPhase() >= 2 ? 1.0F : 0.0F;
        phaseMix += (targetPhase - phaseMix) * Math.min(1.0F, dt * 2.5F);

        GuiGraphics g = event.getGuiGraphics();
        int screenW = mc.getWindow().getGuiScaledWidth();
        int x = (screenW - DRAW_W) / 2;
        int y = Math.max(2, event.getY() - 6);

        // 1. 在血条内槽绘制 GLSL 流动能量血槽！
        float fx0 = x + DRAW_W * TROUGH_U0;
        float fy0 = y + DRAW_H * TROUGH_V0;
        float fx1 = x + DRAW_W * TROUGH_U1;
        float fy1 = y + DRAW_H * TROUGH_V1;
        drawShaderFill(g, fx0, fy0, fx1, fy1, (now % 1_000_000_000_000L) / 1.0E9F, hp, ghostHp, phaseMix, hurtFlash);

        // 2. 叠加绘制用户精修的 256×110 像素风冰火堕落冒险家透明外框
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.blit(FRAME_TEX, x, y, DRAW_W, DRAW_H, 0.0F, 0.0F, 256, 110, 256, 110);
        RenderSystem.disableBlend();
    }

    private static void drawShaderFill(GuiGraphics g, float x0, float y0, float x1, float y1,
                                       float timeSec, float hp, float ghost, float phase, float flash) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        Matrix4f mat = g.pose().last().pose();
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        buf.addVertex(mat, x0, y1, 0.0F).setUv(0.0F, 1.0F).setColor(1.0F, 1.0F, 1.0F, 1.0F);
        buf.addVertex(mat, x1, y1, 0.0F).setUv(1.0F, 1.0F).setColor(1.0F, 1.0F, 1.0F, 1.0F);
        buf.addVertex(mat, x1, y0, 0.0F).setUv(1.0F, 0.0F).setColor(1.0F, 1.0F, 1.0F, 1.0F);
        buf.addVertex(mat, x0, y0, 0.0F).setUv(0.0F, 0.0F).setColor(1.0F, 1.0F, 1.0F, 1.0F);

        MeshData mesh = buf.build();
        if (mesh == null) return;

        ShaderInstance shader = JicangguiShaders.bossBarShader;
        if (shader != null) {
            setU(shader, "Time", timeSec);
            setU(shader, "HpRatio", hp);
            setU(shader, "GhostRatio", ghost);
            setU(shader, "PhaseMix", phase);
            setU(shader, "HurtFlash", flash);
            RenderSystem.setShader(() -> shader);
        } else {
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        }
        BufferUploader.drawWithShader(mesh);
        RenderSystem.disableBlend();
    }

    private static JicangguiEntity findBossForBar(Minecraft mc, LerpingBossEvent bar) {
        if (mc.level == null || mc.player == null) return null;
        String barName = bar.getName().getString();
        List<JicangguiEntity> list = mc.level.getEntitiesOfClass(JicangguiEntity.class,
                AABB.ofSize(mc.player.position(), 128.0D, 128.0D, 128.0D));
        for (JicangguiEntity e : list) {
            if (e.isAlive() && e.getDisplayName().getString().equals(barName)) {
                return e;
            }
        }
        return null;
    }

    private static void setU(ShaderInstance s, String name, float v) {
        var u = s.getUniform(name);
        if (u != null) u.set(v);
    }

    public static void reset() {
        ghostHp = 1.0F;
        lastHp = 1.0F;
        hurtFlash = 0.0F;
        phaseMix = 0.0F;
    }
}
