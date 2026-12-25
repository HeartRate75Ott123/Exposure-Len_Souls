package com.plumejade.lensouls.client.fx;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.plumejade.lensouls.ncorp.client.vfx.NCorpAfterimageManager;
import com.plumejade.lensouls.particle.ModParticleTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 重制版 N公司2级员工世界空间特效（纯客户端，走 {@code WorldFxPass} AFTER_LEVEL 管线，完全兼容 Iris）。
 * <ul>
 *   <li>公文包斩击金橙/冷白弧光（{@link #slashArc}）</li>
 *   <li>3D 悬浮白色取景框 {@code [ ]}（{@link #viewfinder3D}）</li>
 *   <li>定格拍摄对象白金强光锥（{@link #shutterCone}）</li>
 *   <li>二阶段猩红黏液拉丝（{@link #slimeTendril}）</li>
 *   <li>假身专属诡异黏稠血浆粒子爆裂（{@link #plasmaBurst}）</li>
 *   <li>瞬移绯红裂环（{@link #teleportRing}）</li>
 *   <li>动作红色残影渲染调度（{@link NCorpAfterimageManager}）</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
public final class Level2StaffFx {

    private interface Burst {
        boolean update(float dt);
        void render(Matrix4f pose, Vec3 camera, float time);
    }

    private static final List<Burst> BURSTS = new ArrayList<>();
    private static final DustParticleOptions PLASMA_DARK =
            new DustParticleOptions(new Vector3f(0.55F, 0.02F, 0.06F), 1.65F);
    private static final DustParticleOptions PLASMA_BRIGHT =
            new DustParticleOptions(new Vector3f(0.95F, 0.07F, 0.14F), 1.15F);

    private Level2StaffFx() {}

    public static void clear() {
        BURSTS.clear();
        NCorpAfterimageManager.clear();
    }

    public static boolean wantsRender() {
        return !BURSTS.isEmpty() || NCorpAfterimageManager.wantsRender();
    }

    // ==================== 旧包兼容入口 ====================

    public static void spike(Vec3 origin, Vec3 dir, float range) {
        if (origin == null || dir == null || dir.lengthSqr() < 1.0E-6) return;
        viewfinder3D(origin.add(dir.normalize().scale(Math.max(1.5F, range))), 1.0F, false);
    }

    public static void cameraBurst(ClientLevel level, Vec3 feet, float height) {
        if (level == null || feet == null) return;
        float h = Math.max(1.0F, height);
        for (int i = 0; i < 20; i++) {
            double ox = (level.random.nextDouble() - 0.5) * 0.85;
            double oz = (level.random.nextDouble() - 0.5) * 0.85;
            double oy = 0.08 + level.random.nextDouble() * h;
            level.addParticle(ModParticleTypes.SOUL_WISP_WHITE.get(),
                    feet.x + ox, feet.y + oy, feet.z + oz, 0.0, 0.03, 0.0);
        }
    }

    // ==================== 重制版新特效入口 ====================

    public static void slashArc(Vec3 origin, Vec3 forward, float radius, int style) {
        if (origin == null || forward == null) return;
        Vec3 dir = forward.lengthSqr() < 1.0E-6 ? new Vec3(0, 0, 1) : forward.normalize();
        BURSTS.add(new SlashArcBurst(origin, dir, Math.max(1.4F, radius), style));
    }

    public static void viewfinder3D(Vec3 center, float scale, boolean tremorExplode) {
        if (center == null) return;
        BURSTS.add(new Viewfinder3DBurst(center, Math.max(0.6F, scale), tremorExplode));
    }

    public static void shutterCone(Vec3 origin, Vec3 dir, float length) {
        if (origin == null || dir == null || dir.lengthSqr() < 1.0E-6) return;
        BURSTS.add(new ShutterConeBurst(origin, dir.normalize(), Math.max(6.0F, length)));
    }

    public static void slimeTendril(Vec3 from, Vec3 to, float intensity) {
        if (from == null || to == null) return;
        BURSTS.add(new SlimeTendrilBurst(from, to, Math.max(0.4F, intensity)));
    }

    public static void teleportRing(Vec3 feet, float scale) {
        if (feet == null) return;
        BURSTS.add(new TeleportRingBurst(feet, Math.max(0.6F, scale)));
    }

    /** 假身专属破绽：周期性抽搐爆出的诡异黏稠猩红血浆粒子！ */
    public static void plasmaBurst(ClientLevel level, Vec3 center, float scale) {
        if (level == null || center == null) return;
        int count = Math.round(20 * Math.max(0.7F, scale));
        for (int i = 0; i < count; i++) {
            double ang = level.random.nextDouble() * Math.PI * 2.0;
            double spd = 0.08 + level.random.nextDouble() * 0.22 * scale;
            double vy = 0.05 + level.random.nextDouble() * 0.24 * scale;
            double ox = (level.random.nextDouble() - 0.5) * 0.45;
            double oy = (level.random.nextDouble() - 0.5) * 0.85;
            double oz = (level.random.nextDouble() - 0.5) * 0.45;
            level.addParticle(i % 2 == 0 ? PLASMA_DARK : PLASMA_BRIGHT,
                    center.x + ox, center.y + oy, center.z + oz,
                    Math.cos(ang) * spd, vy, Math.sin(ang) * spd);
        }
        // 外加一小圈腥红脉冲丝带，确保远距离也能捕捉假身破绽
        BURSTS.add(new TeleportRingBurst(center.subtract(0, 0.35, 0), 0.72F * scale));
    }

    // ==================== 驱动 ====================

    public static void render(Minecraft mc, Vec3 camera, Matrix4f pose, float time, float dt) {
        if (NCorpAfterimageManager.wantsRender()) {
            NCorpAfterimageManager.render(camera, time);
        }
        if (BURSTS.isEmpty()) return;
        Iterator<Burst> it = BURSTS.iterator();
        while (it.hasNext()) {
            Burst burst = it.next();
            if (!burst.update(dt)) it.remove();
            else burst.render(pose, camera, time);
        }
    }

    // ==================== 特效实现 ====================

    /** 金橙/冷白公文包挥击弧光 */
    private static final class SlashArcBurst implements Burst {
        private static final float LIFE = 0.28F;
        private final Vec3 origin, dir;
        private final float radius;
        private final int style; // 0=斜上撩 1=反手横削 2=360旋扫
        private float t;

        SlashArcBurst(Vec3 origin, Vec3 dir, float radius, int style) {
            this.origin = origin;
            this.dir = dir;
            this.radius = radius;
            this.style = style;
        }

        @Override public boolean update(float dt) { t += dt; return t < LIFE; }

        @Override
        public void render(Matrix4f pose, Vec3 camera, float time) {
            float k = clamp(t / LIFE, 0.0F, 1.0F);
            float fade = (1.0F - k) * (1.0F - k);
            Vector3f o = rel(origin, camera);
            Vector3f fwd = new Vector3f((float) dir.x, 0.0F, (float) dir.z);
            if (fwd.lengthSquared() < 1.0E-5F) fwd.set(0, 0, 1);
            fwd.normalize();
            Vector3f right = new Vector3f(-fwd.z, 0.0F, fwd.x).normalize();
            Vector3f up = new Vector3f(0.0F, 1.0F, 0.0F);

            int segs = style == 2 ? 28 : 16;
            float arcSpan = style == 2 ? (float) (Math.PI * 1.95) : (float) (Math.PI * 1.05);
            float tilt = style == 0 ? 0.36F : (style == 1 ? -0.32F : 0.06F);
            Vector3f[] pts = new Vector3f[segs];
            for (int i = 0; i < segs; i++) {
                float q = (float) i / (segs - 1);
                float a = -arcSpan * 0.5F + arcSpan * q;
                float r = radius * (0.90F + 0.14F * k);
                pts[i] = new Vector3f(o)
                        .add(new Vector3f(fwd).mul((float) Math.cos(a) * r))
                        .add(new Vector3f(right).mul((float) Math.sin(a) * r))
                        .add(new Vector3f(up).mul((float) Math.sin(a) * r * tilt));
            }
            WorldFx.Params p = WorldFx.params();
            p.time = time;
            p.edgeSoft = 1.6F;
            p.coreBoost = 1.65F;
            p.alpha = fade;
            BufferBuilder buf = WorldFx.begin(p);
            int cr = style == 2 ? 255 : 255;
            int cg = style == 2 ? 215 : 184;
            int cb = style == 2 ? 150 : 96;
            WorldFx.polyline(buf, pose, pts, null, style == 2 ? 0.13F : 0.095F, cr, cg, cb, 255);
            WorldFx.polyline(buf, pose, pts, null, 0.035F, 255, 248, 232, 230);
            WorldFx.flush(buf);
        }
    }

    /** 3D 白色取景框 [ ]（捕捉瞬间锁定 / 沉重猛击第 3 击震颤引爆） */
    private static final class Viewfinder3DBurst implements Burst {
        private static final float LIFE = 0.55F;
        private final Vec3 center;
        private final float scale;
        private final boolean explode;
        private float t;

        Viewfinder3DBurst(Vec3 center, float scale, boolean explode) {
            this.center = center;
            this.scale = scale;
            this.explode = explode;
        }

        @Override public boolean update(float dt) { t += dt; return t < LIFE; }

        @Override
        public void render(Matrix4f pose, Vec3 camera, float time) {
            float k = clamp(t / LIFE, 0.0F, 1.0F);
            float alpha = (1.0F - k) * (1.0F - k);
            Vector3f c = rel(center, camera);
            Vector3f toCam = new Vector3f(-c.x, -c.y, -c.z);
            if (toCam.lengthSquared() < 1.0E-5F) toCam.set(0, 0, 1);
            toCam.normalize();
            Vector3f right = new Vector3f();
            Vector3f up = new Vector3f();
            frame(toCam, right, up);

            float sz = scale * (explode ? (0.75F + 1.15F * k) : (1.35F - 0.58F * (float) Math.pow(k, 0.55)));
            float arm = sz * 0.42F;
            float w = explode ? 0.045F : 0.028F;
            int r = explode ? 255 : 244;
            int g = explode ? 168 : 246;
            int b = explode ? 82 : 255;

            WorldFx.Params p = WorldFx.params();
            p.time = time;
            p.edgeSoft = 1.35F;
            p.coreBoost = 1.7F;
            p.alpha = alpha;
            BufferBuilder buf = WorldFx.begin(p);

            for (int sx = -1; sx <= 1; sx += 2) {
                for (int sy = -1; sy <= 1; sy += 2) {
                    Vector3f corner = new Vector3f(c)
                            .add(new Vector3f(right).mul(sx * sz))
                            .add(new Vector3f(up).mul(sy * sz));
                    Vector3f hEnd = new Vector3f(corner).add(new Vector3f(right).mul(-sx * arm));
                    Vector3f vEnd = new Vector3f(corner).add(new Vector3f(up).mul(-sy * arm));
                    WorldFx.polyline(buf, pose, new Vector3f[]{hEnd, corner, vEnd}, null, w, r, g, b, 255);
                }
            }
            WorldFx.flush(buf);
        }
    }

    /** 定格拍摄对象：白金强光锥爆发 */
    private static final class ShutterConeBurst implements Burst {
        private static final float LIFE = 0.48F;
        private final Vec3 origin, dir;
        private final float length;
        private float t;

        ShutterConeBurst(Vec3 origin, Vec3 dir, float length) {
            this.origin = origin;
            this.dir = dir;
            this.length = length;
        }

        @Override public boolean update(float dt) { t += dt; return t < LIFE; }

        @Override
        public void render(Matrix4f pose, Vec3 camera, float time) {
            float k = clamp(t / LIFE, 0.0F, 1.0F);
            float fade = (1.0F - k) * (1.0F - k);
            Vector3f o = rel(origin, camera);
            Vector3f d = new Vector3f((float) dir.x, (float) dir.y, (float) dir.z).normalize();
            Vector3f right = new Vector3f(), up = new Vector3f();
            frame(d, right, up);
            Vector3f end = new Vector3f(o).add(new Vector3f(d).mul(length));

            WorldFx.Params p = WorldFx.params();
            p.time = time;
            p.edgeSoft = 1.4F;
            p.coreBoost = 1.85F;
            p.alpha = fade;
            BufferBuilder buf = WorldFx.begin(p);

            // 主光轴 + 6 条发散白金闪光射线
            WorldFx.polyline(buf, pose, new Vector3f[]{o, end}, null, 0.24F * (1.1F - 0.5F * k), 255, 248, 224, 255);
            for (int i = 0; i < 6; i++) {
                double ang = (Math.PI * 2.0 * i) / 6.0 + k * 0.4;
                float spread = (1.85F + 0.9F * k);
                Vector3f rayEnd = new Vector3f(end)
                        .add(new Vector3f(right).mul((float) Math.cos(ang) * spread))
                        .add(new Vector3f(up).mul((float) Math.sin(ang) * spread));
                WorldFx.polyline(buf, pose, new Vector3f[]{o, rayEnd}, null, 0.085F, 255, 222, 165, 215);
            }
            WorldFx.ring(buf, pose, new Vector3f(o).add(new Vector3f(d).mul(length * 0.35F)),
                    right, up, 0.95F + 1.4F * k, 0.06F, 255, 250, 238, 220, 32);
            WorldFx.flush(buf);
        }
    }

    /** 二阶段猩红黏液拉丝（真身 -> 假身撕裂/再生/换位） */
    private static final class SlimeTendrilBurst implements Burst {
        private static final float LIFE = 0.85F;
        private final Vec3 from, to;
        private final float intensity;
        private float t;

        SlimeTendrilBurst(Vec3 from, Vec3 to, float intensity) {
            this.from = from;
            this.to = to;
            this.intensity = intensity;
        }

        @Override public boolean update(float dt) { t += dt; return t < LIFE; }

        @Override
        public void render(Matrix4f pose, Vec3 camera, float time) {
            float k = clamp(t / LIFE, 0.0F, 1.0F);
            float fade = 1.0F - k * k;
            Vector3f a = rel(from, camera);
            Vector3f b = rel(to, camera);
            Vector3f dir = new Vector3f(b).sub(a);
            if (dir.lengthSquared() < 1.0E-5F) dir.set(1, 0, 0);
            Vector3f right = new Vector3f(), up = new Vector3f();
            frame(new Vector3f(dir).normalize(), right, up);

            WorldFx.Params p = WorldFx.params();
            p.time = time;
            p.pulseSpeed = 6.5F;
            p.edgeSoft = 1.8F;
            p.coreBoost = 1.35F;
            p.alpha = fade;
            BufferBuilder buf = WorldFx.begin(p);

            int strands = 5;
            int segs = 14;
            for (int s = 0; s < strands; s++) {
                float phase = s * 1.256F;
                Vector3f[] pts = new Vector3f[segs];
                for (int i = 0; i < segs; i++) {
                    float q = (float) i / (segs - 1);
                    float bulge = (float) Math.sin(q * Math.PI) * (0.45F + 0.35F * k) * intensity;
                    float wobX = (float) Math.cos(phase + q * 5.0F + time * 9.0F) * bulge;
                    float wobY = (float) Math.sin(phase + q * 4.0F - time * 7.0F) * bulge * 0.7F - q * (1.0F - q) * 0.55F;
                    pts[i] = new Vector3f(a).lerp(b, q)
                            .add(new Vector3f(right).mul(wobX))
                            .add(new Vector3f(up).mul(wobY));
                }
                WorldFx.polyline(buf, pose, pts, null, s == 0 ? 0.11F : 0.055F, 215, 16, 42, 255);
            }
            WorldFx.flush(buf);
        }
    }

    /** 绯红裂环（瞬移 / 爆浆外圈） */
    private static final class TeleportRingBurst implements Burst {
        private static final float LIFE = 0.42F;
        private final Vec3 feet;
        private final float scale;
        private float t;

        TeleportRingBurst(Vec3 feet, float scale) {
            this.feet = feet;
            this.scale = scale;
        }

        @Override public boolean update(float dt) { t += dt; return t < LIFE; }

        @Override
        public void render(Matrix4f pose, Vec3 camera, float time) {
            float k = clamp(t / LIFE, 0.0F, 1.0F);
            float fade = (1.0F - k) * (1.0F - k);
            Vector3f c = rel(feet, camera).add(0.0F, 0.15F, 0.0F);
            WorldFx.Params p = WorldFx.params();
            p.time = time;
            p.edgeSoft = 1.5F;
            p.coreBoost = 1.5F;
            p.alpha = fade;
            BufferBuilder buf = WorldFx.begin(p);
            WorldFx.ring(buf, pose, c, new Vector3f(1, 0, 0), new Vector3f(0, 0, 1),
                    (0.45F + 2.1F * k) * scale, 0.055F, 232, 24, 52, 255, 36);
            WorldFx.flush(buf);
        }
    }

    private static Vector3f rel(Vec3 world, Vec3 camera) {
        return new Vector3f((float) (world.x - camera.x), (float) (world.y - camera.y), (float) (world.z - camera.z));
    }

    private static void frame(Vector3f d, Vector3f right, Vector3f up) {
        Vector3f ref = Math.abs(d.y) > 0.94F ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0);
        right.set(d).cross(ref);
        if (right.lengthSquared() < 1.0E-6F) right.set(1, 0, 0);
        right.normalize();
        up.set(d).cross(right).normalize();
    }

    private static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : Math.min(v, hi);
    }
}
