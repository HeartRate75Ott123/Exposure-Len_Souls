package com.plumejade.lensouls.client.fx;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.plumejade.lensouls.ability.client.GravityTetherRenderer;
import com.plumejade.lensouls.ability.client.SpatialWarpOutlineRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.lwjgl.opengl.GL11;

/**
 * 世界空间特效的统一绘制入口（AFTER_LEVEL，Iris 兼容）。
 */
@OnlyIn(Dist.CLIENT)
public final class WorldFxPass {

    private static long lastNanos;
    private static boolean drawnThisFrame;
    public static float time;

    private WorldFxPass() {
    }

    public static void beginFrame() {
        drawnThisFrame = false;
    }

    public static void reset() {
        lastNanos = 0L;
        drawnThisFrame = false;
        time = 0.0F;
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL
                || com.plumejade.lensouls.integration.IrisCompat.isRenderingShadowPass()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.screen != null) return;
        if (io.github.mortuusars.exposure.client.capture.task.BackgroundScreenshotCaptureTask.isCapturing()) return;
        if (drawnThisFrame) return;
        drawnThisFrame = true;

        long now = System.nanoTime();
        float dt = lastNanos == 0L ? 0.0F : Math.min((now - lastNanos) / 1.0E9F, 0.1F);
        lastNanos = now;
        time += dt;

        boolean warp = SpatialWarpOutlineRenderer.wantsRender();
        boolean tether = GravityTetherRenderer.wantsRender();
        boolean bursts = WorldFxBursts.wantsRender();
        boolean soulSever = SoulSeverRenderer.wantsRender();
        boolean weaknessFocus = WeaknessFocusRenderer.wantsRender();
        boolean opticalFilter = OpticalFilterRenderer.wantsRender();
        boolean staff = Level2StaffFx.wantsRender();
        boolean core = ToughnessCoreRenderer.wantsRender();
        boolean aura = ElementAuraRenderer.prepare(mc, event.getCamera().getPosition(), dt);
        boolean blades = SoulBladeTrailRenderer.wantsRender();
        boolean combatArts = com.plumejade.lensouls.combat.vfx.CombatArtsWorldRenderer.wantsRender();
        boolean dots = SoulDotTargetRenderer.wantsRender();
        boolean freeze = TimeStopEntityRenderer.wantsRender();
        boolean sparks = ElementGpuParticles.wantsRender();
        if (!warp && !tether && !bursts && !soulSever && !weaknessFocus && !opticalFilter && !staff && !core && !aura && !blades && !combatArts && !dots && !freeze && !sparks) return;

        Vec3 camera = event.getCamera().getPosition();
        Matrix4f identity = new Matrix4f();

        try (FxRenderScope scope = new FxRenderScope()) {
            Matrix4fStack modelView = RenderSystem.getModelViewStack();
            RenderSystem.backupProjectionMatrix();
            modelView.pushMatrix();
            try {
                RenderSystem.setProjectionMatrix(new Matrix4f(event.getProjectionMatrix()),
                        VertexSorting.DISTANCE_TO_ORIGIN);
                modelView.set(event.getModelViewMatrix());
                RenderSystem.applyModelViewMatrix();

                var main = mc.getMainRenderTarget();
                main.bindWrite(true);
                RenderSystem.disableCull();
                RenderSystem.disableScissor();
                RenderSystem.depthMask(false);
                RenderSystem.enableDepthTest();
                RenderSystem.depthFunc(GL11.GL_LEQUAL);
                RenderSystem.enableBlend();
                RenderSystem.blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE);
                RenderSystem.enablePolygonOffset();
                RenderSystem.polygonOffset(-1.0F, -2.0F);
                RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

                float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
                WorldFx.prepareFrame(partialTick, event.getProjectionMatrix(), mc.getMainRenderTarget().height);
                if (warp) SpatialWarpOutlineRenderer.render(camera, identity, time, dt);
                if (tether) GravityTetherRenderer.render(mc, camera, identity, time, dt, partialTick);
                RenderSystem.blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
                if (aura) ElementAuraRenderer.render(mc, camera, identity, time, dt, event.getFrustum());
                if (dots) SoulDotTargetRenderer.render(mc, camera, identity, time, dt);
                if (blades) SoulBladeTrailRenderer.render(mc, camera, identity, time, dt);
                if (combatArts) com.plumejade.lensouls.combat.vfx.CombatArtsWorldRenderer.render(mc, camera, identity, time, partialTick, event.getFrustum());
                if (bursts) WorldFxBursts.render(mc, camera, identity, time, dt);
                if (soulSever) SoulSeverRenderer.render(mc, camera, identity, time, dt);
                if (weaknessFocus) WeaknessFocusRenderer.render(mc, camera, identity, time, dt);
                if (opticalFilter) OpticalFilterRenderer.render(mc, camera, identity, time, dt);
                if (freeze) TimeStopEntityRenderer.render(mc, camera, identity, time, dt);
                if (sparks || ElementGpuParticles.wantsRender()) {
                    ElementGpuParticles.render(mc, camera, identity, time, dt);
                }
                RenderSystem.blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE);
                if (staff) Level2StaffFx.render(mc, camera, identity, time, dt, partialTick);
                // 胸口双层菱形韧性核心最后置顶绘制（自身内部做射线遮挡检测并临时关深度测试）
                if (core) ToughnessCoreRenderer.render(mc, camera, identity, time, dt);
            } finally {
                modelView.popMatrix();
                RenderSystem.applyModelViewMatrix();
                RenderSystem.restoreProjectionMatrix();
            }
        }
    }
}
