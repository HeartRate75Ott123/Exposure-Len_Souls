package com.plumejade.lensouls.client.fx;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * 弱点透镜专属渲染器（超自然光学自动对焦 SDF 着色器，扁平锐利、克制辉光）。
 * <p>
 * 解决旧版“画在实体身体内部被模型挡住、折线太细像游戏准星”的问题：
 * <ul>
 *   <li>根据相机视线与目标包围盒计算朝向玩家的近表面，并对大型/不规则模型施加前置安全余量，
 *       正面、侧面、背面观察均可完整看到四角切角框、双半径精密弧与中心实心菱形；</li>
 *   <li>保留墙体射线校验与场景深度测试（{@code GL_LEQUAL}），绝不穿墙显示；</li>
 *   <li>同目标连续触发时旧实例加速退场，保持画面干脆克制。</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
public final class WeaknessFocusRenderer {

    /** 专属光学对焦着色器（由 LenSoulsClient 在 RegisterShadersEvent 注册）。 */
    public static ShaderInstance shader;

    private static final float HUMANOID_SPAN = 1.90F;
    private static final double MAX_RANGE_SQR = 64.0 * 64.0;
    private static final List<FocusInstance> INSTANCES = new ArrayList<>();
    private static final Random RNG = new Random();

    private WeaknessFocusRenderer() {
    }

    public static void clear() {
        INSTANCES.clear();
    }

    public static boolean wantsRender() {
        return !INSTANCES.isEmpty();
    }

    public static void trigger(ClientLevel level, LivingEntity target) {
        if (level == null || target == null || !target.isAlive()) return;
        int tid = target.getId();
        for (FocusInstance existing : INSTANCES) {
            if (existing.entityId == tid && !existing.accelerated) {
                existing.accelerated = true;
            }
        }
        INSTANCES.add(new FocusInstance(target, RNG.nextFloat() * 6.28318F));
    }

    public static void render(Minecraft mc, Vec3 camera, Matrix4f pose, float time, float dt) {
        if (INSTANCES.isEmpty()) return;
        ClientLevel level = mc.level;
        if (level == null) {
            INSTANCES.clear();
            return;
        }

        RenderSystem.disableDepthTest();
        try {
            Iterator<FocusInstance> it = INSTANCES.iterator();
            while (it.hasNext()) {
                FocusInstance inst = it.next();
                if (!inst.update(level, dt)) {
                    it.remove();
                    continue;
                }
                if (shader != null) {
                    inst.render(level, pose, camera, time);
                }
            }
        } finally {
            RenderSystem.enableDepthTest();
        }
    }

    private static final class FocusInstance {
        private static final float DURATION = 0.95F;

        private final int entityId;
        private Vec3 worldCenter;
        private float width;
        private float height;
        private final float seed;
        private float t;
        private boolean accelerated;

        FocusInstance(LivingEntity target, float seed) {
            this.entityId = target.getId();
            this.width = Math.max(0.40F, target.getBbWidth());
            this.height = Math.max(0.60F, target.getBbHeight());
            this.worldCenter = WorldFx.position(target).add(0.0, this.height * 0.52, 0.0);
            this.seed = seed;
        }

        boolean update(ClientLevel level, float dt) {
            t += accelerated ? dt * 2.6F : dt;
            if (t >= DURATION) return false;
            Entity e = level.getEntity(entityId);
            if (e != null && e.isAlive()) {
                width = Math.max(0.40F, e.getBbWidth());
                height = Math.max(0.60F, e.getBbHeight());
                worldCenter = WorldFx.position(e).add(0.0, height * 0.52, 0.0);
            }
            return true;
        }

        void render(ClientLevel level, Matrix4f pose, Vec3 camera, float time) {
            double distSqr = worldCenter.distanceToSqr(camera);
            if (distSqr > MAX_RANGE_SQR || distSqr < 0.04) return;
            float dist = (float) Math.sqrt(distSqr);

            float span = (float) Math.sqrt(width * width + height * height);
            float bodyScale = Mth.clamp(span / HUMANOID_SPAN, 0.60F, 3.20F);
            float distScale = Mth.clamp(dist / 14.0F, 1.0F, 1.60F);

            // 计算朝向相机的包围盒近表面 + 不规则大体型前置安全余量
            Vector3f center = new Vector3f(
                    (float) (worldCenter.x - camera.x),
                    (float) (worldCenter.y - camera.y),
                    (float) (worldCenter.z - camera.z));
            float xz = Math.max(Math.abs(center.x), Math.abs(center.z));
            float boxNear = Math.min(
                    (width * 0.5F) / Math.max(0.001F, xz),
                    (height * 0.5F) / Math.max(0.001F, Math.abs(center.y)));
            // 大型/不规则模型常有超出碰撞盒的头部/四肢/翅膀，额外前推安全距离保证完整可见
            float extraFront = 0.16F + 0.08F * bodyScale + Math.min(0.42F, width * 0.22F);
            float keepRatio = Math.max(0.65F / dist, 1.0F - boxNear - extraFront / dist);
            center.mul(keepRatio);

            // 保留真实墙体遮挡：若相机到目标胸口与表面点均被实心方块阻挡，绝不穿墙显示
            Vec3 placedWorld = new Vec3(camera.x + center.x, camera.y + center.y, camera.z + center.z);
            if (!hasLineOfSight(level, camera, placedWorld) && !hasLineOfSight(level, camera, worldCenter)) return;

            Vector3f[] axes = facingAxes(center);
            if (axes == null) return;

            float u = Mth.clamp(t / DURATION, 0.0F, 1.0F);
            float alpha = accelerated ? 0.72F : 1.0F;
            float halfSize = 0.98F * bodyScale * distScale;
            drawQuad(pose, center, axes[0], axes[1], halfSize, halfSize, u, alpha, seed);
        }
    }

    private static void drawQuad(Matrix4f pose, Vector3f center, Vector3f right, Vector3f up,
                                 float halfW, float halfH, float progress,
                                 float alpha, float seed) {
        set("WfProgress", progress);
        set("WfAlpha", alpha);
        set("WfSeed", seed);

        Vector3f rVec = new Vector3f(right).mul(halfW);
        Vector3f uVec = new Vector3f(up).mul(halfH);
        Vector3f p0 = new Vector3f(center).sub(rVec).sub(uVec);
        Vector3f p1 = new Vector3f(center).add(rVec).sub(uVec);
        Vector3f p2 = new Vector3f(center).add(rVec).add(uVec);
        Vector3f p3 = new Vector3f(center).sub(rVec).add(uVec);

        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX);
        b.addVertex(pose, p0.x, p0.y, p0.z).setUv(0F, 0F);
        b.addVertex(pose, p1.x, p1.y, p1.z).setUv(1F, 0F);
        b.addVertex(pose, p2.x, p2.y, p2.z).setUv(1F, 1F);
        b.addVertex(pose, p0.x, p0.y, p0.z).setUv(0F, 0F);
        b.addVertex(pose, p2.x, p2.y, p2.z).setUv(1F, 1F);
        b.addVertex(pose, p3.x, p3.y, p3.z).setUv(0F, 1F);
        MeshData mesh = b.build();
        if (mesh != null) {
            RenderSystem.setShader(() -> shader);
            BufferUploader.drawWithShader(mesh);
        }
    }

    private static boolean hasLineOfSight(ClientLevel level, Vec3 cam, Vec3 target) {
        if (cam.distanceToSqr(target) < 1.5) return true;
        ClipContext ctx = new ClipContext(cam, target, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE,
                Minecraft.getInstance().player);
        return level.clip(ctx).getType() == HitResult.Type.MISS;
    }

    private static Vector3f[] facingAxes(Vector3f center) {
        Vector3f view = new Vector3f(-center.x, -center.y, -center.z);
        if (view.lengthSquared() < 1.0E-6F) return null;
        view.normalize();
        Vector3f right = new Vector3f(0F, 1F, 0F).cross(view);
        if (right.lengthSquared() < 1.0E-5F) right.set(1F, 0F, 0F);
        right.normalize();
        Vector3f up = new Vector3f(view).cross(right).normalize();
        return new Vector3f[]{right, up};
    }

    private static void set(String name, float value) {
        if (shader == null) return;
        var u = shader.getUniform(name);
        if (u != null) u.set(value);
    }
}
