package com.plumejade.lensouls.wenjing.client.hud;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.wenjing.client.shader.WenJingShaders;
import com.plumejade.lensouls.wenjing.entity.WenJingEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import org.joml.Matrix4f;

import javax.annotation.Nullable;
import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 文镜专属 188×32 机誓×秘仪像素风 + GLSL 动态能量流 Boss 血条（对齐季沧癸规格，不显示上方文字）。
 */
public final class WenJingBossBarOverlay {

    private static final ResourceLocation FRAME_TEX =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "textures/gui/wenjing_bossbar.png");
    private static final String WENJING_TRANSLATION_KEY = "entity.lensouls.wen_jing";

    // 实测原生 226×43 零缩放像素血条框精确内槽 UV（微扩 1px 藏在黑金边框下防漏缝；与季沧癸同 0.75× 像素缩放，内槽均精确为 121.5×15.0 GUI px）
    private static final float TROUGH_U0 = 0.1372F;
    private static final float TROUGH_V0 = 0.2791F;
    private static final float TROUGH_U1 = 0.8628F;
    private static final float TROUGH_V1 = 0.7907F;

    private static final int DRAW_W = 170;
    private static final int DRAW_H = 32;
    private static final long STATE_EXPIRE_NANOS = 5_000_000_000L;
    private static final long REAPPEAR_SNAP_NANOS = 500_000_000L;

    private static final class BarAnimState {
        float ghostHp = 1.0F;
        float lastHp = 1.0F;
        float hurtFlash = 0.0F;
        float phaseMix = 0.0F;
        float overloadMix = 0.0F;
        long lastFrameNanos;
        long lastSeenNanos;
        boolean initialized;
        boolean phaseSynced;
        @Nullable
        WeakReference<LerpingBossEvent> barRef;
    }

    private static final Map<UUID, BarAnimState> BAR_STATES = new HashMap<>();
    private static long lastPruneNanos = 0L;

    private WenJingBossBarOverlay() {
    }

    public static void onBossEventProgress(CustomizeGuiOverlayEvent.BossEventProgress event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;

        LerpingBossEvent bar = event.getBossEvent();
        UUID barId = bar.getId();
        long now = System.nanoTime();

        WenJingEntity boss = findBossForBar(mc, barId);
        boolean isKnown = boss != null || BAR_STATES.containsKey(barId) || isWenJingBarName(bar);
        if (!isKnown) return;

        // 拦截原版血条与文字，绝不闪现原版蓝/黄条
        event.setCanceled(true);

        float hp = Mth.clamp(bar.getProgress(), 0.0F, 1.0F);
        if ((boss != null && (!boss.isAlive() || boss.isDeadOrDying()))
                || (boss == null && hp <= 0.001F)) {
            event.setIncrement(0);
            BarAnimState dying = BAR_STATES.get(barId);
            if (dying != null) dying.lastSeenNanos = now;
            return;
        }

        event.setIncrement(DRAW_H + 3);

        BarAnimState state = BAR_STATES.computeIfAbsent(barId, id -> new BarAnimState());
        boolean freshBar = !state.initialized
                || state.barRef == null
                || state.barRef.get() != bar
                || (now - state.lastSeenNanos) > REAPPEAR_SNAP_NANOS;
        state.lastSeenNanos = now;

        int phase = boss != null ? boss.getPhase() : (hp <= 0.35F ? 3 : (hp <= 0.70F ? 2 : 1));
        float targetPhase = phase >= 3 ? 1.0F : (phase == 2 ? 0.5F : 0.0F);
        float targetOverload = (boss != null && boss.isOverloaded()) ? 1.0F : 0.0F;

        if (freshBar) {
            state.initialized = true;
            if (state.barRef == null || state.barRef.get() != bar) state.barRef = new WeakReference<>(bar);
            state.lastHp = hp;
            state.ghostHp = hp;
            state.hurtFlash = 0.0F;
            state.phaseMix = targetPhase;
            state.overloadMix = targetOverload;
            state.phaseSynced = (boss != null);
            state.lastFrameNanos = now;
        } else if (!state.phaseSynced && boss != null) {
            state.phaseSynced = true;
            state.phaseMix = targetPhase;
        }

        float dt = Mth.clamp((now - state.lastFrameNanos) / 1.0E9F, 0.001F, 0.1F);
        state.lastFrameNanos = now;

        if (hp < state.lastHp - 0.002F) {
            state.hurtFlash = 1.0F;
        }
        state.lastHp = hp;

        if (state.ghostHp > hp) {
            state.ghostHp = Math.max(hp, state.ghostHp - dt * 0.28F);
        } else {
            state.ghostHp = hp;
        }
        state.hurtFlash = Math.max(0.0F, state.hurtFlash - dt * 4.5F);
        state.phaseMix += (targetPhase - state.phaseMix) * Math.min(1.0F, dt * 2.5F);
        state.overloadMix += (targetOverload - state.overloadMix) * Math.min(1.0F, dt * 6.0F);

        GuiGraphics g = event.getGuiGraphics();
        int screenW = mc.getWindow().getGuiScaledWidth();
        int x = (screenW - DRAW_W) / 2;
        int y = Math.max(4, event.getY() - 2);

        // 1. 内槽绘制 GLSL 流动全息能量血槽（不画上方名称文字）
        float fx0 = x + DRAW_W * TROUGH_U0;
        float fy0 = y + DRAW_H * TROUGH_V0;
        float fx1 = x + DRAW_W * TROUGH_U1;
        float fy1 = y + DRAW_H * TROUGH_V1;
        drawShaderFill(g, fx0, fy0, fx1, fy1, (now % 1_000_000_000_000L) / 1.0E9F,
                hp, state.ghostHp, state.phaseMix, state.overloadMix, state.hurtFlash);

        // 2. 叠加绘制原生 226×43（0.75× 精准像素绘制）机誓×秘仪像素风透明外框
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.blit(FRAME_TEX, x, y, DRAW_W, DRAW_H, 0.0F, 0.0F, 226, 43, 226, 43);
        RenderSystem.disableBlend();

        if (now - lastPruneNanos > 2_000_000_000L) {
            lastPruneNanos = now;
            BAR_STATES.values().removeIf(s -> now - s.lastSeenNanos > STATE_EXPIRE_NANOS);
        }
    }

    private static void drawShaderFill(GuiGraphics g, float x0, float y0, float x1, float y1,
                                       float timeSec, float hp, float ghost, float phase, float overload, float flash) {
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

        ShaderInstance shader = WenJingShaders.bossBarShader;
        if (shader != null) {
            WenJingShaders.setUniform(shader, "Time", timeSec);
            WenJingShaders.setUniform(shader, "HpRatio", hp);
            WenJingShaders.setUniform(shader, "GhostRatio", ghost);
            WenJingShaders.setUniform(shader, "PhaseMix", phase);
            WenJingShaders.setUniform(shader, "OverloadMix", overload);
            WenJingShaders.setUniform(shader, "HurtFlash", flash);
            RenderSystem.setShader(() -> shader);
        } else {
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        }
        BufferUploader.drawWithShader(mesh);
        RenderSystem.disableBlend();
    }

    @Nullable
    private static WenJingEntity findBossForBar(Minecraft mc, UUID barId) {
        if (mc.level == null) return null;
        for (Entity e : com.plumejade.lensouls.client.fx.FrameEntitiesIndex.bosses(mc.level)) {
            if (e instanceof WenJingEntity boss && barId.equals(boss.getBossBarId())) {
                return boss;
            }
        }
        return null;
    }

    private static boolean isWenJingBarName(LerpingBossEvent bar) {
        Component name = bar.getName();
        if (name.getContents() instanceof TranslatableContents tc && WENJING_TRANSLATION_KEY.equals(tc.getKey())) {
            return true;
        }
        String localized = Component.translatable(WENJING_TRANSLATION_KEY).getString();
        return !localized.isEmpty() && name.getString().startsWith(localized);
    }

    public static void reset() {
        BAR_STATES.clear();
        lastPruneNanos = 0L;
    }
}
