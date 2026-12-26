package com.plumejade.lensouls.client.fx;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.plumejade.lensouls.boss.ToughnessFeedbackPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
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
 * 世界空间瞬时特效集合（全部零原版粒子、全部体型自适应、全部平滑淡入淡出）。
 */
@OnlyIn(Dist.CLIENT)
public final class WorldFxBursts {

    private interface Burst {
        boolean update(float dt);

        void render(Matrix4f pose, Vec3 camera, float time);
    }

    private static final float HUMANOID_SPAN = 1.90F;
    private static final List<Burst> BURSTS = new ArrayList<>();
    private static final Random RNG = new Random();

    private WorldFxBursts() {
    }

    public static void clear() {
        BURSTS.clear();
        ElementHitComboPlanner.clear();
    }

    public static boolean wantsRender() {
        return !BURSTS.isEmpty();
    }

    // =====================================================================
    //  公开入口
    // =====================================================================

    public static void toughnessCoreBurst(ClientLevel level, Entity target, byte hitKind, float power) {
        toughnessCoreBurst(level, target, hitKind, power, 0F);
    }

    public static void toughnessCoreBurst(ClientLevel level, Entity target, byte hitKind, float power, float gold) {
        BURSTS.add(new CoreLightningBurst(target, hitKind, power, gold));
    }

    public static void redOverloadArc(LivingEntity target, float bodyScale) {
        BURSTS.add(new OverloadArcBurst(target, bodyScale, false));
    }

    public static void blueOverloadArc(LivingEntity target, float bodyScale) {
        BURSTS.add(new OverloadArcBurst(target, bodyScale, true));
    }

    public static void timeFreezeBurst(ClientLevel level, LivingEntity target) {
        BURSTS.add(new TimeFreezeLockBurst(target));
    }

    public static void elementHitSplash(ClientLevel level, LivingEntity target, int elementId, int rgb) {
        if (elementId == 4) {
            WeaknessFocusRenderer.trigger(level, target);
            return;
        }
        int tid = target.getId();
        ElementHitSplashBurst oldest = null;
        int activeCount = 0;
        for (Burst b : BURSTS) {
            if (b instanceof ElementHitSplashBurst eb && eb.elementId != 4 && eb.entityId == tid && !eb.accelerated) {
                activeCount++;
                if (oldest == null || eb.t > oldest.t) oldest = eb;
            }
        }
        if (activeCount >= 2 && oldest != null) {
            oldest.accelerateFade();
        }
        BURSTS.add(new ElementHitSplashBurst(target, elementId, rgb));
    }

    public static void filterApplied(ClientLevel level, Entity target, float r, float g, float b) {
        BURSTS.add(new OpticalFilterBurst(target, r, g, b));
        float scale = bodyScaleOf(target.getBbWidth(), target.getBbHeight());
        int rgb = (Math.round(clamp01(r) * 255) << 16)
                | (Math.round(clamp01(g) * 255) << 8)
                | Math.round(clamp01(b) * 255);
        CameraPhotonBridge.playFilterCoatingMotes(level,
                target.position().add(0, target.getBbHeight() * 0.52, 0), rgb, scale);
    }

    public static void elementSuppress(ClientLevel level, Entity target, float r, float g, float b) {
        BURSTS.add(new ElementSuppressBurst(target, r, g, b));
        float scale = bodyScaleOf(target.getBbWidth(), target.getBbHeight());
        int rgb = (Math.round(clamp01(r) * 255) << 16)
                | (Math.round(clamp01(g) * 255) << 8)
                | Math.round(clamp01(b) * 255);
        ElementGpuParticles.spawnSuppressDrain(target, rgb, scale);
    }

    public static void freezeReject(ClientLevel level, LivingEntity target) {
        BURSTS.add(new TimeStopShatterBurst(target));
        float scale = bodyScaleOf(target.getBbWidth(), target.getBbHeight());
        CameraPhotonBridge.playTimeStopShatter(level,
                target.position().add(0, target.getBbHeight() * 0.54, 0), scale);
    }

    public static void soulSever(ClientLevel level, int targetId, Vec3 feet, float height, boolean success) {
        SoulSeverRenderer.trigger(level, targetId, feet, height, success);
    }

    public static void recallArrive(ClientLevel level, Vec3 feet) {
        BURSTS.add(new RecallArriveBurst(feet));
    }

    // 兼容旧调用签名（防止遗留引用编译失败）
    public static void vitalStrike(ClientLevel level, Entity target) {
        toughnessCoreBurst(level, target, ToughnessFeedbackPacket.KIND_VITAL, 1.15F);
    }

    public static void freezeReject(ClientLevel level, Vec3 feet, float height) {
        float h = Math.max(0.9F, height);
        float scale = Math.max(0.65F, Math.min(3.20F, h / 1.80F));
        BURSTS.add(new TimeStopShatterBurst(feet, h, scale));
        CameraPhotonBridge.playTimeStopShatter(level, feet.add(0, h * 0.54, 0), scale);
    }

    // =====================================================================
    //  每帧驱动
    // =====================================================================

    public static void render(Minecraft mc, Vec3 camera, Matrix4f pose, float time, float dt) {
        if (BURSTS.isEmpty()) return;
        Iterator<Burst> it = BURSTS.iterator();
        while (it.hasNext()) {
            Burst burst = it.next();
            if (!burst.update(dt)) it.remove();
            else burst.render(pose, camera, time);
        }
    }

    // =====================================================================
    //  跟随基类
    // =====================================================================

    private abstract static class BodyFollowBurst implements Burst {
        protected final int entityId;
        protected final boolean self;
        protected Vec3 pos;
        protected float width;
        protected float height;
        protected float span;
        protected float t;

        protected BodyFollowBurst(Entity target) {
            this.entityId = target.getId();
            Minecraft mc = Minecraft.getInstance();
            this.self = mc.player != null && mc.player.getId() == entityId;
            this.width = target.getBbWidth();
            this.height = target.getBbHeight();
            this.span = (float) Math.sqrt(width * width + height * height);
            if (!self) {
                this.pos = new Vec3(target.getX(), target.getY() + height * 0.50, target.getZ());
            }
        }

        protected float bodyScale() {
            return bodyScaleOf(width, height);
        }

        protected abstract float duration();

        @Override
        public boolean update(float dt) {
            t += dt;
            float life = duration();
            if (self) return t < life;
            ClientLevel level = Minecraft.getInstance().level;
            if (level == null || pos == null) return t < life;
            Entity e = level.getEntity(entityId);
            if (e == null || !e.isAlive()) return t < life;
            width = e.getBbWidth();
            height = e.getBbHeight();
            span = (float) Math.sqrt(width * width + height * height);
            pos = WorldFx.position(e).add(0, height * 0.50, 0);
            return t < life;
        }

        // Project onto the near face of the entity box. Keep scene depth testing for walls.
        protected void moveToSurface(Vector3f center) {
            float distance = center.length();
            if (self || distance < 0.16F) return;
            float xz = Math.max(Math.abs(center.x), Math.abs(center.z));
            float near = Math.min(width * 0.5F / Math.max(0.001F, xz),
                    height * 0.5F / Math.max(0.001F, Math.abs(center.y)));
            center.mul(Math.max(0.15F / distance, 1F - near - 0.075F / distance));
        }

        protected Vector3f centerOf(Vec3 camera) {
            if (self) {
                Minecraft mc = Minecraft.getInstance();
                Vec3 look = mc.player != null ? mc.player.getLookAngle() : new Vec3(0.0, 0.0, 1.0);
                return new Vector3f((float) (look.x * 1.25), (float) (look.y * 1.25 - 0.14), (float) (look.z * 1.25));
            }
            if (pos == null) return null;
            return new Vector3f((float) (pos.x - camera.x), (float) (pos.y - camera.y), (float) (pos.z - camera.z));
        }
    }

    // =====================================================================
    //  Stage 1: 韧性菱形核心受拍电流与血丝 + 终末地 A 表面过载细电
    // =====================================================================

    private static final class CoreLightningBurst extends BodyFollowBurst {
        private final byte hitKind;
        private final float gold;
        private final float power;
        private final float[] angles;
        private final float[] lengths;
        private final float[] bends;
        private final boolean[] crawlSurface;
        private final float[] forkAngles;
        private final long seed;

        CoreLightningBurst(Entity target, byte hitKind, float power, float gold) {
            super(target);
            this.hitKind = hitKind;
            this.gold = (hitKind == ToughnessFeedbackPacket.KIND_GOLD) ? gold : 0.0F;
            this.power = Math.max(0.4F, Math.min(1.8F, power));
            this.seed = RNG.nextLong();
            Random r = new Random(seed);
            int count = switch (hitKind) {
                case ToughnessFeedbackPacket.KIND_GRAY -> 2 + r.nextInt(3);
                case ToughnessFeedbackPacket.KIND_IMMUNE -> 3 + r.nextInt(3);
                case ToughnessFeedbackPacket.KIND_GOLD -> 6;
                case ToughnessFeedbackPacket.KIND_BREAK -> 5 + r.nextInt(3);
                case ToughnessFeedbackPacket.KIND_VITAL -> 6;
                default -> 2 + r.nextInt(2);
            };
            angles = new float[count];
            lengths = new float[count];
            bends = new float[count];
            crawlSurface = new boolean[count];
            forkAngles = new float[count];
            float baseOff = r.nextFloat() * 6.28318F;
            for (int i = 0; i < count; i++) {
                angles[i] = baseOff + (float) (Math.PI * 2.0 * i / count + (r.nextFloat() - 0.5F) * 0.48F);
                lengths[i] = 0.78F + r.nextFloat() * 0.44F;
                bends[i] = (r.nextFloat() - 0.5F) * 0.32F;
                crawlSurface[i] = (i % 2 == 0);
                forkAngles[i] = (r.nextBoolean() ? 1.0F : -1.0F) * (0.48F + r.nextFloat() * 0.42F);
            }
        }

        @Override
        protected float duration() {
            return switch (hitKind) {
                case ToughnessFeedbackPacket.KIND_GRAY -> 0.48F;
                case ToughnessFeedbackPacket.KIND_IMMUNE -> 0.60F;
                case ToughnessFeedbackPacket.KIND_GOLD -> 0.85F;
                case ToughnessFeedbackPacket.KIND_BREAK -> 1.25F;
                case ToughnessFeedbackPacket.KIND_VITAL -> 0.50F;
                default -> 0.30F;
            };
        }

        @Override
        public void render(Matrix4f pose, Vec3 camera, float time) {
            float life = duration();
            if (t >= life) return;
            Vector3f center = centerOf(camera);
            if (center == null) return;
            Vector3f[] axes = facingAxes(center);
            if (axes == null) return;
            Vector3f right = axes[0], up = axes[1];
            float scale = Math.max(0.62F, bodyScale());

            WorldFx.Params p = WorldFx.params();
            p.time = time;
            p.pulseSpeed = 3.6F;
            p.pulseSharp = 0.07F;
            p.edgeSoft = 1.32F;
            p.coreBoost = (hitKind == ToughnessFeedbackPacket.KIND_GRAY || hitKind == ToughnessFeedbackPacket.KIND_STUNNED_HIT) ? 0.95F : 1.35F;
            p.flicker = 0.38F;
            p.grow = 1.0F;
            p.taper = 0.0F;
            p.alpha = 1.0F;

            BufferBuilder buf = WorldFx.begin(p);
            moveToSurface(center);

            switch (hitKind) {
                case ToughnessFeedbackPacket.KIND_GRAY -> renderWhite(buf, pose, center, right, up, scale, time);
                case ToughnessFeedbackPacket.KIND_IMMUNE -> renderPurple(buf, pose, center, right, up, scale, time);
                case ToughnessFeedbackPacket.KIND_GOLD -> renderGold(buf, pose, center, right, up, scale, time);
                case ToughnessFeedbackPacket.KIND_BREAK -> renderRedBreak(buf, pose, center, right, up, scale, time);
                case ToughnessFeedbackPacket.KIND_VITAL -> renderVital(buf, pose, center, right, up, scale, time);
                default -> renderStunnedResidual(buf, pose, center, right, up, scale, time);
            }

            WorldFx.flush(buf);
        }

        private void renderWhite(BufferBuilder buf, Matrix4f pose, Vector3f center, Vector3f right, Vector3f up, float scale, float time) {
            if (t < 0.03F) return;
            float ext = smoothstep(0.04F, 0.16F, t);
            float fade = 1.0F - smoothstep(0.30F, 0.48F, t);
            float env = smoothstep(0.03F, 0.07F, t) * fade;
            if (env <= 0.01F) return;

            float startR = 0.20F * scale;
            float baseLen = 0.56F * scale;
            float lw = 0.034F * (0.72F + 0.34F * scale);
            for (int i = 0; i < angles.length; i++) {
                float dx = (float) Math.cos(angles[i]), dy = (float) Math.sin(angles[i]);
                Vector3f dir = new Vector3f(right).mul(dx).add(new Vector3f(up).mul(dy));
                Vector3f perp = new Vector3f(right).mul(-dy).add(new Vector3f(up).mul(dx));
                float len = baseLen * lengths[i] * ext;
                int segs = 6;
                Vector3f[] pts = new Vector3f[segs];
                float[] al = new float[segs];
                Vector3f origin = new Vector3f(center).fma(startR, dir);
                for (int s = 0; s < segs; s++) {
                    float q = (float) s / (segs - 1);
                    float jitter = (float) Math.sin(q * 12.0 + i * 2.7 + time * 24.0) * 0.075F * scale * (float) Math.sin(Math.PI * q);
                    float curve = crawlSurface[i] ? (float) Math.sin(q * Math.PI * 0.85) * bends[i] * scale * 0.85F : bends[i] * scale * q * q * 0.5F;
                    pts[s] = new Vector3f(origin).fma(len * q, dir).fma(jitter + curve, perp);
                    al[s] = (1.0F - q * 0.72F) * (s == 0 ? 0.82F : 1.0F);
                }
                int a = Math.round(195 * env);
                WorldFx.polyline(buf, pose, pts, null, lw, 226, 238, 252, a, al);
                WorldFx.polyline(buf, pose, pts, null, lw * 0.34F, 255, 255, 255, Math.round(a * 0.65F), al);
                if (ext > 0.45F) {
                    Vector3f branchBase = pts[3];
                    float ba = angles[i] + forkAngles[i];
                    Vector3f bDir = new Vector3f(right).mul((float) Math.cos(ba)).add(new Vector3f(up).mul((float) Math.sin(ba)));
                    Vector3f[] bPts = {branchBase, new Vector3f(branchBase).fma(len * 0.22F, bDir), new Vector3f(branchBase).fma(len * 0.40F, bDir)};
                    WorldFx.polyline(buf, pose, bPts, null, lw * 0.62F, 215, 232, 248, Math.round(a * 0.72F), new float[]{0.85F, 0.55F, 0.0F});
                }
            }
        }
        private void renderPurple(BufferBuilder buf, Matrix4f pose, Vector3f center, Vector3f right, Vector3f up, float scale, float time) {
            float ext = smoothstep(0.0F, 0.11F, t);
            float rebound = smoothstep(0.09F, 0.26F, t);
            float fade = 1.0F - smoothstep(0.38F, 0.60F, t);
            float env = smoothstep(0.0F, 0.04F, t) * fade;
            if (env <= 0.01F) return;

            float baseLen = 0.56F * 1.15F * scale;
            float lw = 0.040F * (0.72F + 0.35F * scale);
            for (int i = 0; i < angles.length; i++) {
                float dx = (float) Math.cos(angles[i]), dy = (float) Math.sin(angles[i]);
                Vector3f dir = new Vector3f(right).mul(dx).add(new Vector3f(up).mul(dy));
                Vector3f perp = new Vector3f(right).mul(-dy).add(new Vector3f(up).mul(dx));
                float outLen = baseLen * lengths[i] * 0.58F * ext;
                Vector3f elbow = new Vector3f(center).fma(outLen, dir).fma(bends[i] * scale * 0.35F, perp);
                Vector3f mid = new Vector3f(center).lerp(elbow, 0.52F)
                        .fma((float) Math.sin(time * 28.0 + i * 3.1) * 0.055F * scale, perp);
                Vector3f[] stem = {new Vector3f(center), mid, elbow};
                int a = Math.round(230 * env);
                WorldFx.polyline(buf, pose, stem, null, lw, 168, 117, 245, a, new float[]{0.92F, 1.0F, 0.90F});
                WorldFx.polyline(buf, pose, stem, null, lw * 0.36F, 222, 197, 255, Math.round(a * 0.85F), new float[]{0.85F, 1.0F, 0.85F});

                if (rebound > 0.02F) {
                    float backLen = baseLen * lengths[i] * 0.48F * rebound;
                    for (int side = -1; side <= 1; side += 2) {
                        float rAng = angles[i] + (float) Math.PI + side * (0.72F + 0.22F * Math.abs(bends[i]));
                        Vector3f rDir = new Vector3f(right).mul((float) Math.cos(rAng)).add(new Vector3f(up).mul((float) Math.sin(rAng)));
                        Vector3f rMid = new Vector3f(elbow).fma(backLen * 0.52F, rDir)
                                .fma(side * 0.045F * scale * (float) Math.cos(time * 26.0 + i), perp);
                        Vector3f rEnd = new Vector3f(elbow).fma(backLen, rDir);
                        Vector3f[] fork = {elbow, rMid, rEnd};
                        WorldFx.polyline(buf, pose, fork, null, lw * 0.74F, 168, 117, 245, Math.round(a * 0.90F), new float[]{0.92F, 0.68F, 0.0F});
                        WorldFx.polyline(buf, pose, fork, null, lw * 0.28F, 222, 197, 255, Math.round(a * 0.78F), new float[]{0.85F, 0.55F, 0.0F});
                    }
                }
            }
        }

        private void renderGold(BufferBuilder buf, Matrix4f pose, Vector3f center, Vector3f right, Vector3f up, float scale, float time) {
            float size = scale * (0.90F + Math.max(0.25F, gold) * 0.40F);
            if (t < 0.11F) {
                float u = clamp01(t / 0.09F);
                float rIn = size * (0.42F - 0.26F * u);
                WorldFx.ring(buf, pose, center, right, up, rIn, 0.042F * size, 255, 192, 24, Math.round(220 * (1.0F - u * 0.4F)), 32);
            }
            if (t >= 0.06F && t < 0.46F) {
                float shoot = smoothstep(0.06F, 0.17F, t);
                float fade = 1.0F - smoothstep(0.20F, 0.46F, t);
                float blade = size * (0.30F + 2.25F * shoot);
                Vector3f[] line = {new Vector3f(center).fma(-blade, right), center, new Vector3f(center).fma(blade, right)};
                WorldFx.polyline(buf, pose, line, null, 0.092F * size, 255, 168, 12, Math.round(248 * shoot * fade), new float[]{0F, 1F, 0F});
                WorldFx.polyline(buf, pose, line, null, 0.032F * size, 255, 242, 185, Math.round(215 * shoot * fade), new float[]{0F, 1F, 0F});
            }
            for (int layer = 0; layer < 2; layer++) {
                float start = 0.14F + layer * 0.07F;
                float dur = 0.68F - layer * 0.08F;
                if (t < start || t > start + dur) continue;
                float u = clamp01((t - start) / dur);
                float ease = 1.0F - (1.0F - u) * (1.0F - u) * (1.0F - u);
                float fade = 1.0F - smoothstep(0.52F, 1.0F, u);
                float radius = size * (0.24F + ease * (1.12F - layer * 0.24F));
                Vector3f[] corners = {
                        new Vector3f(center).fma(radius, up), new Vector3f(center).fma(radius, right),
                        new Vector3f(center).fma(-radius, up), new Vector3f(center).fma(-radius, right)
                };
                int a = Math.round(240 * fade * (layer == 0 ? 1.0F : 0.80F));
                for (int i = 0; i < 4; i++) {
                    WorldFx.segment(buf, pose, corners[i], corners[(i + 1) & 3],
                            size * (0.062F - 0.020F * layer) * (0.55F + 0.45F * fade),
                            255, 165 + 45 * layer, 14, a);
                }
            }
            if (t >= 0.20F && t < 0.85F) {
                float u = clamp01((t - 0.20F) / 0.65F);
                float ease = 1.0F - (1.0F - u) * (1.0F - u);
                float env = smoothstep(0.0F, 0.12F, u) * (1.0F - smoothstep(0.42F, 1.0F, u));
                WorldFx.ring(buf, pose, center, right, up, (0.28F + ease * 0.92F) * size,
                        size * (0.052F - 0.032F * u), 255, 184, 24, Math.round(215 * env), 44);
                for (int sector = 0; sector < 4; sector++) {
                    float sweep = 1.18F * (1.0F - smoothstep(0.35F, 0.96F, u));
                    if (sweep > 0.03F) {
                        WorldFx.arc(buf, pose, center, right, up, size * (0.34F + 0.88F * ease),
                                sector * 1.570796F + 0.58F * ease, sweep, 0.044F * size, 0xFFB818, Math.round(220 * env), 12);
                    }
                }
                float arcLen = 0.88F * scale * ease;
                float lw = 0.056F * (0.72F + 0.35F * scale);
                for (int i = 0; i < angles.length; i++) {
                    float dx = (float) Math.cos(angles[i]), dy = (float) Math.sin(angles[i]);
                    Vector3f dir = new Vector3f(right).mul(dx).add(new Vector3f(up).mul(dy));
                    Vector3f perp = new Vector3f(right).mul(-dy).add(new Vector3f(up).mul(dx));
                    int segs = 6;
                    Vector3f[] pts = new Vector3f[segs];
                    float[] al = new float[segs];
                    for (int s = 0; s < segs; s++) {
                        float q = (float) s / (segs - 1);
                        float jag = (float) Math.sin(q * 11.0 + i * 2.5 + time * 19.0) * 0.11F * scale * (float) Math.sin(Math.PI * q);
                        pts[s] = new Vector3f(center).fma(arcLen * lengths[i] * q, dir).fma(jag + bends[i] * scale * q * q, perp);
                        al[s] = (1.0F - q * 0.68F);
                    }
                    int a = Math.round(215 * env);
                    WorldFx.polyline(buf, pose, pts, null, lw, 255, 174, 16, a, al);
                    WorldFx.polyline(buf, pose, pts, null, lw * 0.28F, 255, 240, 140, Math.round(a * 0.65F), al);
                }
            }
        }
        private void renderRedBreak(BufferBuilder buf, Matrix4f pose, Vector3f center, Vector3f right, Vector3f up, float scale, float time) {
            if (t < 0.12F) {
                float u = clamp01(t / 0.10F);
                float rIn = scale * (0.58F - 0.34F * u * u);
                WorldFx.ring(buf, pose, center, right, up, rIn, 0.048F * scale, 255, 28, 48, Math.round(220 * (0.4F + 0.6F * u)), 36);
            }

            if (t >= 0.095F && t < 0.72F) {
                float u = clamp01((t - 0.095F) / 0.625F);
                float ringEase = 1.0F - (float) Math.pow(1.0F - u, 3.0);
                float ringAlpha = smoothstep(0.0F, 0.08F, u) * (1.0F - smoothstep(0.28F, 1.0F, u));
                WorldFx.ring(buf, pose, center, right, up, (0.24F + ringEase * 1.18F) * scale,
                        scale * (0.078F - 0.052F * u), 255, 30, 50, Math.round(245 * ringAlpha), 48);
                if (t < 0.28F) {
                    float m = smoothstep(0.10F, 0.24F, t);
                    float misAlpha = 1.0F - smoothstep(0.20F, 0.28F, t);
                    float rad = scale * (0.34F + 0.16F * m);
                    float off = scale * 0.065F * m;
                    Vector3f cOff = new Vector3f(center).fma(off, right).fma(-off * 0.6F, up);
                    Vector3f[] cr = {
                            new Vector3f(cOff).fma(rad, up), new Vector3f(cOff).fma(rad, right),
                            new Vector3f(cOff).fma(-rad, up), new Vector3f(cOff).fma(-rad, right)
                    };
                    for (int i = 0; i < 4; i++) {
                        WorldFx.segment(buf, pose, cr[i], cr[(i + 1) & 3], 0.038F * scale, 255, 58, 72, Math.round(210 * misAlpha));
                    }
                }
            }

            if (t >= 0.20F) {
                float ejectU = clamp01((t - 0.20F) / 0.40F);
                float ejectDist = 0.26F + (1.0F - (float) Math.pow(1.0F - ejectU, 3.0)) * 0.94F;
                float hoverDrift = t > 0.60F ? Math.min(0.12F, (t - 0.60F) * 0.18F) : 0.0F;
                float dissolve = 1.0F - smoothstep(0.85F, 1.25F, t);
                float shardAlpha = smoothstep(0.20F, 0.25F, t) * dissolve;

                float tremorAmp = (t >= 0.56F && t <= 0.90F) ? 0.022F * scale * (1.0F - smoothstep(0.75F, 0.90F, t)) : 0.0F;
                Vector3f[] shardTips = new Vector3f[4];
                float arm = (0.21F - 0.06F * (1.0F - dissolve)) * scale;
                float shardW = (0.068F - 0.026F * (1.0F - dissolve)) * scale;

                for (int i = 0; i < 4; i++) {
                    Vector3f axis = (i % 2 == 0) ? right : up;
                    Vector3f lateral = (i % 2 == 0) ? up : right;
                    float sign = i < 2 ? 1.0F : -1.0F;
                    float micro = tremorAmp * (float) Math.sin(time * 44.0 + i * 1.9);
                    Vector3f tip = new Vector3f(center)
                            .fma(sign * (ejectDist + hoverDrift) * scale + micro, axis)
                            .fma(micro * 0.6F, lateral);
                    shardTips[i] = tip;
                    Vector3f back = new Vector3f(tip).fma(-sign * arm, axis);
                    Vector3f[] chevron = {
                            new Vector3f(back).fma(-arm, lateral),
                            tip,
                            new Vector3f(back).fma(arm, lateral)
                    };
                    int sa = Math.round(250 * shardAlpha);
                    WorldFx.polyline(buf, pose, chevron, null, shardW, 255, 32, 48, sa, new float[]{0.35F, 1.0F, 0.35F});
                    WorldFx.polyline(buf, pose, chevron, null, shardW * 0.34F, 255, 212, 220, Math.round(sa * 0.78F), new float[]{0.25F, 1.0F, 0.25F});
                }

                if (t >= 0.23F && t < 0.66F) {
                    float tendrilA = smoothstep(0.23F, 0.30F, t) * (1.0F - smoothstep(0.48F, 0.66F, t));
                    if (tendrilA > 0.02F) {
                        for (int e = 0; e < 4; e++) {
                            Vector3f pA = shardTips[e];
                            Vector3f pB = shardTips[(e + 1) & 3];
                            Vector3f mid = new Vector3f(pA).lerp(pB, 0.5F);
                            Vector3f inward = new Vector3f(center).sub(mid).mul(0.18F + 0.08F * (float) Math.sin(time * 32.0 + e * 2.1));
                            Vector3f[] strand = {pA, new Vector3f(mid).add(inward), pB};
                            WorldFx.polyline(buf, pose, strand, null, 0.022F * scale, 255, 48, 68,
                                    Math.round(195 * tendrilA), new float[]{0.25F, 1.0F, 0.25F});
                        }
                    }
                }

                float arcBirth = smoothstep(0.21F, 0.32F, t);
                float arcRetract = 1.0F - smoothstep(0.85F, 1.25F, t);
                float arcLenScale = arcBirth * arcRetract;
                float arcAlpha = smoothstep(0.21F, 0.26F, t) * (1.0F - smoothstep(0.95F, 1.25F, t));
                if (arcLenScale > 0.02F && arcAlpha > 0.02F) {
                    float baseLen = 1.22F * scale * (0.85F + 0.18F * power) * arcLenScale;
                    float lw = 0.056F * (0.72F + 0.36F * scale);
                    for (int i = 0; i < angles.length; i++) {
                        float dx = (float) Math.cos(angles[i]), dy = (float) Math.sin(angles[i]);
                        Vector3f dir = new Vector3f(right).mul(dx).add(new Vector3f(up).mul(dy));
                        Vector3f perp = new Vector3f(right).mul(-dy).add(new Vector3f(up).mul(dx));
                        int segs = 7;
                        Vector3f[] pts = new Vector3f[segs];
                        float[] al = new float[segs];
                        for (int s = 0; s < segs; s++) {
                            float q = (float) s / (segs - 1);
                            float jag = (float) Math.sin(q * 13.0 + i * 2.4 + time * 24.0) * 0.14F * scale * (float) Math.sin(Math.PI * q);
                            pts[s] = new Vector3f(center).fma(baseLen * lengths[i] * q, dir).fma(jag + bends[i] * scale * q * q, perp);
                            al[s] = (1.0F - q * 0.62F);
                        }
                        int a = Math.round(240 * arcAlpha);
                        WorldFx.polyline(buf, pose, pts, null, lw, 255, 28, 48, a, al);
                        WorldFx.polyline(buf, pose, pts, null, lw * 0.28F, 255, 218, 224, Math.round(a * 0.72F), al);
                    }
                }
            }
        }

        private void renderVital(BufferBuilder buf, Matrix4f pose, Vector3f center, Vector3f right, Vector3f up, float scale, float time) {
            float u = clamp01(t / duration());
            float env = smoothstep(0.0F, 0.08F, u) * (1.0F - smoothstep(0.32F, 1.0F, u));
            float reach = 1.0F - (1.0F - Math.min(1.0F, u * 1.9F)) * (1.0F - Math.min(1.0F, u * 1.9F));
            float spanL = 1.38F * scale * reach;
            Vector3f dir = new Vector3f(right).mul(0.84F).add(new Vector3f(up).mul(0.54F));
            Vector3f[] pts = {new Vector3f(center).fma(-spanL, dir), center, new Vector3f(center).fma(spanL, dir)};
            WorldFx.polyline(buf, pose, pts, null, 0.044F * (0.75F + 0.35F * scale), 255, 62, 82, Math.round(240 * env), new float[]{0F, 1F, 0F});
        }

        private void renderStunnedResidual(BufferBuilder buf, Matrix4f pose, Vector3f center, Vector3f right, Vector3f up, float scale, float time) {
            float u = clamp01(t / duration());
            float env = smoothstep(0.0F, 0.12F, u) * (1.0F - smoothstep(0.35F, 1.0F, u));
            float reach = 1.0F - (1.0F - u) * (1.0F - u);
            float lw = 0.022F * (0.72F + 0.34F * scale);
            for (int i = 0; i < angles.length; i++) {
                float dx = (float) Math.cos(angles[i]), dy = (float) Math.sin(angles[i]);
                Vector3f dir = new Vector3f(right).mul(dx).add(new Vector3f(up).mul(dy));
                Vector3f perp = new Vector3f(right).mul(-dy).add(new Vector3f(up).mul(dx));
                float len = 0.36F * scale * lengths[i] * reach;
                Vector3f[] pts = {
                        new Vector3f(center),
                        new Vector3f(center).fma(len * 0.5F, dir).fma(0.04F * scale * (float) Math.sin(time * 22.0 + i), perp),
                        new Vector3f(center).fma(len, dir)
                };
                WorldFx.polyline(buf, pose, pts, null, lw, 168, 22, 38, Math.round(135 * env), new float[]{0.8F, 0.7F, 0.0F});
            }
        }
    }
    /** 终末地 A：破定红态 / 时停蓝态同构表面 2~3 道纤细高压细电。 */
    private static final class OverloadArcBurst extends BodyFollowBurst {
        private final float bodyScale;
        private final boolean blue;
        private final float angA, angB;
        private final float yA, yB;
        private final float phase;

        OverloadArcBurst(LivingEntity target, float bodyScale, boolean blue) {
            super(target);
            this.bodyScale = bodyScale;
            this.blue = blue;
            this.angA = RNG.nextFloat() * 6.28318F;
            this.angB = angA + (RNG.nextBoolean() ? 1F : -1F) * (1.2F + RNG.nextFloat() * 1.4F);
            this.yA = 0.14F + RNG.nextFloat() * 0.35F;
            this.yB = 0.52F + RNG.nextFloat() * 0.38F;
            this.phase = RNG.nextFloat() * 10.0F;
        }

        @Override
        protected float duration() {
            return 0.22F;
        }

        @Override
        public void render(Matrix4f pose, Vec3 camera, float time) {
            float u = Math.min(1.0F, t / duration());
            if (u >= 1.0F || pos == null) return;
            float env = (float) Math.sin(Math.PI * u);
            float cx = (float) (pos.x - camera.x);
            float baseY = (float) (pos.y - height * 0.50 - camera.y);
            float cz = (float) (pos.z - camera.z);
            float rad = Math.max(0.36F, width * 0.62F) + 0.08F * bodyScale;

            WorldFx.Params p = WorldFx.params();
            p.time = time;
            p.pulseSpeed = 4.2F;
            p.pulseSharp = 0.06F;
            p.edgeSoft = 1.25F;
            p.coreBoost = 1.35F;
            p.flicker = 0.55F;
            p.grow = 1.0F;
            p.taper = 0.0F;
            p.alpha = env;

            BufferBuilder buf = WorldFx.begin(p);
            int segs = 7;
            Vector3f[] pts = new Vector3f[segs];
            float[] alphas = new float[segs];
            for (int i = 0; i < segs; i++) {
                float q = (float) i / (segs - 1);
                float ang = angA + (angB - angA) * q;
                float jag = (float) Math.sin(q * 15.0 + phase + time * 30.0) * 0.09F * bodyScale * (float) Math.sin(Math.PI * q);
                float r = rad + jag;
                float y = baseY + height * (yA + (yB - yA) * q) + jag * 0.5F;
                pts[i] = new Vector3f(cx + (float) Math.cos(ang) * r, y, cz + (float) Math.sin(ang) * r);
                alphas[i] = (float) Math.sin(Math.PI * q);
            }
            float hw = 0.017F * (0.75F + 0.35F * bodyScale);
            if (blue) {
                WorldFx.polyline(buf, pose, pts, null, hw, 38, 168, 255, Math.round(230 * env), alphas);
                WorldFx.polyline(buf, pose, pts, null, hw * 0.40F, 224, 248, 255, Math.round(210 * env), alphas);
            } else {
                WorldFx.polyline(buf, pose, pts, null, hw, 255, 42, 62, Math.round(230 * env), alphas);
                WorldFx.polyline(buf, pose, pts, null, hw * 0.40F, 255, 224, 228, Math.round(210 * env), alphas);
            }
            WorldFx.flush(buf);
        }
    }

    /** 时间定格入场爆发：与破定红态 {@code renderRedBreak} 1:1 同结构的冰蓝镜像版。 */
    private static final class TimeFreezeLockBurst extends BodyFollowBurst {
        private final float[] angles;
        private final float[] lengths;
        private final float[] bends;

        TimeFreezeLockBurst(LivingEntity target) {
            super(target);
            Random r = new Random(RNG.nextLong());
            int count = 5 + r.nextInt(3);
            angles = new float[count];
            lengths = new float[count];
            bends = new float[count];
            float baseOff = r.nextFloat() * 6.28318F;
            for (int i = 0; i < count; i++) {
                angles[i] = baseOff + (float) (Math.PI * 2.0 * i / count + (r.nextFloat() - 0.5F) * 0.48F);
                lengths[i] = 0.78F + r.nextFloat() * 0.44F;
                bends[i] = (r.nextFloat() - 0.5F) * 0.32F;
            }
        }

        @Override
        protected float duration() {
            return 1.25F;
        }

        @Override
        public void render(Matrix4f pose, Vec3 camera, float time) {
            if (t >= duration()) return;
            Vector3f center = centerOf(camera);
            if (center == null) return;
            Vector3f[] axes = facingAxes(center);
            if (axes == null) return;
            Vector3f right = axes[0], up = axes[1];
            float scale = Math.max(0.62F, bodyScale());

            WorldFx.Params p = WorldFx.params();
            p.time = time;
            p.pulseSpeed = 3.6F;
            p.pulseSharp = 0.07F;
            p.edgeSoft = 1.32F;
            p.coreBoost = 1.35F;
            p.flicker = 0.38F;
            p.grow = 1.0F;
            p.taper = 0.0F;
            p.alpha = 1.0F;

            BufferBuilder buf = WorldFx.begin(p);
            moveToSurface(center);

            if (t < 0.12F) {
                float u = clamp01(t / 0.10F);
                float rIn = scale * (0.58F - 0.34F * u * u);
                WorldFx.ring(buf, pose, center, right, up, rIn, 0.048F * scale, 40, 178, 255, Math.round(220 * (0.4F + 0.6F * u)), 36);
            }

            if (t >= 0.095F && t < 0.72F) {
                float u = clamp01((t - 0.095F) / 0.625F);
                float ringEase = 1.0F - (float) Math.pow(1.0F - u, 3.0);
                float ringAlpha = smoothstep(0.0F, 0.08F, u) * (1.0F - smoothstep(0.28F, 1.0F, u));
                WorldFx.ring(buf, pose, center, right, up, (0.24F + ringEase * 1.18F) * scale,
                        scale * (0.078F - 0.052F * u), 42, 182, 255, Math.round(245 * ringAlpha), 48);
                if (t < 0.28F) {
                    float m = smoothstep(0.10F, 0.24F, t);
                    float misAlpha = 1.0F - smoothstep(0.20F, 0.28F, t);
                    float rad = scale * (0.34F + 0.16F * m);
                    float off = scale * 0.065F * m;
                    Vector3f cOff = new Vector3f(center).fma(off, right).fma(-off * 0.6F, up);
                    Vector3f[] cr = {
                            new Vector3f(cOff).fma(rad, up), new Vector3f(cOff).fma(rad, right),
                            new Vector3f(cOff).fma(-rad, up), new Vector3f(cOff).fma(-rad, right)
                    };
                    for (int i = 0; i < 4; i++) {
                        WorldFx.segment(buf, pose, cr[i], cr[(i + 1) & 3], 0.038F * scale, 82, 206, 255, Math.round(210 * misAlpha));
                    }
                }
            }

            if (t >= 0.20F) {
                float ejectU = clamp01((t - 0.20F) / 0.40F);
                float ejectDist = 0.26F + (1.0F - (float) Math.pow(1.0F - ejectU, 3.0)) * 0.94F;
                float hoverDrift = t > 0.60F ? Math.min(0.12F, (t - 0.60F) * 0.18F) : 0.0F;
                float dissolve = 1.0F - smoothstep(0.85F, 1.25F, t);
                float shardAlpha = smoothstep(0.20F, 0.25F, t) * dissolve;

                float tremorAmp = (t >= 0.56F && t <= 0.90F) ? 0.022F * scale * (1.0F - smoothstep(0.75F, 0.90F, t)) : 0.0F;
                Vector3f[] shardTips = new Vector3f[4];
                float arm = (0.21F - 0.06F * (1.0F - dissolve)) * scale;
                float shardW = (0.068F - 0.026F * (1.0F - dissolve)) * scale;

                for (int i = 0; i < 4; i++) {
                    Vector3f axis = (i % 2 == 0) ? right : up;
                    Vector3f lateral = (i % 2 == 0) ? up : right;
                    float sign = i < 2 ? 1.0F : -1.0F;
                    float micro = tremorAmp * (float) Math.sin(time * 44.0 + i * 1.9);
                    Vector3f tip = new Vector3f(center)
                            .fma(sign * (ejectDist + hoverDrift) * scale + micro, axis)
                            .fma(micro * 0.6F, lateral);
                    shardTips[i] = tip;
                    Vector3f back = new Vector3f(tip).fma(-sign * arm, axis);
                    Vector3f[] chevron = {
                            new Vector3f(back).fma(-arm, lateral),
                            tip,
                            new Vector3f(back).fma(arm, lateral)
                    };
                    int sa = Math.round(250 * shardAlpha);
                    WorldFx.polyline(buf, pose, chevron, null, shardW, 34, 168, 255, sa, new float[]{0.35F, 1.0F, 0.35F});
                    WorldFx.polyline(buf, pose, chevron, null, shardW * 0.34F, 218, 246, 255, Math.round(sa * 0.78F), new float[]{0.25F, 1.0F, 0.25F});
                }

                if (t >= 0.23F && t < 0.66F) {
                    float tendrilA = smoothstep(0.23F, 0.30F, t) * (1.0F - smoothstep(0.48F, 0.66F, t));
                    if (tendrilA > 0.02F) {
                        for (int e = 0; e < 4; e++) {
                            Vector3f pA = shardTips[e];
                            Vector3f pB = shardTips[(e + 1) & 3];
                            Vector3f mid = new Vector3f(pA).lerp(pB, 0.5F);
                            Vector3f inward = new Vector3f(center).sub(mid).mul(0.18F + 0.08F * (float) Math.sin(time * 32.0 + e * 2.1));
                            Vector3f[] strand = {pA, new Vector3f(mid).add(inward), pB};
                            WorldFx.polyline(buf, pose, strand, null, 0.022F * scale, 64, 196, 255,
                                    Math.round(195 * tendrilA), new float[]{0.25F, 1.0F, 0.25F});
                        }
                    }
                }

                float arcBirth = smoothstep(0.21F, 0.32F, t);
                float arcRetract = 1.0F - smoothstep(0.85F, 1.25F, t);
                float arcLenScale = arcBirth * arcRetract;
                float arcAlpha = smoothstep(0.21F, 0.26F, t) * (1.0F - smoothstep(0.95F, 1.25F, t));
                if (arcLenScale > 0.02F && arcAlpha > 0.02F) {
                    float baseLen = 1.22F * scale * arcLenScale;
                    float lw = 0.056F * (0.72F + 0.36F * scale);
                    for (int i = 0; i < angles.length; i++) {
                        float dx = (float) Math.cos(angles[i]), dy = (float) Math.sin(angles[i]);
                        Vector3f dir = new Vector3f(right).mul(dx).add(new Vector3f(up).mul(dy));
                        Vector3f perp = new Vector3f(right).mul(-dy).add(new Vector3f(up).mul(dx));
                        int segs = 7;
                        Vector3f[] pts = new Vector3f[segs];
                        float[] al = new float[segs];
                        for (int s = 0; s < segs; s++) {
                            float q = (float) s / (segs - 1);
                            float jag = (float) Math.sin(q * 13.0 + i * 2.4 + time * 24.0) * 0.14F * scale * (float) Math.sin(Math.PI * q);
                            pts[s] = new Vector3f(center).fma(baseLen * lengths[i] * q, dir).fma(jag + bends[i] * scale * q * q, perp);
                            al[s] = (1.0F - q * 0.62F);
                        }
                        int a = Math.round(240 * arcAlpha);
                        WorldFx.polyline(buf, pose, pts, null, lw, 38, 174, 255, a, al);
                        WorldFx.polyline(buf, pose, pts, null, lw * 0.28F, 224, 248, 255, Math.round(a * 0.72F), al);
                    }
                }
            }

            WorldFx.flush(buf);
        }
    }

    // =====================================================================
    //  Stage 2A: 3A 元素活性命中三拍爆发（瞬爆星芒 + 专属元素斩痕/冲击/裂隙 + 切向 GPU 微粒）
    // =====================================================================

    private static final class ElementHitSplashBurst extends BodyFollowBurst {
        private final int elementId;
        private final ElementHitComboPlanner.Plan plan;
        private boolean accelerated;
        private boolean sparksSpawned;

        ElementHitSplashBurst(LivingEntity target, int elementId, int rgb) {
            super(target);
            this.elementId = elementId;
            this.plan = (elementId == 4) ? null : ElementHitComboPlanner.next(target.getId(), elementId, RNG);
        }

        void accelerateFade() {
            this.accelerated = true;
        }

        @Override
        public boolean update(float dt) {
            return super.update(accelerated ? dt * 2.3F : dt);
        }

        @Override
        protected float duration() {
            if (elementId == 4 || plan == null) return 0.52F;
            return plan.durationSec;
        }

        @Override
        public void render(Matrix4f pose, Vec3 camera, float time) {
            float life = duration();
            float u = Math.min(1.0F, t / life);
            if (u >= 1.0F) return;
            Vector3f center = centerOf(camera);
            if (center == null) return;
            Vector3f[] axes = facingAxes(center);
            if (axes == null) return;
            Vector3f right = axes[0], up = axes[1];
            Vector3f forward = new Vector3f(center).normalize();
            float scale = bodyScale();
            float alphaMul = accelerated ? 0.72F : 1.0F;
            float ease = 1.0F - (1.0F - u) * (1.0F - u) * (1.0F - u);

            Vector3f bodyCenter = new Vector3f(center);
            moveToSurface(center);

            // 弱点透镜：战术光学极坐标锁定准星 + 青白微粒
            if (elementId == 4 || plan == null) {
                if (!sparksSpawned) {
                    sparksSpawned = true;
                    Vec3 worldHit = new Vec3(camera.x + center.x, camera.y + center.y, camera.z + center.z);
                    ElementGpuParticles.spawnHitSplash(worldHit, right, up, 4, scale);
                }
                BufferBuilder lockBuf = ElementVfxShaders.beginSigil(time, u, ElementVfxShaders.SIGIL_WEAKNESS_LOCK, 1.08F);
                float rad = 0.78F * scale;
                ElementVfxShaders.emitSigilQuad(lockBuf, pose, center, right, up, rad, rad, 72, 224, 244, Math.round(245 * alphaMul));
                ElementVfxShaders.flushSigil(lockBuf);
                return;
            }

            Vector3f baseCenter = (plan.compIndex == ElementHitComboPlanner.COMP_WRAP) ? bodyCenter : center;
            Vector3f hitCenter = new Vector3f(baseCenter)
                    .fma(plan.zoneXOffset * width, right)
                    .fma(plan.zoneYOffset * height, up);

            int[] cols = elementPalette(elementId);
            int r1 = cols[0], g1 = cols[1], b1 = cols[2];

            // 第 3 拍切向 GPU 微粒：首帧沿实际斩击方向喷射
            if (!sparksSpawned) {
                sparksSpawned = true;
                float cosA = (float) Math.cos(plan.angleRad);
                float sinA = (float) Math.sin(plan.angleRad);
                Vector3f slashDir = new Vector3f(right).mul(cosA).fma(sinA, up);
                Vector3f slashPerp = new Vector3f(right).mul(-sinA).fma(cosA, up);
                Vec3 worldHit = new Vec3(camera.x + hitCenter.x, camera.y + hitCenter.y, camera.z + hitCenter.z);
                ElementGpuParticles.spawnHitSplash(worldHit, slashDir, slashPerp, elementId, scale);
            }

            // 第 1 拍 (0..0.11s): 压黑暗晕 + 锐利十字星芒瞬爆锚点
            if (t < 0.115F) {
                float starU = clamp01(t / 0.115F);
                float cosS = (float) Math.cos(plan.angleRad);
                float sinS = (float) Math.sin(plan.angleRad);
                Vector3f sU = new Vector3f(right).mul(cosS).fma(sinS, up);
                Vector3f sV = new Vector3f(right).mul(-sinS).fma(cosS, up);
                float starR = (0.58F + 0.30F * starU) * scale;
                BufferBuilder starBuf = ElementVfxShaders.beginSigil(time, starU, ElementVfxShaders.SIGIL_HIT_STAR, 1.15F);
                ElementVfxShaders.emitSigilQuad(starBuf, pose, hitCenter, sU, sV, starR, starR, r1, g1, b1, Math.round(250 * alphaMul));
                ElementVfxShaders.flushSigil(starBuf);
            }

            // 第 2 拍 A: 元素专属极坐标冲击波 / 岩晶裂震 / 纯黑空间裂隙
            int sigilMode = switch (elementId) {
                case 0 -> ElementVfxShaders.SIGIL_FIRE_RING;
                case 1 -> ElementVfxShaders.SIGIL_WATER_RING;
                case 2 -> ElementVfxShaders.SIGIL_EARTH_FRACTURE;
                default -> ElementVfxShaders.SIGIL_ENDER_RIFT;
            };
            BufferBuilder sigBuf = ElementVfxShaders.beginSigil(time, u, sigilMode, 1.12F);
            if (elementId == 3) {
                // 末影：沿斩击角倾斜撕开的纯黑梭形空间裂隙
                float riftAng = plan.angleRad + (float) (Math.PI * 0.5);
                float cR = (float) Math.cos(riftAng), sR = (float) Math.sin(riftAng);
                Vector3f rU = new Vector3f(right).mul(cR).fma(sR, up);
                Vector3f rV = new Vector3f(right).mul(-sR).fma(cR, up);
                float riftW = 0.52F * scale;
                float riftH = (0.86F + 0.34F * ease) * scale;
                ElementVfxShaders.emitSigilQuad(sigBuf, pose, hitCenter, rU, rV, riftW, riftH, r1, g1, b1, Math.round(248 * alphaMul));
            } else {
                float ringRad = (0.72F + 0.52F * ease) * scale;
                ElementVfxShaders.emitSigilQuad(sigBuf, pose, hitCenter, right, up, ringRad, ringRad, r1, g1, b1, Math.round(238 * alphaMul));
            }
            ElementVfxShaders.flushSigil(sigBuf);

            // 第 2 拍 B: 元素专属新月斩痕 / 流体水刃 / 岩晶劈斩 / 虚空裂弧（element_aura Mode 4..7）
            int slashMode = ElementVfxShaders.SLASH_FIRE + elementId;
            float slashRad = (0.58F + 0.54F * ease) * scale;
            float bladeThick = (elementId == 0 ? 0.34F : elementId == 2 ? 0.32F : 0.30F) * (0.76F + 0.36F * scale);
            int slashAlpha = Math.round(248.0F * alphaMul);

            switch (plan.compIndex) {
                case ElementHitComboPlanner.COMP_ARC -> {
                    BufferBuilder slBuf = ElementVfxShaders.beginAura(time, u, alphaMul);
                    drawCrescentSlash(slBuf, pose, hitCenter, right, up, slashRad * 1.06F, bladeThick * 1.12F,
                            plan.angleRad, plan.curveSign, r1, g1, b1, slashAlpha, slashMode, u);
                    ElementVfxShaders.flushAura(slBuf);
                }
                case ElementHitComboPlanner.COMP_CROSS -> {
                    float u1 = clamp01(u * 1.16F);
                    BufferBuilder sl1 = ElementVfxShaders.beginAura(time, u1, alphaMul);
                    drawCrescentSlash(sl1, pose, hitCenter, right, up, slashRad * 1.02F, bladeThick * 1.04F,
                            plan.angleRad, plan.curveSign, r1, g1, b1, slashAlpha, slashMode, u1);
                    ElementVfxShaders.flushAura(sl1);
                    if (u > 0.14F) {
                        float u2 = clamp01((u - 0.14F) / 0.86F);
                        float ease2 = 1.0F - (1.0F - u2) * (1.0F - u2) * (1.0F - u2);
                        float rad2 = (0.54F + 0.52F * ease2) * scale;
                        BufferBuilder sl2 = ElementVfxShaders.beginAura(time, u2, alphaMul);
                        drawCrescentSlash(sl2, pose, hitCenter, right, up, rad2, bladeThick * 0.96F,
                                plan.secondaryAngleRad, -plan.curveSign, r1, g1, b1, slashAlpha, slashMode, u2);
                        ElementVfxShaders.flushAura(sl2);
                    }
                }
                case ElementHitComboPlanner.COMP_FLARE -> {
                    float cosA = (float) Math.cos(plan.angleRad), sinA = (float) Math.sin(plan.angleRad);
                    Vector3f burstDir = new Vector3f(right).mul(cosA).fma(sinA, up);
                    Vector3f burstPerp = new Vector3f(right).mul(-sinA).fma(cosA, up);
                    Vector3f origin = new Vector3f(hitCenter).fma(-0.22F * scale, burstDir);
                    BufferBuilder slBuf = ElementVfxShaders.beginAura(time, u, alphaMul);
                    for (int k = -1; k <= 1; k++) {
                        int segs = 12;
                        Vector3f[] innerPts = new Vector3f[segs];
                        Vector3f[] outerPts = new Vector3f[segs];
                        float spread = k * 0.34F;
                        float len = (0.86F + (k == 0 ? 0.28F : 0.0F)) * scale * (0.30F + 0.70F * ease);
                        float wLocal = bladeThick * (k == 0 ? 0.96F : 0.62F);
                        for (int s = 0; s < segs; s++) {
                            float q = (float) s / (segs - 1);
                            float curl = (float) Math.sin(q * Math.PI * 1.12) * (0.20F * plan.curveSign + spread * 0.36F) * scale;
                            Vector3f spine = new Vector3f(origin)
                                    .fma(len * q, burstDir)
                                    .fma(curl + spread * q * 0.52F * scale, burstPerp);
                            float profile = (float) Math.pow(Math.max(0.0, Math.sin(Math.PI * q)), 0.72);
                            float half = wLocal * profile * 0.5F;
                            innerPts[s] = new Vector3f(spine).fma(-half * plan.curveSign, burstPerp);
                            outerPts[s] = new Vector3f(spine).fma(half * plan.curveSign, burstPerp);
                        }
                        ElementVfxShaders.emitSlashBand(slBuf, pose, innerPts, outerPts, r1, g1, b1, slashAlpha, slashMode);
                    }
                    ElementVfxShaders.flushAura(slBuf);
                }
                default -> { // COMP_WRAP: 3D 环绕剥离新月刃弧
                    int segs = 18;
                    Vector3f[] innerPts = new Vector3f[segs];
                    Vector3f[] outerPts = new Vector3f[segs];
                    float cosA = (float) Math.cos(plan.angleRad * 0.35F), sinA = (float) Math.sin(plan.angleRad * 0.35F);
                    Vector3f wRight = new Vector3f(right).mul(cosA).fma(sinA, up);
                    Vector3f wUp = new Vector3f(right).mul(-sinA).fma(cosA, up);
                    float orbitR = Math.max(0.48F, width * 0.70F) + 0.28F * scale * ease;
                    for (int s = 0; s < segs; s++) {
                        float q = (float) s / (segs - 1);
                        float theta = (-1.18F + q * 2.58F + u * 0.45F) * plan.curveSign;
                        float peel = q > 0.66F ? (q - 0.66F) * 1.25F * scale : 0.0F;
                        float rOut = orbitR + peel;
                        float profile = (float) Math.pow(Math.max(0.0, Math.sin(Math.PI * q)), 0.72);
                        float wSpan = bladeThick * 0.92F * profile;
                        float sinT = (float) Math.sin(theta), cosT = (float) Math.cos(theta);
                        float ry = (q - 0.5F) * 0.46F * scale;
                        outerPts[s] = new Vector3f(hitCenter)
                                .fma(sinT * rOut, wRight)
                                .fma(ry + wSpan * 0.22F, wUp)
                                .fma(-cosT * rOut * 0.68F, forward);
                        innerPts[s] = new Vector3f(hitCenter)
                                .fma(sinT * Math.max(0.18F, rOut - wSpan), wRight)
                                .fma(ry - wSpan * 0.22F, wUp)
                                .fma(-cosT * Math.max(0.18F, rOut - wSpan) * 0.68F, forward);
                    }
                    BufferBuilder slBuf = ElementVfxShaders.beginAura(time, u, alphaMul);
                    ElementVfxShaders.emitSlashBand(slBuf, pose, innerPts, outerPts, r1, g1, b1, slashAlpha, slashMode);
                    ElementVfxShaders.flushAura(slBuf);
                }
            }
        }

        private static int[] elementPalette(int el) {
            return switch (el) {
                case 0 -> new int[]{255, 112, 24};
                case 1 -> new int[]{42, 204, 255};
                case 2 -> new int[]{236, 178, 56};
                default -> new int[]{172, 68, 255};
            };
        }

        private static void drawCrescentSlash(BufferBuilder buf, Matrix4f pose, Vector3f center,
                                              Vector3f right, Vector3f up, float rad, float thickness,
                                              float angleRad, float curveSign, int r, int g, int b,
                                              int alpha, int slashMode, float u) {
            float cosT = (float) Math.cos(angleRad), sinT = (float) Math.sin(angleRad);
            Vector3f aRight = new Vector3f(right).mul(cosT).fma(sinT, up);
            Vector3f aUp = new Vector3f(right).mul(-sinT).fma(cosT, up);
            int segs = 16;
            Vector3f[] innerPts = new Vector3f[segs];
            Vector3f[] outerPts = new Vector3f[segs];
            // 随进度略微向前推进弧角，增强挥斩切割速度感
            float sweepShift = u * 0.34F;
            for (int i = 0; i < segs; i++) {
                float q = (float) i / (segs - 1);
                float ang = (q - 0.5F) * 2.24F + sweepShift;
                float sx = (float) Math.sin(ang);
                float cy = (float) Math.cos(ang);
                Vector3f outPos = new Vector3f(center)
                        .fma(sx * rad, aRight)
                        .fma((cy - 0.48F) * rad * 0.62F * curveSign, aUp);
                // 两端针尖收束、中腹饱满的新月刀光轮廓
                float profile = (float) Math.pow(Math.max(0.0, Math.sin(Math.PI * q)), 0.70);
                float inset = thickness * profile;
                Vector3f radialIn = new Vector3f(aRight).mul(-sx * 0.72F).fma(-cy * 0.92F * curveSign, aUp);
                if (radialIn.lengthSquared() > 1.0E-5F) radialIn.normalize();
                outerPts[i] = outPos;
                innerPts[i] = new Vector3f(outPos).fma(inset, radialIn);
            }
            ElementVfxShaders.emitSlashBand(buf, pose, innerPts, outerPts, r, g, b, alpha, slashMode);
        }
    }
    // =====================================================================
    //  Stage 3: 光学玻璃滤镜螺旋 & 元素抑制玄银光圈掐灭
    // =====================================================================

    private static final class OpticalFilterBurst extends BodyFollowBurst {
        private final float cr, cg, cb;

        OpticalFilterBurst(Entity target, float r, float g, float b) {
            super(target);
            this.cr = clamp01(r);
            this.cg = clamp01(g);
            this.cb = clamp01(b);
        }

        @Override
        protected float duration() {
            return 0.92F;
        }

        @Override
        public void render(Matrix4f pose, Vec3 camera, float time) {
            float u = Math.min(1.0F, t / duration());
            if (u >= 1.0F) return;
            Vector3f center = centerOf(camera);
            if (center == null) return;
            float scale = self ? 0.65F : bodyScale();
            float env = smoothstep(0.0F, 0.14F, u) * (1.0F - smoothstep(0.58F, 1.0F, u));

            WorldFx.Params p = WorldFx.params();
            p.time = time;
            p.pulseSpeed = 1.4F;
            p.pulseSharp = 0.16F;
            p.edgeSoft = 1.75F;
            p.coreBoost = 1.10F;
            p.flicker = 0.08F;
            p.grow = 1.0F;
            p.taper = 0.0F;
            p.alpha = env;

            BufferBuilder buf = WorldFx.begin(p);
            int rCol = Math.round(115 + 140 * cr);
            int gCol = Math.round(120 + 135 * cg);
            int bCol = Math.round(128 + 127 * cb);
            float radBase = Math.max(0.45F, width * 0.72F) + 0.18F * scale;
            float hw = 0.044F * (0.72F + 0.36F * scale);

            for (int k = 0; k < 3; k++) {
                float local = clamp01((u - k * 0.10F) / 0.78F);
                if (local <= 0.0F || local >= 1.0F) continue;
                float strandEnv = (float) Math.sin(Math.PI * local);
                int segs = 18;
                Vector3f[] pts = new Vector3f[segs];
                float[] alphas = new float[segs];
                for (int i = 0; i < segs; i++) {
                    float q = (float) i / (segs - 1);
                    float ang = (float) (k * (Math.PI * 2.0 / 3.0) + local * 3.8 + q * 2.8);
                    float yOff = (-0.52F + q * 0.85F + local * 0.35F) * Math.max(1.2F, height * 0.88F);
                    float rMul = radBase * (1.06F - 0.16F * local + 0.08F * (float) Math.sin(Math.PI * q));
                    pts[i] = new Vector3f(center.x + (float) Math.cos(ang) * rMul,
                            center.y + yOff,
                            center.z + (float) Math.sin(ang) * rMul);
                    alphas[i] = (float) Math.sin(Math.PI * q);
                }
                WorldFx.polyline(buf, pose, pts, null, hw, rCol, gCol, bCol, Math.round(210 * strandEnv * env), alphas);
                // 珠光玻璃高光沿边
                WorldFx.polyline(buf, pose, pts, null, hw * 0.30F, 245, 250, 255, Math.round(180 * strandEnv * env), alphas);
            }

            WorldFx.flush(buf);
        }
    }

    private static final class ElementSuppressBurst extends BodyFollowBurst {
        private final float cr, cg, cb;

        ElementSuppressBurst(Entity target, float r, float g, float b) {
            super(target);
            this.cr = clamp01(r);
            this.cg = clamp01(g);
            this.cb = clamp01(b);
        }

        @Override
        protected float duration() {
            return 0.68F;
        }

        @Override
        public void render(Matrix4f pose, Vec3 camera, float time) {
            float u = Math.min(1.0F, t / duration());
            if (u >= 1.0F) return;
            Vector3f center = centerOf(camera);
            if (center == null) return;
            Vector3f[] axes = facingAxes(center);
            if (axes == null) return;
            Vector3f right = axes[0], up = axes[1];
            float scale = self ? 0.65F : bodyScale();
            float env = smoothstep(0.0F, 0.08F, u) * (1.0F - smoothstep(0.55F, 1.0F, u));
            moveToSurface(center);

            int rCol = Math.round(255.0F * cr);
            int gCol = Math.round(255.0F * cg);
            int bCol = Math.round(255.0F * cb);

            // 1. 极坐标秘仪镇压掐灭阵（玄银刻度锁环急缩咬合 + 抽色压暗波）
            float sigRad = 1.24F * scale;
            BufferBuilder sigBuf = ElementVfxShaders.beginSigil(time, u, ElementVfxShaders.SIGIL_SUPPRESS_TRIGGER, 1.08F);
            ElementVfxShaders.emitSigilQuad(sigBuf, pose, center, right, up, sigRad, sigRad, rCol, gCol, bCol, 245);
            ElementVfxShaders.flushSigil(sigBuf);

            // 2. 三条被抽干褪成炭灰的元素束向中心收束熄灭（element_aura Mode 8）
            float drain = smoothstep(0.14F, 0.80F, u);
            float hw = 0.105F * (0.74F + 0.36F * scale) * (1.05F - 0.45F * drain);
            BufferBuilder drBuf = ElementVfxShaders.beginAura(time, u, env);
            for (int k = 0; k < 3; k++) {
                float ang = (float) (k * 2.094 + 0.42 + u * 0.55F);
                Vector3f dir = new Vector3f(right).mul((float) Math.cos(ang)).fma((float) Math.sin(ang), up);
                Vector3f perp = new Vector3f(right).mul(-(float) Math.sin(ang)).fma((float) Math.cos(ang), up);
                float len = (1.10F - 0.62F * drain) * scale;
                int segs = 11;
                Vector3f[] pts = new Vector3f[segs];
                float[] alphas = new float[segs];
                for (int i = 0; i < segs; i++) {
                    float q = (float) i / (segs - 1);
                    float arc = (float) Math.sin(q * Math.PI) * 0.24F * scale * (1.0F - drain * 0.55F);
                    pts[i] = new Vector3f(center)
                            .fma((1.35F - q * 1.15F) * len, dir)
                            .fma(arc, perp);
                    alphas[i] = (float) Math.sin(Math.PI * q);
                }
                WorldFx.strand(drBuf, pose, pts, null, hw, rCol, gCol, bCol, Math.round(230 * env), alphas, ElementVfxShaders.SUPPRESS_DRAIN);
            }
            ElementVfxShaders.flushAura(drBuf);
        }
    }

    // =====================================================================
    //  Stage 4A: 时间定格被拒（半成型冰蓝时计碎裂） & 夺魂索命（丝滑幽魂绸带）
    // =====================================================================

    private static final class TimeStopShatterBurst implements Burst {
        private static final float DURATION = 0.76F;
        private final Vec3 centerWorld;
        private final float scale;
        private final float[] shardAng = new float[10];
        private final float[] shardSpeed = new float[10];
        private final float[] shardSize = new float[10];
        private float t;

        TimeStopShatterBurst(LivingEntity target) {
            this(target.position(), target.getBbHeight(), bodyScaleOf(target.getBbWidth(), target.getBbHeight()));
        }

        TimeStopShatterBurst(Vec3 feet, float height, float scale) {
            this.centerWorld = feet.add(0, height * 0.54, 0);
            this.scale = scale;
            for (int i = 0; i < 10; i++) {
                shardAng[i] = (float) (Math.PI * 2.0 * i / 10.0 + (RNG.nextFloat() - 0.5F) * 0.35F);
                shardSpeed[i] = 0.75F + RNG.nextFloat() * 0.65F;
                shardSize[i] = 0.14F + RNG.nextFloat() * 0.12F;
            }
        }

        @Override
        public boolean update(float dt) {
            t += dt;
            return t < DURATION;
        }

        @Override
        public void render(Matrix4f pose, Vec3 camera, float time) {
            float u = Math.min(1.0F, t / DURATION);
            if (u >= 1.0F) return;
            Vector3f center = new Vector3f(
                    (float) (centerWorld.x - camera.x),
                    (float) (centerWorld.y - camera.y),
                    (float) (centerWorld.z - camera.z));
            Vector3f[] axes = facingAxes(center);
            if (axes == null) return;
            Vector3f right = axes[0], up = axes[1];
            float env = smoothstep(0.0F, 0.08F, u) * (1.0F - smoothstep(0.42F, 1.0F, u));

            WorldFx.Params p = WorldFx.params();
            p.time = time;
            p.pulseSpeed = 1.1F;
            p.pulseSharp = 0.12F;
            p.edgeSoft = 1.35F;
            p.coreBoost = 1.10F;
            p.flicker = 0.10F;
            p.grow = 1.0F;
            p.taper = 0.0F;
            p.alpha = env;

            BufferBuilder buf = WorldFx.begin(p);
            float lw = 0.022F * (0.75F + 0.35F * scale);

            // 半成型冰蓝裂环迅速消隐
            if (u < 0.55F) {
                float ringA = (1.0F - u / 0.55F) * env;
                WorldFx.ring(buf, pose, center, right, up, 0.68F * scale, lw, 148, 212, 255, Math.round(190 * ringA), 48);
            }

            // 10 片半透明冰蓝玻璃碎片向外飞散
            float ease = 1.0F - (1.0F - u) * (1.0F - u);
            for (int i = 0; i < 10; i++) {
                float ang = shardAng[i];
                float dist = (0.48F + shardSpeed[i] * ease * 1.15F) * scale;
                float spin = ang + u * (i % 2 == 0 ? 2.4F : -2.1F);
                Vector3f sc = new Vector3f(center)
                        .add(new Vector3f(right).mul((float) Math.cos(ang) * dist))
                        .add(new Vector3f(up).mul((float) Math.sin(ang) * dist - u * u * 0.25F * scale));
                Vector3f dVec = new Vector3f(right).mul((float) Math.cos(spin)).add(new Vector3f(up).mul((float) Math.sin(spin)));
                float len = shardSize[i] * scale * (1.0F - u * 0.45F);
                WorldFx.segment(buf, pose,
                        new Vector3f(sc).sub(new Vector3f(dVec).mul(len)),
                        new Vector3f(sc).add(new Vector3f(dVec).mul(len)),
                        lw * 1.35F, 182, 232, 255, Math.round(215 * env));
            }

            WorldFx.flush(buf);
        }
    }

    // 夺魂索命已独立迁移至 SoulSeverRenderer（专属流体着色器 + Photon 2 多层灵焰，告别旧版硬条带与翻面抽搐）

    // =====================================================================
    //  时空回溯落点（平滑青色扩散环，无原版末地烛粒子）
    // =====================================================================

    private static final class RecallArriveBurst implements Burst {
        private static final float DURATION = 0.72F;
        private final Vec3 feet;
        private float t;

        RecallArriveBurst(Vec3 feet) {
            this.feet = feet;
        }

        @Override
        public boolean update(float dt) {
            t += dt;
            return t < DURATION;
        }

        @Override
        public void render(Matrix4f pose, Vec3 camera, float time) {
            float u = Math.min(1.0F, t / DURATION);
            float env = smoothstep(0.0F, 0.12F, u) * (1.0F - smoothstep(0.45F, 1.0F, u));
            if (env <= 0.02F) return;
            Vector3f center = new Vector3f(
                    (float) (feet.x - camera.x),
                    (float) (feet.y + 0.06 - camera.y),
                    (float) (feet.z - camera.z));
            WorldFx.Params p = WorldFx.params();
            p.time = time;
            p.pulseSpeed = 1.6F;
            p.pulseSharp = 0.12F;
            p.edgeSoft = 1.65F;
            p.coreBoost = 1.05F;
            p.flicker = 0.08F;
            p.grow = 1.0F;
            p.taper = 0.0F;
            p.alpha = env;

            BufferBuilder buf = WorldFx.begin(p);
            Vector3f axisX = new Vector3f(1F, 0F, 0F);
            Vector3f axisZ = new Vector3f(0F, 0F, 1F);
            for (int i = 0; i < 2; i++) {
                float local = clamp01((u - i * 0.12F) / 0.72F);
                if (local <= 0.0F || local >= 1.0F) continue;
                WorldFx.ring(buf, pose, new Vector3f(center.x, center.y + i * 0.06F, center.z),
                        axisX, axisZ, 0.34F + local * 1.55F, 0.026F, 138, 224, 255,
                        Math.round(195 * (1.0F - local) * env), 52);
            }
            WorldFx.flush(buf);
        }
    }

    // =====================================================================
    //  工具
    // =====================================================================

    private static float bodyScaleOf(float width, float height) {
        float span = (float) Math.sqrt(width * width + height * height);
        return Math.max(0.55F, Math.min(3.60F, span / HUMANOID_SPAN));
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

    private static float clamp01(float v) {
        return v < 0.0F ? 0.0F : (v > 1.0F ? 1.0F : v);
    }

    private static float smoothstep(float e0, float e1, float x) {
        float v = clamp01((x - e0) / (e1 - e0));
        return v * v * (3.0F - 2.0F * v);
    }
}
