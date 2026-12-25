package com.plumejade.lensouls.wenjing.client.vfx;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.plumejade.lensouls.boss.StunPauseHelper;
import com.plumejade.lensouls.jicanggui.entity.FakeDebrisEntity;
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
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Matrix4f;
import org.joml.FrustumIntersection;
import org.lwjgl.opengl.GL11;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 文镜世界空间 3A 级 GLSL 多通道特效总渲染器（{@code RenderLevelStageEvent.AFTER_LEVEL}，原生与 Iris 光影 100% 兼容）：
 * <ul>
 *   <li>局部偏移挂点实时叠加 {@code partialTick}、棱镜目标实体直连插值、斩舰炮本地 144fps 连续横扫，彻底零顿挫；</li>
 *   <li>幽灵流光狼移入 {@code AFTER_LEVEL} 队列渲染，彻底解决 Iris 光影隐身问题，完整支持出生实体化与消融动画；</li>
 *   <li>全特效统一平滑切入 / 切出动画（护盾撑开/淡出、引擎推力插值、连线沿轴展开、法阵缩放、弹幕绽放淡出）；</li>
 *   <li>背包双推进器 + 脚下 {@code tail_keel} 三推进器 3D 离子喷焰、全息层析打印构筑、季沧癸级贴地高光预警与能源虹吸弧线。</li>
 * </ul>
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
        Vec3 lastTrackedPos;
        Vec3 lockedBeamOrigin;
        long displayStartNanos;
        boolean shellSpawned;

        float progress(long now) {
            long start = displayStartNanos != 0L ? displayStartNanos : bornNanos;
            return Mth.clamp((now - start) / 1.0E9F / durationSec, 0.0F, 1.0F);
        }

        TransientFx(WenJingVfxPayload p) {
            this.kind = p.kind();
            this.pos = p.pos();
            this.endPos = p.endPos();
            this.scale = p.scale();
            this.color = p.color() != 0 ? p.color() : 0x00DCFF;
            this.durationSec = Math.max(0.14F, p.durationTicks() / 20.0F);
            this.extraInt = p.extraInt();
            this.bornNanos = System.nanoTime();
            this.lastTrackedPos = p.pos();
        }
    }

    private static final class WolfMeshSubmission {
        final List<Float> quads;
        final float mode, progress, intensity, r, g, b, a;

        WolfMeshSubmission(List<Float> quads, float mode, float progress, float intensity,
                           float r, float g, float b, float a) {
            this.quads = quads;
            this.mode = mode;
            this.progress = progress;
            this.intensity = intensity;
            this.r = r; this.g = g; this.b = b; this.a = a;
        }
    }

    /**
     * 无人机解除构筑淡出网格提交项：在 AFTER_LEVEL（着色器天空之后）以禁写深度 + 背面剔除 + 由远及近排序混合绘制，
     * 彻底杜绝实体半透明 pass 写入主深度缓冲导致的着色器天空被抠出原版蓝天轮廓。
     * quads 每面 23 float：4 顶点 (x,y,z,u,v) 共 20 + 面法线 (nx,ny,nz) 共 3。
     */
    private static final class DroneFadeSubmission {
        final List<Float> quads;
        final ResourceLocation baseTex;
        final ResourceLocation emissiveTex;
        final double centerX, centerY, centerZ;
        final float r, g, b, bodyAlpha, emissiveAlpha, lightFactor;

        DroneFadeSubmission(List<Float> quads, ResourceLocation baseTex, ResourceLocation emissiveTex,
                            Vec3 center, float r, float g, float b,
                            float bodyAlpha, float emissiveAlpha, float lightFactor) {
            this.quads = quads;
            this.baseTex = baseTex;
            this.emissiveTex = emissiveTex;
            this.centerX = center.x;
            this.centerY = center.y;
            this.centerZ = center.z;
            this.r = r;
            this.g = g;
            this.b = b;
            this.bodyAlpha = bodyAlpha;
            this.emissiveAlpha = emissiveAlpha;
            this.lightFactor = lightFactor;
        }
    }

    private static final class ShellCasing {
        final Vec3 origin, vel;
        final long bornNanos;
        final float spinPhase;

        ShellCasing(Vec3 origin, Vec3 vel, long bornNanos, float spinPhase) {
            this.origin = origin;
            this.vel = vel;
            this.bornNanos = bornNanos;
            this.spinPhase = spinPhase;
        }
    }

    /** 144fps 纯本地连续匀速演算【矩阵斩舰炮】（服务端权威阻尼俯仰 + 3D 地形截断 + 弧形贴面灼痕采样）。 */
    private static final class LocalSweepCannon {
        final int bossId;
        final Vec3 fallbackOrigin;
        final float startYawDeg;
        final float sweepSpanDeg;
        final float length;
        final float scale;
        final float durationSec;
        final long bornNanos;

        double smoothedPitchY;
        boolean pitchLocked = false;
        Vec3 lockedStartOffset = null;
        Vec3 curStart = Vec3.ZERO;
        Vec3 curEnd = Vec3.ZERO;
        Vec3 curDir = new Vec3(0.0D, 0.0D, 1.0D);
        float curInEnv = 0.0F;
        float curOutEnv = 1.0F;
        boolean curHitBlock = false;
        Vec3 curHitPos = Vec3.ZERO;
        Vec3 curHitNormal = new Vec3(0.0D, 1.0D, 0.0D);

        Vec3 lastScorchPos = null;
        Vec3 lastScorchNormal = null;
        float scorchArcAccum = 0.0F;
        long lastSparkNanos = 0L;

        LocalSweepCannon(int bossId, Vec3 origin, float startYawDeg, float sweepSpanDeg,
                         float length, float scale, float durationSec, double initialPitchY, long now) {
            this.bossId = bossId;
            this.fallbackOrigin = origin;
            this.startYawDeg = startYawDeg;
            this.sweepSpanDeg = sweepSpanDeg;
            this.length = length;
            this.scale = scale;
            this.durationSec = Math.max(0.4F, durationSec);
            this.smoothedPitchY = Mth.clamp(initialPitchY, -0.68D, 0.68D);
            this.bornNanos = now;
        }
    }

    /** 贴合真实地形法线的单段弧形炭黑熔融焦槽。 */
    private static final class ScorchSegment {
        final Vec3 a, b, normal;
        final float arcU0, arcU1;
        final long bornNanos;

        ScorchSegment(Vec3 a, Vec3 b, Vec3 normal, float arcU0, float arcU1, long bornNanos) {
            this.a = a;
            this.b = b;
            this.normal = normal;
            this.arcU0 = arcU0;
            this.arcU1 = arcU1;
            this.bornNanos = bornNanos;
        }
    }

    /** 光束烧蚀地形落点与演出摩擦接触点溅射的短寿命细长火星。 */
    private static final class ScorchSpark {
        final Vec3 origin, vel;
        final long bornNanos;
        final float lifeSec, size;
        final float r, g, b;

        ScorchSpark(Vec3 origin, Vec3 vel, long bornNanos, float lifeSec, float size, boolean gold) {
            this(origin, vel, bornNanos, lifeSec, size,
                    gold ? 1.0F : 0.20F, gold ? 0.78F : 0.94F, gold ? 0.18F : 1.0F);
        }

        ScorchSpark(Vec3 origin, Vec3 vel, long bornNanos, float lifeSec, float size, float r, float g, float b) {
            this.origin = origin;
            this.vel = vel;
            this.bornNanos = bornNanos;
            this.lifeSec = lifeSec;
            this.size = size;
            this.r = r;
            this.g = g;
            this.b = b;
        }
    }

    /** 在首次渲染帧从锁定的真实枪口坐标发射淬金弹壳。 */
    private static void spawnShellCasing(Vec3 origin, Vec3 endPos, long now) {
        Vec3 aim = endPos.subtract(origin);
        Vec3 fwd = aim.lengthSqr() > 1e-4 ? aim.normalize() : new Vec3(0, 0, 1);
        Vec3 rgt = new Vec3(-fwd.z, 0, fwd.x);
        double rLen = rgt.length();
        rgt = rLen > 1e-4 ? rgt.scale(1.0D / rLen) : new Vec3(1, 0, 0);
        double jitter = ((now & 0xFF) / 255.0D - 0.5D) * 0.45D;
        Vec3 ejectVel = rgt.scale(2.1D + jitter).add(0.0D, 2.2D + Math.abs(jitter), 0.0D).subtract(fwd.scale(0.6D));
        if (SHELL_CASINGS.size() > 24) SHELL_CASINGS.remove(0);
        SHELL_CASINGS.add(new ShellCasing(origin, ejectVel, now, (now % 1000L) * 0.01F));
    }

    /** 精准在接触/摩擦点迸射一簇细长火星（与实战光束烧蚀同源渲染，整体放大并随速度动态拉长）。 */
    public static void emitFineSparks(Vec3 origin, Vec3 sprayDir, int count, float speed, float size, int color, boolean mixGold) {
        long now = System.nanoTime();
        Vec3 dir = sprayDir.lengthSqr() > 1.0E-5D ? sprayDir.normalize() : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 ref = Math.abs(dir.y) > 0.92D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 u = dir.cross(ref).normalize();
        Vec3 v = dir.cross(u).normalize();
        float cr = ((color >> 16) & 0xFF) / 255.0F;
        float cg = ((color >> 8) & 0xFF) / 255.0F;
        float cb = (color & 0xFF) / 255.0F;
        var rand = java.util.concurrent.ThreadLocalRandom.current();
        for (int i = 0; i < count; i++) {
            double ang = rand.nextDouble() * Math.PI * 2.0D;
            double spread = (0.35D + rand.nextDouble() * 0.95D) * speed;
            double fwd = (0.45D + rand.nextDouble() * 0.95D) * speed;
            Vec3 vel = dir.scale(fwd)
                    .add(u.scale(Math.cos(ang) * spread))
                    .add(v.scale(Math.sin(ang) * spread))
                    .add(0.0D, 0.65D + rand.nextDouble() * 1.45D, 0.0D);
            boolean useGold = mixGold && (i % 3 == 0);
            // Primary bright streaks every 4th spark for strong light/heavy readability
            float boost = (i % 4 == 0) ? 1.28F : 1.0F;
            float sr = useGold ? 1.00F : Math.min(1.0F, cr * (i % 4 == 0 ? 1.15F : 1.0F));
            float sg = useGold ? 0.86F : Math.min(1.0F, cg * (i % 4 == 0 ? 1.15F : 1.0F));
            float sb = useGold ? 0.36F : Math.min(1.0F, cb * (i % 4 == 0 ? 1.15F : 1.0F));
            while (SCORCH_SPARKS.size() >= 200) SCORCH_SPARKS.remove(0);
            SCORCH_SPARKS.add(new ScorchSpark(
                    origin.add((rand.nextDouble() - 0.5D) * 0.10D, (rand.nextDouble() - 0.5D) * 0.10D, (rand.nextDouble() - 0.5D) * 0.10D),
                    vel, now,
                    0.30F + rand.nextFloat() * 0.28F,
                    size * boost * (0.85F + rand.nextFloat() * 0.55F),
                    sr, sg, sb));
        }
    }

    private static final class TrailSample {
        final Vec3 pos;
        final long bornNanos;
        final float speedFactor;
        TrailSample(Vec3 pos, long bornNanos, float speedFactor) {
            this.pos = pos;
            this.bornNanos = bornNanos;
            this.speedFactor = speedFactor;
        }
    }

    /** 背包推进器单一 3D 排气平流羽流采样点（自带 3D 速度向量、贴地缓冲滑流与暂停/时停安全的逻辑寿命）。 */
    private static final class ThrusterPlumeSample {
        Vec3 pos;
        Vec3 vel;
        float ageSec;
        final float lifeSec;
        final float halfW;
        double floorY = Double.NaN;

        ThrusterPlumeSample(Vec3 pos, Vec3 vel, float lifeSec, float halfW) {
            this.pos = pos;
            this.vel = vel;
            this.ageSec = 0.0F;
            this.lifeSec = lifeSec;
            this.halfW = halfW;
        }
    }

    /** 文镜法书（一/二阶段）与左臂星盘（三阶段）召狼紫系风魂施法平滑插值与防闪回锁定状态。 */
    private static final class BookCastFxState {
        float cyanBookFade = 0.0F;
        float wolfBlend = 0.0F;
        float spinPhase = 0.0F;
        float orbitPhase = 0.0F;
        int latchedStyle = WenJingEntity.CAST_STYLE_DEFAULT;
        int gatherStyle = WenJingEntity.CAST_STYLE_DEFAULT;
        int releaseStyle = WenJingEntity.CAST_STYLE_DEFAULT;
        boolean wasWolfCast = false;
        long gatherStartNanos = 0L;
        long releaseStartNanos = 0L;
        long lastSeenNanos = 0L;
    }

    /** 流光狼预备攻击态（STATE_CHARGE）脚下法印与状态切换过渡风环的客户端平滑插值状态。 */
    private static final class WolfChargeFxState {
        float fade = 0.0F;
        float spinPhase = 0.0F;
        int lastState = PhantomWolfEntity.STATE_STALK;
        int pulseType = 0; // 0=无, 1=进入蓄力向心聚风环, 2=退出蓄力回盘旋散风环, 3=扑咬落地回盘旋卸力轻环
        long pulseStartNanos = 0L;
        boolean pulseFollowWolf = false;
        boolean exitAnchored = false;
        Vec3 anchorPos = Vec3.ZERO;
        Vec3 pulsePos = Vec3.ZERO;
        boolean enhanced = false;
        long lastSeenNanos = 0L;
    }

    // 挂点缓存改为存相对实体原点的局部偏移，渲染时实时叠加 entity.getPosition(partialTick) -> 零相位错位！
    private static final Map<Integer, Map<String, Vec3>> LOCATOR_OFFSET_CACHE = new HashMap<>();
    // 记录每个实体最近一次刷新挂点缓存的时间戳，防止 GUN_MUZZLE_TRACER 首帧误锁上一帧旧位置！
    private static final Map<Integer, Long> LOCATOR_UPDATE_NANOS = new HashMap<>();
    private static final List<WolfMeshSubmission> WOLF_MESH_QUEUE = new ArrayList<>(12);
    private static final List<DroneFadeSubmission> DRONE_FADE_QUEUE = new ArrayList<>(12);
    private static final List<TransientFx> TRANSIENT = new ArrayList<>();
    private static final List<ShellCasing> SHELL_CASINGS = new ArrayList<>();
    private static final List<ScorchSegment> SCORCH_SEGMENTS = new ArrayList<>();
    private static final List<ScorchSpark> SCORCH_SPARKS = new ArrayList<>();
    private static final Map<Integer, Deque<ThrusterPlumeSample>> THRUSTER_TRAILS = new HashMap<>();
    private static final Map<Integer, Deque<TrailSample>> WOLF_TRAILS = new HashMap<>();

    // 客户端平滑切入 / 切出插值状态
    private static final Map<Integer, Float> SHIELD_FADE = new HashMap<>();
    private static final Map<Integer, Float> JET_POWER_SMOOTH = new HashMap<>();
    private static final Map<Integer, Float> GROUNDED_SMOOTH = new HashMap<>();
    private static final Map<Integer, Vec3> LAST_BOSS_POS = new HashMap<>();
    private static final Map<Integer, Float> BOSS_SPEED_SMOOTH = new HashMap<>();
    private static final Map<Integer, Vec3> BOSS_VEL_DIR_SMOOTH = new HashMap<>();
    private static final Map<Integer, Float> CAST_RING_FADE = new HashMap<>();
    private static final Map<Integer, Double> CAST_GROUND_Y_SMOOTH = new HashMap<>();
    private static final Map<Integer, Float> DRONE_LINK_FADE = new HashMap<>();
    private static final Map<Integer, Long> SHIELD_HIT_NANOS = new HashMap<>();
    private static final Map<Integer, Integer> LAST_HURT_TIME = new HashMap<>();
    private static final Map<Integer, WolfChargeFxState> WOLF_CHARGE_FX = new HashMap<>();
    private static final Map<Integer, BookCastFxState> BOOK_CAST_FX = new HashMap<>();

    private static LocalSweepCannon activeSweepCannon = null;
    private static long lastFrameNanos = 0L;

    private static final float THRUSTER_PLUME_EMIT_INTERVAL_SEC = 0.014F;
    private static final long WOLF_TRAIL_LIFE_NS = 320_000_000L;
    private static final long SCORCH_LIFE_NS = 3_000_000_000L;
    private static final long SHELL_LIFE_NS = 520_000_000L;
    private static final long SHIELD_HIT_PULSE_NS = 360_000_000L;

    private static long shakeStartNanos;
    private static float shakeDurationSec;
    private static float shakeStrength;

    private static final Matrix4f ID = new Matrix4f();

    private WenJingWorldVfx() {}

    /** 与 LevelRenderer / LevelRendererMixin 保持同一口径：被破韧、时停或 /tick freeze 冻结的实体固定 partialTick = 1.0F。 */
    private static float effectivePartialTick(Entity entity, float partialTick) {
        if (StunPauseHelper.isStunPaused(entity)) return 1.0F;
        if (entity.level() != null && entity.level().tickRateManager().isEntityFrozen(entity)) return 1.0F;
        return partialTick;
    }

    /** 与原版 LevelRenderer.renderEntity 完全一致的实体渲染原点插值（xOld/yOld/zOld -> getX/Y/Z），零相位错位。 */
    private static Vec3 entityRenderPos(Entity entity, float partialTick) {
        float pt = effectivePartialTick(entity, partialTick);
        return new Vec3(
                Mth.lerp(pt, entity.xOld, entity.getX()),
                Mth.lerp(pt, entity.yOld, entity.getY()),
                Mth.lerp(pt, entity.zOld, entity.getZ()));
    }

    public static void updateEntityLocators(int entityId, Map<String, Vec3> localOffsets) {
        LOCATOR_OFFSET_CACHE.put(entityId, localOffsets);
        LOCATOR_UPDATE_NANOS.put(entityId, System.nanoTime());
    }

    /**
     * 解析发射瞬间的枪口世界坐标（未就绪不绘制、到位后一次性永久锁死）：
     * - 当帧实体尚未刷新 loc_gun_muzzle（且距上次刷新超过 25ms）或与理论枪口偏差超过 2.0m 时返回 null，跳过绘制；
     * - 拿到到位的新鲜帧后立即永久锁死出膛点、对齐生命周期起点并触发一次抛壳，后续帧不再随枪口移动粘滞拖曳；
     * - 若超过 35ms 仍未就绪（例如 Boss 在屏幕外被视锥剔除），以理论枪口 fx.pos 兜底锁死防止丢特效或延迟感。
     */
    private static Vec3 resolveFreshMuzzle(ClientLevel level, TransientFx fx, float partialTick, long now) {
        if (fx.lockedBeamOrigin != null) {
            return fx.lockedBeamOrigin;
        }
        if (fx.extraInt <= 0) {
            fx.lockedBeamOrigin = fx.pos;
            fx.displayStartNanos = now;
            if (!fx.shellSpawned) {
                fx.shellSpawned = true;
                spawnShellCasing(fx.lockedBeamOrigin, fx.endPos, now);
            }
            return fx.lockedBeamOrigin;
        }
        long updatedAt = LOCATOR_UPDATE_NANOS.getOrDefault(fx.extraInt, 0L);
        boolean fresh = updatedAt >= fx.bornNanos || (updatedAt > 0L && now - updatedAt <= 25_000_000L);
        Vec3 live = getLocatorWorldById(level, fx.extraInt, "loc_gun_muzzle", partialTick, fx.pos);
        if (fresh && live.distanceToSqr(fx.pos) <= 4.0D) {
            fx.lockedBeamOrigin = live;
            fx.displayStartNanos = now;
            if (!fx.shellSpawned) {
                fx.shellSpawned = true;
                spawnShellCasing(live, fx.endPos, now);
            }
            return live;
        }
        if (now - fx.bornNanos >= 35_000_000L) {
            fx.lockedBeamOrigin = (fresh && live.distanceToSqr(fx.pos) <= 9.0D) ? live : fx.pos;
            fx.displayStartNanos = now;
            if (!fx.shellSpawned) {
                fx.shellSpawned = true;
                spawnShellCasing(fx.lockedBeamOrigin, fx.endPos, now);
            }
            return fx.lockedBeamOrigin;
        }
        return null;
    }

    public static Vec3 getLocatorWorld(Entity entity, String name, float partialTick, Vec3 fallbackWorld) {
        Map<String, Vec3> m = LOCATOR_OFFSET_CACHE.get(entity.getId());
        if (m == null) return fallbackWorld;
        Vec3 off = m.get(name);
        return off != null ? entityRenderPos(entity, partialTick).add(off) : fallbackWorld;
    }

    public static Vec3 getLocatorWorldById(ClientLevel level, int entityId, String name, float partialTick, Vec3 fallbackWorld) {
        Entity e = level.getEntity(entityId);
        return e != null ? getLocatorWorld(e, name, partialTick, fallbackWorld) : fallbackWorld;
    }

    /** 由 PhantomWolfRenderer 提交当帧完整骨骼网格，在 AFTER_LEVEL 中以 wenjing_holo_ghost 渲染（100% 兼容 Iris 光影）。 */
    public static void submitWolfMesh(List<Float> quads, float mode, float progress, float intensity,
                                      float r, float g, float b, float a) {
        if (!quads.isEmpty()) {
            WOLF_MESH_QUEUE.add(new WolfMeshSubmission(quads, mode, progress, intensity, r, g, b, a));
        }
    }

    /** 由 WenJingDroneRenderer 提交淡出期完整骨骼贴图网格，在 AFTER_LEVEL 着色器天空之后禁写深度混合绘制。 */
    public static void submitDroneFadeMesh(List<Float> quads, ResourceLocation baseTex, ResourceLocation emissiveTex,
                                           Vec3 center, float r, float g, float b,
                                           float bodyAlpha, float emissiveAlpha, float lightFactor) {
        if (!quads.isEmpty() && (bodyAlpha > 0.008F || emissiveAlpha > 0.008F)) {
            DRONE_FADE_QUEUE.add(new DroneFadeSubmission(quads, baseTex, emissiveTex, center,
                    r, g, b, bodyAlpha, emissiveAlpha, lightFactor));
        }
    }

    /** 跳过渲染帧（如相机后台截图）时清空当帧提交队列，避免跨帧残留。 */
    public static void discardFrameSubmissions() {
        WOLF_MESH_QUEUE.clear();
        DRONE_FADE_QUEUE.clear();
    }

    public static void addTransient(WenJingVfxPayload payload) {
        if (payload.kind() == WenJingVfxKind.CAMERA_SHAKE) {
            triggerShake(payload.pos(), payload.scale(), payload.durationTicks());
            return;
        }
        long now = System.nanoTime();
        // 枪口抛壳延迟到首次 AFTER_LEVEL 渲染帧（此时当帧骨骼挂点 loc_gun_muzzle 已刷新）再精确对齐抛出！

        // 转阶段无敌护盾偏转火花（extraInt == 2）：同步刷新附近转场文镜护盾受击涟漪
        if (payload.kind() == WenJingVfxKind.BOLT_HIT_SPARK && payload.extraInt() == 2) {
            ClientLevel lvl = Minecraft.getInstance().level;
            if (lvl != null) {
                Vec3 sp = payload.pos();
                for (Entity e : lvl.entitiesForRendering()) {
                    if (e instanceof WenJingEntity b && b.isAlive() && b.isTransitioning()
                            && b.position().add(0, b.getBbHeight() * 0.5, 0).distanceToSqr(sp) <= 9.0D) {
                        SHIELD_HIT_NANOS.put(b.getId(), now);
                    }
                }
            }
        }

        // 符文柱引爆瞬间：立即秒清同位置圆形蓝光预警，杜绝重影与空窗
        if (payload.kind() == WenJingVfxKind.RUNE_PILLAR_ERUPT) {
            Vec3 p = payload.pos();
            TRANSIENT.removeIf(fx -> fx.kind == WenJingVfxKind.WENJING_TELEGRAPH
                    && fx.extraInt == 0
                    && Math.hypot(fx.pos.x - p.x, fx.pos.z - p.z) < 1.0D);
        }

        // 坠星砸地（extraInt == 1）炸开双层 24~28 块无损地表假方块；过载坠地（extraInt == 2）炸开 7~9 块小圈碎石；空中 3D 球爆（extraInt == 3）跳过地表碎石
        if (payload.kind() == WenJingVfxKind.METEOR_SHOCKWAVE && (payload.extraInt() == 1 || payload.extraInt() == 2)) {
            ClientLevel lvl = Minecraft.getInstance().level;
            if (lvl != null) {
                spawnMeteorDebris(lvl, payload.pos(), payload.extraInt() == 1);
            }
        }

        // 流光狼实际生成瞬间：优先匹配正在施放召狼术的附近文镜，为法书/星盘触发一次外扩散风环（0.25s 防抖，同波多只狼仅触发一次）
        if (payload.kind() == WenJingVfxKind.WOLF_SUMMON_SPIRIT) {
            ClientLevel lvl = Minecraft.getInstance().level;
            if (lvl != null) {
                WenJingEntity bestCastingBoss = null;
                double bestCastingDistSq = 256.0D;
                WenJingEntity fallbackBoss = null;
                double fallbackDistSq = 256.0D;
                for (Entity e : lvl.entitiesForRendering()) {
                    if (e instanceof WenJingEntity b && b.isAlive() && !b.isOverloaded()) {
                        double d2 = b.position().distanceToSqr(payload.pos());
                        if (d2 > 256.0D) continue;
                        BookCastFxState existing = BOOK_CAST_FX.get(b.getId());
                        boolean activeWolfCast = b.getCastStyle() != WenJingEntity.CAST_STYLE_DEFAULT
                                || (existing != null && existing.wolfBlend > 0.02F);
                        if (activeWolfCast && d2 < bestCastingDistSq) {
                            bestCastingDistSq = d2;
                            bestCastingBoss = b;
                        } else if ("summon_cast".equals(b.getActiveActionAnim()) && d2 < fallbackDistSq) {
                            fallbackDistSq = d2;
                            fallbackBoss = b;
                        }
                    }
                }
                WenJingEntity targetBoss = bestCastingBoss != null ? bestCastingBoss : fallbackBoss;
                if (targetBoss != null) {
                    BookCastFxState bookSt = BOOK_CAST_FX.computeIfAbsent(targetBoss.getId(), k -> new BookCastFxState());
                    if (now - bookSt.releaseStartNanos >= 250_000_000L) {
                        bookSt.releaseStartNanos = now;
                        bookSt.releaseStyle = payload.extraInt() >= 1
                                ? WenJingEntity.CAST_STYLE_WOLF_ENHANCED
                                : WenJingEntity.CAST_STYLE_WOLF_PURPLE;
                    }
                    bookSt.lastSeenNanos = now;
                }
            }
        }

        // 三阶段【矩阵斩舰炮】（extraInt > 0）：一次性接收参数，客户端 144fps 纯本地匀速横扫！
        if (payload.kind() == WenJingVfxKind.RAILGUN_BEAM && payload.extraInt() > 0) {
            TRANSIENT.removeIf(fx -> fx.kind == WenJingVfxKind.WENJING_TELEGRAPH && fx.extraInt == 2);
            double initPitch = 0.0D;
            ClientLevel lvl = Minecraft.getInstance().level;
            if (lvl != null && lvl.getEntity(payload.extraInt()) instanceof WenJingEntity wj) {
                initPitch = wj.getSweepCannonPitch();
            }
            activeSweepCannon = new LocalSweepCannon(
                    payload.extraInt(),
                    payload.pos(),
                    (float) payload.endPos().x,
                    (float) payload.endPos().y,
                    Math.max(8.0F, (float) payload.endPos().z),
                    payload.scale(),
                    Math.max(0.5F, payload.durationTicks() / 20.0F),
                    initPitch,
                    now
            );
            return;
        }
        if (TRANSIENT.size() > 110) TRANSIENT.remove(0);
        TRANSIENT.add(new TransientFx(payload));
    }

    public static void clear() {
        LOCATOR_OFFSET_CACHE.clear();
        LOCATOR_UPDATE_NANOS.clear();
        WOLF_MESH_QUEUE.clear();
        DRONE_FADE_QUEUE.clear();
        TRANSIENT.clear();
        SHELL_CASINGS.clear();
        SCORCH_SEGMENTS.clear();
        SCORCH_SPARKS.clear();
        THRUSTER_TRAILS.clear();
        WOLF_TRAILS.clear();
        SHIELD_FADE.clear();
        JET_POWER_SMOOTH.clear();
        GROUNDED_SMOOTH.clear();
        LAST_BOSS_POS.clear();
        BOSS_SPEED_SMOOTH.clear();
        BOSS_VEL_DIR_SMOOTH.clear();
        CAST_RING_FADE.clear();
        CAST_GROUND_Y_SMOOTH.clear();
        DRONE_LINK_FADE.clear();
        SHIELD_HIT_NANOS.clear();
        LAST_HURT_TIME.clear();
        WOLF_CHARGE_FX.clear();
        BOOK_CAST_FX.clear();
        activeSweepCannon = null;
        WenJingAfterimageManager.clear();
        shakeStrength = 0.0F;
        shakeDurationSec = 0.0F;
    }

    /** 复用季沧癸同款无损地表假方块实体，在坠星砸地/过载坠地瞬间炸起真实材质碎块，零真实方块破坏。 */
    private static void spawnMeteorDebris(ClientLevel level, Vec3 center, boolean fullMeteor) {
        if (com.plumejade.lensouls.wenjing.mirage.client.MirageArt.debris(level, center, fullMeteor)) return;
        var rand = level.random;
        if (fullMeteor) {
            // 内圈高抛碎块（10~12 块）：高仰角冲天炸起
            int innerCount = 10 + rand.nextInt(3);
            for (int i = 0; i < innerCount; i++) {
                double ang = (Math.PI * 2.0D * i / innerCount) + (rand.nextDouble() - 0.5D) * 0.42D;
                double r = 1.0D + rand.nextDouble() * 2.1D;
                double sx = center.x + Math.cos(ang) * r;
                double sz = center.z + Math.sin(ang) * r;
                double sy = probeClientGroundY(sx, center.y + 1.0D, sz) + 0.08D;
                Vec3 spawn = new Vec3(sx, sy, sz);
                BlockState ground = FakeDebrisEntity.sampleGround(level, spawn);
                double hSpd = 0.16D + rand.nextDouble() * 0.18D;
                Vec3 vel = new Vec3(Math.cos(ang) * hSpd, 0.46D + rand.nextDouble() * 0.32D, Math.sin(ang) * hSpd);
                FakeDebrisEntity debris = FakeDebrisEntity.createClient(level, spawn, vel, ground, 26 + rand.nextInt(13));
                debris.setOldPosAndRot();
                level.addEntity(debris);
            }
            // 外圈掀地环浪（14~16 块）：随冲击波向外翻涌抛飞
            int outerCount = 14 + rand.nextInt(3);
            for (int i = 0; i < outerCount; i++) {
                double ang = (Math.PI * 2.0D * i / outerCount) + (rand.nextDouble() - 0.5D) * 0.36D;
                double r = 3.1D + rand.nextDouble() * 3.5D;
                double sx = center.x + Math.cos(ang) * r;
                double sz = center.z + Math.sin(ang) * r;
                double sy = probeClientGroundY(sx, center.y + 1.0D, sz) + 0.06D;
                Vec3 spawn = new Vec3(sx, sy, sz);
                BlockState ground = FakeDebrisEntity.sampleGround(level, spawn);
                double hSpd = 0.26D + rand.nextDouble() * 0.24D;
                Vec3 vel = new Vec3(Math.cos(ang) * hSpd, 0.28D + rand.nextDouble() * 0.24D, Math.sin(ang) * hSpd);
                FakeDebrisEntity debris = FakeDebrisEntity.createClient(level, spawn, vel, ground, 22 + rand.nextInt(13));
                debris.setOldPosAndRot();
                level.addEntity(debris);
            }
        } else {
            // 过载空中失升力坠地：小圈 7~9 块无损碎石反馈
            int count = 7 + rand.nextInt(3);
            for (int i = 0; i < count; i++) {
                double ang = (Math.PI * 2.0D * i / count) + (rand.nextDouble() - 0.5D) * 0.48D;
                double r = 0.8D + rand.nextDouble() * 1.6D;
                double sx = center.x + Math.cos(ang) * r;
                double sz = center.z + Math.sin(ang) * r;
                double sy = probeClientGroundY(sx, center.y + 0.8D, sz) + 0.06D;
                Vec3 spawn = new Vec3(sx, sy, sz);
                BlockState ground = FakeDebrisEntity.sampleGround(level, spawn);
                double hSpd = 0.14D + rand.nextDouble() * 0.14D;
                Vec3 vel = new Vec3(Math.cos(ang) * hSpd, 0.26D + rand.nextDouble() * 0.20D, Math.sin(ang) * hSpd);
                FakeDebrisEntity debris = FakeDebrisEntity.createClient(level, spawn, vel, ground, 20 + rand.nextInt(11));
                debris.setOldPosAndRot();
                level.addEntity(debris);
            }
        }
    }

    private static void triggerShake(Vec3 src, float strength, int durTicks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        double d = mc.player.position().distanceTo(src);
        if (d > 42.0D) return;
        float eff = strength * (float) Math.max(0.15D, 1.0D - d / 42.0D);
        if (eff >= shakeStrength * 0.5F || (System.nanoTime() - shakeStartNanos) / 1.0E9F > shakeDurationSec) {
            shakeStartNanos = System.nanoTime();
            shakeDurationSec = Math.max(0.18F, durTicks / 20.0F);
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

    public static boolean wantsRender(List<Entity> candidates) {
        if (!WOLF_MESH_QUEUE.isEmpty() || !DRONE_FADE_QUEUE.isEmpty() || !TRANSIENT.isEmpty()
                || !SHELL_CASINGS.isEmpty() || !SCORCH_SEGMENTS.isEmpty() || !SCORCH_SPARKS.isEmpty()
                || !WOLF_CHARGE_FX.isEmpty()
                || activeSweepCannon != null || WenJingAfterimageManager.hasSnapshots()) {
            return true;
        }
        return !candidates.isEmpty();
    }

    // =========================================================================
    //  主渲染管线（全平滑切入切出 + 零顿挫 + Iris 光影 100% 兼容）
    // =========================================================================

    private static final List<WenJingEntity> SCRATCH_BOSSES = new ArrayList<>(2);
    private static final List<WenJingEntity> SCRATCH_DYING_BOSSES = new ArrayList<>(2);
    private static final List<WenJingBarrageEntity> SCRATCH_BARRAGES = new ArrayList<>(8);
    private static final List<WenJingDroneEntity> SCRATCH_DRONES = new ArrayList<>(12);
    private static final List<PhantomWolfEntity> SCRATCH_WOLVES = new ArrayList<>(8);
    private static final List<WenJingBoltEntity> SCRATCH_BOLTS = new ArrayList<>(24);
    private static final net.minecraft.core.BlockPos.MutableBlockPos SCRATCH_POS = new net.minecraft.core.BlockPos.MutableBlockPos();
    private static final net.minecraft.core.BlockPos.MutableBlockPos SCRATCH_POS_ABOVE = new net.minecraft.core.BlockPos.MutableBlockPos();
    private static boolean plumeCacheValid;
    private static int plumeCacheX, plumeCacheY, plumeCacheZ;
    private static double plumeCacheResult;

    public static void renderAll(ClientLevel level, Vec3 cam, float partialTick, List<Entity> candidates) {
        long now = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016F : Mth.clamp((now - lastFrameNanos) / 1.0E9F, 0.001F, 0.08F);
        lastFrameNanos = now;
        float timeSec = (now % 1_000_000_000_000L) / 1.0E9F;

        List<WenJingEntity> bosses = SCRATCH_BOSSES;
        List<WenJingEntity> dyingConstructBosses = SCRATCH_DYING_BOSSES;
        List<WenJingBarrageEntity> barrages = SCRATCH_BARRAGES;
        List<WenJingDroneEntity> drones = SCRATCH_DRONES;
        List<PhantomWolfEntity> wolves = SCRATCH_WOLVES;
        List<WenJingBoltEntity> bolts = SCRATCH_BOLTS;
        bosses.clear();
        dyingConstructBosses.clear();
        barrages.clear();
        drones.clear();
        wolves.clear();
        bolts.clear();
        plumeCacheValid = false;
        for (Entity e : candidates) {
            if (e instanceof WenJingEntity b && b.isAlive()) {
                bosses.add(b);
                int prevHurt = LAST_HURT_TIME.getOrDefault(b.getId(), 0);
                if (b.hurtTime > prevHurt && b.isShieldActive()) {
                    SHIELD_HIT_NANOS.put(b.getId(), now);
                }
                LAST_HURT_TIME.put(b.getId(), b.hurtTime);

                // 更新护盾平滑淡入淡出（转阶段无敌 0.14s 快开，常规护盾 0.28s 展开 / 0.25s 收拢）
                boolean transitioning = b.isTransitioning();
                float curSh = SHIELD_FADE.getOrDefault(b.getId(), 0.0F);
                float tgtSh = (b.isShieldActive() || transitioning) ? 1.0F : 0.0F;
                float openRate = transitioning ? 0.14F : 0.28F;
                curSh = Mth.clamp(curSh + (tgtSh > curSh ? dt / openRate : -dt / 0.25F), 0.0F, 1.0F);
                SHIELD_FADE.put(b.getId(), curSh);

                // 更新施法/弹幕法阵平滑缩放淡入淡出 & 脚下地表高度阻尼平滑（防掠过台阶 ±1 格硬跳）
                String act = b.getActiveActionAnim();
                boolean casting = "summon_cast".equals(act) || "cast_barrage".equals(act) || "p3_sweeping_cannon".equals(act);
                float curCast = CAST_RING_FADE.getOrDefault(b.getId(), 0.0F);
                curCast = Mth.clamp(curCast + (casting ? dt / 0.20F : -dt / 0.22F), 0.0F, 1.0F);
                CAST_RING_FADE.put(b.getId(), curCast);

                // 更新法书 / 三阶段星盘召狼紫系风魂施法平滑插值（青金与紫风双通道独立淡入淡出，彻底杜绝切招与转场瞬闪）
                int castStyle = b.getCastStyle();
                boolean wolfCasting = !b.isOverloaded() && castStyle != WenJingEntity.CAST_STYLE_DEFAULT;
                boolean cyanBookCasting = !b.isOverloaded() && casting && !wolfCasting;
                BookCastFxState bookSt = BOOK_CAST_FX.computeIfAbsent(b.getId(), k -> new BookCastFxState());
                bookSt.lastSeenNanos = now;
                float cyanDecayDur = wolfCasting ? 0.14F : 0.22F;
                bookSt.cyanBookFade = Mth.clamp(
                        bookSt.cyanBookFade + (cyanBookCasting ? dt / 0.20F : -dt / cyanDecayDur), 0.0F, 1.0F);
                if (wolfCasting) {
                    bookSt.latchedStyle = castStyle;
                    if (!bookSt.wasWolfCast) {
                        bookSt.gatherStartNanos = now;
                        bookSt.gatherStyle = castStyle;
                    }
                    bookSt.wolfBlend = Mth.clamp(bookSt.wolfBlend + dt / 0.16F, 0.0F, 1.0F);
                } else {
                    bookSt.wolfBlend = Mth.clamp(bookSt.wolfBlend - dt / 0.28F, 0.0F, 1.0F);
                    if (bookSt.wolfBlend <= 0.005F) {
                        bookSt.latchedStyle = WenJingEntity.CAST_STYLE_DEFAULT;
                    }
                }
                bookSt.wasWolfCast = wolfCasting;
                boolean bookEnh = bookSt.latchedStyle == WenJingEntity.CAST_STYLE_WOLF_ENHANCED;
                bookSt.spinPhase += dt * Mth.lerp(bookSt.wolfBlend, 1.15F, bookEnh ? 2.35F : 1.95F);
                bookSt.orbitPhase += dt * Mth.lerp(bookSt.wolfBlend, 2.20F, bookEnh ? 4.30F : 3.80F);
                if ("cast_barrage".equals(act) && curCast > 0.01F) {
                    Vec3 bPos = entityRenderPos(b, partialTick);
                    double rawGy = probeClientGroundY(bPos.x, bPos.y, bPos.z);
                    Double prevGy = CAST_GROUND_Y_SMOOTH.get(b.getId());
                    double smoothGy = (prevGy == null || Math.abs(rawGy - prevGy) > 4.5D)
                            ? rawGy
                            : prevGy + (rawGy - prevGy) * Math.min(1.0D, dt * 14.0D);
                    CAST_GROUND_Y_SMOOTH.put(b.getId(), smoothGy);
                } else {
                    CAST_GROUND_Y_SMOOTH.remove(b.getId());
                }

                // 更新双推进器/脚下三推进器平滑推力（0.18s 加力插值，杜绝长度硬跳；脚下 tail_keel 保持沿用 JET_POWER_SMOOTH）
                boolean jetStunned = isJetStunned(b);
                boolean groundedNow = isBossGrounded(b);
                float curGrounded = GROUNDED_SMOOTH.getOrDefault(b.getId(), groundedNow ? 1.0F : 0.0F);
                curGrounded = Mth.clamp(curGrounded + (groundedNow ? dt / 0.18F : -dt / 0.16F), 0.0F, 1.0F);
                GROUNDED_SMOOTH.put(b.getId(), curGrounded);

                boolean boosting = !jetStunned && (b.isVaulting() || b.isFlyingHigh()
                        || "p3_meteor_slam".equals(act) || "blink_z".equals(act));
                float tgtJet = jetStunned ? 0.0F : (boosting ? 1.0F : (b.getDeltaMovement().length() > 0.14D ? 0.55F : 0.22F));
                float curJet = JET_POWER_SMOOTH.getOrDefault(b.getId(), 0.22F);
                curJet += (tgtJet - curJet) * Math.min(1.0F, dt * 7.5F);
                JET_POWER_SMOOTH.put(b.getId(), curJet);

                // 客户端真实位移速度追踪（独立驱动喷气背包火焰强化与位移拖尾；限幅防俯冲拉爆，瞬步或砸地硬直立即重置）
                Vec3 curBossPos = entityRenderPos(b, partialTick);
                Vec3 prevBossPos = LAST_BOSS_POS.put(b.getId(), curBossPos);
                float instSpeed = 0.0F;
                boolean resetVelState = jetStunned;
                if (prevBossPos != null && dt > 1.0E-4F) {
                    Vec3 deltaPos = curBossPos.subtract(prevBossPos);
                    double dLen = deltaPos.length();
                    if (dLen >= 4.5D) {
                        // 过滤瞬步折跃单帧大跳变，同步清零残余速度矢量与丝带，避免跨空间拉丝与方向残留
                        resetVelState = true;
                    } else if (!jetStunned && dLen > 1.0E-4D) {
                        instSpeed = Mth.clamp((float) (dLen / dt), 0.0F, 14.0F);
                        Vec3 dirNorm = deltaPos.scale(1.0D / dLen);
                        Vec3 prevDir = BOSS_VEL_DIR_SMOOTH.get(b.getId());
                        Vec3 nextDir = prevDir == null ? dirNorm : prevDir.lerp(dirNorm, Math.min(1.0D, dt * 12.0D));
                        if (nextDir.lengthSqr() > 1.0E-5D) {
                            BOSS_VEL_DIR_SMOOTH.put(b.getId(), nextDir.normalize());
                        }
                    }
                }
                if (resetVelState) {
                    BOSS_SPEED_SMOOTH.put(b.getId(), 0.0F);
                    BOSS_VEL_DIR_SMOOTH.remove(b.getId());
                    THRUSTER_TRAILS.remove(b.getId() * 2);
                    THRUSTER_TRAILS.remove(b.getId() * 2 + 1);
                } else {
                    float curSpd = BOSS_SPEED_SMOOTH.getOrDefault(b.getId(), 0.0F);
                    float spdRate = instSpeed > curSpd ? 14.0F : 7.0F;
                    curSpd += (instSpeed - curSpd) * Math.min(1.0F, dt * spdRate);
                    BOSS_SPEED_SMOOTH.put(b.getId(), curSpd);
                }
            } else if (e instanceof WenJingEntity b && b.isDyingConstructActive()) {
                dyingConstructBosses.add(b);
            } else if (e instanceof WenJingBarrageEntity br) barrages.add(br);
            else if (e instanceof WenJingDroneEntity d && d.isAlive()) {
                drones.add(d);
                boolean linkOn = !d.isDeconstructing() && ((d.getVariant() == WenJingDroneEntity.VARIANT_SHIELD)
                        || (d.getVariant() == WenJingDroneEntity.VARIANT_ENERGY_NODE)
                        || (d.getVariant() == WenJingDroneEntity.VARIANT_PRISM && d.getAimState() == WenJingDroneEntity.AIM_CHARGING));
                float curL = DRONE_LINK_FADE.getOrDefault(d.getId(), 0.0F);
                curL = Mth.clamp(curL + (linkOn ? dt / 0.16F : -dt / 0.16F), 0.0F, 1.0F);
                DRONE_LINK_FADE.put(d.getId(), curL);
            } else if (e instanceof PhantomWolfEntity w && (w.isAlive() || w.deathTime > 0)) wolves.add(w);
            else if (e instanceof WenJingBoltEntity bt && bt.isAlive()) bolts.add(bt);
        }

        updateMotionTrails(level, bosses, wolves, partialTick, dt, now);
        updateWolfChargeFx(wolves, partialTick, dt, now);
        BOOK_CAST_FX.values().removeIf(st -> (now - st.lastSeenNanos) > 1_000_000_000L);

        TRANSIENT.removeIf(fx -> {
            float extraGrace = (fx.kind == WenJingVfxKind.WENJING_TELEGRAPH && fx.extraInt == 0) ? 0.10F : 0.0F;
            long start = fx.displayStartNanos != 0L ? fx.displayStartNanos : fx.bornNanos;
            return (now - start) / 1.0E9F >= fx.durationSec + extraGrace;
        });
        SHELL_CASINGS.removeIf(sc -> (now - sc.bornNanos) > SHELL_LIFE_NS);
        SCORCH_SEGMENTS.removeIf(s -> (now - s.bornNanos) > SCORCH_LIFE_NS);
        SCORCH_SPARKS.removeIf(sp -> (now - sp.bornNanos) / 1.0E9F >= sp.lifeSec);
        if (activeSweepCannon != null) {
            Entity sweepOwner = level.getEntity(activeSweepCannon.bossId);
            boolean ownerInvalid = !(sweepOwner instanceof WenJingEntity wj) || !wj.isAlive() || wj.isOverloaded();
            if (ownerInvalid || (now - activeSweepCannon.bornNanos) / 1.0E9F > activeSweepCannon.durationSec + 0.14F) {
                activeSweepCannon = null;
            } else {
                updateSweepCannonFrame(level, (WenJingEntity) sweepOwner, activeSweepCannon, partialTick, dt, now);
            }
        }

        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();

        var camObj = Minecraft.getInstance().gameRenderer.getMainCamera();
        Vec3 camRight = new Vec3(camObj.getLeftVector()).scale(-1.0D);
        Vec3 camUp = new Vec3(camObj.getUpVector());

        // ---- Pass 1a: 斯安威斯坦分色阶梯残影 ----
        WenJingAfterimageManager.render(cam, now, timeSec);

        // ---- Pass 1a2: 幽灵流光狼 AFTER_LEVEL 渲染（100% 兼容 Iris 光影 + 出生/消融动画）----
        renderWolfMeshPass(cam, timeSec);

        // ---- Pass 1a3: 无人机解除构筑淡出 AFTER_LEVEL 渲染（禁写深度，绝不抠破着色器天空）----
        renderDroneFadePass(cam);

        // ---- Pass 1b: 24×8 弧面六角蜂巢护盾穹顶（平滑撑开/淡出 + 受击涟漪 + 崩解）----
        renderShieldDomePass(bosses, cam, partialTick, now, timeSec);

        // ---- Pass 2: 差异化弹型弹幕（零闪烁零截断 + 出生/消散平滑）+ 抛壳光棱 + 聚能核 ----
        // 着色器接收相机相对坐标。使用实际绘制矩阵，包含视角晃动、缩放等变化。
        FrustumIntersection clip = barrages.isEmpty() && bolts.isEmpty() ? null :
                new FrustumIntersection(new Matrix4f(RenderSystem.getProjectionMatrix())
                        .mul(RenderSystem.getModelViewMatrix()), false);
        renderOrbPass(level, bosses, barrages, drones, wolves, bolts, cam, camRight, camUp, partialTick, now, timeSec, clip);

        // ---- Pass 3: 背包双推进器 + 脚下三推进器喷焰 + 144fps 斩舰炮 + 丝滑追踪射线 + 全息打印引导束 + 虹吸弧线 ----
        renderBeamPass(level, bosses, barrages, drones, bolts, cam, partialTick, now, timeSec, clip);

        // ---- Pass 4: 季沧癸级贴地高光预警框 + 全息打印扫描环 + 齿轮法阵 + 锁敌准星 + 空间裂隙 ----
        renderSigilPass(bosses, dyingConstructBosses, wolves, cam, camRight, camUp, partialTick, now, timeSec);

        // ---- Pass 5: 零脱节推进丝带 + 钩锁电弧 + 磁浮肩电弧 + 过载短路电弧 + 3D 光枪/针弹与狼刀弧 ----
        renderRibbonPass(level, bosses, dyingConstructBosses, barrages, wolves, cam, partialTick, now, timeSec, clip);

        RenderSystem.defaultBlendFunc();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        bosses.clear();
        dyingConstructBosses.clear();
        barrages.clear();
        drones.clear();
        wolves.clear();
        bolts.clear();
        plumeCacheValid = false;
    }

    // -------------------------------------------------------------------------
    //  Pass 1a2: 幽灵流光狼 AFTER_LEVEL 菲涅尔能量体渲染（Iris 光影 100% 正常显示！）
    // -------------------------------------------------------------------------

    private static void renderWolfMeshPass(Vec3 cam, float timeSec) {
        if (WOLF_MESH_QUEUE.isEmpty()) return;
        ShaderInstance shader = WenJingShaders.holoGhostShader;
        if (shader != null) {
            RenderSystem.defaultBlendFunc();
            RenderSystem.enableCull();
            WenJingShaders.setUniform(shader, "Time", timeSec);
            RenderSystem.setShader(() -> shader);

            float cx = (float) cam.x, cy = (float) cam.y, cz = (float) cam.z;
            for (WolfMeshSubmission sub : WOLF_MESH_QUEUE) {
                WenJingShaders.setUniform(shader, "Mode", sub.mode);
                WenJingShaders.setUniform(shader, "Progress", sub.progress);
                WenJingShaders.setUniform(shader, "Intensity", sub.intensity);
                BufferBuilder buf = Tesselator.getInstance().begin(
                        VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL);
                List<Float> q = sub.quads;
                int stride = 23;
                for (int i = 0; i + stride <= q.size(); i += stride) {
                    float x0 = q.get(i) - cx,     y0 = q.get(i + 1) - cy, z0 = q.get(i + 2) - cz;
                    float x1 = q.get(i + 3) - cx, y1 = q.get(i + 4) - cy, z1 = q.get(i + 5) - cz;
                    float x2 = q.get(i + 6) - cx, y2 = q.get(i + 7) - cy, z2 = q.get(i + 8) - cz;
                    float x3 = q.get(i + 9) - cx, y3 = q.get(i + 10) - cy, z3 = q.get(i + 11) - cz;
                    float nx = q.get(i + 12), ny = q.get(i + 13), nz = q.get(i + 14);
                    float u0 = q.get(i + 15), u1 = q.get(i + 16), u2 = q.get(i + 17), u3 = q.get(i + 18);
                    float h0 = q.get(i + 19), h1 = q.get(i + 20), h2 = q.get(i + 21), h3 = q.get(i + 22);

                    buf.addVertex(ID, x0, y0, z0).setUv(u0, h0).setColor(sub.r, sub.g, sub.b, sub.a).setNormal(nx, ny, nz);
                    buf.addVertex(ID, x1, y1, z1).setUv(u1, h1).setColor(sub.r, sub.g, sub.b, sub.a).setNormal(nx, ny, nz);
                    buf.addVertex(ID, x2, y2, z2).setUv(u2, h2).setColor(sub.r, sub.g, sub.b, sub.a).setNormal(nx, ny, nz);

                    buf.addVertex(ID, x0, y0, z0).setUv(u0, h0).setColor(sub.r, sub.g, sub.b, sub.a).setNormal(nx, ny, nz);
                    buf.addVertex(ID, x2, y2, z2).setUv(u2, h2).setColor(sub.r, sub.g, sub.b, sub.a).setNormal(nx, ny, nz);
                    buf.addVertex(ID, x3, y3, z3).setUv(u3, h3).setColor(sub.r, sub.g, sub.b, sub.a).setNormal(nx, ny, nz);
                }
                MeshData mesh = buf.build();
                if (mesh != null) BufferUploader.drawWithShader(mesh);
            }
            RenderSystem.disableCull();
        }
        WOLF_MESH_QUEUE.clear();
    }

    // -------------------------------------------------------------------------
    //  Pass 1a3: 无人机解除构筑平滑淡出（在着色器天空之后禁写深度绘制，零天空穿透）
    // -------------------------------------------------------------------------

    private static void renderDroneFadePass(Vec3 cam) {
        if (DRONE_FADE_QUEUE.isEmpty()) return;

        // 由远及近排序多台淡出无人机
        if (DRONE_FADE_QUEUE.size() > 1) {
            DRONE_FADE_QUEUE.sort((a, b) -> {
                double da = (a.centerX - cam.x) * (a.centerX - cam.x)
                        + (a.centerY - cam.y) * (a.centerY - cam.y)
                        + (a.centerZ - cam.z) * (a.centerZ - cam.z);
                double db = (b.centerX - cam.x) * (b.centerX - cam.x)
                        + (b.centerY - cam.y) * (b.centerY - cam.y)
                        + (b.centerZ - cam.z) * (b.centerZ - cam.z);
                return Double.compare(db, da);
            });
        }

        RenderSystem.defaultBlendFunc();
        RenderSystem.enableCull();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);

        final int stride = 23;
        float cx = (float) cam.x, cy = (float) cam.y, cz = (float) cam.z;

        for (DroneFadeSubmission sub : DRONE_FADE_QUEUE) {
            List<Float> q = sub.quads;
            int quadCount = q.size() / stride;
            if (quadCount <= 0) continue;

            // 单体内部四边面按中心距相机距离由远及近排序，避免禁写深度后多方块叠面穿插
            // 距离平方非负，高位按距离降序，低位用原序号保持等距面的稳定顺序。
            long[] order = new long[quadCount];
            for (int qi = 0; qi < quadCount; qi++) {
                int base = qi * stride;
                float mx = (q.get(base) + q.get(base + 5) + q.get(base + 10) + q.get(base + 15)) * 0.25F - cx;
                float my = (q.get(base + 1) + q.get(base + 6) + q.get(base + 11) + q.get(base + 16)) * 0.25F - cy;
                float mz = (q.get(base + 2) + q.get(base + 7) + q.get(base + 12) + q.get(base + 17)) * 0.25F - cz;
                float distanceSq = mx * mx + my * my + mz * mz;
                order[qi] = ((long) ~Float.floatToIntBits(distanceSq) << 32) | qi;
            }
            java.util.Arrays.sort(order);

            if (sub.bodyAlpha > 0.008F) {
                RenderSystem.setShaderTexture(0, sub.baseTex);
                BufferBuilder buf = Tesselator.getInstance().begin(
                        VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
                for (int k = 0; k < quadCount; k++) {
                    int base = (int) order[k] * stride;
                    float x0 = q.get(base) - cx,      y0 = q.get(base + 1) - cy,  z0 = q.get(base + 2) - cz;
                    float u0 = q.get(base + 3),       v0 = q.get(base + 4);
                    float x1 = q.get(base + 5) - cx,  y1 = q.get(base + 6) - cy,  z1 = q.get(base + 7) - cz;
                    float u1 = q.get(base + 8),       v1 = q.get(base + 9);
                    float x2 = q.get(base + 10) - cx, y2 = q.get(base + 11) - cy, z2 = q.get(base + 12) - cz;
                    float u2 = q.get(base + 13),      v2 = q.get(base + 14);
                    float x3 = q.get(base + 15) - cx, y3 = q.get(base + 16) - cy, z3 = q.get(base + 17) - cz;
                    float u3 = q.get(base + 18),      v3 = q.get(base + 19);
                    float nx = q.get(base + 20),      ny = q.get(base + 21);

                    // 贴近原版方向漫反射与环境光照，保证进入淡出首帧无明暗跳变
                    float dirShade = (0.64F + 0.36F * Mth.clamp(ny * 0.5F + 0.5F, 0.0F, 1.0F))
                            * (1.0F - 0.12F * Math.abs(nx));
                    float shade = dirShade * sub.lightFactor;
                    float cr = Mth.clamp(sub.r * shade, 0.0F, 1.0F);
                    float cg = Mth.clamp(sub.g * shade, 0.0F, 1.0F);
                    float cb = Mth.clamp(sub.b * shade, 0.0F, 1.0F);

                    buf.addVertex(ID, x0, y0, z0).setUv(u0, v0).setColor(cr, cg, cb, sub.bodyAlpha);
                    buf.addVertex(ID, x1, y1, z1).setUv(u1, v1).setColor(cr, cg, cb, sub.bodyAlpha);
                    buf.addVertex(ID, x2, y2, z2).setUv(u2, v2).setColor(cr, cg, cb, sub.bodyAlpha);

                    buf.addVertex(ID, x0, y0, z0).setUv(u0, v0).setColor(cr, cg, cb, sub.bodyAlpha);
                    buf.addVertex(ID, x2, y2, z2).setUv(u2, v2).setColor(cr, cg, cb, sub.bodyAlpha);
                    buf.addVertex(ID, x3, y3, z3).setUv(u3, v3).setColor(cr, cg, cb, sub.bodyAlpha);
                }
                MeshData mesh = buf.build();
                if (mesh != null) BufferUploader.drawWithShader(mesh);
            }

            if (sub.emissiveAlpha > 0.008F) {
                RenderSystem.setShaderTexture(0, sub.emissiveTex);
                BufferBuilder buf = Tesselator.getInstance().begin(
                        VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
                for (int k = 0; k < quadCount; k++) {
                    int base = (int) order[k] * stride;
                    float x0 = q.get(base) - cx,      y0 = q.get(base + 1) - cy,  z0 = q.get(base + 2) - cz;
                    float u0 = q.get(base + 3),       v0 = q.get(base + 4);
                    float x1 = q.get(base + 5) - cx,  y1 = q.get(base + 6) - cy,  z1 = q.get(base + 7) - cz;
                    float u1 = q.get(base + 8),       v1 = q.get(base + 9);
                    float x2 = q.get(base + 10) - cx, y2 = q.get(base + 11) - cy, z2 = q.get(base + 12) - cz;
                    float u2 = q.get(base + 13),      v2 = q.get(base + 14);
                    float x3 = q.get(base + 15) - cx, y3 = q.get(base + 16) - cy, z3 = q.get(base + 17) - cz;
                    float u3 = q.get(base + 18),      v3 = q.get(base + 19);

                    buf.addVertex(ID, x0, y0, z0).setUv(u0, v0).setColor(1.0F, 1.0F, 1.0F, sub.emissiveAlpha);
                    buf.addVertex(ID, x1, y1, z1).setUv(u1, v1).setColor(1.0F, 1.0F, 1.0F, sub.emissiveAlpha);
                    buf.addVertex(ID, x2, y2, z2).setUv(u2, v2).setColor(1.0F, 1.0F, 1.0F, sub.emissiveAlpha);

                    buf.addVertex(ID, x0, y0, z0).setUv(u0, v0).setColor(1.0F, 1.0F, 1.0F, sub.emissiveAlpha);
                    buf.addVertex(ID, x2, y2, z2).setUv(u2, v2).setColor(1.0F, 1.0F, 1.0F, sub.emissiveAlpha);
                    buf.addVertex(ID, x3, y3, z3).setUv(u3, v3).setColor(1.0F, 1.0F, 1.0F, sub.emissiveAlpha);
                }
                MeshData mesh = buf.build();
                if (mesh != null) BufferUploader.drawWithShader(mesh);
            }
        }

        RenderSystem.disableCull();
        DRONE_FADE_QUEUE.clear();
    }

    // -------------------------------------------------------------------------
    //  轨迹历史采样
    // -------------------------------------------------------------------------

    private static boolean isJetStunned(WenJingEntity boss) {
        String act = boss.getActiveActionAnim();
        return boss.isOverloaded() || "overload_stun".equals(act) || "p3_overload_stun".equals(act);
    }

    private static boolean isBossGrounded(WenJingEntity boss) {
        return boss.onGround() && !boss.isVaulting() && !boss.isFlyingHigh();
    }

    /** 计算背包推进器自然 3D 排气方向（喷口不强行压平，贴地时交由采样点地面效应自然滑流拐弯）。 */
    private static Vec3 computeThrusterJetDir(WenJingEntity boss, float partialTick, float realSpeed, float groundedBlend) {
        float yawRad = Mth.rotLerp(effectivePartialTick(boss, partialTick), boss.yBodyRotO, boss.yBodyRot) * Mth.DEG_TO_RAD;
        Vec3 backDir = new Vec3(Mth.sin(yawRad), 0.0D, -Mth.cos(yawRad));
        Vec3 baseGroundedDir = backDir.scale(0.62D).add(0.0D, -0.78D, 0.0D);
        Vec3 baseAirDir = backDir.scale(0.44D).add(0.0D, -0.90D, 0.0D);
        Vec3 jetDir = baseAirDir.lerp(baseGroundedDir, groundedBlend);
        if (realSpeed > 0.6F) {
            Vec3 velDir = BOSS_VEL_DIR_SMOOTH.get(boss.getId());
            if (velDir != null) {
                double maxDeflect = Mth.lerp(groundedBlend, 0.92D, 0.48D);
                double deflect = Math.min(maxDeflect, (realSpeed / 9.0D) * maxDeflect);
                Vec3 candidate = jetDir.subtract(velDir.scale(deflect));
                double backDot = candidate.x * backDir.x + candidate.z * backDir.z;
                if (backDot < 0.12D) {
                    candidate = candidate.add(backDir.scale(0.12D - backDot));
                }
                jetDir = candidate;
            }
        }
        return jetDir.lengthSqr() > 1.0E-5D ? jetDir.normalize() : baseAirDir.normalize();
    }

    /** 轻量地表探测：按真实碰撞箱顶面返回暴露地面顶面高度（支持台阶/半砖，拒绝把垂直墙体误判为地面导致火焰爬墙）。 */
    private static double probePlumeGroundY(ClientLevel level, double x, double y, double z) {
        if (level == null) return Double.NaN;
        int sx = Mth.floor(x);
        int sy = Mth.floor(y + 0.20D);
        int sz = Mth.floor(z);
        if (plumeCacheValid && sx == plumeCacheX && sy == plumeCacheY && sz == plumeCacheZ) {
            return plumeCacheResult;
        }
        double result = Double.NaN;
        SCRATCH_POS.set(sx, sy, sz);
        for (int i = 0; i < 4; i++) {
            BlockState st = level.getBlockState(SCRATCH_POS);
            if (!st.isAir() && st.blocksMotion()) {
                var shape = st.getCollisionShape(level, SCRATCH_POS);
                if (!shape.isEmpty()) {
                    // 若上方方块同样阻挡移动，说明命中垂直墙体而非暴露地面，直接跳过防爬墙
                    SCRATCH_POS_ABOVE.set(sx, SCRATCH_POS.getY() + 1, sz);
                    if (!level.getBlockState(SCRATCH_POS_ABOVE).blocksMotion()) {
                        result = SCRATCH_POS.getY() + shape.max(Direction.Axis.Y);
                    }
                    break;
                }
            }
            SCRATCH_POS.move(0, -1, 0);
        }
        plumeCacheValid = true;
        plumeCacheX = sx;
        plumeCacheY = sy;
        plumeCacheZ = sz;
        plumeCacheResult = result;
        return result;
    }

    /** 单喷口 3D 排气平流 + 柔和贴地缓冲滑流步进：提前偏转防 90° 硬折，保持贴地净空防切地与尾端堆叠。 */
    private static void advectThrusterPlume(ClientLevel level, int key, Vec3 nozzleWorld,
                                            Vec3 jetDir, Vec3 backDir, float exhaustSpeed,
                                            float halfW, float lifeSec, float dt) {
        plumeCacheValid = false;
        Deque<ThrusterPlumeSample> dq = THRUSTER_TRAILS.computeIfAbsent(key, k -> new ArrayDeque<>(68));
        double damp = Math.exp(-dt * 2.65D);

        var it = dq.iterator();
        while (it.hasNext()) {
            ThrusterPlumeSample s = it.next();
            s.ageSec += dt;
            if (s.ageSec > s.lifeSec) {
                it.remove();
                continue;
            }
            Vec3 nextPos = s.pos.add(s.vel.scale(dt));
            Vec3 nextVel = s.vel.scale(damp);

            double surfaceY = probePlumeGroundY(level, nextPos.x, nextPos.y, nextPos.z);
            if (!Double.isNaN(surfaceY) && (nextPos.y - surfaceY) <= 1.25D) {
                s.floorY = surfaceY;
                double minClear = Math.max(0.14D, s.halfW * 0.52D);
                double cushionTop = minClear + 0.44D;
                double h = nextPos.y - surfaceY;

                // 距离地面 0.58 格内即启动柔和气垫偏转，把向下速度平滑转为贴地滑流，消除 90° 死弯与上下抖动
                if (h < cushionTop && h > -0.45D && nextVel.y < 0.0D) {
                    double prox = Mth.clamp((cushionTop - h) / (cushionTop - minClear), 0.0D, 1.0D);
                    double turn = 1.0D - Math.exp(-dt * (5.5D + 22.0D * prox * prox));
                    double transferred = (-nextVel.y) * turn;
                    double newVy = nextVel.y + transferred;
                    double horizSpd = Math.hypot(nextVel.x, nextVel.z);
                    double hx, hz;
                    if (horizSpd > 0.25D) {
                        hx = nextVel.x / horizSpd;
                        hz = nextVel.z / horizSpd;
                    } else {
                        double blend = Mth.clamp(horizSpd / 0.25D, 0.0D, 1.0D);
                        double bx = nextVel.x * blend + backDir.x * (1.0D - blend);
                        double bz = nextVel.z * blend + backDir.z * (1.0D - blend);
                        double blen = Math.hypot(bx, bz);
                        hx = blen > 1.0E-4D ? bx / blen : backDir.x;
                        hz = blen > 1.0E-4D ? bz / blen : backDir.z;
                    }
                    double newHoriz = horizSpd + transferred * 0.72D;
                    nextVel = new Vec3(hx * newHoriz, newVy, hz * newHoriz);
                }

                // 贴地最小净空限位（不给正 vy 上弹，杜绝贴地波浪抖动与插地硬切）
                if (h < minClear && (minClear - h) <= 0.55D) {
                    nextPos = new Vec3(nextPos.x, surfaceY + minClear, nextPos.z);
                    if (nextVel.y < 0.0D) {
                        double horizSpd = Math.hypot(nextVel.x, nextVel.z);
                        double transfer = -nextVel.y * 0.72D;
                        double hx = horizSpd > 0.18D ? nextVel.x / horizSpd : backDir.x;
                        double hz = horizSpd > 0.18D ? nextVel.z / horizSpd : backDir.z;
                        double newHoriz = horizSpd + transfer;
                        nextVel = new Vec3(hx * newHoriz, 0.0D, hz * newHoriz);
                    }
                }
            } else {
                s.floorY = Double.NaN;
            }
            s.pos = nextPos;
            s.vel = nextVel;
        }

        boolean shouldEmit = dq.isEmpty();
        if (!shouldEmit) {
            ThrusterPlumeSample last = dq.peekLast();
            double d2 = last.pos.distanceToSqr(nozzleWorld);
            if (d2 > 12.25D) {
                // 瞬步大跳变立即断尾防拉丝
                dq.clear();
                shouldEmit = true;
            } else if (last.ageSec >= THRUSTER_PLUME_EMIT_INTERVAL_SEC || d2 >= 0.0144D) {
                shouldEmit = true;
            }
        }
        if (shouldEmit) {
            if (dq.size() >= 64) dq.removeFirst();
            ThrusterPlumeSample created = new ThrusterPlumeSample(nozzleWorld, jetDir.scale(exhaustSpeed), lifeSec, halfW);
            double spawnFloor = probePlumeGroundY(level, nozzleWorld.x, nozzleWorld.y, nozzleWorld.z);
            if (!Double.isNaN(spawnFloor) && (nozzleWorld.y - spawnFloor) <= 1.25D) {
                created.floorY = spawnFloor;
            }
            dq.addLast(created);
        }
    }

    private static void updateMotionTrails(ClientLevel level, List<WenJingEntity> bosses, List<PhantomWolfEntity> wolves,
                                           float partialTick, float dt, long now) {
        boolean gamePaused = Minecraft.getInstance().isPaused();
        java.util.Set<Integer> activeThrusterKeys = new java.util.HashSet<>(bosses.size() * 2 + 2);
        for (WenJingEntity boss : bosses) {
            int keyL = boss.getId() * 2;
            int keyR = keyL + 1;
            if (isJetStunned(boss)) {
                THRUSTER_TRAILS.remove(keyL);
                THRUSTER_TRAILS.remove(keyR);
                continue;
            }
            activeThrusterKeys.add(keyL);
            activeThrusterKeys.add(keyR);

            // 游戏暂停、破韧时停或 /tick freeze 冻结时暂停步进，羽流原地定格不飘散不消失
            if (gamePaused || StunPauseHelper.isStunPaused(boss) || level.tickRateManager().isEntityFrozen(boss)) {
                continue;
            }

            Vec3 bp = entityRenderPos(boss, partialTick);
            float jetPower = JET_POWER_SMOOTH.getOrDefault(boss.getId(), 0.22F);
            float realSpeed = BOSS_SPEED_SMOOTH.getOrDefault(boss.getId(), 0.0F);
            float moveBoost = smoothstep01(1.2F, 10.5F, realSpeed);
            float packPower = Mth.clamp(Math.max(jetPower, moveBoost), 0.22F, 1.0F);
            float packNorm = Mth.clamp((packPower - 0.22F) / 0.78F, 0.0F, 1.0F);
            float groundedBlend = GROUNDED_SMOOTH.getOrDefault(boss.getId(), isBossGrounded(boss) ? 1.0F : 0.0F);

            float yawRad = Mth.rotLerp(effectivePartialTick(boss, partialTick), boss.yBodyRotO, boss.yBodyRot) * Mth.DEG_TO_RAD;
            Vec3 backDir = new Vec3(Mth.sin(yawRad), 0.0D, -Mth.cos(yawRad));
            Vec3 jetDir = computeThrusterJetDir(boss, partialTick, realSpeed, groundedBlend);

            float exhaustSpeed = Mth.lerp(packNorm, 5.8F, 9.0F);
            float halfW = Mth.lerp(packNorm, 0.21F, 0.34F);
            float lifeSec = Mth.lerp(packNorm, 0.25F, 0.40F);

            Vec3 thL = getLocatorWorld(boss, "loc_thruster_L", partialTick, bp.add(-0.24, 0.85, 0.35));
            Vec3 thR = getLocatorWorld(boss, "loc_thruster_R", partialTick, bp.add(0.24, 0.85, 0.35));
            advectThrusterPlume(level, keyL, thL, jetDir, backDir, exhaustSpeed, halfW, lifeSec, dt);
            advectThrusterPlume(level, keyR, thR, jetDir, backDir, exhaustSpeed, halfW, lifeSec, dt);
        }
        for (PhantomWolfEntity wolf : wolves) {
            if (!wolf.isAlive()) continue;
            Vec3 wp = entityRenderPos(wolf, partialTick).add(0.0D, 0.42D, 0.0D);
            pushTrailSample(WOLF_TRAILS, wolf.getId(), wp, now, WOLF_TRAIL_LIFE_NS, 0.014D, 28.0D, 18, 1.0F);
        }
        THRUSTER_TRAILS.entrySet().removeIf(entry -> {
            if (entry.getKey() < 0) return false; // Reserved for Mirage cutscene real-combat thruster plumes!
            if (!activeThrusterKeys.contains(entry.getKey())) {
                if (!gamePaused) {
                    entry.getValue().removeIf(s -> {
                        s.ageSec += dt;
                        return s.ageSec > s.lifeSec;
                    });
                }
            }
            return entry.getValue().isEmpty();
        });
        WOLF_TRAILS.values().removeIf(q -> {
            q.removeIf(s -> (now - s.bornNanos) > WOLF_TRAIL_LIFE_NS);
            return q.isEmpty();
        });
    }

    private static float wolfChargePulseDuration(int pulseType) {
        return switch (pulseType) {
            case 1 -> 0.26F; // 入预备攻击态：向心聚风环
            case 2 -> 0.28F; // 退出蓄力回盘旋：柔和散风环
            case 3 -> 0.24F; // 扑咬落地回盘旋：轻盈卸力环
            default -> 0.24F;
        };
    }

    /** 追踪每只流光狼的预备攻击态切入/切出过渡：平滑主法印缩放显隐 + 连续积分旋角 + 状态切换过渡风环。 */
    private static void updateWolfChargeFx(List<PhantomWolfEntity> wolves, float partialTick, float dt, long now) {
        for (PhantomWolfEntity w : wolves) {
            int id = w.getId();
            int curState = w.getWolfState();
            boolean alive = w.isAlive();
            boolean charging = alive && curState == PhantomWolfEntity.STATE_CHARGE;
            Vec3 curPos = entityRenderPos(w, partialTick);

            WolfChargeFxState st = WOLF_CHARGE_FX.get(id);
            if (st == null) {
                st = new WolfChargeFxState();
                st.lastState = curState;
                st.fade = charging ? 1.0F : 0.0F;
                st.anchorPos = curPos;
                st.pulsePos = curPos;
                st.enhanced = w.isEnhanced();
                st.lastSeenNanos = now;
                WOLF_CHARGE_FX.put(id, st);
                continue;
            }

            st.enhanced = w.isEnhanced();
            st.lastSeenNanos = now;

            if (alive && curState != st.lastState) {
                if (st.lastState != PhantomWolfEntity.STATE_CHARGE && curState == PhantomWolfEntity.STATE_CHARGE) {
                    // 盘旋态 -> 预备攻击态：触发向心聚风环，主法印平滑撑开起转
                    st.pulseType = 1;
                    st.pulseStartNanos = now;
                    st.pulseFollowWolf = true;
                    st.pulsePos = curPos;
                    st.exitAnchored = false;
                } else if (st.lastState == PhantomWolfEntity.STATE_CHARGE && curState != PhantomWolfEntity.STATE_CHARGE) {
                    if (curState == PhantomWolfEntity.STATE_LUNGE) {
                        // 预备攻击态 -> 扑咬突进：主法印锚定在起跳点顺势外扩淡出，避免高速拖滑
                        st.exitAnchored = true;
                        st.anchorPos = curPos;
                        if (st.pulseType == 1) st.pulseType = 0;
                    } else {
                        // 预备攻击态 -> 盘旋态/消散态：主法印贴脚向心收束，原地吹散柔和紫风环
                        st.exitAnchored = false;
                        st.pulseType = 2;
                        st.pulseStartNanos = now;
                        st.pulseFollowWolf = false;
                        st.pulsePos = curPos;
                    }
                } else if (st.lastState == PhantomWolfEntity.STATE_LUNGE && curState == PhantomWolfEntity.STATE_STALK) {
                    // 扑咬结束 -> 回归盘旋态：在刹停落点释放轻盈紫风卸力微环
                    st.pulseType = 3;
                    st.pulseStartNanos = now;
                    st.pulseFollowWolf = false;
                    st.pulsePos = curPos;
                }
                st.lastState = curState;
            } else if (!alive) {
                st.lastState = PhantomWolfEntity.STATE_DESPAWNING;
                st.exitAnchored = true;
                if (st.pulseType == 1) st.pulseType = 0;
            }

            if (charging) {
                st.fade = Mth.clamp(st.fade + dt / 0.16F, 0.0F, 1.0F);
                st.anchorPos = curPos;
                st.exitAnchored = false;
            } else {
                float fadeOutDur = st.exitAnchored ? 0.20F : 0.24F;
                st.fade = Mth.clamp(st.fade - dt / fadeOutDur, 0.0F, 1.0F);
                if (!st.exitAnchored) {
                    st.anchorPos = curPos;
                }
            }

            if (st.pulseType != 0) {
                if (st.pulseFollowWolf) {
                    st.pulsePos = curPos;
                }
                if ((now - st.pulseStartNanos) / 1.0E9F >= wolfChargePulseDuration(st.pulseType)) {
                    st.pulseType = 0;
                }
            }

            float spinRate = Mth.lerp(st.fade, 1.05F, st.enhanced ? 2.45F : 2.20F);
            st.spinPhase += dt * spinRate;
        }

        // 未出现在当帧实体的残留法印继续平滑退场并在结束后自动清理，杜绝硬切与内存泄漏
        WOLF_CHARGE_FX.values().removeIf(st -> {
            if (st.lastSeenNanos == now) return false;
            st.lastState = PhantomWolfEntity.STATE_DESPAWNING;
            st.exitAnchored = true;
            st.fade = Mth.clamp(st.fade - dt / 0.18F, 0.0F, 1.0F);
            st.spinPhase += dt * Mth.lerp(st.fade, 1.05F, st.enhanced ? 2.45F : 2.20F);
            if (st.pulseType != 0 && (now - st.pulseStartNanos) / 1.0E9F >= wolfChargePulseDuration(st.pulseType)) {
                st.pulseType = 0;
            }
            return st.fade <= 0.005F && st.pulseType == 0;
        });
    }

    private static void pushTrailSample(Map<Integer, Deque<TrailSample>> map, int key, Vec3 pos,
                                        long now, long lifeNs, double minDistSq, double maxJumpSq,
                                        int maxSamples, float speedFactor) {
        Deque<TrailSample> dq = map.computeIfAbsent(key, k -> new ArrayDeque<>(maxSamples + 2));
        while (!dq.isEmpty() && (now - dq.peekFirst().bornNanos) > lifeNs) dq.removeFirst();
        if (!dq.isEmpty()) {
            double d2 = dq.peekLast().pos.distanceToSqr(pos);
            if (d2 > maxJumpSq) dq.clear();
            else if (d2 < minDistSq) return;
        }
        if (dq.size() >= maxSamples) dq.removeFirst();
        dq.addLast(new TrailSample(pos, now, speedFactor));
    }

    // -------------------------------------------------------------------------
    //  Pass 1b: 24×8 弧面六角蜂巢护盾穹顶（平滑撑开/淡出 + 受击涟漪 + 崩解）
    // -------------------------------------------------------------------------

    private static void renderShieldDomePass(List<WenJingEntity> bosses, Vec3 cam, float partialTick,
                                             long now, float timeSec) {
        ShaderInstance shader = WenJingShaders.holoGhostShader;
        if (shader == null) return;

        RenderSystem.defaultBlendFunc();
        RenderSystem.enableCull();

        for (WenJingEntity boss : bosses) {
            float fade = SHIELD_FADE.getOrDefault(boss.getId(), 0.0F);
            if (fade <= 0.01F) continue;
            float ease = smoothstep01(0.0F, 1.0F, fade);
            Vec3 bp = entityRenderPos(boss, partialTick).subtract(cam);
            boolean transitioning = boss.isTransitioning();
            boolean highTier = boss.getShieldTier() >= 2;
            float scaleEnv = Mth.lerp(ease, 0.78F, 1.0F);
            float rx = (boss.getPhase() >= 3 ? 2.18F : 1.38F) * scaleEnv;
            float ry = (boss.getPhase() >= 3 ? 2.85F : 2.35F) * scaleEnv;
            long hitNs = SHIELD_HIT_NANOS.getOrDefault(boss.getId(), 0L);
            float hitPulse = hitNs > 0 ? Mth.clamp(1.0F - (now - hitNs) / (float) SHIELD_HIT_PULSE_NS, 0.0F, 1.0F) : 0.0F;

            WenJingShaders.setUniform(shader, "Time", timeSec);
            WenJingShaders.setUniform(shader, "Progress", hitPulse);
            WenJingShaders.setUniform(shader, "Mode", 3.0F);
            WenJingShaders.setUniform(shader, "Intensity", (transitioning ? 1.18F : 1.04F) + hitPulse * 0.28F);
            RenderSystem.setShader(() -> shader);

            float r = transitioning ? 1.00F : (highTier ? 0.30F : 0.04F);
            float g = transitioning ? 0.84F : (highTier ? 0.90F : 0.84F);
            float b = transitioning ? 0.26F : (highTier ? 0.88F : 0.98F);
            drawSmoothShieldDome(bp, rx, ry, timeSec * (transitioning ? 0.45F : 0.22F), r, g, b, (transitioning ? 0.86F : 0.78F) * ease);
        }

        for (TransientFx fx : TRANSIENT) {
            if (fx.kind != WenJingVfxKind.SHIELD_SHATTER) continue;
            float t = Mth.clamp((now - fx.bornNanos) / 1.0E9F / fx.durationSec, 0.0F, 1.0F);
            Vec3 bp = fx.pos.subtract(cam);
            float expand = 1.0F + t * 0.36F;
            float rx = Math.max(1.35F, fx.scale) * expand;
            float ry = Math.max(2.35F, fx.scale * 1.42F) * (1.0F + t * 0.18F);

            WenJingShaders.setUniform(shader, "Time", timeSec);
            WenJingShaders.setUniform(shader, "Progress", t);
            WenJingShaders.setUniform(shader, "Mode", 4.0F);
            WenJingShaders.setUniform(shader, "Intensity", 1.18F);
            RenderSystem.setShader(() -> shader);

            drawSmoothShieldDome(bp, rx, ry, timeSec * 0.4F, 0.25F, 0.90F, 1.00F, 0.88F * (1.0F - t * 0.45F));
        }

        RenderSystem.disableCull();
    }

    private static void drawSmoothShieldDome(Vec3 base, float rx, float ry, float spin,
                                             float r, float g, float b, float a) {
        final int segU = 24, segV = 8;
        BufferBuilder buf = Tesselator.getInstance().begin(
                VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL);

        for (int iv = 0; iv < segV; iv++) {
            float v0 = iv / (float) segV, v1 = (iv + 1) / (float) segV;
            float phi0 = Mth.lerp(v0, -0.18F, 1.28F), phi1 = Mth.lerp(v1, -0.18F, 1.28F);
            float rad0 = rx * Mth.cos(phi0), rad1 = rx * Mth.cos(phi1);
            float y0 = (float) base.y + 0.10F + (Mth.sin(phi0) * 0.5F + 0.5F) * ry * 0.95F;
            float y1 = (float) base.y + 0.10F + (Mth.sin(phi1) * 0.5F + 0.5F) * ry * 0.95F;
            float ny0 = Mth.sin(phi0), ny1 = Mth.sin(phi1);

            for (int iu = 0; iu < segU; iu++) {
                float u0 = iu / (float) segU, u1 = (iu + 1) / (float) segU;
                float th0 = spin + u0 * Mth.TWO_PI, th1 = spin + u1 * Mth.TWO_PI;
                float c0 = Mth.cos(th0), s0 = Mth.sin(th0), c1 = Mth.cos(th1), s1 = Mth.sin(th1);

                float x00 = (float) base.x + c0 * rad0, z00 = (float) base.z + s0 * rad0;
                float x10 = (float) base.x + c1 * rad0, z10 = (float) base.z + s1 * rad0;
                float x01 = (float) base.x + c0 * rad1, z01 = (float) base.z + s0 * rad1;
                float x11 = (float) base.x + c1 * rad1, z11 = (float) base.z + s1 * rad1;

                float nx00 = c0 * Mth.cos(phi0), nz00 = s0 * Mth.cos(phi0);
                float nx10 = c1 * Mth.cos(phi0), nz10 = s1 * Mth.cos(phi0);
                float nx01 = c0 * Mth.cos(phi1), nz01 = s0 * Mth.cos(phi1);
                float nx11 = c1 * Mth.cos(phi1), nz11 = s1 * Mth.cos(phi1);

                buf.addVertex(ID, x00, y0, z00).setUv(u0, v0).setColor(r, g, b, a).setNormal(nx00, ny0, nz00);
                buf.addVertex(ID, x01, y1, z01).setUv(u0, v1).setColor(r, g, b, a).setNormal(nx01, ny1, nz01);
                buf.addVertex(ID, x11, y1, z11).setUv(u1, v1).setColor(r, g, b, a).setNormal(nx11, ny1, nz11);

                buf.addVertex(ID, x00, y0, z00).setUv(u0, v0).setColor(r, g, b, a).setNormal(nx00, ny0, nz00);
                buf.addVertex(ID, x11, y1, z11).setUv(u1, v1).setColor(r, g, b, a).setNormal(nx11, ny1, nz11);
                buf.addVertex(ID, x10, y0, z10).setUv(u1, v0).setColor(r, g, b, a).setNormal(nx10, ny0, nz10);
            }
        }
        MeshData mesh = buf.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
    }

    // -------------------------------------------------------------------------
    //  Pass 2: wenjing_barrage_orb — 零闪烁零截断弹幕（出生绽放/末段淡出）+ 抛壳 + 余烬 + 枪口焰
    // -------------------------------------------------------------------------

    private static void renderOrbPass(ClientLevel level, List<WenJingEntity> bosses,
                                      List<WenJingBarrageEntity> barrages,
                                      List<WenJingDroneEntity> drones,
                                      List<PhantomWolfEntity> wolves,
                                      List<WenJingBoltEntity> bolts,
                                      Vec3 cam, Vec3 camRight, Vec3 camUp,
                                      float partialTick, long now, float timeSec, FrustumIntersection clip) {
        setScreenBlend();
        ShaderInstance shader = WenJingShaders.barrageOrbShader;

        // 2a. 星环大玉（Mode 1）与几何花瓣晶（Mode 2）：出生前 4t 绽放、末 8t 平滑淡出！（针弹与光枪走 Pass 5 稳定 3D 轴向零闪烁！）
        for (int shape = 1; shape <= 2; shape++) {
            BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
            boolean any = false;
            for (WenJingBarrageEntity barrage : barrages) {
                for (WenJingBarrageEntity.Bullet b : barrage.getBullets()) {
                    if (!b.alive || b.shape != shape) continue;
                    float ageF = b.age + partialTick;
                    float birthEnv = smoothstep01(0.0F, 4.0F, ageF);
                    float deathEnv = smoothstep01(b.maxAge, Math.max(4.0F, b.maxAge - 8.0F), ageF);
                    float env = birthEnv * deathEnv;
                    float scaleEnv = Mth.lerp(birthEnv, 0.25F, 1.0F) * Mth.lerp(deathEnv, 0.35F, 1.0F);

                    double bx = Mth.lerp(partialTick, b.prevX, b.x) - cam.x;
                    double by = Mth.lerp(partialTick, b.prevY, b.y) - cam.y;
                    double bz = Mth.lerp(partialTick, b.prevZ, b.z) - cam.z;
                    // 覆盖旋转方片的对角线及金环最大脉冲，另给浮点舍入留余量。
                    if (outside(clip, bx, by, bz, b.visualRadius * 4.0F + 0.125F)) continue;
                    any = true;
                    float r = ((b.color >> 16) & 0xFF) / 255.0F;
                    float g = ((b.color >> 8) & 0xFF) / 255.0F;
                    float bl = (b.color & 0xFF) / 255.0F;

                    if (shape == WenJingBarrageEntity.SHAPE_RING_ORB) {
                        float pulse = (b.canSplit && !b.hasSplit && b.age >= 26)
                                ? (1.20F + 0.16F * Mth.sin(timeSec * 36.0F))
                                : 1.0F;
                        drawBillboardQuad(buf, bx, by, bz, camRight, camUp,
                                b.visualRadius * 1.85F * pulse * scaleEnv, timeSec * 1.8F + b.age * 0.06F, r, g, bl, 0.92F * env);
                    } else {
                        drawBillboardQuad(buf, bx, by, bz, camRight, camUp,
                                b.visualRadius * 1.65F * scaleEnv, timeSec * 3.2F + b.age * 0.18F, r, g, bl, 0.90F * env);
                    }
                }
            }
            if (any) {
                if (shader != null) {
                    WenJingShaders.setUniform(shader, "Time", timeSec);
                    WenJingShaders.setUniform(shader, "Intensity", 0.96F);
                    WenJingShaders.setUniform(shader, "Mode", (float) shape);
                    RenderSystem.setShader(() -> shader);
                } else {
                    RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                }
                MeshData mesh = buf.build();
                if (mesh != null) BufferUploader.drawWithShader(mesh);
            }
        }

        // 2b. Mode 3 通用星芒辉斑批处理
        BufferBuilder buf3 = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
        boolean any3 = false;

        for (WenJingBoltEntity bolt : bolts) {
            Vec3 bp = entityRenderPos(bolt, partialTick).subtract(cam);
            if (outside(clip, bp.x, bp.y, bp.z, 0.65F)) continue;
            int col = bolt.getBoltColor();
            float r = ((col >> 16) & 0xFF) / 255.0F;
            float g = ((col >> 8) & 0xFF) / 255.0F;
            float bl = (col & 0xFF) / 255.0F;
            boolean exec = bolt.getBoltKind() == WenJingBoltEntity.KIND_EXECUTION;
            drawBillboardQuad(buf3, bp, camRight, camUp, exec ? 0.30F : 0.17F, timeSec * 8.0F + bolt.getId(), r, g, bl, 0.90F);
            any3 = true;
        }

        // 沿真实贴面焦槽升腾的稀疏青金余烬微粒（仅高热阶段，避免糊屏）
        for (int i = 0; i < SCORCH_SEGMENTS.size(); i++) {
            if ((i & 1) != 0) continue;
            ScorchSegment seg = SCORCH_SEGMENTS.get(i);
            float ageFrac = Mth.clamp((now - seg.bornNanos) / (float) SCORCH_LIFE_NS, 0.0F, 1.0F);
            if (ageFrac > 0.68F) continue;
            float fade = 1.0F - ageFrac / 0.68F;
            float rise = ((timeSec * 1.35F + seg.arcU0 * 0.41F) % 1.0F);
            Vec3 base = seg.a.lerp(seg.b, 0.5D).add(seg.normal.scale(0.06D));
            Vec3 ep = base.add(0.0D, rise * 0.72D, 0.0D).subtract(cam);
            boolean gold = ageFrac > 0.18F;
            drawBillboardQuad(buf3, ep, camRight, camUp, 0.070F * (1.0F - rise * 0.55F),
                    timeSec * 8.0F + i, gold ? 1.0F : 0.12F, gold ? 0.68F : 0.92F, gold ? 0.16F : 1.0F, 0.72F * fade * (1.0F - rise));
            any3 = true;
        }

        // 光束烧蚀地形落点与摩擦接触点溅射的细长高速火星（随瞬时速度动态拉长，远景清晰可读）
        for (ScorchSpark sp : SCORCH_SPARKS) {
            float age = (now - sp.bornNanos) / 1.0E9F;
            float frac = Mth.clamp(age / sp.lifeSec, 0.0F, 1.0F);
            Vec3 p = sp.origin.add(sp.vel.scale(age)).add(0.0D, -4.9D * age * age, 0.0D).subtract(cam);
            Vec3 curVel = sp.vel.add(0.0D, -9.8D * age, 0.0D);
            float vx = (float) curVel.dot(camRight);
            float vy = (float) curVel.dot(camUp);
            float projSpeed = (float) Math.sqrt(vx * vx + vy * vy);
            float velAngle = (projSpeed > 0.01F) ? (float) Math.atan2(vy, vx) : (timeSec * 12.0F + sp.size * 40.0F);
            float speedStretch = Mth.clamp(1.0F + projSpeed * 0.28F, 1.15F, 2.85F);
            float alphaS = 0.96F * (1.0F - frac * frac);
            float len = sp.size * 1.45F * speedStretch * (1.0F - frac * 0.42F);
            float wid = sp.size * 0.36F * (1.0F - frac * 0.25F);
            drawStretchedBillboard(buf3, p, camRight, camUp, len, wid, velAngle,
                    sp.r, sp.g, sp.b, alphaS);
            any3 = true;
        }
        if (activeSweepCannon != null && activeSweepCannon.curHitBlock && activeSweepCannon.curOutEnv > 0.04F) {
            float hitEnv = activeSweepCannon.curInEnv * activeSweepCannon.curOutEnv;
            float hitPulse = 0.88F + 0.18F * Mth.sin(timeSec * 28.0F);
            Vec3 hp = activeSweepCannon.curHitPos.add(activeSweepCannon.curHitNormal.scale(0.08D)).subtract(cam);
            drawBillboardQuad(buf3, hp, camRight, camUp, 0.72F * hitPulse, timeSec * 10.0F, 0.04F, 0.90F, 1.0F, 0.88F * hitEnv);
            drawBillboardQuad(buf3, hp, camRight, camUp, 0.40F * hitPulse, -timeSec * 14.0F, 1.0F, 0.82F, 0.24F, 0.90F * hitEnv);
            any3 = true;
        }

        // 手枪抛出的旋转淬金能量弹壳光棱
        for (ShellCasing sc : SHELL_CASINGS) {
            float dt = (now - sc.bornNanos) / 1.0E9F;
            float frac = Mth.clamp(dt / (SHELL_LIFE_NS / 1.0E9F), 0.0F, 1.0F);
            Vec3 p = sc.origin.add(sc.vel.scale(dt)).add(0.0D, -4.6D * dt * dt, 0.0D).subtract(cam);
            drawStretchedBillboard(buf3, p, camRight, camUp, 0.14F, 0.06F, sc.spinPhase + dt * 22.0F,
                    1.0F, 0.82F, 0.20F, 0.90F * (1.0F - frac));
            any3 = true;
        }

        for (TransientFx fx : TRANSIENT) {
            float t = Mth.clamp((now - fx.bornNanos) / 1.0E9F / fx.durationSec, 0.0F, 1.0F);
            float r = ((fx.color >> 16) & 0xFF) / 255.0F;
            float g = ((fx.color >> 8) & 0xFF) / 255.0F;
            float bl = (fx.color & 0xFF) / 255.0F;
            if (fx.kind == WenJingVfxKind.BOLT_HIT_SPARK || fx.kind == WenJingVfxKind.GRAZE_SPARK) {
                float fade = smoothstep01(0.0F, 0.15F, t) * (1.0F - t * t);
                float rad = fx.scale * (0.35F + 0.55F * t);
                drawBillboardQuad(buf3, fx.pos.subtract(cam), camRight, camUp, rad, timeSec * 14.0F, r, g, bl, 0.90F * fade);
                any3 = true;
            } else if (fx.kind == WenJingVfxKind.GUN_MUZZLE_TRACER || fx.kind == WenJingVfxKind.EXECUTION_BEAM_RIPPLE) {
                Vec3 freshMuzzle = resolveFreshMuzzle(level, fx, partialTick, now);
                if (freshMuzzle == null) continue;
                float mt = fx.progress(now);
                if (mt < 0.45F) {
                    Vec3 muzzle = freshMuzzle.subtract(cam);
                    float mFade = 1.0F - mt / 0.45F;
                    float mRad = (fx.kind == WenJingVfxKind.EXECUTION_BEAM_RIPPLE ? 0.52F : 0.26F) * (0.7F + 0.4F * mFade);
                    drawBillboardQuad(buf3, muzzle, camRight, camUp, mRad, timeSec * 16.0F, r, g, bl, 0.90F * mFade);
                    any3 = true;
                }
            } else if (fx.kind == WenJingVfxKind.LIFESTEAL_SIPHON) {
                // 沿虹吸弧线错峰加速奔涌的 4 枚绯红/金白吸能光珠 + 文镜胸口汇聚辉核
                Vec3 p0 = fx.pos.subtract(cam);
                Vec3 dst = (fx.extraInt > 0 && level.getEntity(fx.extraInt) != null)
                        ? entityRenderPos(level.getEntity(fx.extraInt), partialTick).add(0, 1.40, 0).subtract(cam)
                        : fx.endPos.subtract(cam);
                Vec3 axis = dst.subtract(p0);
                double dist = axis.length();
                if (dist > 0.25D) {
                    float s = Mth.clamp(fx.scale, 0.85F, 1.50F);
                    Vec3 fwd = axis.scale(1.0D / dist);
                    Vec3 ref = Math.abs(fwd.y) < 0.9D ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
                    Vec3 right = fwd.cross(ref).normalize();
                    Vec3 up = right.cross(fwd).normalize();
                    double arcH = Math.min(1.65D, 0.45D + dist * 0.09D);
                    double spiralRMax = Math.min(0.46D, 0.24D + dist * 0.025D);

                    for (int k = 0; k < 4; k++) {
                        float orbT = (t - k * 0.14F) / 0.48F;
                        if (orbT <= 0.0F || orbT >= 1.0F) continue;
                        float uOrb = orbT * orbT * 0.35F + orbT * 0.65F;
                        float orbFade = smoothstep01(0.0F, 0.14F, orbT) * smoothstep01(1.0F, 0.82F, orbT);
                        double env = Math.pow(Math.max(0.0D, Math.sin(uOrb * Math.PI)), 0.78D);
                        double ang = k * (Math.PI * 0.5D) + timeSec * 2.8D + uOrb * Math.PI * 2.1D;
                        double rOff = spiralRMax * 0.58D * env;
                        Vec3 op = sampleSiphonCenter(p0, dst, uOrb, arcH)
                                .add(right.scale(Math.cos(ang) * rOff))
                                .add(up.scale(Math.sin(ang) * rOff));
                        drawBillboardQuad(buf3, op, camRight, camUp, 0.24F * s, timeSec * 6.0F + k,
                                1.00F, 0.16F, 0.34F, 0.92F * orbFade);
                        drawBillboardQuad(buf3, op, camRight, camUp, 0.12F * s, -timeSec * 8.0F + k,
                                1.00F, 0.90F, 0.68F, 0.94F * orbFade);
                        any3 = true;
                    }

                    // 能量抵达文镜胸口时的汇聚脉动核心
                    if (t > 0.24F && t < 0.94F) {
                        float coreEnv = smoothstep01(0.24F, 0.38F, t) * smoothstep01(0.94F, 0.70F, t);
                        float pulseCore = 0.88F + 0.18F * Mth.sin(timeSec * 18.0F);
                        drawBillboardQuad(buf3, dst, camRight, camUp, 0.42F * s * pulseCore, timeSec * 5.0F,
                                0.12F, 0.96F, 0.74F, 0.82F * coreEnv);
                        drawBillboardQuad(buf3, dst, camRight, camUp, 0.24F * s * pulseCore, -timeSec * 7.0F,
                                1.00F, 0.38F, 0.44F, 0.88F * coreEnv);
                        any3 = true;
                    }
                }
            }
        }

        for (WenJingEntity boss : bosses) {
            Vec3 bp = entityRenderPos(boss, partialTick);
            float pulse = 0.86F + 0.16F * Mth.sin(timeSec * 16.0F);

            // 背包双推进器喷口高能辉光核（仅增强背包双喷口存在感，不影响脚下 tail_keel）
            if (!isJetStunned(boss)) {
                float jetPower = JET_POWER_SMOOTH.getOrDefault(boss.getId(), 0.22F);
                float realSpeed = BOSS_SPEED_SMOOTH.getOrDefault(boss.getId(), 0.0F);
                float moveBoost = smoothstep01(1.2F, 10.5F, realSpeed);
                float packPower = Mth.clamp(Math.max(jetPower, moveBoost), 0.22F, 1.0F);
                float packNorm = Mth.clamp((packPower - 0.22F) / 0.78F, 0.0F, 1.0F);
                float nozzleRad = Mth.lerp(packNorm, 0.19F, 0.32F) * (0.92F + 0.12F * Mth.sin(timeSec * 34.0F));
                float warmMix = smoothstep01(0.35F, 1.0F, packNorm);
                float nr = Mth.lerp(warmMix, 0.08F, 0.96F);
                float ng = Mth.lerp(warmMix, 0.90F, 0.84F);
                float nb = Mth.lerp(warmMix, 1.00F, 0.36F);
                Vec3 thL = getLocatorWorld(boss, "loc_thruster_L", partialTick, bp.add(-0.24, 0.85, 0.35)).subtract(cam);
                Vec3 thR = getLocatorWorld(boss, "loc_thruster_R", partialTick, bp.add(0.24, 0.85, 0.35)).subtract(cam);
                drawBillboardQuad(buf3, thL, camRight, camUp, nozzleRad, timeSec * 11.0F, nr, ng, nb, 0.88F);
                drawBillboardQuad(buf3, thR, camRight, camUp, nozzleRad, -timeSec * 11.0F + 1.2F, nr, ng, nb, 0.88F);
                any3 = true;
            }

            BookCastFxState bookSt = BOOK_CAST_FX.get(boss.getId());
            float wolfBookBlend = (bookSt != null && !boss.isOverloaded())
                    ? smoothstep01(0.0F, 1.0F, bookSt.wolfBlend)
                    : 0.0F;
            boolean wolfBookEnh = bookSt != null && bookSt.latchedStyle == WenJingEntity.CAST_STYLE_WOLF_ENHANCED;
            float bookPr = wolfBookEnh ? 0.85F : 0.61F;
            float bookPg = wolfBookEnh ? 0.27F : 0.30F;
            float bookPb = wolfBookEnh ? 0.94F : 1.00F;

            if (boss.getPhase() < 3 && !boss.isOverloaded()) {
                Vec3 bookPos = getLocatorWorld(boss, "loc_book_center", partialTick, bp.add(-0.45, 0.95, -0.45)).subtract(cam);
                float baseOrbAng = bookSt != null ? bookSt.orbitPhase : (timeSec * 2.2F);
                double orbRad = Mth.lerp((double) wolfBookBlend, 0.36D, 0.42D);
                float moteSize = Mth.lerp(wolfBookBlend, 0.075F, 0.102F);
                float moteAlpha = Mth.lerp(wolfBookBlend, 0.78F, 0.90F);
                for (int k = 0; k < 3; k++) {
                    float a = baseOrbAng + k * (Mth.TWO_PI / 3.0F);
                    Vec3 mp = bookPos.add(Mth.cos(a) * orbRad, 0.16D + Mth.sin(a * 1.5F) * 0.08D, Mth.sin(a) * orbRad);
                    boolean isAccent = (k == 1);
                    float defR = isAccent ? 1.00F : 0.04F;
                    float defG = isAccent ? 0.82F : 0.88F;
                    float defB = isAccent ? 0.20F : 1.00F;
                    // 紫系环绕灵粒（保持 purpleBias = 1.0，使 barrage_orb.fsh 自动输出暗紫边 + #E6C8FF 淡薰衣草亮核）
                    float purR = isAccent ? 0.78F : bookPr;
                    float purG = isAccent ? 0.46F : bookPg;
                    float purB = 1.00F;
                    drawBillboardQuad(buf3, mp, camRight, camUp, moteSize, timeSec * 5.0F + k,
                            Mth.lerp(wolfBookBlend, defR, purR),
                            Mth.lerp(wolfBookBlend, defG, purG),
                            Mth.lerp(wolfBookBlend, defB, purB),
                            moteAlpha);
                }
                if (wolfBookBlend > 0.02F) {
                    float coreRad = Mth.lerp(wolfBookBlend, 0.12F, 0.26F) * (0.88F + 0.14F * Mth.sin(timeSec * 18.0F));
                    drawBillboardQuad(buf3, bookPos, camRight, camUp, coreRad, timeSec * 6.5F,
                            bookPr, bookPg, bookPb, 0.76F * wolfBookBlend);
                }
                any3 = true;
            } else if (boss.getConstructState() >= WenJingEntity.CONSTRUCT_ACTIVE
                    && !boss.isOverloaded() && wolfBookBlend > 0.02F) {
                // 三阶段强化召狼：左臂星盘同步浮现品紫环绕风魂灵粒与中心魂核
                Vec3 astroPos = getLocatorWorld(boss, "loc_astrolabe_center", partialTick, bp.add(-0.95, 1.45, -0.25)).subtract(cam);
                float baseOrbAng = bookSt.orbitPhase;
                double orbRad = Mth.lerp((double) wolfBookBlend, 0.34D, 0.50D);
                for (int k = 0; k < 4; k++) {
                    float a = baseOrbAng + k * Mth.HALF_PI;
                    Vec3 mp = astroPos.add(Mth.cos(a) * orbRad, Mth.sin(a * 1.5F + k) * 0.14D, Mth.sin(a) * orbRad);
                    boolean isAccent = (k & 1) == 1;
                    drawBillboardQuad(buf3, mp, camRight, camUp, 0.108F * wolfBookBlend, timeSec * 6.0F + k,
                            isAccent ? 0.86F : bookPr, isAccent ? 0.46F : bookPg, isAccent ? 1.00F : bookPb,
                            0.88F * wolfBookBlend);
                }
                float coreRad = Mth.lerp(wolfBookBlend, 0.14F, 0.30F) * (0.88F + 0.14F * Mth.sin(timeSec * 20.0F));
                drawBillboardQuad(buf3, astroPos, camRight, camUp, coreRad, -timeSec * 7.0F,
                        bookPr, bookPg, bookPb, 0.80F * wolfBookBlend);
                any3 = true;
            }

            if (boss.getConstructState() >= WenJingEntity.CONSTRUCT_ACTIVE
                    && "p3_sweeping_cannon".equals(boss.getActiveActionAnim())) {
                Vec3 muzzle = getLocatorWorld(boss, "loc_cannon_muzzle", partialTick, bp.add(1.0, 1.8, 0)).subtract(cam);
                drawBillboardQuad(buf3, muzzle, camRight, camUp, 0.58F * pulse, timeSec * 9.0F, 0.02F, 0.88F, 1.0F, 0.90F);
                drawBillboardQuad(buf3, muzzle, camRight, camUp, 0.36F * pulse, -timeSec * 12.0F, 1.0F, 0.80F, 0.18F, 0.86F);
                any3 = true;
            }
        }

        // 棱镜枪口真实对齐聚能核 + 护盾罩面供能涟漪节点核（解除构筑时同步平滑淡出）
        for (WenJingDroneEntity drone : drones) {
            float droneFade = drone.isDeconstructing() ? (1.0F - drone.getDeconstructProgress(partialTick)) : 1.0F;
            if (droneFade <= 0.02F) continue;
            float droneAlphaMul = droneFade * droneFade;
            if (drone.getVariant() == WenJingDroneEntity.VARIANT_PRISM && drone.getAimState() == WenJingDroneEntity.AIM_CHARGING) {
                Vec3 muzzle = drone.getPrismMuzzlePos(partialTick).subtract(cam);
                float prog = drone.getChargeProgress();
                boolean redHot = prog > 0.72F;
                float rad = Mth.lerp(prog, 0.16F, 0.34F);
                drawBillboardQuad(buf3, muzzle, camRight, camUp, rad, timeSec * 12.0F,
                        redHot ? 1.0F : 0.04F, redHot ? 0.20F : 0.88F, redHot ? 0.32F : 1.0F, 0.86F * droneAlphaMul);
                any3 = true;
            } else if (drone.getVariant() == WenJingDroneEntity.VARIANT_ENERGY_NODE
                    || (drone.getVariant() == WenJingDroneEntity.VARIANT_SIX_WING && drone.getAimState() == WenJingDroneEntity.AIM_CHARGING)) {
                Vec3 dp = entityRenderPos(drone, partialTick).add(0, 0.45, 0).subtract(cam);
                float p = 0.85F + 0.22F * Mth.sin(timeSec * 16.0F + drone.getId());
                drawBillboardQuad(buf3, dp, camRight, camUp, 0.40F * p * droneFade, timeSec * 5.0F, 0.04F, 0.88F, 1.0F, 0.80F * droneAlphaMul);
                any3 = true;
            }
        }

        for (PhantomWolfEntity wolf : wolves) {
            if (!wolf.isAlive()) continue;
            WolfChargeFxState st = WOLF_CHARGE_FX.get(wolf.getId());
            if (st != null && st.fade > 0.02F && !st.exitAnchored) {
                float ease = smoothstep01(0.0F, 1.0F, st.fade);
                Vec3 wp = entityRenderPos(wolf, partialTick).add(0, 0.45, 0).subtract(cam);
                float p = (0.78F + 0.26F * Mth.sin(timeSec * 24.0F)) * Mth.lerp(ease, 0.45F, 1.0F);
                boolean enh = wolf.isEnhanced();
                drawBillboardQuad(buf3, wp, camRight, camUp, 0.46F * p, timeSec * 7.0F,
                        enh ? 0.88F : 0.68F, enh ? 0.30F : 0.34F, enh ? 0.96F : 1.00F, 0.82F * ease);
                any3 = true;
            }
        }

        if (any3) {
            if (shader != null) {
                WenJingShaders.setUniform(shader, "Time", timeSec);
                WenJingShaders.setUniform(shader, "Intensity", 0.96F);
                WenJingShaders.setUniform(shader, "Mode", 3.0F);
                RenderSystem.setShader(() -> shader);
            } else {
                RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            }
            MeshData mesh = buf3.build();
            if (mesh != null) BufferUploader.drawWithShader(mesh);
        }
    }

    // -------------------------------------------------------------------------
    //  Pass 3: wenjing_plasma_beam — 背包双推进器 + 脚下三推进器 + 144fps 斩舰炮 + 丝滑追踪射线 + 全息打印引导束 + 虹吸弧线
    // -------------------------------------------------------------------------

    private static void renderBeamPass(ClientLevel level, List<WenJingEntity> bosses,
                                       List<WenJingBarrageEntity> barrages,
                                       List<WenJingDroneEntity> drones,
                                       List<WenJingBoltEntity> bolts,
                                       Vec3 cam, float partialTick, long now, float timeSec, FrustumIntersection clip) {
        setScreenBlend();
        ShaderInstance shader = WenJingShaders.plasmaBeamShader;

        // 3a-thrusters: 背包双推进器 + 三阶段脚下 tail_keel 三推进器 3D 离子喷焰（平滑推力插值！）
        for (WenJingEntity boss : bosses) {
            Vec3 bp = entityRenderPos(boss, partialTick);
            boolean overloaded = isJetStunned(boss);
            if (overloaded && Math.sin(timeSec * 36.0F) < 0.25F) continue;

            float jetPower = JET_POWER_SMOOTH.getOrDefault(boss.getId(), 0.22F);
            float afterburner = overloaded ? 0.85F : Mth.clamp((jetPower - 0.35F) / 0.65F, 0.0F, 1.0F);

            // 背包双推进器：单一 3D 排气平流 + 贴地滑流羽流（单层 Mode 3 马赫环，彻底消除静态直焰与拖尾双层分叉）
            float realSpeed = BOSS_SPEED_SMOOTH.getOrDefault(boss.getId(), 0.0F);
            float moveBoost = smoothstep01(1.2F, 10.5F, realSpeed);
            float packPower = overloaded ? 0.0F : Mth.clamp(Math.max(jetPower, moveBoost), 0.22F, 1.0F);
            float packNorm = overloaded ? 0.0F : Mth.clamp((packPower - 0.22F) / 0.78F, 0.0F, 1.0F);
            float packAfterburner = overloaded ? 0.85F : Mth.clamp(0.18F + packNorm * 0.82F, 0.0F, 1.0F);
            float packHalfW = overloaded ? 0.11F : Mth.lerp(packNorm, 0.21F, 0.34F);
            float packIntensity = overloaded ? 0.95F : Mth.lerp(packNorm, 1.12F, 1.26F);

            float yawRad = Mth.rotLerp(effectivePartialTick(boss, partialTick), boss.yBodyRotO, boss.yBodyRot) * Mth.DEG_TO_RAD;
            Vec3 backDir = new Vec3(Mth.sin(yawRad), 0.0D, -Mth.cos(yawRad));

            Vec3 thLWorld = getLocatorWorld(boss, "loc_thruster_L", partialTick, bp.add(-0.24, 0.85, 0.35));
            Vec3 thRWorld = getLocatorWorld(boss, "loc_thruster_R", partialTick, bp.add(0.24, 0.85, 0.35));
            if (!overloaded) {
                Deque<ThrusterPlumeSample> qL = THRUSTER_TRAILS.get(boss.getId() * 2);
                Deque<ThrusterPlumeSample> qR = THRUSTER_TRAILS.get(boss.getId() * 2 + 1);
                if (qL != null) {
                    drawThrusterPlumeRibbon(shader, qL, thLWorld, packHalfW, cam,
                            timeSec, packAfterburner, packIntensity, 0.04F, 0.88F, 1.0F, 0.96F);
                }
                if (qR != null) {
                    drawThrusterPlumeRibbon(shader, qR, thRWorld, packHalfW, cam,
                            timeSec + 0.35F, packAfterburner, packIntensity, 0.04F, 0.88F, 1.0F, 0.96F);
                }
            } else {
                // 过载硬直期间平流队列已清空，仅保留间歇抽搐短火舌反馈引擎故障
                Vec3 sputterDir = backDir.scale(0.65D).add(0.0D, -0.76D, 0.0D).normalize();
                Vec3 thL = thLWorld.subtract(cam);
                Vec3 thR = thRWorld.subtract(cam);
                drawPlasmaBeamSingle(shader, thL, thL.add(sputterDir.scale(0.38D)), packHalfW,
                        timeSec, packAfterburner, packIntensity, 3.0F, 0.04F, 0.88F, 1.0F, 0.86F);
                drawPlasmaBeamSingle(shader, thR, thR.add(sputterDir.scale(0.38D)), packHalfW,
                        timeSec + 0.35F, packAfterburner, packIntensity, 3.0F, 0.04F, 0.88F, 1.0F, 0.86F);
            }

            // 三阶段脚下 tail_keel 三推进器喷口：绑定真实骨骼挂点 + 正确实体旋转基（右/背轴）+ 紧凑锐利短焰！
            if (boss.getConstructState() >= WenJingEntity.CONSTRUCT_ACTIVE && !overloaded) {
                Vec3 tailWorld = getLocatorWorld(boss, "tail_keel", partialTick, bp.add(0.0D, 0.28125D, 0.0D));
                Vec3 modelPlusX = new Vec3(Mth.cos(yawRad), 0.0D, Mth.sin(yawRad));
                // 3 个 1x1 喷嘴底端相对 tail_keel pivot [0, 4.5, 0] 的精确偏移（左/右/后）
                double[][] keelNozzles = {
                        {-0.469D, -0.275D, -0.0625D},
                        { 0.469D, -0.275D, -0.0625D},
                        { 0.000D, -0.275D,  0.4063D}
                };
                float keelLen = Mth.lerp(jetPower, 0.30F, 0.62F);
                float keelW = Mth.lerp(jetPower, 0.075F, 0.115F);
                Vec3 downDir = backDir.scale(0.10D).add(0.0D, -0.995D, 0.0D).normalize();
                for (int k = 0; k < keelNozzles.length; k++) {
                    double dx = keelNozzles[k][0], dy = keelNozzles[k][1], dz = keelNozzles[k][2];
                    Vec3 kp = tailWorld
                            .add(modelPlusX.scale(dx))
                            .add(0.0D, dy, 0.0D)
                            .add(backDir.scale(dz))
                            .subtract(cam);
                    drawPlasmaBeamSingle(shader, kp, kp.add(downDir.scale(keelLen)), keelW,
                            timeSec + k * 0.33F, Math.max(0.25F, afterburner), 0.98F, 3.0F, 0.04F, 0.88F, 1.0F, 0.92F);
                }
            }
        }

        // 3a0. 纯着色器高速等离子光弹体
        // 仅合并连续且 uniform 相同的光束，颜色和宽度仍逐束写顶点，不重排透明图元。
        BufferBuilder boltBuffer = null;
        float previousMode = -1.0F;
        for (WenJingBoltEntity bolt : bolts) {
            Vec3 pos = entityRenderPos(bolt, partialTick).subtract(cam);
            if (outside(clip, pos.x, pos.y, pos.z, 2.0F)) continue;
            Vec3 vel = bolt.getDeltaMovement();
            Vec3 dir = vel.lengthSqr() > 1e-6 ? vel.normalize() : new Vec3(0, 0, 1);
            int kind = bolt.getBoltKind();
            int col = bolt.getBoltColor();
            float r = ((col >> 16) & 0xFF) / 255.0F;
            float g = ((col >> 8) & 0xFF) / 255.0F;
            float bl = (col & 0xFF) / 255.0F;
            boolean exec = (kind == WenJingBoltEntity.KIND_EXECUTION);
            float tailLen = exec ? 1.55F : (kind == WenJingBoltEntity.KIND_DRONE_LASER ? 0.86F : 0.92F);
            float headLen = exec ? 0.36F : 0.22F;
            float halfW = exec ? 0.17F : (kind == WenJingBoltEntity.KIND_DRONE_LASER ? 0.075F : 0.085F);
            float beamMode = exec ? 1.0F : (kind == WenJingBoltEntity.KIND_DRONE_LASER ? 2.0F : 0.0F);
            Vec3 from = pos.subtract(dir.scale(tailLen)), to = pos.add(dir.scale(headLen));
            if (from.distanceToSqr(to) < 1e-5) continue;
            if (boltBuffer == null || previousMode != beamMode) {
                if (boltBuffer != null) endBeamBatch(boltBuffer);
                boltBuffer = beginBeamBatch(shader, timeSec, 0.0F, exec ? 1.08F : 0.95F, beamMode);
                previousMode = beamMode;
            }
            emitCrossedBeamPlanes(boltBuffer, from, to, halfW, r, g, bl, 0.92F);
        }
        if (boltBuffer != null) endBeamBatch(boltBuffer);

        // 3a. 144fps 纯本地连续匀速【矩阵斩舰炮】主光束（服务端阻尼俯仰 + 3D 地形真实截断 + 淡出冻结防上抬）
        if (activeSweepCannon != null) {
            float beamRad = Math.max(0.50F, activeSweepCannon.scale * 0.48F)
                    * activeSweepCannon.curInEnv * activeSweepCannon.curOutEnv;
            drawPlasmaBeamSingle(shader,
                    activeSweepCannon.curStart.subtract(cam),
                    activeSweepCannon.curEnd.subtract(cam),
                    beamRad, timeSec, 1.0F - activeSweepCannon.curOutEnv,
                    1.05F, 0.0F, 0.02F, 0.86F, 1.0F,
                    0.92F * activeSweepCannon.curInEnv * activeSweepCannon.curOutEnv);
        }

        // 3a2. 矩阵斩舰炮 3s 真实贴面弧形炭黑熔融焦槽（defaultBlendFunc 压暗地表 + 单批次绘制）
        if (!SCORCH_SEGMENTS.isEmpty()) {
            RenderSystem.defaultBlendFunc();
            if (shader != null) {
                WenJingShaders.setUniform(shader, "Time", timeSec);
                WenJingShaders.setUniform(shader, "Progress", 0.0F);
                WenJingShaders.setUniform(shader, "Intensity", 1.10F);
                WenJingShaders.setUniform(shader, "Mode", 4.0F);
                RenderSystem.setShader(() -> shader);
            } else {
                RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            }
            BufferBuilder scBuf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
            boolean anySc = false;
            int scCount = SCORCH_SEGMENTS.size();
            for (int i = 0; i < scCount; i++) {
                ScorchSegment seg = SCORCH_SEGMENTS.get(i);
                Vec3 aRel = seg.a.subtract(cam);
                Vec3 bRel = seg.b.subtract(cam);
                Vec3 tangent = bRel.subtract(aRel);
                if (tangent.lengthSqr() < 1e-5) continue;
                Vec3 dirT = tangent.normalize();
                Vec3 side = dirT.cross(seg.normal);
                if (side.lengthSqr() < 1e-5) {
                    Vec3 ref = Math.abs(seg.normal.y) > 0.9D ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
                    side = seg.normal.cross(ref);
                }
                float ageFrac = Mth.clamp((now - seg.bornNanos) / (float) SCORCH_LIFE_NS, 0.0F, 1.0F);
                float halfW = 0.36F * (1.0F - ageFrac * 0.10F);
                side = side.normalize().scale(halfW);
                boolean startBreak = (i == 0) || seg.a.distanceToSqr(SCORCH_SEGMENTS.get(i - 1).b) > 0.04D;
                boolean endBreak = (i == scCount - 1) || seg.b.distanceToSqr(SCORCH_SEGMENTS.get(i + 1).a) > 0.04D;
                float tipA = startBreak ? 0.35F : 1.0F;
                float tipB = endBreak ? 0.35F : 1.0F;
                Vec3 aL = aRel.subtract(side), aR = aRel.add(side);
                Vec3 bL = bRel.subtract(side), bR = bRel.add(side);
                vtx(scBuf, aL, seg.arcU0, 0.0F, ageFrac, tipA, 0.0F, 0.94F);
                vtx(scBuf, bL, seg.arcU1, 0.0F, ageFrac, tipB, 0.0F, 0.94F);
                vtx(scBuf, bR, seg.arcU1, 1.0F, ageFrac, tipB, 0.0F, 0.94F);
                vtx(scBuf, aL, seg.arcU0, 0.0F, ageFrac, tipA, 0.0F, 0.94F);
                vtx(scBuf, bR, seg.arcU1, 1.0F, ageFrac, tipB, 0.0F, 0.94F);
                vtx(scBuf, aR, seg.arcU0, 1.0F, ageFrac, tipA, 0.0F, 0.94F);
                anySc = true;
            }
            if (anySc) {
                MeshData mesh = scBuf.build();
                if (mesh != null) BufferUploader.drawWithShader(mesh);
            }
            setScreenBlend();
        }

        // 3b. 瞬时光束（轨道炮 / 狙击 / 枪口曳光 / 符文柱 / 全息打印引导束 / 能源虹吸弧线）
        for (TransientFx fx : TRANSIENT) {
            float t = Mth.clamp((now - fx.bornNanos) / 1.0E9F / fx.durationSec, 0.0F, 1.0F);
            float ease = smoothstep01(0.0F, 0.12F, t) * smoothstep01(1.0F, 0.78F, t);
            Vec3 p0 = fx.pos.subtract(cam);
            Vec3 p1 = fx.endPos.subtract(cam);
            switch (fx.kind) {
                case RAILGUN_BEAM -> drawPlasmaBeamSingle(shader, p0, p1, Math.max(0.38F, fx.scale * 0.50F),
                        timeSec, t, 1.04F, 0.0F, 0.02F, 0.86F, 1.0F, 0.92F);
                case PRISM_SNIPE_BEAM -> drawPlasmaBeamSingle(shader, p0, p1, Math.max(0.16F, fx.scale) * (1.0F - t * 0.45F),
                        timeSec, t, 1.06F, 0.0F, 0.02F, 0.90F, 1.0F, 0.94F);
                case AFTERIMAGE_AIM_LINE -> {
                    float blink = 0.55F + 0.45F * Mth.sin(timeSec * 36.0F);
                    drawPlasmaBeamSingle(shader, p0, p1, 0.026F, timeSec, t * 0.4F, 0.95F, 1.0F, 0.04F, 0.90F, 1.0F, 0.65F * blink * ease);
                }
                case EXECUTION_BEAM_RIPPLE -> {
                    Vec3 freshMuzzle = resolveFreshMuzzle(level, fx, partialTick, now);
                    if (freshMuzzle == null) break;
                    float mt = fx.progress(now);
                    Vec3 realStart = freshMuzzle.subtract(cam);
                    drawPlasmaBeamSingle(shader, realStart, p1, 0.28F * fx.scale, timeSec, mt, 1.08F, 1.0F, 1.0F, 0.16F, 0.30F, 0.92F);
                }
                case GUN_MUZZLE_TRACER -> {
                    Vec3 freshMuzzle = resolveFreshMuzzle(level, fx, partialTick, now);
                    if (freshMuzzle == null) break;
                    float mt = fx.progress(now);
                    Vec3 realStart = freshMuzzle.subtract(cam);
                    drawPlasmaBeamSingle(shader, realStart, p1, 0.075F * fx.scale, timeSec, mt, 0.96F, 0.0F, 0.02F, 0.88F, 1.0F, 0.86F);
                }
                case RUNE_PILLAR_ERUPT -> {
                    // 0..0.14 极速冲顶，0.14..0.42 饱满高亮定格，0.42..1.0 单层交由着色器平滑收细退场（不双重叠乘衰减）
                    float shootU = smoothstep01(0.0F, 0.14F, t);
                    float shaderProg = t <= 0.42F ? 0.0F : Mth.lerp((t - 0.42F) / 0.58F, 0.76F, 1.0F);
                    drawPlasmaBeamSingle(shader, p0, p0.lerp(p1, shootU), Math.max(0.76F, fx.scale * 0.78F) * 1.04F,
                            timeSec, shaderProg, 1.06F, 2.0F, 0.02F, 0.88F, 1.0F, 0.94F);
                }
                case HOLO_WIREFRAME_BUILD -> {
                    // 全息层析打印引导束（从文镜典籍/星盘平滑射向构筑点，0.0..0.65 阶段生效！）
                    if (t < 0.70F && fx.endPos.lengthSqr() > 1e-4) {
                        Vec3 src = (fx.extraInt > 0 ? getLocatorWorldById(level, fx.extraInt, "loc_book_center", partialTick, fx.endPos) : fx.endPos).subtract(cam);
                        float extend = smoothstep01(0.0F, 0.22F, t);
                        float fadeB = smoothstep01(0.70F, 0.42F, t);
                        Vec3 tip = src.lerp(p0.add(0, 0.45, 0), extend);
                        drawPlasmaBeamSingle(shader, src, tip, 0.055F * fadeB, timeSec, t * 0.5F, 0.96F, 2.0F, 0.04F, 0.88F, 1.0F, 0.82F * fadeB);
                    }
                }
                default -> {}
            }
        }

        // 3c. 四形态无人机丝滑连线（60/144fps 直连目标实体插值 + 枪口真实对齐 + 平滑淡入淡出！）
        List<WenJingDroneEntity> sixWings = new ArrayList<>(6);
        for (WenJingDroneEntity drone : drones) {
            float linkFade = DRONE_LINK_FADE.getOrDefault(drone.getId(), 0.0F);
            int v = drone.getVariant();
            if (v == WenJingDroneEntity.VARIANT_PRISM) {
                if (linkFade > 0.01F) {
                    Vec3 muzzle = drone.getPrismMuzzlePos(partialTick).subtract(cam);
                    int tid = drone.getAimTargetId();
                    Entity targetEnt = (!drone.isPrismLocked() && tid >= 0) ? level.getEntity(tid) : null;
                    Vec3 lockWorld = (targetEnt != null && targetEnt.isAlive())
                            ? entityRenderPos(targetEnt, partialTick).add(0, targetEnt.getBbHeight() * 0.55, 0)
                            : drone.getLockedAimPos();
                    Vec3 lock = lockWorld.subtract(cam);
                    float prog = drone.getChargeProgress();
                    float extend = smoothstep01(0.0F, 0.25F, linkFade);
                    Vec3 tip = muzzle.lerp(lock, extend);
                    float w = Mth.lerp(prog, 0.052F, 0.022F);
                    float r = Mth.lerp(prog, 0.04F, 1.00F);
                    float g = Mth.lerp(prog, 0.86F, 0.18F);
                    float b = Mth.lerp(prog, 1.00F, 0.30F);
                    float blink = prog > 0.72F ? (0.72F + 0.28F * Mth.sin(timeSec * 42.0F)) : 0.78F;
                    drawPlasmaBeamSingle(shader, muzzle, tip, w, timeSec, 0.0F, 1.00F, prog > 0.65F ? 1.0F : 0.0F, r, g, b, blink * linkFade);
                }
            } else if (v == WenJingDroneEntity.VARIANT_SHIELD && linkFade > 0.01F) {
                Entity owner = level.getEntity(drone.getOwnerEntityId());
                if (owner != null && owner.isAlive()) {
                    Vec3 dp = entityRenderPos(drone, partialTick).add(0, 0.45, 0).subtract(cam);
                    Vec3 op = entityRenderPos(owner, partialTick).add(0, 1.45, 0).subtract(cam);
                    Vec3 tip = dp.lerp(op, smoothstep01(0.0F, 0.4F, linkFade));
                    drawPlasmaBeamSingle(shader, dp, tip, 0.048F, timeSec, 0.0F, 0.94F, 2.0F, 1.0F, 0.82F, 0.22F, 0.78F * linkFade);
                }
            } else if (v == WenJingDroneEntity.VARIANT_ENERGY_NODE && linkFade > 0.01F) {
                Entity owner = level.getEntity(drone.getOwnerEntityId());
                if (owner != null && owner.isAlive()) {
                    Vec3 dp = entityRenderPos(drone, partialTick).add(0, 0.45, 0).subtract(cam);
                    Vec3 op = entityRenderPos(owner, partialTick).add(0, 1.15, 0).subtract(cam);
                    drawPlasmaBeamSingle(shader, dp, op, 0.045F, timeSec, 0.0F, 0.94F, 0.0F, 0.02F, 0.88F, 1.0F, 0.75F * linkFade);
                }
            } else if (v == WenJingDroneEntity.VARIANT_SIX_WING) {
                sixWings.add(drone);
            }
        }

        // 3d. 六翼天网六边形淬金连线（任一端进入解除构筑时随进度平滑淡出）
        if (sixWings.size() >= 2) {
            sixWings.sort(Comparator.comparingInt(WenJingDroneEntity::getWingIndex));
            for (int i = 0; i < sixWings.size(); i++) {
                WenJingDroneEntity a = sixWings.get(i);
                WenJingDroneEntity b = sixWings.get((i + 1) % sixWings.size());
                int diff = Math.abs(a.getWingIndex() - b.getWingIndex());
                if (diff == 1 || diff == 5) {
                    float fa = a.isDeconstructing() ? (1.0F - a.getDeconstructProgress(partialTick)) : 1.0F;
                    float fb = b.isDeconstructing() ? (1.0F - b.getDeconstructProgress(partialTick)) : 1.0F;
                    float fade = Math.min(fa, fb);
                    if (fade <= 0.02F) continue;
                    Vec3 pa = entityRenderPos(a, partialTick).add(0, 0.45, 0).subtract(cam);
                    Vec3 pb = entityRenderPos(b, partialTick).add(0, 0.45, 0).subtract(cam);
                    drawPlasmaBeamSingle(shader, pa, pb, 0.042F * (0.4F + 0.6F * fade), timeSec, 0.0F, 0.90F, 2.0F,
                            1.0F, 0.80F, 0.20F, 0.56F * fade * fade);
                }
            }
        }

        // 3e. 折线光枪折点急停期极细激光瞄准丝
        BufferBuilder aiming = null;
        for (WenJingBarrageEntity barrage : barrages) {
            if (barrage.getMode() != WenJingBarrageEntity.MODE_DOGLEG_LANCES) continue;
            for (WenJingBarrageEntity.Bullet b : barrage.getBullets()) {
                if (!b.alive || !b.lanceAiming) continue;
                Vec3 from = new Vec3(b.x, b.y, b.z).subtract(cam);
                Vec3 to = new Vec3(b.aimTargetX, b.aimTargetY, b.aimTargetZ).subtract(cam);
                if (from.distanceToSqr(to) < 1e-5) continue;
                if (aiming == null) aiming = beginBeamBatch(shader, timeSec, 0.0F, 0.96F, 1.0F);
                emitCrossedBeamPlanes(aiming, from, to, 0.026F, 1.0F, 0.22F, 0.34F, 0.72F);
            }
        }
        if (aiming != null) endBeamBatch(aiming);
    }

    private static boolean outside(FrustumIntersection clip, double x, double y, double z, float radius) {
        if (clip == null || Math.max(Math.abs(x), Math.max(Math.abs(y), Math.abs(z))) > 4096) return false;
        return !clip.testAab((float)x - radius, (float)y - radius, (float)z - radius,
                (float)x + radius, (float)y + radius, (float)z + radius);
    }

    private static void drawPlasmaBeamSingle(ShaderInstance shader, Vec3 a, Vec3 b, float halfW,
                                             float timeSec, float progress, float intensity, float mode,
                                             float r, float g, float bl, float al) {
        if (a.distanceToSqr(b) < 1e-5 || al <= 0.01F) return;
        BufferBuilder buf = beginBeamBatch(shader, timeSec, progress, intensity, mode);
        emitCrossedBeamPlanes(buf, a, b, halfW, r, g, bl, al);
        endBeamBatch(buf);
    }

    private static BufferBuilder beginBeamBatch(ShaderInstance shader, float timeSec, float progress,
                                                float intensity, float mode) {
        if (shader != null) {
            WenJingShaders.setUniform(shader, "Time", timeSec);
            WenJingShaders.setUniform(shader, "Progress", progress);
            WenJingShaders.setUniform(shader, "Intensity", intensity);
            WenJingShaders.setUniform(shader, "Mode", mode);
            RenderSystem.setShader(() -> shader);
        } else {
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        }
        return Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
    }

    private static void endBeamBatch(BufferBuilder buf) {
        MeshData mesh = buf.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
    }

    // -------------------------------------------------------------------------
    //  Pass 4: wenjing_arcane_sigil — 季沧癸级贴地高光预警框 + 全息层析扫描环 + 法阵 + 准星 + 空间裂隙
    // -------------------------------------------------------------------------

    private static void renderSigilPass(List<WenJingEntity> bosses, List<WenJingEntity> dyingConstructBosses,
                                        List<PhantomWolfEntity> wolves,
                                        Vec3 cam, Vec3 camRight, Vec3 camUp,
                                        float partialTick, long now, float timeSec) {
        setScreenBlend();
        ShaderInstance shader = WenJingShaders.arcaneSigilShader;

        for (WenJingEntity boss : bosses) {
            Vec3 bp = entityRenderPos(boss, partialTick);
            String act = boss.getActiveActionAnim();
            float shFade = SHIELD_FADE.getOrDefault(boss.getId(), 0.0F);
            float castFade = CAST_RING_FADE.getOrDefault(boss.getId(), 0.0F);

            if (shFade > 0.01F) {
                boolean transitioning = boss.isTransitioning();
                float ease = smoothstep01(0.0F, 1.0F, shFade);
                float rOrbit = (boss.getPhase() >= 3 ? 2.38F : 1.56F) * Mth.lerp(ease, 0.75F, 1.0F);
                Vec3 mid = bp.add(0, boss.getPhase() >= 3 ? 1.55D : 1.15D, 0).subtract(cam);
                drawSigilPlane(shader, mid, new Vec3(1, 0.14, 0).normalize(), new Vec3(0, 0.12, 1).normalize(),
                        rOrbit, timeSec * (transitioning ? 1.9F : 0.9F), 0.0F, transitioning ? 1.05F : 0.92F, 3.0F,
                        1.0F, 0.82F, 0.22F, (transitioning ? 0.72F : 0.52F) * ease);
                if (boss.getShieldTier() >= 2 || transitioning) {
                    drawSigilPlane(shader, bp.add(0, boss.getPhase() >= 3 ? 2.85D : 2.30D, 0).subtract(cam),
                            new Vec3(1, 0, 0), new Vec3(0, 0, 1), rOrbit * 0.72F,
                            -timeSec * (transitioning ? 2.2F : 1.4F), 0.0F, transitioning ? 1.04F : 0.96F, 0.0F,
                            1.0F, 0.82F, 0.22F, (transitioning ? 0.78F : 0.65F) * ease);
                }
            }

            BookCastFxState bookSt = BOOK_CAST_FX.get(boss.getId());
            float wb = (bookSt != null && !boss.isOverloaded())
                    ? smoothstep01(0.0F, 1.0F, bookSt.wolfBlend)
                    : 0.0F;
            boolean bookEnh = bookSt != null && bookSt.latchedStyle == WenJingEntity.CAST_STYLE_WOLF_ENHANCED;
            float bookPr = bookEnh ? 0.85F : 0.61F;
            float bookPg = bookEnh ? 0.27F : 0.30F;
            float bookPb = bookEnh ? 0.94F : 1.00F;

            if (boss.getPhase() < 3 && bookSt != null) {
                Vec3 bookPos = getLocatorWorld(boss, "loc_book_center", partialTick, bp.add(-0.45, 1.0, -0.45)).subtract(cam);
                // 常规青金法书施法阵（独立通道平滑淡入/淡出，与紫系召狼互不串闪）
                if (bookSt.cyanBookFade > 0.01F && !boss.isOverloaded()) {
                    float ease = smoothstep01(0.0F, 1.0F, bookSt.cyanBookFade);
                    drawSigilPlane(shader, bookPos, camRight, camUp, 0.72F * Mth.lerp(ease, 0.45F, 1.0F),
                            timeSec * 1.8F, 0.0F, 0.96F, 0.0F, 0.02F, 0.88F, 1.0F, 0.72F * ease);
                }
                // 召狼全周期 Mode 9 紫色风魂漩涡阵（含 0.28s 淡出尾段，零青金混入）
                if (wb > 0.01F) {
                    RenderSystem.defaultBlendFunc();
                    drawSigilPlane(shader, bookPos, camRight, camUp, 0.88F * Mth.lerp(wb, 0.42F, 1.0F),
                            bookSt.spinPhase, 0.0F, 1.08F, 9.0F, bookPr, bookPg, bookPb, 0.88F * wb);
                    setScreenBlend();
                }

                if (!boss.isOverloaded()) {
                    // 起手向心聚风环（0.36s，独立记录色阶防中断褪色）
                    if (bookSt.gatherStartNanos > 0L) {
                        float gu = (now - bookSt.gatherStartNanos) / 1.0E9F / 0.36F;
                        if (gu >= 0.0F && gu < 1.0F) {
                            boolean gEnh = bookSt.gatherStyle == WenJingEntity.CAST_STYLE_WOLF_ENHANCED;
                            drawSigilPlane(shader, bookPos, camRight, camUp, 1.18F, timeSec * 1.9F,
                                    -Mth.clamp(gu, 0.02F, 1.0F), 1.08F, 9.0F,
                                    gEnh ? 0.85F : 0.61F, gEnh ? 0.27F : 0.30F, gEnh ? 0.94F : 1.00F, 0.84F);
                        }
                    }
                    // 出狼瞬间外扩散风环（0.34s，独立记录色阶防尾帧掉色）
                    if (bookSt.releaseStartNanos > 0L) {
                        float ru = (now - bookSt.releaseStartNanos) / 1.0E9F / 0.34F;
                        if (ru >= 0.0F && ru < 1.0F) {
                            boolean rEnh = bookSt.releaseStyle == WenJingEntity.CAST_STYLE_WOLF_ENHANCED;
                            drawSigilPlane(shader, bookPos, camRight, camUp, 1.32F, timeSec * 1.8F,
                                    Mth.clamp(ru, 0.02F, 1.0F), 1.10F, 9.0F,
                                    rEnh ? 0.85F : 0.61F, rEnh ? 0.27F : 0.30F, rEnh ? 0.94F : 1.00F, 0.88F);
                        }
                    }
                }
            }

            if ("cast_barrage".equals(act) && castFade > 0.01F) {
                float ease = smoothstep01(0.0F, 1.0F, castFade);
                Double cachedGy = CAST_GROUND_Y_SMOOTH.get(boss.getId());
                double gy = cachedGy != null ? cachedGy : probeClientGroundY(bp.x, bp.y, bp.z);
                drawSigilPlane(shader, new Vec3(bp.x, gy, bp.z).subtract(cam), new Vec3(1, 0, 0), new Vec3(0, 0, 1),
                        3.4F * Mth.lerp(ease, 0.45F, 1.0F), timeSec * 1.2F, 0.0F, 0.96F, 0.0F, 0.02F, 0.88F, 1.0F, 0.78F * ease);
            }

            if (boss.getConstructState() >= WenJingEntity.CONSTRUCT_ACTIVE) {
                boolean cannonCharge = "p3_sweeping_cannon".equals(act);
                float gearTime = cannonCharge ? (-timeSec * 4.2F) : timeSec;
                Vec3 corePos = getLocatorWorld(boss, "loc_construct_core", partialTick, bp.add(0, 1.9, 0.35)).subtract(cam);
                float yawRad = Mth.rotLerp(effectivePartialTick(boss, partialTick), boss.yBodyRotO, boss.yBodyRot) * Mth.DEG_TO_RAD;
                Vec3 right = new Vec3(-Mth.cos(yawRad), 0.0D, -Mth.sin(yawRad));
                Vec3 up = new Vec3(0.0D, 1.0D, 0.0D);
                float scale = boss.isOverloaded() ? 1.45F : (cannonCharge ? 2.45F : 2.10F);
                float alpha = boss.isOverloaded() ? 0.32F : 0.72F;
                drawSigilPlane(shader, corePos, right, up, scale,
                        gearTime, 0.0F, 0.96F, 0.0F, 0.02F, 0.88F, 1.0F, alpha);

                Vec3 astroPos = getLocatorWorld(boss, "loc_astrolabe_center", partialTick, bp.add(-0.95, 1.45, -0.25)).subtract(cam);
                float astroCyanA = 0.68F * (1.0F - wb);
                if (astroCyanA > 0.01F) {
                    drawSigilPlane(shader, astroPos, camRight, camUp, Mth.lerp(castFade, 0.65F, 0.95F),
                            timeSec * (1.4F + castFade * 1.2F), 0.0F, 0.96F, 0.0F, 0.02F, 0.88F, 1.0F, astroCyanA);
                }
                if (wb > 0.01F && bookSt != null) {
                    // 三阶段强化召狼：星盘平滑交叉淡入品紫 Mode 9 风魂漩涡阵
                    RenderSystem.defaultBlendFunc();
                    drawSigilPlane(shader, astroPos, camRight, camUp, Mth.lerp(wb, 0.72F, 1.08F),
                            bookSt.spinPhase, 0.0F, 1.14F, 9.0F, bookPr, bookPg, bookPb, 0.88F * wb);
                    setScreenBlend();
                }
                if (bookSt != null && !boss.isOverloaded()) {
                    if (bookSt.gatherStartNanos > 0L) {
                        float gu = (now - bookSt.gatherStartNanos) / 1.0E9F / 0.36F;
                        if (gu >= 0.0F && gu < 1.0F) {
                            boolean gEnh = bookSt.gatherStyle == WenJingEntity.CAST_STYLE_WOLF_ENHANCED;
                            drawSigilPlane(shader, astroPos, camRight, camUp, 1.38F, timeSec * 2.0F,
                                    -Mth.clamp(gu, 0.02F, 1.0F), 1.12F, 9.0F,
                                    gEnh ? 0.85F : 0.61F, gEnh ? 0.27F : 0.30F, gEnh ? 0.94F : 1.00F, 0.86F);
                        }
                    }
                    if (bookSt.releaseStartNanos > 0L) {
                        float ru = (now - bookSt.releaseStartNanos) / 1.0E9F / 0.34F;
                        if (ru >= 0.0F && ru < 1.0F) {
                            boolean rEnh = bookSt.releaseStyle == WenJingEntity.CAST_STYLE_WOLF_ENHANCED;
                            drawSigilPlane(shader, astroPos, camRight, camUp, 1.56F, timeSec * 1.9F,
                                    Mth.clamp(ru, 0.02F, 1.0F), 1.14F, 9.0F,
                                    rEnh ? 0.85F : 0.61F, rEnh ? 0.27F : 0.30F, rEnh ? 0.94F : 1.00F, 0.90F);
                        }
                    }
                }

                if (cannonCharge && activeSweepCannon == null) {
                    Vec3 muzzle = getLocatorWorld(boss, "loc_cannon_muzzle", partialTick, bp.add(1.0, 1.8, 0)).subtract(cam);
                    Vec3 fwd = new Vec3(-Mth.sin(yawRad), boss.getSweepCannonPitch(), Mth.cos(yawRad)).normalize();
                    Vec3 ref = Math.abs(fwd.y) > 0.92D ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
                    Vec3 coilU = fwd.cross(ref).normalize();
                    Vec3 coilV = fwd.cross(coilU).normalize();
                    for (int k = 0; k < 3; k++) {
                        float rCoil = (0.65F + k * 0.35F) * Mth.lerp(castFade, 0.5F, 1.0F);
                        Vec3 cp = muzzle.add(fwd.scale(0.35D * k));
                        drawSigilPlane(shader, cp, coilU, coilV, rCoil,
                                timeSec * (3.0F + k), 0.25F, 1.00F, 2.0F, 0.02F, 0.88F, 1.0F, 0.72F * castFade);
                    }
                }
            }
        }

        for (WenJingEntity dying : dyingConstructBosses) {
            float u = Mth.clamp((dying.deathTime + partialTick) / (float) WenJingEntity.DEATH_CONSTRUCT_DISINTEGRATE_TICKS, 0.0F, 1.0F);
            float flicker = 0.5F + 0.5F * Mth.sin(timeSec * 44.0F) * Mth.cos(timeSec * 29.0F);
            float fade = (1.0F - u * u) * (0.28F + 0.72F * flicker);
            if (fade <= 0.03F) continue;
            Vec3 bp = entityRenderPos(dying, partialTick);
            Vec3 corePos = getLocatorWorld(dying, "loc_construct_core", partialTick, bp.add(0, 1.55, 0.35)).subtract(cam);
            float yawRad = Mth.rotLerp(effectivePartialTick(dying, partialTick), dying.yBodyRotO, dying.yBodyRot) * Mth.DEG_TO_RAD;
            Vec3 right = new Vec3(-Mth.cos(yawRad), 0.0D, -Mth.sin(yawRad));
            Vec3 up = new Vec3(0.0D, 1.0D, 0.0D);
            drawSigilPlane(shader, corePos, right, up, Mth.lerp(u, 1.65F, 0.35F),
                    -timeSec * 3.8F, 0.0F, 1.04F, 0.0F, 1.0F, 0.72F, 0.24F, 0.70F * fade);
        }

        for (PhantomWolfEntity wolf : wolves) {
            if (!wolf.isAlive()) continue;
            Vec3 wp = entityRenderPos(wolf, partialTick).subtract(cam);
            float holoProg = wolf.getHoloAnimProgress(partialTick);
            boolean enh = wolf.isEnhanced();
            float wr = enh ? 0.85F : 0.61F;
            float wg = enh ? 0.27F : 0.30F;
            float wb = enh ? 0.94F : 1.00F;
            // 召唤淡入期（1.20s）：实时贴脚 Mode 9 紫色风魂漩涡阵（无齿轮、零青金，先急张 0.45m->1.35m，尾段收束消散）
            if (holoProg < -0.01F) {
                float appear = Mth.clamp(1.0F + holoProg, 0.0F, 1.0F);
                float maxR = enh ? 1.52F : 1.35F;
                float expandR = Mth.lerp(smoothstep01(0.0F, 0.28F, appear), enh ? 0.50F : 0.45F, maxR);
                float shrinkT = smoothstep01(0.72F, 1.00F, appear);
                float vortexR = Mth.lerp(shrinkT, expandR, 0.78F);
                float vortexA = smoothstep01(0.0F, 0.14F, appear) * smoothstep01(1.0F, 0.70F, appear);
                RenderSystem.defaultBlendFunc();
                drawSigilPlane(shader, wp.add(0, 0.07, 0), new Vec3(1, 0, 0), new Vec3(0, 0, 1),
                        vortexR, timeSec * (enh ? 1.45F : 1.15F), 0.0F, enh ? 1.12F : 1.05F, 9.0F,
                        wr, wg, wb, 0.92F * vortexA);
                setScreenBlend();
            }
        }

        // 流光狼预备攻击态（STATE_CHARGE）平滑入/出主法印 + 盘旋/蓄力/落地切换过渡风环
        for (WolfChargeFxState st : WOLF_CHARGE_FX.values()) {
            boolean enh = st.enhanced;
            float wr = enh ? 0.85F : 0.61F;
            float wg = enh ? 0.27F : 0.30F;
            float wb = enh ? 0.94F : 1.00F;

            if (st.fade > 0.01F) {
                float ease = smoothstep01(0.0F, 1.0F, st.fade);
                float fullR = enh ? 1.22F : 1.08F;
                float sigilR;
                if (st.lastState == PhantomWolfEntity.STATE_CHARGE) {
                    // 进入预备攻击态：从脚底 0.38m 平滑撑开并带轻微蓄势外张回弹
                    float overshoot = Mth.sin(ease * Mth.PI) * 0.08F;
                    sigilR = Mth.lerp(ease, 0.38F, fullR) + overshoot;
                } else if (st.exitAnchored) {
                    // 蓄力满起跳扑咬：锚定起跳点，随冲击顺势外扩淡出
                    sigilR = Mth.lerp(1.0F - ease, fullR, fullR * 1.26F);
                } else {
                    // 退出蓄力回归盘旋态：贴脚平滑向心收束卸压
                    sigilR = Mth.lerp(ease, 0.44F, fullR);
                }
                float sigilA = 0.86F * smoothstep01(0.0F, 0.72F, st.fade);
                float sigilInt = Mth.lerp(ease, 0.96F, enh ? 1.16F : 1.10F);
                RenderSystem.defaultBlendFunc();
                drawSigilPlane(shader, st.anchorPos.subtract(cam).add(0, 0.085, 0),
                        new Vec3(1, 0, 0), new Vec3(0, 0, 1),
                        sigilR, st.spinPhase, 0.0F, sigilInt, 9.0F, wr, wg, wb, sigilA);
                setScreenBlend();
            }

            if (st.pulseType != 0) {
                float pulseDur = wolfChargePulseDuration(st.pulseType);
                float u = (now - st.pulseStartNanos) / 1.0E9F / pulseDur;
                if (u >= 0.0F && u < 1.0F) {
                    Vec3 pRel = st.pulsePos.subtract(cam).add(0, 0.095, 0);
                    float prog = Mth.clamp(u, 0.02F, 1.0F);
                    if (st.pulseType == 1) {
                        // 盘旋态 -> 预备攻击态：向心聚风环（Progress < 0）自外圈收束锁入脚底
                        drawSigilPlane(shader, pRel, new Vec3(1, 0, 0), new Vec3(0, 0, 1),
                                enh ? 1.56F : 1.40F, timeSec * 1.8F, -prog, 1.08F, 9.0F,
                                wr, wg, wb, 0.86F);
                    } else if (st.pulseType == 2) {
                        // 预备攻击态 -> 盘旋态：柔和外扩散风环，自然吹散未释放的蓄力风压
                        drawSigilPlane(shader, pRel, new Vec3(1, 0, 0), new Vec3(0, 0, 1),
                                enh ? 1.42F : 1.28F, timeSec * 1.6F, prog, 1.02F, 9.0F,
                                wr, wg, wb, 0.66F);
                    } else if (st.pulseType == 3) {
                        // 扑咬结束 -> 回归盘旋态：刹停落点轻盈紫风卸力微环
                        drawSigilPlane(shader, pRel, new Vec3(1, 0, 0), new Vec3(0, 0, 1),
                                enh ? 1.32F : 1.18F, timeSec * 1.5F, prog, 0.98F, 9.0F,
                                wr, wg, wb, 0.56F);
                    }
                }
            }
        }

        // 144fps 本地连续斩舰炮加速环（严格共享主光束 3D 俯仰与地形截断）+ 落点贴面高热接触环
        if (activeSweepCannon != null) {
            float env = activeSweepCannon.curInEnv * activeSweepCannon.curOutEnv;
            Vec3 n = activeSweepCannon.curDir;
            Vec3 ref = Math.abs(n.y) > 0.92D ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
            Vec3 uAxis = n.cross(ref).normalize();
            Vec3 vAxis = n.cross(uAxis).normalize();
            Vec3 sW = activeSweepCannon.curStart;
            Vec3 eW = activeSweepCannon.curEnd;
            drawSigilPlane(shader, sW.subtract(cam), uAxis, vAxis, 1.65F,
                    timeSec * 2.0F, 0.22F, 1.06F, 2.0F, 0.02F, 0.90F, 1.0F, 0.88F * env);
            for (int k = 0; k < 4; k++) {
                float frac = ((timeSec * 2.4F + k * 0.25F) % 1.0F);
                Vec3 rp = sW.lerp(eW, frac).subtract(cam);
                drawSigilPlane(shader, rp, uAxis, vAxis, 1.25F,
                        timeSec * 2.4F + k, 0.35F, 1.00F, 2.0F, 0.02F, 0.88F, 1.0F, 0.72F * env);
            }
            if (activeSweepCannon.curHitBlock && env > 0.04F) {
                Vec3 hn = activeSweepCannon.curHitNormal;
                Vec3 hRef = Math.abs(hn.y) > 0.92D ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
                Vec3 hu = hn.cross(hRef).normalize();
                Vec3 hv = hn.cross(hu).normalize();
                Vec3 hitCenter = activeSweepCannon.curHitPos.add(hn.scale(0.055D)).subtract(cam);
                drawSigilPlane(shader, hitCenter, hu, hv, 1.15F,
                        timeSec * 4.5F, 0.28F, 1.08F, 2.0F, 1.0F, 0.72F, 0.18F, 0.82F * env);
            }
        }

        for (TransientFx fx : TRANSIENT) {
            float t = Mth.clamp((now - fx.bornNanos) / 1.0E9F / fx.durationSec, 0.0F, 1.0F);
            float easeIO = smoothstep01(0.0F, 0.12F, t) * smoothstep01(1.0F, 0.78F, t);
            Vec3 p0 = fx.pos.subtract(cam);
            float r = ((fx.color >> 16) & 0xFF) / 255.0F;
            float g = ((fx.color >> 8) & 0xFF) / 255.0F;
            float bl = (fx.color & 0xFF) / 255.0F;

            switch (fx.kind) {
                case WENJING_TELEGRAPH -> {
                    // 1:1 对齐季沧癸地面预警渲染管线：defaultBlendFunc() + vec4(c*a, a) 形成深邃压暗玻璃底 + HDR 炽亮边轨高光
                    RenderSystem.defaultBlendFunc();
                    if (fx.extraInt == 0) {
                        float elapsedSec = (now - fx.bornNanos) / 1.0E9F;
                        float graceFade = elapsedSec > fx.durationSec
                                ? smoothstep01(0.10F, 0.04F, elapsedSec - fx.durationSec)
                                : 1.0F;
                        drawSigilPlane(shader, p0, new Vec3(1, 0, 0), new Vec3(0, 0, 1),
                                Math.max(0.8F, fx.scale), timeSec, t, 1.0F, 6.0F, r, g, bl, 0.92F * graceFade);
                    } else if (fx.extraInt == 2) {
                        float startYawDeg = (float) fx.endPos.x;
                        float sweepSpanDeg = (float) fx.endPos.y;
                        drawTelegraphSector(shader, p0, startYawDeg, sweepSpanDeg, Math.max(2.0F, fx.scale),
                                timeSec, t, 1.0F, r, g, bl, 0.90F);
                    } else {
                        float width = (float) Math.max(0.8D, fx.endPos.x);
                        float yawRad = (float) Math.toRadians(fx.endPos.y);
                        Vec3 fwd = new Vec3(-Mth.sin(yawRad), 0.0D, Mth.cos(yawRad));
                        Vec3 rgt = new Vec3(-fwd.z, 0.0D, fwd.x);
                        drawTelegraphLane(shader, p0, fwd, rgt, Math.max(2.0F, fx.scale), width, timeSec, t, 1.0F, r, g, bl, 0.92F);
                        if (fx.endPos.z > 0.5D) {
                            drawTelegraphLane(shader, p0, fwd, new Vec3(0.0D, 1.0D, 0.0D),
                                    Math.max(2.0F, fx.scale), width * 0.92F, timeSec, t, 1.0F, r, g, bl, 0.86F);
                        }
                    }
                    setScreenBlend();
                }
                case HOLO_WIREFRAME_BUILD -> {
                    // 3A 全息层析打印（Holo-Print）：底环展开 + 自下而上水平扫描激光环 + 完工定型闪环！
                    float baseScale = Mth.lerp(smoothstep01(0.0F, 0.25F, t), 0.35F, 1.05F) * fx.scale;
                    float baseAlpha = smoothstep01(0.0F, 0.15F, t) * smoothstep01(1.0F, 0.65F, t);
                    drawSigilPlane(shader, p0.add(0, -0.25, 0), new Vec3(1, 0, 0), new Vec3(0, 0, 1),
                            baseScale, timeSec * 2.2F, 0.0F, 1.00F, 0.0F, 0.04F, 0.88F, 1.0F, 0.80F * baseAlpha);
                    // 自下而上扫描层析激光环
                    float scanY = Mth.lerp(smoothstep01(0.10F, 0.85F, t), -0.25F, 1.15F);
                    float scanFade = smoothstep01(0.08F, 0.22F, t) * smoothstep01(0.95F, 0.72F, t);
                    drawSigilPlane(shader, p0.add(0, scanY, 0), new Vec3(1, 0, 0), new Vec3(0, 0, 1),
                            0.95F * fx.scale, -timeSec * 4.0F, 0.30F, 1.06F, 2.0F, 1.0F, 0.84F, 0.22F, 0.90F * scanFade);
                    // 完工定型青金微星环
                    if (t > 0.72F) {
                        float finT = (t - 0.72F) / 0.28F;
                        drawSigilPlane(shader, p0.add(0, 0.55, 0), camRight, camUp,
                                Mth.lerp(finT, 0.45F, 1.35F) * fx.scale, timeSec * 3.0F, finT, 1.05F, 2.0F, 0.04F, 0.90F, 1.0F, 0.85F * (1.0F - finT));
                    }
                }
                case HOLO_DECONSTRUCT -> {
                    // 无人机解除构筑（HOLO_WIREFRAME_BUILD 逆向镜像）：自上而下拆解扫描环 + 底环收缩 + 中心塌缩微星环
                    ClientLevel lvlD = Minecraft.getInstance().level;
                    Entity droneEnt = (fx.extraInt > 0 && lvlD != null) ? lvlD.getEntity(fx.extraInt) : null;
                    if (droneEnt != null) {
                        fx.lastTrackedPos = entityRenderPos(droneEnt, partialTick);
                    }
                    Vec3 dp = fx.lastTrackedPos.subtract(cam);
                    float baseScale = Mth.lerp(smoothstep01(0.12F, 0.95F, t), 1.05F, 0.24F) * fx.scale;
                    float baseAlpha = smoothstep01(0.0F, 0.12F, t) * smoothstep01(1.0F, 0.58F, t);
                    drawSigilPlane(shader, dp.add(0, -0.15, 0), new Vec3(1, 0, 0), new Vec3(0, 0, 1),
                            baseScale, -timeSec * 2.6F, 0.0F, 1.00F, 0.0F, 0.04F, 0.88F, 1.0F, 0.78F * baseAlpha);
                    // 自上而下逆向层析扫描拆解环
                    float scanU = smoothstep01(0.05F, 0.82F, t);
                    float scanY = Mth.lerp(scanU, 1.12F, -0.22F);
                    float scanR = Mth.lerp(scanU, 1.00F, 0.52F) * fx.scale;
                    float scanFade = smoothstep01(0.04F, 0.16F, t) * smoothstep01(0.92F, 0.66F, t);
                    drawSigilPlane(shader, dp.add(0, scanY, 0), new Vec3(1, 0, 0), new Vec3(0, 0, 1),
                            scanR, timeSec * 4.4F, 0.30F, 1.06F, 2.0F, r, g, bl, 0.92F * scanFade);
                    // 中后段向心收束闪环
                    if (t > 0.42F) {
                        float colT = (t - 0.42F) / 0.58F;
                        float colIn = smoothstep01(0.0F, 0.22F, colT);
                        float colOut = 1.0F - colT * colT;
                        drawSigilPlane(shader, dp.add(0, 0.48, 0), camRight, camUp,
                                Mth.lerp(colT, 1.15F, 0.18F) * fx.scale, -timeSec * 3.6F, Mth.lerp(colT, 0.65F, 0.08F),
                                1.05F, 2.0F, 0.08F, 0.92F, 1.0F, 0.84F * colIn * colOut);
                    }
                }
                case LIFESTEAL_SIPHON -> {
                    // 受害点内外同向向心抽离收缩环 + 文镜胸口绯金转青翠双层回血脉冲环
                    float s = Mth.clamp(fx.scale, 0.85F, 1.50F);
                    ClientLevel lvl2 = Minecraft.getInstance().level;
                    Vec3 dst = (fx.extraInt > 0 && lvl2 != null && lvl2.getEntity(fx.extraInt) != null)
                            ? entityRenderPos(lvl2.getEntity(fx.extraInt), partialTick).add(0, 1.40, 0).subtract(cam)
                            : fx.endPos.subtract(cam);
                    float inU = smoothstep01(0.0F, 0.56F, t);
                    float srcFade = smoothstep01(0.0F, 0.10F, t) * smoothstep01(0.62F, 0.28F, t);
                    if (srcFade > 0.02F) {
                        // 受害者贴近相机（第一人称被吸）时前推少量距离并收敛半径，避免贴片裁切遮屏
                        boolean nearCam = p0.lengthSqr() < 2.25D;
                        Vec3 toDst = dst.subtract(p0);
                        Vec3 srcPos = (nearCam && toDst.lengthSqr() > 0.25D)
                                ? p0.add(toDst.normalize().scale(0.35D))
                                : p0;
                        float maxSrcR = nearCam ? 0.95F : 1.40F;
                        float shrinkR = Mth.lerp(inU, maxSrcR, 0.24F) * s;
                        // 传入 0.70 -> 0.05 递减进度，避免 Mode 2 的 >0.72 淡出并保证内环与外框同向向心塌缩
                        float innerProg = Mth.lerp(inU, 0.70F, 0.05F);
                        drawSigilPlane(shader, srcPos, camRight, camUp, shrinkR,
                                -timeSec * 2.6F, innerProg, 1.06F, 2.0F, 0.98F, 0.14F, 0.34F, (nearCam ? 0.68F : 0.88F) * srcFade);
                    }
                    if (t > 0.26F) {
                        float dstT = (t - 0.26F) / 0.74F;
                        // 仅做前端平滑切入，尾段淡出交由 shader Mode 2 的 lifeFade 统一承担（不双重叠乘过早淡没）
                        float dstIn = smoothstep01(0.0F, 0.18F, dstT);
                        // 外层青翠回血扩散环
                        drawSigilPlane(shader, dst, camRight, camUp, Mth.lerp(dstT, 0.42F, 1.75F) * s,
                                timeSec * 2.4F, dstT, 1.06F, 2.0F, 0.10F, 0.96F, 0.74F, 0.90F * dstIn);
                        // 内层绯金转化吸收环
                        if (dstT < 0.78F) {
                            float coreT = dstT / 0.78F;
                            float coreIn = smoothstep01(0.0F, 0.16F, coreT);
                            drawSigilPlane(shader, dst, camRight, camUp, Mth.lerp(coreT, 0.28F, 1.15F) * s,
                                    -timeSec * 3.0F, coreT, 1.08F, 2.0F, 1.00F, 0.32F, 0.38F, 0.86F * coreIn);
                        }
                    }
                }
                case METEOR_SHOCKWAVE -> {
                    float rad = Math.max(2.0F, fx.scale);
                    if (fx.extraInt == 3) {
                        drawSigilPlane(shader, p0, new Vec3(1, 0, 0), new Vec3(0, 0, 1),
                                rad, timeSec, t, 1.04F, 1.0F, 0.02F, 0.88F, 1.0F, 0.88F);
                        drawSigilPlane(shader, p0, new Vec3(1, 0, 0), new Vec3(0, 1, 0),
                                rad * 0.94F, -timeSec * 1.15F, t, 1.02F, 1.0F, 0.06F, 0.90F, 1.0F, 0.78F);
                        drawSigilPlane(shader, p0, new Vec3(0, 0, 1), new Vec3(0, 1, 0),
                                rad * 0.94F, timeSec * 1.15F, t, 1.02F, 1.0F, 0.06F, 0.90F, 1.0F, 0.78F);
                        drawSigilPlane(shader, p0, camRight, camUp,
                                rad * 0.62F, timeSec * 1.8F, t, 1.06F, 2.0F, 1.0F, 0.82F, 0.22F, 0.84F);
                    } else if (fx.extraInt == 99) {
                        drawSigilPlane(shader, p0.add(0, 0.10, 0), new Vec3(1, 0, 0), new Vec3(0, 0, 1),
                                rad, timeSec, t, 1.02F, 10.0F, r, g, bl, 0.86F);
                    } else {
                        drawSigilPlane(shader, p0.add(0, 0.14, 0), new Vec3(1, 0, 0), new Vec3(0, 0, 1),
                                rad, timeSec, t, 1.02F, 1.0F, 0.02F, 0.88F, 1.0F, 0.90F);
                    }
                }
                case PHASE_BURST -> {
                    float rad = Math.max(2.2F, fx.scale * 2.2F);
                    drawSigilPlane(shader, p0.add(0, 0.14, 0), new Vec3(1, 0, 0), new Vec3(0, 0, 1),
                            rad, timeSec, t, 1.00F, 1.0F, r, g, bl, 0.86F);
                    drawSigilPlane(shader, p0.add(0, 0.28, 0), camRight, camUp,
                            rad * 0.58F, timeSec * 1.4F, t, 0.98F, 2.0F, 1.0F, 0.82F, 0.20F, 0.78F);
                }
                case OVERLOAD_SPARKS -> {
                    if (fx.extraInt == 1) {
                        float waveP = t < 0.25F ? (0.85F - t * 2.8F) : ((t - 0.25F) / 0.75F);
                        drawSigilPlane(shader, p0.add(0, 0.16, 0), new Vec3(1, 0, 0), new Vec3(0, 0, 1),
                                Math.max(6.5F, fx.scale * 4.5F), timeSec * 2.0F, Mth.clamp(waveP, 0.08F, 0.96F),
                                1.08F, 1.0F, 1.0F, 0.80F, 0.22F, 0.92F);
                    }
                }
                case RED_DANGER_FLASH -> {
                    drawSigilPlane(shader, p0, camRight, camUp, 1.45F * fx.scale,
                            timeSec * 2.4F, t, 1.06F, 2.0F, 1.0F, 0.14F, 0.28F, 0.92F);
                    if (fx.endPos.lengthSqr() > 1e-4) {
                        drawSigilPlane(shader, fx.endPos.subtract(cam), camRight, camUp, 1.35F,
                                timeSec * 2.0F, t, 1.04F, 4.0F, 1.0F, 0.14F, 0.28F, 0.92F);
                    }
                }
                case TACTICAL_LOCK_RETICLE -> drawSigilPlane(shader, p0, camRight, camUp, Math.max(0.85F, fx.scale * 1.45F),
                        timeSec * 2.2F, t, 1.04F, 4.0F, r, g, bl, 0.92F * easeIO);
                case WARP_RIFT -> drawSigilPlane(shader, p0, camRight, new Vec3(0, 1, 0), Math.max(1.15F, fx.scale * 1.35F),
                        timeSec, t, 1.04F, 5.0F, r, g, bl, 0.92F);
                case LANCE_REDIRECT_RING -> drawSigilPlane(shader, p0, camRight, camUp, Math.max(0.85F, fx.scale * 1.25F),
                        timeSec * 2.0F, t, 1.00F, fx.extraInt == 99 ? 10.0F : 2.0F, r, g, bl, 0.88F);
                case BOLT_HIT_SPARK -> {
                    if (fx.extraInt >= 1) {
                        float sigilMode = (fx.extraInt == 3) ? 9.0F : 2.0F;
                        float sigilProg = (fx.extraInt == 3) ? Math.max(0.02F, t) : t;
                        drawSigilPlane(shader, p0, camRight, camUp, fx.scale * 1.15F,
                                timeSec * 2.6F, sigilProg, 1.04F, sigilMode, r, g, bl, 0.90F);
                    }
                }
                case RAILGUN_BEAM -> {
                    Vec3 dir = fx.endPos.subtract(fx.pos);
                    if (dir.lengthSqr() > 1e-4) {
                        Vec3 n = dir.normalize();
                        Vec3 uA = n.cross(Math.abs(n.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
                        Vec3 vA = n.cross(uA).normalize();
                        for (int k = 1; k <= 4; k++) {
                            Vec3 rp = fx.pos.lerp(fx.endPos, k / 5.0F).subtract(cam);
                            drawSigilPlane(shader, rp, uA, vA, Math.max(0.95F, fx.scale * 1.28F),
                                    timeSec * 2.0F + k, t, 0.98F, 2.0F, 0.02F, 0.88F, 1.0F, 0.78F);
                        }
                    }
                }
                case RUNE_PILLAR_ERUPT -> {
                    // 引爆瞬间预警底阵已秒清，直接承接临爆蓄压环甩出真·二次外扩青金冲击波（0.43s 扩至 1.65x，单层由着色器收尾）
                    float waveU = Mth.clamp(t / 0.72F, 0.0F, 1.0F);
                    if (waveU < 1.0F) {
                        float waveProg = Mth.clamp(0.38F + (1.0F - (1.0F - waveU) * (1.0F - waveU)) * 0.60F, 0.38F, 0.98F);
                        drawSigilPlane(shader, p0.add(0, 0.14, 0), new Vec3(1, 0, 0), new Vec3(0, 0, 1),
                                Math.max(2.2F, fx.scale * 1.65F), timeSec * 1.8F, waveProg, 1.04F, 1.0F, 0.02F, 0.88F, 1.0F, 0.94F);
                    }
                    // 2 道随光柱急升并真正向心收束的淬金加速环（固定着色器 Progress=0.30 屏蔽内部反扩与双重衰减）
                    for (int k = 0; k < 2; k++) {
                        float ringU = Mth.clamp((t - k * 0.10F) / 0.76F, 0.0F, 1.0F);
                        if (ringU <= 0.0F || ringU >= 1.0F) continue;
                        float easeRise = 1.0F - (1.0F - ringU) * (1.0F - ringU);
                        float yOff = 0.35F + easeRise * 7.2F;
                        float ringRad = Math.max(0.75F, fx.scale * Mth.lerp(easeRise, 1.18F, 0.44F));
                        float ringAlpha = smoothstep01(0.0F, 0.14F, ringU) * smoothstep01(1.0F, 0.38F, ringU) * 0.86F;
                        drawSigilPlane(shader, p0.add(0, yOff, 0), new Vec3(1, 0, 0), new Vec3(0, 0, 1),
                                ringRad, timeSec * 2.4F + k, 0.30F, 1.00F, 2.0F, 1.0F, 0.82F, 0.20F, ringAlpha);
                    }
                }
                case BLINK_BURST -> drawSigilPlane(shader, p0.add(0, 0.14, 0), new Vec3(1, 0, 0), new Vec3(0, 0, 1),
                        1.40F, timeSec * 2.0F, t, 0.98F, 2.0F, r, g, bl, 0.80F);
                case WOLF_DASH_BURST -> drawSigilPlane(shader, p0.add(0, 0.12, 0), new Vec3(1, 0, 0), new Vec3(0, 0, 1),
                        1.35F * Math.max(0.85F, fx.scale), timeSec * 1.6F, Math.max(0.02F, t), 1.02F, 9.0F, r, g, bl, 0.82F);
                case WOLF_SUMMON_SPIRIT -> {
                    // 0.00s 出生点瞬态风压轻环（0.42s 快速张开消散，提亮召唤瞬间冲击且无 Photon 2 时兜底，不与活体贴脚漩涡重影）
                    float burstU = Mth.clamp(t / 0.36F, 0.0F, 1.0F);
                    if (burstU < 1.0F) {
                        drawSigilPlane(shader, p0.add(0, -0.14, 0), new Vec3(1, 0, 0), new Vec3(0, 0, 1),
                                1.48F * Math.max(0.90F, fx.scale), timeSec * 1.8F, Math.max(0.02F, burstU),
                                1.06F, 9.0F, r, g, bl, 0.84F);
                    }
                }
                default -> {}
            }
        }
    }

    /** 统一演算当帧斩舰炮 3D 起点、阻尼俯仰（淡出期冻结防收炮反推上抬）、地形射线截断及弧形贴面焦槽采样。 */
    private static void updateSweepCannonFrame(ClientLevel level, WenJingEntity owner, LocalSweepCannon c,
                                               float partialTick, float dt, long now) {
        float elapsedSec = (now - c.bornNanos) / 1.0E9F;
        float u = Mth.clamp(elapsedSec / c.durationSec, 0.0F, 1.0F);
        c.curInEnv = smoothstep01(0.0F, 0.08F, elapsedSec);
        c.curOutEnv = elapsedSec > c.durationSec
                ? Mth.clamp(1.0F - (elapsedSec - c.durationSec) / 0.14F, 0.0F, 1.0F)
                : 1.0F;

        if (!c.pitchLocked && elapsedSec < c.durationSec) {
            double targetPitch = Mth.clamp(owner.getSweepCannonPitch(), -0.68D, 0.68D);
            double maxStep = Math.max(0.004D, dt * 0.48D);
            double delta = Mth.clamp((targetPitch - c.smoothedPitchY) * Math.min(1.0D, dt * 10.0D), -maxStep, maxStep);
            c.smoothedPitchY = Mth.clamp(c.smoothedPitchY + delta, -0.68D, 0.68D);
        } else {
            c.pitchLocked = true;
        }

        float curYaw = c.startYawDeg + c.sweepSpanDeg * u;
        float rad = curYaw * Mth.DEG_TO_RAD;
        c.curDir = new Vec3(-Mth.sin(rad), c.smoothedPitchY, Mth.cos(rad)).normalize();
        Vec3 ownerPos = entityRenderPos(owner, partialTick);
        if (!c.pitchLocked) {
            c.curStart = getLocatorWorld(owner, "loc_cannon_muzzle", partialTick, c.fallbackOrigin);
            c.lockedStartOffset = c.curStart.subtract(ownerPos);
        } else if (c.lockedStartOffset != null) {
            c.curStart = ownerPos.add(c.lockedStartOffset);
        } else {
            c.curStart = getLocatorWorld(owner, "loc_cannon_muzzle", partialTick, c.fallbackOrigin);
        }

        Vec3 rawEnd = c.curStart.add(c.curDir.scale(c.length));
        BlockHitResult hit = level.clip(new ClipContext(
                c.curStart, rawEnd, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
        // 炮口挂点贴墙伸进方块内部时跳过自身所在方块，避免整条光束缩成 0.14 格小点并在炮口乱刷焦痕
        if (hit.getType() == HitResult.Type.BLOCK && hit.getLocation().distanceToSqr(c.curStart) < 0.30D) {
            Vec3 pushedStart = c.curStart.add(c.curDir.scale(0.65D));
            hit = level.clip(new ClipContext(
                    pushedStart, rawEnd, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
        }
        if (hit.getType() == HitResult.Type.BLOCK) {
            c.curHitBlock = true;
            c.curHitPos = hit.getLocation();
            Direction face = hit.getDirection();
            c.curHitNormal = new Vec3(face.getStepX(), face.getStepY(), face.getStepZ());
            double hitDist = Math.max(0.45D, c.curHitPos.distanceTo(c.curStart) + 0.14D);
            c.curEnd = c.curStart.add(c.curDir.scale(Math.min(c.length, hitDist)));

            if (elapsedSec <= c.durationSec) {
                Vec3 surfacePos = c.curHitPos.add(c.curHitNormal.scale(0.038D));
                if (c.lastScorchPos == null) {
                    c.lastScorchPos = surfacePos;
                    c.lastScorchNormal = c.curHitNormal;
                    c.scorchArcAccum = 0.0F;
                } else {
                    double dist = surfacePos.distanceTo(c.lastScorchPos);
                    boolean discontinuous = dist > 2.4D
                            || Math.abs(surfacePos.y - c.lastScorchPos.y) > 0.85D
                            || c.lastScorchNormal.dot(c.curHitNormal) < 0.75D;
                    if (discontinuous) {
                        c.lastScorchPos = surfacePos;
                        c.lastScorchNormal = c.curHitNormal;
                        c.scorchArcAccum = 0.0F;
                    } else if (dist >= 0.24D) {
                        float nextArc = c.scorchArcAccum + (float) dist;
                        if (SCORCH_SEGMENTS.size() >= 120) SCORCH_SEGMENTS.remove(0);
                        SCORCH_SEGMENTS.add(new ScorchSegment(
                                c.lastScorchPos, surfacePos, c.curHitNormal, c.scorchArcAccum, nextArc, now));
                        c.scorchArcAccum = nextArc;
                        c.lastScorchPos = surfacePos;
                        c.lastScorchNormal = c.curHitNormal;
                    }
                }

                if (now - c.lastSparkNanos > 35_000_000L) {
                    c.lastSparkNanos = now;
                    var rand = level.random;
                    Vec3 sparkOrigin = c.curHitPos.add(c.curHitNormal.scale(0.08D));
                    Vec3 ref = Math.abs(c.curHitNormal.y) > 0.92D ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
                    Vec3 tu = c.curHitNormal.cross(ref).normalize();
                    Vec3 tv = c.curHitNormal.cross(tu).normalize();
                    for (int k = 0; k < 2; k++) {
                        double ang = rand.nextDouble() * Math.PI * 2.0D;
                        double tangSpd = 1.4D + rand.nextDouble() * 2.4D;
                        double normSpd = 1.8D + rand.nextDouble() * 2.6D;
                        Vec3 vel = c.curHitNormal.scale(normSpd)
                                .add(tu.scale(Math.cos(ang) * tangSpd))
                                .add(tv.scale(Math.sin(ang) * tangSpd));
                        if (SCORCH_SPARKS.size() >= 96) SCORCH_SPARKS.remove(0);
                        SCORCH_SPARKS.add(new ScorchSpark(sparkOrigin, vel, now,
                                0.26F + rand.nextFloat() * 0.20F,
                                0.095F + rand.nextFloat() * 0.055F,
                                k == 0 || rand.nextBoolean()));
                    }
                }
            }
        } else {
            c.curHitBlock = false;
            c.curEnd = rawEnd;
            c.lastScorchPos = null;
            c.lastScorchNormal = null;
        }
    }

    private static void drawTelegraphSector(ShaderInstance shader, Vec3 origin, float startYawDeg, float sweepSpanDeg,
                                            float radius, float timeSec, float progress,
                                            float intensity, float r, float g, float bl, float al) {
        if (shader != null) {
            WenJingShaders.setUniform(shader, "Time", timeSec);
            WenJingShaders.setUniform(shader, "Progress", progress);
            WenJingShaders.setUniform(shader, "Intensity", intensity);
            WenJingShaders.setUniform(shader, "Mode", 8.0F);
            RenderSystem.setShader(() -> shader);
        } else {
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        }
        int segs = 22;
        float innerR = 0.85F;
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (int i = 0; i < segs; i++) {
            float u0 = i / (float) segs;
            float u1 = (i + 1) / (float) segs;
            float rad0 = (startYawDeg + sweepSpanDeg * u0) * Mth.DEG_TO_RAD;
            float rad1 = (startYawDeg + sweepSpanDeg * u1) * Mth.DEG_TO_RAD;
            Vec3 d0 = new Vec3(-Mth.sin(rad0), 0.0D, Mth.cos(rad0));
            Vec3 d1 = new Vec3(-Mth.sin(rad1), 0.0D, Mth.cos(rad1));
            emitQuadUV(buf,
                    origin.add(d0.scale(innerR)),
                    origin.add(d1.scale(innerR)),
                    origin.add(d1.scale(radius)),
                    origin.add(d0.scale(radius)),
                    u0, 0.0F, u1, 1.0F, r, g, bl, al);
        }
        MeshData mesh = buf.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
    }

    private static void drawTelegraphLane(ShaderInstance shader, Vec3 origin, Vec3 fwd, Vec3 rgt,
                                          float length, float width, float timeSec, float progress,
                                          float intensity, float r, float g, float bl, float al) {
        if (shader != null) {
            WenJingShaders.setUniform(shader, "Time", timeSec);
            WenJingShaders.setUniform(shader, "Progress", progress);
            WenJingShaders.setUniform(shader, "Intensity", intensity);
            WenJingShaders.setUniform(shader, "Mode", 7.0F);
            RenderSystem.setShader(() -> shader);
        } else {
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        }
        Vec3 hw = rgt.scale(width * 0.5F);
        Vec3 end = origin.add(fwd.scale(length));
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
        emitQuadUV(buf, origin.subtract(hw), origin.add(hw), end.add(hw), end.subtract(hw), 0, 0, 1, 1, r, g, bl, al);
        MeshData mesh = buf.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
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
        Vec3 u = uAxis.scale(radius), v = vAxis.scale(radius);
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
        emitQuadUV(buf, center.subtract(u).subtract(v), center.add(u).subtract(v), center.add(u).add(v), center.subtract(u).add(v),
                0, 0, 1, 1, r, g, bl, al);
        MeshData mesh = buf.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
    }

    // -------------------------------------------------------------------------
    //  Pass 5: wenjing_ribbon_trail — 零脱节推进丝带 / 电弧 / 3D 稳定针弹与光枪（彻底消除闪烁！）
    // -------------------------------------------------------------------------

    private static void renderRibbonPass(ClientLevel level, List<WenJingEntity> bosses,
                                         List<WenJingEntity> dyingConstructBosses,
                                         List<WenJingBarrageEntity> barrages,
                                         List<PhantomWolfEntity> wolves,
                                         Vec3 cam, float partialTick, long now, float timeSec, FrustumIntersection clip) {
        setScreenBlend();
        ShaderInstance shader = WenJingShaders.ribbonTrailShader;

        // 5a. 瞬步折跃残带（背包双推进器已统一并入 Pass 3 单层 3D 平流羽流，此处不再重复叠加）
        if (shader != null) {
            WenJingShaders.setUniform(shader, "Time", timeSec);
            WenJingShaders.setUniform(shader, "Intensity", 1.14F);
            WenJingShaders.setUniform(shader, "Mode", 0.0F);
            RenderSystem.setShader(() -> shader);
        } else {
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        }
        BufferBuilder buf0 = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
        boolean any0 = false;

        for (TransientFx fx : TRANSIENT) {
            if (fx.kind == WenJingVfxKind.BLINK_BURST && fx.endPos.lengthSqr() > 1e-4) {
                float t = Mth.clamp((now - fx.bornNanos) / 1.0E9F / fx.durationSec, 0.0F, 1.0F);
                float a = (1.0F - t) * 0.82F;
                emitCrossedBeamPlanes(buf0, fx.pos.subtract(cam), fx.endPos.subtract(cam), 0.14F * (1.0F - t * 0.5F),
                        0.02F, 0.88F, 1.0F, a);
                any0 = true;
            }
        }
        if (any0) {
            MeshData mesh = buf0.build();
            if (mesh != null) BufferUploader.drawWithShader(mesh);
        }

        // 5b. 高压电弧（钩锁电弧索 + 实时局部偏移磁浮肩电弧 + 过载缠身短路电弧）
        BufferBuilder buf1 = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
        boolean any1 = false;
        for (WenJingEntity boss : bosses) {
            Vec3 bp = entityRenderPos(boss, partialTick);
            int gid = boss.getGrappleTargetId();
            if (gid >= 0) {
                Entity tgt = level.getEntity(gid);
                if (tgt != null && tgt.isAlive()) {
                    Vec3 from = getLocatorWorld(boss, "loc_grapple_hand", partialTick, bp.add(0, 1.4, 0)).subtract(cam);
                    Vec3 to = entityRenderPos(tgt, partialTick).add(0, tgt.getBbHeight() * 0.55, 0).subtract(cam);
                    emitCrossedBeamPlanes(buf1, from, to, 0.22F, 0.02F, 0.88F, 1.0F, 0.94F);
                    any1 = true;
                }
            }
            if (boss.getConstructState() >= WenJingEntity.CONSTRUCT_ACTIVE) {
                Vec3 shR = getLocatorWorld(boss, "Right Arm", partialTick, bp.add(0.4, 1.7, 0)).subtract(cam);
                Vec3 armR = getLocatorWorld(boss, "arm_cannon_r", partialTick, bp.add(1.5, 1.8, 0)).subtract(cam);
                emitCrossedBeamPlanes(buf1, shR, armR, 0.095F, 0.02F, 0.88F, 1.0F, 0.78F);

                Vec3 shL = getLocatorWorld(boss, "Left Arm", partialTick, bp.add(-0.4, 1.7, 0)).subtract(cam);
                Vec3 armL = getLocatorWorld(boss, "arm_astrolabe_l", partialTick, bp.add(-1.5, 1.8, 0)).subtract(cam);
                emitCrossedBeamPlanes(buf1, shL, armL, 0.095F, 0.02F, 0.88F, 1.0F, 0.78F);
                any1 = true;
            }
            if (boss.isOverloaded()) {
                for (int k = 0; k < 3; k++) {
                    float phase = timeSec * 12.0F + k * 2.1F;
                    if (Mth.sin(phase) < 0.0F) continue;
                    float a0 = phase * 0.7F, a1 = a0 + 1.8F;
                    Vec3 s0 = bp.add(Mth.cos(a0) * 0.75D, 0.45D + k * 0.48D, Mth.sin(a0) * 0.75D).subtract(cam);
                    Vec3 s1 = bp.add(Mth.cos(a1) * 0.75D, 0.95D + k * 0.35D, Mth.sin(a1) * 0.75D).subtract(cam);
                    boolean gold = (k % 2 == 0);
                    emitCrossedBeamPlanes(buf1, s0, s1, 0.11F, 1.0F, gold ? 0.78F : 0.22F, gold ? 0.18F : 0.32F, 0.88F);
                    any1 = true;
                }
            }
        }
        // 5b-dying. 死亡构造体瓦解窗口（1..18t）：跟随实时下坠骨骼的磁浮肩断续拉弧 + 组件节点间短路跳弧
        for (WenJingEntity dying : dyingConstructBosses) {
            float u = Mth.clamp((dying.deathTime + partialTick) / (float) WenJingEntity.DEATH_CONSTRUCT_DISINTEGRATE_TICKS, 0.0F, 1.0F);
            float env = 1.0F - u * u;
            if (env <= 0.04F) continue;
            Vec3 bp = entityRenderPos(dying, partialTick);
            Vec3 shR = getLocatorWorld(dying, "Right Arm", partialTick, bp.add(0.4, 1.3, 0)).subtract(cam);
            Vec3 armR = getLocatorWorld(dying, "arm_cannon_r", partialTick, bp.add(1.4, 1.4, 0)).subtract(cam);
            Vec3 shL = getLocatorWorld(dying, "Left Arm", partialTick, bp.add(-0.4, 1.3, 0)).subtract(cam);
            Vec3 armL = getLocatorWorld(dying, "arm_astrolabe_l", partialTick, bp.add(-1.4, 1.4, 0)).subtract(cam);
            Vec3 core = getLocatorWorld(dying, "loc_construct_core", partialTick, bp.add(0.0, 1.5, 0.35)).subtract(cam);

            // 左右肩与失能下坠组件之间的接触不良断续电弧
            if (Mth.sin(timeSec * 38.0F) > -0.25F) {
                boolean warn = Mth.sin(timeSec * 23.0F) > 0.25F;
                emitCrossedBeamPlanes(buf1, shR, armR, 0.105F * env,
                        warn ? 1.0F : 0.06F, warn ? 0.76F : 0.88F, warn ? 0.18F : 1.0F, 0.86F * env);
                any1 = true;
            }
            if (Mth.cos(timeSec * 41.0F + 1.1F) > -0.25F) {
                boolean warn = Mth.cos(timeSec * 27.0F) > 0.25F;
                emitCrossedBeamPlanes(buf1, shL, armL, 0.105F * env,
                        warn ? 1.0F : 0.06F, warn ? 0.76F : 0.88F, warn ? 0.18F : 1.0F, 0.86F * env);
                any1 = true;
            }
            // 核心背环与双臂构造体之间跳动的故障短路电弧
            if (Mth.sin(timeSec * 31.0F + 2.0F) > 0.05F) {
                emitCrossedBeamPlanes(buf1, core, armR, 0.095F * env, 1.0F, 0.78F, 0.20F, 0.84F * env);
                any1 = true;
            }
            if (Mth.cos(timeSec * 35.0F + 0.7F) > 0.05F) {
                emitCrossedBeamPlanes(buf1, core, armL, 0.095F * env, 1.0F, 0.24F, 0.34F, 0.84F * env);
                any1 = true;
            }
        }
        if (any1) {
            if (shader != null) {
                WenJingShaders.setUniform(shader, "Time", timeSec);
                WenJingShaders.setUniform(shader, "Intensity", 1.08F);
                WenJingShaders.setUniform(shader, "Mode", 1.0F);
                RenderSystem.setShader(() -> shader);
            }
            MeshData mesh = buf1.build();
            if (mesh != null) BufferUploader.drawWithShader(mesh);
        }

        // 5c. 3D 稳定沿速度轴针弹 & 折线光枪（彻底根治屏幕投影翻转闪烁！）+ 幽灵狼刀弧残带
        if (shader != null) {
            WenJingShaders.setUniform(shader, "Time", timeSec);
            WenJingShaders.setUniform(shader, "Intensity", 1.02F);
            WenJingShaders.setUniform(shader, "Mode", 2.0F);
            RenderSystem.setShader(() -> shader);
        }
        BufferBuilder buf2 = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
        boolean any2 = false;

        for (WenJingBarrageEntity barrage : barrages) {
            for (WenJingBarrageEntity.Bullet b : barrage.getBullets()) {
                if (!b.alive) continue;
                if (b.shape != WenJingBarrageEntity.SHAPE_NEEDLE && b.shape != WenJingBarrageEntity.SHAPE_LANCE) continue;

                float ageF = b.age + partialTick;
                float env = smoothstep01(0.0F, 4.0F, ageF) * smoothstep01(b.maxAge, Math.max(4.0F, b.maxAge - 8.0F), ageF);
                if (env <= 0.02F) continue;

                double bx = Mth.lerp(partialTick, b.prevX, b.x) - cam.x;
                double by = Mth.lerp(partialTick, b.prevY, b.y) - cam.y;
                double bz = Mth.lerp(partialTick, b.prevZ, b.z) - cam.z;
                if (outside(clip, bx, by, bz, b.shape == WenJingBarrageEntity.SHAPE_LANCE ? 3.0F : 1.25F)) continue;
                Vec3 vel = new Vec3(b.vx, b.vy, b.vz);
                Vec3 dir = vel.lengthSqr() > 1e-6 ? vel.normalize() : new Vec3(0, 0, 1);
                float r = ((b.color >> 16) & 0xFF) / 255.0F;
                float g = ((b.color >> 8) & 0xFF) / 255.0F;
                float bl = (b.color & 0xFF) / 255.0F;

                if (b.shape == WenJingBarrageEntity.SHAPE_LANCE) {
                    Vec3 head = new Vec3(bx, by, bz).add(dir.scale(0.55D));
                    Vec3 tail = new Vec3(bx, by, bz).subtract(dir.scale(b.lanceRedirected ? 2.45D : 1.45D));
                    emitCrossedBeamPlanes(buf2, tail, head, (b.lanceRedirected ? 0.16F : 0.12F) * env, r, g, bl, 0.90F * env);
                } else {
                    // 秘仪针弹：稳定 3D 修长光矢，绝不因朝向镜头而翻转闪烁！
                    Vec3 head = new Vec3(bx, by, bz).add(dir.scale(0.32D));
                    Vec3 tail = new Vec3(bx, by, bz).subtract(dir.scale(0.82D));
                    emitCrossedBeamPlanes(buf2, tail, head, b.visualRadius * 0.42F * env, r, g, bl, 0.88F * env);
                }
                any2 = true;
            }
        }

        if (any2) {
            MeshData mesh = buf2.build();
            if (mesh != null) BufferUploader.drawWithShader(mesh);
        }

        // 5d. 能源虹吸连续 24 段单网格流光（Mode 3：1 股醒目绯红主脉 + 2 股慢旋缠绕丝带，零接缝、单 DrawCall）
        BufferBuilder buf3 = null;
        for (TransientFx fx : TRANSIENT) {
            if (fx.kind != WenJingVfxKind.LIFESTEAL_SIPHON) continue;
            float t = Mth.clamp((now - fx.bornNanos) / 1.0E9F / fx.durationSec, 0.0F, 1.0F);
            float headU = smoothstep01(0.0F, 0.30F, t);
            float tailU = smoothstep01(0.70F, 1.00F, t);
            if (headU - tailU <= 0.02F) continue;
            float visEnv = smoothstep01(0.0F, 0.10F, t) * smoothstep01(1.0F, 0.86F, t);
            if (visEnv <= 0.01F) continue;

            Vec3 p0 = fx.pos.subtract(cam);
            Vec3 dst = (fx.extraInt > 0 && level.getEntity(fx.extraInt) != null)
                    ? entityRenderPos(level.getEntity(fx.extraInt), partialTick).add(0, 1.40, 0).subtract(cam)
                    : fx.endPos.subtract(cam);
            Vec3 axis = dst.subtract(p0);
            double dist = axis.length();
            if (dist <= 0.25D) continue;

            if (buf3 == null) {
                buf3 = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
            }
            float s = Mth.clamp(fx.scale, 0.85F, 1.50F);
            Vec3 fwd = axis.scale(1.0D / dist);
            Vec3 ref = Math.abs(fwd.y) < 0.9D ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
            Vec3 right = fwd.cross(ref).normalize();
            Vec3 up = right.cross(fwd).normalize();
            double arcH = Math.min(1.65D, 0.45D + dist * 0.09D);
            double spiralRMax = Math.min(0.46D, 0.24D + dist * 0.025D);

            // 主脉：微弧饱满深绯红主干
            emitSiphonRibbon(buf3, p0, dst, right, up, arcH, tailU, headU,
                    0.045D, 0.65D, timeSec * 2.2D, 0.115F * s,
                    0.98F, 0.12F, 0.30F, 0.94F * visEnv);
            // 慢旋双缠绕丝带（2.8 rad/s ≈ 0.45 圈/秒，全程 ~1.05 圈，猩红 × 绯金强对比）
            emitSiphonRibbon(buf3, p0, dst, right, up, arcH, tailU, headU,
                    spiralRMax, 1.05D, timeSec * 2.8D, 0.072F * s,
                    1.00F, 0.20F, 0.36F, 0.88F * visEnv);
            emitSiphonRibbon(buf3, p0, dst, right, up, arcH, tailU, headU,
                    spiralRMax * 0.88D, 1.05D, timeSec * 2.8D + Math.PI, 0.066F * s,
                    1.00F, 0.44F, 0.22F, 0.84F * visEnv);
        }
        if (buf3 != null) {
            if (shader != null) {
                WenJingShaders.setUniform(shader, "Time", timeSec);
                WenJingShaders.setUniform(shader, "Intensity", 1.04F);
                WenJingShaders.setUniform(shader, "Mode", 3.0F);
                RenderSystem.setShader(() -> shader);
            } else {
                RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            }
            MeshData mesh = buf3.build();
            if (mesh != null) BufferUploader.drawWithShader(mesh);
        }

        // 5e. 幽灵流光狼全紫色系风灵飘带（Mode 4：召唤 3D 螺旋上升风带 + 法书/星盘迷你螺旋风带 + 常态/扑咬紫风尾迹 + 突进紫风流光，零青白硬编码）
        BufferBuilder buf4 = null;
        for (WenJingEntity boss : bosses) {
            if (boss.isOverloaded()) continue;
            BookCastFxState bookSt = BOOK_CAST_FX.get(boss.getId());
            if (bookSt == null || bookSt.wolfBlend <= 0.02F) continue;
            float wb = smoothstep01(0.0F, 1.0F, bookSt.wolfBlend);
            Vec3 bp = entityRenderPos(boss, partialTick);
            Vec3 anchorRel;
            if (boss.getPhase() < 3) {
                anchorRel = getLocatorWorld(boss, "loc_book_center", partialTick, bp.add(-0.45, 1.0, -0.45)).subtract(cam);
            } else if (boss.getConstructState() >= WenJingEntity.CONSTRUCT_ACTIVE) {
                anchorRel = getLocatorWorld(boss, "loc_astrolabe_center", partialTick, bp.add(-0.95, 1.45, -0.25)).subtract(cam);
            } else {
                continue;
            }
            if (buf4 == null) {
                buf4 = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
            }
            boolean enh = bookSt.latchedStyle == WenJingEntity.CAST_STYLE_WOLF_ENHANCED;
            float pr = enh ? 0.85F : 0.61F;
            float pg = enh ? 0.27F : 0.30F;
            float pb = enh ? 0.94F : 1.00F;
            int strands = enh ? 3 : 2;
            double rScale = Mth.lerp((double) wb, 0.62D, 1.00D);
            double rBottom = (enh ? 0.64D : 0.54D) * rScale;
            double rTop = (enh ? 0.26D : 0.22D) * rScale;
            double spinSpeed = enh ? 5.2D : 4.2D;
            float halfW = enh ? 0.068F : 0.058F;
            for (int k = 0; k < strands; k++) {
                double phase0 = timeSec * spinSpeed + k * (Math.PI * 2.0D / strands) + (boss.getId() * 0.61D);
                emitWolfWindSpiralRibbon(buf4, anchorRel, 0.0F, 1.0F,
                        rBottom, rTop, -0.34D, 0.42D, 1.25D, phase0,
                        halfW, pr, pg, pb, 0.78F * wb);
            }
        }
        for (PhantomWolfEntity wolf : wolves) {
            if (!wolf.isAlive()) continue;
            float holoProg = wolf.getHoloAnimProgress(partialTick);
            boolean enh = wolf.isEnhanced();
            float wr = enh ? 0.85F : 0.61F;
            float wg = enh ? 0.27F : 0.30F;
            float wb = enh ? 0.94F : 1.00F;

            // 召唤淡入期（0.00s ~ 1.05s）：3 条 120°（强化狼 4 条 90°）螺旋上升紫色风丝带，脚底 r=1.15m 收拢至头顶 r=0.40m
            if (holoProg < -0.01F) {
                float appear = Mth.clamp(1.0F + holoProg, 0.0F, 1.0F);
                float windProg = appear / 0.88F;
                if (windProg < 1.05F) {
                    float headU = smoothstep01(0.0F, 0.72F, windProg);
                    float tailU = smoothstep01(0.28F, 1.02F, windProg);
                    if (headU - tailU > 0.03F) {
                        if (buf4 == null) {
                            buf4 = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
                        }
                        Vec3 baseRel = entityRenderPos(wolf, partialTick).subtract(cam);
                        float envA = smoothstep01(0.0F, 0.14F, windProg) * smoothstep01(1.04F, 0.80F, windProg);
                        int strands = enh ? 4 : 3;
                        double rBottom = enh ? 1.28D : 1.15D;
                        double rTop = enh ? 0.44D : 0.40D;
                        double spinSpeed = enh ? 4.8D : 3.9D;
                        float halfW = enh ? 0.115F : 0.105F;
                        for (int k = 0; k < strands; k++) {
                            double phase0 = timeSec * spinSpeed + k * (Math.PI * 2.0D / strands) + (wolf.getId() * 0.73D);
                            emitWolfWindSpiralRibbon(buf4, baseRel, tailU, headU,
                                    rBottom, rTop, 0.06D, 1.02D, 1.35D, phase0,
                                    halfW, wr, wg, wb, 0.86F * envA);
                        }
                    }
                }
            }

            // 常态/扑咬全紫色系运动拖尾（淡入前段压隐，让视觉焦点集中在 3D 螺旋风带）
            float trailFade = holoProg < 0.0F
                    ? smoothstep01(0.45F, 0.92F, Mth.clamp(1.0F + holoProg, 0.0F, 1.0F))
                    : Mth.clamp(1.0F - holoProg, 0.0F, 1.0F);
            if (trailFade > 0.04F) {
                Deque<TrailSample> dq = WOLF_TRAILS.get(wolf.getId());
                if (dq != null && !dq.isEmpty()) {
                    if (buf4 == null) {
                        buf4 = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
                    }
                    boolean lunging = wolf.getWolfState() == PhantomWolfEntity.STATE_LUNGE;
                    float w = lunging ? 0.34F : 0.17F;
                    float a = (lunging ? 0.88F : 0.52F) * trailFade;
                    float tr = lunging ? Math.min(1.0F, wr + 0.12F) : wr;
                    float tg = lunging ? Math.min(1.0F, wg + 0.12F) : wg;
                    float tb = Math.min(1.0F, wb + 0.04F);
                    Vec3 headPos = entityRenderPos(wolf, partialTick).add(0.0D, 0.42D, 0.0D);
                    emitTrailRibbon(buf4, dq, headPos, cam, now, WOLF_TRAIL_LIFE_NS, w, tr, tg, tb, a);
                }
            }
        }
        for (TransientFx fx : TRANSIENT) {
            if (fx.kind == WenJingVfxKind.WOLF_DASH_BURST && fx.endPos.lengthSqr() > 1e-4) {
                if (buf4 == null) {
                    buf4 = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
                }
                float t = Mth.clamp((now - fx.bornNanos) / 1.0E9F / fx.durationSec, 0.0F, 1.0F);
                float a = (1.0F - t) * 0.84F;
                float r = ((fx.color >> 16) & 0xFF) / 255.0F;
                float g = ((fx.color >> 8) & 0xFF) / 255.0F;
                float bl = (fx.color & 0xFF) / 255.0F;
                emitCrossedBeamPlanes(buf4, fx.pos.subtract(cam), fx.endPos.subtract(cam), 0.15F * (1.0F - t * 0.45F),
                        r, g, bl, a);
            }
        }
        if (buf4 != null) {
            if (shader != null) {
                WenJingShaders.setUniform(shader, "Time", timeSec);
                WenJingShaders.setUniform(shader, "Intensity", 1.04F);
                WenJingShaders.setUniform(shader, "Mode", 4.0F);
                RenderSystem.setShader(() -> shader);
            } else {
                RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            }
            MeshData mesh = buf4.build();
            if (mesh != null) BufferUploader.drawWithShader(mesh);
        }
    }

    /** 发射单条 20 段面向相机的 3D 螺旋上升风带（从脚底 rBottom 旋转收拢至头顶 rTop，首尾平滑羽化）。 */
    private static void emitWolfWindSpiralRibbon(BufferBuilder buf, Vec3 baseRel, float tailU, float headU,
                                                 double rBottom, double rTop, double yBottom, double yTop,
                                                 double turns, double phase0, float halfW,
                                                 float r, float g, float b, float alpha) {
        final int segs = 20;
        Vec3[] pts = new Vec3[segs + 1];
        float[] us = new float[segs + 1];
        for (int i = 0; i <= segs; i++) {
            float frac = i / (float) segs;
            float u = Mth.lerp(frac, tailU, headU);
            us[i] = frac;
            double rad = Mth.lerp(Math.pow(u, 0.85D), rBottom, rTop);
            double y = Mth.lerp(u, yBottom, yTop);
            double ang = phase0 + u * Math.PI * 2.0D * turns;
            pts[i] = baseRel.add(Math.cos(ang) * rad, y, Math.sin(ang) * rad);
        }

        Vec3 prevL = null, prevR = null, prevSide = null;
        float prevU = 0.0F;
        float prevA = 0.0F;
        for (int i = 0; i <= segs; i++) {
            Vec3 tangent = (i == 0) ? pts[1].subtract(pts[0])
                    : (i == segs) ? pts[segs].subtract(pts[segs - 1])
                    : pts[i + 1].subtract(pts[i - 1]);
            if (tangent.lengthSqr() < 1.0E-7D) tangent = new Vec3(0.0D, 1.0D, 0.0D);
            Vec3 toCam = pts[i].scale(-1.0D);
            Vec3 side = tangent.cross(toCam);
            if (side.lengthSqr() < 1.0E-6D) {
                side = prevSide != null ? prevSide : new Vec3(0.0D, 1.0D, 0.0D);
            } else {
                side = side.normalize();
            }
            if (prevSide != null && side.dot(prevSide) < 0.0D) {
                side = side.scale(-1.0D);
            }
            prevSide = side;

            float frac = us[i];
            float tipFade = smoothstep01(0.0F, 0.16F, frac) * smoothstep01(1.0F, 0.84F, frac);
            float curA = alpha * tipFade;
            float wEnv = 0.35F + 0.75F * Mth.sin(frac * Mth.PI);
            Vec3 curL = pts[i].subtract(side.scale(halfW * wEnv));
            Vec3 curR = pts[i].add(side.scale(halfW * wEnv));
            if (prevL != null) {
                vtx(buf, prevL, prevU, 0.0F, r, g, b, prevA);
                vtx(buf, curL, frac, 0.0F, r, g, b, curA);
                vtx(buf, curR, frac, 1.0F, r, g, b, curA);
                vtx(buf, prevL, prevU, 0.0F, r, g, b, prevA);
                vtx(buf, curR, frac, 1.0F, r, g, b, curA);
                vtx(buf, prevR, prevU, 1.0F, r, g, b, prevA);
            }
            prevL = curL;
            prevR = curR;
            prevU = frac;
            prevA = curA;
        }
    }

    /** 虹吸主弧线中轴采样（相机相对坐标，自带轻微自然上拱）。 */
    private static Vec3 sampleSiphonCenter(Vec3 p0, Vec3 dst, float u, double arcHeight) {
        return p0.lerp(dst, u).add(0.0D, Math.sin(u * Math.PI) * arcHeight, 0.0D);
    }

    /** 发射 24 段连续面向相机的虹吸流光三角带（无接缝黑切 + 真实弧长 UV 防波节拉伸 + 截面法线连续对齐）。 */
    private static void emitSiphonRibbon(BufferBuilder buf, Vec3 p0, Vec3 dst, Vec3 right, Vec3 up,
                                         double arcHeight, float tailU, float headU,
                                         double maxSpiralRadius, double turns, double phase0,
                                         float halfW, float r, float g, float b, float alpha) {
        final int segs = 24;
        Vec3[] pts = new Vec3[segs + 1];
        float[] us = new float[segs + 1];
        for (int i = 0; i <= segs; i++) {
            float frac = i / (float) segs;
            float u = Mth.lerp(frac, tailU, headU);
            us[i] = u;
            double env = Math.pow(Math.max(0.0D, Math.sin(u * Math.PI)), 0.78D);
            double rad = maxSpiralRadius * env;
            double ang = phase0 + u * Math.PI * 2.0D * turns;
            pts[i] = sampleSiphonCenter(p0, dst, u, arcHeight)
                    .add(right.scale(Math.cos(ang) * rad))
                    .add(up.scale(Math.sin(ang) * rad));
        }

        Vec3 prevL = null, prevR = null, prevSide = null;
        float prevArcU = 0.0F;
        float prevA = 0.0F;
        for (int i = 0; i <= segs; i++) {
            Vec3 tangent = (i == 0) ? pts[1].subtract(pts[0])
                    : (i == segs) ? pts[segs].subtract(pts[segs - 1])
                    : pts[i + 1].subtract(pts[i - 1]);
            if (tangent.lengthSqr() < 1.0E-7D) tangent = dst.subtract(p0);
            Vec3 toCam = pts[i].scale(-1.0D);
            Vec3 side = tangent.cross(toCam);
            if (side.lengthSqr() < 1.0E-6D) {
                side = prevSide != null ? prevSide : right;
            } else {
                side = side.normalize();
            }
            if (prevSide != null && side.dot(prevSide) < 0.0D) {
                side = side.scale(-1.0D);
            }
            prevSide = side;

            float frac = i / (float) segs;
            float arcU = us[i];
            float tipFade = smoothstep01(0.0F, 0.12F, frac) * smoothstep01(1.0F, 0.88F, frac);
            float curA = alpha * tipFade;
            float wEnv = 0.42F + 0.72F * Mth.sin(arcU * Mth.PI);
            Vec3 curL = pts[i].subtract(side.scale(halfW * wEnv));
            Vec3 curR = pts[i].add(side.scale(halfW * wEnv));
            if (prevL != null) {
                vtx(buf, prevL, prevArcU, 0.0F, r, g, b, prevA);
                vtx(buf, curL, arcU, 0.0F, r, g, b, curA);
                vtx(buf, curR, arcU, 1.0F, r, g, b, curA);
                vtx(buf, prevL, prevArcU, 0.0F, r, g, b, prevA);
                vtx(buf, curR, arcU, 1.0F, r, g, b, curA);
                vtx(buf, prevR, prevArcU, 1.0F, r, g, b, prevA);
            }
            prevL = curL;
            prevR = curR;
            prevArcU = arcU;
            prevA = curA;
        }
    }

    // -------------------------------------------------------------------------
    //  几何辅助函数
    // -------------------------------------------------------------------------

    private static void setScreenBlend() {
        RenderSystem.blendFuncSeparate(
                GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_COLOR,
                GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
    }

    private static void drawBillboardQuad(BufferBuilder buf, Vec3 center, Vec3 camRight, Vec3 camUp,
                                          float rad, float spinRad, float r, float g, float b, float a) {
        drawStretchedBillboard(buf, center, camRight, camUp, rad, rad, spinRad, r, g, b, a);
    }

    private static void drawStretchedBillboard(BufferBuilder buf, Vec3 center, Vec3 camRight, Vec3 camUp,
                                               float radX, float radY, float spinRad,
                                               float r, float g, float b, float a) {
        drawBillboardQuad(buf, center.x, center.y, center.z, camRight, camUp,
                radX, radY, spinRad, r, g, b, a);
    }

    private static void drawBillboardQuad(BufferBuilder buf, double x, double y, double z, Vec3 right, Vec3 up,
                                           float rad, float spin, float r, float g, float b, float a) {
        drawBillboardQuad(buf, x, y, z, right, up, rad, rad, spin, r, g, b, a);
    }

    private static void drawBillboardQuad(BufferBuilder buf, double x, double y, double z, Vec3 right, Vec3 up,
                                           float radX, float radY, float spin, float r, float g, float b, float a) {
        float c = Mth.cos(spin), s = Mth.sin(spin);
        // scale 的参数原本先按 float 相乘，坐标运算保持 double，最后写顶点时才转 float。
        double ur = c * radX, uu = s * radX, vr = -s * radY, vu = c * radY;
        double ux = right.x * ur + up.x * uu, uy = right.y * ur + up.y * uu, uz = right.z * ur + up.z * uu;
        double vx = right.x * vr + up.x * vu, vy = right.y * vr + up.y * vu, vz = right.z * vr + up.z * vu;
        unitQuad(buf, x-ux-vx, y-uy-vy, z-uz-vz, x+ux-vx, y+uy-vy, z+uz-vz,
                x+ux+vx, y+uy+vy, z+uz+vz, x-ux+vx, y-uy+vy, z-uz+vz, r, g, b, a);
    }

    private static void unitQuad(BufferBuilder buf, double x0, double y0, double z0, double x1, double y1, double z1,
                                 double x2, double y2, double z2, double x3, double y3, double z3,
                                 float r, float g, float b, float a) {
        buf.addVertex(ID, (float)x0, (float)y0, (float)z0).setUv(0, 0).setColor(r, g, b, a);
        buf.addVertex(ID, (float)x1, (float)y1, (float)z1).setUv(1, 0).setColor(r, g, b, a);
        buf.addVertex(ID, (float)x2, (float)y2, (float)z2).setUv(1, 1).setColor(r, g, b, a);
        buf.addVertex(ID, (float)x0, (float)y0, (float)z0).setUv(0, 0).setColor(r, g, b, a);
        buf.addVertex(ID, (float)x2, (float)y2, (float)z2).setUv(1, 1).setColor(r, g, b, a);
        buf.addVertex(ID, (float)x3, (float)y3, (float)z3).setUv(0, 1).setColor(r, g, b, a);
    }

    private static void emitCrossedBeamPlanes(BufferBuilder buf, Vec3 a, Vec3 b, float halfW,
                                              float r, float g, float bl, float al) {
        Vec3 dir = b.subtract(a);
        if (dir.lengthSqr() < 1e-6) return;
        Vec3 n = dir.normalize();
        Vec3 ref = Math.abs(n.y) > 0.92D ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 u0 = n.cross(ref).normalize();
        Vec3 v0 = n.cross(u0).normalize();
        float perPlaneA = al * 0.78F;

        for (int i = 0; i < 3; i++) {
            float ang = i * (Mth.PI / 3.0F);
            double u = Mth.cos(ang) * halfW, v = Mth.sin(ang) * halfW;
            double x = u0.x * u + v0.x * v, y = u0.y * u + v0.y * v, z = u0.z * u + v0.z * v;
            unitQuad(buf, a.x-x, a.y-y, a.z-z, b.x-x, b.y-y, b.z-z,
                    b.x+x, b.y+y, b.z+z, a.x+x, a.y+y, a.z+z, r, g, bl, perPlaneA);
        }
    }

    /**
     * 背包推进器单层 3D 排气平流羽流渲染：复用 wenjing_plasma_beam Mode 3（马赫环 + 青金加力 + 头宽尾尖收束），
     * 预先剔除与实时喷口重合的零距采样点，确保每帧牢牢锚定喷口（u=0）连续延伸至尾尖（u=1），零脱节零双层分叉。
     */
    /** Public real-combat dual thruster plume advect + ribbon render for Mirage cutscene (exact 1:1 combat jetpack trail!). */
    public static void renderCustomThrusterPair(ClientLevel level, int baseKey, Vec3 thLWorld, Vec3 thRWorld,
                                                Vec3 jetDir, Vec3 backDir, float packNorm, float packAlpha,
                                                Vec3 cam, float timeSec, float dt) {
        if (level == null || packAlpha <= 0.01F) return;
        float clampedNorm = Mth.clamp(packNorm, 0.0F, 1.0F);
        float exhaustSpeed = Mth.lerp(clampedNorm, 5.8F, 9.0F);
        float halfW = Mth.lerp(clampedNorm, 0.21F, 0.34F);
        float lifeSec = Mth.lerp(clampedNorm, 0.25F, 0.40F);
        float packAfterburner = Mth.clamp(0.18F + clampedNorm * 0.82F, 0.0F, 1.0F);
        float packIntensity = Mth.lerp(clampedNorm, 1.12F, 1.26F);

        int keyL = baseKey;
        int keyR = baseKey - 1;
        if (dt > 0.0F && !Minecraft.getInstance().isPaused()) {
            advectThrusterPlume(level, keyL, thLWorld, jetDir, backDir, exhaustSpeed, halfW, lifeSec, dt);
            advectThrusterPlume(level, keyR, thRWorld, jetDir, backDir, exhaustSpeed, halfW, lifeSec, dt);
        }
        ShaderInstance shader = WenJingShaders.plasmaBeamShader;
        Deque<ThrusterPlumeSample> qL = THRUSTER_TRAILS.get(keyL);
        Deque<ThrusterPlumeSample> qR = THRUSTER_TRAILS.get(keyR);
        if (qL != null) {
            drawThrusterPlumeRibbon(shader, qL, thLWorld, halfW, cam,
                    timeSec, packAfterburner, packIntensity, 0.04F, 0.88F, 1.0F, 0.96F * packAlpha);
        }
        if (qR != null) {
            drawThrusterPlumeRibbon(shader, qR, thRWorld, halfW, cam,
                    timeSec + 0.35F, packAfterburner, packIntensity, 0.04F, 0.88F, 1.0F, 0.96F * packAlpha);
        }
    }

    /** Clears a custom Mirage thruster plume pair on cutscene reset/exit or before ignition. */
    public static void clearCustomThrusterPair(int baseKey) {
        THRUSTER_TRAILS.remove(baseKey);
        THRUSTER_TRAILS.remove(baseKey - 1);
    }

    private static void drawThrusterPlumeRibbon(ShaderInstance shader, Deque<ThrusterPlumeSample> dq,
                                                Vec3 liveHeadWorld, float liveHalfW, Vec3 cam,
                                                float timeSec, float afterburner, float intensity,
                                                float r, float g, float bl, float alpha) {
        if (dq.isEmpty()) return;
        int maxN = dq.size() + 1;

        // 1. 从实时喷口 (idx=0, u=0) 到最老尾尖 (idx=n-1, u=1) 过滤微抖重合点与瞬步断尾
        Vec3[] pts = new Vec3[maxN];
        float[] widths = new float[maxN];
        float[] lifeLeft = new float[maxN];
        double[] floorYs = new double[maxN];
        int n = 0;
        pts[n] = liveHeadWorld.subtract(cam);
        widths[n] = liveHalfW;
        lifeLeft[n] = 1.0F;
        floorYs[n] = dq.getLast().floorY;
        n++;
        var samples = dq.descendingIterator();
        while (samples.hasNext()) {
            ThrusterPlumeSample s = samples.next();
            Vec3 p = s.pos.subtract(cam);
            double d2 = p.distanceToSqr(pts[n - 1]);
            if (d2 > 12.25D) break; // 瞬步跳变立刻截断，不留悬空残片
            double minD2 = !samples.hasNext() ? 4.0E-4D : 0.002025D; // 内点最小步距 0.045 格，消除微抖切线翻转
            if (d2 < minD2) continue;
            pts[n] = p;
            widths[n] = s.halfW;
            lifeLeft[n] = 1.0F - Mth.clamp(s.ageSec / Math.max(0.01F, s.lifeSec), 0.0F, 1.0F);
            floorYs[n] = s.floorY;
            n++;
        }
        if (n < 2) return;

        // 2. 两轮中线平滑滤波（固定喷口首点与尾尖，抹平贴地拐角与复杂动作抖动，放大曲率半径）
        if (n >= 3) {
            Vec3[] bufPts = new Vec3[n];
            for (int pass = 0; pass < 2; pass++) {
                bufPts[0] = pts[0];
                bufPts[n - 1] = pts[n - 1];
                for (int i = 1; i < n - 1; i++) {
                    Vec3 sp = pts[i - 1].scale(0.22D).add(pts[i].scale(0.56D)).add(pts[i + 1].scale(0.22D));
                    if (!Double.isNaN(floorYs[i])) {
                        double minRelY = (floorYs[i] + 0.12D) - cam.y;
                        if (sp.y < minRelY) sp = new Vec3(sp.x, minRelY, sp.z);
                    }
                    bufPts[i] = sp;
                }
                System.arraycopy(bufPts, 0, pts, 0, n);
            }
        }

        // 3. 急折返截断：防止动作猛烈反向时喷口穿回旧尾流导致蝴蝶结自重叠
        Vec3 prevSegDir = null;
        for (int i = 1; i < n; i++) {
            Vec3 seg = pts[i].subtract(pts[i - 1]);
            double len2 = seg.lengthSqr();
            if (len2 < 1.0E-5D) continue;
            Vec3 segDir = seg.scale(1.0D / Math.sqrt(len2));
            if (prevSegDir != null && segDir.dot(prevSegDir) < -0.35D) {
                n = i;
                break;
            }
            prevSegDir = segDir;
        }
        if (n < 2) return;

        // 4. 沿真实弧长计算归一化 u ∈ [0, 1] 与单位角平分切线
        float[] arcDist = new float[n];
        float totalArc = 0.0F;
        for (int i = 1; i < n; i++) {
            double d = pts[i].distanceTo(pts[i - 1]);
            totalArc += (float) d;
            arcDist[i] = totalArc;
        }
        if (totalArc < 0.03F) return;

        Vec3[] tDirs = new Vec3[n];
        for (int i = 0; i < n; i++) {
            Vec3 tan;
            if (i == 0) {
                tan = pts[1].subtract(pts[0]);
            } else if (i == n - 1) {
                tan = pts[n - 1].subtract(pts[n - 2]);
            } else {
                Vec3 a = pts[i].subtract(pts[i - 1]);
                Vec3 b = pts[i + 1].subtract(pts[i]);
                double al = a.length(), bl2 = b.length();
                if (al > 1.0E-5D && bl2 > 1.0E-5D) {
                    tan = a.scale(1.0D / al).add(b.scale(1.0D / bl2));
                } else {
                    tan = pts[i + 1].subtract(pts[i - 1]);
                }
            }
            if (tan.lengthSqr() < 1.0E-6D) {
                tan = (i > 0 && tDirs[i - 1] != null) ? tDirs[i - 1] : new Vec3(0.0D, -1.0D, 0.0D);
            } else {
                tan = tan.normalize();
            }
            tDirs[i] = tan;
        }

        if (shader != null) {
            WenJingShaders.setUniform(shader, "Time", timeSec);
            WenJingShaders.setUniform(shader, "Progress", afterburner);
            WenJingShaders.setUniform(shader, "Intensity", intensity);
            WenJingShaders.setUniform(shader, "Mode", 5.0F);
            RenderSystem.setShader(() -> shader);
        } else {
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        }

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
        Vec3 prevSide = null;
        Vec3 prevL = null, prevR = null;
        float prevU = 0.0F, prevA = 0.0F;
        boolean hasPrev = false;
        boolean emitted = false;

        for (int i = 0; i < n; i++) {
            Vec3 tDir = tDirs[i];
            float u = Mth.clamp(arcDist[i] / totalArc, 0.0F, 1.0F);

            // 几何宽度随尾端真实收尖（不再保留整条宽片覆盖尾尖，根除尾端重叠方块）
            float geomTaper = (float) Math.pow(Math.max(0.0D, 1.0D - u), 0.68D);
            float geomHalfW = widths[i] * (0.10F + 0.90F * geomTaper);

            // 急弯曲率自适应限宽，防止丝带宽度大于转弯半径
            if (i > 0 && i < n - 1) {
                Vec3 sPrev = pts[i].subtract(pts[i - 1]);
                Vec3 sNext = pts[i + 1].subtract(pts[i]);
                double lenPrev = sPrev.length();
                double lenNext = sNext.length();
                if (lenPrev > 1.0E-4D && lenNext > 1.0E-4D) {
                    double cosTurn = Mth.clamp(sPrev.dot(sNext) / (lenPrev * lenNext), -1.0D, 1.0D);
                    if (cosTurn < 0.98D) {
                        double sinHalf = Math.sqrt(Math.max(0.0D, (1.0D - cosTurn) * 0.5D));
                        double approxR = Math.min(lenPrev, lenNext) / Math.max(0.05D, 2.0D * sinHalf);
                        float maxBendHalfW = (float) Math.max(geomHalfW * 0.42D, approxR * 0.85D);
                        geomHalfW = Math.min(geomHalfW, maxBendHalfW);
                    }
                }
            }

            // 平行传输稳定化的相机朝向截面：消除近视线奇点翻转与横刺细亮片
            Vec3 toCam = pts[i].scale(-1.0D);
            Vec3 viewDir = toCam.lengthSqr() > 1.0E-6D ? toCam.normalize() : new Vec3(0.0D, 1.0D, 0.0D);
            Vec3 rawSide = tDir.cross(viewDir);
            double sinView = rawSide.length();

            Vec3 transported = null;
            if (prevSide != null) {
                Vec3 proj = prevSide.subtract(tDir.scale(prevSide.dot(tDir)));
                if (proj.lengthSqr() > 1.0E-6D) {
                    transported = proj.normalize();
                }
            }

            Vec3 side;
            if (sinView > 0.08D) {
                Vec3 camSide = rawSide.scale(1.0D / sinView);
                if (transported != null) {
                    if (camSide.dot(transported) < 0.0D) {
                        camSide = camSide.scale(-1.0D);
                    }
                    double camW = smoothstep01(0.10F, 0.40F, (float) sinView) * 0.72D;
                    Vec3 blended = transported.lerp(camSide, camW);
                    side = blended.lengthSqr() > 1.0E-6D ? blended.normalize() : transported;
                } else {
                    side = camSide;
                }
            } else if (transported != null) {
                side = transported;
            } else {
                Vec3 fallback = tDir.cross(Math.abs(tDir.y) > 0.9D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D));
                if (fallback.lengthSqr() < 1.0E-6D) continue;
                side = fallback.normalize();
            }

            // 贴地段自适应略微放平，防止丝带下半截插进镜面/实心地板被深度缓冲硬切
            if (!Double.isNaN(floorYs[i])) {
                double clearance = (pts[i].y + cam.y) - floorYs[i];
                double safeClear = Math.max(0.025D, clearance - 0.025D);
                if (Math.abs(tDir.y) < 0.75D && Math.abs(side.y) * geomHalfW > safeClear) {
                    Vec3 flatSide = tDir.cross(new Vec3(0.0D, 1.0D, 0.0D));
                    if (flatSide.lengthSqr() > 1.0E-4D) {
                        flatSide = flatSide.normalize();
                        if (flatSide.dot(side) < 0.0D) flatSide = flatSide.scale(-1.0D);
                        double ratio = Mth.clamp(1.0D - safeClear / Math.max(1.0E-4D, Math.abs(side.y) * geomHalfW), 0.0D, 0.92D);
                        Vec3 tilted = side.lerp(flatSide, ratio);
                        if (tilted.lengthSqr() > 1.0E-6D) side = tilted.normalize();
                    }
                }
            }
            prevSide = side;

            Vec3 curL = pts[i].subtract(side.scale(geomHalfW));
            Vec3 curR = pts[i].add(side.scale(geomHalfW));

            // 严格防交叉斜接护栏：确保 curL / curR 绝不倒退越过 prevL / prevR，根除急弯蝴蝶结重叠
            if (hasPrev) {
                Vec3 segVec = pts[i].subtract(pts[i - 1]);
                double segLen = segVec.length();
                if (segLen > 1.0E-4D) {
                    Vec3 segDir = segVec.scale(1.0D / segLen);
                    double fwdL = curL.subtract(prevL).dot(segDir);
                    if (fwdL < 0.002D) {
                        curL = curL.add(segDir.scale(0.002D - fwdL));
                    }
                    double fwdR = curR.subtract(prevR).dot(segDir);
                    if (fwdR < 0.002D) {
                        curR = curR.add(segDir.scale(0.002D - fwdR));
                    }
                }
            }

            // 贴地底面兜底限位，彻底避免任意角度下边缘穿地硬切
            if (!Double.isNaN(floorYs[i])) {
                double minRelY = (floorYs[i] + 0.02D) - cam.y;
                if (curL.y < minRelY) curL = new Vec3(curL.x, minRelY, curL.z);
                if (curR.y < minRelY) curR = new Vec3(curR.x, minRelY, curR.z);
            }

            float tailEnv = smoothstep01(1.0F, 0.60F, u);
            float curA = alpha * Mth.clamp(0.20F + 0.80F * lifeLeft[i], 0.0F, 1.0F) * tailEnv;

            if (hasPrev && (prevA >= 0.008F || curA >= 0.008F)) {
                vtx(buf, prevL, prevU, 0.0F, r, g, bl, prevA);
                vtx(buf, curL, u, 0.0F, r, g, bl, curA);
                vtx(buf, curR, u, 1.0F, r, g, bl, curA);
                vtx(buf, prevL, prevU, 0.0F, r, g, bl, prevA);
                vtx(buf, curR, u, 1.0F, r, g, bl, curA);
                vtx(buf, prevR, prevU, 1.0F, r, g, bl, prevA);
                emitted = true;
            }
            prevL = curL;
            prevR = curR;
            prevU = u;
            prevA = curA;
            hasPrev = true;
        }
        if (emitted) {
            MeshData mesh = buf.build();
            if (mesh != null) BufferUploader.drawWithShader(mesh);
        }
    }

    /** 头部强制衔接当帧 liveHeadWorld 的零脱节弯曲丝带！ */
    private static boolean emitTrailRibbon(BufferBuilder buf, Deque<TrailSample> dq, Vec3 liveHeadWorld, Vec3 cam,
                                           long now, long lifeNs, float halfW,
                                           float r, float g, float b, float alpha) {
        if (dq.isEmpty()) return false;
        int n = dq.size() + 1;
        boolean emitted = false;
        var samples = dq.iterator();
        TrailSample next = samples.next();
        for (int i = 0; i < n - 1; i++) {
            TrailSample current = next;
            next = samples.hasNext() ? samples.next() : null;
            Vec3 w0 = current.pos;
            Vec3 w1 = next != null ? next.pos : liveHeadWorld;
            Vec3 p0 = w0.subtract(cam);
            Vec3 p1 = w1.subtract(cam);
            Vec3 seg = p1.subtract(p0);
            if (seg.lengthSqr() < 1e-6 || seg.lengthSqr() > 25.0D) continue;

            float u0 = i / (float) (n - 1);
            float u1 = (i + 1) / (float) (n - 1);
            float age0 = 1.0F - Mth.clamp((now - current.bornNanos) / (float) lifeNs, 0.0F, 1.0F);
            float age1 = next != null ? (1.0F - Mth.clamp((now - next.bornNanos) / (float) lifeNs, 0.0F, 1.0F)) : 1.0F;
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

    private static double probeClientGroundY(double x, double refY, double z) {
        ClientLevel lvl = Minecraft.getInstance().level;
        if (lvl == null) return refY - 1.70D;
        SCRATCH_POS.set(Mth.floor(x), Mth.floor(refY + 0.5D), Mth.floor(z));
        for (int i = 0; i < 16; i++) {
            BlockState st = lvl.getBlockState(SCRATCH_POS);
            if (!st.isAir() && st.blocksMotion()) {
                return SCRATCH_POS.getY() + 1.08D;
            }
            SCRATCH_POS.move(0, -1, 0);
        }
        return refY - 1.70D;
    }

    private static float smoothstep01(float e0, float e1, float x) {
        float denom = e1 - e0;
        if (Math.abs(denom) < 1e-5F) return x >= e1 ? 1.0F : 0.0F;
        float u = Mth.clamp((x - e0) / denom, 0.0F, 1.0F);
        return u * u * (3.0F - 2.0F * u);
    }

    private static void vtx(BufferBuilder buf, Vec3 p, float u, float v, float r, float g, float b, float a) {
        buf.addVertex(ID, (float) p.x, (float) p.y, (float) p.z).setUv(u, v).setColor(r, g, b, a);
    }
}
