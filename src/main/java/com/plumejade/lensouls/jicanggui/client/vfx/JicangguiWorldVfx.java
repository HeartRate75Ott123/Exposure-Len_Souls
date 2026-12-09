package com.plumejade.lensouls.jicanggui.client.vfx;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.plumejade.lensouls.integration.IrisCompat;
import com.plumejade.lensouls.jicanggui.client.shader.JicangguiShaders;
import com.plumejade.lensouls.jicanggui.network.TelegraphZonePayload;
import com.plumejade.lensouls.jicanggui.network.VfxKind;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 季沧癸世界空间 GLSL 顶级特效渲染器（在 {@code RenderLevelStageEvent.AFTER_LEVEL} 绘制，100% 兼容 Iris 光影）：
 * <ol>
 *   <li><b>Catmull-Rom 4 倍细分实时巨剑刀光</b>（由 {@code sword_base_locator} & {@code sword_tip_locator} 驱动，走 {@code jicanggui_slash.fsh}）；</li>
 *   <li><b>3D 凌空风格化超宽月牙斩击波</b>（对标高质量动作视频，多层交错发光斩弧）；</li>
 *   <li><b>几何地面判定预警阵 / 红色长条冲锋毯 / 交叉火道</b>（走 {@code jicanggui_telegraph.fsh}）；</li>
 *   <li><b>多层冲击波环、冲天烈焰光柱、极光冰环、高饱和十字弹刀/投技预警星芒</b>。</li>
 * </ol>
 */
public final class JicangguiWorldVfx {

    private static final class TrailPoint {
        final Vec3 base;
        final Vec3 tip;
        final int phase;
        final long bornNanos;

        TrailPoint(Vec3 base, Vec3 tip, int phase, long bornNanos) {
            this.base = base;
            this.tip = tip;
            this.phase = phase;
            this.bornNanos = bornNanos;
        }
    }

    private static final class SlashWave {
        final Vec3 origin;
        final float yaw;
        final float tilt;
        final float scale;
        final float phaseMode; // 0 emerald, 1 magma, 2 frost
        final float arcSpanDeg;
        final float durationSec;
        final long bornNanos;

        SlashWave(Vec3 origin, float yaw, float tilt, float scale, float phaseMode, float arcSpanDeg, int durTicks) {
            this.origin = origin;
            this.yaw = yaw;
            this.tilt = tilt;
            this.scale = scale;
            this.phaseMode = phaseMode;
            this.arcSpanDeg = arcSpanDeg;
            this.durationSec = Math.max(0.15F, durTicks / 20.0F);
            this.bornNanos = System.nanoTime();
        }
    }

    private static final class TelegraphZone {
        private static final float EARLY_FADE_SEC = 0.22F;

        final int zoneId;
        final TelegraphZonePayload.Shape shape;
        final Vec3 pos;
        final float yaw;
        final float paramA;
        final float paramB;
        final int color;
        final float durationSec;
        final long bornNanos;
        long fadeStartNanos = 0L;
        float frozenProg = 0.0F;

        TelegraphZone(TelegraphZonePayload p) {
            this.zoneId = p.zoneId();
            this.shape = p.shape();
            this.pos = p.pos();
            this.yaw = p.yaw();
            this.paramA = p.paramA();
            this.paramB = p.paramB();
            this.color = p.color();
            this.durationSec = Math.max(0.2F, p.durationTicks() / 20.0F);
            this.bornNanos = System.nanoTime();
        }

        void startFadeOut(long now) {
            if (fadeStartNanos == 0L) {
                fadeStartNanos = now;
                frozenProg = Math.min(0.78F, Math.max(0.0F, (now - bornNanos) / 1.0E9F / durationSec));
            }
        }
    }

    private static final class WorldBurst {
        final VfxKind kind;
        final Vec3 pos;
        final float yaw;
        final float pitch;
        final float scale;
        final int color;
        final float durationSec;
        final long bornNanos;

        WorldBurst(VfxKind kind, Vec3 pos, float yaw, float pitch, float scale, int color, int durTicks) {
            this.kind = kind;
            this.pos = pos;
            this.yaw = yaw;
            this.pitch = pitch;
            this.scale = scale;
            this.color = color;
            this.durationSec = Math.max(0.15F, durTicks / 20.0F);
            this.bornNanos = System.nanoTime();
        }
    }

    private static final class ProjTrailSample {
        final Vec3 pos;
        final long bornNanos;

        ProjTrailSample(Vec3 pos, long bornNanos) {
            this.pos = pos;
            this.bornNanos = bornNanos;
        }
    }

    private static final class ProjTrail {
        final boolean mortar;
        final List<ProjTrailSample> samples = new ArrayList<>(26);
        boolean finished;
        long finishNanos;

        ProjTrail(boolean mortar) {
            this.mortar = mortar;
        }
    }

    private static final ResourceLocation WHITE_TEX =
            ResourceLocation.withDefaultNamespace("textures/misc/white.png");

    private static final Map<Integer, List<TrailPoint>> TRAILS = new HashMap<>();
    private static final Map<Integer, ProjTrail> PROJ_TRAILS = new HashMap<>();
    private static final List<SlashWave> SLASH_WAVES = new ArrayList<>();
    private static final List<TelegraphZone> ZONES = new ArrayList<>();
    private static final List<WorldBurst> BURSTS = new ArrayList<>();
    private static final List<WorldBurst> FLAME_JETS = new ArrayList<>();

    private JicangguiWorldVfx() {
    }

    // ------------------------------------------------------------------
    //  数据输入
    // ------------------------------------------------------------------

    public static void submitSwordSample(int entityId, Vec3 base, Vec3 tip, int phase, boolean forceActive) {
        long now = System.nanoTime();
        List<TrailPoint> list = TRAILS.computeIfAbsent(entityId, k -> new ArrayList<>(24));
        // 清理超过 0.24 秒的旧节点，保证刀光利落不拖泥带水
        list.removeIf(p -> (now - p.bornNanos) > 240_000_000L);
        if (list.isEmpty()) {
            if (forceActive) list.add(new TrailPoint(base, tip, phase, now));
            return;
        }
        TrailPoint last = list.get(list.size() - 1);
        double moveSq = last.tip.distanceToSqr(tip);
        if (forceActive || moveSq > 0.015D) {
            if (moveSq > 0.0025D) {
                list.add(new TrailPoint(base, tip, phase, now));
                while (list.size() > 20) list.remove(0);
            }
        }
    }

    public static void submitProjectileSample(int entityId, Vec3 pos, boolean mortar) {
        long now = System.nanoTime();
        long maxAge = mortar ? 400_000_000L : 340_000_000L;
        if (PROJ_TRAILS.size() > 72 && !PROJ_TRAILS.containsKey(entityId)) {
            PROJ_TRAILS.entrySet().removeIf(e -> {
                long ageLimit = e.getValue().mortar ? 400_000_000L : 340_000_000L;
                e.getValue().samples.removeIf(s -> (now - s.bornNanos) > ageLimit);
                return e.getValue().samples.isEmpty();
            });
        }
        ProjTrail trail = PROJ_TRAILS.get(entityId);
        if (trail == null || trail.finished) {
            trail = new ProjTrail(mortar);
            PROJ_TRAILS.put(entityId, trail);
        }
        List<ProjTrailSample> list = trail.samples;
        list.removeIf(s -> (now - s.bornNanos) > maxAge);
        if (list.isEmpty()) {
            list.add(new ProjTrailSample(pos, now));
            return;
        }
        ProjTrailSample last = list.get(list.size() - 1);
        double distSq = last.pos.distanceToSqr(pos);
        if (distSq > 0.012D) {
            // 防止实体复用 ID 跨远距瞬间连线
            if (distSq > 36.0D) {
                list.clear();
            }
            list.add(new ProjTrailSample(pos, now));
            while (list.size() > 26) list.remove(0);
        }
    }

    /** 火球触地/命中移除时，把尾迹末端无缝延伸钉入落点并启动平滑收束淡出，杜绝拖尾悬空截断。 */
    public static void finishProjectileTrail(int entityId, Vec3 impactPos) {
        ProjTrail trail = PROJ_TRAILS.get(entityId);
        if (trail == null || trail.finished || trail.samples.isEmpty()) return;
        long now = System.nanoTime();
        List<ProjTrailSample> list = trail.samples;
        ProjTrailSample last = list.get(list.size() - 1);
        double distSq = last.pos.distanceToSqr(impactPos);
        if (distSq > 0.004D && distSq < 25.0D) {
            if (distSq > 0.45D) {
                list.add(new ProjTrailSample(last.pos.lerp(impactPos, 0.5D), now));
            }
            list.add(new ProjTrailSample(impactPos, now));
            while (list.size() > 28) list.remove(0);
        }
        trail.finished = true;
        trail.finishNanos = now;
    }

    public static void addSlashWave(Vec3 pos, float yaw, float tilt, float scale, float phaseMode, float arcSpanDeg, int durTicks) {
        if (SLASH_WAVES.size() > 48) SLASH_WAVES.remove(0);
        SLASH_WAVES.add(new SlashWave(pos, yaw, tilt, scale, phaseMode, arcSpanDeg, durTicks));
    }

    public static void addTelegraph(TelegraphZonePayload payload) {
        if (ZONES.size() > 32) ZONES.remove(0);
        ZONES.add(new TelegraphZone(payload));
    }

    /** 令指定 {@code zoneId} 的地面预警判定区提前平滑隐退（对应落点弹幕全部提前命中时触发）。 */
    public static void fadeOutTelegraph(int zoneId) {
        if (zoneId <= 0) return;
        long now = System.nanoTime();
        for (TelegraphZone z : ZONES) {
            if (z.zoneId == zoneId) {
                z.startFadeOut(now);
            }
        }
    }

    public static void addBurst(VfxKind kind, Vec3 pos, float yaw, float pitch, float scale, int color, int durTicks) {
        if (kind == VfxKind.IGNI_FLAME_JET || kind == VfxKind.PIERCE_FLAME_SPEAR) {
            if (FLAME_JETS.size() > 28) FLAME_JETS.remove(0);
            FLAME_JETS.add(new WorldBurst(kind, pos, yaw, pitch, scale, color, durTicks));
            return;
        }
        if (BURSTS.size() > 80) BURSTS.remove(0);
        BURSTS.add(new WorldBurst(kind, pos, yaw, pitch, scale, color, durTicks));
    }

    public static void pruneTrails(Set<Integer> aliveIds) {
        TRAILS.keySet().removeIf(id -> !aliveIds.contains(id));
    }

    public static void clear() {
        TRAILS.clear();
        PROJ_TRAILS.clear();
        SLASH_WAVES.clear();
        ZONES.clear();
        BURSTS.clear();
        FLAME_JETS.clear();
    }

    public static boolean wantsProjectileTrailRender() {
        return !PROJ_TRAILS.isEmpty();
    }

    public static boolean wantsRender() {
        boolean trailsInAfterLevel = !IrisCompat.isShadersActive() && !PROJ_TRAILS.isEmpty();
        return !TRAILS.isEmpty() || trailsInAfterLevel || !SLASH_WAVES.isEmpty() || !ZONES.isEmpty()
                || !BURSTS.isEmpty() || !FLAME_JETS.isEmpty() || GeoAfterimageManager.hasAfterimages();
    }

    // ------------------------------------------------------------------
    //  AFTER_LEVEL 总绘制
    // ------------------------------------------------------------------

    public static void renderAll(Vec3 cam, float partialTick) {
        if (!wantsRender()) return;
        long now = System.nanoTime();
        float timeSec = (now % 1_000_000_000_000L) / 1.0E9F;

        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.enableDepthTest();
        RenderSystem.enableBlend();

        // 1. 地面几何预警判定阵（标准 Alpha 混合，高对比度清晰可读）
        RenderSystem.defaultBlendFunc();
        renderTelegraphs(cam, now, timeSec);

        // 2. 真实骨骼姿态残影（加色混合）
        RenderSystem.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE);
        GeoAfterimageManager.render(cam, now);

        // 3. 实时巨剑刀光（Catmull-Rom 4 倍细分 + jicanggui_slash.fsh）
        renderSwordTrails(cam, now, timeSec);

        // 4. 3D 凌空超宽月牙斩击波（jicanggui_slash.fsh）
        renderSlashWaves(cam, now, timeSec);

        // 5. 掐脖赤炎焚面体积程序火焰喷射 + 包裹火涡（jicanggui_flame.fsh）
        renderFlameJets(cam, now, timeSec);

        // 6. 多层冲击波环 / 冲天火柱 / 十字预警星芒
        renderBursts(cam, now);

        // 7. 火弹 / 迫击陨炎世界空间连续发光尾迹丝带（非光影走 AFTER_LEVEL 加色混合；光影态由 AFTER_PARTICLES 走 beaconbeam 发光通道）
        if (!IrisCompat.isShadersActive()) {
            renderProjectileTrails(cam, now, false);
        }

        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
    }

    /** 光影模式专用：在 AFTER_PARTICLES 阶段以 {@code rendertype_beacon_beam} 绘制火弹尾迹，使其进入 Iris HDR Bloom / 自发光层。 */
    public static void renderProjectileTrailsEmissive(Vec3 cam) {
        if (PROJ_TRAILS.isEmpty()) return;

        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.enableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShaderTexture(0, WHITE_TEX);
        RenderSystem.setShader(GameRenderer::getRendertypeBeaconBeamShader);

        renderProjectileTrails(cam, System.nanoTime(), true);

        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
    }

    // ------------------------------------------------------------------
    //  1. 地面预警判定阵 (jicanggui_telegraph.fsh)
    // ------------------------------------------------------------------
    private static void renderTelegraphs(Vec3 cam, long now, float timeSec) {
        ShaderInstance shader = JicangguiShaders.telegraphShader;
        if (ZONES.isEmpty()) return;

        Iterator<TelegraphZone> it = ZONES.iterator();
        while (it.hasNext()) {
            TelegraphZone z = it.next();
            float prog;
            float alpha = 0.92F;
            if (z.fadeStartNanos != 0L) {
                float fadeT = (now - z.fadeStartNanos) / 1.0E9F / TelegraphZone.EARLY_FADE_SEC;
                if (fadeT >= 1.0F) {
                    it.remove();
                    continue;
                }
                prog = z.frozenProg;
                float remain = 1.0F - fadeT;
                alpha = 0.92F * remain * remain;
            } else {
                prog = (now - z.bornNanos) / 1.0E9F / z.durationSec;
                if (prog >= 1.0F) {
                    it.remove();
                    continue;
                }
            }
            float r = ((z.color >> 16) & 0xFF) / 255.0F;
            float g = ((z.color >> 8) & 0xFF) / 255.0F;
            float b = (z.color & 0xFF) / 255.0F;

            if (z.shape == TelegraphZonePayload.Shape.CROSS) {
                // 交叉十字：绘制两条互相垂直的长条红毯
                drawLaneQuad(shader, cam, z.pos, z.yaw, z.paramA, z.paramB, true, timeSec, prog, r, g, b, alpha);
                drawLaneQuad(shader, cam, z.pos, z.yaw + 90.0F, z.paramA, z.paramB, true, timeSec, prog, r, g, b, alpha);
            } else if (z.shape == TelegraphZonePayload.Shape.RECT_LANE) {
                drawLaneQuad(shader, cam, z.pos, z.yaw, z.paramA, z.paramB, false, timeSec, prog, r, g, b, alpha);
            } else {
                float shapeMode = z.shape == TelegraphZonePayload.Shape.RING ? 2.0F : 0.0F;
                float innerRatio = z.shape == TelegraphZonePayload.Shape.RING
                        ? Math.max(0.05F, Math.min(0.92F, z.paramB / Math.max(0.2F, z.paramA)))
                        : 0.0F;
                drawCircleQuad(shader, cam, z.pos, z.paramA, shapeMode, innerRatio, timeSec, prog, r, g, b, alpha);
            }
        }
    }

    private static void drawCircleQuad(ShaderInstance shader, Vec3 cam, Vec3 center, float radius,
                                       float shapeMode, float innerRatio, float timeSec, float prog,
                                       float r, float g, float b, float alpha) {
        double y = center.y + 0.08D;
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
        Matrix4f id = new Matrix4f();
        float x0 = (float) (center.x - radius - cam.x);
        float x1 = (float) (center.x + radius - cam.x);
        float z0 = (float) (center.z - radius - cam.z);
        float z1 = (float) (center.z + radius - cam.z);
        float yf = (float) (y - cam.y);

        quad(buf, id, x0, yf, z0, 0, 0, x1, yf, z0, 1, 0, x1, yf, z1, 1, 1, x0, yf, z1, 0, 1, r, g, b, alpha);
        flushTelegraph(buf, shader, timeSec, prog, shapeMode, innerRatio);
    }

    private static void drawLaneQuad(ShaderInstance shader, Vec3 cam, Vec3 origin, float yawDeg,
                                     float length, float width, boolean centered, float timeSec, float prog,
                                     float r, float g, float b, float alpha) {
        double rad = Math.toRadians(yawDeg);
        double fx = -Math.sin(rad), fz = Math.cos(rad);
        double rx = -fz, rz = fx;
        double hw = width * 0.5D;
        double startD = centered ? -length : 0.0D;
        double endD = length;
        double y = origin.y + 0.09D;

        Vec3 p00 = origin.add(fx * startD - rx * hw, 0, fz * startD - rz * hw);
        Vec3 p10 = origin.add(fx * startD + rx * hw, 0, fz * startD + rz * hw);
        Vec3 p11 = origin.add(fx * endD + rx * hw, 0, fz * endD + rz * hw);
        Vec3 p01 = origin.add(fx * endD - rx * hw, 0, fz * endD - rz * hw);

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
        Matrix4f id = new Matrix4f();
        quad(buf, id,
                (float) (p00.x - cam.x), (float) (y - cam.y), (float) (p00.z - cam.z), 0, 0,
                (float) (p10.x - cam.x), (float) (y - cam.y), (float) (p10.z - cam.z), 1, 0,
                (float) (p11.x - cam.x), (float) (y - cam.y), (float) (p11.z - cam.z), 1, 1,
                (float) (p01.x - cam.x), (float) (y - cam.y), (float) (p01.z - cam.z), 0, 1,
                r, g, b, alpha);
        flushTelegraph(buf, shader, timeSec, prog, 1.0F, 0.0F);
    }

    private static void flushTelegraph(BufferBuilder buf, ShaderInstance shader, float timeSec, float prog,
                                       float shapeMode, float innerRatio) {
        MeshData mesh = buf.build();
        if (mesh == null) return;
        if (shader != null) {
            setUniform(shader, "Time", timeSec);
            setUniform(shader, "Progress", prog);
            setUniform(shader, "ShapeMode", shapeMode);
            setUniform(shader, "InnerRatio", innerRatio);
            RenderSystem.setShader(() -> shader);
        } else {
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        }
        BufferUploader.drawWithShader(mesh);
    }

    // ------------------------------------------------------------------
    //  2. Catmull-Rom 4 倍细分实时巨剑刀光 (jicanggui_slash.fsh)
    // ------------------------------------------------------------------
    private static void renderSwordTrails(Vec3 cam, long now, float timeSec) {
        if (TRAILS.isEmpty()) return;
        ShaderInstance shader = JicangguiShaders.slashShader;

        Iterator<Map.Entry<Integer, List<TrailPoint>>> it = TRAILS.entrySet().iterator();
        while (it.hasNext()) {
            List<TrailPoint> pts = it.next().getValue();
            pts.removeIf(p -> (now - p.bornNanos) > 240_000_000L);
            if (pts.size() < 2) {
                if (pts.isEmpty()) it.remove();
                continue;
            }
            int phase = pts.get(pts.size() - 1).phase;
            float phaseMode = phase == 2 ? 1.0F : 0.0F;

            // Catmull-Rom 细分 4 倍，消除一切低帧折角
            int sub = 4;
            List<Vec3> sBase = new ArrayList<>(pts.size() * sub);
            List<Vec3> sTip = new ArrayList<>(pts.size() * sub);
            int n = pts.size();
            for (int i = 0; i < n - 1; i++) {
                TrailPoint p0 = pts.get(Math.max(0, i - 1));
                TrailPoint p1 = pts.get(i);
                TrailPoint p2 = pts.get(i + 1);
                TrailPoint p3 = pts.get(Math.min(n - 1, i + 2));
                for (int s = 0; s < sub; s++) {
                    float t = s / (float) sub;
                    sBase.add(catmullRom(p0.base, p1.base, p2.base, p3.base, t));
                    sTip.add(catmullRom(p0.tip, p1.tip, p2.tip, p3.tip, t));
                }
            }
            sBase.add(pts.get(n - 1).base);
            sTip.add(pts.get(n - 1).tip);

            BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
            Matrix4f id = new Matrix4f();
            int total = sBase.size();
            for (int i = 0; i < total - 1; i++) {
                float u0 = i / (float) (total - 1);
                float u1 = (i + 1) / (float) (total - 1);
                Vec3 b0 = sBase.get(i);
                Vec3 t0 = sTip.get(i);
                Vec3 b1 = sBase.get(i + 1);
                Vec3 t1 = sTip.get(i + 1);
                // 外刃略微向外延伸 25% 增强夸张张力
                Vec3 tipExt0 = b0.lerp(t0, phase == 2 ? 1.32D : 1.18D);
                Vec3 tipExt1 = b1.lerp(t1, phase == 2 ? 1.32D : 1.18D);
                quad(buf, id,
                        (float) (b0.x - cam.x), (float) (b0.y - cam.y), (float) (b0.z - cam.z), u0, 0.0F,
                        (float) (tipExt0.x - cam.x), (float) (tipExt0.y - cam.y), (float) (tipExt0.z - cam.z), u0, 1.0F,
                        (float) (tipExt1.x - cam.x), (float) (tipExt1.y - cam.y), (float) (tipExt1.z - cam.z), u1, 1.0F,
                        (float) (b1.x - cam.x), (float) (b1.y - cam.y), (float) (b1.z - cam.z), u1, 0.0F,
                        1.0F, 1.0F, 1.0F, 0.96F);
            }
            flushSlash(buf, shader, timeSec, 0.0F, phaseMode, phase == 2 ? 1.55F : 1.30F);
        }
    }

    // ------------------------------------------------------------------
    //  3. 3D 凌空超宽月牙斩击波（对标高质量参考视频的双层发光巨弧！）
    // ------------------------------------------------------------------
    private static void renderSlashWaves(Vec3 cam, long now, float timeSec) {
        if (SLASH_WAVES.isEmpty()) return;
        ShaderInstance shader = JicangguiShaders.slashShader;

        Iterator<SlashWave> it = SLASH_WAVES.iterator();
        while (it.hasNext()) {
            SlashWave w = it.next();
            float prog = (now - w.bornNanos) / 1.0E9F / w.durationSec;
            if (prog >= 1.0F) {
                it.remove();
                continue;
            }
            // 快速向外甩出的 3D 倾斜月牙带
            float expand = 0.65F + (float) Math.pow(prog, 0.55D) * 0.85F;
            double outerR = 2.6D * w.scale * expand;
            double innerR = outerR * (0.42D + prog * 0.22D);
            int segs = 28;
            double halfSpan = Math.toRadians(w.arcSpanDeg * 0.5F);
            double yawRad = Math.toRadians(w.yaw);
            double tiltRad = Math.toRadians(w.tilt);
            double cosT = Math.cos(tiltRad), sinT = Math.sin(tiltRad);
            // 随挥砍略微旋转增强高速斩击动势
            double spinOffset = (prog - 0.35D) * Math.toRadians(36.0D);

            BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
            Matrix4f id = new Matrix4f();

            Vec3 prevIn = null, prevOut = null;
            for (int i = 0; i <= segs; i++) {
                float u = i / (float) segs;
                double a = -halfSpan + u * halfSpan * 2.0D + spinOffset;
                // 局部 XZ 平面（0 朝 +Z），再绕本地 Z 倾斜 tiltRad，再绕世界 Y 旋转 yawRad
                double lx0 = Math.sin(a) * innerR, lz0 = Math.cos(a) * innerR;
                double lx1 = Math.sin(a) * outerR, lz1 = Math.cos(a) * outerR;
                Vec3 pIn = rotateTiltYaw(w.origin, lx0, 0.0D, lz0, cosT, sinT, yawRad);
                Vec3 pOut = rotateTiltYaw(w.origin, lx1, 0.0D, lz1, cosT, sinT, yawRad);
                if (prevIn != null) {
                    float uPrev = (i - 1) / (float) segs;
                    quad(buf, id,
                            (float) (prevIn.x - cam.x), (float) (prevIn.y - cam.y), (float) (prevIn.z - cam.z), uPrev, 0.0F,
                            (float) (prevOut.x - cam.x), (float) (prevOut.y - cam.y), (float) (prevOut.z - cam.z), uPrev, 1.0F,
                            (float) (pOut.x - cam.x), (float) (pOut.y - cam.y), (float) (pOut.z - cam.z), u, 1.0F,
                            (float) (pIn.x - cam.x), (float) (pIn.y - cam.y), (float) (pIn.z - cam.z), u, 0.0F,
                            1.0F, 1.0F, 1.0F, 1.0F);
                }
                prevIn = pIn;
                prevOut = pOut;
            }
            flushSlash(buf, shader, timeSec, prog, w.phaseMode, w.phaseMode > 0.5F ? 1.75F : 1.45F);
        }
    }

    private static Vec3 rotateTiltYaw(Vec3 origin, double lx, double ly, double lz,
                                      double cosT, double sinT, double yawRad) {
        // 倾斜
        double rx = lx * cosT - ly * sinT;
        double ry = lx * sinT + ly * cosT;
        double rz = lz;
        // Minecraft yaw: forward = (-sin(yaw), 0, cos(yaw)), right = (-cos(yaw), 0, -sin(yaw))
        double s = Math.sin(yawRad), c = Math.cos(yawRad);
        double wx = rx * (-c) + rz * (-s);
        double wz = rx * (-s) + rz * c;
        return new Vec3(origin.x + wx, origin.y + ry, origin.z + wz);
    }

    private static void flushSlash(BufferBuilder buf, ShaderInstance shader, float timeSec, float prog,
                                   float phaseMode, float intensity) {
        MeshData mesh = buf.build();
        if (mesh == null) return;
        if (shader != null) {
            setUniform(shader, "Time", timeSec);
            setUniform(shader, "Progress", prog);
            setUniform(shader, "PhaseMode", phaseMode);
            setUniform(shader, "Intensity", intensity);
            RenderSystem.setShader(() -> shader);
        } else {
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        }
        BufferUploader.drawWithShader(mesh);
    }

    // ------------------------------------------------------------------
    //  4. 冲击波双环 / 冲天火柱 / 十字高光预警星芒
    // ------------------------------------------------------------------
    private static void renderBursts(Vec3 cam, long now) {
        if (BURSTS.isEmpty()) return;
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        boolean any = false;

        Iterator<WorldBurst> it = BURSTS.iterator();
        while (it.hasNext()) {
            WorldBurst fx = it.next();
            float t = (now - fx.bornNanos) / 1.0E9F / fx.durationSec;
            if (t >= 1.0F) {
                it.remove();
                continue;
            }
            any = true;
            float alpha = (1.0F - t * t);
            float r = ((fx.color >> 16) & 0xFF) / 255.0F;
            float g = ((fx.color >> 8) & 0xFF) / 255.0F;
            float b = (fx.color & 0xFF) / 255.0F;

            switch (fx.kind) {
                case SHOCKWAVE_RING, FROST_RING, PHASE_TRANS_BURST, APOCALYPSE_IMPACT -> {
                    double rad = fx.scale * (0.20D + Math.pow(t, 0.55D) * 0.95D);
                    drawRing(buf, cam, fx.pos, rad, 0.28F, r, g, b, alpha * 0.9F);
                    drawRing(buf, cam, fx.pos.add(0, 0.14D, 0), rad * 0.86D, 0.14F, 1.0F, 1.0F, 1.0F, alpha * 0.75F);
                }
                case DAWN_CORE_CORRUPT_BURST -> {
                    // 恶魔猩红双层震荡环 + 炽白余烬碎裂星芒（朝之核魔化终末爆裂）
                    double rad = fx.scale * (0.22D + Math.pow(t, 0.48D) * 2.15D);
                    drawRing(buf, cam, fx.pos, rad, 0.32F, 0.88F, 0.08F, 0.09F, alpha * 0.94F);
                    drawRing(buf, cam, fx.pos.add(0, 0.18D, 0), rad * 0.72D, 0.20F, 1.00F, 0.42F, 0.12F, alpha * 0.88F);
                    drawRing(buf, cam, fx.pos.add(0, -0.18D, 0), rad * 0.52D, 0.16F, 1.00F, 0.90F, 0.72F, alpha * 0.76F);
                    float starLen = fx.scale * (0.75F + (float) Math.pow(t, 0.42D) * 2.40F);
                    drawCrossStar(buf, cam, fx.pos, starLen, 1.00F, 0.22F, 0.12F, alpha * 0.96F);
                }
                case FLAME_PILLAR -> {
                    float rad = fx.scale * (0.45F + (1.0F - t) * 0.45F);
                    float h = (4.8F + fx.scale * 1.4F) * Math.min(1.0F, t * 4.5F);
                    drawOctagonPillar(buf, cam, fx.pos, rad, h, r, g, b, alpha * 0.85F);
                    drawOctagonPillar(buf, cam, fx.pos, rad * 0.48F, h * 1.08F, 1.0F, 0.95F, 0.72F, alpha * 0.9F);
                }
                case PARRY_SPARK, GRAB_WARN_SPARK -> {
                    // 刺眼高饱和十字闪光星芒（动画风格！）
                    float len = fx.scale * (0.45F + (float) Math.sin(t * Math.PI) * 1.15F);
                    drawCrossStar(buf, cam, fx.pos, len, r, g, b, alpha);
                }
                default -> {
                    double rad = fx.scale * (0.25D + t * 0.75D);
                    drawRing(buf, cam, fx.pos, rad, 0.35F, r, g, b, alpha * 0.75F);
                }
            }
        }
        if (any) {
            MeshData mesh = buf.build();
            if (mesh != null) BufferUploader.drawWithShader(mesh);
        }
    }

    private static void drawRing(BufferBuilder buf, Vec3 cam, Vec3 center, double radius, float thickFrac,
                                 float r, float g, float b, float a) {
        int segs = 40;
        double inner = Math.max(0.05D, radius * (1.0D - thickFrac));
        double y = center.y + 0.12D;
        Matrix4f id = new Matrix4f();
        for (int i = 0; i < segs; i++) {
            double a0 = Math.PI * 2.0D * i / segs;
            double a1 = Math.PI * 2.0D * (i + 1) / segs;
            double c0 = Math.cos(a0), s0 = Math.sin(a0), c1 = Math.cos(a1), s1 = Math.sin(a1);
            vCol(buf, id, cam, center.x + c0 * inner, y, center.z + s0 * inner, r, g, b, a * 0.15F);
            vCol(buf, id, cam, center.x + c0 * radius, y, center.z + s0 * radius, r, g, b, a);
            vCol(buf, id, cam, center.x + c1 * radius, y, center.z + s1 * radius, r, g, b, a);
            vCol(buf, id, cam, center.x + c0 * inner, y, center.z + s0 * inner, r, g, b, a * 0.15F);
            vCol(buf, id, cam, center.x + c1 * radius, y, center.z + s1 * radius, r, g, b, a);
            vCol(buf, id, cam, center.x + c1 * inner, y, center.z + s1 * inner, r, g, b, a * 0.15F);
        }
    }

    private static void drawOctagonPillar(BufferBuilder buf, Vec3 cam, Vec3 base, float rad, float height,
                                          float r, float g, float b, float a) {
        int segs = 8;
        Matrix4f id = new Matrix4f();
        for (int i = 0; i < segs; i++) {
            double a0 = Math.PI * 2.0D * i / segs;
            double a1 = Math.PI * 2.0D * (i + 1) / segs;
            double x0 = base.x + Math.cos(a0) * rad, z0 = base.z + Math.sin(a0) * rad;
            double x1 = base.x + Math.cos(a1) * rad, z1 = base.z + Math.sin(a1) * rad;
            vCol(buf, id, cam, x0, base.y, z0, r, g, b, a);
            vCol(buf, id, cam, x0, base.y + height, z0, r, g, b, a * 0.15F);
            vCol(buf, id, cam, x1, base.y + height, z1, r, g, b, a * 0.15F);
            vCol(buf, id, cam, x0, base.y, z0, r, g, b, a);
            vCol(buf, id, cam, x1, base.y + height, z1, r, g, b, a * 0.15F);
            vCol(buf, id, cam, x1, base.y, z1, r, g, b, a);
        }
    }

    private static void drawCrossStar(BufferBuilder buf, Vec3 cam, Vec3 center, float len,
                                      float r, float g, float b, float a) {
        Matrix4f id = new Matrix4f();
        float w = len * 0.14F;
        // 3 条正交锋利菱形光刺 (X / Y / Z)
        double[][] axes = {{len, 0, 0}, {0, len * 1.15, 0}, {0, 0, len}};
        double[][] perp = {{0, w, 0}, {w, 0, 0}, {0, w, 0}};
        for (int i = 0; i < 3; i++) {
            double ax = axes[i][0], ay = axes[i][1], az = axes[i][2];
            double px = perp[i][0], py = perp[i][1], pz = perp[i][2];
            // 上半菱形 + 下半菱形
            vCol(buf, id, cam, center.x - ax, center.y - ay, center.z - az, r, g, b, 0.0F);
            vCol(buf, id, cam, center.x + px, center.y + py, center.z + pz, 1.0F, 1.0F, 1.0F, a);
            vCol(buf, id, cam, center.x + ax, center.y + ay, center.z + az, r, g, b, 0.0F);
            vCol(buf, id, cam, center.x - ax, center.y - ay, center.z - az, r, g, b, 0.0F);
            vCol(buf, id, cam, center.x + ax, center.y + ay, center.z + az, r, g, b, 0.0F);
            vCol(buf, id, cam, center.x - px, center.y - py, center.z - pz, 1.0F, 1.0F, 1.0F, a);
        }
    }

    // ------------------------------------------------------------------
    //  5. 程序火焰着色器管线：赤炎焚面喷射 / 贯胸穿背炽焰束 (jicanggui_flame.fsh)
    // ------------------------------------------------------------------
    private static void renderFlameJets(Vec3 cam, long now, float timeSec) {
        if (FLAME_JETS.isEmpty()) return;
        ShaderInstance shader = JicangguiShaders.flameShader;
        Matrix4f id = new Matrix4f();

        Iterator<WorldBurst> it = FLAME_JETS.iterator();
        while (it.hasNext()) {
            WorldBurst fx = it.next();
            float prog = (now - fx.bornNanos) / 1.0E9F / fx.durationSec;
            if (prog >= 1.0F) {
                it.remove();
                continue;
            }
            float env = Math.min(1.0F, prog * 6.0F) * (1.0F - prog * prog);
            float s = fx.scale;
            float swirlPhase = timeSec * 14.0F + prog * 10.0F;

            BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
            float shaderProg = prog * 0.85F;
            float shaderIntensity = 1.55F;

            if (fx.kind == VfxKind.PIERCE_FLAME_SPEAR) {
                // 穿背定向炽焰贯刺束：沿熔岩巨剑刺击方向高速射出细长锐利火焰枪芒 + 双股紧缠余烬丝带
                double yRad = Math.toRadians(fx.yaw);
                double pRad = Math.toRadians(fx.pitch);
                double cosP = Math.cos(pRad);
                Vec3 fwd = new Vec3(-Math.sin(yRad) * cosP, -Math.sin(pRad), Math.cos(yRad) * cosP).normalize();
                Vec3 worldUp = Math.abs(fwd.y) > 0.95D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
                Vec3 right = fwd.cross(worldUp).normalize();
                Vec3 up = right.cross(fwd).normalize();

                double extend = Math.min(1.0D, 0.35D + Math.pow(prog, 0.35D) * 0.85D);
                double spearLen = 3.15D * s * extend;
                // 锐利熔岩外焰尾流（前宽后尖收束成利枪形态）
                drawFlameTube(buf, id, cam, fx.pos.subtract(fwd.scale(0.12D)), fwd, right, up,
                        spearLen * 0.90D, 0.30F * s, 0.08F * s, 16, 5, swirlPhase * 1.1F, 0.85F,
                        1.00F, 0.42F, 0.10F, env * 0.90F);
                // 炽白金黄高能贯刺枪芯
                drawFlameTube(buf, id, cam, fx.pos.subtract(fwd.scale(0.06D)), fwd, right, up,
                        spearLen, 0.15F * s, 0.025F * s, 14, 5, -swirlPhase * 1.5F, -1.2F,
                        1.00F, 0.97F, 0.82F, env * 0.98F);
                // 2 条紧贴穿刺轴高速甩出的螺旋炽焰丝带
                for (int rIdx = 0; rIdx < 2; rIdx++) {
                    double baseAng = (Math.PI * rIdx) + swirlPhase * 0.65D;
                    drawHelicalFlameRibbon(buf, id, cam, fx.pos, fwd, right, up,
                            spearLen * 0.95D, 0.24F * s, 0.06F * s, 0.14F * s, baseAng, 1.4D, 12,
                            1.00F, 0.78F, 0.28F, env * 0.88F);
                }
                shaderProg = prog * 0.95F;
                shaderIntensity = 1.65F;
            } else {
                // IGNI_FLAME_JET：掐脖赤炎焚面体积喷火 + 包裹火涡
                double yRad = Math.toRadians(fx.yaw);
                double pRad = Math.toRadians(fx.pitch);
                double cosP = Math.cos(pRad);
                Vec3 fwd = new Vec3(-Math.sin(yRad) * cosP, -Math.sin(pRad), Math.cos(yRad) * cosP).normalize();
                Vec3 worldUp = Math.abs(fwd.y) > 0.95D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
                Vec3 right = fwd.cross(worldUp).normalize();
                Vec3 up = right.cross(fwd).normalize();

                double reach = (2.35D * s) * Math.min(1.0D, 0.48D + Math.pow(prog, 0.40D) * 0.72D);
                Vec3 victimCenter = fx.pos.add(fwd.scale(0.42D * s)).add(0.0D, -0.30D, 0.0D);
                boolean fpClose = cam.distanceToSqr(victimCenter.add(0.0D, 0.30D, 0.0D)) < 2.25D;
                float fpEyeAtten = fpClose ? 0.45F : 1.0F;
                double fpVortexDrop = fpClose ? -0.34D : 0.0D;

                Vec3 vortexBase = victimCenter.add(0.0D, -0.78D + fpVortexDrop, 0.0D);
                Vec3 vUp = new Vec3(0.0D, 1.0D, 0.0D);
                Vec3 vRight = new Vec3(1.0D, 0.0D, 0.0D);
                Vec3 vFwd = new Vec3(0.0D, 0.0D, 1.0D);
                drawFlameTube(buf, id, cam, vortexBase, vUp, vRight, vFwd,
                        1.85D * Math.min(1.25F, s), 0.72F * s, 0.95F * s, 18, 5, swirlPhase, 1.25F,
                        1.00F, 0.52F, 0.16F, env * 0.82F * fpEyeAtten);
                drawFlameTube(buf, id, cam, vortexBase.add(0.0D, 0.10D, 0.0D), vUp, vRight, vFwd,
                        1.55D * Math.min(1.25F, s), 0.46F * s, 0.58F * s, 14, 4, -swirlPhase * 1.35F, -1.6F,
                        1.00F, 0.92F, 0.58F, env * 0.88F * fpEyeAtten);

                drawFlameTube(buf, id, cam, fx.pos.subtract(fwd.scale(0.10D)), fwd, right, up,
                        reach, 0.30F * s, 1.05F * s, 20, 6, swirlPhase * 0.9F, 0.95F,
                        1.00F, 0.46F, 0.14F, env * 0.85F * (fpClose ? 0.55F : 1.0F));
                drawFlameTube(buf, id, cam, fx.pos.subtract(fwd.scale(0.06D)), fwd, right, up,
                        reach * 0.78D, 0.18F * s, 0.50F * s, 14, 5, -swirlPhase * 1.4F, -1.2F,
                        1.00F, 0.98F, 0.86F, env * 0.96F * fpEyeAtten);

                for (int rIdx = 0; rIdx < 3; rIdx++) {
                    double baseAng = (Math.PI * 2.0D * rIdx / 3.0D) + swirlPhase * 0.55D;
                    drawHelicalFlameRibbon(buf, id, cam, fx.pos.subtract(fwd.scale(0.05D)), fwd, right, up,
                            reach * 0.96D, 0.28F * s, 0.86F * s, 0.32F * s, baseAng, 1.9D, 14,
                            1.00F, 0.78F, 0.30F, env * 0.92F * (fpClose ? 0.65F : 1.0F));
                }

                double ringR0 = 0.25D * s + prog * 0.45D * s;
                double ringR1 = ringR0 + 0.65D * s;
                drawRadialFlameFlare(buf, id, cam, victimCenter.add(0.0D, 0.28D + fpVortexDrop, 0.0D), right, up, fwd,
                        ringR0, ringR1, 18, swirlPhase * 0.4F, 1.00F, 0.72F, 0.24F, env * 0.78F * fpEyeAtten);
            }

            MeshData mesh = buf.build();
            if (mesh != null) {
                if (shader != null) {
                    setUniform(shader, "Time", timeSec);
                    setUniform(shader, "Progress", shaderProg);
                    setUniform(shader, "Intensity", shaderIntensity);
                    RenderSystem.setShader(() -> shader);
                } else {
                    RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                }
                BufferUploader.drawWithShader(mesh);
            }
        }
    }

    /** 沿指定轴向绘制带螺旋 UV 扭曲的体积火焰管（供 jicanggui_flame.fsh 程序火舌侵蚀）。 */
    private static void drawFlameTube(BufferBuilder buf, Matrix4f m, Vec3 cam, Vec3 origin,
                                      Vec3 axis, Vec3 right, Vec3 up,
                                      double len, float startR, float endR, int segs, int rings,
                                      float phase, float twistTurns,
                                      float cr, float cg, float cb, float alpha) {
        for (int s = 0; s < rings; s++) {
            float f0 = s / (float) rings;
            float f1 = (s + 1) / (float) rings;
            Vec3 c0 = origin.add(axis.scale(len * f0));
            Vec3 c1 = origin.add(axis.scale(len * f1));
            // 前段快速膨开包住目标，后段自然收束飘散
            float shape0 = (float) Math.pow(f0, 0.55D);
            float shape1 = (float) Math.pow(f1, 0.55D);
            float rad0 = (startR + (endR - startR) * shape0) * (1.0F + 0.12F * (float) Math.sin(phase - f0 * 6.5F));
            float rad1 = (startR + (endR - startR) * shape1) * (1.0F + 0.12F * (float) Math.sin(phase - f1 * 6.5F));
            double tw0 = f0 * twistTurns * Math.PI * 2.0D;
            double tw1 = f1 * twistTurns * Math.PI * 2.0D;

            for (int i = 0; i < segs; i++) {
                float u0 = i / (float) segs;
                float u1 = (i + 1) / (float) segs;
                double a00 = u0 * Math.PI * 2.0D + tw0;
                double a01 = u1 * Math.PI * 2.0D + tw0;
                double a10 = u0 * Math.PI * 2.0D + tw1;
                double a11 = u1 * Math.PI * 2.0D + tw1;

                Vec3 p00 = c0.add(right.scale(Math.cos(a00) * rad0)).add(up.scale(Math.sin(a00) * rad0));
                Vec3 p01 = c0.add(right.scale(Math.cos(a01) * rad0)).add(up.scale(Math.sin(a01) * rad0));
                Vec3 p10 = c1.add(right.scale(Math.cos(a10) * rad1)).add(up.scale(Math.sin(a10) * rad1));
                Vec3 p11 = c1.add(right.scale(Math.cos(a11) * rad1)).add(up.scale(Math.sin(a11) * rad1));

                quad(buf, m,
                        (float) (p00.x - cam.x), (float) (p00.y - cam.y), (float) (p00.z - cam.z), u0, f0,
                        (float) (p10.x - cam.x), (float) (p10.y - cam.y), (float) (p10.z - cam.z), u0, f1,
                        (float) (p11.x - cam.x), (float) (p11.y - cam.y), (float) (p11.z - cam.z), u1, f1,
                        (float) (p01.x - cam.x), (float) (p01.y - cam.y), (float) (p01.z - cam.z), u1, f0,
                        cr, cg, cb, alpha);
            }
        }
    }

    /** 绕轴高速盘旋的 3D 螺旋烈焰丝带。 */
    private static void drawHelicalFlameRibbon(BufferBuilder buf, Matrix4f m, Vec3 cam, Vec3 origin,
                                               Vec3 axis, Vec3 right, Vec3 up,
                                               double len, float startR, float endR, float ribbonHalfW,
                                               double startAngle, double turns, int steps,
                                               float cr, float cg, float cb, float alpha) {
        Vec3 prevA = null, prevB = null;
        float prevV = 0.0F;
        for (int i = 0; i <= steps; i++) {
            float f = i / (float) steps;
            double ang = startAngle + f * turns * Math.PI * 2.0D;
            double rad = startR + (endR - startR) * Math.pow(f, 0.62D);
            double ca = Math.cos(ang), sa = Math.sin(ang);
            Vec3 radial = right.scale(ca).add(up.scale(sa));
            Vec3 center = origin.add(axis.scale(len * f)).add(radial.scale(rad));
            double halfW = ribbonHalfW * (0.55D + 0.75D * Math.sin(f * Math.PI));
            Vec3 offset = radial.scale(halfW * 0.72D).add(axis.scale(halfW * 0.45D));
            Vec3 pa = center.subtract(offset);
            Vec3 pb = center.add(offset);
            if (prevA != null) {
                quad(buf, m,
                        (float) (prevA.x - cam.x), (float) (prevA.y - cam.y), (float) (prevA.z - cam.z), 0.15F, prevV,
                        (float) (pa.x - cam.x), (float) (pa.y - cam.y), (float) (pa.z - cam.z), 0.15F, f,
                        (float) (pb.x - cam.x), (float) (pb.y - cam.y), (float) (pb.z - cam.z), 0.85F, f,
                        (float) (prevB.x - cam.x), (float) (prevB.y - cam.y), (float) (prevB.z - cam.z), 0.85F, prevV,
                        cr, cg, cb, alpha);
            }
            prevA = pa;
            prevB = pb;
            prevV = f;
        }
    }

    /** 玩家胸前炸开的径向火焰爆冲环（垂直于喷射轴略带前倾）。 */
    private static void drawRadialFlameFlare(BufferBuilder buf, Matrix4f m, Vec3 cam, Vec3 center,
                                             Vec3 right, Vec3 up, Vec3 fwd,
                                             double innerR, double outerR, int segs, float spin,
                                             float cr, float cg, float cb, float alpha) {
        for (int i = 0; i < segs; i++) {
            float u0 = i / (float) segs;
            float u1 = (i + 1) / (float) segs;
            double a0 = u0 * Math.PI * 2.0D + spin;
            double a1 = u1 * Math.PI * 2.0D + spin;
            Vec3 d0 = right.scale(Math.cos(a0)).add(up.scale(Math.sin(a0)));
            Vec3 d1 = right.scale(Math.cos(a1)).add(up.scale(Math.sin(a1)));
            Vec3 p00 = center.add(d0.scale(innerR));
            Vec3 p01 = center.add(d1.scale(innerR));
            Vec3 p10 = center.add(d0.scale(outerR)).add(fwd.scale(0.28D));
            Vec3 p11 = center.add(d1.scale(outerR)).add(fwd.scale(0.28D));
            quad(buf, m,
                    (float) (p00.x - cam.x), (float) (p00.y - cam.y), (float) (p00.z - cam.z), u0, 0.10F,
                    (float) (p10.x - cam.x), (float) (p10.y - cam.y), (float) (p10.z - cam.z), u0, 0.92F,
                    (float) (p11.x - cam.x), (float) (p11.y - cam.y), (float) (p11.z - cam.z), u1, 0.92F,
                    (float) (p01.x - cam.x), (float) (p01.y - cam.y), (float) (p01.z - cam.z), u1, 0.10F,
                    cr, cg, cb, alpha);
        }
    }

    // ------------------------------------------------------------------
    //  5. 火弹 / 迫击陨炎 Catmull-Rom 发光尾迹丝带（相机朝向双层丝带）
    // ------------------------------------------------------------------
    private static void renderProjectileTrails(Vec3 cam, long now, boolean emissiveBeacon) {
        if (PROJ_TRAILS.isEmpty()) return;

        if (!emissiveBeacon) {
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
        }
        BufferBuilder buf = emissiveBeacon
                ? Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.BLOCK)
                : Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f id = new Matrix4f();
        boolean any = false;

        Iterator<Map.Entry<Integer, ProjTrail>> it = PROJ_TRAILS.entrySet().iterator();
        while (it.hasNext()) {
            ProjTrail trail = it.next().getValue();
            long maxAge = trail.mortar ? 400_000_000L : 340_000_000L;
            // 火球落地/命中消失后：整体拖尾在 0.24 秒内平滑收束消融至落点，避免粗平断头长时间滞空
            float finishFade = 1.0F;
            if (trail.finished) {
                float p = (now - trail.finishNanos) / 240_000_000.0F;
                if (p >= 1.0F) {
                    it.remove();
                    continue;
                }
                finishFade = (1.0F - p) * (1.0F - p);
            }
            List<ProjTrailSample> pts = trail.samples;
            pts.removeIf(s -> (now - s.bornNanos) > maxAge);
            if (pts.size() < 2) {
                if (pts.isEmpty()) it.remove();
                continue;
            }

            // Catmull-Rom 3 倍细分，让贝塞尔弧线与高抛穹顶尾迹极致顺滑
            int sub = 3;
            int n = pts.size();
            List<Vec3> splinePos = new ArrayList<>(n * sub + 1);
            List<Float> splineLife = new ArrayList<>(n * sub + 1);
            for (int i = 0; i < n - 1; i++) {
                Vec3 p0 = pts.get(Math.max(0, i - 1)).pos;
                Vec3 p1 = pts.get(i).pos;
                Vec3 p2 = pts.get(i + 1).pos;
                Vec3 p3 = pts.get(Math.min(n - 1, i + 2)).pos;
                long t1 = pts.get(i).bornNanos;
                long t2 = pts.get(i + 1).bornNanos;
                for (int s = 0; s < sub; s++) {
                    float frac = s / (float) sub;
                    splinePos.add(catmullRom(p0, p1, p2, p3, frac));
                    long born = t1 + (long) ((t2 - t1) * frac);
                    float lifeFade = Math.max(0.0F, Math.min(1.0F, 1.0F - (now - born) / (float) maxAge));
                    splineLife.add(lifeFade);
                }
            }
            ProjTrailSample last = pts.get(n - 1);
            splinePos.add(last.pos);
            splineLife.add(Math.max(0.0F, Math.min(1.0F, 1.0F - (now - last.bornNanos) / (float) maxAge)));

            int total = splinePos.size();
            if (total < 2) continue;
            Vec3[] sides = new Vec3[total];
            Vec3 fallbackSide = new Vec3(0.0D, 1.0D, 0.0D);
            for (int i = 0; i < total; i++) {
                Vec3 prev = splinePos.get(Math.max(0, i - 1));
                Vec3 next = splinePos.get(Math.min(total - 1, i + 1));
                Vec3 tan = next.subtract(prev);
                if (tan.lengthSqr() < 1.0E-8D) {
                    sides[i] = fallbackSide;
                    continue;
                }
                tan = tan.normalize();
                Vec3 toCam = cam.subtract(splinePos.get(i));
                Vec3 side = tan.cross(toCam);
                if (side.lengthSqr() < 1.0E-8D) {
                    side = tan.cross(new Vec3(0.0D, 1.0D, 0.0D));
                    if (side.lengthSqr() < 1.0E-8D) side = new Vec3(1.0D, 0.0D, 0.0D);
                }
                side = side.normalize();
                // 保持相邻顶点法向一致，防止丝带拧麻花
                if (i > 0 && side.dot(sides[i - 1]) < 0.0D) {
                    side = side.scale(-1.0D);
                }
                sides[i] = side;
                fallbackSide = side;
            }

            double outerBaseW = trail.mortar ? 0.44D : 0.26D;
            double innerBaseW = trail.mortar ? 0.18D : 0.11D;
            if (emissiveBeacon) {
                float[] envs = new float[total];
                for (int i = 0; i < total; i++) {
                    float f = i / (float) (total - 1);
                    float lf = splineLife.get(i);
                    float tip = trail.finished ? Math.min(1.0F, (1.0F - f) * 7.5F + 0.18F) : 1.0F;
                    envs[i] = (float) Math.pow(f, 0.72D) * lf * finishFade * tip;
                }
                // 先绘制全部外层橙红烈焰带，再绘制全部内层灼白炽核流带，防止相邻外层覆压炽核
                for (int i = 0; i < total - 1; i++) {
                    float env0 = envs[i];
                    float env1 = envs[i + 1];
                    if (Math.max(env0, env1) < 0.03F) continue;
                    float f0 = i / (float) (total - 1);
                    float f1 = (i + 1) / (float) (total - 1);
                    Vec3 c0 = splinePos.get(i);
                    Vec3 c1 = splinePos.get(i + 1);
                    Vec3 s0 = sides[i];
                    Vec3 s1 = sides[i + 1];

                    double ow0 = outerBaseW * env0;
                    double ow1 = outerBaseW * env1;
                    float or0 = 0.88F + 0.12F * f0, og0 = 0.24F + 0.36F * f0, ob0 = 0.04F + 0.12F * f0 * f0;
                    float or1 = 0.88F + 0.12F * f1, og1 = 0.24F + 0.36F * f1, ob1 = 0.04F + 0.12F * f1 * f1;
                    float oa0 = 0.52F + 0.24F * env0;
                    float oa1 = 0.52F + 0.24F * env1;
                    emitRibbonQuadBlock(buf, id, cam, c0, s0, ow0, c1, s1, ow1, f0, f1,
                            or0, og0, ob0, oa0, or1, og1, ob1, oa1);
                    any = true;
                }
                for (int i = 0; i < total - 1; i++) {
                    float env0 = envs[i];
                    float env1 = envs[i + 1];
                    if (Math.max(env0, env1) < 0.03F) continue;
                    float f0 = i / (float) (total - 1);
                    float f1 = (i + 1) / (float) (total - 1);
                    Vec3 c0 = splinePos.get(i);
                    Vec3 c1 = splinePos.get(i + 1);
                    Vec3 s0 = sides[i];
                    Vec3 s1 = sides[i + 1];

                    double iw0 = innerBaseW * env0 * env0;
                    double iw1 = innerBaseW * env1 * env1;
                    float ir0 = 1.00F, ig0 = 0.64F + 0.32F * f0, ib0 = 0.18F + 0.60F * f0 * f0;
                    float ir1 = 1.00F, ig1 = 0.64F + 0.32F * f1, ib1 = 0.18F + 0.60F * f1 * f1;
                    float ia0 = 0.58F + 0.38F * env0;
                    float ia1 = 0.58F + 0.38F * env1;
                    emitRibbonQuadBlock(buf, id, cam, c0, s0, iw0, c1, s1, iw1, f0, f1,
                            ir0, ig0, ib0, ia0, ir1, ig1, ib1, ia1);
                    any = true;
                }
            } else {
                for (int i = 0; i < total - 1; i++) {
                    float f0 = i / (float) (total - 1);
                    float f1 = (i + 1) / (float) (total - 1);
                    float lf0 = splineLife.get(i);
                    float lf1 = splineLife.get(i + 1);
                    // 触地消失后对最前端略做柔和尖缩，消除无火球遮挡时的平头方角
                    float tip0 = trail.finished ? Math.min(1.0F, (1.0F - f0) * 7.5F + 0.18F) : 1.0F;
                    float tip1 = trail.finished ? Math.min(1.0F, (1.0F - f1) * 7.5F + 0.18F) : 1.0F;
                    float env0 = (float) Math.pow(f0, 0.72D) * lf0 * finishFade * tip0;
                    float env1 = (float) Math.pow(f1, 0.72D) * lf1 * finishFade * tip1;

                    Vec3 c0 = splinePos.get(i);
                    Vec3 c1 = splinePos.get(i + 1);
                    Vec3 s0 = sides[i];
                    Vec3 s1 = sides[i + 1];

                    // 外层：深绯红尾端 → 熔岩炽橙中段 → 金橙前端
                    double ow0 = outerBaseW * (0.08D + 0.92D * env0);
                    double ow1 = outerBaseW * (0.08D + 0.92D * env1);
                    float or0 = 0.82F + 0.18F * f0, og0 = 0.10F + 0.60F * f0 * f0, ob0 = 0.02F + 0.16F * f0 * f0;
                    float or1 = 0.82F + 0.18F * f1, og1 = 0.10F + 0.60F * f1 * f1, ob1 = 0.02F + 0.16F * f1 * f1;
                    float oa0 = 0.84F * env0;
                    float oa1 = 0.84F * env1;
                    emitRibbonQuad(buf, id, cam, c0, s0, ow0, c1, s1, ow1, or0, og0, ob0, oa0, or1, og1, ob1, oa1);

                    // 内层：灼白金黄炽核流带
                    double iw0 = innerBaseW * (0.05D + 0.95D * env0);
                    double iw1 = innerBaseW * (0.05D + 0.95D * env1);
                    float ir0 = 1.00F, ig0 = 0.58F + 0.40F * f0, ib0 = 0.14F + 0.72F * f0 * f0;
                    float ir1 = 1.00F, ig1 = 0.58F + 0.40F * f1, ib1 = 0.14F + 0.72F * f1 * f1;
                    float ia0 = 0.92F * env0 * env0;
                    float ia1 = 0.92F * env1 * env1;
                    emitRibbonQuad(buf, id, cam, c0, s0, iw0, c1, s1, iw1, ir0, ig0, ib0, ia0, ir1, ig1, ib1, ia1);
                    any = true;
                }
            }
        }

        if (any) {
            MeshData mesh = buf.build();
            if (mesh != null) BufferUploader.drawWithShader(mesh);
        }
    }

    private static void emitRibbonQuadBlock(BufferBuilder buf, Matrix4f m, Vec3 cam,
                                            Vec3 c0, Vec3 s0, double w0,
                                            Vec3 c1, Vec3 s1, double w1,
                                            float u0, float u1,
                                            float r0, float g0, float b0, float a0,
                                            float r1, float g1, float b1, float a1) {
        double p0lx = c0.x - s0.x * w0, p0ly = c0.y - s0.y * w0, p0lz = c0.z - s0.z * w0;
        double p0rx = c0.x + s0.x * w0, p0ry = c0.y + s0.y * w0, p0rz = c0.z + s0.z * w0;
        double p1lx = c1.x - s1.x * w1, p1ly = c1.y - s1.y * w1, p1lz = c1.z - s1.z * w1;
        double p1rx = c1.x + s1.x * w1, p1ry = c1.y + s1.y * w1, p1rz = c1.z + s1.z * w1;
        vBlock(buf, m, cam, p0lx, p0ly, p0lz, u0, 0.0F, r0, g0, b0, a0);
        vBlock(buf, m, cam, p0rx, p0ry, p0rz, u0, 1.0F, r0, g0, b0, a0);
        vBlock(buf, m, cam, p1rx, p1ry, p1rz, u1, 1.0F, r1, g1, b1, a1);
        vBlock(buf, m, cam, p0lx, p0ly, p0lz, u0, 0.0F, r0, g0, b0, a0);
        vBlock(buf, m, cam, p1rx, p1ry, p1rz, u1, 1.0F, r1, g1, b1, a1);
        vBlock(buf, m, cam, p1lx, p1ly, p1lz, u1, 0.0F, r1, g1, b1, a1);
    }

    private static void vBlock(BufferBuilder buf, Matrix4f m, Vec3 cam, double x, double y, double z,
                               float u, float v, float r, float g, float b, float a) {
        buf.addVertex(m, (float) (x - cam.x), (float) (y - cam.y), (float) (z - cam.z))
                .setColor(r, g, b, a)
                .setUv(u, v)
                .setLight(LightTexture.FULL_BRIGHT)
                .setNormal(0, 1, 0);
    }

    private static void emitRibbonQuad(BufferBuilder buf, Matrix4f m, Vec3 cam,
                                       Vec3 c0, Vec3 s0, double w0,
                                       Vec3 c1, Vec3 s1, double w1,
                                       float r0, float g0, float b0, float a0,
                                       float r1, float g1, float b1, float a1) {
        double p0lx = c0.x - s0.x * w0, p0ly = c0.y - s0.y * w0, p0lz = c0.z - s0.z * w0;
        double p0rx = c0.x + s0.x * w0, p0ry = c0.y + s0.y * w0, p0rz = c0.z + s0.z * w0;
        double p1lx = c1.x - s1.x * w1, p1ly = c1.y - s1.y * w1, p1lz = c1.z - s1.z * w1;
        double p1rx = c1.x + s1.x * w1, p1ry = c1.y + s1.y * w1, p1rz = c1.z + s1.z * w1;
        vCol(buf, m, cam, p0lx, p0ly, p0lz, r0, g0, b0, a0);
        vCol(buf, m, cam, p0rx, p0ry, p0rz, r0, g0, b0, a0);
        vCol(buf, m, cam, p1rx, p1ry, p1rz, r1, g1, b1, a1);
        vCol(buf, m, cam, p0lx, p0ly, p0lz, r0, g0, b0, a0);
        vCol(buf, m, cam, p1rx, p1ry, p1rz, r1, g1, b1, a1);
        vCol(buf, m, cam, p1lx, p1ly, p1lz, r1, g1, b1, a1);
    }

    private static void quad(BufferBuilder b, Matrix4f m,
                             float x0, float y0, float z0, float u0, float v0,
                             float x1, float y1, float z1, float u1, float v1,
                             float x2, float y2, float z2, float u2, float v2,
                             float x3, float y3, float z3, float u3, float v3,
                             float r, float g, float bl, float a) {
        b.addVertex(m, x0, y0, z0).setUv(u0, v0).setColor(r, g, bl, a);
        b.addVertex(m, x1, y1, z1).setUv(u1, v1).setColor(r, g, bl, a);
        b.addVertex(m, x2, y2, z2).setUv(u2, v2).setColor(r, g, bl, a);
        b.addVertex(m, x0, y0, z0).setUv(u0, v0).setColor(r, g, bl, a);
        b.addVertex(m, x2, y2, z2).setUv(u2, v2).setColor(r, g, bl, a);
        b.addVertex(m, x3, y3, z3).setUv(u3, v3).setColor(r, g, bl, a);
    }

    private static void vCol(BufferBuilder buf, Matrix4f m, Vec3 cam, double x, double y, double z,
                             float r, float g, float b, float a) {
        buf.addVertex(m, (float) (x - cam.x), (float) (y - cam.y), (float) (z - cam.z)).setColor(r, g, b, a);
    }

    private static Vec3 catmullRom(Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, float t) {
        double t2 = t * t;
        double t3 = t2 * t;
        double x = 0.5 * ((2 * p1.x) + (-p0.x + p2.x) * t + (2 * p0.x - 5 * p1.x + 4 * p2.x - p3.x) * t2 + (-p0.x + 3 * p1.x - 3 * p2.x + p3.x) * t3);
        double y = 0.5 * ((2 * p1.y) + (-p0.y + p2.y) * t + (2 * p0.y - 5 * p1.y + 4 * p2.y - p3.y) * t2 + (-p0.y + 3 * p1.y - 3 * p2.y + p3.y) * t3);
        double z = 0.5 * ((2 * p1.z) + (-p0.z + p2.z) * t + (2 * p0.z - 5 * p1.z + 4 * p2.z - p3.z) * t2 + (-p0.z + 3 * p1.z - 3 * p2.z + p3.z) * t3);
        return new Vec3(x, y, z);
    }

    private static void setUniform(ShaderInstance shader, String name, float val) {
        var u = shader.getUniform(name);
        if (u != null) u.set(val);
    }
}
