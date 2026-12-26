package com.plumejade.lensouls.client.fx;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.plumejade.lensouls.ability.client.ClientFreezeCache;
import com.plumejade.lensouls.boss.BossToughnessClientCache;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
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

/**
 * 时间定格实体级视觉总控：专属银冰精密钟表盘（胸口居中置顶 + 菱形同心套框）+ 脚底冰晶静止环 + 蓝态流光/胸口菱形联动。
 * <p>
 * <ul>
 *   <li><b>脚底冰晶静止环（{@code timestop_dial} Mode 1）</b>：保留深度测试，自然贴地并受双腿与方块遮挡；</li>
 *   <li><b>胸口居中银冰时计盘（{@code timestop_dial} Mode 0）</b>：墙体射线校验防穿墙 + 远近排序 + 临时关深度测试置顶绘制，
 *       杜绝被实体模型切半遮挡；目标带有胸口韧性菱形核心时自动启用中心镂空（{@code TdHasCore}），
 *       让蓝态菱形恰好稳居表盘中央形成同心嵌套；</li>
 *   <li><b>蓝态权重共享（{@link #getVisualWeight}）</b>：保持与 {@code StatusGlintBufferSource} 体表流光、
 *       {@code ToughnessCoreRenderer} 胸口菱形蓝态过渡的无缝兼容。</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
public final class TimeStopEntityRenderer {

    /** 专属银冰钟表盘 & 脚底冰晶环着色器（由 LenSoulsClient 注册）。 */
    public static ShaderInstance dialShader;

    private static final float HUMANOID_SPAN = 1.90F;
    private static final float FADE_IN_SEC = 0.16F;
    private static final float HOLD_END_SEC = 1.90F;
    private static final float TOTAL_GLINT_SEC = 2.45F;
    private static final float RELEASE_SEC = 0.56F;

    private static final double NEAR_DIST_SQR = 20.0 * 20.0;
    private static final double MAX_DIST_SQR = 64.0 * 64.0;

    private static final class FreezeVisual {
        final int entityId;
        final float seedAngle;
        float age;
        float weight;
        float dialAlpha;
        boolean entryTriggered;
        boolean releasing;
        float releaseAge;
        float releaseStartWeight;
        float releaseStartDialAlpha;
        Vec3 lastPos;
        float lastWidth = 0.6F;
        float lastHeight = 1.8F;
        boolean seen;

        FreezeVisual(int entityId) {
            this.entityId = entityId;
            this.seedAngle = ((entityId * 2654435761L) & 0xFFFF) / 65536.0F * 6.28318F;
        }
    }

    private record DialDraw(double distSqr, Vector3f center, Vector3f right, Vector3f up,
                            float halfSize, float enter, float rel, float alpha,
                            float minAng, float hrAng, float seed, float hasCore) {}

    private static final Int2ObjectOpenHashMap<FreezeVisual> VISUALS = new Int2ObjectOpenHashMap<>();

    private TimeStopEntityRenderer() {
    }

    public static void clear() {
        VISUALS.clear();
    }

    /**
     * 查询实体当前时停蓝色特效强度 [0..1]（供实体流光包裹与胸口菱形核心共享）。
     */
    public static float getVisualWeight(int entityId) {
        FreezeVisual v = VISUALS.get(entityId);
        if (v != null) return v.weight;
        return ClientFreezeCache.isFrozen(entityId) ? 0.35F : 0.0F;
    }

    public static boolean wantsRender() {
        return ClientFreezeCache.isTimeFrozen() || !VISUALS.isEmpty();
    }

    public static void render(Minecraft mc, Vec3 camera, Matrix4f pose, float time, float dt) {
        ClientLevel level = mc.level;
        if (level == null) return;

        for (FreezeVisual v : VISUALS.values()) {
            v.seen = false;
        }

        if (ClientFreezeCache.isTimeFrozen()) {
            var itIds = ClientFreezeCache.getFrozenEntityIds().iterator();
            while (itIds.hasNext()) {
                int id = itIds.nextInt();
                Entity e = level.getEntity(id);
                if (!(e instanceof LivingEntity le) || !le.isAlive()) {
                    VISUALS.remove(id);
                    continue;
                }
                FreezeVisual v = VISUALS.computeIfAbsent(id, FreezeVisual::new);
                v.seen = true;
                v.releasing = false;
                v.releaseAge = 0.0F;
                v.age += dt;
                v.lastPos = WorldFx.position(le);
                v.lastWidth = Math.max(0.40F, le.getBbWidth());
                v.lastHeight = Math.max(0.60F, le.getBbHeight());

                // 体表流光与胸口核心蓝态权重（0..2.45s 平滑收束交接）
                if (v.age < TOTAL_GLINT_SEC) {
                    float fadeIn = smooth(0.0F, FADE_IN_SEC, v.age);
                    float fadeOut = 1.0F - smooth(HOLD_END_SEC, TOTAL_GLINT_SEC, v.age);
                    v.weight = fadeIn * fadeOut;
                } else {
                    v.weight = 0.0F;
                }
                // 身后银冰时计盘与脚底冰晶环：冻结期间全程安静停摆
                v.dialAlpha = smooth(0.0F, 0.22F, v.age);

                if (!v.entryTriggered) {
                    v.entryTriggered = true;
                    ToughnessCoreRenderer.notifyTimeFreeze(id);
                    Vec3 chest = v.lastPos.add(0.0, v.lastHeight * 0.52, 0.0);
                    double distSqr = chest.distanceToSqr(camera);
                    float span = (float) Math.sqrt(v.lastWidth * v.lastWidth + v.lastHeight * v.lastHeight);
                    float bodyScale = Math.max(0.62F, Math.min(3.40F, span / HUMANOID_SPAN));
                    // 仅入场给一次极克制的静止冷霜微尘，冻结持续期保持绝对安静
                    if (distSqr < NEAR_DIST_SQR || span >= 3.0F) {
                        CameraPhotonBridge.playTimeStopStasisMotes(level, chest, bodyScale);
                    }
                }
            }
        }

        // 解冻实体：指针瞬间重启转动，银冰环沿切线滑离淡出
        Iterator<it.unimi.dsi.fastutil.ints.Int2ObjectMap.Entry<FreezeVisual>> it = VISUALS.int2ObjectEntrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            int id = entry.getIntKey();
            FreezeVisual v = entry.getValue();
            if (v.seen) continue;

            Entity e = level.getEntity(id);
            if (e instanceof LivingEntity le && le.isAlive()) {
                v.lastPos = WorldFx.position(le);
            } else if (v.lastPos == null) {
                it.remove();
                continue;
            }
            if (!v.releasing) {
                v.releasing = true;
                v.releaseAge = 0.0F;
                v.releaseStartWeight = v.weight;
                v.releaseStartDialAlpha = v.dialAlpha;
            } else {
                v.releaseAge += dt;
            }
            float u = Mth.clamp(v.releaseAge / RELEASE_SEC, 0.0F, 1.0F);
            float fade = 1.0F - u * u * (3.0F - 2.0F * u);
            v.weight = v.releaseStartWeight * fade;
            v.dialAlpha = v.releaseStartDialAlpha * fade;
            if (u >= 1.0F || (v.weight <= 0.008F && v.dialAlpha <= 0.008F)) {
                it.remove();
            }
        }

        if (VISUALS.isEmpty() || dialShader == null) return;

        Vector3f axisX = new Vector3f(1.0F, 0.0F, 0.0F);
        Vector3f axisZ = new Vector3f(0.0F, 0.0F, 1.0F);
        List<DialDraw> topDials = new ArrayList<>();

        // Pass 1（保留深度测试）：脚底冰晶静止环，自然贴地并受双腿/方块遮挡；同步收集置顶表盘绘制列表
        for (FreezeVisual v : VISUALS.values()) {
            if (v.lastPos == null || v.dialAlpha <= 0.008F) continue;
            Vec3 chestWorld = v.lastPos.add(0.0, v.lastHeight * 0.50, 0.0);
            double distSqr = chestWorld.distanceToSqr(camera);
            if (distSqr > MAX_DIST_SQR) continue;

            float span = (float) Math.sqrt(v.lastWidth * v.lastWidth + v.lastHeight * v.lastHeight);
            // 与 ToughnessCoreRenderer 完全一致的 scale / distScale 曲线，保证胸口菱形与中空表盘内径全距离同心锁定
            float scale = Mth.clamp(span / HUMANOID_SPAN, 0.62F, 3.60F);
            float dist = (float) Math.sqrt(distSqr);
            float distScale = Mth.clamp(dist / 14.0F, 1.0F, 1.70F);

            float enter = v.releasing ? 1.0F : smooth(0.02F, 0.38F, v.age);
            float rel = v.releasing ? smooth(0.0F, RELEASE_SEC, v.releaseAge) : 0.0F;
            float relRestart = v.releasing ? smooth(0.0F, 0.22F, v.releaseAge) : 0.0F;

            // 双机械指针：0..0.36s 快扫减速 -> 0.36..0.46s 咔哒微回弹急停 -> 冻结期完全静止 -> 解冻恢复转动
            float sweepPhase = v.releasing ? 1.0F : Mth.clamp((v.age - 0.04F) / 0.32F, 0.0F, 1.0F);
            float sweepEase = 1.0F - (float) Math.pow(1.0F - sweepPhase, 3.0);
            float stopBounce = (!v.releasing && v.age >= 0.36F && v.age < 0.48F)
                    ? (float) Math.sin((v.age - 0.36F) / 0.12F * Math.PI) * 0.032F : 0.0F;
            float minAng = 0.52F - (1.0F - sweepEase) * 2.10F + stopBounce + relRestart * 1.40F + rel * 2.25F;
            float hrAng = 2.58F - (1.0F - sweepEase) * 0.68F - stopBounce * 0.45F + relRestart * 0.45F + rel * 0.70F;

            // 1) 实体脚底冰晶纹理静止环（Mode 1，开启深度测试）
            Vector3f feet = new Vector3f(
                    (float) (v.lastPos.x - camera.x),
                    (float) (v.lastPos.y - camera.y),
                    (float) (v.lastPos.z - camera.z));
            float footHalf = Math.max(0.62F, v.lastWidth * 0.96F) * (0.90F + 0.10F * Math.min(distScale, 1.48F));
            Vector3f footCenter = new Vector3f(feet.x, feet.y + 0.045F, feet.z);
            drawDialQuad(pose, footCenter, axisX, axisZ, footHalf, footHalf,
                    time, 1.0F, enter, rel, v.dialAlpha * 0.92F, minAng, hrAng, v.seedAngle, 0.0F);

            // 2) 收集胸口居中置顶表盘（Mode 0）：墙体射线校验防穿墙
            if (distSqr < 0.04 || !hasLineOfSight(level, camera, chestWorld)) continue;
            Vector3f chestRel = new Vector3f(
                    (float) (chestWorld.x - camera.x),
                    (float) (chestWorld.y - camera.y),
                    (float) (chestWorld.z - camera.z));
            Vector3f[] axes = facingAxes(chestRel);
            if (axes == null) continue;

            float dialHalf = 0.96F * scale * distScale;
            float hasCore = BossToughnessClientCache.find(v.entityId) != null ? 1.0F : 0.0F;
            topDials.add(new DialDraw(distSqr, chestRel, axes[0], axes[1], dialHalf,
                    enter, rel, v.dialAlpha, minAng, hrAng, v.seedAngle, hasCore));
        }

        if (topDials.isEmpty()) return;

        // Pass 2（临时关深度测试）：按距相机从远到近排序置顶绘制胸口银冰钟表盘，确保近处目标永远压在远处目标之上
        if (topDials.size() > 1) {
            topDials.sort((a, b) -> Double.compare(b.distSqr, a.distSqr));
        }
        RenderSystem.disableDepthTest();
        try {
            for (DialDraw d : topDials) {
                drawDialQuad(pose, d.center, d.right, d.up, d.halfSize, d.halfSize,
                        time, 0.0F, d.enter, d.rel, d.alpha, d.minAng, d.hrAng, d.seed, d.hasCore);
            }
        } finally {
            RenderSystem.enableDepthTest();
        }
    }

    private static void drawDialQuad(Matrix4f pose, Vector3f center, Vector3f right, Vector3f up,
                                     float halfW, float halfH, float time, float mode,
                                     float enter, float release, float alpha,
                                     float minAng, float hrAng, float seed, float hasCore) {
        set("TdTime", time);
        set("TdMode", mode);
        set("TdEnter", enter);
        set("TdRelease", release);
        set("TdAlpha", alpha);
        set("TdMinAng", minAng);
        set("TdHrAng", hrAng);
        set("TdSeed", seed);
        set("TdHasCore", hasCore);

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
            RenderSystem.setShader(() -> dialShader);
            BufferUploader.drawWithShader(mesh);
        }
    }

    private static boolean hasLineOfSight(ClientLevel level, Vec3 cam, Vec3 target) {
        if (cam.distanceToSqr(target) < 4.0) return true;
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
        if (dialShader == null) return;
        var u = dialShader.getUniform(name);
        if (u != null) u.set(value);
    }

    private static float smooth(float edge0, float edge1, float x) {
        float t = Mth.clamp((x - edge0) / Math.max(1.0E-5F, edge1 - edge0), 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }
}
