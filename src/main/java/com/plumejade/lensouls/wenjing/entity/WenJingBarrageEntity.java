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
 * 单控制器数学驱动弹幕实体（零实体泛滥，单次渲染循环批量提交 500+ 体素弹幕）。
 * <p>
 * 支持三种无预警高密度几何弹幕，全部遵循「判定半径 = 视觉半径 × 60%」擦弹原则：
 * <ol>
 *   <li>{@link #MODE_DUAL_HELIX_PETAL}：花瓣双螺旋（N=6，每 3t 一轮，120t，后 60t 角加速度反转 + 金色反向双层）</li>
 *   <li>{@link #MODE_DOGLEG_LANCES}：折线追踪光矢（8 枚分左4/右4两批，间隔 12t，0..12t 悬停瞄准 → 12..24t ±40° 偏置佯攻 → 24..27t 急停闪环锁头 → 27t+ 1.35 格/t 直线穿刺）</li>
 *   <li>{@link #MODE_SINUSOIDAL_CURTAIN}：正弦波 DNA 双链扫射幕墙（v_f=0.45, A=1.8, ω=0.22，每 4t 同步发射 φ=0 与 φ=π 双球）</li>
 * </ol>
 */
public class WenJingBarrageEntity extends Entity {

    public static final int MODE_DUAL_HELIX_PETAL = 0;
    public static final int MODE_DOGLEG_LANCES = 1;
    public static final int MODE_SINUSOIDAL_CURTAIN = 2;

    private static final EntityDataAccessor<Integer> DATA_MODE =
            SynchedEntityData.defineId(WenJingBarrageEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_EMIT_DURATION =
            SynchedEntityData.defineId(WenJingBarrageEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_AIM_YAW =
            SynchedEntityData.defineId(WenJingBarrageEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_TARGET_ID =
            SynchedEntityData.defineId(WenJingBarrageEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_OWNER_ID =
            SynchedEntityData.defineId(WenJingBarrageEntity.class, EntityDataSerializers.INT);

    /** 弹幕池内单发弹体的轻量数据结构（双端共享相同数学步进，零每帧发包）。 */
    public static final class Bullet {
        public double x, y, z;
        public double vx, vy, vz;
        public double originX, originY, originZ;
        public double fwdX, fwdZ, rgtX, rgtZ;
        public float phaseOffset;
        public int age;
        public int maxAge;
        public int color;
        public float visualRadius;
        public boolean alive = true;
        // 折线光矢专用状态
        public int lanceDelay;
        public int lanceSide; // -1 left, +1 right
        public boolean lanceRedirected;
        public double prevX, prevY, prevZ;
    }

    private final List<Bullet> bullets = new ArrayList<>(256);

    @Nullable
    private UUID ownerUuid;
    private float damage = 5.5F;
    private boolean emitterStopped = false;
    private int localAge = 0;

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
        e.entityData.set(DATA_MODE, mode);
        e.entityData.set(DATA_EMIT_DURATION, emitDurationTicks);
        e.entityData.set(DATA_AIM_YAW, aimYawDeg);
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
        builder.define(DATA_TARGET_ID, -1);
        builder.define(DATA_OWNER_ID, -1);
    }

    public int getMode() {
        return entityData.get(DATA_MODE);
    }

    public List<Bullet> getBullets() {
        return bullets;
    }

    /** 外部打断弹幕（如击破供能无人机或三阶段六翼触发过载硬直时立即停止新发射并清空弹幕）。 */
    public void interruptAndClear() {
        this.emitterStopped = true;
        this.bullets.clear();
        discard();
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(42.0D);
    }

    @Override
    public void tick() {
        super.tick();
        localAge++;
        int mode = getMode();
        int emitDur = entityData.get(DATA_EMIT_DURATION);

        // 追随发射源（花瓣弹幕和正弦幕墙锁定发射时高度）
        if (!emitterStopped && localAge <= emitDur) {
            if (mode == MODE_DUAL_HELIX_PETAL) {
                if (localAge == 1 || localAge % 3 == 0) {
                    emitDualHelixWave(localAge);
                }
            } else if (mode == MODE_DOGLEG_LANCES) {
                if (localAge == 1) {
                    initDoglegLances();
                }
            } else if (mode == MODE_SINUSOIDAL_CURTAIN) {
                if (localAge == 1 || localAge % 4 == 0) {
                    emitSinusoidalPair();
                }
            }
        }

        // 步进所有活跃弹体
        boolean anyAlive = false;
        LivingEntity target = resolveTarget();
        LivingEntity owner = resolveOwner();
        boolean isServer = !level().isClientSide;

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
                b.x += b.vx;
                b.y += b.vy;
                b.z += b.vz;
            } else if (mode == MODE_SINUSOIDAL_CURTAIN) {
                double tau = b.age;
                double vf = 0.45D;
                double amp = 1.80D;
                double omega = 0.22D;
                double lateral = amp * Math.sin(omega * tau + b.phaseOffset);
                b.x = b.originX + b.fwdX * (vf * tau) + b.rgtX * lateral;
                b.z = b.originZ + b.fwdZ * (vf * tau) + b.rgtZ * lateral;
                b.vx = b.x - b.prevX;
                b.vz = b.z - b.prevZ;
            } else if (mode == MODE_DOGLEG_LANCES) {
                stepDoglegLance(b, target, isServer);
            }

            // 服务端统一碰撞检测（实际碰撞半径 = 视觉半径 × 60%，给足擦弹手感）
            if (isServer && b.age >= 2 && (mode != MODE_DOGLEG_LANCES || (b.age - b.lanceDelay) >= 12)) {
                double hitR = b.visualRadius * 0.60D;
                AABB box = new AABB(
                        Math.min(b.prevX, b.x) - hitR, Math.min(b.prevY, b.y) - hitR, Math.min(b.prevZ, b.z) - hitR,
                        Math.max(b.prevX, b.x) + hitR, Math.max(b.prevY, b.y) + hitR, Math.max(b.prevZ, b.z) + hitR);
                List<LivingEntity> hits = level().getEntitiesOfClass(LivingEntity.class, box,
                        e -> e.isAlive() && !e.isSpectator() && isHostileTarget(owner, e));
                if (!hits.isEmpty()) {
                    LivingEntity hit = hits.get(0);
                    if (owner != null) {
                        hit.hurt(level().damageSources().mobAttack(owner), damage);
                    } else {
                        hit.hurt(level().damageSources().magic(), damage);
                    }
                    b.alive = false;
                    bullets.remove(i);
                    continue;
                }
            }
            anyAlive = true;
        }

        // 发射完毕且所有弹体生命周期结束 -> 自动清理
        if (!isServer && localAge > emitDur + 120) {
            discard();
        } else if (isServer && (emitterStopped || localAge > emitDur) && !anyAlive) {
            discard();
        }
    }

    /** ① 花瓣双螺旋弹幕（N=6 等分圆周，角加速度先正后负反转 + 金色反向双螺旋） */
    private void emitDualHelixWave(int t) {
        final int n = 6;
        final double w0 = 0.08D;
        final double alpha = (t <= 60) ? 0.0012D : -0.0012D;
        final double te = (t <= 60) ? t : (t - 60);
        final double basePhase = (t <= 60)
                ? (w0 * te + 0.5D * alpha * te * te)
                : (w0 * 60.0D + 0.5D * 0.0012D * 3600.0D + (w0 + 0.0012D * 60.0D) * te + 0.5D * alpha * te * te);

        double ox = getX();
        double oy = getY() + 1.15D;
        double oz = getZ();

        for (int k = 0; k < n; k++) {
            double theta = basePhase + (2.0D * Math.PI * k / n);
            // 青蓝主层：v_base = 0.42, A = 0.30, m = 6
            double vCyan = 0.42D * (1.0D + 0.30D * Math.cos(6.0D * theta));
            Bullet bc = new Bullet();
            bc.x = bc.prevX = ox;
            bc.y = bc.prevY = oy;
            bc.z = bc.prevZ = oz;
            bc.vx = Math.cos(theta) * vCyan;
            bc.vy = 0.0D;
            bc.vz = Math.sin(theta) * vCyan;
            bc.maxAge = 100;
            bc.color = 0x00F0FF;
            bc.visualRadius = 0.28F;
            bullets.add(bc);

            // 金色反向双螺旋层：theta' = -theta, v_base = 0.34
            double thetaGold = -theta;
            double vGold = 0.34D * (1.0D + 0.30D * Math.cos(6.0D * thetaGold));
            Bullet bg = new Bullet();
            bg.x = bg.prevX = ox;
            bg.y = bg.prevY = oy + 0.12D;
            bg.z = bg.prevZ = oz;
            bg.vx = Math.cos(thetaGold) * vGold;
            bg.vy = 0.0D;
            bg.vz = Math.sin(thetaGold) * vGold;
            bg.maxAge = 100;
            bg.color = 0xFFD426;
            bg.visualRadius = 0.25F;
            bullets.add(bg);
        }
    }

    /** ② 折线追踪光矢初始化：8 枚扇形悬停，左 4（delay=0）与右 4（delay=12）两批 */
    private void initDoglegLances() {
        float yawRad = entityData.get(DATA_AIM_YAW) * Mth.DEG_TO_RAD;
        double fwdX = -Mth.sin(yawRad);
        double fwdZ = Mth.cos(yawRad);
        double rgtX = -fwdZ;
        double rgtZ = fwdX;

        for (int i = 0; i < 8; i++) {
            boolean rightBatch = i >= 4;
            int idxInBatch = i % 4;
            double side = rightBatch ? 1.0D : -1.0D;
            double spread = 1.1D + idxInBatch * 0.72D;
            double hOff = 2.2D + (3 - idxInBatch) * 0.42D;

            Bullet b = new Bullet();
            b.x = b.prevX = getX() - fwdX * 0.9D + rgtX * (side * spread);
            b.y = b.prevY = getY() + hOff;
            b.z = b.prevZ = getZ() - fwdZ * 0.9D + rgtZ * (side * spread);
            b.originX = b.x;
            b.originY = b.y;
            b.originZ = b.z;
            b.lanceDelay = rightBatch ? 12 : 0;
            b.lanceSide = rightBatch ? 1 : -1;
            b.maxAge = 88;
            b.color = 0x00F0FF;
            b.visualRadius = 0.26F;
            bullets.add(b);
        }
    }

    private void stepDoglegLance(Bullet b, @Nullable LivingEntity target, boolean isServer) {
        int lt = b.age - b.lanceDelay;
        if (lt < 12) {
            // 0..12t：悬停蓄力并实时瞄准玩家
            if (target != null) {
                Vec3 dir = target.position().add(0, target.getBbHeight() * 0.55, 0)
                        .subtract(b.x, b.y, b.z).normalize();
                b.vx = dir.x * 0.001D;
                b.vy = dir.y * 0.001D;
                b.vz = dir.z * 0.001D;
            }
            return;
        }
        if (lt == 12) {
            // 第 12t：取指向玩家向量 d0，绕 Y 轴偏置 ±40° 并抬仰角 +12°，以 v1=0.65 飞出
            Vec3 d0;
            if (target != null) {
                d0 = target.position().add(0, target.getBbHeight() * 0.55, 0).subtract(b.x, b.y, b.z).normalize();
            } else {
                float yr = entityData.get(DATA_AIM_YAW) * Mth.DEG_TO_RAD;
                d0 = new Vec3(-Mth.sin(yr), 0, Mth.cos(yr));
            }
            double beta = Math.toRadians(b.lanceSide * 40.0D);
            double cosB = Math.cos(beta), sinB = Math.sin(beta);
            double rx = d0.x * cosB - d0.z * sinB;
            double rz = d0.x * sinB + d0.z * cosB;
            Vec3 d1 = new Vec3(rx, d0.y + 0.212D, rz).normalize(); // +12° 仰角抬升
            b.vx = d1.x * 0.65D;
            b.vy = d1.y * 0.65D;
            b.vz = d1.z * 0.65D;
        }
        if (lt >= 12 && lt < 24) {
            b.x += b.vx;
            b.y += b.vy;
            b.z += b.vz;
            return;
        }
        if (lt == 24) {
            // 第 24t：急停 3 ticks 并在折点爆出空心青蓝菱形闪光环
            b.vx = 0;
            b.vy = 0;
            b.vz = 0;
            if (isServer && level() instanceof ServerLevel sl) {
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.LANCE_REDIRECT_RING,
                        new Vec3(b.x, b.y, b.z), Vec3.ZERO, 1.0F, 0x00F0FF, 8, 0);
                if (b.lanceSide == -1 || b.lanceDelay == 12) {
                    WenJingEntity.broadcastSound(sl, new Vec3(b.x, b.y, b.z), WenJingSounds.LANCE_REDIRECT.getId().getPath());
                }
            }
            return;
        }
        if (lt > 24 && lt < 27) {
            // 悬停急停窗口（玩家看到菱环后交翻滚）
            return;
        }
        if (lt == 27) {
            // 第 27t：重新采样玩家当前位置，纯直线 1.35 格/t 穿刺（不再转向）
            Vec3 d2;
            if (target != null) {
                d2 = target.position().add(0, target.getBbHeight() * 0.55, 0).subtract(b.x, b.y, b.z).normalize();
            } else {
                float yr = entityData.get(DATA_AIM_YAW) * Mth.DEG_TO_RAD;
                d2 = new Vec3(-Mth.sin(yr), 0, Mth.cos(yr));
            }
            b.vx = d2.x * 1.35D;
            b.vy = d2.y * 1.35D;
            b.vz = d2.z * 1.35D;
            b.lanceRedirected = true;
        }
        b.x += b.vx;
        b.y += b.vy;
        b.z += b.vz;
    }

    /** ③ 正弦波扫射幕墙：每 4t 发射一对初相位 φ=0 与 φ=π 的 DNA 双链等离子球 */
    private void emitSinusoidalPair() {
        float yawRad = entityData.get(DATA_AIM_YAW) * Mth.DEG_TO_RAD;
        double fwdX = -Mth.sin(yawRad);
        double fwdZ = Mth.cos(yawRad);
        // R = F × (0, 1, 0) = (-fwdZ, 0, fwdX)
        double rgtX = -fwdZ;
        double rgtZ = fwdX;

        for (int p = 0; p < 2; p++) {
            Bullet b = new Bullet();
            b.originX = b.x = b.prevX = getX();
            b.originY = b.y = b.prevY = getY() + 1.1D;
            b.originZ = b.z = b.prevZ = getZ();
            b.fwdX = fwdX;
            b.fwdZ = fwdZ;
            b.rgtX = rgtX;
            b.rgtZ = rgtZ;
            b.phaseOffset = (p == 0) ? 0.0F : Mth.PI;
            b.maxAge = 85;
            b.color = (p == 0) ? 0x00F0FF : 0xFFD426;
            b.visualRadius = 0.30F;
            bullets.add(b);
        }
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
    protected void readAdditionalSaveData(CompoundTag tag) {
        this.damage = tag.getFloat("Damage");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putFloat("Damage", damage);
    }
}
