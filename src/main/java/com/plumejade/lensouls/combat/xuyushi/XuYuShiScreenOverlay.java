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

        // 2) 第一人称紧凑 3D 六角晶格小力场护盾（画在手部之上、HUD 之下）
        float parrySuccT = CombatArtsWorldRenderer.parrySuccessProgress(id, tick);
        float parryStance = CombatArtsWorldRenderer.parryStanceAlpha(id, tick);
        float rangedDepT = CombatArtsWorldRenderer.rangedDeployProgress(id, tick);

        float alpha = 0f;
        float scale = 1f;
        float hSpanDeg = 52f;
        float vSpanDeg = 34f;
        float yOffset = -0.25f;
        float hitRipple = 0f;
        float intensity = 1.28f;

        if (parrySuccT >= 0f) {
            float easeOut = 1f - (1f - parrySuccT) * (1f - parrySuccT);
            float fade = ease(1f - Math.max(0f, (parrySuccT - 0.18f) / 0.82f));
            scale = 1.0f + 0.54f * easeOut;
            alpha = 0.98f * fade;
            hSpanDeg = 64f;
            vSpanDeg = 42f;
            yOffset = -0.01f;
            hitRipple = Math.max(0.02f, parrySuccT);
            intensity = Mth.lerp(easeOut, 1.82f, 1.35f);
        } else if (parryStance > 0.01f) {
            float dep = CombatArtsWorldRenderer.parryDeployProgress(id, tick);
            float springScale = dep < 0.70f
                    ? Mth.lerp(ease(dep / 0.70f), 0.38f, 1.06f)
                    : Mth.lerp(ease((dep - 0.70f) / 0.30f), 1.06f, 1.00f);
            scale = springScale + 0.012f * Mth.sin(time * 5.2f);
            alpha = 0.96f * parryStance;
            hSpanDeg = 64f;
            vSpanDeg = 42f;
            yOffset = -0.01f;
            hitRipple = 0f;
            intensity = Mth.lerp(dep, 1.62f, 1.30f);
        } else if (rangedDepT >= 0f) {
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
            hSpanDeg = 56f;
            vSpanDeg = 36f;
            yOffset = -0.06f;
            intensity = 1.30f;
        }

        if (alpha > 0.01f) {
            ShaderInstance volShader = XuYuShiShaders.volume();
            if (volShader != null) {
                float baseRadius = (rangedDepT >= 0f && parrySuccT < 0f && parryStance <= 0.01f) ? 0.66f : 0.74f;
                float zApex = (rangedDepT >= 0f && parrySuccT < 0f && parryStance <= 0.01f) ? -1.44f : -1.40f;
                drawFirstPersonShield(mc, gui, volShader, time,
                        baseRadius * scale, hSpanDeg, vSpanDeg, yOffset, zApex,
                        alpha, hitRipple, intensity);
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

            // Dead-on symmetrical framing around the crosshair so top/bottom/left/right align evenly.
            final float fwdX = 0f, fwdY = 0f, fwdZ = 1f;
            final float rightX = 1f, rightY = 0f, rightZ = 0f;
            final float upX = 0f, upY = 1f, upZ = 0f;

            // Pull dome center back along -fwd so the front apex sits cleanly at zCenter.
            float cx = -fwdX * radius;
            float cy = yOffset - fwdY * radius;
            float cz = zCenter - fwdZ * radius;

            int uSegs = 16;
            int vSegs = 10;
            double halfH = Math.toRadians(hSpanDeg * 0.5);
            double halfV = Math.toRadians(vSpanDeg * 0.5);

            BufferBuilder buf = Tesselator.getInstance().begin(
                    VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL);
            for (int j = 0; j < vSegs; j++) {
                float v0 = (float) j / vSegs;
                float v1 = (float) (j + 1) / vSegs;
                double el0 = -halfV + 2.0 * halfV * v0;
                double el1 = -halfV + 2.0 * halfV * v1;
                double cEl0 = Math.cos(el0), sEl0 = Math.sin(el0);
                double cEl1 = Math.cos(el1), sEl1 = Math.sin(el1);

                for (int i = 0; i < uSegs; i++) {
                    float u0 = (float) i / uSegs;
                    float u1 = (float) (i + 1) / uSegs;
                    double az0 = -halfH + 2.0 * halfH * u0;
                    double az1 = -halfH + 2.0 * halfH * u1;

                    emitVertex(buf, pose, cx, cy, cz,
                            fwdX, fwdY, fwdZ, rightX, rightY, rightZ, upX, upY, upZ,
                            radius, az0, cEl0, sEl0, u0, v0, alpha);
                    emitVertex(buf, pose, cx, cy, cz,
                            fwdX, fwdY, fwdZ, rightX, rightY, rightZ, upX, upY, upZ,
                            radius, az1, cEl0, sEl0, u1, v0, alpha);
                    emitVertex(buf, pose, cx, cy, cz,
                            fwdX, fwdY, fwdZ, rightX, rightY, rightZ, upX, upY, upZ,
                            radius, az1, cEl1, sEl1, u1, v1, alpha);
                    emitVertex(buf, pose, cx, cy, cz,
                            fwdX, fwdY, fwdZ, rightX, rightY, rightZ, upX, upY, upZ,
                            radius, az0, cEl1, sEl1, u0, v1, alpha);
                }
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

    private static void emitVertex(BufferBuilder buf, Matrix4f pose,
                                   float cx, float cy, float cz,
                                   float fwdX, float fwdY, float fwdZ,
                                   float rightX, float rightY, float rightZ,
                                   float upX, float upY, float upZ,
                                   float radius, double az, double cEl, double sEl,
                                   float u, float v, float alpha) {
        double cAz = Math.cos(az), sAz = Math.sin(az);
        float nx = (float) (fwdX * (cEl * cAz) + rightX * (cEl * sAz) + upX * sEl);
        float ny = (float) (fwdY * (cEl * cAz) + rightY * (cEl * sAz) + upY * sEl);
        float nz = (float) (fwdZ * (cEl * cAz) + rightZ * (cEl * sAz) + upZ * sEl);
        buf.addVertex(pose, cx + nx * radius, cy + ny * radius, cz + nz * radius)
                .setUv(u, v)
                .setColor(ICE_R, ICE_G, ICE_B, alpha)
                .setNormal(nx, ny, nz);
    }

    private static void drawMesh(BufferBuilder buf) {
        MeshData mesh = buf.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
    }
}
