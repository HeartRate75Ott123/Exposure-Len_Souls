package com.plumejade.lensouls.jicanggui.client.arena;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.plumejade.lensouls.ability.client.sky.TimeFreezeSky;
import com.plumejade.lensouls.jicanggui.client.shader.JicangguiShaders;
import net.minecraft.client.Camera;
import net.minecraft.client.GraphicsStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

/**
 * 「终焉圣骸 · 五指悬庭」动态天空着色器渲染器。
 * <p>
 * 采用与 {@link TimeFreezeSky} 一致的 {@code AFTER_LEVEL}（Fabulous 用 {@code AFTER_SKY}）
 * 远平面 {@code z = 1.0 + GL_LEQUAL} 深度掩码全屏 pass：
 * <ul>
 *   <li>无需修改 Iris G-Buffer 或引入 Iris 编译期依赖，在原版 / Sodium / Iris 1.8.14 光影下均稳定工作；</li>
 *   <li>强度直接取自 {@link FiveFingerArenaAtmosphere#advanceRenderIntensity()}，与结构音乐同步淡入淡出；</li>
 *   <li>时停冻结天穹激活或镜头处于水下/岩浆/致盲状态时自动退避。</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
public final class FiveFingerArenaSky {

    private static final float EPSILON = 0.003F;

    private FiveFingerArenaSky() {
    }

    /** 强度达到一定比例后隐藏原版方块云，避免云层写深度切碎自定义天穹。 */
    public static boolean shouldSuppressVanillaClouds() {
        return FiveFingerArenaAtmosphere.getIntensity() > 0.35F;
    }

    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        RenderLevelStageEvent.Stage stage = event.getStage();
        boolean fabulous = mc.options.graphicsMode().get() == GraphicsStatus.FABULOUS;
        boolean drawHere = fabulous
                ? stage == RenderLevelStageEvent.Stage.AFTER_SKY
                : stage == RenderLevelStageEvent.Stage.AFTER_LEVEL;
        if (!drawHere) return;

        float intensity = FiveFingerArenaAtmosphere.advanceRenderIntensity();
        if (intensity <= EPSILON) return;
        if (TimeFreezeSky.isSkyActive()) return;
        if (!canRenderSky(mc)) return;

        ShaderInstance shader = JicangguiShaders.arenaSkyShader;
        if (shader == null) return;

        draw(mc, shader, mc.gameRenderer.getMainCamera(), event.getProjectionMatrix(), intensity, !fabulous);
    }

    private static boolean canRenderSky(Minecraft mc) {
        if (mc.player == null || mc.level == null) return false;
        Camera camera = mc.gameRenderer.getMainCamera();
        if (camera.getFluidInCamera() != FogType.NONE) return false;
        if (camera.getEntity() instanceof LivingEntity living
                && (living.hasEffect(MobEffects.BLINDNESS) || living.hasEffect(MobEffects.DARKNESS))) {
            return false;
        }
        return true;
    }

    private static void draw(Minecraft mc, ShaderInstance shader, Camera camera,
                             Matrix4f projection, float intensity, boolean depthTest) {
        RenderTarget main = mc.getMainRenderTarget();
        if (main == null || main.width <= 0 || main.height <= 0) return;

        float tanHalfFov = Math.abs(projection.m11()) > 1.0E-4F ? 1.0F / Math.abs(projection.m11()) : 0.70F;
        float aspect = (float) main.width / (float) Math.max(1, main.height);

        Vector3f forward = camera.getLookVector();
        Vector3f up = camera.getUpVector();
        Vector3f right = new Vector3f(camera.getLeftVector()).negate();

        // 计算从相机指向五指悬庭中心的方向，用于锚定高空圣光晕方位
        Vector3f arenaDir = new Vector3f(0.0F, 0.25F, -1.0F).normalize();
        BlockPos anchor = FiveFingerArenaAtmosphere.getAnchorPos();
        if (anchor != null) {
            Vec3 camPos = camera.getPosition();
            float dx = (float) (anchor.getX() + 0.5D - camPos.x);
            float dy = (float) (anchor.getY() + 45.0D - camPos.y);
            float dz = (float) (anchor.getZ() + 0.5D - camPos.z);
            float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (len > 1.0E-3F) {
                arenaDir.set(dx / len, dy / len, dz / len);
            }
        }

        main.bindWrite(true);

        RenderSystem.assertOnRenderThread();
        RenderSystem.disableCull();
        RenderSystem.disableScissor();
        RenderSystem.depthMask(false);
        if (depthTest) {
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
        } else {
            RenderSystem.disableDepthTest();
        }
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShader(() -> shader);

        set1f(shader, "SkyTime", (float) ((System.nanoTime() % 3_600_000_000_000L) / 1.0E9));
        set1f(shader, "SkyIntensity", intensity);
        set2f(shader, "SkyScreenSize", main.width, main.height);
        set1f(shader, "SkyTanHalfFov", tanHalfFov);
        set1f(shader, "SkyAspect", aspect);
        set3f(shader, "SkyCamForward", forward.x(), forward.y(), forward.z());
        set3f(shader, "SkyCamUp", up.x(), up.y(), up.z());
        set3f(shader, "SkyCamRight", right.x(), right.y(), right.z());
        set3f(shader, "SkyArenaDir", arenaDir.x(), arenaDir.y(), arenaDir.z());

        BufferBuilder buffer = Tesselator.getInstance()
                .begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        buffer.addVertex(-1.0F, -1.0F, 0.0F);
        buffer.addVertex(1.0F, -1.0F, 0.0F);
        buffer.addVertex(1.0F, 1.0F, 0.0F);
        buffer.addVertex(-1.0F, 1.0F, 0.0F);
        BufferUploader.drawWithShader(buffer.buildOrThrow());

        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.enableCull();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static void set1f(ShaderInstance s, String name, float v) {
        var u = s.getUniform(name);
        if (u != null) u.set(v);
    }

    private static void set2f(ShaderInstance s, String name, float a, float b) {
        var u = s.getUniform(name);
        if (u != null) u.set(a, b);
    }

    private static void set3f(ShaderInstance s, String name, float a, float b, float c) {
        var u = s.getUniform(name);
        if (u != null) u.set(a, b, c);
    }
}
