package com.plumejade.lensouls.combat.xuyushi;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.plumejade.lensouls.combat.vfx.CombatArtsWorldRenderer;
import com.plumejade.lensouls.combat.vfx.CombatMesh;
import io.github.mortuusars.exposure.client.capture.task.BackgroundScreenshotCaptureTask;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

import static com.plumejade.lensouls.combat.vfx.CombatMotion.ease;

/**
 * 「虚与实」第一人称置顶屏幕层（RenderGuiEvent.Pre：在第一人称手部之上、准星与快捷栏之下）：
 * 1. 红槽攻击增益 / 蓝槽护盾减伤 屏幕边缘着色器叠层（中心 75% x 72% 严格保持全透明）。
 * 2. 蓝槽紧凑 3D 六角晶格力场小弧盾（弹反架势 / 弹反成功震开 / 远程切蓝开盾交接）。
 */
@OnlyIn(Dist.CLIENT)
public final class XuYuShiScreenOverlay {

    private static final float ICE_R = 0x42 / 255f;
    private static final float ICE_G = 0xD4 / 255f;
    private static final float ICE_B = 1.0f;

    private XuYuShiScreenOverlay() {}

    @SubscribeEvent
    public static void onRenderGuiPre(RenderGuiEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui || mc.player.isSpectator()) return;
        if (!mc.options.getCameraType().isFirstPerson()) return;
        if (mc.screen != null || BackgroundScreenshotCaptureTask.isCapturing()) return;

        int id = mc.player.getId();
        double tick = mc.level.getGameTime() + event.getPartialTick().getGameTimeDeltaPartialTick(false);
        float time = (Util.getMillis() % 3600000L) / 1000.0f;
        GuiGraphics gui = event.getGuiGraphics();

        // 1) 红/蓝增益屏幕边缘常驻着色器
        float redStr = CombatArtsWorldRenderer.envelope(id, GuardTimerPacket.RED, tick);
        float blueStr = CombatArtsWorldRenderer.envelope(id, GuardTimerPacket.GUARD, tick);
        if (redStr > 0.005f || blueStr > 0.005f) {
            ShaderInstance edgeShader = XuYuShiShaders.edge();
            if (edgeShader != null) {
                float redRem = CombatArtsWorldRenderer.remaining(id, GuardTimerPacket.RED, tick);
                float redHit = CombatArtsWorldRenderer.redHitPulse(id, tick);
                float redAct = CombatArtsWorldRenderer.redActivatePulse(id, tick);
                float blueRem = CombatArtsWorldRenderer.remaining(id, GuardTimerPacket.GUARD, tick);
                float blueDr = CombatArtsWorldRenderer.blueDrRippleProgress(id, tick);
                float blueDep = CombatArtsWorldRenderer.blueDeployPulse(id, tick);
                drawScreenEdge(gui, edgeShader, time, redStr, redRem, redHit, redAct,
                        blueStr, blueRem, blueDr, blueDep);
            }
        }

        // 2) 远程蓝槽开盾瞬时展开（近战弹反气浪已统一移至 3D 世界空间 CombatArtsWorldRenderer）
        float rangedDepT = CombatArtsWorldRenderer.rangedDeployProgress(id, tick);
        if (rangedDepT >= 0f) {
            float alpha;
            float scale;
            float hitRipple = 0f;
            if (rangedDepT < 0.18f) {
                float k = ease(rangedDepT / 0.18f);
                scale = Mth.lerp(k, 0.45f, 1.0f);
                alpha = Mth.lerp(k, 0f, 0.94f);
            } else if (rangedDepT < 0.58f) {
                float k = (rangedDepT - 0.18f) / 0.40f;
                scale = Mth.lerp(k, 1.0f, 1.04f);
                alpha = 0.94f;
            } else {
                float k = ease((rangedDepT - 0.58f) / 0.42f);
                scale = Mth.lerp(k, 1.04f, 1.28f);
                alpha = Mth.lerp(k, 0.94f, 0f);
                hitRipple = 0.15f + 0.72f * rangedDepT;
            }
            if (alpha > 0.01f) {
                ShaderInstance volShader = XuYuShiShaders.volume();
                if (volShader != null) {
                    drawFirstPersonShield(mc, gui, volShader, time,
                            0.66f * scale, 56f, 36f, -0.06f, -1.44f,
                            alpha, hitRipple, 1.30f);
                }
            }
        }
    }

    private static void drawScreenEdge(GuiGraphics gui, ShaderInstance shader, float time,
                                       float redStr, float redRem, float redHit, float redAct,
                                       float blueStr, float blueRem, float blueDr, float blueDep) {
        int w = gui.guiWidth();
        int h = gui.guiHeight();
        gui.flush();

        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();

        RenderSystem.setShader(() -> shader);
        var uTime = shader.getUniform("EdgeTime");
        if (uTime != null) uTime.set(time);
        var uAspect = shader.getUniform("EdgeAspect");
        if (uAspect != null) uAspect.set((float) w / Math.max(1f, (float) h));
        var uRed = shader.getUniform("EdgeRed");
        if (uRed != null) uRed.set(redStr, redRem, redHit, redAct);
        var uBlue = shader.getUniform("EdgeBlue");
        if (uBlue != null) uBlue.set(blueStr, blueRem, blueDr, blueDep);

        Matrix4f mat = gui.pose().last().pose();
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        buf.addVertex(mat, 0f, h, 0f).setUv(0f, 1f).setColor(1f, 1f, 1f, 1f);
        buf.addVertex(mat, w, h, 0f).setUv(1f, 1f).setColor(1f, 1f, 1f, 1f);
        buf.addVertex(mat, w, 0f, 0f).setUv(1f, 0f).setColor(1f, 1f, 1f, 1f);
        buf.addVertex(mat, 0f, 0f, 0f).setUv(0f, 0f).setColor(1f, 1f, 1f, 1f);
        drawMesh(buf);

        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    private static void drawFirstPersonShield(Minecraft mc, GuiGraphics gui, ShaderInstance shader,
                                              float time, float radius, float hSpanDeg, float vSpanDeg,
                                              float yOffset, float zCenter,
                                              float alpha, float hitRipple, float intensity) {
        gui.flush();
        float aspect = Math.max(0.5f, (float) mc.getWindow().getWidth() / Math.max(1, mc.getWindow().getHeight()));
        Matrix4f persp = new Matrix4f().perspective((float) Math.toRadians(60.0), aspect, 0.05f, 10.0f);
        Matrix4f pose = new Matrix4f();

        RenderSystem.backupProjectionMatrix();
        Matrix4fStack mv = RenderSystem.getModelViewStack();
        mv.pushMatrix();
        mv.identity();
        RenderSystem.applyModelViewMatrix();
        try {
            RenderSystem.setProjectionMatrix(persp, VertexSorting.DISTANCE_TO_ORIGIN);
            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();

            RenderSystem.setShader(() -> shader);
            var uTime = shader.getUniform("CvTime");
            if (uTime != null) uTime.set(time);
            var uProg = shader.getUniform("CvProgress");
            if (uProg != null) uProg.set(hitRipple);
            var uMode = shader.getUniform("CvMode");
            if (uMode != null) uMode.set(1.0f);
            var uInt = shader.getUniform("CvIntensity");
            if (uInt != null) uInt.set(intensity);

            // 第一人称使用单位基，局部法线直接对应屏幕空间的 x、y、z。
            float cz = zCenter - radius;
            CombatMesh shield = CombatMesh.shield(16, 10, hSpanDeg, vSpanDeg);
            BufferBuilder buf = Tesselator.getInstance().begin(
                    VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL);
            for (int i = 0; i < shield.size(); i++) {
                CombatMesh.Point p = shield.point(i);
                float nx = (float) p.x(), ny = (float) p.y(), nz = (float) p.z();
                buf.addVertex(pose, nx * radius, yOffset + ny * radius, cz + nz * radius)
                        .setUv(p.u(), p.v())
                        .setColor(ICE_R, ICE_G, ICE_B, alpha)
                        .setNormal(nx, ny, nz);
            }
            drawMesh(buf);
        } finally {
            mv.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
        }
    }

    private static void drawMesh(BufferBuilder buf) {
        MeshData mesh = buf.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
    }
}
