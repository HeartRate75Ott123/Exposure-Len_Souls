package com.plumejade.lensouls.ncorp.client.hud;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.entity.Level2StaffBossEntity;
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
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * N公司2级员工专属血条覆盖层。
 * <ul>
 *   <li>无假身副血条！</li>
 *   <li>一阶段：冷钢铆钉暗房框 + 动态暗红胶片液流 + 缓降白影；</li>
 *   <li>二阶段：主血条本身触发<b>剧烈故障抖动 + 位置随机偏移 + 伪造血量乱码遮蔽</b>，玩家只能盲打至击杀真身！</li>
 * </ul>
 * 待用户将桌面像素原图回传并跑完 {@code key_bossbar_png.py} 后，只需挂载正式贴图与 UV 即可无缝替换框体。
 */
@OnlyIn(Dist.CLIENT)
public final class Level2StaffBossBarOverlay {
    public static ShaderInstance shader;
    private static final ResourceLocation FRAME_TEX =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "textures/gui/level2_staff_bossbar.png");
    private static final String KEY = "entity.lensouls.level2_staff_boss";

    // 原生 230×63 零缩放像素框（与文镜/季沧癸同 0.75× 像素密度，内槽精确 121.5×15.8 GUI px）
    private static final int TEX_W = 230;
    private static final int TEX_H = 63;
    private static final int DRAW_W = 172;
    private static final int DRAW_H = 47;
    // 脚本实测 1px 内缩藏边防漏缝内槽 UV
    private static final float TROUGH_U0 = 0.1435F;
    private static final float TROUGH_V0 = 0.4603F;
    private static final float TROUGH_U1 = 0.8565F;
    private static final float TROUGH_V1 = 0.8254F;

    private static final class Anim {
        float ghostHp = 1.0F;
        float lastHp = 1.0F;
        float hurtFlash = 0.0F;
        float phaseMix = 0.0F;
        long lastNanos = System.nanoTime();
    }

    private static final Map<UUID, Anim> STATES = new HashMap<>();

    private Level2StaffBossBarOverlay() {}

    public static void registerShader(RegisterShadersEvent e) {
        shader = null;
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(),
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "ncorp_bossbar"),
                    DefaultVertexFormat.POSITION_TEX_COLOR), s -> shader = s);
        } catch (Exception ex) {
            LenSouls.LOGGER.warn("Failed to load ncorp_bossbar shader", ex);
        }
    }

    @SubscribeEvent
    public static void onBossEventProgress(CustomizeGuiOverlayEvent.BossEventProgress event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;

        LerpingBossEvent bar = event.getBossEvent();
        Level2StaffBossEntity boss = findBoss(mc, bar.getId());
        if (boss == null && !isBossBarName(bar)) return;

        event.setCanceled(true);
        float hp = Mth.clamp(bar.getProgress(), 0.0F, 1.0F);
        if ((boss != null && (!boss.isAlive() || boss.isDeadOrDying())) || (boss == null && hp <= 0.001F)) {
            event.setIncrement(0);
            STATES.remove(bar.getId());
            return;
        }
        event.setIncrement(DRAW_H + 6);

        Anim st = STATES.computeIfAbsent(bar.getId(), id -> {
            Anim a = new Anim();
            a.lastHp = a.ghostHp = hp;
            return a;
        });

        long now = System.nanoTime();
        float dt = Mth.clamp((now - st.lastNanos) / 1.0E9F, 0.0F, 0.1F);
        st.lastNanos = now;

        if (hp < st.lastHp - 0.002F) {
            st.hurtFlash = 1.0F;
        }
        st.lastHp = hp;
        st.hurtFlash = Math.max(0.0F, st.hurtFlash - dt * 3.8F);
        st.ghostHp = hp > st.ghostHp ? hp : Mth.lerp(Math.min(1.0F, dt * 2.2F), st.ghostHp, hp);

        float targetPhase = (boss != null && boss.getPhase() >= 2) ? 1.0F : 0.0F;
        st.phaseMix = Mth.lerp(Math.min(1.0F, dt * 3.5F), st.phaseMix, targetPhase);

        double timeSec = now / 1.0E9D;
        // 二阶段整条血条本身也会高频抽搐抖动偏移！
        int jx = st.phaseMix > 0.25F ? Math.round((float) (Math.sin(timeSec * 58.0) * 3.2 + Math.cos(timeSec * 93.0) * 1.8) * st.phaseMix) : 0;
        int jy = st.phaseMix > 0.25F ? Math.round((float) (Math.sin(timeSec * 71.0) * 1.9) * st.phaseMix) : 0;

        GuiGraphics g = event.getGuiGraphics();
        int sw = mc.getWindow().getGuiScaledWidth();
        int x = (sw - DRAW_W) / 2 + jx;
        int y = Math.max(4, event.getY() - 2) + jy;

        // 1. 先绘制内槽动态血量着色器（1px 内缩藏在金属框边下防漏缝）
        float fx0 = x + DRAW_W * TROUGH_U0;
        float fy0 = y + DRAW_H * TROUGH_V0;
        float fx1 = x + DRAW_W * TROUGH_U1;
        float fy1 = y + DRAW_H * TROUGH_V1;
        drawInnerBar(g, fx0, fy0, fx1, fy1, (float) (timeSec % 1000.0), hp, st.ghostHp, st.phaseMix, st.hurtFlash);

        // 2. 叠加绘制原生 203×38（0.75× 零缩放像素绘制）冷钢暗房外框
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.blit(FRAME_TEX, x, y, DRAW_W, DRAW_H, 0.0F, 0.0F, TEX_W, TEX_H, TEX_W, TEX_H);
        RenderSystem.disableBlend();
    }

    private static void drawInnerBar(GuiGraphics g, float x0, float y0, float x1, float y1,
                                     float time, float hp, float ghost, float phase, float hurt) {
        if (shader == null) {
            int ix = Math.round(x0), iy = Math.round(y0), ix1 = Math.round(x1), iy1 = Math.round(y1);
            int w = Math.max(1, ix1 - ix);
            g.fill(ix, iy, ix1, iy1, 0xFF1C090E);
            int fw = Math.round(w * (phase > 0.5F ? (0.3F + 0.6F * Math.abs((float) Math.sin(time * 24.0))) : hp));
            g.fill(ix, iy, ix + fw, iy1, 0xFFD8182E);
            return;
        }
        var uT = shader.getUniform("BarTime");
        var uH = shader.getUniform("BarHp");
        var uG = shader.getUniform("BarGhost");
        var uP = shader.getUniform("BarPhase");
        var uHt = shader.getUniform("BarHurt");
        if (uT != null) uT.set(time);
        if (uH != null) uH.set(hp);
        if (uG != null) uG.set(ghost);
        if (uP != null) uP.set(phase);
        if (uHt != null) uHt.set(hurt);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(() -> shader);
        Matrix4f mat = g.pose().last().pose();
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        bb.addVertex(mat, x0, y1, 0.0F).setUv(0.0F, 1.0F).setColor(255, 255, 255, 255);
        bb.addVertex(mat, x1, y1, 0.0F).setUv(1.0F, 1.0F).setColor(255, 255, 255, 255);
        bb.addVertex(mat, x1, y0, 0.0F).setUv(1.0F, 0.0F).setColor(255, 255, 255, 255);
        bb.addVertex(mat, x0, y0, 0.0F).setUv(0.0F, 0.0F).setColor(255, 255, 255, 255);
        BufferUploader.drawWithShader(bb.buildOrThrow());
        RenderSystem.disableBlend();
    }

    @Nullable
    private static Level2StaffBossEntity findBoss(Minecraft mc, UUID barId) {
        if (mc.level == null) return null;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof Level2StaffBossEntity b && barId.equals(b.getBossBarId())) {
                return b;
            }
        }
        return null;
    }

    private static boolean isBossBarName(LerpingBossEvent bar) {
        Component name = bar.getName();
        return name != null && name.getContents() instanceof TranslatableContents tc && KEY.equals(tc.getKey());
    }

    public static void clear() {
        STATES.clear();
    }
}
