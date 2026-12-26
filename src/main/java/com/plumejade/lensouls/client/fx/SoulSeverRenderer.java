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
 * 夺魂索命专属世界空间渲染器（零折线条带 / 零翻面抽搐 / Iris 兼容）。
 * <p>
 * 全程由 {@code lensouls:soul_sever_soul} 流体着色器承担主视觉，配合 {@link CameraPhotonBridge}
 * 多层次 Photon 2 灵焰微粒，彻底替代旧版沿视线硬拉导致 180° 翻面抽搐的几何折线带：
 * <ul>
 *   <li><b>判定成功（1.62s）</b>：胸口冥玉摄魂印收束 + 横向断脉光刃 → 离体命魂与目标脱钩、沿世界空间
 *       侧上方弧线优雅剥离（多层 fBM 流体幽焰与玉白灵核）→ 流体烟丝桥从胸口牵连并自中段扯断回卷 → 化烟归寂。</li>
 *   <li><b>判定失败（0.72s）</b>：胸口淡紫拒魂印未成形即沿三道裂隙碎裂外弹化雾，无断脉刃、无离体魂核。</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
public final class SoulSeverRenderer {

    /** 专属流体着色器（由 LenSoulsClient 在 RegisterShadersEvent 注册）。 */
    public static ShaderInstance shader;

    private static final float HUMANOID_SPAN = 1.90F;
    private static final double MAX_RANGE_SQR = 64.0 * 64.0;
    private static final List<SoulSeverInstance> INSTANCES = new ArrayList<>();
    private static final Random RNG = new Random();

    private SoulSeverRenderer() {
    }

    public static void clear() {
        INSTANCES.clear();
    }

    public static boolean wantsRender() {
        return !INSTANCES.isEmpty();
    }

    public static void trigger(ClientLevel level, int targetId, Vec3 feet, float height, boolean success) {
        if (level == null || feet == null) return;
        float h = Math.max(0.9F, height);
        float w = h * 0.46F;
        Entity e = level.getEntity(targetId);
        if (e != null) {
            w = Math.max(0.35F, e.getBbWidth());
            h = Math.max(0.9F, e.getBbHeight());
            feet = WorldFx.position(e);
        }
        float span = (float) Math.sqrt(w * w + h * h);
        float bodyScale = Mth.clamp(span / HUMANOID_SPAN, 0.58F, 3.40F);

        // 计算稳定的世界空间侧上方剥离方向（天然大角度避开视线，绝不冲镜头直拉）
        Minecraft mc = Minecraft.getInstance();
        Vec3 camPos = mc.gameRenderer != null ? mc.gameRenderer.getMainCamera().getPosition() : feet.add(0, 1.5, 4.0);
        Vec3 chestWorld = feet.add(0.0, h * 0.54, 0.0);
        Vec3 toCamHoriz = new Vec3(camPos.x - chestWorld.x, 0.0, camPos.z - chestWorld.z);
        if (toCamHoriz.lengthSqr() < 1.0E-5) {
            toCamHoriz = new Vec3(0.0, 0.0, 1.0);
        } else {
            toCamHoriz = toCamHoriz.normalize();
        }
        // 垂直于水平视线的左右侧向，随机左右 + 极轻微前倾（18%）增强立体纵深而不贴脸
        float sideSign = RNG.nextBoolean() ? 1.0F : -1.0F;
        Vec3 sideHoriz = new Vec3(-toCamHoriz.z * sideSign, 0.0, toCamHoriz.x * sideSign);
        Vec3 pullDir = sideHoriz.scale(0.94).add(toCamHoriz.scale(0.18)).normalize();

        SoulSeverInstance inst = new SoulSeverInstance(
                targetId, feet, chestWorld, w, h, bodyScale, success, pullDir, RNG.nextFloat() * 10.0F);
        INSTANCES.add(inst);

        // 触发瞬间 Photon 2 辅助微粒（成功：苍翠断脉玉星 + 流萤；失败：紫冥拒魂薄絮）
        CameraPhotonBridge.playSoulSeverWisps(level, chestWorld, pullDir, success, bodyScale);
    }

    public static void render(Minecraft mc, Vec3 camera, Matrix4f pose, float time, float dt) {
        if (INSTANCES.isEmpty()) return;
        ClientLevel level = mc.level;
        if (level == null) {
            INSTANCES.clear();
            return;
        }

        Iterator<SoulSeverInstance> it = INSTANCES.iterator();
        while (it.hasNext()) {
            SoulSeverInstance inst = it.next();
            if (!inst.update(level, dt)) {
                it.remove();
                continue;
            }
            if (shader != null) {
                inst.render(pose, camera, time);
            }
        }
    }

    private static final class SoulSeverInstance {
        private static final float SUCCESS_DURATION = 1.62F;
        private static final float FAIL_DURATION = 0.72F;
        private static final float DETACH_TIME = 0.16F;

        private final int targetId;
        private Vec3 liveFeet;
        private Vec3 detachOrigin;
        private boolean detached;
        private final float width;
        private final float height;
        private final float bodyScale;
        private final boolean success;
        private final Vec3 pullDir;
        private final float seed;
        private float t;
        private boolean midTrailSpawned;
        private boolean endBurstSpawned;
        private Vector3f prevTetherPerp;

        SoulSeverInstance(int targetId, Vec3 feet, Vec3 chestWorld, float width, float height,
                          float bodyScale, boolean success, Vec3 pullDir, float seed) {
            this.targetId = targetId;
            this.liveFeet = feet;
            this.detachOrigin = chestWorld;
            this.width = width;
            this.height = height;
            this.bodyScale = bodyScale;
            this.success = success;
            this.pullDir = pullDir;
            this.seed = seed;
        }

        private float duration() {
            return success ? SUCCESS_DURATION : FAIL_DURATION;
        }

        boolean update(ClientLevel level, float dt) {
            t += dt;
            if (t >= duration()) return false;

            Entity e = level.getEntity(targetId);
            if (e != null && e.isAlive()) {
                liveFeet = WorldFx.position(e);
            }

            // 断脉瞬间锁定离体命魂的世界空间起点，之后彻底与目标脱钩，杜绝跟怪抽搐
            if (!detached && t >= DETACH_TIME) {
                detached = true;
                detachOrigin = liveFeet.add(0.0, height * 0.54, 0.0);
            }

            // 成功态在离体命魂半空飘离中段与化烟归寂时补放两簇轻柔 Photon 2 玉火余烬
            if (success) {
                if (!midTrailSpawned && t >= 0.48F) {
                    midTrailSpawned = true;
                    CameraPhotonBridge.playSoulSeverOrbTrail(level, orbWorldPos(t), bodyScale, false);
                }
                if (!endBurstSpawned && t >= 0.94F) {
                    endBurstSpawned = true;
                    CameraPhotonBridge.playSoulSeverOrbTrail(level, orbWorldPos(t), bodyScale, true);
                }
            }
            return true;
        }

        private Vec3 orbWorldPos(float timeSec) {
            float localT = Math.max(0.0F, timeSec - DETACH_TIME);
            float u = Mth.clamp(localT / (SUCCESS_DURATION - DETACH_TIME), 0.0F, 1.0F);
            // 前段干脆扯离，后段优雅减速并轻柔上浮
            float pullEase = 1.0F - (float) Math.pow(1.0F - Mth.clamp(u * 1.35F, 0.0F, 1.0F), 3.0);
            float riseEase = 1.0F - (float) Math.pow(1.0F - u, 2.2);
            float lateralDist = (1.15F + 0.58F * bodyScale) * pullEase;
            float riseDist = (0.72F + 0.48F * bodyScale) * riseEase + 0.24F * u * u;
            // 极慢的流体漂移弧线（非高频正弦）
            double sway = Math.sin(u * Math.PI * 1.15 + seed) * 0.14 * bodyScale * u;
            Vec3 crossDir = new Vec3(-pullDir.z, 0.0, pullDir.x);
            return detachOrigin
                    .add(pullDir.scale(lateralDist))
                    .add(crossDir.scale(sway))
                    .add(0.0, riseDist, 0.0);
        }

        void render(Matrix4f pose, Vec3 camera, float time) {
            Vec3 chestWorld = liveFeet.add(0.0, height * 0.54, 0.0);
            double distSqr = chestWorld.distanceToSqr(camera);
            if (distSqr > MAX_RANGE_SQR) return;
            float dist = (float) Math.sqrt(distSqr);
            float distScale = Mth.clamp(dist / 15.0F, 1.0F, 1.55F);

            // 1) Mode 0: 胸口冥玉摄魂印 + 断脉光刃（成功前 0.92s；失败全程 0.72s）
            float sealDur = success ? 0.92F : FAIL_DURATION;
            if (t < sealDur) {
                float su = Mth.clamp(t / sealDur, 0.0F, 1.0F);
                float sealAlpha = smoothstep(0.0F, 0.10F, su) * (1.0F - smoothstep(0.62F, 1.0F, su));
                if (sealAlpha > 0.005F) {
                    Vec3 sealWorld = detached ? detachOrigin.lerp(chestWorld, 0.35) : chestWorld;
                    Vector3f sealCenter = toCameraSpace(sealWorld, camera);
                    moveToSurface(sealCenter, width, height);
                    Vector3f[] axes = facingAxes(sealCenter);
                    if (axes != null) {
                        float halfH = (success ? 0.88F : 0.72F) * bodyScale * distScale;
                        float aspect = success ? 2.75F : 1.15F;
                        float halfW = halfH * aspect;
                        // 断脉光刃仅在 0.10s..0.46s 利落闪过，淡入快、余韵柔
                        float snap = success
                                ? smoothstep(0.09F, 0.17F, t) * (1.0F - smoothstep(0.24F, 0.48F, t))
                                : 0.0F;
                        drawQuad(pose, sealCenter, axes[0], axes[1], halfW, halfH,
                                time, su, 0.0F, success ? 1.0F : 0.0F, sealAlpha, seed, aspect, snap);
                    }
                }
            }

            if (!success || t < DETACH_TIME) return;

            Vec3 orbWorld = orbWorldPos(t);
            Vec3 orbWorldNext = orbWorldPos(t + 0.03F);
            Vec3 orbVel = orbWorldNext.subtract(orbWorld);

            // 2) Mode 2: 胸口 -> 离体命魂 的流体烟丝桥（0.16s..0.92s，中段优雅扯断）
            float tetherEnd = 0.92F;
            if (t < tetherEnd) {
                float tu = Mth.clamp((t - DETACH_TIME) / (tetherEnd - DETACH_TIME), 0.0F, 1.0F);
                float tetherAlpha = smoothstep(0.0F, 0.16F, tu) * (1.0F - smoothstep(0.62F, 1.0F, tu));
                if (tetherAlpha > 0.005F) {
                    Vector3f pFrom = toCameraSpace(chestWorld, camera);
                    Vector3f pTo = toCameraSpace(orbWorld, camera);
                    Vector3f diff = new Vector3f(pTo).sub(pFrom);
                    float len = diff.length();
                    if (len > 0.14F) {
                        Vector3f axis = new Vector3f(diff).div(len);
                        Vector3f mid = new Vector3f(pFrom).add(pTo).mul(0.5F);
                        Vector3f view = new Vector3f(-mid.x, -mid.y, -mid.z);
                        if (view.lengthSquared() > 1.0E-5F) view.normalize();
                        else view.set(0.0F, 0.0F, 1.0F);

                        Vector3f perp = new Vector3f(axis).cross(view);
                        if (perp.lengthSquared() > 1.0E-5F) {
                            perp.normalize();
                        } else if (prevTetherPerp != null) {
                            perp.set(prevTetherPerp);
                        } else {
                            perp.set(0.0F, 1.0F, 0.0F);
                        }
                        if (prevTetherPerp != null && perp.dot(prevTetherPerp) < 0.0F) {
                            perp.negate();
                        }
                        prevTetherPerp = new Vector3f(perp);

                        float halfL = len * 0.54F;
                        float halfH = Mth.clamp(0.30F * bodyScale * distScale, 0.22F, 1.10F);
                        float snap = smoothstep(0.32F, 0.96F, tu);
                        drawQuad(pose, mid, axis, perp, halfL, halfH,
                                time, tu, 2.0F, 1.0F, tetherAlpha, seed + 1.7F, halfL / Math.max(0.05F, halfH), snap);
                    }
                }
            }

            // 3) Mode 1: 离体命魂（0.16s..1.62s，GPU 多层流体幽焰 + 玉白通透灵核）
            float ou = Mth.clamp((t - DETACH_TIME) / (SUCCESS_DURATION - DETACH_TIME), 0.0F, 1.0F);
            float orbAlpha = smoothstep(0.0F, 0.14F, ou) * (1.0F - smoothstep(0.58F, 1.0F, ou));
            if (orbAlpha > 0.005F) {
                Vector3f orbCenter = toCameraSpace(orbWorld, camera);
                Vector3f[] orbAxes = facingAxes(orbCenter);
                if (orbAxes != null) {
                    Vector3f right = orbAxes[0];
                    Vector3f up = orbAxes[1];
                    // 将命魂的飘行方向投影到镜头平面，让流体曳尾自然顺着运动反方向舒展
                    float vx = (float) (orbVel.x * right.x + orbVel.y * right.y + orbVel.z * right.z);
                    float vy = (float) (orbVel.x * up.x + orbVel.y * up.y + orbVel.z * up.z);
                    float vLen = (float) Math.sqrt(vx * vx + vy * vy);
                    if (vLen > 1.0E-4F) {
                        // 在纯向上与实际速度方向之间柔和混合，确保收尾悬停时也平滑朝上飘焰
                        float tiltBlend = 1.0F - smoothstep(0.45F, 0.90F, ou);
                        float ux = (vx / vLen) * tiltBlend;
                        float uy = (vy / vLen) * tiltBlend + (1.0F - tiltBlend);
                        float uLen = (float) Math.sqrt(ux * ux + uy * uy);
                        if (uLen > 1.0E-4F) {
                            ux /= uLen;
                            uy /= uLen;
                            Vector3f newUp = new Vector3f(right).mul(ux).add(new Vector3f(up).mul(uy)).normalize();
                            Vector3f newRight = new Vector3f(right).mul(uy).add(new Vector3f(up).mul(-ux)).normalize();
                            right = newRight;
                            up = newUp;
                        }
                    }

                    float orbSize = (0.76F + 0.16F * smoothstep(0.0F, 0.35F, ou)) * bodyScale * distScale;
                    float tailStretch = 1.0F - smoothstep(0.38F, 0.92F, ou);
                    drawQuad(pose, orbCenter, right, up, orbSize, orbSize * 1.12F,
                            time, ou, 1.0F, 1.0F, orbAlpha, seed + 3.1F, 1.0F, tailStretch);
                }
            }
        }
    }

    private static void drawQuad(Matrix4f pose, Vector3f center, Vector3f right, Vector3f up,
                                 float halfW, float halfH, float time, float progress,
                                 float mode, float success, float alpha, float seed,
                                 float aspect, float snap) {
        set("SsTime", time);
        set("SsProgress", progress);
        set("SsMode", mode);
        set("SsSuccess", success);
        set("SsAlpha", alpha);
        set("SsSeed", seed);
        set("SsAspect", aspect);
        set("SsSnap", snap);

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

    private static Vector3f toCameraSpace(Vec3 world, Vec3 camera) {
        return new Vector3f(
                (float) (world.x - camera.x),
                (float) (world.y - camera.y),
                (float) (world.z - camera.z));
    }

    /** 拉到实体碰撞盒近表面，既避免被实体自身深度裁切，也保留墙壁的真实遮挡。 */
    private static void moveToSurface(Vector3f center, float width, float height) {
        float distance = center.length();
        if (distance < 0.20F) return;
        float xz = Math.max(Math.abs(center.x), Math.abs(center.z));
        float near = Math.min(width * 0.5F / Math.max(0.001F, xz),
                height * 0.5F / Math.max(0.001F, Math.abs(center.y)));
        center.mul(Math.max(0.18F / distance, 1.0F - near - 0.08F / distance));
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

    private static float smoothstep(float e0, float e1, float x) {
        float v = Mth.clamp((x - e0) / Math.max(1.0E-5F, e1 - e0), 0.0F, 1.0F);
        return v * v * (3.0F - 2.0F * v);
    }
}
