package com.plumejade.lensouls.jicanggui.client.vfx;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 真实人形 + 巨剑骨骼剪影残影管理器，同时提供演出专用「玩家闪身残影 + 柔顺气流丝带」渲染管线：
 * <ul>
 *   <li>所有残影均采用<b>平滑淡入 + 指数淡出</b>（彻底消除帧 0 硬写入/生硬盖章感）；</li>
 *   <li>玩家闪身残影使用 1.0x 真实玩家体态比例与同步闪避姿态，底部脚踝柔化羽化，并附带随轨迹消融的轻盈疾风流带。</li>
 * </ul>
 */
public final class GeoAfterimageManager {

    private static final class Snapshot {
        final Vec3 pos;
        final float yawDeg;
        final int color;
        final float durationSec;
        final long bornNanos;

        Snapshot(Vec3 pos, float yawDeg, int color, int durTicks) {
            this.pos = pos;
            this.yawDeg = yawDeg;
            this.color = color;
            this.durationSec = Math.max(0.25F, durTicks / 20.0F);
            this.bornNanos = System.nanoTime();
        }
    }

    private static final class PlayerDodgeGhost {
        final Vec3 pos;
        final Vec3 driftDir;
        final float yawDeg;
        final float leanBackRad;
        final float sideLeanRad;
        final float dodgePhase;
        final int color;
        final float peakAlpha;
        final float durationSec;
        final long bornNanos;
        final float[][] exactParts; // [6][6] = {head, body, rArm, lArm, rLeg, lLeg} x {x,y,z,xRot,yRot,zRot}
        final float bodyPitchDeg;

        PlayerDodgeGhost(Vec3 pos, Vec3 driftDir, float yawDeg, float leanBackRad, float sideLeanRad,
                         float dodgePhase, int color, float peakAlpha, float durationSec,
                         float[][] exactParts, float bodyPitchDeg) {
            this.pos = pos;
            this.driftDir = driftDir;
            this.yawDeg = yawDeg;
            this.leanBackRad = leanBackRad;
            this.sideLeanRad = sideLeanRad;
            this.dodgePhase = dodgePhase;
            this.color = color;
            this.peakAlpha = peakAlpha;
            this.durationSec = Math.max(0.24F, durationSec);
            this.bornNanos = System.nanoTime();
            this.exactParts = exactParts;
            this.bodyPitchDeg = bodyPitchDeg;
        }
    }

    private static final class WindRibbonSample {
        final Vec3 upper;
        final Vec3 lower;
        final long bornNanos;

        WindRibbonSample(Vec3 upper, Vec3 lower, long bornNanos) {
            this.upper = upper;
            this.lower = lower;
            this.bornNanos = bornNanos;
        }
    }

    private static final List<Snapshot> SNAPSHOTS = new ArrayList<>();
    private static final List<PlayerDodgeGhost> PLAYER_GHOSTS = new ArrayList<>();
    private static final List<WindRibbonSample> WIND_RIBBON = new ArrayList<>();
    private static final long WIND_RIBBON_LIFE_NANOS = 460_000_000L;

    private GeoAfterimageManager() {
    }

    public static void add(Vec3 pos, float yawDeg, int color, int durationTicks) {
        if (SNAPSHOTS.size() > 24) SNAPSHOTS.remove(0);
        SNAPSHOTS.add(new Snapshot(pos, yawDeg, color, durationTicks));
    }

    /** 写入一个丝滑淡入、柔顺消散的玩家闪身残影（保留旧签名兼容季沧癸）。 */
    public static void addPlayerDodge(Vec3 pos, Vec3 driftDir, float yawDeg,
                                      float leanBackRad, float sideLeanRad, float dodgePhase,
                                      int color, float peakAlpha, float durationSec) {
        if (PLAYER_GHOSTS.size() > 14) PLAYER_GHOSTS.remove(0);
        PLAYER_GHOSTS.add(new PlayerDodgeGhost(
                pos, driftDir, yawDeg, leanBackRad, sideLeanRad, dodgePhase, color, peakAlpha, durationSec, null, 0.0F));
    }

    /** 写入精确复制玩家当前 6 块 HumanoidModel 骨骼姿态的残影（严格对齐真实动作，零碎块错姿）。 */
    public static void addPlayerDodgePosed(Vec3 pos, Vec3 driftDir, float yawDeg, float bodyPitchDeg,
                                           float[][] exactParts, int color, float peakAlpha, float durationSec) {
        if (PLAYER_GHOSTS.size() > 6) PLAYER_GHOSTS.remove(0);
        PLAYER_GHOSTS.add(new PlayerDodgeGhost(
                pos, driftDir, yawDeg, 0.0F, 0.0F, 0.0F, color, peakAlpha, durationSec, exactParts, bodyPitchDeg));
    }

    /** 采样一条跟随玩家闪身弧线的半透疾风气流丝带节点。 */
    public static void addDodgeRibbonSample(Vec3 upper, Vec3 lower) {
        long now = System.nanoTime();
        WIND_RIBBON.removeIf(s -> (now - s.bornNanos) > WIND_RIBBON_LIFE_NANOS);
        if (!WIND_RIBBON.isEmpty()) {
            WindRibbonSample last = WIND_RIBBON.get(WIND_RIBBON.size() - 1);
            if (last.upper.distanceToSqr(upper) < 0.035D) return;
        }
        if (WIND_RIBBON.size() > 36) WIND_RIBBON.remove(0);
        WIND_RIBBON.add(new WindRibbonSample(upper, lower, now));
    }

    public static void clearPlayerDodge() {
        PLAYER_GHOSTS.clear();
        WIND_RIBBON.clear();
    }

    public static boolean hasAfterimages() {
        return !SNAPSHOTS.isEmpty() || !PLAYER_GHOSTS.isEmpty() || WIND_RIBBON.size() >= 2;
    }

    public static void clear() {
        SNAPSHOTS.clear();
        PLAYER_GHOSTS.clear();
        WIND_RIBBON.clear();
    }

    public static void render(Vec3 cam, long now) {
        if (!hasAfterimages()) return;
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        boolean any = false;

        // ---- 1. 季沧癸 1.4x 瞬身骨骼残影（平滑淡入 + 柔顺二次淡出 + 脚底柔化）----
        Iterator<Snapshot> it = SNAPSHOTS.iterator();
        while (it.hasNext()) {
            Snapshot s = it.next();
            float t = (now - s.bornNanos) / 1.0E9F / s.durationSec;
            if (t >= 1.0F) {
                it.remove();
                continue;
            }
            any = true;
            float fadeIn = smoothstep(0.0F, 0.16F, t);
            float fadeOut = (1.0F - t) * (1.0F - t);
            float a = fadeIn * fadeOut * 0.44F;
            if (a <= 0.003F) continue;
            float r = ((s.color >> 16) & 0xFF) / 255.0F;
            float g = ((s.color >> 8) & 0xFF) / 255.0F;
            float b = (s.color & 0xFF) / 255.0F;
            float expand = 1.0F + t * 0.045F;

            Matrix4f pose = new Matrix4f()
                    .translate((float) (s.pos.x - cam.x), (float) (s.pos.y - cam.y + t * 0.06F), (float) (s.pos.z - cam.z))
                    .rotateY((float) Math.toRadians(180.0F - s.yawDeg))
                    .scale(expand, 1.0F + t * 0.025F, expand);

            drawGradBox(buf, pose, -0.35F, 2.10F, -0.35F, 0.35F, 2.80F, 0.35F, r, g, b, a * 0.92F, a * 1.05F);
            drawGradBox(buf, pose, -0.35F, 1.05F, -0.18F, 0.35F, 2.10F, 0.18F, r, g, b, a * 0.72F, a * 1.02F);
            drawGradBox(buf, pose, -0.70F, 1.45F, -0.65F, -0.35F, 1.85F, 0.10F, r, g, b, a * 0.85F, a * 1.15F);
            drawGradBox(buf, pose, 0.35F, 1.15F, -0.10F, 0.70F, 1.95F, 0.45F, r, g, b, a * 0.72F, a * 1.00F);
            drawGradBox(buf, pose, 0.48F, 1.25F, 0.25F, 0.68F, 1.65F, 2.55F, 0.96F, 1.0F, 0.98F, a * 0.85F, a * 1.22F);
            drawGradBox(buf, pose, -0.34F, 0.02F, -0.36F, -0.02F, 1.05F, 0.04F, r, g, b, a * 0.12F, a * 0.72F);
            drawGradBox(buf, pose, 0.02F, 0.02F, 0.02F, 0.34F, 1.05F, 0.42F, r, g, b, a * 0.12F, a * 0.72F);
        }

        // ---- 2. 玩家闪身躲开柔顺双层残影（自然淡入淡出、无硬盖章感、同步闪避姿态）----
        Iterator<PlayerDodgeGhost> pit = PLAYER_GHOSTS.iterator();
        while (pit.hasNext()) {
            PlayerDodgeGhost g = pit.next();
            float t = (now - g.bornNanos) / 1.0E9F / g.durationSec;
            if (t >= 1.0F) {
                pit.remove();
                continue;
            }
            // 快速丝滑淡入（0 -> 0.18）+ 绵长指数羽化淡出，杜绝硬生生“写出来”一块僵硬方块
            float fadeIn = smoothstep(0.0F, 0.18F, t);
            float fadeOut = (float) Math.pow(1.0F - t, 2.25F);
            float a = fadeIn * fadeOut * g.peakAlpha;
            if (a <= 0.003F) continue;
            any = true;

            float cr = ((g.color >> 16) & 0xFF) / 255.0F;
            float cg = ((g.color >> 8) & 0xFF) / 255.0F;
            float cb = (g.color & 0xFF) / 255.0F;
            // 随消散微微向速度反向飘散并轻微虚化胀开，呈现空气残像质感
            float drift = t * 0.22F;
            float expand = 1.0F + t * 0.085F;
            float ox = (float) (g.pos.x + g.driftDir.x * drift - cam.x);
            float oy = (float) (g.pos.y + g.driftDir.y * drift * 0.4F + t * 0.03F - cam.y);
            float oz = (float) (g.pos.z + g.driftDir.z * drift - cam.z);

            if (g.exactParts != null && g.exactParts.length == 6) {
                // Exact 1:1 HumanoidModel snapshot (zero dummy pose, zero fragmented inner core boxes!)
                Matrix4f base = new Matrix4f()
                        .translate(ox, oy, oz)
                        .rotateY((float) Math.toRadians(180.0F - g.yawDeg));
                if (Math.abs(g.bodyPitchDeg) > 0.05F) {
                    float pr = (float) Math.toRadians(g.bodyPitchDeg);
                    base.translate(0.0F, 0.34F * Mth.sin(pr), 0.0F).rotateX(pr);
                }
                base.translate(0.0F, 1.501F * 0.9375F, 0.0F).scale(-0.9375F / 16.0F, -0.9375F / 16.0F, 0.9375F / 16.0F);
                // {head, body, rightArm, leftArm, rightLeg, leftLeg}
                float[][] boxes = {
                    {-4.0F, -8.0F, -4.0F,  4.0F,  0.0F,  4.0F, 0.72F, 0.96F}, // head
                    {-4.0F,  0.0F, -2.0F,  4.0F, 12.0F,  2.0F, 0.92F, 0.56F}, // body (top brighter)
                    {-3.0F, -2.0F, -2.0F,  1.0F, 10.0F,  2.0F, 0.88F, 0.46F}, // rightArm
                    {-1.0F, -2.0F, -2.0F,  3.0F, 10.0F,  2.0F, 0.88F, 0.46F}, // leftArm
                    {-2.0F,  0.0F, -2.0F,  2.0F, 12.0F,  2.0F, 0.54F, 0.08F}, // rightLeg (ankle fades softly)
                    {-2.0F,  0.0F, -2.0F,  2.0F, 12.0F,  2.0F, 0.54F, 0.08F}, // leftLeg
                };
                for (int pi = 0; pi < 6; pi++) {
                    float[] p = g.exactParts[pi];
                    float[] b = boxes[pi];
                    Matrix4f pm = new Matrix4f(base)
                            .translate(p[0], p[1], p[2])
                            .rotateZ(p[5]).rotateY(p[4]).rotateX(p[3]);
                    // Note: local Y points DOWN in HumanoidModel, so y1 is lower (ankle/hand) and y0 is higher (head/shoulder)!
                    drawGradBox(buf, pm, b[0], b[1], b[2], b[3], b[4], b[5], cr, cg, cb, a * b[6], a * b[7]);
                }
                continue;
            }

            Matrix4f basePose = new Matrix4f()
                    .translate(ox, oy, oz)
                    .rotateY((float) Math.toRadians(180.0F - g.yawDeg))
                    .rotateZ(g.sideLeanRad)
                    .rotateX(g.leanBackRad)
                    .scale(expand, 1.0F + t * 0.03F, expand);

            // 1.0x 真实玩家体态（面朝 -Z 时右=+X、左=-X；rotateX(+θ) 将 -Y 肢体向前摆向 -Z，严格对齐 HumanoidModel 闪避姿态）
            float stride = Mth.sin(g.dodgePhase * Mth.PI) * 0.20F;
            // 头部（顶亮底柔）
            drawGradBox(buf, basePose, -0.22F, 1.44F, -0.22F, 0.22F, 1.86F, 0.22F, cr, cg, cb, a * 0.65F, a * 0.96F);
            // 躯干
            drawGradBox(buf, basePose, -0.23F, 0.72F, -0.12F, 0.23F, 1.44F, 0.12F, cr, cg, cb, a * 0.48F, a * 0.94F);
            // 护胸微屈右臂（+X 侧向前抬起护胸）
            Matrix4f rArm = new Matrix4f(basePose).translate(0.31F, 1.38F, 0.0F)
                    .rotateX(0.86F).rotateZ(-0.24F);
            drawGradBox(buf, rArm, -0.10F, -0.62F, -0.10F, 0.10F, 0.04F, 0.10F, cr, cg, cb, a * 0.42F, a * 0.88F);
            // 后摆平衡左臂（-X 侧向后展开平衡）
            Matrix4f lArm = new Matrix4f(basePose).translate(-0.31F, 1.38F, 0.0F)
                    .rotateX(-0.56F).rotateZ(0.30F);
            drawGradBox(buf, lArm, -0.10F, -0.62F, -0.10F, 0.10F, 0.04F, 0.10F, cr, cg, cb, a * 0.40F, a * 0.85F);
            // 闪步双腿（脚踝淡至 0.04，与地面/空中衔接自然不突兀）
            Matrix4f rLeg = new Matrix4f(basePose).translate(0.12F, 0.72F, 0.0F)
                    .rotateX(0.42F + stride);
            drawGradBox(buf, rLeg, -0.10F, -0.70F, -0.10F, 0.10F, 0.02F, 0.10F, cr, cg, cb, a * 0.04F, a * 0.56F);
            Matrix4f lLeg = new Matrix4f(basePose).translate(-0.12F, 0.72F, 0.0F)
                    .rotateX(-0.34F - stride * 0.8F);
            drawGradBox(buf, lLeg, -0.10F, -0.70F, -0.10F, 0.10F, 0.02F, 0.10F, cr, cg, cb, a * 0.04F, a * 0.54F);

            // 内层纤细银白核心微光（增加透明空气层次，避免单色块感）
            float coreA = a * 0.45F * (1.0F - t * 0.5F);
            drawGradBox(buf, basePose, -0.15F, 0.88F, -0.07F, 0.15F, 1.40F, 0.07F, 0.94F, 0.99F, 1.00F, coreA * 0.35F, coreA);
        }

        // ---- 3. 伴随玩家闪身弧线的柔顺疾风气流丝带 ----
        WIND_RIBBON.removeIf(s -> (now - s.bornNanos) > WIND_RIBBON_LIFE_NANOS);
        if (WIND_RIBBON.size() >= 2) {
            any = true;
            Matrix4f id = new Matrix4f();
            int n = WIND_RIBBON.size();
            for (int i = 0; i < n - 1; i++) {
                WindRibbonSample s0 = WIND_RIBBON.get(i);
                WindRibbonSample s1 = WIND_RIBBON.get(i + 1);
                if (s0.upper.distanceToSqr(s1.upper) > 9.0D) continue;

                float age0 = Mth.clamp((now - s0.bornNanos) / (float) WIND_RIBBON_LIFE_NANOS, 0.0F, 1.0F);
                float age1 = Mth.clamp((now - s1.bornNanos) / (float) WIND_RIBBON_LIFE_NANOS, 0.0F, 1.0F);
                float u0 = i / (float) (n - 1);
                float u1 = (i + 1) / (float) (n - 1);
                // 尾端与头端双端羽化，彻底避免丝带平切
                float env0 = smoothstep(0.0F, 0.20F, u0) * smoothstep(1.0F, 0.86F, u0) * (1.0F - age0) * (1.0F - age0);
                float env1 = smoothstep(0.0F, 0.20F, u1) * smoothstep(1.0F, 0.86F, u1) * (1.0F - age1) * (1.0F - age1);
                float a0 = env0 * 0.34F;
                float a1 = env1 * 0.34F;
                if (a0 <= 0.002F && a1 <= 0.002F) continue;

                // 上缘清冷月白、下缘半透苍青气流
                float r0 = 0.78F, g0 = 0.94F, b0 = 1.00F;
                float rL = 0.56F, gL = 0.84F, bL = 0.98F;
                v(buf, id, s0.upper, cam, r0, g0, b0, a0);
                v(buf, id, s0.lower, cam, rL, gL, bL, a0 * 0.25F);
                v(buf, id, s1.lower, cam, rL, gL, bL, a1 * 0.25F);

                v(buf, id, s0.upper, cam, r0, g0, b0, a0);
                v(buf, id, s1.lower, cam, rL, gL, bL, a1 * 0.25F);
                v(buf, id, s1.upper, cam, r0, g0, b0, a1);
            }
        }

        if (any) {
            MeshData mesh = buf.build();
            if (mesh != null) BufferUploader.drawWithShader(mesh);
        }
    }

    private static float smoothstep(float e0, float e1, float x) {
        if (Math.abs(e1 - e0) < 1.0E-5F) return x >= e1 ? 1.0F : 0.0F;
        float t = Mth.clamp((x - e0) / (e1 - e0), 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    private static void v(BufferBuilder buf, Matrix4f id, Vec3 p, Vec3 cam,
                          float r, float g, float b, float a) {
        buf.addVertex(id, (float) (p.x - cam.x), (float) (p.y - cam.y), (float) (p.z - cam.z))
                .setColor(r, g, b, a);
    }

    /** 纵向透明度渐变立方体：底部 aBot -> 顶部 aTop，消除呆板实色盒边界感。 */
    private static void drawGradBox(BufferBuilder buf, Matrix4f m,
                                    float x0, float y0, float z0, float x1, float y1, float z1,
                                    float r, float g, float b, float aBot, float aTop) {
        faceGrad(buf, m, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r, g, b, aBot, aTop);
        faceGrad(buf, m, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, r, g, b, aBot, aTop);
        faceGrad(buf, m, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r, g, b, aBot, aTop);
        faceGrad(buf, m, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, r, g, b, aBot, aTop);
        faceGrad(buf, m, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, r, g, b, aTop, aTop);
        faceGrad(buf, m, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r, g, b, aBot, aBot);
    }

    private static void faceGrad(BufferBuilder buf, Matrix4f m,
                                 float x0, float y0, float z0,
                                 float x1, float y1, float z1,
                                 float x2, float y2, float z2,
                                 float x3, float y3, float z3,
                                 float r, float g, float b, float a01, float a23) {
        Vector3f v0 = m.transformPosition(new Vector3f(x0, y0, z0));
        Vector3f v1 = m.transformPosition(new Vector3f(x1, y1, z1));
        Vector3f v2 = m.transformPosition(new Vector3f(x2, y2, z2));
        Vector3f v3 = m.transformPosition(new Vector3f(x3, y3, z3));
        Matrix4f id = new Matrix4f();
        buf.addVertex(id, v0.x, v0.y, v0.z).setColor(r, g, b, a01);
        buf.addVertex(id, v1.x, v1.y, v1.z).setColor(r, g, b, a01);
        buf.addVertex(id, v2.x, v2.y, v2.z).setColor(r, g, b, a23);
        buf.addVertex(id, v0.x, v0.y, v0.z).setColor(r, g, b, a01);
        buf.addVertex(id, v2.x, v2.y, v2.z).setColor(r, g, b, a23);
        buf.addVertex(id, v3.x, v3.y, v3.z).setColor(r, g, b, a23);
    }
}
