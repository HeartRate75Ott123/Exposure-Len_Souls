package com.plumejade.lensouls.combat.ronin.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.plumejade.lensouls.attribute.ModAttributes;
import com.plumejade.lensouls.combat.ronin.RoninArtMode;
import com.plumejade.lensouls.combat.ronin.RoninStateSyncPacket;
import com.plumejade.lensouls.combat.xuyushi.XuYuShiShaders;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import com.plumejade.lensouls.combat.xuyushi.GuardCrest;
import org.joml.Matrix4f;

/**
 * 浪人剑技客户端 HUD（终末地工业大色块 × 文镜水墨流锋 GLSL 着色器 + 高帧率蓄力预测插值）。
 */
@OnlyIn(Dist.CLIENT)
public final class RoninClientHud {

    private static volatile boolean inStance = false;
    private static volatile int modeIndex = 0;
    private static volatile float serverProgress = 0f;
    private static volatile boolean inPerfectWindow = false;
    private static volatile float staminaRatio = 1f;
    private static volatile long lastSyncNanos = 0L;

    private static float smoothProgress = 0f;
    private static float openAnim = 0f;
    private static float perfectAnim = 0f;
    private static float perfectFlash = 0f;
    private static long lastFrameNanos = 0L;

    private RoninClientHud() {}

    public static boolean isInStance() {
        return inStance;
    }

    public static RoninArtMode currentMode() {
        return RoninArtMode.byIndex(modeIndex);
    }

    public static float chargeProgress() {
        return serverProgress;
    }

    /** 客户端高帧率插值后的蓄力进度（供 HUD 与第一人称手部动画消除 20Hz 步进）。 */
    public static float smoothChargeProgress() {
        return smoothProgress;
    }

    public static boolean inPerfectWindow() {
        return inPerfectWindow;
    }

    public static void accept(RoninStateSyncPacket packet) {
        boolean wasInStance = inStance;
        inStance = packet.inStance();
        modeIndex = packet.modeIndex();
        serverProgress = Mth.clamp(packet.chargeProgress(), 0f, 1f);
        inPerfectWindow = packet.inPerfectWindow();
        staminaRatio = Mth.clamp(packet.staminaRatio(), 0f, 1f);
        lastSyncNanos = System.nanoTime();
        if (!wasInStance && inStance) {
            smoothProgress = serverProgress;
        }
        if (packet.justEnteredPerfect()) {
            perfectFlash = 1.0f;
        }
    }

    public static void clear() {
        GuardCrest.clear();
        inStance = false;
        serverProgress = 0f;
        smoothProgress = 0f;
        inPerfectWindow = false;
        openAnim = 0f;
        perfectAnim = 0f;
        perfectFlash = 0f;
        lastSyncNanos = 0L;
        lastFrameNanos = 0L;
    }

    @SubscribeEvent
    public static void onLevelUnload(net.neoforged.neoforge.event.level.LevelEvent.Unload event) {
        if (!event.getLevel().isClientSide()) return;
        clear();
        com.plumejade.lensouls.combat.vfx.CombatArtsWorldRenderer.clear();
        com.plumejade.lensouls.combat.vfx.CombatHandAnimator.clear();
    }

    @SubscribeEvent
    public static void onFrame(RenderFrameEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.isPaused()) return;
        if (!inStance && openAnim == 0) {
            lastFrameNanos = 0;
            return;
        }

        long nowNanos = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016f : Math.min(0.05f, Math.max(0.001f, (nowNanos - lastFrameNanos) / 1.0e9f));
        lastFrameNanos = nowNanos;

        float kOpen = 1.0f - (float) Math.exp(-dt * (inStance ? 18.0f : 15.0f));
        openAnim += ((inStance ? 1.0f : 0.0f) - openAnim) * kOpen;
        if (!inStance && openAnim <= 0.02f) {
            openAnim = 0f;
            smoothProgress = 0f;
            perfectAnim = 0f;
            perfectFlash = 0f;
            return;
        }

        // 基于已同步的蓄力速度属性做高帧率预测外推（误差夹在 ±0.08 内防飞条）
        float targetProg = serverProgress;
        if (inStance && lastSyncNanos > 0L) {
            double chargeSpeed = mc.player.getAttributeValue(ModAttributes.RONIN_CHARGE_SPEED);
            float elapsed = Math.min(0.09f, Math.max(0f, (nowNanos - lastSyncNanos) / 1.0e9f));
            float denom = modeIndex == 0 ? 1.15f : 1.50f;
            float predicted = Mth.clamp(serverProgress + (float) (elapsed * chargeSpeed / denom), 0f, 1f);
            targetProg = Mth.clamp(predicted, serverProgress - 0.08f, serverProgress + 0.08f);
        }
        float kProg = 1.0f - (float) Math.exp(-dt * 24.0f);
        smoothProgress += (targetProg - smoothProgress) * kProg;
        perfectAnim += ((inPerfectWindow && modeIndex == 0 ? 1f : 0f) - perfectAnim) * (1.0f - (float) Math.exp(-dt * 16.0f));
        perfectFlash = inPerfectWindow ? Math.max(0f, perfectFlash - dt * 8f) : 0;
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui || mc.player.isSpectator()) return;
        GuardCrest.draw(event.getGuiGraphics(), mc);
        if (openAnim <= 0.02f) return;

        float alpha = Mth.clamp(openAnim, 0f, 1f);
        float ease = 1.0f - (float) Math.pow(1.0f - alpha, 3.0);

        GuiGraphics g = event.getGuiGraphics();
        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();
        int cx = sw / 2;
        int cy = sh / 2 + 24 + Math.round((1.0f - ease) * 5.0f);

        // 整体布局：左侧斜切厚重工业模式牌（30x16）+ 右侧主着色器蓄力槽（126x18）
        int totalW = 158;
        int x0 = cx - totalW / 2;
        int badgeW = 30;
        int barX = x0 + badgeW + 2;
        int barW = totalW - badgeW - 2;
        int barH = 18;
        int barY = cy;

        // 1) 左侧厚重斜切工业色块（终末地 / 明日方舟风）
        int badgeTopCol = modeIndex == 0
                ? (inPerfectWindow ? 0xFFFFD86B : 0xFFE6ECF5)
                : 0xFF42E6F5;
        int badgeBaseCol = modeIndex == 0
                ? (inPerfectWindow ? 0xFF28200D : 0xFF0E141E)
                : 0xFF081B22;
        int bA = Math.round(alpha * 238f);
        drawSlantedQuad(g, x0, barY + 1, x0 + badgeW, barY + barH - 4, 4.5f, (bA << 24) | (badgeBaseCol & 0x00FFFFFF));
        // 左侧 3px 竖直高饱和战术色标
        drawSlantedQuad(g, x0, barY + 1, x0 + 3, barY + barH - 4, 4.5f, (bA << 24) | (badgeTopCol & 0x00FFFFFF));

        String shortTag = Component.translatable(modeIndex == 1 ? "message.lensouls.ronin.swift_tag"
                : inPerfectWindow ? "message.lensouls.ronin.perfect_tag" : "message.lensouls.ronin.power_tag").getString();
        int tagRgb = modeIndex == 0 ? (inPerfectWindow ? 0xFFE98A : 0xF0F4FA) : 0x8FF7FF;
        g.drawString(mc.font, shortTag,
                x0 + 6 + (badgeW - 8 - mc.font.width(shortTag)) / 2,
                barY + 3, (Math.round(alpha * 255f) << 24) | tagRgb, false);

        // 2) 右侧主蓄力槽（GLSL 150 文镜水墨 × 终末地工业着色器 + 安全降级）
        ShaderInstance shader = XuYuShiShaders.roninBar();
        if (shader != null) {
            renderShaderBar(g, shader, barX, barY, barW, barH, alpha);
        } else {
            renderFallbackBar(g, barX, barY, barW, barH, alpha);
        }

    }

    private static void renderShaderBar(GuiGraphics g, ShaderInstance shader,
                                        float x, float y, float w, float h, float alpha) {
        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(() -> shader);

        float timeSec = (Util.getMillis() % 3600000L) / 1000.0f;
        var uTime = shader.getUniform("RcbTime");
        if (uTime != null) uTime.set(timeSec);
        var uAspect = shader.getUniform("RcbAspect");
        if (uAspect != null) uAspect.set(w / Math.max(1.0f, h));
        var uProg = shader.getUniform("RcbProgress");
        if (uProg != null) uProg.set(smoothProgress);
        var uMode = shader.getUniform("RcbMode");
        if (uMode != null) uMode.set((float) modeIndex);
        var uPerf = shader.getUniform("RcbPerfect");
        if (uPerf != null) uPerf.set(perfectAnim);
        var uFlash = shader.getUniform("RcbFlash");
        if (uFlash != null) uFlash.set(perfectFlash);
        var uStam = shader.getUniform("RcbStamina");
        if (uStam != null) uStam.set(staminaRatio);
        var uAlpha = shader.getUniform("RcbAlpha");
        if (uAlpha != null) uAlpha.set(alpha);

        Matrix4f mat = g.pose().last().pose();
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        buf.addVertex(mat, x, y + h, 0f).setUv(0f, 1f).setColor(1f, 1f, 1f, 1f);
        buf.addVertex(mat, x + w, y + h, 0f).setUv(1f, 1f).setColor(1f, 1f, 1f, 1f);
        buf.addVertex(mat, x + w, y, 0f).setUv(1f, 0f).setColor(1f, 1f, 1f, 1f);
        buf.addVertex(mat, x, y, 0f).setUv(0f, 0f).setColor(1f, 1f, 1f, 1f);
        BufferUploader.drawWithShader(buf.buildOrThrow());
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private static void renderFallbackBar(GuiGraphics g, int x, int y, int w, int h, float alpha) {
        int aBg = Math.round(alpha * 220f);
        int aFill = Math.round(alpha * 255f);
        drawSlantedQuad(g, x, y + 1, x + w, y + h - 5, 4.5f, (aBg << 24) | 0x0C1018);
        if (modeIndex == 0) {
            int p0 = x + Math.round(w * (0.55f / 1.15f));
            int p1 = x + Math.round(w * (0.90f / 1.15f));
            drawSlantedQuad(g, p0, y + 1, p1, y + h - 5, 4.5f, (Math.round(alpha * 110f) << 24) | 0xFFE07A);
        }
        int fw = Math.round(w * smoothProgress);
        int fillRgb = modeIndex == 0
                ? (inPerfectWindow ? 0xFFF2B2 : (smoothProgress > 0.783f ? 0xC58A32 : 0x7FA8DC))
                : 0x4CEBFF;
        if (fw > 1) {
            drawSlantedQuad(g, x, y + 1, x + fw, y + h - 5, 4.5f, (aFill << 24) | fillRgb);
        }
        int sw = Math.round(w * staminaRatio);
        drawSlantedQuad(g, x - 1, y + h - 3, x - 1 + w, y + h - 1, 2f, (aBg << 24) | 0x0B0E14);
        if (sw > 1) {
            int stamRgb = staminaRatio < 0.25f ? 0xFF5252 : 0x58DE92;
            drawSlantedQuad(g, x - 1, y + h - 3, x - 1 + sw, y + h - 1, 2f, (aFill << 24) | stamRgb);
        }
    }

    private static void drawSlantedQuad(GuiGraphics g, float x0, float y0, float x1, float y1, float slant, int argb) {
        float a = ((argb >>> 24) & 0xFF) / 255f;
        float r = ((argb >>> 16) & 0xFF) / 255f;
        float gr = ((argb >>> 8) & 0xFF) / 255f;
        float b = (argb & 0xFF) / 255f;

        g.flush();
        Matrix4f mat = g.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        buf.addVertex(mat, x0, y1, 0f).setColor(r, gr, b, a);
        buf.addVertex(mat, x1, y1, 0f).setColor(r, gr, b, a);
        buf.addVertex(mat, x1 + slant, y0, 0f).setColor(r, gr, b, a);
        buf.addVertex(mat, x0 + slant, y0, 0f).setColor(r, gr, b, a);
        BufferUploader.drawWithShader(buf.buildOrThrow());
        RenderSystem.disableBlend();
    }
}
