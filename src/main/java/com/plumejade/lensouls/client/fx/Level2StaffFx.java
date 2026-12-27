package com.plumejade.lensouls.client.fx;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.ncorp.client.vfx.NCorpAfterimageManager;
import com.plumejade.lensouls.ncorp.client.vfx.NCorpPhotonBridge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoQuad;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 重制版 N公司2级员工世界空间特效（纯着色器 + Photon 2 协同，零原版粒子，完全兼容 Iris）。
 * <ul>
 *   <li>公文包斩击金橙/冷白弧光（{@link #slashArc}）</li>
 *   <li>3D 悬浮白色取景框 {@code [ ]}（{@link #viewfinder3D}）</li>
 *   <li>定格拍摄对象白金强光锥（{@link #shutterCone}）</li>
 *   <li>二阶段猩红黏液拉丝（{@link #slimeTendril}，{@code ncorp_plasma} 着色器 + Photon 2）</li>
 *   <li>假身专属黑红血浆溢裂与地面腐蚀血泊（{@link #plasmaBurst}，{@code ncorp_plasma} 着色器 + Photon 2）</li>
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

    private static ShaderInstance plasmaShader;
    private static ShaderInstance focusShader;
    private static float framePartialTick = 1.0F;
    private static float frameDt = 0.016F;
    private static final List<Burst> BURSTS = new ArrayList<>();

    private Level2StaffFx() {}

    public static void registerShaders(RegisterShadersEvent e) {
        plasmaShader = null;
        focusShader = null;
        try {
            e.registerShader(new ShaderInstance(
                    e.getResourceProvider(),
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "ncorp_plasma"),
                    DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL
            ), s -> plasmaShader = s);
        } catch (Exception ex) {
            LenSouls.LOGGER.warn("Failed to load ncorp_plasma shader", ex);
        }
        try {
            e.registerShader(new ShaderInstance(
                    e.getResourceProvider(),
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "ncorp_focus"),
                    DefaultVertexFormat.POSITION_TEX
            ), s -> focusShader = s);
        } catch (Exception ex) {
            LenSouls.LOGGER.warn("Failed to load ncorp_focus shader", ex);
        }
    }

    public static void clear() {
        BURSTS.clear();
        TRACKS.clear();
        LATEST_LENS.clear();
        cachedLensLocal = null;
        cachedLensFrontRefLocal = null;
        cachedBottomLocal = null;
        NCorpAfterimageManager.clear();
    }

    public static boolean wantsRender() {
        return !BURSTS.isEmpty() || NCorpAfterimageManager.wantsRender();
    }

    // ==================== 尖钉着色器弹道入口 ====================

    /** 发射尖钉：纯着色器猩红/黑铁钉刺射线（零原版粒子），含发射口收缩十字环、高速尖刺矛头、黑铁猩红轨迹与终点爆环。 */
    public static void spike(Vec3 origin, Vec3 dir, float range) {
        if (origin == null || dir == null || dir.lengthSqr() < 1.0E-6) return;
        BURSTS.add(new SpikeRayBurst(origin, dir.normalize(), Math.max(2.0F, range)));
    }

    public static void cameraBurst(ClientLevel level, Vec3 feet, float height) {
        if (feet == null) return;
        Vec3 c = feet.add(0.0D, Math.max(0.9D, height * 0.55D), 0.0D);
        viewfinder3D(c, 0.95F, false);
        NCorpPhotonBridge.cameraFlash(level, c, Math.max(0.8F, height * 0.5F));
    }

    // ==================== 重制版新特效入口 ====================

    // Store only a short history per visible staff member. Shadow passes never contribute.
    private record Sample(long at, Vec3 bottom, Vec3 lens) {}
    private record LensSample(long at, Vec3 pos, Vec3 forward) {}
    private static final java.util.Map<Integer, java.util.ArrayDeque<Sample>> TRACKS = new java.util.HashMap<>();
    private static final java.util.Map<Integer, LensSample> LATEST_LENS = new java.util.HashMap<>();
    private static Vector3f cachedLensLocal;
    private static Vector3f cachedLensFrontRefLocal;
    private static Vector3f cachedBottomLocal;

    private static void ensureCaseLocalPoints(GeoBone bone) {
        if (cachedLensLocal != null && cachedBottomLocal != null) return;
        if (bone == null || bone.getCubes().isEmpty()) {
            cachedLensLocal = new Vector3f(7.2F / 16.0F, 6.8F / 16.0F, -6.75F / 16.0F);
            cachedLensFrontRefLocal = new Vector3f(7.2F / 16.0F, 6.8F / 16.0F, -7.75F / 16.0F);
            cachedBottomLocal = new Vector3f(7.2F / 16.0F, 3.8F / 16.0F, -0.3F / 16.0F);
            return;
        }
        List<GeoCube> cubes = bone.getCubes();
        // 识别体积最大的主体方块（bodyCube）与其余镜头方块中尺寸最大的下方主镜头（mainLensCube）
        GeoCube bodyCube = cubes.get(0);
        float maxSpan = -1.0F;
        for (GeoCube c : cubes) {
            float sp = cubeSpan(c);
            if (sp > maxSpan) {
                maxSpan = sp;
                bodyCube = c;
            }
        }
        GeoCube lensCube = null;
        float bestLensSpan = -1.0F;
        for (GeoCube c : cubes) {
            if (c == bodyCube) continue;
            float sp = cubeSpan(c);
            if (sp > bestLensSpan) {
                bestLensSpan = sp;
                lensCube = c;
            }
        }
        if (lensCube == null) lensCube = cubes.get(0);

        Vector3f bodyCenter = cubeCenter(bodyCube);
        Vector3f lensCenter = cubeCenter(lensCube);
        Vector3f toLensDir = new Vector3f(lensCenter).sub(bodyCenter);
        if (toLensDir.lengthSquared() < 1.0E-6F) toLensDir.set(0.0F, 0.0F, -1.0F);
        toLensDir.normalize();

        // 按面外法向与「包心 -> 镜头心」点积锁定正镜面中心（避免按欧氏距离误选主镜头底面）
        Vector3f bestLensFace = new Vector3f(lensCenter);
        Vector3f outward = new Vector3f(0.0F, 0.0F, -1.0F);
        float maxDot = Float.NEGATIVE_INFINITY;
        for (GeoQuad q : lensCube.quads()) {
            if (q == null || q.vertices().length < 4) continue;
            Vector3f qc = quadCenter(q);
            Vector3f faceOut = new Vector3f(qc).sub(lensCenter);
            if (faceOut.lengthSquared() < 1.0E-6F) continue;
            faceOut.normalize();
            float dot = faceOut.dot(toLensDir);
            if (dot > maxDot) {
                maxDot = dot;
                bestLensFace.set(qc);
                outward.set(faceOut);
            }
        }

        Vector3f bestBottom = new Vector3f(bodyCenter);
        float minY = Float.POSITIVE_INFINITY;
        for (GeoQuad q : bodyCube.quads()) {
            if (q == null || q.vertices().length < 4) continue;
            Vector3f qc = quadCenter(q);
            if (qc.y < minY) {
                minY = qc.y;
                bestBottom.set(qc);
            }
        }

        cachedLensLocal = bestLensFace;
        cachedLensFrontRefLocal = new Vector3f(bestLensFace).add(outward);
        cachedBottomLocal = bestBottom;
    }

    private static float cubeSpan(GeoCube cube) {
        float minX = Float.POSITIVE_INFINITY, maxX = Float.NEGATIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;
        float minZ = Float.POSITIVE_INFINITY, maxZ = Float.NEGATIVE_INFINITY;
        for (GeoQuad q : cube.quads()) {
            if (q == null) continue;
            for (var v : q.vertices()) {
                var p = v.position();
                if (p.x < minX) minX = p.x;
                if (p.x > maxX) maxX = p.x;
                if (p.y < minY) minY = p.y;
                if (p.y > maxY) maxY = p.y;
                if (p.z < minZ) minZ = p.z;
                if (p.z > maxZ) maxZ = p.z;
            }
        }
        return (maxX - minX) + (maxY - minY) + (maxZ - minZ);
    }

    private static Vector3f cubeCenter(GeoCube cube) {
        Vector3f sum = new Vector3f();
        int n = 0;
        for (GeoQuad q : cube.quads()) {
            if (q == null) continue;
            for (var v : q.vertices()) {
                sum.add(v.position());
                n++;
            }
        }
        return n > 0 ? sum.div(n) : sum;
    }

    private static Vector3f quadCenter(GeoQuad quad) {
        Vector3f sum = new Vector3f();
        for (var v : quad.vertices()) {
            sum.add(v.position());
        }
        return sum.div(quad.vertices().length);
    }

    private static Vec3 transformLocal(Matrix4f matrix, Vec3 camera, Vector3f local) {
        Vector3f point = matrix.transformPosition(new Vector3f(local));
        return camera.add(point.x, point.y, point.z);
    }

    public static void sampleCase(int id, Matrix4f matrix, GeoBone bone) {
        ensureCaseLocalPoints(bone);
        long now = net.minecraft.Util.getMillis();
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Vec3 lens = transformLocal(matrix, camera, cachedLensLocal);
        Vec3 lensFront = transformLocal(matrix, camera, cachedLensFrontRefLocal);
        Vec3 lensFwd = lensFront.subtract(lens);
        if (lensFwd.lengthSqr() > 1.0E-6) lensFwd = lensFwd.normalize();
        else lensFwd = new Vec3(0.0D, 0.0D, 1.0D);

        LATEST_LENS.values().removeIf(s -> now - s.at > 500);
        LATEST_LENS.put(id, new LensSample(now, lens, lensFwd));

        TRACKS.values().removeIf(q -> q.isEmpty() || now - q.getLast().at > 500);
        var q = TRACKS.computeIfAbsent(id, ignored -> new java.util.ArrayDeque<>());
        if (!q.isEmpty() && now - q.getLast().at < 8) return;
        Vec3 bottom = transformLocal(matrix, camera, cachedBottomLocal);
        if (!q.isEmpty() && bottom.distanceToSqr(q.getLast().bottom) > 16) q.clear();
        q.addLast(new Sample(now, bottom, lens));
        while (now - q.getFirst().at > 300) q.removeFirst();
    }

    public static Vec3 lensOrigin(int id, Vec3 fallback) {
        long now = net.minecraft.Util.getMillis();
        LensSample latest = LATEST_LENS.get(id);
        if (latest != null && now - latest.at <= 250 && latest.pos.distanceToSqr(fallback) <= 25.0D) {
            return latest.pos;
        }
        var q = TRACKS.get(id);
        if (q == null || q.isEmpty() || now - q.getLast().at > 250
                || q.getLast().lens.distanceToSqr(fallback) > 25.0D) return fallback;
        return q.getLast().lens;
    }

    public static void focusCharge(int entityId, float durationSec) {
        cancelFocusCharge(entityId);
        BURSTS.add(new LensFocusBurst(entityId, Math.max(0.35F, durationSec)));
    }

    public static void cancelFocusCharge(int entityId) {
        BURSTS.removeIf(b -> b instanceof LensFocusBurst f && f.entityId == entityId);
    }

    public static void shutterConeFromEntity(int entityId, Vec3 fallbackOrigin, Vec3 dir, float length) {
        cancelFocusCharge(entityId);
        if (fallbackOrigin == null || dir == null || dir.lengthSqr() < 1.0E-6) return;
        Vec3 normDir = dir.normalize();
        Vec3 origin = lensOrigin(entityId, fallbackOrigin);
        float len = Math.max(6.0F, length);
        Vec3 targetPoint = null;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            double bestPerpSq = 1.6D * 1.6D;
            for (var player : mc.level.players()) {
                if (!player.isAlive() || player.isSpectator()) continue;
                Vec3 aim = player.getEyePosition().subtract(0.0D, 0.25D, 0.0D);
                Vec3 relToStart = aim.subtract(fallbackOrigin);
                double along = relToStart.dot(normDir);
                if (along < 0.5D || along > len) continue;
                double perpSq = relToStart.subtract(normDir.scale(along)).lengthSqr();
                if (perpSq < bestPerpSq) {
                    Vec3 candidateDir = aim.subtract(origin);
                    if (candidateDir.lengthSqr() > 1.0E-6 && candidateDir.normalize().dot(normDir) > 0.3D) {
                        bestPerpSq = perpSq;
                        targetPoint = aim;
                    }
                }
            }
        }
        if (targetPoint == null) {
            targetPoint = fallbackOrigin.add(normDir.scale(len));
        }
        Vec3 aimDir = targetPoint.subtract(origin);
        if (aimDir.lengthSqr() < 1.0E-6) aimDir = normDir;
        else aimDir = aimDir.normalize();
        BURSTS.add(new ShutterConeBurst(origin, aimDir, len));
    }

    public static void slashArc(Vec3 origin, Vec3 forward, float radius, int packed) {
        int style = packed & 3;
        var q = TRACKS.get(packed >>> 2);
        long now = net.minecraft.Util.getMillis();
        if (q != null && q.size() >= 3 && now - q.getLast().at < 100 && q.getLast().bottom.distanceToSqr(origin) < 16) {
            BURSTS.add(new Burst() {
                float age;
                Vec3[] path;
                public boolean update(float dt) {
                    age += dt;
                    if (path == null || age < .08F) {
                        path = q.stream().filter(s -> s.at >= now - (style == 2 ? 270 : 150))
                                .map(Sample::bottom).toArray(Vec3[]::new);
                    }
                    return age < .25F;
                }
                public void render(Matrix4f pose, Vec3 camera, float time) {
                    if (path.length < 2) return;
                    Vector3f[] points = new Vector3f[path.length];
                    for (int i = 0; i < path.length; i++) points[i] = rel(path[i], camera);
                    WorldFx.Params p = WorldFx.params();
                    p.time = time;
                    p.alpha = Math.max(0F, 1 - age * 4);
                    BufferBuilder buf = WorldFx.begin(p);
                    WorldFx.polyline(buf, pose, points, null, style == 2 ? .34F : .26F, 225, 36, 52, 165);
                    WorldFx.polyline(buf, pose, points, null, style == 2 ? .20F : .13F, 255, 166, 54, 235);
                    WorldFx.flush(buf);
                }
            });
            return;
        }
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
        slimeTendril(null, from, to, intensity);
    }

    public static void slimeTendril(ClientLevel level, Vec3 from, Vec3 to, float intensity) {
        if (from == null || to == null) return;
        float s = Math.max(0.4F, intensity);
        BURSTS.add(new SlimeTendrilBurst(from, to, s));
        if (level != null) {
            NCorpPhotonBridge.slimeTendrilBurst(level, from, to, s);
        }
    }

    public static void teleportRing(Vec3 feet, float scale) {
        if (feet == null) return;
        BURSTS.add(new TeleportRingBurst(feet, Math.max(0.6F, scale)));
    }

    /** 假身专属破绽：零原版粒子！着色器血浆溢裂液膜 + 飞溅液泡 + 地面腐蚀血泊 + Photon 2 黏稠飞溅。 */
    public static void plasmaBurst(ClientLevel level, Vec3 center, float scale) {
        if (center == null) return;
        float s = Math.max(0.65F, scale);
        BURSTS.add(new PlasmaRuptureBurst(center, s));
        BURSTS.add(new PlasmaPoolDecalBurst(center.subtract(0.0D, 0.98D, 0.0D), s));
        if (level != null) {
            NCorpPhotonBridge.plasmaBurst(level, center, s);
        }
    }

    // ==================== 驱动 ====================

    public static void render(Minecraft mc, Vec3 camera, Matrix4f pose, float time, float dt) {
        render(mc, camera, pose, time, dt, 1.0F);
    }

    public static void render(Minecraft mc, Vec3 camera, Matrix4f pose, float time, float dt, float partialTick) {
        framePartialTick = partialTick;
        frameDt = Math.max(0.0F, Math.min(dt, 0.1F));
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

    /** 金橙/冷白公文包挥击弧光（三层宽刃带 + 扫掠动态 + 360旋扫冲击环） */
    private static final class SlashArcBurst implements Burst {
        private static final float LIFE = 0.34F;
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
            float fade = (1.0F - k) * (1.0F - k * 0.65F);
            Vector3f o = rel(origin, camera);
            Vector3f fwd = new Vector3f((float) dir.x, 0.0F, (float) dir.z);
            if (fwd.lengthSquared() < 1.0E-5F) fwd.set(0, 0, 1);
            fwd.normalize();
            Vector3f right = new Vector3f(-fwd.z, 0.0F, fwd.x).normalize();
            Vector3f up = new Vector3f(0.0F, 1.0F, 0.0F);

            int segs = style == 2 ? 32 : 20;
            float arcSpan = style == 2 ? (float) (Math.PI * 2.05) : (float) (Math.PI * 1.18);
            float tilt = style == 0 ? 0.38F : (style == 1 ? -0.34F : 0.08F);
            float sweep = clamp(k * 3.8F, 0.18F, 1.0F);
            Vector3f[] outerPts = new Vector3f[segs];
            Vector3f[] innerPts = new Vector3f[segs];
            for (int i = 0; i < segs; i++) {
                float q = (float) i / (segs - 1) * sweep;
                float a = -arcSpan * 0.5F + arcSpan * q;
                float rOuter = radius * (0.94F + 0.18F * k);
                float rInner = rOuter * 0.86F;
                float cosA = (float) Math.cos(a);
                float sinA = (float) Math.sin(a);
                outerPts[i] = new Vector3f(o)
                        .add(new Vector3f(fwd).mul(cosA * rOuter))
                        .add(new Vector3f(right).mul(sinA * rOuter))
                        .add(new Vector3f(up).mul(sinA * rOuter * tilt));
                innerPts[i] = new Vector3f(o)
                        .add(new Vector3f(fwd).mul(cosA * rInner))
                        .add(new Vector3f(right).mul(sinA * rInner))
                        .add(new Vector3f(up).mul(sinA * rInner * tilt));
            }
            WorldFx.Params p = WorldFx.params();
            p.time = time;
            p.edgeSoft = 1.45F;
            p.coreBoost = 1.95F;
            p.alpha = fade;
            BufferBuilder buf = WorldFx.begin(p);
            int cr = 255;
            int cg = style == 2 ? 196 : 148;
            int cb = style == 2 ? 120 : 72;
            // 外层宽猩红金晕 + 中层主刃光 + 内核白热弧
            WorldFx.polyline(buf, pose, innerPts, null, style == 2 ? 0.34F : 0.26F, 225, 36, 52, 165);
            WorldFx.polyline(buf, pose, outerPts, null, style == 2 ? 0.22F : 0.16F, cr, cg, cb, 255);
            WorldFx.polyline(buf, pose, outerPts, null, style == 2 ? 0.075F : 0.055F, 255, 252, 240, 255);
            if (style == 2) {
                WorldFx.ring(buf, pose, o, right, fwd, radius * (0.75F + 0.45F * k), 0.085F, 255, 180, 96, 210, 40);
            }
            WorldFx.flush(buf);
        }
    }

    /** 3D 白色取景框 [ ]（双层角标 + 中心对焦十字 + 震颤引爆冲击环） */
    private static final class Viewfinder3DBurst implements Burst {
        private static final float LIFE = 0.62F;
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
            float alpha = (1.0F - k) * (1.0F - k * 0.6F);
            Vector3f c = rel(center, camera);
            Vector3f toCam = new Vector3f(-c.x, -c.y, -c.z);
            if (toCam.lengthSquared() < 1.0E-5F) toCam.set(0, 0, 1);
            toCam.normalize();
            Vector3f right = new Vector3f();
            Vector3f up = new Vector3f();
            frame(toCam, right, up);

            float sz = scale * (explode ? (0.80F + 1.35F * k) : (1.45F - 0.62F * (float) Math.pow(k, 0.52)));
            float arm = sz * 0.44F;
            float w = explode ? 0.072F : 0.048F;
            int r = explode ? 255 : 250;
            int g = explode ? 172 : 250;
            int b = explode ? 88 : 255;

            WorldFx.Params p = WorldFx.params();
            p.time = time;
            p.edgeSoft = 1.30F;
            p.coreBoost = 2.0F;
            p.alpha = alpha;
            BufferBuilder buf = WorldFx.begin(p);

            for (int sx = -1; sx <= 1; sx += 2) {
                for (int sy = -1; sy <= 1; sy += 2) {
                    Vector3f corner = new Vector3f(c)
                            .add(new Vector3f(right).mul(sx * sz))
                            .add(new Vector3f(up).mul(sy * sz));
                    Vector3f hEnd = new Vector3f(corner).add(new Vector3f(right).mul(-sx * arm));
                    Vector3f vEnd = new Vector3f(corner).add(new Vector3f(up).mul(-sy * arm));
                    WorldFx.polyline(buf, pose, new Vector3f[]{hEnd, corner, vEnd}, null, w * 1.9F, 240, 48, 72, 130);
                    WorldFx.polyline(buf, pose, new Vector3f[]{hEnd, corner, vEnd}, null, w, r, g, b, 255);
                }
            }
            // 中心对焦十字准星
            float cross = sz * 0.24F;
            WorldFx.polyline(buf, pose, new Vector3f[]{
                    new Vector3f(c).add(new Vector3f(right).mul(-cross)),
                    new Vector3f(c).add(new Vector3f(right).mul(cross))
            }, null, w * 0.72F, 255, 244, 244, 230);
            WorldFx.polyline(buf, pose, new Vector3f[]{
                    new Vector3f(c).add(new Vector3f(up).mul(-cross)),
                    new Vector3f(c).add(new Vector3f(up).mul(cross))
            }, null, w * 0.72F, 255, 244, 244, 230);
            if (explode) {
                WorldFx.ring(buf, pose, c, right, up, sz * 1.15F, 0.085F, 255, 140, 64, 240, 36);
            }
            WorldFx.flush(buf);
        }
    }

    /** 定格拍摄对象：高精密白金快门强光锥（六瓣光圈爆环 + 炽白光柱 + 16道猩红金边发散射线 + 五层光圈深度环） */
    private static final class ShutterConeBurst implements Burst {
        private static final float LIFE = 0.58F;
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
            float fade = (1.0F - k) * (1.0F - k * 0.62F);
            Vector3f o = rel(origin, camera);
            Vector3f d = new Vector3f((float) dir.x, (float) dir.y, (float) dir.z).normalize();
            Vector3f right = new Vector3f(), up = new Vector3f();
            frame(d, right, up);
            Vector3f end = new Vector3f(o).add(new Vector3f(d).mul(length));

            WorldFx.Params p = WorldFx.params();
            p.time = time;
            p.edgeSoft = 1.30F;
            p.coreBoost = 2.25F;
            p.alpha = fade;
            BufferBuilder buf = WorldFx.begin(p);

            // 主白金光轴（猩红外晕 + 暖金主柱 + 炽白核心）
            WorldFx.polyline(buf, pose, new Vector3f[]{o, end}, null, 0.72F * (1.15F - 0.55F * k), 228, 36, 62, 130);
            WorldFx.polyline(buf, pose, new Vector3f[]{o, end}, null, 0.48F * (1.15F - 0.50F * k), 255, 206, 132, 205);
            WorldFx.polyline(buf, pose, new Vector3f[]{o, end}, null, 0.24F * (1.10F - 0.42F * k), 255, 254, 244, 255);

            // 16 道发散快门光束（长短交错，外圈带暖金与绯红边缘）
            for (int i = 0; i < 16; i++) {
                double ang = (Math.PI * 2.0 * i) / 16.0 + k * 0.30;
                float spread = (i % 2 == 0 ? 2.65F : 1.55F) + 1.25F * k;
                Vector3f rayEnd = new Vector3f(end)
                        .add(new Vector3f(right).mul((float) Math.cos(ang) * spread))
                        .add(new Vector3f(up).mul((float) Math.sin(ang) * spread));
                if (i % 2 == 0) {
                    WorldFx.polyline(buf, pose, new Vector3f[]{o, rayEnd}, null, 0.13F, 255, 232, 182, 240);
                } else {
                    WorldFx.polyline(buf, pose, new Vector3f[]{o, rayEnd}, null, 0.085F, 255, 118, 128, 200);
                }
            }

            // 镜头口六瓣机械光圈爆裂多边形
            Vector3f muzzle = new Vector3f(o).add(new Vector3f(d).mul(0.12F));
            float hexR = 0.28F + 0.95F * (float) Math.pow(k, 0.55);
            for (int i = 0; i < 6; i++) {
                double a0 = i * (Math.PI / 3.0) + k * 0.45;
                double a1 = (i + 1) * (Math.PI / 3.0) + k * 0.45;
                Vector3f p0 = new Vector3f(muzzle)
                        .add(new Vector3f(right).mul((float) Math.cos(a0) * hexR))
                        .add(new Vector3f(up).mul((float) Math.sin(a0) * hexR));
                Vector3f p1 = new Vector3f(muzzle)
                        .add(new Vector3f(right).mul((float) Math.cos(a1) * hexR))
                        .add(new Vector3f(up).mul((float) Math.sin(a1) * hexR));
                WorldFx.polyline(buf, pose, new Vector3f[]{p0, p1}, null, 0.075F * (1.1F - 0.5F * k), 255, 252, 236, 250);
            }

            // 五道沿光轴递增的快门光圈扩散环
            WorldFx.ring(buf, pose, muzzle, right, up, 0.24F + 0.72F * k, 0.095F * (1.1F - 0.5F * k), 255, 255, 246, 255, 32);
            WorldFx.ring(buf, pose, new Vector3f(o).add(new Vector3f(d).mul(1.15F)),
                    right, up, 0.44F + 0.95F * k, 0.078F, 255, 240, 198, 245, 32);
            WorldFx.ring(buf, pose, new Vector3f(o).add(new Vector3f(d).mul(length * 0.18F)),
                    right, up, 0.70F + 1.18F * k, 0.088F, 255, 252, 240, 245, 36);
            WorldFx.ring(buf, pose, new Vector3f(o).add(new Vector3f(d).mul(length * 0.46F)),
                    right, up, 1.42F + 1.92F * k, 0.095F, 255, 220, 148, 225, 40);
            WorldFx.ring(buf, pose, new Vector3f(o).add(new Vector3f(d).mul(length * 0.78F)),
                    right, up, 2.15F + 2.55F * k, 0.082F, 245, 92, 98, 190, 40);
            WorldFx.flush(buf);
        }
    }

    /**
     * 聚焦蓄力阶段：纯净冷银白光学取景框 + 中心曝光闪光（无背景红光圈）。
     * <ul>
     *   <li>{@code partialTick} 插值目标坐标 + 帧率无关指数平滑，彻底消除 20Hz/10Hz 跟随顿挫；</li>
     *   <li>主镜头口预乘 Alpha SDF 取景盘（冷白切角 {@code [ ]} + 内侧双段细弧 + 中心曝光闪光星芒）；</li>
     *   <li>镜前深度引导副框回缩合焦 + 极细冷白单丝测距线（近脸自动截断防翻面）。</li>
     * </ul>
     */
    private static final class LensFocusBurst implements Burst {
        final int entityId;
        private final float life;
        private float t;
        private Vec3 smoothOrigin;
        private Vec3 smoothDir;

        LensFocusBurst(int entityId, float life) {
            this.entityId = entityId;
            this.life = life;
        }

        @Override
        public boolean update(float dt) {
            t += dt;
            return t < life;
        }

        @Override
        public void render(Matrix4f pose, Vec3 camera, float time) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) return;
            Entity e = mc.level.getEntity(entityId);
            if (e == null || !e.isAlive()) return;

            float pt = framePartialTick;
            float dt = frameDt;
            Vec3 fallback = e.getEyePosition(pt).subtract(0.0D, 0.14D, 0.0D);
            long now = net.minecraft.Util.getMillis();
            LensSample sample = LATEST_LENS.get(entityId);
            Vec3 rawOrigin = (sample != null && now - sample.at <= 250 && sample.pos.distanceToSqr(fallback) <= 25.0D)
                    ? sample.pos : fallback;

            if (smoothOrigin == null || smoothOrigin.distanceToSqr(rawOrigin) > 16.0D) {
                smoothOrigin = rawOrigin;
            } else {
                double sPos = 1.0D - Math.exp(-dt * 36.0D);
                smoothOrigin = smoothOrigin.lerp(rawOrigin, sPos);
            }

            // 光轴使用 partialTick 帧间插值玩家坐标，彻底消除 20Hz 离散阶跃顿挫
            Vec3 rawAim = null;
            double targetDist = -1.0D;
            if (mc.player != null && mc.player.isAlive() && !mc.player.isSpectator()) {
                Vec3 playerAim = mc.player.getEyePosition(pt).subtract(0.0D, 0.25D, 0.0D);
                Vec3 toP = playerAim.subtract(smoothOrigin);
                double dSq = toP.lengthSqr();
                if (dSq > 1.0E-5D && dSq <= 26.0D * 26.0D) {
                    targetDist = Math.sqrt(dSq);
                    rawAim = toP.scale(1.0D / targetDist);
                }
            }
            if (rawAim == null) {
                rawAim = (sample != null && now - sample.at <= 250 && sample.forward.lengthSqr() > 1.0E-5)
                        ? sample.forward : e.getViewVector(pt).normalize();
            }

            if (smoothDir == null) {
                smoothDir = rawAim;
            } else {
                double sDir = 1.0D - Math.exp(-dt * 24.0D);
                Vec3 blended = smoothDir.lerp(rawAim, sDir);
                smoothDir = blended.lengthSqr() > 1.0E-6D ? blended.normalize() : rawAim;
            }

            float k = clamp(t / life, 0.0F, 1.0F);
            float lockRaw = clamp(k / 0.72F, 0.0F, 1.0F);
            float invL = 1.0F - lockRaw;
            float easeK = 1.0F - invL * invL * invL;
            float phase = (e instanceof com.plumejade.lensouls.entity.Level2StaffBossEntity boss && boss.getPhase() >= 2)
                    ? 1.0F : 0.0F;

            Vector3f o = rel(smoothOrigin, camera);
            Vector3f d = new Vector3f((float) smoothDir.x, (float) smoothDir.y, (float) smoothDir.z).normalize();
            // 框心沿镜头光轴移动，框面跟随观察相机，避免侧视时变成细线。
            Vector3f lensFace = new Vector3f(o).add(new Vector3f(d).mul(0.10F));
            if (!focusVisible(mc.level, camera, lensFace, e)) return;
            var rotation = mc.gameRenderer.getMainCamera().rotation();
            Vector3f right = new Vector3f(1, 0, 0).rotate(rotation);
            Vector3f up = new Vector3f(0, 1, 0).rotate(rotation);

            RenderSystem.disableDepthTest();
            try {
                if (focusShader != null) {
                    RenderSystem.blendFuncSeparate(
                            GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA,
                            GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
                    drawFocusQuad(pose, lensFace, right, up, 0.54F, k, time, 1.0F, phase, 0.0F);

                    float frontDist = 1.02F * (1.0F - easeK) + 0.24F;
                    if (targetDist < 0.0D || frontDist < targetDist - 0.65D) {
                        Vector3f frontPos = new Vector3f(lensFace).add(new Vector3f(d).mul(frontDist));
                        if (focusVisible(mc.level, camera, frontPos, e)) {
                            drawFocusQuad(pose, frontPos, right, up, 0.26F, k, time, 0.85F, phase, 1.0F);
                        }
                    }
                } else {
                    WorldFx.Params fp = WorldFx.params();
                    fp.time = time;
                    fp.edgeSoft = 1.35F;
                    fp.coreBoost = 1.6F;
                    fp.alpha = clamp(k * 2.5F, 0.15F, 1.0F);
                    BufferBuilder fb = WorldFx.begin(fp);
                    WorldFx.ring(fb, pose, lensFace, right, up, 0.42F * (1.0F - 0.50F * easeK) + 0.12F, 0.018F, 232, 244, 255, 220, 32);
                    WorldFx.flush(fb);
                }
            } finally {
                RenderSystem.enableDepthTest();
                RenderSystem.blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE);
            }

            // 2) 极细冷银白单丝测距线（近脸自动截断防翻面与挡视野）
            float maxSight = targetDist > 0.0D ? (float) Math.min(targetDist - 0.75D, 14.0D) : (5.0F + 6.5F * easeK);
            float sightLen = Math.min(maxSight, 3.2F + 10.8F * easeK);
            if (sightLen > 0.35F) {
                Vector3f lineStart = new Vector3f(lensFace).add(new Vector3f(d).mul(0.08F));
                Vector3f lineEnd = new Vector3f(lensFace).add(new Vector3f(d).mul(sightLen));
                float lineEnv = clamp(k / 0.12F, 0.0F, 1.0F);
                WorldFx.Params lp = WorldFx.params();
                lp.time = time;
                lp.edgeSoft = 1.45F;
                lp.coreBoost = 1.45F + 0.35F * k;
                lp.flicker = 0.05F;
                lp.taper = 0.60F;
                lp.alpha = lineEnv;
                BufferBuilder lbuf = WorldFx.begin(lp);
                float[] fadeTail = new float[]{0.82F, 0.10F};
                WorldFx.polyline(lbuf, pose, new Vector3f[]{lineStart, lineEnd}, null,
                        0.0085F + 0.0030F * k, 228, 240, 255, Math.round(95 + 115 * k), fadeTail);
                WorldFx.flush(lbuf);
            }
        }
    }

    private static boolean focusVisible(ClientLevel level, Vec3 camera, Vector3f offset, Entity owner) {
        Vec3 center = camera.add(offset.x, offset.y, offset.z);
        return level.clip(new ClipContext(camera, center, ClipContext.Block.VISUAL,
                ClipContext.Fluid.NONE, owner)).getType() == HitResult.Type.MISS;
    }

    private static void drawFocusQuad(Matrix4f pose, Vector3f center, Vector3f right, Vector3f up,
                                      float halfSize, float progress, float time, float alpha,
                                      float phase, float mode) {
        if (focusShader == null) return;
        setShaderFloat(focusShader, "NfProgress", progress);
        setShaderFloat(focusShader, "NfTime", time);
        setShaderFloat(focusShader, "NfAlpha", alpha);
        setShaderFloat(focusShader, "NfPhase", phase);
        setShaderFloat(focusShader, "NfMode", mode);

        Vector3f rx = new Vector3f(right).mul(halfSize);
        Vector3f uy = new Vector3f(up).mul(halfSize);
        Vector3f v0 = new Vector3f(center).sub(rx).sub(uy);
        Vector3f v1 = new Vector3f(center).add(rx).sub(uy);
        Vector3f v2 = new Vector3f(center).add(rx).add(uy);
        Vector3f v3 = new Vector3f(center).sub(rx).add(uy);

        RenderSystem.setShader(() -> focusShader);
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        bb.addVertex(pose, v0.x, v0.y, v0.z).setUv(0.0F, 0.0F);
        bb.addVertex(pose, v1.x, v1.y, v1.z).setUv(1.0F, 0.0F);
        bb.addVertex(pose, v2.x, v2.y, v2.z).setUv(1.0F, 1.0F);
        bb.addVertex(pose, v3.x, v3.y, v3.z).setUv(0.0F, 1.0F);
        MeshData mesh = bb.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
    }

    private static void setShaderFloat(ShaderInstance shader, String name, float value) {
        var u = shader.getUniform(name);
        if (u != null) u.set(value);
    }

    /** 二阶段猩红黏液拉丝（ncorp_plasma 着色器立体带状黏液束 + 湿润高光 + 两端裂环） */
    private static final class SlimeTendrilBurst implements Burst {
        private static final float LIFE = 0.98F;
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
            Vector3f a = rel(from, camera);
            Vector3f b = rel(to, camera);
            Vector3f dir = new Vector3f(b).sub(a);
            if (dir.lengthSquared() < 1.0E-5F) dir.set(1, 0, 0);
            Vector3f right = new Vector3f(), up = new Vector3f();
            frame(new Vector3f(dir).normalize(), right, up);

            // 使用 ncorp_plasma 着色器绘制带湿润高光与有机撕裂边缘的 7 道立体黏液拉丝
            if (plasmaShader != null) {
                RenderSystem.defaultBlendFunc();
                bindPlasmaShader(time, k, 1.0F);
                BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL);
                int strands = 7;
                int segs = 18;
                for (int s = 0; s < strands; s++) {
                    float phase = s * 0.91F;
                    float baseHalfW = (s == 0 ? 0.24F : 0.135F) * intensity;
                    Vector3f[] pts = new Vector3f[segs];
                    for (int i = 0; i < segs; i++) {
                        float q = (float) i / (segs - 1);
                        float bulge = (float) Math.sin(q * Math.PI) * (0.48F + 0.40F * k) * intensity;
                        float wobX = (float) Math.cos(phase + q * 5.4F + time * 9.0F) * bulge;
                        float wobY = (float) Math.sin(phase + q * 4.4F - time * 7.2F) * bulge * 0.68F - q * (1.0F - q) * (0.55F + 0.45F * k);
                        pts[i] = new Vector3f(a).lerp(b, q)
                                .add(new Vector3f(right).mul(wobX))
                                .add(new Vector3f(up).mul(wobY));
                    }
                    for (int i = 0; i < segs - 1; i++) {
                        float q0 = (float) i / (segs - 1);
                        float q1 = (float) (i + 1) / (segs - 1);
                        // 两端粗、中段拉伸变细的黏液张力轮廓
                        float w0 = baseHalfW * (0.45F + 0.75F * (float) Math.pow(Math.abs(q0 * 2.0F - 1.0F), 1.4));
                        float w1 = baseHalfW * (0.45F + 0.75F * (float) Math.pow(Math.abs(q1 * 2.0F - 1.0F), 1.4));
                        Vector3f p0 = pts[i], p1 = pts[i + 1];
                        Vector3f segDir = new Vector3f(p1).sub(p0);
                        if (segDir.lengthSquared() < 1.0E-6F) continue;
                        Vector3f toCam = new Vector3f(-p0.x, -p0.y, -p0.z);
                        Vector3f side = new Vector3f(segDir).cross(toCam);
                        if (side.lengthSquared() < 1.0E-6F) side.set(right);
                        side.normalize();
                        Vector3f norm = new Vector3f(toCam).normalize();
                        emitPlasmaQuad(bb, pose,
                                new Vector3f(p0).sub(new Vector3f(side).mul(w0)),
                                new Vector3f(p1).sub(new Vector3f(side).mul(w1)),
                                new Vector3f(p1).add(new Vector3f(side).mul(w1)),
                                new Vector3f(p0).add(new Vector3f(side).mul(w0)),
                                q0, 0.0F, q1, 1.0F, norm, 1.0F, 0.92F, 0.92F, 0.96F);
                    }
                }
                MeshData mesh = bb.build();
                if (mesh != null) BufferUploader.drawWithShader(mesh);
                RenderSystem.blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE);
            }

            // 两端猩红张力脉冲环
            WorldFx.Params p = WorldFx.params();
            p.time = time;
            p.pulseSpeed = 7.2F;
            p.edgeSoft = 1.65F;
            p.coreBoost = 1.85F;
            p.alpha = 1.0F - k * k;
            BufferBuilder buf = WorldFx.begin(p);
            WorldFx.ring(buf, pose, a, right, up, 0.55F + 0.80F * k, 0.075F, 240, 22, 48, 220, 28);
            WorldFx.ring(buf, pose, b, right, up, 0.55F + 1.00F * k, 0.075F, 240, 22, 48, 220, 28);
            WorldFx.flush(buf);
        }
    }

    /** 假身破绽：着色器黑红血浆溢裂液膜 + 7 团抛物线飞溅黏稠液泡（零原版粒子）。 */
    private static final class PlasmaRuptureBurst implements Burst {
        private static final float LIFE = 0.72F;
        private final Vec3 center;
        private final float scale;
        private final float[] angles = new float[7];
        private final float[] speeds = new float[7];
        private final float[] lifts = new float[7];
        private final float[] sizes = new float[7];
        private float t;

        PlasmaRuptureBurst(Vec3 center, float scale) {
            this.center = center;
            this.scale = scale;
            long seed = Double.doubleToLongBits(center.x * 31.7 + center.z * 17.3) ^ System.nanoTime();
            for (int i = 0; i < 7; i++) {
                seed = seed * 6364136223846793005L + 1442695040888963407L;
                float r1 = ((seed >>> 16) & 0xFFFF) / 65535.0F;
                seed = seed * 6364136223846793005L + 1442695040888963407L;
                float r2 = ((seed >>> 16) & 0xFFFF) / 65535.0F;
                angles[i] = (float) (i * (Math.PI * 2.0 / 7.0) + (r1 - 0.5F) * 0.55F);
                speeds[i] = (1.15F + r2 * 1.45F) * scale;
                lifts[i] = (0.95F + r1 * 1.25F) * scale;
                sizes[i] = (0.28F + r2 * 0.22F) * scale;
            }
        }

        @Override public boolean update(float dt) { t += dt; return t < LIFE; }

        @Override
        public void render(Matrix4f pose, Vec3 camera, float time) {
            float k = clamp(t / LIFE, 0.0F, 1.0F);
            Vector3f c = rel(center, camera);
            Vector3f toCam = new Vector3f(-c.x, -c.y, -c.z);
            if (toCam.lengthSquared() < 1.0E-5F) toCam.set(0, 0, 1);
            toCam.normalize();
            Vector3f right = new Vector3f(), up = new Vector3f();
            frame(toCam, right, up);

            if (plasmaShader != null) {
                RenderSystem.defaultBlendFunc();
                bindPlasmaShader(time, k, 0.0F);
                BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL);

                // 1) 躯干核心交叉液膜爆裂（两片正交交叉 + 朝向相机主片，360° 无死角）
                float coreR = (0.52F + 0.92F * (float) Math.pow(k, 0.55)) * scale;
                emitBillboard(bb, pose, c, right, up, toCam, coreR, 1.0F, 0.95F, 0.95F, 0.96F);
                emitBillboard(bb, pose, c, new Vector3f(1, 0, 0), new Vector3f(0, 1, 0), new Vector3f(0, 0, 1), coreR * 0.88F, 0.92F, 0.85F, 0.88F, 0.82F);
                emitBillboard(bb, pose, c, new Vector3f(0, 0, 1), new Vector3f(0, 1, 0), new Vector3f(1, 0, 0), coreR * 0.88F, 0.92F, 0.85F, 0.88F, 0.82F);

                // 2) 7 团抛物线飞溅的黏稠血浆液泡
                for (int i = 0; i < 7; i++) {
                    float dist = speeds[i] * t;
                    float dy = lifts[i] * t - 3.6F * t * t;
                    Vector3f pos = new Vector3f(c).add(
                            (float) Math.cos(angles[i]) * dist,
                            dy,
                            (float) Math.sin(angles[i]) * dist);
                    float blobR = sizes[i] * (0.75F + 0.55F * (1.0F - k));
                    emitBillboard(bb, pose, pos, right, up, toCam, blobR, 1.0F, 0.90F, 0.92F, 0.94F);
                }

                MeshData mesh = bb.build();
                if (mesh != null) BufferUploader.drawWithShader(mesh);
                RenderSystem.blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE);
            }

            // 外圈短促猩红脉冲波（确保中远距离也能精准捕捉假体破绽）
            WorldFx.Params p = WorldFx.params();
            p.time = time;
            p.edgeSoft = 1.45F;
            p.coreBoost = 1.90F;
            p.alpha = (1.0F - k) * (1.0F - k * 0.55F);
            BufferBuilder buf = WorldFx.begin(p);
            WorldFx.ring(buf, pose, c, right, up, (0.35F + 1.15F * k) * scale, 0.068F, 245, 22, 54, 220, 32);
            WorldFx.flush(buf);
        }
    }

    /** 假身血浆落地的着色器腐蚀血泊贴花（迅速摊开后有机干涸消散）。 */
    private static final class PlasmaPoolDecalBurst implements Burst {
        private static final float LIFE = 1.85F;
        private final Vec3 ground;
        private final float scale;
        private float t;

        PlasmaPoolDecalBurst(Vec3 ground, float scale) {
            this.ground = ground;
            this.scale = scale;
        }

        @Override public boolean update(float dt) { t += dt; return t < LIFE; }

        @Override
        public void render(Matrix4f pose, Vec3 camera, float time) {
            if (plasmaShader == null) return;
            float k = clamp(t / LIFE, 0.0F, 1.0F);
            Vector3f c = rel(ground, camera).add(0.0F, 0.045F, 0.0F);
            float r = (0.95F + 0.55F * Math.min(1.0F, k * 3.5F)) * scale;

            RenderSystem.defaultBlendFunc();
            bindPlasmaShader(time, k, 2.0F);
            BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL);
            Vector3f up = new Vector3f(0, 1, 0);
            emitPlasmaQuad(bb, pose,
                    new Vector3f(c.x - r, c.y, c.z - r),
                    new Vector3f(c.x + r, c.y, c.z - r),
                    new Vector3f(c.x + r, c.y, c.z + r),
                    new Vector3f(c.x - r, c.y, c.z + r),
                    0.0F, 0.0F, 1.0F, 1.0F, up, 1.0F, 0.92F, 0.92F, 0.92F);
            MeshData mesh = bb.build();
            if (mesh != null) BufferUploader.drawWithShader(mesh);
            RenderSystem.blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE);
        }
    }

    private static void bindPlasmaShader(float time, float progress, float mode) {
        RenderSystem.setShader(() -> plasmaShader != null ? plasmaShader : GameRenderer.getPositionColorShader());
        if (plasmaShader != null) {
            var uT = plasmaShader.getUniform("PlasmaTime");
            var uP = plasmaShader.getUniform("PlasmaProgress");
            var uM = plasmaShader.getUniform("PlasmaMode");
            if (uT != null) uT.set(time);
            if (uP != null) uP.set(progress);
            if (uM != null) uM.set(mode);
        }
    }

    private static void emitBillboard(BufferBuilder bb, Matrix4f pose, Vector3f c,
                                      Vector3f right, Vector3f up, Vector3f norm, float r,
                                      float cr, float cg, float cb, float ca) {
        Vector3f rx = new Vector3f(right).mul(r);
        Vector3f uy = new Vector3f(up).mul(r);
        emitPlasmaQuad(bb, pose,
                new Vector3f(c).sub(rx).sub(uy),
                new Vector3f(c).add(rx).sub(uy),
                new Vector3f(c).add(rx).add(uy),
                new Vector3f(c).sub(rx).add(uy),
                0.0F, 0.0F, 1.0F, 1.0F, norm, cr, cg, cb, ca);
    }

    private static void emitPlasmaQuad(BufferBuilder bb, Matrix4f pose,
                                       Vector3f v0, Vector3f v1, Vector3f v2, Vector3f v3,
                                       float u0, float vv0, float u1, float vv1,
                                       Vector3f n, float r, float g, float b, float a) {
        bb.addVertex(pose, v0.x, v0.y, v0.z).setUv(u0, vv0).setColor(r, g, b, a).setNormal(n.x, n.y, n.z);
        bb.addVertex(pose, v1.x, v1.y, v1.z).setUv(u1, vv0).setColor(r, g, b, a).setNormal(n.x, n.y, n.z);
        bb.addVertex(pose, v2.x, v2.y, v2.z).setUv(u1, vv1).setColor(r, g, b, a).setNormal(n.x, n.y, n.z);
        bb.addVertex(pose, v3.x, v3.y, v3.z).setUv(u0, vv1).setColor(r, g, b, a).setNormal(n.x, n.y, n.z);
    }

    /** 猩红/黑铁钉刺射线（纯 WorldFx 着色器，零原版粒子）：发射口张力环 + 高速钉刺弹道 + 猩红核心锋刃 + 末端冲击环。 */
    private static final class SpikeRayBurst implements Burst {
        private static final float LIFE = 0.44F;
        private static final float FLIGHT_DUR = 0.13F;
        private final Vec3 origin, dir;
        private final float range;
        private float t;

        SpikeRayBurst(Vec3 origin, Vec3 dir, float range) {
            this.origin = origin;
            this.dir = dir;
            this.range = range;
        }

        @Override public boolean update(float dt) { t += dt; return t < LIFE; }

        @Override
        public void render(Matrix4f pose, Vec3 camera, float time) {
            float k = clamp(t / LIFE, 0.0F, 1.0F);
            float flight = clamp(t / FLIGHT_DUR, 0.0F, 1.0F);
            float headDist = range * (1.0F - (1.0F - flight) * (1.0F - flight));
            float tailDist = Math.max(0.0F, headDist - Math.max(3.2F, range * 0.65F) * (1.0F - k * 0.35F));
            float fade = (1.0F - k) * (1.0F - k * 0.45F);

            Vector3f o = rel(origin, camera);
            Vector3f d = new Vector3f((float) dir.x, (float) dir.y, (float) dir.z).normalize();
            Vector3f right = new Vector3f(), up = new Vector3f();
            frame(d, right, up);

            Vector3f head = new Vector3f(o).add(new Vector3f(d).mul(headDist));
            Vector3f tail = new Vector3f(o).add(new Vector3f(d).mul(tailDist));
            Vector3f fullEnd = new Vector3f(o).add(new Vector3f(d).mul(range));

            WorldFx.Params p = WorldFx.params();
            p.time = time;
            p.edgeSoft = 1.25F;
            p.coreBoost = 2.05F;
            p.alpha = fade;
            BufferBuilder buf = WorldFx.begin(p);

            // 1) 发射口双层猩红/黑铁收缩扩散环 + 十字锋芒
            float muzzleK = clamp(t / 0.22F, 0.0F, 1.0F);
            if (muzzleK < 1.0F) {
                float rOuter = 0.18F + 0.68F * muzzleK;
                float rInner = 0.42F * (1.0F - muzzleK * 0.65F);
                WorldFx.ring(buf, pose, o, right, up, rOuter, 0.055F, 215, 24, 48, 225, 24);
                WorldFx.ring(buf, pose, o, right, up, rInner, 0.042F, 255, 215, 218, 240, 20);
            }

            // 2) 黑铁外鞘 + 猩红主射线 + 炽白针芯（三层叠加，立体冷冽铁钉质感）
            float beamScale = 1.0F - 0.55F * k;
            WorldFx.polyline(buf, pose, new Vector3f[]{o, head}, null, 0.22F * beamScale, 42, 16, 22, 220);
            WorldFx.polyline(buf, pose, new Vector3f[]{tail, head}, null, 0.155F * beamScale, 232, 24, 52, 250);
            WorldFx.polyline(buf, pose, new Vector3f[]{tail, head}, null, 0.052F * beamScale, 255, 232, 226, 255);

            // 3) 4 条沿弹道螺旋缠绕的黑铁/暗红钉刺残流
            int segs = 10;
            for (int f = 0; f < 2; f++) {
                float baseAng = f * (float) Math.PI + time * 14.0F;
                Vector3f[] ribbon = new Vector3f[segs];
                for (int i = 0; i < segs; i++) {
                    float q = (float) i / (segs - 1);
                    float dist = tailDist + (headDist - tailDist) * q;
                    float amp = (1.0F - q) * 0.18F * (1.0F - 0.4F * k);
                    float ang = baseAng + q * 7.5F;
                    ribbon[i] = new Vector3f(o)
                            .add(new Vector3f(d).mul(dist))
                            .add(new Vector3f(right).mul((float) Math.cos(ang) * amp))
                            .add(new Vector3f(up).mul((float) Math.sin(ang) * amp));
                }
                WorldFx.polyline(buf, pose, ribbon, null, 0.048F * beamScale, 175, 18, 38, 190);
            }

            // 4) 高速尖刺矛头（前尖后张的四向铁刺倒钩）
            if (headDist > 0.45F) {
                Vector3f barbBase = new Vector3f(o).add(new Vector3f(d).mul(Math.max(0.0F, headDist - 0.72F)));
                float barbSpread = 0.20F * (1.0F - 0.45F * k);
                for (int i = 0; i < 4; i++) {
                    double ang = i * (Math.PI * 0.5) + Math.PI * 0.25;
                    Vector3f tip = new Vector3f(barbBase)
                            .add(new Vector3f(right).mul((float) Math.cos(ang) * barbSpread))
                            .add(new Vector3f(up).mul((float) Math.sin(ang) * barbSpread));
                    WorldFx.polyline(buf, pose, new Vector3f[]{tip, head}, null, 0.055F * beamScale, 255, 84, 96, 240);
                }
            }

            // 5) 命中/末端冲击波纹环
            if (flight >= 0.92F) {
                float impK = clamp((t - FLIGHT_DUR * 0.92F) / (LIFE - FLIGHT_DUR * 0.92F), 0.0F, 1.0F);
                WorldFx.ring(buf, pose, fullEnd, right, up, 0.18F + 0.95F * impK, 0.068F * (1.0F - impK * 0.6F),
                        242, 32, 58, 235, 28);
                WorldFx.ring(buf, pose, fullEnd, right, up, 0.10F + 0.52F * impK, 0.042F * (1.0F - impK * 0.5F),
                        255, 224, 218, 235, 24);
            }
            WorldFx.flush(buf);
        }
    }

    /** 绯红裂环（双层同心环 + 垂直猩红闪柱） */
    private static final class TeleportRingBurst implements Burst {
        private static final float LIFE = 0.48F;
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
            float fade = (1.0F - k) * (1.0F - k * 0.6F);
            Vector3f c = rel(feet, camera).add(0.0F, 0.16F, 0.0F);
            WorldFx.Params p = WorldFx.params();
            p.time = time;
            p.edgeSoft = 1.45F;
            p.coreBoost = 1.85F;
            p.alpha = fade;
            BufferBuilder buf = WorldFx.begin(p);
            WorldFx.ring(buf, pose, c, new Vector3f(1, 0, 0), new Vector3f(0, 0, 1),
                    (0.55F + 2.45F * k) * scale, 0.11F, 240, 22, 54, 255, 40);
            WorldFx.ring(buf, pose, c, new Vector3f(1, 0, 0), new Vector3f(0, 0, 1),
                    (0.32F + 1.45F * k) * scale, 0.065F, 255, 165, 175, 235, 32);
            WorldFx.polyline(buf, pose, new Vector3f[]{
                    new Vector3f(c),
                    new Vector3f(c).add(0.0F, 2.8F * scale * (1.0F - 0.35F * k), 0.0F)
            }, null, 0.22F * (1.0F - k * 0.7F) * scale, 230, 18, 48, 195);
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
