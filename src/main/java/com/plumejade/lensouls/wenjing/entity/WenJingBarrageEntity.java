package com.plumejade.lensouls.wenjing.entity;

import com.plumejade.lensouls.wenjing.network.WenJingVfxKind;
import com.plumejade.lensouls.wenjing.registry.WenJingEntities;
import com.plumejade.lensouls.wenjing.registry.WenJingSounds;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 3A 级单控制器数学驱动弹幕实体（100% 真实发射源 + 3D 伞状/瀑布倾泻 + 触地折平滑行 + 专属节拍/分裂/擦弹音效）：
 * <ol>
 *   <li>{@link #MODE_DUAL_HELIX_PETAL}：秘仪万花筒 · 3D 伞状花瓣穹顶（高空斜倾防跳劈 + 触地折平滑行覆盖地面 + 定时共鸣分裂）</li>
 *   <li>{@link #MODE_DOGLEG_LANCES}：相位折跃 · 八方锁链光枪（半圆光翼波浪出击 → 折点急停菱环 + 瞄准丝 → 真实速度预判穿刺）</li>
 *   <li>{@link #MODE_SINUSOIDAL_CURTAIN}：星轨律动 · 3D 瀑布弧光幕墙（实时追踪目标 3D 高度斜切压下 + 触地折平滑行）</li>
 * </ol>
 */
public class WenJingBarrageEntity extends Entity {

    public static final int MODE_DUAL_HELIX_PETAL = 0;
    public static final int MODE_DOGLEG_LANCES = 1;
    public static final int MODE_SINUSOIDAL_CURTAIN = 2;

    public static final int SHAPE_NEEDLE = 0;
    public static final int SHAPE_RING_ORB = 1;
    public static final int SHAPE_PETAL = 2;
    public static final int SHAPE_LANCE = 3;

    private static final EntityDataAccessor<Integer> DATA_MODE =
            SynchedEntityData.defineId(WenJingBarrageEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_EMIT_DURATION =
            SynchedEntityData.defineId(WenJingBarrageEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_AIM_YAW =
            SynchedEntityData.defineId(WenJingBarrageEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_FLOOR_Y =
            SynchedEntityData.defineId(WenJingBarrageEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_TARGET_ID =
            SynchedEntityData.defineId(WenJingBarrageEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_OWNER_ID =
            SynchedEntityData.defineId(WenJingBarrageEntity.class, EntityDataSerializers.INT);

    public static final class Bullet {
        public double x, y, z;
        public double vx, vy, vz;
        public double originX, originY, originZ;
        public double fwdX, fwdY, fwdZ, rgtX, rgtZ;
        public double floorY;
        public float phaseOffset;
        public int age;
        public int maxAge;
        public int color;
        public float visualRadius;
        public int shape = SHAPE_PETAL;
        public boolean alive = true;
        public boolean breathingSpeed = false;
        public boolean canSplit = false;
        public boolean hasSplit = false;
        public boolean homingNeedle = false;
        public boolean grazed = false;
        public int lanceDelay;
        public int lanceSide;
        public boolean lanceRedirected;
        public boolean lanceAiming;
        public double aimTargetX, aimTargetY, aimTargetZ;
        public double prevX, prevY, prevZ;
    }

    // 与原公式逐龄对应，只有青色花瓣使用，正常寿命 96 刻。
    private static final double[] BREATHING = new double[97];
    static {
        for (int i = 0; i < BREATHING.length; i++) BREATHING[i] = 0.72D + 0.40D * Math.cos(i * 0.14D);
    }

    private final List<Bullet> bullets = new ArrayList<>(320);

    @Nullable
    private UUID ownerUuid;
    public UUID mirageOwnerId() { return ownerUuid; }
    private float damage = 5.5F;
    private boolean emitterStopped = false;
    private int localAge = 0;
    private int lastGrazeSoundTick = -20;

    public WenJingBarrageEntity(EntityType<? extends WenJingBarrageEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.noCulling = true;
    }

    public static WenJingBarrageEntity spawn(ServerLevel level, WenJingEntity owner, @Nullable LivingEntity target,
                                             Vec3 pos, int mode, int emitDurationTicks, float aimYawDeg, float damage) {
        WenJingBarrageEntity e = new WenJingBarrageEntity(WenJingEntities.BARRAGE.get(), level);
        e.setPos(pos);
        e.ownerUuid = owner.getUUID();
        e.damage = damage;
        double refFloor;
        if (target != null) {
            double airGap = WenJingEntity.probeAirGap(level, target.getX(), target.getY(), target.getZ());
            boolean aerial = owner.isAerialChaseMode() || airGap > 2.2D;
            refFloor = aerial ? target.getY() : WenJingEntity.probeGroundY(level, target.getX(), target.getY(), target.getZ());
        } else {
            refFloor = WenJingEntity.probeGroundY(level, pos.x, pos.y, pos.z);
        }
        e.entityData.set(DATA_MODE, mode);
        e.entityData.set(DATA_EMIT_DURATION, emitDurationTicks);
        e.entityData.set(DATA_AIM_YAW, aimYawDeg);
        e.entityData.set(DATA_FLOOR_Y, (float) refFloor);
        e.entityData.set(DATA_OWNER_ID, owner.getId());
        e.entityData.set(DATA_TARGET_ID, target != null ? target.getId() : -1);
        level.addFreshEntity(e);
        return e;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_MODE, MODE_DUAL_HELIX_PETAL);
        builder.define(DATA_EMIT_DURATION, 120);
        builder.define(DATA_AIM_YAW, 0.0F);
        builder.define(DATA_FLOOR_Y, 0.0F);
        builder.define(DATA_TARGET_ID, -1);
        builder.define(DATA_OWNER_ID, -1);
    }

    public int getMode() { return entityData.get(DATA_MODE); }
    public List<Bullet> getBullets() { return bullets; }

    public void clearBulletsInRadius(Vec3 center, double radius) {
        double r2 = radius * radius;
        int before = bullets.size();
        bullets.removeIf(b -> {
            double dx = b.x - center.x, dy = b.y - center.y, dz = b.z - center.z;
            if (!(dx * dx + dy * dy + dz * dz <= r2)) return false;
            b.alive = false;
            return true;
        });
        int cleared = before - bullets.size();
        if (cleared > 0 && level() instanceof ServerLevel sl) {
            WenJingEntity.broadcastVfx(sl, WenJingVfxKind.PHASE_BURST, center, Vec3.ZERO,
                    (float) Math.min(4.2D, radius * 0.48D), 0xFFD426, 12, 0);
        }
    }

    public void interruptAndClear() {
        if (!level().isClientSide && level() instanceof ServerLevel sl && !bullets.isEmpty()) {
            int step = Math.max(1, bullets.size() / 14);
            for (int i = 0; i < bullets.size(); i += step) {
                Bullet b = bullets.get(i);
                if (!b.alive) continue;
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.GRAZE_SPARK,
                        new Vec3(b.x, b.y, b.z), Vec3.ZERO, 0.85F, 0xFFD426, 9, 0);
            }
        }
        this.emitterStopped = true;
        this.bullets.clear();
        discard();
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(48.0D);
    }

    @Override
    public void tick() {
        super.tick();
        localAge++;
        int mode = getMode();
        int emitDur = entityData.get(DATA_EMIT_DURATION);
        LivingEntity target = resolveTarget();
        LivingEntity owner = resolveOwner();
        boolean isServer = !level().isClientSide;

        // 秘仪万花筒（双螺旋花瓣雨）持续发射期实时紧跟 Boss 3D 位置，避免高空升降追击时弹幕源留在原地空中喷射
        if (mode == MODE_DUAL_HELIX_PETAL && !emitterStopped && localAge <= emitDur
                && owner != null && owner.isAlive()) {
            setPos(owner.getX(), owner.getY(), owner.getZ());
        }

        if (isServer && !emitterStopped && localAge <= emitDur && localAge % 4 == 2
                && target != null && target.isAlive() && level() instanceof ServerLevel sl) {
            double airGap = WenJingEntity.probeAirGap(sl, target.getX(), target.getY(), target.getZ());
            boolean aerial = (owner instanceof WenJingEntity wj && wj.isAerialChaseMode()) || airGap > 2.2D;
            double desiredFloor = aerial ? target.getY() : WenJingEntity.probeGroundY(sl, target.getX(), target.getY(), target.getZ());
            double curFloor = entityData.get(DATA_FLOOR_Y);
            entityData.set(DATA_FLOOR_Y, (float) Mth.lerp(0.35D, curFloor, desiredFloor));
        }

        if (!emitterStopped && localAge <= emitDur) {
            if (mode == MODE_DUAL_HELIX_PETAL) {
                if (localAge == 1 || localAge % 4 == 0) {
                    emitKaleidoscopeWave(localAge, isServer);
                }
                if (isServer) {
                    tickBarrageVolleyAudio(localAge, false);
                }
            } else if (mode == MODE_DOGLEG_LANCES) {
                if (localAge == 1) {
                    initDoglegLances();
                }
            } else if (mode == MODE_SINUSOIDAL_CURTAIN) {
                if (localAge == 1 || localAge % 3 == 0) {
                    emitStarTrackCurtainWave(localAge, target, isServer);
                }
                if (isServer) {
                    tickBarrageVolleyAudio(localAge, true);
                }
            }
        }

        // 仅作排除测试。少量弹幕直接走原查询，避免反而扫描更大区域。
        PlayerWindow window = isServer && bullets.size() >= 16 ? playerWindow() : null;
        boolean anyAlive = false;
        List<Bullet> splitSpawns = null;

        for (int i = bullets.size() - 1; i >= 0; i--) {
            Bullet b = bullets.get(i);
            if (!b.alive) {
                bullets.remove(i);
                continue;
            }
            b.prevX = b.x;
            b.prevY = b.y;
            b.prevZ = b.z;
            b.age++;
            if (b.age > b.maxAge) {
                b.alive = false;
                bullets.remove(i);
                continue;
            }

            if (mode == MODE_DUAL_HELIX_PETAL) {
                double spdMul = !b.breathingSpeed ? 1.0D : b.age < BREATHING.length
                        ? BREATHING[b.age] : 0.72D + 0.40D * Math.cos(b.age * 0.14D);
                if (b.canSplit && !b.hasSplit) {
                    if (b.age >= 26 && b.age < 33) {
                        spdMul = 0.12D;
                    } else if (b.age == 33) {
                        b.hasSplit = true;
                        if (splitSpawns == null) splitSpawns = new ArrayList<>(16);
                        double baseA = Math.atan2(b.vz, b.vx) + Math.PI * 0.25D;
                        for (int k = 0; k < 4; k++) {
                            double a = baseA + k * (Math.PI * 0.5D);
                            Bullet nb = new Bullet();
                            nb.x = nb.prevX = b.x;
                            nb.y = nb.prevY = b.y;
                            nb.z = nb.prevZ = b.z;
                            nb.vx = Math.cos(a) * 0.46D;
                            // 按当前空层双向斜切扩散，触达目标平面折平滑行，完美兼顾空中与地面！
                            double splitDelta = (b.floorY + 0.95D) - b.y;
                            nb.vy = Math.abs(splitDelta) > 0.45D ? Mth.clamp(splitDelta / 12.0D, -0.14D, 0.14D) : 0.0D;
                            nb.vz = Math.sin(a) * 0.46D;
                            nb.floorY = b.floorY;
                            nb.maxAge = 64;
                            nb.color = 0x00DCFF;
                            nb.visualRadius = 0.24F;
                            nb.shape = SHAPE_NEEDLE;
                            nb.homingNeedle = true;
                            splitSpawns.add(nb);
                        }
                        if (isServer && level() instanceof ServerLevel sl) {
                            WenJingEntity.broadcastVfx(sl, WenJingVfxKind.LANCE_REDIRECT_RING,
                                    new Vec3(b.x, b.y, b.z), Vec3.ZERO, 0.72F, 0xFFD426, 7, 0);
                            WenJingEntity.broadcastSound(sl, new Vec3(b.x, b.y, b.z),
                                    WenJingSounds.BARRAGE_SPLIT_BLOOM.getId().getPath(), 1.05F, 0.90F);
                        }
                    }
                }
                // 分裂光针二段追击：散开 7t 后瞬间齐锁转向玩家并高速突刺！
                if (b.homingNeedle && b.age == 7 && target != null && target.isAlive()) {
                    Vec3 aim = target.position().add(0.0D, target.getBbHeight() * 0.55D, 0.0D).subtract(b.x, b.y, b.z);
                    if (aim.lengthSqr() > 0.25D) {
                        Vec3 n = aim.normalize();
                        b.vx = n.x * 0.74D;
                        b.vy = n.y * 0.74D;
                        b.vz = n.z * 0.74D;
                    }
                }
                b.x += b.vx * spdMul;
                b.y += b.vy * spdMul;
                b.z += b.vz * spdMul;
                // 3D 伞状立体倾泻触达目标腰部平面（floorY + 0.92）自动双向折平滑行；已转向的二段追踪光针不受折平限制！
                if (!(b.homingNeedle && b.age >= 7)) {
                    double targetPlane = b.floorY + 0.92D;
                    if ((b.vy < 0.0D && b.y <= targetPlane) || (b.vy > 0.0D && b.y >= targetPlane)) {
                        b.y = targetPlane;
                        b.vy = 0.0D;
                    }
                }
            } else if (mode == MODE_SINUSOIDAL_CURTAIN) {
                double tau = b.age;
                double vf = 0.48D;
                double amp = (b.shape == SHAPE_NEEDLE) ? 2.10D : 1.75D;
                double omega = 0.20D;
                double lateral = amp * Math.sin(omega * tau + b.phaseOffset);
                double vertWave = (b.shape == SHAPE_PETAL) ? (0.32D * Math.cos(omega * tau + b.phaseOffset)) : 0.0D;
                b.x = b.originX + b.fwdX * (vf * tau) + b.rgtX * lateral;
                // 实时追踪目标高度的 3D 瀑布斜切：向下倾泻触平面折平滑行，向上仰切高空目标不硬锁旧平面！
                double rawY = b.originY + b.fwdY * (vf * tau) + vertWave;
                double minPlane = b.floorY + (b.shape == SHAPE_PETAL ? 1.45D : 0.85D);
                b.y = (b.fwdY >= 0.0D) ? rawY : Math.max(minPlane, rawY);
                b.z = b.originZ + b.fwdZ * (vf * tau) + b.rgtZ * lateral;
                b.vx = b.x - b.prevX;
                b.vy = b.y - b.prevY;
                b.vz = b.z - b.prevZ;
            } else if (mode == MODE_DOGLEG_LANCES) {
                stepDoglegLance(b, owner, target, isServer);
            }

            // 服务端统一碰撞检测（擦弹判定半径 = 56%）+ 专属擦弹音效
            if (isServer && b.age >= 3 && (mode != MODE_DOGLEG_LANCES || (b.age - b.lanceDelay) >= 12)) {
                double hitR = b.visualRadius * 0.56D;
                LivingEntity hit = firstHit(owner, window, b, hitR);
                if (hit != null) {
                    // hurt 可同步引发死亡、换目标、传送或召唤。余下弹幕按原顺序实时查世界。
                    window = null;
                    boolean dealt;
                    if (owner != null) {
                        dealt = hit.hurt(level().damageSources().mobAttack(owner), damage);
                    } else {
                        dealt = hit.hurt(level().damageSources().magic(), damage);
                    }
                    if (dealt && owner instanceof WenJingEntity wj) {
                        wj.onAttackHitTarget();
                        if (wj.isAerialChaseMode() && !hit.onGround()) {
                            Vec3 hv = hit.getDeltaMovement();
                            hit.setDeltaMovement(hv.x, Math.min(hv.y, -0.26D), hv.z);
                            hit.hurtMarked = true;
                        }
                    }
                    if (level() instanceof ServerLevel sl) {
                        WenJingEntity.broadcastVfx(sl, WenJingVfxKind.BOLT_HIT_SPARK,
                                new Vec3(b.x, b.y, b.z), Vec3.ZERO, 0.65F, b.color, 6, 0);
                    }
                    b.alive = false;
                    bullets.remove(i);
                    continue;
                }

                if (!b.grazed && target instanceof Player pl && pl.isAlive() && !pl.isSpectator()) {
                    double dx = b.x - pl.getX();
                    double dy = b.y - (pl.getY() + pl.getBbHeight() * 0.5D);
                    double dz = b.z - pl.getZ();
                    double d2 = dx * dx + dy * dy + dz * dz;
                    if (d2 <= 1.32D * 1.32D && d2 > hitR * hitR && level() instanceof ServerLevel sl) {
                        b.grazed = true;
                        Vec3 mid = new Vec3((b.x + pl.getX()) * 0.5D, (b.y + pl.getY() + 0.9D) * 0.5D, (b.z + pl.getZ()) * 0.5D);
                        WenJingEntity.broadcastVfx(sl, WenJingVfxKind.GRAZE_SPARK, mid, Vec3.ZERO, 0.55F, b.color, 6, 0);
                        if (localAge - lastGrazeSoundTick >= 4) {
                            lastGrazeSoundTick = localAge;
                            WenJingEntity.broadcastSound(sl, mid, WenJingSounds.GRAZE_SPARK.getId().getPath(),
                                    0.96F + (localAge % 4) * 0.05F, 0.85F);
                        }
                    }
                }
            }
            anyAlive = true;
        }

        if (splitSpawns != null) {
            bullets.addAll(splitSpawns);
            anyAlive = true;
        }

        if (!isServer && localAge > emitDur + 120) {
            discard();
        } else if (isServer && (emitterStopped || localAge > emitDur) && !anyAlive) {
            discard();
        }
    }

    /** ① 秘仪万花筒 · 3D 伞状立体花瓣穹顶（100% 从 Boss 真实位置发射，高空斜倾防跳劈 + 触地折平滑行！） */
    private void emitKaleidoscopeWave(int t, boolean isServer) {
        final int n = 6;
        final double w0 = 0.075D;
        final double alpha = (t <= 60) ? 0.0011D : -0.0011D;
        final double te = (t <= 60) ? t : (t - 60);
        final double basePhase = (t <= 60)
                ? (w0 * te + 0.5D * alpha * te * te)
                : (w0 * 60.0D + 0.5D * 0.0011D * 3600.0D + (w0 + 0.0011D * 60.0D) * te + 0.5D * alpha * te * te);

        double ox = getX();
        double oy = getY() + 1.15D;
        double oz = getZ();
        double floorY = entityData.get(DATA_FLOOR_Y);
        double deltaY = (floorY + 0.95D) - oy;
        // 双向立体斜切：高于目标空层时斜向下倾泻，低于目标空层时斜向上切入，触达目标平面折平滑行
        double vertVy = Math.abs(deltaY) > 0.35D ? Mth.clamp(deltaY / 18.0D, -0.22D, 0.22D) : 0.0D;

        for (int k = 0; k < n; k++) {
            double theta = basePhase + (2.0D * Math.PI * k / n);
            double vCyan = 0.40D * (1.0D + 0.34D * Math.cos(6.0D * theta));
            Bullet bc = new Bullet();
            bc.x = bc.prevX = ox;
            bc.y = bc.prevY = oy;
            bc.z = bc.prevZ = oz;
            bc.vx = Math.cos(theta) * vCyan;
            bc.vy = vertVy;
            bc.vz = Math.sin(theta) * vCyan;
            bc.floorY = floorY;
            bc.maxAge = 96;
            bc.color = 0x00DCFF;
            bc.visualRadius = 0.27F;
            bc.shape = SHAPE_PETAL;
            bc.breathingSpeed = true;
            bullets.add(bc);
        }

        // B 层：淬金星环大玉走中空拦截层（微斜封锁跳劈）+ 48t 共鸣绽放向斜下方散射 4 枚针弹
        if (t % 12 == 0) {
            boolean isSplitWave = (t % 48 == 0);
            int goldCount = isSplitWave ? 4 : 6;
            for (int k = 0; k < goldCount; k++) {
                double thetaGold = -basePhase * 0.85D + (2.0D * Math.PI * k / goldCount);
                double vGold = isSplitWave ? 0.32D : 0.28D;
                Bullet bg = new Bullet();
                bg.x = bg.prevX = ox;
                bg.y = bg.prevY = oy + 0.35D;
                bg.z = bg.prevZ = oz;
                bg.vx = Math.cos(thetaGold) * vGold;
                bg.vy = vertVy * 0.45D;
                bg.vz = Math.sin(thetaGold) * vGold;
                bg.floorY = floorY;
                bg.maxAge = 104;
                bg.color = 0xFFD028;
                bg.visualRadius = isSplitWave ? 0.35F : 0.31F;
                bg.shape = SHAPE_RING_ORB;
                bg.canSplit = isSplitWave;
                bullets.add(bg);
            }
        }
    }

    private void initDoglegLances() {
        float yawRad = entityData.get(DATA_AIM_YAW) * Mth.DEG_TO_RAD;
        double fwdX = -Mth.sin(yawRad);
        double fwdZ = Mth.cos(yawRad);
        double rgtX = -fwdZ;
        double rgtZ = fwdX;

        for (int i = 0; i < 8; i++) {
            double frac = (i / 7.0D) * 2.0D - 1.0D;
            double arcAng = frac * (Math.PI * 0.44D);
            double spread = Math.sin(arcAng) * 3.1D;
            double hOff = 1.85D + Math.cos(arcAng) * 1.85D;

            Bullet b = new Bullet();
            b.x = b.prevX = getX() - fwdX * 0.85D + rgtX * spread;
            b.y = b.prevY = getY() + hOff;
            b.z = b.prevZ = getZ() - fwdZ * 0.85D + rgtZ * spread;
            b.originX = b.x;
            b.originY = b.y;
            b.originZ = b.z;
            int waveOrder = (i < 4) ? i : (7 - i);
            b.lanceDelay = waveOrder * 3 + (i >= 4 ? 8 : 0);
            b.lanceSide = (i >= 4) ? 1 : -1;
            b.maxAge = 96;
            b.color = (i % 2 == 0) ? 0x00E4FF : 0xFFD028;
            b.visualRadius = 0.26F;
            b.shape = SHAPE_LANCE;
            bullets.add(b);
        }
    }

    private void stepDoglegLance(Bullet b, @Nullable LivingEntity owner, @Nullable LivingEntity target, boolean isServer) {
        int lt = b.age - b.lanceDelay;
        if (lt < 12) {
            if (target != null) {
                Vec3 dir = target.position().add(0, target.getBbHeight() * 0.55, 0)
                        .subtract(b.x, b.y, b.z).normalize();
                b.vx = dir.x * 0.01D;
                b.vy = dir.y * 0.01D;
                b.vz = dir.z * 0.01D;
            } else {
                float yr = entityData.get(DATA_AIM_YAW) * Mth.DEG_TO_RAD;
                b.vx = -Mth.sin(yr) * 0.01D;
                b.vy = 0.0D;
                b.vz = Mth.cos(yr) * 0.01D;
            }
            return;
        }
        if (lt == 12) {
            Vec3 d0;
            if (target != null) {
                d0 = target.position().add(0, target.getBbHeight() * 0.55, 0).subtract(b.x, b.y, b.z).normalize();
            } else {
                float yr = entityData.get(DATA_AIM_YAW) * Mth.DEG_TO_RAD;
                d0 = new Vec3(-Mth.sin(yr), 0, Mth.cos(yr));
            }
            double beta = Math.toRadians(b.lanceSide * 44.0D);
            double cosB = Math.cos(beta), sinB = Math.sin(beta);
            double rx = d0.x * cosB - d0.z * sinB;
            double rz = d0.x * sinB + d0.z * cosB;
            Vec3 d1 = new Vec3(rx, d0.y + 0.24D, rz).normalize();
            b.vx = d1.x * 0.68D;
            b.vy = d1.y * 0.68D;
            b.vz = d1.z * 0.68D;
        }
        if (lt >= 12 && lt < 24) {
            b.x += b.vx;
            b.y += b.vy;
            b.z += b.vz;
            return;
        }
        if (lt == 24) {
            b.lanceAiming = true;
            if (target != null) {
                Vec3 realVel = (owner instanceof WenJingEntity wj) ? wj.getTrackedTargetVel() : target.getDeltaMovement();
                Vec3 lead = target.position().add(0, target.getBbHeight() * 0.55, 0).add(realVel.scale(4.5D));
                b.aimTargetX = lead.x;
                b.aimTargetY = lead.y;
                b.aimTargetZ = lead.z;
            } else {
                float yr = entityData.get(DATA_AIM_YAW) * Mth.DEG_TO_RAD;
                b.aimTargetX = b.x - Mth.sin(yr) * 14.0D;
                b.aimTargetY = b.y;
                b.aimTargetZ = b.z + Mth.cos(yr) * 14.0D;
            }
            // 急停期保留极小指向速度供渲染器对齐枪身朝向，与红线锁敌完全同轴
            Vec3 aimDir = new Vec3(b.aimTargetX - b.x, b.aimTargetY - b.y, b.aimTargetZ - b.z);
            if (aimDir.lengthSqr() < 1e-4) {
                float yr = entityData.get(DATA_AIM_YAW) * Mth.DEG_TO_RAD;
                aimDir = new Vec3(-Mth.sin(yr), 0.0D, Mth.cos(yr));
            } else {
                aimDir = aimDir.normalize();
            }
            b.vx = aimDir.x * 0.01D;
            b.vy = aimDir.y * 0.01D;
            b.vz = aimDir.z * 0.01D;
            if (isServer && level() instanceof ServerLevel sl) {
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.LANCE_REDIRECT_RING,
                        new Vec3(b.x, b.y, b.z), Vec3.ZERO, 1.05F, b.color, 8, 0);
                if (b.lanceDelay == 0 || b.lanceDelay == 8) {
                    WenJingEntity.broadcastSound(sl, new Vec3(b.x, b.y, b.z), WenJingSounds.LANCE_REDIRECT.getId().getPath());
                }
            }
            return;
        }
        if (lt > 24 && lt < 29) {
            // prism_snipe_fire.ogg 峰值位于 0.10~0.14s（pitch 1.12~1.34 下约 2t），提前 2t 触发使爆点精准对齐 lt=29 离弦帧；
            // 跳过 lanceDelay=9 避免与右翼首枪（lanceDelay=8）仅隔 1t 撞拍叠加
            if (lt == 27 && isServer && level() instanceof ServerLevel sl && b.lanceDelay != 9) {
                float pitch = 1.12F + (b.lanceDelay / 17.0F) * 0.22F;
                WenJingEntity.broadcastSound(sl, new Vec3(b.x, b.y, b.z),
                        WenJingSounds.PRISM_SNIPE_FIRE.getId().getPath(), pitch, 0.74F);
            }
            return;
        }
        if (lt == 29) {
            b.lanceAiming = false;
            Vec3 d2 = new Vec3(b.aimTargetX - b.x, b.aimTargetY - b.y, b.aimTargetZ - b.z);
            if (d2.lengthSqr() < 1e-4) {
                float yr = entityData.get(DATA_AIM_YAW) * Mth.DEG_TO_RAD;
                d2 = new Vec3(-Mth.sin(yr), 0, Mth.cos(yr));
            } else {
                d2 = d2.normalize();
            }
            b.vx = d2.x * 1.48D;
            b.vy = d2.y * 1.48D;
            b.vz = d2.z * 1.48D;
            b.lanceRedirected = true;
        }
        b.x += b.vx;
        b.y += b.vy;
        b.z += b.vz;
    }

    /**
     * 连发弹幕叠层音频调度（方案 A）：
     * 主拍每 2t（0.10s）触发，与 0.17s 单发采样形成约 40% 首尾重叠；
     * 半拍（延迟 1t = 0.05s）在左右两侧交替错开叠加低一档音量的副声部，形成连续交错的扫射质感。
     */
    private void tickBarrageVolleyAudio(int t, boolean isCurtain) {
        if (!(level() instanceof ServerLevel sl)) return;
        String soundPath = WenJingSounds.BARRAGE_PETAL_EMIT.getId().getPath();
        if (t % 2 == 1) {
            int beat = (t / 2) % 4;
            float basePitch = isCurtain ? 1.00F : 0.96F;
            float stepPitch = isCurtain ? 0.055F : 0.060F;
            WenJingEntity.broadcastSound(sl, position().add(0.0D, 1.15D, 0.0D), soundPath,
                    basePitch + beat * stepPitch, 0.86F);
        } else {
            int halfBeat = ((t / 2) - 1) % 4;
            float sideSign = ((t / 2) % 2 == 1) ? -1.0F : 1.0F;
            float yawRad = entityData.get(DATA_AIM_YAW) * Mth.DEG_TO_RAD;
            double rgtX = -Mth.cos(yawRad);
            double rgtZ = -Mth.sin(yawRad);
            Vec3 offsetPos = position().add(rgtX * (1.45D * sideSign), 1.35D, rgtZ * (1.45D * sideSign));
            float basePitch = isCurtain ? 1.05F : 1.01F;
            float stepPitch = isCurtain ? 0.050F : 0.055F;
            WenJingEntity.broadcastSound(sl, offsetPos, soundPath,
                    basePitch + halfBeat * stepPitch, 0.60F);
        }
    }

    /** ③ 星轨律动 · 3D 瀑布弧光幕墙（实时追踪玩家 3D 高度斜切，触地折平滑行，绝不空中自嗨！） */
    private void emitStarTrackCurtainWave(int t, @Nullable LivingEntity target, boolean isServer) {
        double ox = getX();
        double oy = getY() + 1.15D;
        double oz = getZ();
        double floorY = entityData.get(DATA_FLOOR_Y);

        Vec3 fwd;
        if (target != null && target.isAlive()) {
            Vec3 toT = target.position().add(0, target.getBbHeight() * 0.55, 0).subtract(ox, oy, oz);
            if (toT.lengthSqr() > 1e-4) {
                Vec3 n = toT.normalize();
                // 叠加上轻微扇形呼吸摆角
                double swing = Math.toRadians(Mth.sin(t * 0.12F) * 13.0F);
                double cs = Math.cos(swing), sn = Math.sin(swing);
                fwd = new Vec3(n.x * cs - n.z * sn, Mth.clamp(n.y, -0.55D, 0.55D), n.x * sn + n.z * cs).normalize();
            } else {
                float yr = entityData.get(DATA_AIM_YAW) * Mth.DEG_TO_RAD;
                fwd = new Vec3(-Mth.sin(yr), 0.0D, Mth.cos(yr));
            }
        } else {
            float sweepYaw = entityData.get(DATA_AIM_YAW) + Mth.sin(t * 0.12F) * 13.0F;
            float yawRad = sweepYaw * Mth.DEG_TO_RAD;
            fwd = new Vec3(-Mth.sin(yawRad), 0.0D, Mth.cos(yawRad));
        }
        double hLen = Math.hypot(fwd.x, fwd.z);
        double rgtX = hLen > 1e-4 ? (-fwd.z / hLen) : 1.0D;
        double rgtZ = hLen > 1e-4 ? (fwd.x / hLen) : 0.0D;

        Bullet low = new Bullet();
        low.originX = low.x = low.prevX = ox;
        low.originY = low.y = low.prevY = oy;
        low.originZ = low.z = low.prevZ = oz;
        low.fwdX = fwd.x; low.fwdY = fwd.y; low.fwdZ = fwd.z;
        low.rgtX = rgtX; low.rgtZ = rgtZ;
        low.floorY = floorY;
        low.phaseOffset = t * 0.14F;
        low.maxAge = 84;
        low.color = 0x00DCFF;
        low.visualRadius = 0.25F;
        low.shape = SHAPE_NEEDLE;
        bullets.add(low);

        if (t % 6 == 0) {
            Bullet high = new Bullet();
            high.originX = high.x = high.prevX = ox;
            high.originY = high.y = high.prevY = oy + 0.55D;
            high.originZ = high.z = high.prevZ = oz;
            high.fwdX = fwd.x; high.fwdY = fwd.y * 0.85D; high.fwdZ = fwd.z;
            high.rgtX = rgtX; high.rgtZ = rgtZ;
            high.floorY = floorY;
            high.phaseOffset = t * 0.14F + Mth.PI;
            high.maxAge = 84;
            high.color = 0xFFD028;
            high.visualRadius = 0.29F;
            high.shape = SHAPE_PETAL;
            bullets.add(high);
        }
    }

    private record PlayerWindow(AABB bounds, List<Player> players) {
        boolean mayHit(double x0, double y0, double z0, double x1, double y1, double z1) {
            if (x0 < bounds.minX || y0 < bounds.minY || z0 < bounds.minZ
                    || x1 > bounds.maxX || y1 > bounds.maxY || z1 > bounds.maxZ) return true;
            for (int i = 0; i < players.size(); i++) {
                if (players.get(i).getBoundingBox().intersects(x0, y0, z0, x1, y1, z1)) return true;
            }
            return false;
        }
    }

    private PlayerWindow playerWindow() {
        Bullet first = bullets.get(0);
        double x0 = first.x, y0 = first.y, z0 = first.z, x1 = x0, y1 = y0, z1 = z0;
        for (int i = 1; i < bullets.size(); i++) {
            Bullet b = bullets.get(i);
            x0 = Math.min(x0, b.x); y0 = Math.min(y0, b.y); z0 = Math.min(z0, b.z);
            x1 = Math.max(x1, b.x); y1 = Math.max(y1, b.y); z1 = Math.max(z1, b.z);
        }
        // 传送可能令阵列跨度突增。限制预查范围，超出时仍逐弹判定。
        if (x1 - x0 > 128 || y1 - y0 > 64 || z1 - z0 > 128) return null;
        AABB area = new AABB(x0, y0, z0, x1, y1, z1).inflate(2.0D);
        return new PlayerWindow(area, level().getEntitiesOfClass(Player.class, area, p -> true));
    }

    @Nullable
    private LivingEntity firstHit(@Nullable LivingEntity owner, @Nullable PlayerWindow window,
                                  Bullet b, double hitR) {
        double x0 = Math.min(b.prevX, b.x) - hitR, x1 = Math.max(b.prevX, b.x) + hitR;
        double y0 = Math.min(b.prevY, b.y) - hitR, y1 = Math.max(b.prevY, b.y) + hitR;
        double z0 = Math.min(b.prevZ, b.z) - hitR, z1 = Math.max(b.prevZ, b.z) + hitR;
        if (window != null && !window.mayHit(x0, y0, z0, x1, y1, z1)) {
            // 与 isHostileTarget 同步：除玩家之外只可能命中文镜此刻的攻击目标。
            LivingEntity other = owner instanceof WenJingEntity wj ? wj.getTarget() : null;
            if (other == null || !other.getBoundingBox().intersects(x0, y0, z0, x1, y1, z1)) return null;
        }
        // 多人重叠时，由原版空间索引决定第一个命中者，绝不按候选列表顺序选人。
        var hits = new ArrayList<LivingEntity>(1);
        level().getEntities(net.minecraft.world.level.entity.EntityTypeTest.forClass(LivingEntity.class),
                new AABB(x0, y0, z0, x1, y1, z1),
                e -> e.isAlive() && !e.isSpectator() && isHostileTarget(owner, e), hits, 1);
        return hits.isEmpty() ? null : hits.getFirst();
    }

    private boolean isHostileTarget(@Nullable LivingEntity owner, LivingEntity candidate) {
        if (candidate == owner) return false;
        if (candidate instanceof WenJingEntity || candidate instanceof PhantomWolfEntity || candidate instanceof WenJingDroneEntity) {
            return false;
        }
        return candidate instanceof Player || (owner instanceof WenJingEntity wj && wj.getTarget() == candidate);
    }

    @Nullable
    private LivingEntity resolveOwner() {
        int id = entityData.get(DATA_OWNER_ID);
        if (id >= 0) {
            Entity e = level().getEntity(id);
            if (e instanceof LivingEntity le) return le;
        }
        if (ownerUuid != null && level() instanceof ServerLevel sl) {
            Entity e = sl.getEntity(ownerUuid);
            if (e instanceof LivingEntity le) return le;
        }
        return null;
    }

    @Nullable
    private LivingEntity resolveTarget() {
        int id = entityData.get(DATA_TARGET_ID);
        if (id >= 0) {
            Entity e = level().getEntity(id);
            if (e instanceof LivingEntity le && le.isAlive()) return le;
        }
        return null;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) { this.damage = tag.getFloat("Damage"); }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) { tag.putFloat("Damage", damage); }
}
