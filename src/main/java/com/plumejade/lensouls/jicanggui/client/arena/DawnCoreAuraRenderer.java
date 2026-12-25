package com.plumejade.lensouls.jicanggui.client.arena;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.plumejade.lensouls.jicanggui.client.shader.JicangguiShaders;
import com.plumejade.lensouls.jicanggui.client.vfx.PhotonVfxBridge;
import com.plumejade.lensouls.jicanggui.entity.DawnCoreEntity;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * 「朝之核」专属着色器环绕与魔化过渡特效（{@code AFTER_LEVEL} 阶段绘制，原版 / Sodium / Iris 全兼容）：
 * <ul>
 *   <li>Pass 0：3~4 道交叉旋转的无缝平滑流光弧环（魔化期间加速、浮现黑红裂纹并于临爆前向心收束内缩）；</li>
 *   <li>Pass 1：面向相机的柔和日冕光晕 → 随魔化演化为「恶魔日蚀黑红裂环 + 旋转魔焰星芒」；</li>
 *   <li>Pass 2：从季沧癸举起右掌（{@code hand_r_anchor}）直涌入朝之核的 6 股螺旋魔化能量丝带；</li>
 *   <li>Pass 3：广场中央季沧癸脚下绽放的暗红魔化仪式符环 + 核周收缩召唤魔环；</li>
 *   <li>低频驱动 Photon 2 圣光/魔化流光微粒（零原版粒子）。</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
public final class DawnCoreAuraRenderer {

    private static final int ARC_SEGMENTS = 36;
    private static final float[] ARC_COS = new float[ARC_SEGMENTS + 1], ARC_SIN = new float[ARC_SEGMENTS + 1];
    static {
        for (int i = 0; i <= ARC_SEGMENTS; i++) {
            double angle = (i / (float) ARC_SEGMENTS) * Math.PI * 2.0D;
            ARC_COS[i] = (float) Math.cos(angle);
            ARC_SIN[i] = (float) Math.sin(angle);
        }
    }
    private static final int TENDRIL_SEGMENTS = 22;
    private static final double MAX_RENDER_DIST_SQ = 160.0D * 160.0D;

    /** 单调平滑积分相位（每帧 phase += dt * speedMult），彻底杜绝 timeSec * 可变倍率 引起的极速抽搐。 */
    private static float integratedAuraPhase = 0.0F;
    private static long lastAuraFrameNanos = 0L;

    private DawnCoreAuraRenderer() {
    }

    /** 由 {@link DawnCoreEntity#clientAuraTickHandler} 每 tick 调用，驱动低频 Photon 2 圣光/魔化能量流。 */
    public static void onCoreClientTick(DawnCoreEntity core) {
        if (core.isRemoved()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused() || mc.level == null || mc.player == null) return;
        if (core.distanceToSqr(mc.player) > 72.0D * 72.0D) return;

        int mode = core.getMode();
        float corrupt = ArenaCutsceneClient.resolveDawnCoreCorruption(core);
        int interval = (mode == DawnCoreEntity.MODE_HELD_BY_BOSS || mode == DawnCoreEntity.MODE_ASCENDING)
                ? (corrupt > 0.45F ? 3 : 5)
                : 14;
        if (core.tickCount % interval != 0) return;

        Vec3 center = core.getVisualCenter(0.0F);
        boolean postDeath = (mode == DawnCoreEntity.MODE_POST_DEATH || mode == DawnCoreEntity.MODE_ASCENDING);
        PhotonVfxBridge.playDawnCoreMote(mc.level, center, corrupt, postDeath);
    }

    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (io.github.mortuusars.exposure.client.capture.task.BackgroundScreenshotCaptureTask.isCapturing()) return;

        ShaderInstance shader = JicangguiShaders.dawnCoreShader;
        if (shader == null) return;

        Camera camera = event.getCamera();
        Vec3 camPos = camera.getPosition();
        var candidates = com.plumejade.lensouls.client.fx.FrameEntitiesIndex.world(mc.level, event).cores();
        if (candidates.isEmpty()) return;
        List<DawnCoreEntity> cores = new ArrayList<>(candidates.size());
        for (DawnCoreEntity core : candidates) {
            if (!core.isRemoved() && core.distanceToSqr(camPos) <= MAX_RENDER_DIST_SQ) cores.add(core);
        }
        if (cores.isEmpty()) return;

        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        long nowNanos = System.nanoTime();
        float dtSec = (lastAuraFrameNanos == 0L) ? 0.0F : Mth.clamp((nowNanos - lastAuraFrameNanos) / 1.0E9F, 0.0F, 0.05F);
        lastAuraFrameNanos = nowNanos;
        float timeSec = (float) ((nowNanos % 3_600_000_000_000L) / 1.0E9);

        // 根据当前最高魔化度以单调积分方式推进相位（严禁 timeSec * 可变速度！）
        float maxCorrupt = 0.0F;
        for (DawnCoreEntity core : cores) {
            maxCorrupt = Math.max(maxCorrupt, ArenaCutsceneClient.resolveDawnCoreCorruption(core));
        }
        float implosionGlobal = ArenaCutsceneClient.getDawnCoreImplosion();
        float globalSpeed = Mth.lerp(maxCorrupt, 1.0F, 2.35F) * (1.0F + implosionGlobal * 0.55F);
        if (!mc.isPaused()) {
            integratedAuraPhase += dtSec * globalSpeed;
            if (integratedAuraPhase > 100_000.0F) integratedAuraPhase -= 100_000.0F;
        }
        Vector3f camRight = new Vector3f(camera.getLeftVector()).negate();
        Vector3f camUp = new Vector3f(camera.getUpVector());

        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(new Matrix4f(event.getProjectionMatrix()), VertexSorting.DISTANCE_TO_ORIGIN);
        var mv = RenderSystem.getModelViewStack();
        mv.pushMatrix();
        mv.set(event.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();

        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        try {
            for (DawnCoreEntity core : cores) {
                renderCoreAura(shader, core, camPos, camRight, camUp, partialTick, timeSec);
            }
        } finally {
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            mv.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
        }
    }

    private static void renderCoreAura(ShaderInstance shader, DawnCoreEntity core,
                                       Vec3 camPos, Vector3f camRight, Vector3f camUp,
                                       float partialTick, float timeSec) {
        Vec3 center = core.getVisualCenter(partialTick);
        float ox = (float) (center.x - camPos.x);
        float oy = (float) (center.y - camPos.y);
        float oz = (float) (center.z - camPos.z);

        float pulse = Mth.clamp(core.getPulse(), 0.4F, 3.2F);
        int mode = core.getMode();
        float corrupt = ArenaCutsceneClient.resolveDawnCoreCorruption(core);
        float implosion = ArenaCutsceneClient.getDawnCoreImplosion();

        // 魔化中段张扬扩张，96..104t 临爆前向心极速坍缩收紧
        float scale = (0.90F + 0.14F * pulse) * (1.0F + corrupt * 0.22F) * (1.0F - implosion * 0.40F);
        float phase = integratedAuraPhase;

        // ---- Pass 1: 日冕光晕 -> 魔化恶魔日蚀 ----
        setCoreUniforms(shader, timeSec, phase, pulse, (float) mode, 1.0F, corrupt);
        RenderSystem.setShader(() -> shader);

        float haloHalf = (1.55F + corrupt * 0.65F) * scale;
        BufferBuilder haloBuf = Tesselator.getInstance()
                .begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        emitBillboard(haloBuf, ox, oy, oz, camRight, camUp, haloHalf, 1.0F, 1.0F, 1.0F, 0.88F + corrupt * 0.10F);
        MeshData haloMesh = haloBuf.build();
        if (haloMesh != null) {
            BufferUploader.drawWithShader(haloMesh);
        }

        // ---- Pass 0: 交叉旋转平滑流光弧环（全程使用积分相位 phase，丝滑加速绝不抽搐）----
        setCoreUniforms(shader, timeSec, phase, pulse, (float) mode, 0.0F, corrupt);
        RenderSystem.setShader(() -> shader);

        BufferBuilder arcBuf = Tesselator.getInstance()
                .begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);

        // 弧环 1：主赤道斜环
        Quaternionf q1 = new Quaternionf()
                .rotateY(phase * 0.65F)
                .rotateX((float) Math.toRadians(34.0 + corrupt * 10.0 * Math.sin(phase * 0.9)))
                .rotateZ((float) Math.toRadians(12.0));
        emitSmoothArcRibbon(arcBuf, ox, oy, oz, q1, 0.88F * scale, (0.14F + corrupt * 0.03F) * scale,
                1.0F, 0.98F, 0.92F, 0.95F);

        // 弧环 2：交叉反倾环
        Quaternionf q2 = new Quaternionf()
                .rotateY(-phase * 0.52F + 1.2F)
                .rotateX((float) Math.toRadians(-42.0 - corrupt * 12.0 * Math.cos(phase * 1.1)))
                .rotateZ((float) Math.toRadians(-24.0));
        emitSmoothArcRibbon(arcBuf, ox, oy, oz, q2, 1.06F * scale, (0.11F + corrupt * 0.03F) * scale,
                1.0F, 0.94F, 0.86F, 0.88F);

        // 弧环 3：外层极地环
        Quaternionf q3 = new Quaternionf()
                .rotateY(phase * 0.36F + 2.6F)
                .rotateX((float) Math.toRadians(72.0))
                .rotateZ((float) Math.toRadians(28.0 + corrupt * 14.0 * Math.sin(phase * 1.25)));
        emitSmoothArcRibbon(arcBuf, ox, oy, oz, q3, 1.22F * scale, (0.085F + corrupt * 0.025F) * scale,
                1.0F, 0.92F, 0.82F, 0.74F);

        // 弧环 4（魔化专属）：随魔化柔顺显现的高速反向混沌环
        if (corrupt > 0.04F) {
            float c4Alpha = Mth.clamp((corrupt - 0.04F) / 0.35F, 0.0F, 1.0F) * 0.90F;
            Quaternionf q4 = new Quaternionf()
                    .rotateY(-phase * 1.12F + 0.8F)
                    .rotateX((float) Math.toRadians(14.0 + Math.sin(phase * 1.6) * 14.0))
                    .rotateZ((float) Math.toRadians(-58.0));
            emitSmoothArcRibbon(arcBuf, ox, oy, oz, q4, 1.48F * scale, 0.12F * scale,
                    1.0F, 0.86F, 0.80F, c4Alpha);
        }

        MeshData arcMesh = arcBuf.build();
        if (arcMesh != null) {
            BufferUploader.drawWithShader(arcMesh);
        }

        // ---- Pass 2 & Pass 3（仅在季沧癸举起魔化阶段激活，零常态性能开销）----
        if (mode == DawnCoreEntity.MODE_HELD_BY_BOSS && corrupt > 0.015F) {
            float ritualFadeIn = smoothstep(0.015F, 0.22F, corrupt);
            // 掌心起点：优先追踪季沧癸实时骨骼 hand_r_anchor，若未命中则平滑回退到核体正下方掌位
            Vec3 palmFallback = center.add(0.42D, -1.05D, 0.15D);
            Vec3 palmPos = ArenaCutsceneClient.getBossHandAnchor(palmFallback);

            // Pass 2: 6 股自季沧癸右掌螺旋涌入朝之核的暗红魔化能量丝带
            setCoreUniforms(shader, timeSec, phase, pulse, (float) mode, 2.0F, corrupt);
            RenderSystem.setShader(() -> shader);

            BufferBuilder tendrilBuf = Tesselator.getInstance()
                    .begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            int tendrilCount = 6;
            for (int k = 0; k < tendrilCount; k++) {
                float baseAng = (float) (k * Math.PI * 2.0D / tendrilCount) + phase * 1.45F;
                float spiralRadius = (0.58F + 0.24F * (k % 2)) * (1.0F - implosion * 0.48F);
                float width = (0.075F + 0.035F * corrupt) * (1.0F - implosion * 0.25F);
                emitHelicalTendril(tendrilBuf, palmPos, center, camPos, baseAng, spiralRadius, width,
                        1.55F + 0.45F * (k % 2), phase, ritualFadeIn * (0.76F + 0.22F * corrupt));
            }
            MeshData tendrilMesh = tendrilBuf.build();
            if (tendrilMesh != null) {
                BufferUploader.drawWithShader(tendrilMesh);
            }

            // Pass 3: 脚下暗红仪式召唤阵 + 核周收缩符环
            setCoreUniforms(shader, timeSec, phase, pulse, (float) mode, 3.0F, corrupt);
            RenderSystem.setShader(() -> shader);

            BufferBuilder runeBuf = Tesselator.getInstance()
                    .begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);

            // 3A. 核周面向相机/微倾的收缩魔阵环（随魔化张开，临爆前收紧）
            float coreRuneR = Mth.lerp(ritualFadeIn, 1.1F, 2.25F) * (1.0F - implosion * 0.52F);
            emitBillboard(runeBuf, ox, oy, oz, camRight, camUp, coreRuneR,
                    1.0F, 0.92F, 0.88F, ritualFadeIn * (0.55F + 0.35F * corrupt));

            // 3B. 广场中央季沧癸脚下水平绽放的恶魔仪式阵（引导视线连向后续地波结界！）
            BlockPos ac = core.getArenaCenter();
            double floorY = (!ac.equals(BlockPos.ZERO) ? ac.getY() : Math.floor(core.getY() - 3.6D)) + 1.04D;
            float fx = (float) (center.x - camPos.x);
            float fy = (float) (floorY - camPos.y);
            float fz = (float) (center.z - camPos.z);
            float groundRuneR = Mth.lerp(smoothstep(0.05F, 0.90F, corrupt), 1.6F, 6.2F) * (1.0F + implosion * 0.18F);
            emitHorizontalDisk(runeBuf, fx, fy, fz, groundRuneR,
                    1.0F, 0.90F, 0.85F, ritualFadeIn * (0.48F + 0.44F * corrupt));

            MeshData runeMesh = runeBuf.build();
            if (runeMesh != null) {
                BufferUploader.drawWithShader(runeMesh);
            }
        }
    }

    private static void emitHelicalTendril(BufferBuilder buf, Vec3 start, Vec3 end, Vec3 camPos,
                                           float startAngle, float maxRadius, float halfWidth,
                                           float turns, float timeSec, float alpha) {
        Vec3 axis = end.subtract(start);
        double len = axis.length();
        if (len < 0.08D) return;
        Vec3 dir = axis.scale(1.0D / len);
        Vec3 ref = Math.abs(dir.y) > 0.92D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 sideA = dir.cross(ref).normalize();
        Vec3 sideB = dir.cross(sideA).normalize();

        Vec3 prevL = null;
        Vec3 prevR = null;
        for (int i = 0; i <= TENDRIL_SEGMENTS; i++) {
            float u = i / (float) TENDRIL_SEGMENTS;
            // 两端贴合掌心与核体，中段鼓出饱满螺旋包络
            float envelope = Mth.sin(u * Mth.PI);
            float r = maxRadius * (float) Math.pow(envelope, 0.72D);
            double ang = startAngle + u * Math.PI * 2.0D * turns + Math.sin(u * Math.PI * 3.0D - timeSec * 4.5D) * 0.25D;

            Vec3 spine = start.lerp(end, u)
                    .add(sideA.scale(Math.cos(ang) * r))
                    .add(sideB.scale(Math.sin(ang) * r));

            // 沿切线与视线叉乘展开丝带宽度，保证全角度饱满可见
            Vec3 toCam = camPos.subtract(spine);
            Vec3 tangent = dir.scale(len)
                    .add(sideA.scale(-Math.sin(ang) * Math.max(0.25, r) * turns * 6.0))
                    .add(sideB.scale(Math.cos(ang) * Math.max(0.25, r) * turns * 6.0));
            Vec3 ribbonSide = tangent.cross(toCam);
            if (ribbonSide.lengthSqr() < 1.0E-5D) ribbonSide = sideA;
            else ribbonSide = ribbonSide.normalize();

            float w = halfWidth * (0.45F + 0.75F * envelope);
            Vec3 pL = spine.subtract(ribbonSide.scale(w));
            Vec3 pR = spine.add(ribbonSide.scale(w));

            if (prevL != null) {
                float uPrev = (i - 1) / (float) TENDRIL_SEGMENTS;
                buf.addVertex((float) (prevL.x - camPos.x), (float) (prevL.y - camPos.y), (float) (prevL.z - camPos.z))
                        .setUv(uPrev, 0.0F).setColor(1.0F, 1.0F, 1.0F, alpha);
                buf.addVertex((float) (pL.x - camPos.x), (float) (pL.y - camPos.y), (float) (pL.z - camPos.z))
                        .setUv(u, 0.0F).setColor(1.0F, 1.0F, 1.0F, alpha);
                buf.addVertex((float) (pR.x - camPos.x), (float) (pR.y - camPos.y), (float) (pR.z - camPos.z))
                        .setUv(u, 1.0F).setColor(1.0F, 1.0F, 1.0F, alpha);
                buf.addVertex((float) (prevR.x - camPos.x), (float) (prevR.y - camPos.y), (float) (prevR.z - camPos.z))
                        .setUv(uPrev, 1.0F).setColor(1.0F, 1.0F, 1.0F, alpha);
            }
            prevL = pL;
            prevR = pR;
        }
    }

    private static void emitHorizontalDisk(BufferBuilder buf, float ox, float oy, float oz, float half,
                                           float r, float g, float b, float a) {
        buf.addVertex(ox - half, oy, oz - half).setUv(0.0F, 0.0F).setColor(r, g, b, a);
        buf.addVertex(ox + half, oy, oz - half).setUv(1.0F, 0.0F).setColor(r, g, b, a);
        buf.addVertex(ox + half, oy, oz + half).setUv(1.0F, 1.0F).setColor(r, g, b, a);
        buf.addVertex(ox - half, oy, oz + half).setUv(0.0F, 1.0F).setColor(r, g, b, a);
    }

    private static void emitBillboard(BufferBuilder buf, float ox, float oy, float oz,
                                      Vector3f right, Vector3f up, float half,
                                      float r, float g, float b, float a) {
        float rx = right.x * half, ry = right.y * half, rz = right.z * half;
        float ux = up.x * half, uy = up.y * half, uz = up.z * half;
        buf.addVertex(ox - rx - ux, oy - ry - uy, oz - rz - uz).setUv(0.0F, 0.0F).setColor(r, g, b, a);
        buf.addVertex(ox + rx - ux, oy + ry - uy, oz + rz - uz).setUv(1.0F, 0.0F).setColor(r, g, b, a);
        buf.addVertex(ox + rx + ux, oy + ry + uy, oz + rz + uz).setUv(1.0F, 1.0F).setColor(r, g, b, a);
        buf.addVertex(ox - rx + ux, oy - ry + uy, oz - rz + uz).setUv(0.0F, 1.0F).setColor(r, g, b, a);
    }

    /** 绘制略带立面倾角的低面数平滑环形丝带（无论俯视或平视均有饱满厚度与流光轮廓）。 */
    private static void emitSmoothArcRibbon(BufferBuilder buf, float ox, float oy, float oz,
                                            Quaternionf rot, float radius, float halfWidth,
                                            float r, float g, float b, float a) {
        Vector3f p0In = new Vector3f();
        Vector3f p0Out = new Vector3f();
        Vector3f p1In = new Vector3f();
        Vector3f p1Out = new Vector3f();

        float rIn = radius - halfWidth * 0.78F;
        float rOut = radius + halfWidth * 0.78F;
        float yTilt = halfWidth * 0.62F;

        p0In.set(ARC_COS[0] * rIn, -yTilt, ARC_SIN[0] * rIn).rotate(rot);
        p0Out.set(ARC_COS[0] * rOut, yTilt, ARC_SIN[0] * rOut).rotate(rot);
        for (int i = 0; i < ARC_SEGMENTS; i++) {
            float u0 = i / (float) ARC_SEGMENTS;
            float u1 = (i + 1) / (float) ARC_SEGMENTS;
            float c1 = ARC_COS[i + 1], s1 = ARC_SIN[i + 1];
            p1In.set(c1 * rIn, -yTilt, s1 * rIn).rotate(rot);
            p1Out.set(c1 * rOut, yTilt, s1 * rOut).rotate(rot);

            buf.addVertex(ox + p0In.x, oy + p0In.y, oz + p0In.z).setUv(u0, 0.0F).setColor(r, g, b, a);
            buf.addVertex(ox + p1In.x, oy + p1In.y, oz + p1In.z).setUv(u1, 0.0F).setColor(r, g, b, a);
            buf.addVertex(ox + p1Out.x, oy + p1Out.y, oz + p1Out.z).setUv(u1, 1.0F).setColor(r, g, b, a);
            buf.addVertex(ox + p0Out.x, oy + p0Out.y, oz + p0Out.z).setUv(u0, 1.0F).setColor(r, g, b, a);
            p0In.set(p1In);
            p0Out.set(p1Out);
        }
    }

    private static void setCoreUniforms(ShaderInstance shader, float timeSec, float phase, float pulse,
                                        float mode, float pass, float corrupt) {
        set1f(shader, "CoreTime", timeSec);
        set1f(shader, "CorePhase", phase);
        set1f(shader, "CorePulse", pulse);
        set1f(shader, "CoreMode", mode);
        set1f(shader, "CorePass", pass);
        set1f(shader, "CoreCorruption", corrupt);
    }

    private static float smoothstep(float e0, float e1, float x) {
        float t = Mth.clamp((x - e0) / (e1 - e0), 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    private static void set1f(ShaderInstance s, String name, float v) {
        Uniform u = s.getUniform(name);
        if (u != null) u.set(v);
    }
}
