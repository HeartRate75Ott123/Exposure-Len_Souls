package com.plumejade.lensouls.wenjing.client.vfx;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.plumejade.lensouls.wenjing.client.shader.WenJingShaders;
import com.plumejade.lensouls.wenjing.entity.PhantomWolfEntity;
import com.plumejade.lensouls.wenjing.entity.WenJingBarrageEntity;
import com.plumejade.lensouls.wenjing.entity.WenJingBoltEntity;
import com.plumejade.lensouls.wenjing.entity.WenJingDroneEntity;
import com.plumejade.lensouls.wenjing.entity.WenJingEntity;
import com.plumejade.lensouls.wenjing.network.WenJingVfxKind;
import com.plumejade.lensouls.wenjing.network.WenJingVfxPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * 文镜世界空间 3A 级 GLSL 多通道特效总渲染器（{@code RenderLevelStageEvent.AFTER_LEVEL}，原生与 Iris 光影双兼容）：
 * <ol>
 *   <li><b>Pass 1（{@code wenjing_holo_ghost}）</b>：真实骨骼快照菲涅尔全息残影（边缘电光描边 + 扫描线 + 体素消融）；</li>
 *   <li><b>Pass 2（{@code wenjing_barrage_orb}）</b>：单次批处理 500+ 菱形晶体辉光弹幕、推进器等离子核心、磁浮能量链节点；</li>
 *   <li><b>Pass 3（{@code wenjing_plasma_beam}）</b>：连续平滑横扫【矩阵斩舰炮】、轨道炮、处决螺旋光束、符文能量柱、无人机激光瞄准线；</li>
 *   <li><b>Pass 4（{@code wenjing_arcane_sigil}）</b>：常驻全息典籍/构造体齿轮/星盘法阵、护盾六角罩、坠星冲击波、折点锁定菱环、猩红处决锁敌阵；</li>
 *   <li><b>Pass 5（{@code wenjing_ribbon_trail}）</b>：背包双推进器实时尾焰与弯曲流光尾迹、高压锯齿钩锁电弧索、折线光矢与幽灵流光狼极速残带。</li>
 * </ol>
 */
public final class WenJingWorldVfx {

    private static final class TransientFx {
        final WenJingVfxKind kind;
        final Vec3 pos;
        final Vec3 endPos;
        final float scale;
        final int color;
        final float durationSec;
        final int extraInt;
        final long bornNanos;

        TransientFx(WenJingVfxPayload p) {
            this.kind = p.kind();
            this.pos = p.pos();
            this.endPos = p.endPos();
            this.scale = p.scale();
            this.color = p.color() != 0 ? p.color() : 0x00F0FF;
            this.durationSec = Math.max(0.16F, p.durationTicks() / 20.0F);
            this.extraInt = p.extraInt();
            this.bornNanos = System.nanoTime();
        }
    }

    /** 连续平滑追踪【矩阵斩舰炮】状态（合并服务端每 2t 发包为 60fps 无闪烁连续光束 + 3s 地面连续灼烧线）。 */
    private static final class SweepingCannonTrack {
        Vec3 prevStart, prevEnd;
        Vec3 targetStart, targetEnd;
        float scale;
        long lastUpdateNanos;
        long expireNanos;
    }

    private static final class ScorchSegment {
        final Vec3 a;
        final Vec3 b;
        final long bornNanos;

        ScorchSegment(Vec3 a, Vec3 b, long bornNanos) {
            this.a = a;
            this.b = b;
            this.bornNanos = bornNanos;
        }
    }

    private static final class TrailSample {
        final Vec3 pos;
        final long bornNanos;

        TrailSample(Vec3 pos, long bornNanos) {
            this.pos = pos;
            this.bornNanos = bornNanos;
        }
    }

    private static final Map<Integer, Map<String, Vec3>> LOCATOR_CACHE = new HashMap<>();
    private static final List<TransientFx> TRANSIENT = new ArrayList<>();
    private static final List<ScorchSegment> SCORCH_SEGMENTS = new ArrayList<>();
    private static final Map<Integer, Deque<TrailSample>> THRUSTER_TRAILS = new HashMap<>();
    private static final Map<Integer, Deque<TrailSample>> WOLF_TRAILS = new HashMap<>();
    private static SweepingCannonTrack activeSweepCannon = null;

    private static final long THRUSTER_TRAIL_LIFE_NS = 360_000_000L;
    private static final long WOLF_TRAIL_LIFE_NS = 320_000_000L;
    private static final long SCORCH_LIFE_NS = 3_000_000_000L;

    private static long shakeStartNanos;
    private static float shakeDurationSec;
    private static float shakeStrength;

    private static final Matrix4f ID = new Matrix4f();

    private WenJingWorldVfx() {
    }

    public static void updateEntityLocators(int entityId, Map<String, Vec3> locMap) {
        LOCATOR_CACHE.put(entityId, locMap);
    }

    public static Vec3 getLocator(int entityId, String name, Vec3 fallback) {
        Map<String, Vec3> m = LOCATOR_CACHE.get(entityId);
        if (m == null) return fallback;
        Vec3 v = m.get(name);
        return v != null ? v : fallback;
    }

    public static void addTransient(WenJingVfxPayload payload) {
        if (payload.kind() == WenJingVfxKind.CAMERA_SHAKE) {
            triggerShake(payload.pos(), payload.scale(), payload.durationTicks());
            return;
        }
        // 三阶段【矩阵斩舰炮】（extraInt == 1）：接入平滑连续追踪，消除 2t 闪烁断层！
        if (payload.kind() == WenJingVfxKind.RAILGUN_BEAM && payload.extraInt() == 1) {
            long now = System.nanoTime();
            if (activeSweepCannon == null || now > activeSweepCannon.expireNanos) {
                activeSweepCannon = new SweepingCannonTrack();
                activeSweepCannon.prevStart = payload.pos();
                activeSweepCannon.prevEnd = payload.endPos();
            } else {
                activeSweepCannon.prevStart = activeSweepCannon.targetStart;
                activeSweepCannon.prevEnd = activeSweepCannon.targetEnd;
            }
            activeSweepCannon.targetStart = payload.pos();
            activeSweepCannon.targetEnd = payload.endPos();
            activeSweepCannon.scale = payload.scale();
            activeSweepCannon.lastUpdateNanos = now;
            activeSweepCannon.expireNanos = now + 260_000_000L;
            // 在地面生成连续平滑的灼烧光带（替代杂乱重叠的地面圆圈）
            Vec3 gs = new Vec3(payload.pos().x, payload.pos().y - 1.72D, payload.pos().z);
            Vec3 ge = new Vec3(payload.endPos().x, payload.pos().y - 1.72D, payload.endPos().z);
            Vec3 gDir = ge.subtract(gs);
            if (gDir.lengthSqr() > 4.0D) {
                Vec3 gn = gDir.normalize();
                if (SCORCH_SEGMENTS.size() > 24) SCORCH_SEGMENTS.remove(0);
                SCORCH_SEGMENTS.add(new ScorchSegment(gs.add(gn.scale(2.0D)), ge, now));
            }
            return;
        }
        if (TRANSIENT.size() > 72) TRANSIENT.remove(0);
        TRANSIENT.add(new TransientFx(payload));
    }

    public static void clear() {
        LOCATOR_CACHE.clear();
        TRANSIENT.clear();
        SCORCH_SEGMENTS.clear();
        THRUSTER_TRAILS.clear();
        WOLF_TRAILS.clear();
        activeSweepCannon = null;
        WenJingAfterimageManager.clear();
        shakeStrength = 0.0F;
        shakeDurationSec = 0.0F;
    }

    private static void triggerShake(Vec3 src, float strength, int durTicks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        double d = mc.player.position().distanceTo(src);
        if (d > 42.0D) return;
        float eff = strength * (float) Math.max(0.15D, 1.0D - d / 42.0D);
        if (eff >= shakeStrength * 0.5F || (System.nanoTime() - shakeStartNanos) / 1.0E9F > shakeDurationSec) {
            shakeStartNanos = System.nanoTime();
            shakeDurationSec = Math.max(0.2F, durTicks / 20.0F);
            shakeStrength = Math.min(2.0F, eff);
        }
    }

    public static float[] sampleCameraShake() {
        if (shakeStrength <= 0.001F || shakeDurationSec <= 0.0F) return null;
        float elapsed = (System.nanoTime() - shakeStartNanos) / 1.0E9F;
        if (elapsed >= shakeDurationSec) {
            shakeStrength = 0.0F;
            return null;
        }
        float env = 1.0F - elapsed / shakeDurationSec;
        float amp = shakeStrength * env * env * 2.5F;
        return new float[]{
                (float) (Math.sin(elapsed * 56.0D) * amp),
                (float) (Math.cos(elapsed * 48.0D) * amp * 0.85F),
                (float) (Math.sin(elapsed * 64.0D + 1.0D) * amp)
        };
    }

    public static boolean wantsRender(ClientLevel level) {
        if (!TRANSIENT.isEmpty() || !SCORCH_SEGMENTS.isEmpty() || activeSweepCannon != null || WenJingAfterimageManager.hasSnapshots()) return true;
        for (Entity e : level.entitiesForRendering()) {
            if (e instanceof WenJingBarrageEntity || e instanceof WenJingEntity
                    || e instanceof WenJingDroneEntity || e instanceof PhantomWolfEntity
                    || e instanceof WenJingBoltEntity) {
                return true;
            }
        }
        return false;
    }

    // =========================================================================
    //  主渲染管线（5 套 3A GLSL 着色器分通道批处理）
    // =========================================================================

    public static void renderAll(ClientLevel level, Vec3 cam, float partialTick) {
        long now = System.nanoTime();
        float timeSec = (now % 1_000_000_000_000L) / 1.0E9F;

        // 收集活跃实体分类，避免重复遍历
        List<WenJingEntity> bosses = new ArrayList<>(2);
        List<WenJingBarrageEntity> barrages = new ArrayList<>(8);
        List<WenJingDroneEntity> drones = new ArrayList<>(12);
        List<PhantomWolfEntity> wolves = new ArrayList<>(8);
        List<WenJingBoltEntity> bolts = new ArrayList<>(24);
        for (Entity e : level.entitiesForRendering()) {
            if (e instanceof WenJingEntity b && b.isAlive()) bosses.add(b);
            else if (e instanceof WenJingBarrageEntity br) barrages.add(br);
            else if (e instanceof WenJingDroneEntity d && d.isAlive()) drones.add(d);
            else if (e instanceof PhantomWolfEntity w && w.isAlive()) wolves.add(w);
            else if (e instanceof WenJingBoltEntity bt && bt.isAlive()) bolts.add(bt);
        }

        // 更新推进器 & 幽灵流光狼的实时丝带采样历史
        updateMotionTrails(bosses, wolves, partialTick, now);

        // 清理过期瞬时特效
        TRANSIENT.removeIf(fx -> (now - fx.bornNanos) / 1.0E9F >= fx.durationSec);
        SCORCH_SEGMENTS.removeIf(s -> (now - s.bornNanos) > SCORCH_LIFE_NS);
        if (activeSweepCannon != null && now > activeSweepCannon.expireNanos) {
            activeSweepCannon = null;
        }

        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();

        // 相机右/上基向量（用于 360° 精准面向摄像机的晶体辉光公告牌）
        var camObj = Minecraft.getInstance().gameRenderer.getMainCamera();
        Vec3 camRight = new Vec3(camObj.getLeftVector()).scale(-1.0D);
        Vec3 camUp = new Vec3(camObj.getUpVector());

        // ---- Pass 1a: 真视角菲涅尔全息残影（wenjing_holo_ghost, 标准混合 + 背面剔除防过曝）----
        WenJingAfterimageManager.render(cam, now, timeSec);

        // ---- Pass 1b: 3D 立体八棱菲涅尔护盾罩（wenjing_holo_ghost Mode 3, 替换丑陋的 2D 网格球）----
        renderShieldDomePass(bosses, cam, partialTick, timeSec);

        // ---- Pass 2: 晶体辉光弹幕 / 纯着色器光弹弹头 / 推进喷口核 / 磁浮链 / 书典环绕微粒 ----
        renderOrbPass(level, bosses, barrages, drones, wolves, bolts, cam, camRight, camUp, partialTick, now, timeSec);

        // ---- Pass 3: 纯着色器高速光弹体 / 3D 黄金速构线框 / 斩舰炮 / 轨道炮 / 处决弹 / 符文柱 / 灼烧线 ----
        renderBeamPass(level, bosses, drones, bolts, cam, partialTick, now, timeSec);

        // ---- Pass 4: 秘仪齿轮法阵 / 坠星冲击波 / 炮口加速环 / 猩红锁敌阵（平滑连续，零碎断）----
        renderSigilPass(bosses, wolves, cam, camRight, camUp, partialTick, now, timeSec);

        // ---- Pass 5: 双推进器尾焰丝带 / 高压钩锁电弧索 / 光矢与流光狼残带（wenjing_ribbon_trail）----
        renderRibbonPass(level, bosses, barrages, wolves, cam, partialTick, now, timeSec);

        RenderSystem.defaultBlendFunc();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
    }

    // -------------------------------------------------------------------------
    //  轨迹历史采样（背包双推进器 + 幽灵流光狼）
    // -------------------------------------------------------------------------

    private static void updateMotionTrails(List<WenJingEntity> bosses, List<PhantomWolfEntity> wolves,
                                           float partialTick, long now) {
        for (WenJingEntity boss : bosses) {
            Vec3 bp = boss.getPosition(partialTick);
            Vec3 thL = getLocator(boss.getId(), "loc_thruster_L", bp.add(-0.22, 0.85, 0.32));
            Vec3 thR = getLocator(boss.getId(), "loc_thruster_R", bp.add(0.22, 0.85, 0.32));
            pushTrailSample(THRUSTER_TRAILS, boss.getId() * 2, thL, now, THRUSTER_TRAIL_LIFE_NS, 0.012D, 22);
            pushTrailSample(THRUSTER_TRAILS, boss.getId() * 2 + 1, thR, now, THRUSTER_TRAIL_LIFE_NS, 0.012D, 22);
        }
        for (PhantomWolfEntity wolf : wolves) {
            Vec3 wp = wolf.getPosition(partialTick).add(0.0D, 0.42D, 0.0D);
            pushTrailSample(WOLF_TRAILS, wolf.getId(), wp, now, WOLF_TRAIL_LIFE_NS, 0.02D, 18);
        }
        THRUSTER_TRAILS.values().removeIf(q -> {
            q.removeIf(s -> (now - s.bornNanos) > THRUSTER_TRAIL_LIFE_NS);
            return q.isEmpty();
        });
        WOLF_TRAILS.values().removeIf(q -> {
            q.removeIf(s -> (now - s.bornNanos) > WOLF_TRAIL_LIFE_NS);
            return q.isEmpty();
        });
    }

    private static void pushTrailSample(Map<Integer, Deque<TrailSample>> map, int key, Vec3 pos,
                                        long now, long lifeNs, double minDistSq, int maxSamples) {
        Deque<TrailSample> dq = map.computeIfAbsent(key, k -> new ArrayDeque<>(maxSamples + 2));
        while (!dq.isEmpty() && (now - dq.peekFirst().bornNanos) > lifeNs) dq.removeFirst();
        if (!dq.isEmpty()) {
            double d2 = dq.peekLast().pos.distanceToSqr(pos);
            if (d2 > 28.0D) {
                dq.clear(); // 瞬步跨距超过 5 格时断尾防拉扯直线
            } else if (d2 < minDistSq) {
                return;
            }
        }
        if (dq.size() >= maxSamples) dq.removeFirst();
        dq.addLast(new TrailSample(pos, now));
    }

    // -------------------------------------------------------------------------
    //  Pass 1b: 3D 立体八棱菲涅尔护盾罩（wenjing_holo_ghost Mode 3, 顶底柔化绝不切地！）
    // -------------------------------------------------------------------------

    private static void renderShieldDomePass(List<WenJingEntity> bosses, Vec3 cam, float partialTick, float timeSec) {
        ShaderInstance shader = WenJingShaders.holoGhostShader;
        if (shader == null) return;
        boolean anyShield = false;
        for (WenJingEntity b : bosses) {
            if (b.isShieldActive()) { anyShield = true; break; }
        }
        if (!anyShield) return;

        RenderSystem.defaultBlendFunc();
        RenderSystem.enableCull();
        WenJingShaders.setUniform(shader, "Time", timeSec);
        WenJingShaders.setUniform(shader, "Progress", 0.0F);
        WenJingShaders.setUniform(shader, "Mode", 3.0F);
        WenJingShaders.setUniform(shader, "Intensity", 1.05F);
        RenderSystem.setShader(() -> shader);

        BufferBuilder buf = Tesselator.getInstance().begin(
                VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL);
        final int sides = 8;
        for (WenJingEntity boss : bosses) {
            if (!boss.isShieldActive()) continue;
            Vec3 bp = boss.getPosition(partialTick).subtract(cam);
            float rad = boss.getPhase() >= 3 ? 2.05F : 1.32F;
            float yBot = 0.16F;
            float yTop = boss.getPhase() >= 3 ? 2.95F : 2.38F;
            float spin = timeSec * 0.45F;

            for (int i = 0; i < sides; i++) {
                float a0 = spin + i * (Mth.TWO_PI / sides);
                float a1 = spin + (i + 1) * (Mth.TWO_PI / sides);
                float mid = (a0 + a1) * 0.5F;
                float nx = Mth.cos(mid);
                float nz = Mth.sin(mid);

                float x0 = (float) bp.x + Mth.cos(a0) * rad;
                float z0 = (float) bp.z + Mth.sin(a0) * rad;
                float x1 = (float) bp.x + Mth.cos(a1) * rad;
                float z1 = (float) bp.z + Mth.sin(a1) * rad;
                float yb = (float) bp.y + yBot;
                float yt = (float) bp.y + yTop;

                // 逆时针外向绕序（配合 enableCull 仅渲染外表面，清透利落）
                buf.addVertex(ID, x0, yb, z0).setUv(0.0F, 0.0F).setColor(0.04F, 0.88F, 1.0F, 0.72F).setNormal(nx, 0.0F, nz);
                buf.addVertex(ID, x0, yt, z0).setUv(0.0F, 1.0F).setColor(0.04F, 0.88F, 1.0F, 0.72F).setNormal(nx, 0.0F, nz);
                buf.addVertex(ID, x1, yt, z1).setUv(1.0F, 1.0F).setColor(0.04F, 0.88F, 1.0F, 0.72F).setNormal(nx, 0.0F, nz);

                buf.addVertex(ID, x0, yb, z0).setUv(0.0F, 0.0F).setColor(0.04F, 0.88F, 1.0F, 0.72F).setNormal(nx, 0.0F, nz);
                buf.addVertex(ID, x1, yt, z1).setUv(1.0F, 1.0F).setColor(0.04F, 0.88F, 1.0F, 0.72F).setNormal(nx, 0.0F, nz);
                buf.addVertex(ID, x1, yb, z1).setUv(1.0F, 0.0F).setColor(0.04F, 0.88F, 1.0F, 0.72F).setNormal(nx, 0.0F, nz);
            }
        }
        MeshData mesh = buf.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
        RenderSystem.disableCull();
    }

    // -------------------------------------------------------------------------
    //  Pass 2: wenjing_barrage_orb — 500+ 晶体弹幕 / 纯着色器光弹核心 / 磁浮链 / 喷口核心
    // -------------------------------------------------------------------------

    private static void renderOrbPass(ClientLevel level, List<WenJingEntity> bosses,
                                      List<WenJingBarrageEntity> barrages,
                                      List<WenJingDroneEntity> drones,
                                      List<PhantomWolfEntity> wolves,
                                      List<WenJingBoltEntity> bolts,
                                      Vec3 cam, Vec3 camRight, Vec3 camUp,
                                      float partialTick, long now, float timeSec) {
        setAdditiveBlend();
        ShaderInstance shader = WenJingShaders.barrageOrbShader;
        if (shader != null) {
            WenJingShaders.setUniform(shader, "Time", timeSec);
            WenJingShaders.setUniform(shader, "Intensity", 1.14F);
            RenderSystem.setShader(() -> shader);
        } else {
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        }

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
        boolean any = false;

        // 2a. 全部几何弹幕（花瓣双螺旋 + 正弦波幕墙 + 折线光矢耀斑弹头）
        for (WenJingBarrageEntity barrage : barrages) {
            int mode = barrage.getMode();
            for (WenJingBarrageEntity.Bullet b : barrage.getBullets()) {
                if (!b.alive) continue;
                any = true;
                double bx = Mth.lerp(partialTick, b.prevX, b.x) - cam.x;
                double by = Mth.lerp(partialTick, b.prevY, b.y) - cam.y;
                double bz = Mth.lerp(partialTick, b.prevZ, b.z) - cam.z;
                float r = ((b.color >> 16) & 0xFF) / 255.0F;
                float g = ((b.color >> 8) & 0xFF) / 255.0F;
                float bl = (b.color & 0xFF) / 255.0F;

                float spin = mode == WenJingBarrageEntity.MODE_DUAL_HELIX_PETAL
                        ? (timeSec * 4.5F + b.age * 0.25F)
                        : (timeSec * 2.4F + b.phaseOffset);
                float visR = b.visualRadius * (mode == WenJingBarrageEntity.MODE_DOGLEG_LANCES ? 1.45F : 1.85F);
                drawBillboardQuad(buf, new Vec3(bx, by, bz), camRight, camUp, visR, spin, r, g, bl, 0.94F);
            }
        }

        // 2a2. 纯着色器高速光弹弹头辉斑（取代老版方块盒子光弹！）
        for (WenJingBoltEntity bolt : bolts) {
            Vec3 bp = bolt.getPosition(partialTick).subtract(cam);
            int col = bolt.getBoltColor();
            float r = ((col >> 16) & 0xFF) / 255.0F;
            float g = ((col >> 8) & 0xFF) / 255.0F;
            float bl = (col & 0xFF) / 255.0F;
            boolean exec = bolt.getBoltKind() == WenJingBoltEntity.KIND_EXECUTION;
            float rad = exec ? 0.34F : 0.19F;
            drawBillboardQuad(buf, bp, camRight, camUp, rad, timeSec * 10.0F + bolt.getId(), r, g, bl, 0.96F);
            any = true;
        }

        // 2a3. 全息速构 3D 黄金八面体线框的 6 枚顶点光核
        for (TransientFx fx : TRANSIENT) {
            if (fx.kind != WenJingVfxKind.HOLO_WIREFRAME_BUILD) continue;
            float t = Mth.clamp((now - fx.bornNanos) / 1.0E9F / fx.durationSec, 0.0F, 1.0F);
            float fade = (1.0F - t) * smoothstep01(0.0F, 0.15F, t);
            float rad = Mth.lerp(t, 1.10F, 0.44F) * fx.scale;
            Vec3 c = fx.pos.subtract(cam);
            float ang = timeSec * 2.4F;
            Vec3[] verts = octahedronVertices(c, rad, ang);
            for (Vec3 v : verts) {
                drawBillboardQuad(buf, v, camRight, camUp, 0.12F * (1.0F - t * 0.4F), timeSec * 6.0F, 1.0F, 0.84F, 0.22F, 0.85F * fade);
            }
            any = true;
        }

        // 2b. Boss 双推进器等离子核心焰球 + 一/二阶段书典外围微光粒子 + 三阶段磁浮肩部能量链节点
        for (WenJingEntity boss : bosses) {
            Vec3 bp = boss.getPosition(partialTick);
            float pulse = 0.85F + 0.18F * Mth.sin(timeSec * 16.0F);
            Vec3 thL = getLocator(boss.getId(), "loc_thruster_L", bp.add(-0.22, 0.85, 0.32)).subtract(cam);
            Vec3 thR = getLocator(boss.getId(), "loc_thruster_R", bp.add(0.22, 0.85, 0.32)).subtract(cam);
            float jetR = (boss.isVaulting() || boss.getDeltaMovement().horizontalDistanceSqr() > 0.01 ? 0.24F : 0.15F) * pulse;
            drawBillboardQuad(buf, thL, camRight, camUp, jetR, timeSec * 6.0F, 0.0F, 0.90F, 1.0F, 0.84F);
            drawBillboardQuad(buf, thR, camRight, camUp, jetR, -timeSec * 6.0F, 0.0F, 0.90F, 1.0F, 0.84F);
            any = true;

            if (boss.getPhase() < 3 && !boss.isOverloaded()) {
                // 3 枚轻盈环绕全息典籍外围的青金演算微粒（零切穿书本的平面片！）
                Vec3 bookPos = getLocator(boss.getId(), "loc_book_center", bp.add(-0.45, 0.95, -0.45)).subtract(cam);
                for (int k = 0; k < 3; k++) {
                    float a = timeSec * 2.1F + k * (Mth.TWO_PI / 3.0F);
                    Vec3 mp = bookPos.add(Mth.cos(a) * 0.36D, 0.16D + Mth.sin(a * 1.5F) * 0.08D, Mth.sin(a) * 0.36D);
                    boolean isGold = (k == 1);
                    drawBillboardQuad(buf, mp, camRight, camUp, 0.075F, timeSec * 5.0F + k,
                            isGold ? 1.0F : 0.04F, isGold ? 0.84F : 0.92F, isGold ? 0.22F : 1.0F, 0.78F);
                }
            }

            if (boss.getConstructState() >= WenJingEntity.CONSTRUCT_ACTIVE) {
                Vec3 shR = getLocator(boss.getId(), "Right Arm", bp.add(0.4, 1.7, 0)).subtract(cam);
                Vec3 armR = getLocator(boss.getId(), "arm_cannon_r", bp.add(1.5, 1.8, 0)).subtract(cam);
                drawMagneticOrbChain(buf, shR, armR, camRight, camUp, 6, timeSec, 0.0F, 0.94F, 1.0F);

                Vec3 shL = getLocator(boss.getId(), "Left Arm", bp.add(-0.4, 1.7, 0)).subtract(cam);
                Vec3 armL = getLocator(boss.getId(), "arm_astrolabe_l", bp.add(-1.5, 1.8, 0)).subtract(cam);
                drawMagneticOrbChain(buf, shL, armL, camRight, camUp, 6, timeSec + 0.5F, 0.0F, 0.94F, 1.0F);

                // 三阶段重炮蓄力/横扫炮口聚能核
                if ("p3_sweeping_cannon".equals(boss.getActiveActionAnim())) {
                    Vec3 muzzle = getLocator(boss.getId(), "loc_cannon_muzzle", bp.add(1.0, 1.8, 0)).subtract(cam);
                    drawBillboardQuad(buf, muzzle, camRight, camUp, 0.68F * pulse, timeSec * 9.0F, 0.0F, 0.94F, 1.0F, 0.98F);
                    drawBillboardQuad(buf, muzzle, camRight, camUp, 0.42F * pulse, -timeSec * 12.0F, 1.0F, 0.83F, 0.15F, 0.92F);
                }
            }
        }

        // 2c. 护盾发生器能量连线节点 & 供能节点高光核
        for (WenJingDroneEntity drone : drones) {
            Vec3 dp = drone.getPosition(partialTick).add(0, 0.45, 0).subtract(cam);
            if (drone.getVariant() == WenJingDroneEntity.VARIANT_SHIELD) {
                Entity owner = level.getEntity(drone.getOwnerEntityId());
                if (owner != null && owner.isAlive()) {
                    Vec3 op = owner.getPosition(partialTick).add(0, 1.4, 0).subtract(cam);
                    drawMagneticOrbChain(buf, dp, op, camRight, camUp, 8, timeSec * 1.5F, 1.0F, 0.83F, 0.15F);
                    any = true;
                }
            } else if (drone.getVariant() == WenJingDroneEntity.VARIANT_ENERGY_NODE
                    || drone.getVariant() == WenJingDroneEntity.VARIANT_SIX_WING) {
                float p = 0.85F + 0.25F * Mth.sin(timeSec * 10.0F + drone.getId());
                drawBillboardQuad(buf, dp, camRight, camUp, 0.58F * p, timeSec * 4.0F, 0.0F, 0.94F, 1.0F, 0.80F);
                any = true;
            }
        }

        // 2d. 幽灵流光狼蓄力核心电光辉斑
        for (PhantomWolfEntity wolf : wolves) {
            if (wolf.getWolfState() == PhantomWolfEntity.STATE_CHARGE) {
                Vec3 wp = wolf.getPosition(partialTick).add(0, 0.45, 0).subtract(cam);
                float p = 0.75F + 0.35F * Mth.sin(timeSec * 26.0F);
                drawBillboardQuad(buf, wp, camRight, camUp, 0.62F * p, timeSec * 7.0F, 0.0F, 0.96F, 1.0F, 0.90F);
                any = true;
            }
        }

        if (any) {
            MeshData mesh = buf.build();
            if (mesh != null) BufferUploader.drawWithShader(mesh);
        }
    }

    // -------------------------------------------------------------------------
    //  Pass 3: wenjing_plasma_beam — 纯着色器光弹 / 3D 黄金速构线框 / 斩舰炮 / 轨道炮 / 符文柱 / 灼烧线
    // -------------------------------------------------------------------------

    private static void renderBeamPass(ClientLevel level, List<WenJingEntity> bosses,
                                       List<WenJingDroneEntity> drones,
                                       List<WenJingBoltEntity> bolts,
                                       Vec3 cam, float partialTick, long now, float timeSec) {
        setAdditiveBlend();
        ShaderInstance shader = WenJingShaders.plasmaBeamShader;

        // 3a0. 纯着色器高速等离子光弹（沿速度方向拉出锐利锥形能量针，彻底告别方块盒子弹！）
        for (WenJingBoltEntity bolt : bolts) {
            Vec3 pos = bolt.getPosition(partialTick).subtract(cam);
            Vec3 vel = bolt.getDeltaMovement();
            Vec3 dir = vel.lengthSqr() > 1e-6 ? vel.normalize() : new Vec3(0, 0, 1);
            int kind = bolt.getBoltKind();
            int col = bolt.getBoltColor();
            float r = ((col >> 16) & 0xFF) / 255.0F;
            float g = ((col >> 8) & 0xFF) / 255.0F;
            float bl = (col & 0xFF) / 255.0F;
            boolean exec = (kind == WenJingBoltEntity.KIND_EXECUTION);
            float tailLen = exec ? 1.55F : (kind == WenJingBoltEntity.KIND_DRONE_LASER ? 0.82F : 0.95F);
            float headLen = exec ? 0.36F : 0.22F;
            float halfW = exec ? 0.19F : (kind == WenJingBoltEntity.KIND_DRONE_LASER ? 0.08F : 0.095F);
            float beamMode = exec ? 1.0F : (kind == WenJingBoltEntity.KIND_DRONE_LASER ? 2.0F : 0.0F);
            drawPlasmaBeamSingle(shader, pos.subtract(dir.scale(tailLen)), pos.add(dir.scale(headLen)),
                    halfW, timeSec, 0.0F, exec ? 1.32F : 1.15F, beamMode, r, g, bl, 0.96F);
        }

        // 3a. 连续平滑【矩阵斩舰炮】主光束（锁定 loc_cannon_muzzle + 零闪烁！）
        if (activeSweepCannon != null) {
            float dtU = Mth.clamp((now - activeSweepCannon.lastUpdateNanos) / 100_000_000.0F, 0.0F, 1.0F);
            Vec3 sWorld = activeSweepCannon.prevStart.lerp(activeSweepCannon.targetStart, dtU);
            Vec3 eWorld = activeSweepCannon.prevEnd.lerp(activeSweepCannon.targetEnd, dtU);
            // 若场上有活跃三阶段文镜，优先把起点吸附至真实炮口挂点 loc_cannon_muzzle
            for (WenJingEntity b : bosses) {
                if (b.getConstructState() >= WenJingEntity.CONSTRUCT_ACTIVE) {
                    Vec3 m = getLocator(b.getId(), "loc_cannon_muzzle", null);
                    if (m != null) {
                        sWorld = m;
                        break;
                    }
                }
            }
            float tailFade = Mth.clamp((activeSweepCannon.expireNanos - now) / 140_000_000.0F, 0.0F, 1.0F);
            float rad = Math.max(0.55F, activeSweepCannon.scale * 0.52F) * tailFade;
            drawPlasmaBeamSingle(shader, sWorld.subtract(cam), eWorld.subtract(cam), rad,
                    timeSec, 1.0F - tailFade, 1.28F, 0.0F, 0.0F, 0.92F, 1.0F, 0.96F);
        }

        // 3a2. 矩阵斩舰炮 3s 地面灼烧符文光带（连续细腻激光灼痕，零地面碎圆圈）
        for (ScorchSegment seg : SCORCH_SEGMENTS) {
            float ageFrac = Mth.clamp((now - seg.bornNanos) / (float) SCORCH_LIFE_NS, 0.0F, 1.0F);
            float fade = 1.0F - ageFrac * ageFrac;
            drawPlasmaBeamSingle(shader, seg.a.subtract(cam), seg.b.subtract(cam), 0.24F * fade,
                    timeSec, ageFrac, 1.08F, 2.0F, 0.0F, 0.92F, 1.0F, 0.72F * fade);
        }

        // 3b. 瞬时爆发光束（轨道炮、处决弹、手枪曳光、符文能量柱、3D 黄金速构线框）
        for (TransientFx fx : TRANSIENT) {
            float t = Mth.clamp((now - fx.bornNanos) / 1.0E9F / fx.durationSec, 0.0F, 1.0F);
            Vec3 p0 = fx.pos.subtract(cam);
            Vec3 p1 = fx.endPos.subtract(cam);
            switch (fx.kind) {
                case RAILGUN_BEAM -> {
                    float rad = Math.max(0.40F, fx.scale * 0.55F);
                    drawPlasmaBeamSingle(shader, p0, p1, rad, timeSec, t, 1.28F, 0.0F, 0.0F, 0.92F, 1.0F, 0.96F);
                }
                case EXECUTION_BEAM_RIPPLE -> {
                    drawPlasmaBeamSingle(shader, p0, p1, 0.32F * fx.scale, timeSec, t, 1.32F, 1.0F, 1.0F, 0.18F, 0.32F, 0.96F);
                }
                case GUN_MUZZLE_TRACER -> {
                    drawPlasmaBeamSingle(shader, p0, p1, 0.085F * fx.scale, timeSec, t, 1.15F, 0.0F, 0.0F, 0.92F, 1.0F, 0.88F);
                }
                case RUNE_PILLAR_ERUPT -> {
                    float rad = Math.max(0.82F, fx.scale * 0.82F);
                    drawPlasmaBeamSingle(shader, p0, p1, rad, timeSec, t, 1.22F, 2.0F, 0.0F, 0.92F, 1.0F, 0.94F);
                }
                case HOLO_WIREFRAME_BUILD -> {
                    // 3D 旋转黄金八面体速构线框（12 条利落激光棱边向构筑核心收敛，彻底替换丑陋的 2D 网格黄球！）
                    float fade = (1.0F - t) * smoothstep01(0.0F, 0.15F, t);
                    float rad = Mth.lerp(t, 1.10F, 0.44F) * fx.scale;
                    Vec3[] verts = octahedronVertices(p0, rad, timeSec * 2.4F);
                    if (shader != null) {
                        WenJingShaders.setUniform(shader, "Time", timeSec);
                        WenJingShaders.setUniform(shader, "Progress", t * 0.5F);
                        WenJingShaders.setUniform(shader, "Intensity", 1.12F);
                        WenJingShaders.setUniform(shader, "Mode", 2.0F);
                        RenderSystem.setShader(() -> shader);
                    } else {
                        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                    }
                    BufferBuilder wbuf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
                    int[][] edges = {
                            {0, 2}, {0, 3}, {0, 4}, {0, 5},
                            {1, 2}, {1, 3}, {1, 4}, {1, 5},
                            {2, 3}, {3, 4}, {4, 5}, {5, 2}
                    };
                    for (int[] e : edges) {
                        emitCrossedBeamPlanes(wbuf, verts[e[0]], verts[e[1]], 0.028F, 1.0F, 0.84F, 0.22F, 0.88F * fade);
                    }
                    MeshData wm = wbuf.build();
                    if (wm != null) BufferUploader.drawWithShader(wm);
                }
                default -> {
                }
            }
        }

        // 3c. 棱镜无人机实时红金激光瞄准线（让空中威胁清晰可读！）
        Player nearest = Minecraft.getInstance().player;
        if (nearest != null && nearest.isAlive()) {
            Vec3 tgt = nearest.getPosition(partialTick).add(0, nearest.getBbHeight() * 0.55, 0).subtract(cam);
            for (WenJingDroneEntity drone : drones) {
                if (drone.getVariant() == WenJingDroneEntity.VARIANT_PRISM && drone.distanceToSqr(nearest) < 34.0D * 34.0D) {
                    Vec3 dp = drone.getPosition(partialTick).add(0, 0.45, 0).subtract(cam);
                    float blink = 0.45F + 0.35F * Mth.sin(timeSec * 14.0F + drone.getId());
                    drawPlasmaBeamSingle(shader, dp, tgt, 0.045F, timeSec, 0.0F, 1.15F, 1.0F, 1.0F, 0.83F, 0.15F, blink * 0.55F);
                }
            }
        }
    }

    private static void drawPlasmaBeamSingle(ShaderInstance shader, Vec3 a, Vec3 b, float halfW,
                                             float timeSec, float progress, float intensity, float mode,
                                             float r, float g, float bl, float al) {
        if (a.distanceToSqr(b) < 1e-5) return;
        if (shader != null) {
            WenJingShaders.setUniform(shader, "Time", timeSec);
            WenJingShaders.setUniform(shader, "Progress", progress);
            WenJingShaders.setUniform(shader, "Intensity", intensity);
            WenJingShaders.setUniform(shader, "Mode", mode);
            RenderSystem.setShader(() -> shader);
        } else {
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        }
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
        // 3 层 60° 交叉等宽面片，360° 无死角呈现立体光柱！
        emitCrossedBeamPlanes(buf, a, b, halfW, r, g, bl, al);
        MeshData mesh = buf.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
    }

    // -------------------------------------------------------------------------
    //  Pass 4: wenjing_arcane_sigil — 常驻法阵 / 护盾罩 / 冲击波 / 炮口环 / 猩红锁敌
    // -------------------------------------------------------------------------

    private static void renderSigilPass(List<WenJingEntity> bosses, List<PhantomWolfEntity> wolves,
                                        Vec3 cam, Vec3 camRight, Vec3 camUp,
                                        float partialTick, long now, float timeSec) {
        setAdditiveBlend();
        ShaderInstance shader = WenJingShaders.arcaneSigilShader;

        // 4a. 常驻 Boss 挂点全息法阵（Mode 0；一/二阶段已取消切穿书本的横片，改由 Pass 2 环绕微粒表现）
        for (WenJingEntity boss : bosses) {
            Vec3 bp = boss.getPosition(partialTick);
            if (boss.getConstructState() >= WenJingEntity.CONSTRUCT_ACTIVE) {
                // 三阶段：背部构造体核心巨型齿轮×秘仪法阵（垂直贴合背部朝向）
                Vec3 corePos = getLocator(boss.getId(), "loc_construct_core", bp.add(0, 1.9, 0.35)).subtract(cam);
                float yawRad = boss.yBodyRot * Mth.DEG_TO_RAD;
                Vec3 right = new Vec3(-Mth.cos(yawRad), 0.0D, -Mth.sin(yawRad));
                Vec3 up = new Vec3(0.0D, 1.0D, 0.0D);
                float scale = boss.isOverloaded() ? 1.45F : 2.10F;
                float alpha = boss.isOverloaded() ? 0.35F : 0.74F;
                drawSigilPlane(shader, corePos, right, up, scale,
                        timeSec, 0.0F, 1.12F, 0.0F, 0.0F, 0.92F, 1.0F, alpha);

                // 左手星盘中心共鸣微阵
                Vec3 astroPos = getLocator(boss.getId(), "loc_astrolabe_center", bp.add(-0.95, 1.45, -0.25)).subtract(cam);
                drawSigilPlane(shader, astroPos, camRight, camUp, 0.68F,
                        timeSec * 1.4F, 0.0F, 1.12F, 0.0F, 0.0F, 0.92F, 1.0F, 0.68F);
            }
        }

        // 4b. 幽灵流光狼蓄力地面锁敌环（抬离草地 y+0.15 防碎断）
        for (PhantomWolfEntity wolf : wolves) {
            if (wolf.getWolfState() == PhantomWolfEntity.STATE_CHARGE) {
                Vec3 wp = wolf.getPosition(partialTick).add(0, 0.15, 0).subtract(cam);
                drawSigilPlane(shader, wp, new Vec3(1, 0, 0), new Vec3(0, 0, 1), 1.05F,
                        timeSec * 1.6F, 0.35F, 1.15F, 2.0F, 0.0F, 0.92F, 1.0F, 0.80F);
            }
        }

        // 4c. 连续矩阵斩舰炮：炮口旋转加速封环 + 沿光束推进 4 道能量圆环（Mode 2）
        if (activeSweepCannon != null) {
            float dtU = Mth.clamp((now - activeSweepCannon.lastUpdateNanos) / 100_000_000.0F, 0.0F, 1.0F);
            Vec3 sW = activeSweepCannon.prevStart.lerp(activeSweepCannon.targetStart, dtU);
            Vec3 eW = activeSweepCannon.prevEnd.lerp(activeSweepCannon.targetEnd, dtU);
            for (WenJingEntity b : bosses) {
                if (b.getConstructState() >= WenJingEntity.CONSTRUCT_ACTIVE) {
                    Vec3 m = getLocator(b.getId(), "loc_cannon_muzzle", null);
                    if (m != null) { sW = m; break; }
                }
            }
            Vec3 dir = eW.subtract(sW);
            if (dir.lengthSqr() > 1e-4) {
                Vec3 n = dir.normalize();
                Vec3 uAxis = n.cross(Math.abs(n.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
                Vec3 vAxis = n.cross(uAxis).normalize();
                float tailFade = Mth.clamp((activeSweepCannon.expireNanos - now) / 140_000_000.0F, 0.0F, 1.0F);
                // 炮口双层加速环
                drawSigilPlane(shader, sW.subtract(cam), uAxis, vAxis, 1.75F,
                        timeSec * 1.8F, 0.25F, 1.48F, 2.0F, 0.0F, 0.94F, 1.0F, 0.92F * tailFade);
                // 沿光束轴向推进的 4 道能量环
                for (int k = 0; k < 4; k++) {
                    float frac = ((timeSec * 2.4F + k * 0.25F) % 1.0F);
                    Vec3 rp = sW.lerp(eW, frac).subtract(cam);
                    drawSigilPlane(shader, rp, uAxis, vAxis, 1.35F,
                            timeSec * 2.2F + k, 0.35F, 1.32F, 2.0F, 0.0F, 0.94F, 1.0F, 0.78F * tailFade);
                }
            }
        }

        // 4d. 瞬时法阵/冲击波/锁敌星芒特效
        for (TransientFx fx : TRANSIENT) {
            float t = Mth.clamp((now - fx.bornNanos) / 1.0E9F / fx.durationSec, 0.0F, 1.0F);
            Vec3 p0 = fx.pos.subtract(cam);
            switch (fx.kind) {
                case METEOR_SHOCKWAVE -> {
                    // 纯地面全屏冲击波（抬升至 y+0.15 防草地裁切碎断）
                    drawSigilPlane(shader, p0.add(0, 0.15, 0), new Vec3(1, 0, 0), new Vec3(0, 0, 1),
                            Math.max(2.0F, fx.scale), timeSec, t, 1.25F, 1.0F, 0.0F, 0.92F, 1.0F, 0.95F);
                }
                case PHASE_BURST -> {
                    float r = Math.max(2.5F, fx.scale * 2.4F);
                    drawSigilPlane(shader, p0.add(0, 0.14, 0), new Vec3(1, 0, 0), new Vec3(0, 0, 1),
                            r, timeSec, t, 1.22F, 1.0F, 0.0F, 0.92F, 1.0F, 0.90F);
                    drawSigilPlane(shader, p0.add(0, 0.30, 0), camRight, camUp,
                            r * 0.62F, timeSec * 1.4F, t, 1.18F, 2.0F, 1.0F, 0.83F, 0.18F, 0.82F);
                }
                case RED_DANGER_FLASH -> {
                    // 背身处决防偷袭高饱和猩红十字锁敌阵！
                    drawSigilPlane(shader, p0, camRight, camUp, 1.55F * fx.scale,
                            timeSec * 2.4F, t, 1.32F, 2.0F, 1.0F, 0.12F, 0.26F, 0.96F);
                }
                case LANCE_REDIRECT_RING -> {
                    drawSigilPlane(shader, p0, camRight, camUp, 1.38F,
                            timeSec * 2.0F, t, 1.24F, 2.0F, 0.0F, 0.92F, 1.0F, 0.90F);
                }
                case RAILGUN_BEAM -> {
                    Vec3 dir = fx.endPos.subtract(fx.pos);
                    if (dir.lengthSqr() > 1e-4) {
                        Vec3 n = dir.normalize();
                        Vec3 uA = n.cross(Math.abs(n.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
                        Vec3 vA = n.cross(uA).normalize();
                        for (int r = 1; r <= 4; r++) {
                            Vec3 rp = fx.pos.lerp(fx.endPos, r / 5.0F).subtract(cam);
                            drawSigilPlane(shader, rp, uA, vA, Math.max(1.0F, fx.scale * 1.35F),
                                    timeSec * 2.0F + r, t, 1.18F, 2.0F, 0.0F, 0.92F, 1.0F, 0.82F);
                        }
                    }
                }
                case RUNE_PILLAR_ERUPT -> {
                    drawSigilPlane(shader, p0.add(0, 0.15, 0), new Vec3(1, 0, 0), new Vec3(0, 0, 1),
                            Math.max(1.5F, fx.scale * 1.45F), timeSec * 1.5F, t, 1.20F, 0.0F, 0.0F, 0.92F, 1.0F, 0.92F * (1.0F - t));
                    for (int k = 0; k < 3; k++) {
                        float yOff = 0.25F + ((t * 8.0F + k * 2.6F) % 8.5F);
                        drawSigilPlane(shader, p0.add(0, yOff, 0), new Vec3(1, 0, 0), new Vec3(0, 0, 1),
                                Math.max(1.1F, fx.scale * 1.15F), timeSec * 2.0F + k, t, 1.16F, 2.0F, 1.0F, 0.83F, 0.18F, 0.80F);
                    }
                }
                case BLINK_BURST, WOLF_DASH_BURST -> {
                    drawSigilPlane(shader, p0.add(0, 0.15, 0), new Vec3(1, 0, 0), new Vec3(0, 0, 1),
                            1.45F, timeSec * 2.0F, t, 1.18F, 2.0F, 0.0F, 0.92F, 1.0F, 0.84F);
                }
                default -> {
                }
            }
        }
    }

    private static void drawSigilPlane(ShaderInstance shader, Vec3 center, Vec3 uAxis, Vec3 vAxis, float radius,
                                       float timeSec, float progress, float intensity, float mode,
                                       float r, float g, float bl, float al) {
        if (al <= 0.01F) return;
        if (shader != null) {
            WenJingShaders.setUniform(shader, "Time", timeSec);
            WenJingShaders.setUniform(shader, "Progress", progress);
            WenJingShaders.setUniform(shader, "Intensity", intensity);
            WenJingShaders.setUniform(shader, "Mode", mode);
            RenderSystem.setShader(() -> shader);
        } else {
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        }
        Vec3 u = uAxis.scale(radius);
        Vec3 v = vAxis.scale(radius);
        Vec3 p0 = center.subtract(u).subtract(v);
        Vec3 p1 = center.add(u).subtract(v);
        Vec3 p2 = center.add(u).add(v);
        Vec3 p3 = center.subtract(u).add(v);

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
        emitQuadUV(buf, p0, p1, p2, p3, 0, 0, 1, 1, r, g, bl, al);
        MeshData mesh = buf.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
    }

    // -------------------------------------------------------------------------
    //  Pass 5: wenjing_ribbon_trail — 双推进器丝带 / 钩锁电弧索 / 光矢 & 流光狼残带
    // -------------------------------------------------------------------------

    private static void renderRibbonPass(ClientLevel level, List<WenJingEntity> bosses,
                                         List<WenJingBarrageEntity> barrages,
                                         List<PhantomWolfEntity> wolves,
                                         Vec3 cam, float partialTick, long now, float timeSec) {
        setAdditiveBlend();
        ShaderInstance shader = WenJingShaders.ribbonTrailShader;

        // 5a. 背包双推进器实时弯曲流光尾迹 + 瞬步爆发残带（Mode 0）
        if (shader != null) {
            WenJingShaders.setUniform(shader, "Time", timeSec);
            WenJingShaders.setUniform(shader, "Intensity", 1.38F);
            WenJingShaders.setUniform(shader, "Mode", 0.0F);
            RenderSystem.setShader(() -> shader);
        } else {
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        }
        BufferBuilder buf0 = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
        boolean any0 = false;

        for (Deque<TrailSample> dq : THRUSTER_TRAILS.values()) {
            if (emitTrailRibbon(buf0, dq, cam, now, THRUSTER_TRAIL_LIFE_NS, 0.14F, 0.0F, 0.94F, 1.0F, 0.86F)) {
                any0 = true;
            }
        }
        // 瞬步起终点之间的高速流光桥
        for (TransientFx fx : TRANSIENT) {
            if ((fx.kind == WenJingVfxKind.BLINK_BURST || fx.kind == WenJingVfxKind.WOLF_DASH_BURST)
                    && fx.endPos.lengthSqr() > 1e-4) {
                float t = Mth.clamp((now - fx.bornNanos) / 1.0E9F / fx.durationSec, 0.0F, 1.0F);
                float a = (1.0F - t) * 0.85F;
                emitCrossedBeamPlanes(buf0, fx.pos.subtract(cam), fx.endPos.subtract(cam), 0.16F * (1.0F - t * 0.5F),
                        0.0F, 0.94F, 1.0F, a);
                any0 = true;
            }
        }
        if (any0) {
            MeshData mesh = buf0.build();
            if (mesh != null) BufferUploader.drawWithShader(mesh);
        }

        // 5b. 高压锯齿能量钩锁电弧索（Mode 1）
        boolean hasGrapple = false;
        for (WenJingEntity b : bosses) {
            if (b.getGrappleTargetId() >= 0) { hasGrapple = true; break; }
        }
        if (hasGrapple) {
            if (shader != null) {
                WenJingShaders.setUniform(shader, "Time", timeSec);
                WenJingShaders.setUniform(shader, "Intensity", 1.55F);
                WenJingShaders.setUniform(shader, "Mode", 1.0F);
                RenderSystem.setShader(() -> shader);
            }
            BufferBuilder buf1 = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
            boolean any1 = false;
            for (WenJingEntity boss : bosses) {
                int gid = boss.getGrappleTargetId();
                if (gid < 0) continue;
                Entity tgt = level.getEntity(gid);
                if (tgt == null || !tgt.isAlive()) continue;
                Vec3 from = getLocator(boss.getId(), "loc_grapple_hand", boss.getPosition(partialTick).add(0, 1.4, 0)).subtract(cam);
                Vec3 to = tgt.getPosition(partialTick).add(0, tgt.getBbHeight() * 0.55, 0).subtract(cam);
                emitCrossedBeamPlanes(buf1, from, to, 0.24F, 0.0F, 0.94F, 1.0F, 0.98F);
                any1 = true;
            }
            if (any1) {
                MeshData mesh = buf1.build();
                if (mesh != null) BufferUploader.drawWithShader(mesh);
            }
        }

        // 5c. 折线追踪光矢 & 幽灵流光狼极速丝带残影（Mode 2）
        if (shader != null) {
            WenJingShaders.setUniform(shader, "Time", timeSec);
            WenJingShaders.setUniform(shader, "Intensity", 1.42F);
            WenJingShaders.setUniform(shader, "Mode", 2.0F);
            RenderSystem.setShader(() -> shader);
        }
        BufferBuilder buf2 = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
        boolean any2 = false;

        for (WenJingBarrageEntity barrage : barrages) {
            if (barrage.getMode() != WenJingBarrageEntity.MODE_DOGLEG_LANCES) continue;
            for (WenJingBarrageEntity.Bullet b : barrage.getBullets()) {
                if (!b.alive) continue;
                double bx = Mth.lerp(partialTick, b.prevX, b.x) - cam.x;
                double by = Mth.lerp(partialTick, b.prevY, b.y) - cam.y;
                double bz = Mth.lerp(partialTick, b.prevZ, b.z) - cam.z;
                Vec3 vel = new Vec3(b.vx, b.vy, b.vz);
                Vec3 dir = vel.lengthSqr() > 1e-6 ? vel.normalize() : new Vec3(0, 0, 1);
                Vec3 head = new Vec3(bx, by, bz).add(dir.scale(0.55D));
                Vec3 tail = new Vec3(bx, by, bz).subtract(dir.scale(b.lanceRedirected ? 2.4D : 1.45D));
                emitCrossedBeamPlanes(buf2, tail, head, b.lanceRedirected ? 0.18F : 0.13F, 0.0F, 0.94F, 1.0F, 0.96F);
                any2 = true;
            }
        }

        for (PhantomWolfEntity wolf : wolves) {
            Deque<TrailSample> dq = WOLF_TRAILS.get(wolf.getId());
            if (dq != null) {
                float w = wolf.getWolfState() == PhantomWolfEntity.STATE_LUNGE ? 0.34F : 0.18F;
                float a = wolf.getWolfState() == PhantomWolfEntity.STATE_LUNGE ? 0.92F : 0.55F;
                if (emitTrailRibbon(buf2, dq, cam, now, WOLF_TRAIL_LIFE_NS, w, 0.0F, 0.94F, 1.0F, a)) {
                    any2 = true;
                }
            }
        }

        if (any2) {
            MeshData mesh = buf2.build();
            if (mesh != null) BufferUploader.drawWithShader(mesh);
        }
    }

    // -------------------------------------------------------------------------
    //  几何辅助函数（面向相机公告牌、360° 交叉光柱、弯曲丝带、贝塞尔磁浮节点）
    // -------------------------------------------------------------------------

    private static void setAdditiveBlend() {
        RenderSystem.blendFuncSeparate(
                GL11.GL_SRC_ALPHA, GL11.GL_ONE,
                GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
    }

    private static void drawBillboardQuad(BufferBuilder buf, Vec3 center, Vec3 camRight, Vec3 camUp,
                                          float rad, float spinRad, float r, float g, float b, float a) {
        float c = Mth.cos(spinRad) * rad;
        float s = Mth.sin(spinRad) * rad;
        Vec3 u = camRight.scale(c).add(camUp.scale(s));
        Vec3 v = camRight.scale(-s).add(camUp.scale(c));
        Vec3 p0 = center.subtract(u).subtract(v);
        Vec3 p1 = center.add(u).subtract(v);
        Vec3 p2 = center.add(u).add(v);
        Vec3 p3 = center.subtract(u).add(v);
        emitQuadUV(buf, p0, p1, p2, p3, 0, 0, 1, 1, r, g, b, a);
    }

    private static void drawMagneticOrbChain(BufferBuilder buf, Vec3 from, Vec3 to,
                                             Vec3 camRight, Vec3 camUp, int count, float timeSec,
                                             float r, float g, float b) {
        Vec3 mid = from.lerp(to, 0.5D).add(0, 0.35D, 0);
        float shift = (timeSec * 1.9F) % 1.0F;
        for (int i = 0; i < count; i++) {
            float u = (i + shift) / count;
            float omt = 1.0F - u;
            Vec3 p = from.scale(omt * omt).add(mid.scale(2.0F * omt * u)).add(to.scale(u * u));
            float sz = 0.14F * (0.65F + 0.55F * Mth.sin(u * Mth.PI));
            drawBillboardQuad(buf, p, camRight, camUp, sz, timeSec * 5.0F + i, r, g, b, 0.92F);
        }
    }

    /** 3 片 60° 交叉沿轴光柱面片，从任意角度看都饱满立体。 */
    private static void emitCrossedBeamPlanes(BufferBuilder buf, Vec3 a, Vec3 b, float halfW,
                                              float r, float g, float bl, float al) {
        Vec3 dir = b.subtract(a);
        if (dir.lengthSqr() < 1e-6) return;
        Vec3 n = dir.normalize();
        Vec3 ref = Math.abs(n.y) > 0.92D ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 u0 = n.cross(ref).normalize();
        Vec3 v0 = n.cross(u0).normalize();

        for (int i = 0; i < 3; i++) {
            float ang = i * (Mth.PI / 3.0F);
            Vec3 side = u0.scale(Mth.cos(ang) * halfW).add(v0.scale(Mth.sin(ang) * halfW));
            emitQuadUV(buf,
                    a.subtract(side), b.subtract(side), b.add(side), a.add(side),
                    0.0F, 0.0F, 1.0F, 1.0F, r, g, bl, al);
        }
    }

    /** 从轨迹采样点列构建交叉立体弯曲丝带（横纵双面片，视角不扁塌）。 */
    private static boolean emitTrailRibbon(BufferBuilder buf, Deque<TrailSample> dq, Vec3 cam,
                                           long now, long lifeNs, float halfW,
                                           float r, float g, float b, float alpha) {
        if (dq.size() < 2) return false;
        TrailSample[] pts = dq.toArray(new TrailSample[0]);
        int n = pts.length;
        boolean emitted = false;
        for (int i = 0; i < n - 1; i++) {
            Vec3 p0 = pts[i].pos.subtract(cam);
            Vec3 p1 = pts[i + 1].pos.subtract(cam);
            Vec3 seg = p1.subtract(p0);
            if (seg.lengthSqr() < 1e-6 || seg.lengthSqr() > 25.0D) continue;

            float u0 = i / (float) (n - 1);
            float u1 = (i + 1) / (float) (n - 1);
            float age0 = 1.0F - Mth.clamp((now - pts[i].bornNanos) / (float) lifeNs, 0.0F, 1.0F);
            float age1 = 1.0F - Mth.clamp((now - pts[i + 1].bornNanos) / (float) lifeNs, 0.0F, 1.0F);
            float a0 = alpha * age0 * age0;
            float a1 = alpha * age1 * age1;
            if (a0 < 0.01F && a1 < 0.01F) continue;

            Vec3 dir = seg.normalize();
            Vec3 side1 = dir.cross(Math.abs(dir.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize().scale(halfW);
            Vec3 side2 = dir.cross(side1).normalize().scale(halfW);

            emitRibbonSegment(buf, p0, p1, side1, u0, u1, r, g, b, a0, a1);
            emitRibbonSegment(buf, p0, p1, side2, u0, u1, r, g, b, a0, a1);
            emitted = true;
        }
        return emitted;
    }

    private static void emitRibbonSegment(BufferBuilder buf, Vec3 p0, Vec3 p1, Vec3 side,
                                          float u0, float u1, float r, float g, float b, float a0, float a1) {
        Vec3 aL = p0.subtract(side), aR = p0.add(side);
        Vec3 bL = p1.subtract(side), bR = p1.add(side);
        vtx(buf, aL, u0, 0.0F, r, g, b, a0);
        vtx(buf, bL, u1, 0.0F, r, g, b, a1);
        vtx(buf, bR, u1, 1.0F, r, g, b, a1);
        vtx(buf, aL, u0, 0.0F, r, g, b, a0);
        vtx(buf, bR, u1, 1.0F, r, g, b, a1);
        vtx(buf, aR, u0, 1.0F, r, g, b, a0);
    }

    private static void emitQuadUV(BufferBuilder buf, Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3,
                                   float u0, float v0, float u1, float v1,
                                   float r, float g, float b, float a) {
        vtx(buf, p0, u0, v0, r, g, b, a);
        vtx(buf, p1, u1, v0, r, g, b, a);
        vtx(buf, p2, u1, v1, r, g, b, a);
        vtx(buf, p0, u0, v0, r, g, b, a);
        vtx(buf, p2, u1, v1, r, g, b, a);
        vtx(buf, p3, u0, v1, r, g, b, a);
    }

    private static Vec3[] octahedronVertices(Vec3 center, float rad, float yawRad) {
        float c = Mth.cos(yawRad) * rad;
        float s = Mth.sin(yawRad) * rad;
        return new Vec3[]{
                center.add(0.0D, rad * 1.18D, 0.0D),
                center.add(0.0D, -rad * 1.18D, 0.0D),
                center.add(c, 0.0D, s),
                center.add(-s, 0.0D, c),
                center.add(-c, 0.0D, -s),
                center.add(s, 0.0D, -c)
        };
    }

    private static float smoothstep01(float e0, float e1, float x) {
        float u = Mth.clamp((x - e0) / Math.max(1.0E-5F, e1 - e0), 0.0F, 1.0F);
        return u * u * (3.0F - 2.0F * u);
    }

    private static void vtx(BufferBuilder buf, Vec3 p, float u, float v, float r, float g, float b, float a) {
        buf.addVertex(ID, (float) p.x, (float) p.y, (float) p.z).setUv(u, v).setColor(r, g, b, a);
    }
}
