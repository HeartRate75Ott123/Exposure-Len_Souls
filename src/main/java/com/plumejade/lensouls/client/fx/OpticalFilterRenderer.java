package com.plumejade.lensouls.client.fx;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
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
 * 药水玻璃板滤镜命中专属渲染器（统一泛用「光学对焦注入法印」）。
 * <p>
 * 无论单药水、多药水或任意模组药水，统一使用「冷银镜青 + 棱镜微边」光学注入法印：
 * <ul>
 *   <li><b>打到怪物 / 其他生物（世界空间）</b>：冷银断续光学咬合环（8 刻度 + 4 向心注入矢）迅速收束，
 *       中心显影菱晶确认，随即镜青棱镜注入波向外荡开；墙体射线防穿墙 + 临时关深度测试确保全方向完整可见；</li>
 *   <li><b>打到本地玩家自身（第一人称）</b>：屏幕四周柔和冷银镜青镀膜微晕，绝不挡中心视野。</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
public final class OpticalFilterRenderer {

    /** 专属泛用光学对焦注入法印着色器（由 LenSoulsClient 注册）。 */
    public static ShaderInstance shader;

    /** 统一泛用光学镜青微粒色（不随药水杂色乱跳）。 */
    private static final int UNIFIED_OPTICAL_RGB = 0x66D6EA;
    private static final float HUMANOID_SPAN = 1.90F;
    private static final double MAX_RANGE_SQR = 64.0 * 64.0;
    private static final List<FilterInstance> INSTANCES = new ArrayList<>();
    private static final Random RNG = new Random();

    private OpticalFilterRenderer() {
    }

    public static void clear() {
        INSTANCES.clear();
    }

    public static boolean wantsRender() {
        return !INSTANCES.isEmpty();
    }

    public static void trigger(ClientLevel level, Entity target, float r, float g, float b) {
        if (level == null || target == null) return;

        Minecraft mc = Minecraft.getInstance();
        boolean isSelfFp = mc.player != null
                && mc.player.getId() == target.getId()
                && mc.options.getCameraType() == CameraType.FIRST_PERSON;

        if (isSelfFp) {
            ScreenFxManager.push(new FilterCoatingScreenFx());
            return;
        }

        int tid = target.getId();
        for (FilterInstance existing : INSTANCES) {
            if (existing.entityId == tid && !existing.accelerated) {
                existing.accelerated = true;
            }
        }
        INSTANCES.add(new FilterInstance(target, RNG.nextFloat() * 6.28318F));

        float span = (float) Math.sqrt(target.getBbWidth() * target.getBbWidth()
                + target.getBbHeight() * target.getBbHeight());
        float scale = Mth.clamp(span / HUMANOID_SPAN, 0.58F, 3.20F);
        CameraPhotonBridge.playFilterCoatingMotes(level,
                WorldFx.position(target).add(0.0, target.getBbHeight() * 0.52, 0.0), UNIFIED_OPTICAL_RGB, scale);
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
            Iterator<FilterInstance> it = INSTANCES.iterator();
            while (it.hasNext()) {
                FilterInstance inst = it.next();
                if (!inst.update(level, dt)) {
                    it.remove();
                    continue;
                }
                if (shader != null) {
                    inst.render(level, pose, camera);
                }
            }
        } finally {
            RenderSystem.enableDepthTest();
        }
    }

    private static final class FilterInstance {
        private final int entityId;
        private Vec3 centerWorld;
        private float width;
        private float height;
        private final float seed;
        private float t;
        private boolean accelerated;

        FilterInstance(Entity target, float seed) {
            this.entityId = target.getId();
            this.width = Math.max(0.42F, target.getBbWidth());
            this.height = Math.max(0.65F, target.getBbHeight());
            this.centerWorld = WorldFx.position(target).add(0.0, this.height * 0.54, 0.0);
            this.seed = seed;
        }

        private float bodyScale() {
            float span = (float) Math.sqrt(width * width + height * height);
            return Mth.clamp(span / HUMANOID_SPAN, 0.60F, 3.30F);
        }

        private float duration() {
            return 0.82F + 0.12F * Math.min(2.0F, Math.max(0.0F, bodyScale() - 1.0F));
        }

        boolean update(ClientLevel level, float dt) {
            t += accelerated ? dt * 2.4F : dt;
            if (t >= duration()) return false;
            Entity e = level.getEntity(entityId);
            if (e != null && e.isAlive()) {
                width = Math.max(0.42F, e.getBbWidth());
                height = Math.max(0.65F, e.getBbHeight());
                centerWorld = WorldFx.position(e).add(0.0, height * 0.54, 0.0);
            }
            return true;
        }

        void render(ClientLevel level, Matrix4f pose, Vec3 camera) {
            double distSqr = centerWorld.distanceToSqr(camera);
            if (distSqr > MAX_RANGE_SQR || distSqr < 0.04) return;
            float dist = (float) Math.sqrt(distSqr);

            float scale = bodyScale();
            float distScale = Mth.clamp(dist / 15.0F, 1.0F, 1.55F);

            Vector3f center = new Vector3f(
                    (float) (centerWorld.x - camera.x),
                    (float) (centerWorld.y - camera.y),
                    (float) (centerWorld.z - camera.z));
            float xz = Math.max(Math.abs(center.x), Math.abs(center.z));
            float boxNear = Math.min(
                    (width * 0.5F) / Math.max(0.001F, xz),
                    (height * 0.5F) / Math.max(0.001F, Math.abs(center.y)));
            float extraFront = 0.14F + 0.07F * scale + Math.min(0.36F, width * 0.18F);
            center.mul(Math.max(0.60F / dist, 1.0F - boxNear - extraFront / dist));

            Vec3 placedWorld = new Vec3(camera.x + center.x, camera.y + center.y, camera.z + center.z);
            if (!hasLineOfSight(level, camera, placedWorld) && !hasLineOfSight(level, camera, centerWorld)) return;

            Vector3f[] axes = facingAxes(center);
            if (axes == null) return;

            float u = Mth.clamp(t / duration(), 0.0F, 1.0F);
            float alpha = accelerated ? 0.72F : 1.0F;
            float halfSize = 1.18F * scale * distScale;
            drawQuad(pose, center, axes[0], axes[1], halfSize, halfSize, u, alpha, seed);
        }
    }

    /** 第一人称给自己套滤镜时的统一冷银镜青四周柔和微晕（绝不挡中心视野）。 */
    private static final class FilterCoatingScreenFx implements ScreenFxEffect {
        private static final float DURATION = 0.72F;
        private float t;

        @Override
        public boolean update(float dt) {
            t += dt;
            return t < DURATION;
        }

        @Override
        public void apply(ScreenFxManager.State s) {
            float u = Mth.clamp(t / DURATION, 0.0F, 1.0F);
            float env = smoothstep(0.0F, 0.22F, u) * (1.0F - smoothstep(0.40F, 1.0F, u));
            s.addTint(0.38F, 0.80F, 0.90F, 0.14F * env);
        }

        private static float smoothstep(float e0, float e1, float x) {
            float v = Mth.clamp((x - e0) / Math.max(1.0E-5F, e1 - e0), 0.0F, 1.0F);
            return v * v * (3.0F - 2.0F * v);
        }
    }

    private static void drawQuad(Matrix4f pose, Vector3f center, Vector3f right, Vector3f up,
                                 float halfW, float halfH, float progress, float alpha, float seed) {
        set1f("OfProgress", progress);
        set1f("OfAlpha", alpha);
        set1f("OfSeed", seed);

        Vector3f rVec = new Vector3f(right).mul(halfW);
        Vector3f uVec = new Vector3f(up).mul(halfH);
        Vector3f p0 = new Vector3f(center).sub(rVec).sub(uVec);
        Vector3f p1 = new Vector3f(center).add(rVec).sub(uVec);
        Vector3f p2 = new Vector3f(center).add(rVec).add(uVec);
        Vector3f p3 = new Vector3f(center).sub(rVec).add(uVec);

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX);
        buf.addVertex(pose, p0.x, p0.y, p0.z).setUv(0F, 0F);
        buf.addVertex(pose, p1.x, p1.y, p1.z).setUv(1F, 0F);
        buf.addVertex(pose, p2.x, p2.y, p2.z).setUv(1F, 1F);
        buf.addVertex(pose, p0.x, p0.y, p0.z).setUv(0F, 0F);
        buf.addVertex(pose, p2.x, p2.y, p2.z).setUv(1F, 1F);
        buf.addVertex(pose, p3.x, p3.y, p3.z).setUv(0F, 1F);
        MeshData mesh = buf.build();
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

    private static void set1f(String name, float value) {
        if (shader == null) return;
        var u = shader.getUniform(name);
        if (u != null) u.set(value);
    }
}
