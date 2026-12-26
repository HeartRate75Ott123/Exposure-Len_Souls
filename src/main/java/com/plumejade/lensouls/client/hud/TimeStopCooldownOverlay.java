package com.plumejade.lensouls.client.hud;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.plumejade.lensouls.ability.AbilityType;
import com.plumejade.lensouls.ability.CameraAbilityStore;
import com.plumejade.lensouls.ability.client.ClientFreezeCache;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.lwjgl.opengl.GL11;

/**
 * 时间定格冷却取景框叠加层（方案 A：冷银霜角 + 12 刻度细圈 + 发光剩余弧线）。
 * <p>
 * 仅在打开取景器、选中 {@link AbilityType#TIME_STOP} 且处于冷却期间显示；
 * 切换能力或离开取景器时自动平滑淡出。
 */
@OnlyIn(Dist.CLIENT)
public final class TimeStopCooldownOverlay {

    public static ShaderInstance shader;

    private static float alpha;
    private static float shownProgress;
    private static long lastNanos;
    private static float time;

    private TimeStopCooldownOverlay() {
    }

    public static void reset() {
        alpha = 0.0F;
        shownProgress = 0.0F;
        lastNanos = 0L;
        time = 0.0F;
    }

    public static void render() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            reset();
            return;
        }
        if (!RenderSystem.isOnRenderThread()) return;

        long now = System.nanoTime();
        float dt = lastNanos == 0L ? 0.0F : Math.min((now - lastNanos) / 1.0E9F, 0.1F);
        lastNanos = now;
        time += dt;

        boolean isTimeStopSelected = isLookingTimeStop(mc);
        float frac = ClientFreezeCache.getCooldownFraction();
        boolean show = isTimeStopSelected && frac > 0.005F && !mc.options.hideGui && mc.screen == null;

        float targetA = show ? 1.0F : 0.0F;
        float speed = show ? 6.5F : 4.2F;
        alpha += (targetA - alpha) * Math.min(1.0F, dt * speed);
        if (alpha < 0.004F) {
            alpha = 0.0F;
            return;
        }
        if (show) {
            shownProgress += (frac - shownProgress) * Math.min(1.0F, dt * 12.0F);
        }

        if (shader == null) return;
        var main = mc.getMainRenderTarget();
        if (main == null || main.width <= 0 || main.height <= 0) return;

        main.bindWrite(true);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.disableScissor();
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA,
                GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShader(() -> shader);

        set2f("TsScreenSize", main.width, main.height);
        set1f("TsTime", time);
        set1f("TsAlpha", alpha);
        set1f("TsProgress", shownProgress);

        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        b.addVertex(-1.0F, -1.0F, 0.0F);
        b.addVertex(1.0F, -1.0F, 0.0F);
        b.addVertex(1.0F, 1.0F, 0.0F);
        b.addVertex(-1.0F, 1.0F, 0.0F);
        BufferUploader.drawWithShader(b.buildOrThrow());

        RenderSystem.disableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static boolean isLookingTimeStop(Minecraft mc) {
        try {
            var vf = io.github.mortuusars.exposure.client.camera.CameraClient.viewfinder();
            if (vf == null || !vf.isLookingThrough()) return false;
        } catch (Throwable ignored) {
            return false;
        }
        AbilityType type = CameraAbilityStore.getSelectedType(mc.player.getMainHandItem());
        if (type == null) type = CameraAbilityStore.getSelectedType(mc.player.getOffhandItem());
        if (type == null) type = com.plumejade.lensouls.ability.client.ClientAbilityCache.getEnabled();
        return type == AbilityType.TIME_STOP;
    }

    private static void set1f(String name, float v) {
        var u = shader.getUniform(name);
        if (u != null) u.set(v);
    }

    private static void set2f(String name, float a, float b) {
        var u = shader.getUniform(name);
        if (u != null) u.set(a, b);
    }
}
