package com.plumejade.lensouls.ability.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.plumejade.lensouls.client.fx.CameraPhotonBridge;
import com.plumejade.lensouls.client.fx.WorldFx;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Iterator;
import java.util.Map;

/**
 * 引力枪牵引「磁力线」渲染（保留三股青白缠绕 + 三环磁笼，精修抗锯齿、平滑淡入淡出与 Photon 2 微尘）。
 */
public final class GravityTetherRenderer {

    private static final int ARC_SEGMENTS = 40;

    private static final class TetherVisual {
        float alpha;
        float moteTimer;
        Vec3 lastFrom;
        Vec3 lastTo;
        float lastWidth = 0.6F;
        float lastHeight = 1.8F;
        boolean seen;
    }

    private static final Int2ObjectOpenHashMap<TetherVisual> VISUALS = new Int2ObjectOpenHashMap<>();

    private GravityTetherRenderer() {
    }

    public static void clear() {
        VISUALS.clear();
    }

    public static boolean wantsRender() {
        return !ClientTetherCache.isEmpty() || !VISUALS.isEmpty();
    }

    public static void render(Minecraft mc, Vec3 camPos, Matrix4f identity, float time,
                              float dt, float partialTick) {
        Level level = mc.level;
        if (level == null) return;
        Map<Integer, Integer> links = ClientTetherCache.links();
        float pt = Mth.clamp(partialTick, 0.0F, 1.0F);

        for (TetherVisual v : VISUALS.values()) {
            v.seen = false;
        }

        for (Map.Entry<Integer, Integer> e : links.entrySet()) {
            if (!(level.getEntity(e.getValue()) instanceof LivingEntity shooter) || !shooter.isAlive()) continue;
            if (!(level.getEntity(e.getKey()) instanceof LivingEntity target) || !target.isAlive()) continue;

            Vec3 shooterPos = lerp(shooter, pt);
            Vec3 targetPos = lerp(target, pt).add(0, target.getBbHeight() * 0.55, 0);
            Vec3 view = shooter.getViewVector(pt);
            Vec3 from = shooterPos.add(0, shooter.getEyeHeight() * 0.9, 0).add(view.scale(0.9));

            TetherVisual tv = VISUALS.computeIfAbsent(e.getKey(), k -> new TetherVisual());
            tv.seen = true;
            tv.lastFrom = from;
            tv.lastTo = targetPos;
            tv.lastWidth = target.getBbWidth();
            tv.lastHeight = target.getBbHeight();
            tv.alpha = Math.min(1.0F, tv.alpha + dt * 7.5F);

            tv.moteTimer -= dt;
            if (tv.moteTimer <= 0.0F) {
                tv.moteTimer = 0.24F;
                float mid = 0.35F + (float) Math.random() * 0.45F;
                CameraPhotonBridge.playGravityTetherMotes(level,
                        from.lerp(targetPos, mid),
                        Math.max(0.6F, Math.min(2.2F, target.getBbWidth())));
            }
        }

        Iterator<it.unimi.dsi.fastutil.ints.Int2ObjectMap.Entry<TetherVisual>> it = VISUALS.int2ObjectEntrySet().iterator();
        while (it.hasNext()) {
            TetherVisual tv = it.next().getValue();
            if (!tv.seen) {
                tv.alpha -= dt * 4.2F;
                if (tv.alpha <= 0.015F) {
                    it.remove();
                    continue;
                }
            }
            if (tv.lastFrom == null || tv.lastTo == null) {
                it.remove();
            }
        }

        if (VISUALS.isEmpty()) return;

        WorldFx.Params params = WorldFx.params();
        params.time = time;
        params.pulseSpeed = 1.05f;
        params.pulseCount = 2.0f;
        params.pulseSharp = 0.115f;
        params.edgeSoft = 1.45f; // 更柔和边缘抗锯齿
        params.coreBoost = 0.72f;
        params.flicker = 0.15f;

        BufferBuilder buffer = WorldFx.begin(params);

        for (TetherVisual tv : VISUALS.values()) {
            float a = tv.alpha;
            if (a <= 0.015F) continue;
            float dist = (float) tv.lastFrom.distanceTo(tv.lastTo);
            if (dist >= 0.12f) {
                drawTether(buffer, identity, tv.lastFrom, tv.lastTo, camPos, dist, time, a);
            }
            drawCage(buffer, identity, tv.lastTo, tv.lastWidth, tv.lastHeight, camPos, time, a);
        }

        WorldFx.flush(buffer);
    }

    private static Vec3 lerp(LivingEntity e, float pt) {
        return new Vec3(
                Mth.lerp(pt, e.xo, e.getX()),
                Mth.lerp(pt, e.yo, e.getY()),
                Mth.lerp(pt, e.zo, e.getZ()));
    }

    private static void drawTether(BufferBuilder b, Matrix4f pose, Vec3 from, Vec3 to, Vec3 camPos,
                                   float dist, float time, float alphaMul) {
        Vec3 dir = to.subtract(from);
        Vec3 axis = dir.normalize();
        Vec3 up = Math.abs(axis.y) > 0.92 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 n1 = axis.cross(up).normalize();
        Vec3 n2 = axis.cross(n1).normalize();

        float amplitude = dist * 0.016f;
        float[][] strands = {
                {1.00f, 0.00f, 0.022f, 1.00f},
                {0.42f, 2.094f, 0.013f, 0.28f},
                {0.26f, 4.188f, 0.010f, 0.15f},
        };

        for (float[] s : strands) {
            Vector3f[] pts = new Vector3f[ARC_SEGMENTS + 1];
            float[] alphas = new float[ARC_SEGMENTS + 1];
            for (int i = 0; i <= ARC_SEGMENTS; i++) {
                float t = (float) i / ARC_SEGMENTS;
                float taper = (float) Math.pow(Math.sin(Math.PI * t), 0.65);
                float amp = amplitude * s[0] * taper;
                double ang = t * Math.PI * 2.0 + time * (0.42 + s[0] * 0.22) + s[1];
                double wobble = Math.sin(t * 4.0 + time * 1.6) * 0.18;
                Vec3 offset = n1.scale(Math.cos(ang) * amp + wobble * amp * 0.35)
                        .add(n2.scale(Math.sin(ang) * amp));
                Vec3 p = from.add(dir.scale(t)).add(offset);
                pts[i] = new Vector3f(
                        (float) (p.x - camPos.x),
                        (float) (p.y - camPos.y),
                        (float) (p.z - camPos.z));
                alphas[i] = smoothstep(0.15f, 0.6f, (float) p.distanceTo(camPos));
            }
            WorldFx.polyline(b, pose, pts, null, s[2], 170, 236, 255, Math.round(255 * s[3] * alphaMul), alphas);
        }
    }

    private static float smoothstep(float e0, float e1, float x) {
        float t = Math.max(0.0F, Math.min(1.0F, (x - e0) / (e1 - e0)));
        return t * t * (3.0F - 2.0F * t);
    }

    private static void drawCage(BufferBuilder b, Matrix4f pose, Vec3 center0, float targetWidth,
                                 float targetHeight, Vec3 camPos, float time, float alphaMul) {
        float radius = Math.max(0.55f, targetWidth * 0.72f);
        int brightness = Math.round(210 * alphaMul);

        float diag = (float) Math.sqrt(targetWidth * targetWidth + targetHeight * targetHeight);
        float sizeScale = Math.max(0.55f, Math.min(3.4f, diag / 1.90f));
        float distToCam = (float) center0.distanceTo(camPos);
        float halfWidth = Math.max(0.040f * sizeScale, distToCam * 0.0022f);

        Vector3f center = new Vector3f(
                (float) (center0.x - camPos.x),
                (float) (center0.y - camPos.y),
                (float) (center0.z - camPos.z));

        for (int i = 0; i < 3; i++) {
            float spin = time * (0.8f + i * 0.35f) * (i % 2 == 0 ? 1f : -1f);
            double tilt = Math.PI * 0.5 * i;
            Vector3f axisA = new Vector3f((float) Math.cos(spin), 0f, (float) Math.sin(spin));
            Vector3f axisB = new Vector3f((float) -Math.sin(spin) * (float) Math.cos(tilt),
                    (float) Math.sin(tilt), (float) Math.cos(spin) * (float) Math.cos(tilt));
            axisA.normalize();
            axisB.normalize();
            WorldFx.ring(b, pose, center, axisA, axisB, radius, halfWidth,
                    150, 235, 255, brightness, 56);
        }
    }
}
