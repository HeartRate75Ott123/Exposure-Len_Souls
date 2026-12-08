package com.plumejade.lensouls.jicanggui.entity;

import com.plumejade.lensouls.jicanggui.combat.HitboxHelper;
import com.plumejade.lensouls.jicanggui.network.VfxKind;
import com.plumejade.lensouls.jicanggui.registry.JicangguiEntities;
import com.plumejade.lensouls.jicanggui.registry.JicangguiSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiConsumer;

/**
 * 季沧癸火手弹幕 / 精准高抛陨炎迫击弹（绝对无损地形，落地生成无损灼烧火域 + Photon 2 烈焰爆裂）。
 * <p>
 * 支持三种确定性轨迹模式（双端按同一公式推演，客户端顺滑零抖动）：
 * <ul>
 *   <li>{@link #MODE_LINEAR}：常规直线 / 简易重力抛射（兼容二阶段旋风火星弹）；</li>
 *   <li>{@link #MODE_CURVED_BEZIER}：三点二次贝塞尔展翼/钳形弧线（带缓动初速，过交汇点后沿末端切线轻重力惯性飞出）；</li>
 *   <li>{@link #MODE_BALLISTIC}：可配置重力精准反解抛物线（配合地面 GLSL 预警圈实现高可读性五瓣陨炎阵）。</li>
 * </ul>
 */
public class FireProjectileEntity extends Entity {

    public static final int MODE_LINEAR = 0;
    public static final int MODE_CURVED_BEZIER = 1;
    public static final int MODE_BALLISTIC = 2;

    /** 客户端注入：火球触地/移除时收尾世界拖尾（保持实体类零 client 依赖）。 */
    @Nullable
    public static volatile BiConsumer<Integer, Vec3> clientTrailFinishHandler;

    private static final EntityDataAccessor<Boolean> DATA_MORTAR =
            SynchedEntityData.defineId(FireProjectileEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_MODE =
            SynchedEntityData.defineId(FireProjectileEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_GRAVITY =
            SynchedEntityData.defineId(FireProjectileEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_ARC_TICKS =
            SynchedEntityData.defineId(FireProjectileEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_EASE_WEIGHT =
            SynchedEntityData.defineId(FireProjectileEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Vector3f> DATA_P0 =
            SynchedEntityData.defineId(FireProjectileEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Vector3f> DATA_P1 =
            SynchedEntityData.defineId(FireProjectileEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Vector3f> DATA_P2 =
            SynchedEntityData.defineId(FireProjectileEntity.class, EntityDataSerializers.VECTOR3);

    @Nullable
    private UUID ownerUuid;
    private float damage = 8.0F;
    private float splashRadius = 1.6F;
    private float burnPoolRadius = 2.2F;
    private int burnPoolDuration = 60;
    private float burnPoolTickDamage = 3.5F;
    private boolean leavesFirePool = false;
    private int maxLife = 110;
    private int life;

    /** 绑定的落点预警区追踪信息（服务端权威） */
    private int telegraphZoneId = 0;
    @Nullable
    private Vec3 plannedLandingSpot;
    private int plannedFlightTicks = 0;
    private boolean telegraphResolved = false;

    /** 平滑渲染朝向向量（供客户端流线型火弹渲染器对齐飞行切线） */
    private Vec3 renderVelocity = new Vec3(0.0D, 0.0D, 1.0D);

    public FireProjectileEntity(EntityType<? extends FireProjectileEntity> type, Level level) {
        super(type, level);
        this.noPhysics = false;
    }

    /** 兼容旧签名：常规直线或默认重力迫击弹（供二阶段旋风火星弹等复用）。 */
    public static FireProjectileEntity create(Level level, JicangguiEntity owner, Vec3 pos, Vec3 velocity,
                                              float damage, boolean mortar, boolean leavesFirePool) {
        FireProjectileEntity proj = new FireProjectileEntity(JicangguiEntities.FIRE_PROJECTILE.get(), level);
        proj.setPos(pos);
        proj.setDeltaMovement(velocity);
        proj.renderVelocity = velocity.lengthSqr() > 1.0E-6D ? velocity : new Vec3(0.0D, 0.0D, 1.0D);
        proj.ownerUuid = owner.getUUID();
        proj.damage = damage;
        proj.splashRadius = mortar ? 2.5F : 1.55F;
        proj.leavesFirePool = leavesFirePool;
        proj.entityData.set(DATA_MORTAR, mortar);
        proj.entityData.set(DATA_MODE, mortar ? MODE_BALLISTIC : MODE_LINEAR);
        proj.entityData.set(DATA_GRAVITY, mortar ? 0.055F : 0.0F);
        return proj;
    }

    /**
     * 创建二次贝塞尔曲线火弹（用于第一段横扫展翼弧、第二段腾空钳形俯冲弧）。
     *
     * @param p0           右手挥弧出生点
     * @param p1           中间弧度控制点（决定外展幅度与拱高）
     * @param p2           目标交汇点（过此点后沿末端切线继续惯性飞行）
     * @param arcTicks     从 p0 飞抵 p2 的节拍数（越大越从容易躲）
     * @param easeWeight   速度缓动权重 [0, 0.45]：初速 (1-w) 倍均速，末速 (1+w) 倍均速
     * @param postGravity  越过 p2 后的轻重力下坠加速度
     */
    public static FireProjectileEntity createCurved(Level level, JicangguiEntity owner,
                                                    Vec3 p0, Vec3 p1, Vec3 p2,
                                                    int arcTicks, float easeWeight, float postGravity,
                                                    float damage, float splashRadius) {
        FireProjectileEntity proj = new FireProjectileEntity(JicangguiEntities.FIRE_PROJECTILE.get(), level);
        int clampedTicks = Math.max(6, arcTicks);
        float w = Mth.clamp(easeWeight, 0.0F, 0.45F);
        Vec3 initNext = evalBezier(p0, p1, p2, mapEase(1.0D / clampedTicks, w));
        Vec3 initVel = initNext.subtract(p0);

        proj.setPos(p0);
        proj.setDeltaMovement(initVel);
        proj.renderVelocity = initVel.lengthSqr() > 1.0E-6D ? initVel : p2.subtract(p0);
        proj.ownerUuid = owner.getUUID();
        proj.damage = damage;
        proj.splashRadius = splashRadius;
        proj.leavesFirePool = false;
        proj.maxLife = clampedTicks + 48;

        proj.entityData.set(DATA_MORTAR, false);
        proj.entityData.set(DATA_MODE, MODE_CURVED_BEZIER);
        proj.entityData.set(DATA_GRAVITY, postGravity);
        proj.entityData.set(DATA_ARC_TICKS, clampedTicks);
        proj.entityData.set(DATA_EASE_WEIGHT, w);
        proj.entityData.set(DATA_P0, new Vector3f((float) p0.x, (float) p0.y, (float) p0.z));
        proj.entityData.set(DATA_P1, new Vector3f((float) p1.x, (float) p1.y, (float) p1.z));
        proj.entityData.set(DATA_P2, new Vector3f((float) p2.x, (float) p2.y, (float) p2.z));
        return proj;
    }

    /**
     * 创建精准反解重力抛物线迫击陨炎（严格按起落点与飞行时长反算初速度，落地与地面预警圈严丝合缝）。
     */
    public static FireProjectileEntity createBallisticMortar(Level level, JicangguiEntity owner,
                                                             Vec3 origin, Vec3 landingSpot,
                                                             int flightTicks, float gravity,
                                                             float damage, float splashRadius,
                                                             float burnPoolRadius, int burnPoolDuration, float burnPoolTickDamage) {
        int t = Math.max(12, flightTicks);
        double vx = (landingSpot.x - origin.x) / t;
        double vz = (landingSpot.z - origin.z) / t;
        // 离散步进中每 tick 先加重力再位移：sum_{k=1..t} (vy - k*g) = t*vy - g*t*(t+1)/2
        double vy = (landingSpot.y - origin.y + 0.5D * gravity * t * (t + 1)) / t;
        Vec3 vel = new Vec3(vx, vy, vz);

        FireProjectileEntity proj = new FireProjectileEntity(JicangguiEntities.FIRE_PROJECTILE.get(), level);
        proj.setPos(origin);
        proj.setDeltaMovement(vel);
        proj.renderVelocity = vel;
        proj.ownerUuid = owner.getUUID();
        proj.damage = damage;
        proj.splashRadius = splashRadius;
        proj.burnPoolRadius = burnPoolRadius;
        proj.burnPoolDuration = burnPoolDuration;
        proj.burnPoolTickDamage = burnPoolTickDamage;
        proj.leavesFirePool = burnPoolDuration > 0;
        proj.plannedLandingSpot = landingSpot;
        proj.plannedFlightTicks = t;
        proj.maxLife = t + 45;

        proj.entityData.set(DATA_MORTAR, true);
        proj.entityData.set(DATA_MODE, MODE_BALLISTIC);
        proj.entityData.set(DATA_GRAVITY, gravity);
        proj.entityData.set(DATA_ARC_TICKS, t);
        return proj;
    }

    /** 将本火球绑定到某个落点预警区（支持同一落点绑定多颗火球）。 */
    public FireProjectileEntity bindTelegraphZone(JicangguiEntity owner, int zoneId) {
        if (zoneId > 0) {
            this.telegraphZoneId = zoneId;
            owner.bindProjectileToTelegraph(zoneId);
        }
        return this;
    }

    public boolean isMortar() {
        return this.entityData.get(DATA_MORTAR);
    }

    public int getTrajectoryMode() {
        return this.entityData.get(DATA_MODE);
    }

    public Vec3 getRenderVelocity() {
        return renderVelocity.lengthSqr() > 1.0E-6D ? renderVelocity : getDeltaMovement();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_MORTAR, false);
        builder.define(DATA_MODE, MODE_LINEAR);
        builder.define(DATA_GRAVITY, 0.0F);
        builder.define(DATA_ARC_TICKS, 24);
        builder.define(DATA_EASE_WEIGHT, 0.28F);
        builder.define(DATA_P0, new Vector3f());
        builder.define(DATA_P1, new Vector3f());
        builder.define(DATA_P2, new Vector3f());
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        // 贝塞尔与确定性抛物线在双端按同一公式演算：小误差柔和吸收，避免 1 tick 网络延迟造成的拉扯抖动
        if (level().isClientSide && getTrajectoryMode() != MODE_LINEAR) {
            double distSq = this.distanceToSqr(x, y, z);
            if (distSq > 1.44D) {
                setPos(x, y, z);
            } else if (distSq > 0.04D) {
                setPos(Mth.lerp(0.22D, getX(), x), Mth.lerp(0.22D, getY(), y), Mth.lerp(0.22D, getZ(), z));
            }
            return;
        }
        super.lerpTo(x, y, z, yRot, xRot, steps);
    }

    @Override
    public void tick() {
        super.tick();
        life++;
        if (life > maxLife) {
            discard();
            return;
        }

        int mode = getTrajectoryMode();
        Vec3 curPos = position();
        Vec3 nextPos;
        Vec3 stepVel;

        if (mode == MODE_CURVED_BEZIER && hasValidBezier()) {
            int arcTicks = Math.max(6, this.entityData.get(DATA_ARC_TICKS));
            float w = this.entityData.get(DATA_EASE_WEIGHT);
            if (life <= arcTicks) {
                Vec3 p0 = toVec3(this.entityData.get(DATA_P0));
                Vec3 p1 = toVec3(this.entityData.get(DATA_P1));
                Vec3 p2 = toVec3(this.entityData.get(DATA_P2));
                double u = mapEase(life / (double) arcTicks, w);
                nextPos = evalBezier(p0, p1, p2, u);
                stepVel = nextPos.subtract(curPos);
            } else {
                // 越过交汇点后自然继承末端切线速度，略带空气阻尼与轻重力下坠，绝不生硬急停
                float postG = this.entityData.get(DATA_GRAVITY);
                stepVel = getDeltaMovement().scale(0.985D).add(0.0D, -postG, 0.0D);
                nextPos = curPos.add(stepVel);
            }
        } else {
            float g = this.entityData.get(DATA_GRAVITY);
            if (g <= 0.0F && isMortar()) g = 0.055F;
            stepVel = getDeltaMovement().add(0.0D, -g, 0.0D);
            nextPos = curPos.add(stepVel);
        }

        setDeltaMovement(stepVel);
        if (stepVel.lengthSqr() > 1.0E-5D) {
            renderVelocity = renderVelocity.lengthSqr() > 1.0E-5D
                    ? renderVelocity.lerp(stepVel, 0.55D)
                    : stepVel;
        }

        if (!level().isClientSide) {
            JicangguiEntity owner = resolveOwner();
            HitResult hit = detectImpact(curPos, stepVel, owner);
            if (hit != null && hit.getType() != HitResult.Type.MISS) {
                onImpact(hit, owner);
                return;
            }
        } else {
            spawnFlightEmbers(curPos, stepVel);
        }

        setPos(nextPos.x, nextPos.y, nextPos.z);
    }

    @Override
    public void onRemovedFromLevel() {
        super.onRemovedFromLevel();
        if (level().isClientSide) {
            BiConsumer<Integer, Vec3> handler = clientTrailFinishHandler;
            if (handler != null) {
                Vec3 start = position().add(0.0D, 0.26D, 0.0D);
                Vec3 vel = getRenderVelocity();
                Vec3 impactPos = start;
                double speed = vel.length();
                if (speed > 1.0E-4D) {
                    // 沿末速度向前补做短距方块射线，将悬空 1~2 格的最后采样无缝延伸钉入地面落点
                    double probeLen = Math.max(2.0D, speed * 2.6D);
                    Vec3 end = start.add(vel.scale(probeLen / speed));
                    BlockHitResult hit = level().clip(new ClipContext(
                            start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
                    impactPos = hit.getType() != HitResult.Type.MISS
                            ? hit.getLocation()
                            : start.add(vel.scale(0.55D));
                }
                handler.accept(getId(), impactPos);
            }
            return;
        }
        if (!telegraphResolved && telegraphZoneId > 0) {
            notifyTelegraphResolved(resolveOwner(), false);
        }
    }

    /**
     * 以火球视觉中心 (y + 0.26) 进行方块射线 + 球体扫掠实体碰撞检测：
     * 确保玩家在空中跳跃、滞空或贴近弹道时稳定产生空中命中判定，且不穿墙命中。
     */
    @Nullable
    private HitResult detectImpact(Vec3 curPos, Vec3 stepVel, @Nullable JicangguiEntity owner) {
        Vec3 start = curPos.add(0.0D, 0.26D, 0.0D);
        Vec3 end = start.add(stepVel);
        BlockHitResult blockHit = level().clip(new ClipContext(
                start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        Vec3 entityEnd = blockHit.getType() != HitResult.Type.MISS ? blockHit.getLocation() : end;

        double hitRadius = isMortar() ? 0.70D : 0.48D;
        AABB sweepBox = new AABB(
                Math.min(start.x, entityEnd.x), Math.min(start.y, entityEnd.y), Math.min(start.z, entityEnd.z),
                Math.max(start.x, entityEnd.x), Math.max(start.y, entityEnd.y), Math.max(start.z, entityEnd.z)
        ).inflate(hitRadius + 0.75D);

        LivingEntity closest = null;
        Vec3 closestHitPos = null;
        double closestDistSq = Double.MAX_VALUE;

        for (LivingEntity candidate : level().getEntitiesOfClass(LivingEntity.class, sweepBox,
                e -> owner == null || HitboxHelper.isValidTarget(owner, e))) {
            AABB expanded = candidate.getBoundingBox().inflate(hitRadius);
            Vec3 hitPos;
            if (expanded.contains(start)) {
                hitPos = start;
            } else {
                Optional<Vec3> clipped = expanded.clip(start, entityEnd);
                if (clipped.isEmpty()) continue;
                hitPos = clipped.get();
            }
            double dSq = start.distanceToSqr(hitPos);
            if (dSq < closestDistSq) {
                closestDistSq = dSq;
                closest = candidate;
                closestHitPos = hitPos;
            }
        }

        if (closest != null) {
            return new EntityHitResult(closest, closestHitPos);
        }
        return blockHit.getType() != HitResult.Type.MISS ? blockHit : null;
    }

    private void spawnFlightEmbers(Vec3 pos, Vec3 vel) {
        int interval = isMortar() ? 2 : 3;
        if (life % interval != 0) return;
        var rand = level().random;
        double jitter = isMortar() ? 0.16D : 0.09D;
        double ox = (rand.nextDouble() - 0.5D) * jitter;
        double oy = (rand.nextDouble() - 0.5D) * jitter + 0.24D;
        double oz = (rand.nextDouble() - 0.5D) * jitter;
        level().addParticle(
                isMortar() ? ParticleTypes.FLAME : ParticleTypes.SMALL_FLAME,
                pos.x + ox, pos.y + oy, pos.z + oz,
                -vel.x * 0.14D + (rand.nextDouble() - 0.5D) * 0.02D,
                -vel.y * 0.10D + 0.015D,
                -vel.z * 0.14D + (rand.nextDouble() - 0.5D) * 0.02D
        );
    }

    private boolean hasValidBezier() {
        Vector3f p0 = this.entityData.get(DATA_P0);
        Vector3f p2 = this.entityData.get(DATA_P2);
        return p0.distanceSquared(p2) > 1.0E-4F;
    }

    private static Vec3 toVec3(Vector3f v) {
        return new Vec3(v.x, v.y, v.z);
    }

    /** 平滑加速映射 u(s) = (1-w)s + w*s^2：出弹顺畅不卡顿，中后段从容提速。 */
    private static double mapEase(double s, float w) {
        double cs = Mth.clamp(s, 0.0D, 1.0D);
        return (1.0D - w) * cs + w * cs * cs;
    }

    private static Vec3 evalBezier(Vec3 p0, Vec3 p1, Vec3 p2, double u) {
        double inv = 1.0D - u;
        double a = inv * inv;
        double b = 2.0D * inv * u;
        double c = u * u;
        return new Vec3(
                a * p0.x + b * p1.x + c * p2.x,
                a * p0.y + b * p1.y + c * p2.y,
                a * p0.z + b * p1.z + c * p2.z
        );
    }

    private void onImpact(HitResult hit, @Nullable JicangguiEntity owner) {
        Vec3 loc = hit.getLocation();
        LivingEntity directTarget = (hit instanceof EntityHitResult ehr && ehr.getEntity() instanceof LivingEntity le)
                ? le : null;

        boolean earlyHit = directTarget != null
                || (plannedLandingSpot != null
                && life < Math.max(1, plannedFlightTicks - 2)
                && loc.distanceToSqr(plannedLandingSpot) > 2.25D);
        notifyTelegraphResolved(owner, earlyHit);

        if (directTarget != null && owner != null) {
            HitboxHelper.applyHit(owner, directTarget, damage, 0.42D, 0.18D, HitboxHelper.ElementTag.FIRE, false);
        }
        if (owner != null) {
            applySplashExcluding(owner, loc, directTarget);
            owner.broadcastVfx(VfxKind.FIRE_MORTAR_BURST, loc, 0.0F, 0.0F, isMortar() ? 1.45F : 0.92F, 0xFFFF6818, 20);
            if (leavesFirePool) {
                double surfY = owner.findSurfaceY(loc.x, loc.y, loc.z);
                // 若在距地面较近处爆裂则将火域贴合地面；若在极高空被拦截则不生成悬空火域
                if (Math.abs(loc.y - surfY) <= 3.5D) {
                    Vec3 poolPos = new Vec3(loc.x, surfY, loc.z);
                    DelayedHazardEntity pool = DelayedHazardEntity.createBurnPool(
                            level(), owner, poolPos, burnPoolRadius, burnPoolDuration, burnPoolTickDamage);
                    level().addFreshEntity(pool);
                }
            }
        }
        level().playSound(null, loc.x, loc.y, loc.z, JicangguiSounds.SLAM.get(), SoundSource.HOSTILE,
                isMortar() ? 1.15F : 0.85F, isMortar() ? 1.25F : 1.45F);
        discard();
    }

    /** 围绕爆点（含空中爆点）结算范围溅射，跳过已被直击的目标避免重复击退。 */
    private void applySplashExcluding(JicangguiEntity owner, Vec3 center, @Nullable LivingEntity directTarget) {
        double r = splashRadius;
        AABB search = new AABB(
                center.x - r - 1.2D, center.y - 2.2D, center.z - r - 1.2D,
                center.x + r + 1.2D, center.y + 2.4D, center.z + r + 1.2D
        );
        for (LivingEntity target : level().getEntitiesOfClass(LivingEntity.class, search)) {
            if (target == directTarget || !HitboxHelper.isValidTarget(owner, target)) continue;
            double minY = target.getY();
            double maxY = minY + target.getBbHeight();
            if (maxY < center.y - 1.8D || minY > center.y + 2.0D) continue;
            double horizDist = Math.hypot(target.getX() - center.x, target.getZ() - center.z);
            if (horizDist - target.getBbWidth() * 0.4D <= r) {
                HitboxHelper.applyHit(owner, target, damage * 0.72F, 0.38D, 0.16D, HitboxHelper.ElementTag.FIRE, false);
            }
        }
    }

    private void notifyTelegraphResolved(@Nullable JicangguiEntity owner, boolean earlyHit) {
        if (telegraphResolved) return;
        telegraphResolved = true;
        if (telegraphZoneId > 0 && owner != null) {
            owner.onTelegraphProjectileResolved(telegraphZoneId, earlyHit);
        }
    }

    @Nullable
    private JicangguiEntity resolveOwner() {
        if (ownerUuid == null || !(level() instanceof ServerLevel sl)) return null;
        return sl.getEntity(ownerUuid) instanceof JicangguiEntity j ? j : null;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        life = tag.getInt("Life");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("Life", life);
    }
}
