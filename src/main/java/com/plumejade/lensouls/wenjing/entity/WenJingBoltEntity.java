package com.plumejade.lensouls.wenjing.entity;

import com.plumejade.lensouls.wenjing.network.WenJingVfxKind;
import com.plumejade.lensouls.wenjing.registry.WenJingEntities;
import com.plumejade.lensouls.wenjing.registry.WenJingSounds;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * 文镜科技手枪高速光弹 / 残影延迟补射弹 / 背身猩红蓄力处决弹 / 六翼光刃弹（带完整弹着点爆花与破盾爆裂反馈）。
 */
public class WenJingBoltEntity extends Entity {

    public static final int KIND_PISTOL = 0;
    public static final int KIND_AFTERIMAGE = 1;
    public static final int KIND_EXECUTION = 2;
    public static final int KIND_DRONE_LASER = 3;

    private static final EntityDataAccessor<Integer> DATA_KIND =
            SynchedEntityData.defineId(WenJingBoltEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_COLOR =
            SynchedEntityData.defineId(WenJingBoltEntity.class, EntityDataSerializers.INT);

    @Nullable
    private UUID ownerUuid;
    public UUID mirageOwnerId() { return ownerUuid; }
    @Nullable
    private UUID homingTargetUuid;
    private float homingTurnDeg = 0.0F;
    private int homingMaxTicks = 0;
    private float damage = 7.0F;
    private int maxAge = 45;
    private boolean shieldBreak = false;
    private float knockback = 0.25F;

    public WenJingBoltEntity(EntityType<? extends WenJingBoltEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public static WenJingBoltEntity spawn(ServerLevel level, @Nullable LivingEntity owner,
                                          Vec3 start, Vec3 velocity, int kind, float damage,
                                          int color, boolean shieldBreak, float knockback) {
        WenJingBoltEntity e = new WenJingBoltEntity(WenJingEntities.BOLT.get(), level);
        e.setPos(start);
        e.setDeltaMovement(velocity);
        e.ownerUuid = owner != null ? owner.getUUID() : null;
        e.damage = damage;
        e.shieldBreak = shieldBreak;
        e.knockback = knockback;
        e.entityData.set(DATA_KIND, kind);
        e.entityData.set(DATA_COLOR, color);
        e.maxAge = kind == KIND_EXECUTION ? 55 : 42;
        level.addFreshEntity(e);
        return e;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_KIND, KIND_PISTOL);
        builder.define(DATA_COLOR, 0x00F0FF);
    }

    public int getBoltKind() { return entityData.get(DATA_KIND); }
    public int getBoltColor() { return entityData.get(DATA_COLOR); }

    /** 开启前段限角软追踪（Soft Homing）：告别马枪，但保留冲刺/闪避躲开的公平空间。 */
    public WenJingBoltEntity setHoming(@Nullable LivingEntity target, float turnDegPerTick, int maxTicks) {
        if (target != null && target.isAlive()) {
            this.homingTargetUuid = target.getUUID();
            this.homingTurnDeg = turnDegPerTick;
            this.homingMaxTicks = maxTicks;
        }
        return this;
    }

    @Override
    public void tick() {
        super.tick();
        if (tickCount > maxAge) {
            discard();
            return;
        }
        Vec3 cur = position();
        Vec3 vel = getDeltaMovement();
        // 服务端前段限角软追踪：以受限最大角速度平滑微调弹道指向目标躯干
        if (!level().isClientSide && level() instanceof ServerLevel sl
                && homingTargetUuid != null && homingTurnDeg > 0.01F && tickCount <= homingMaxTicks) {
            Entity tgt = sl.getEntity(homingTargetUuid);
            if (tgt instanceof LivingEntity le && le.isAlive() && !le.isSpectator()) {
                double spd = vel.length();
                Vec3 desired = le.position().add(0.0D, le.getBbHeight() * 0.55D, 0.0D).subtract(cur);
                if (spd > 1e-4 && desired.lengthSqr() > 0.25D) {
                    Vec3 curDir = vel.scale(1.0D / spd);
                    Vec3 tgtDir = desired.normalize();
                    double dot = Math.max(-1.0D, Math.min(1.0D, curDir.dot(tgtDir)));
                    double angle = Math.acos(dot);
                    double maxRad = Math.toRadians(homingTurnDeg);
                    if (angle > 1e-4) {
                        double frac = Math.min(1.0D, maxRad / angle);
                        Vec3 newDir = curDir.scale(1.0D - frac).add(tgtDir.scale(frac)).normalize();
                        vel = newDir.scale(spd);
                        setDeltaMovement(vel);
                        hurtMarked = true;
                    }
                }
            }
        }
        Vec3 next = cur.add(vel);

        if (!level().isClientSide && level() instanceof ServerLevel sl) {
            // 地形阻挡检测（无损地形 + 弹着点星芒火花）
            HitResult blockHit = sl.clip(new ClipContext(cur, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
            if (blockHit.getType() == HitResult.Type.BLOCK) {
                boolean exec = getBoltKind() == KIND_EXECUTION;
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.BOLT_HIT_SPARK, blockHit.getLocation(), Vec3.ZERO,
                        exec ? 1.35F : 0.72F, getBoltColor(), exec ? 10 : 6, exec ? 1 : 0);
                discard();
                return;
            }

            // 实体碰撞（手枪 0.32 / 处决弹 0.48，手感扎实不描边）
            double r = getBoltKind() == KIND_EXECUTION ? 0.48D : 0.32D;
            AABB box = new AABB(cur, next).inflate(r);
            LivingEntity owner = resolveOwner();
            var targets = new java.util.ArrayList<LivingEntity>(1);
            sl.getEntities(net.minecraft.world.level.entity.EntityTypeTest.forClass(LivingEntity.class), box,
                    t -> t.isAlive() && !t.isSpectator() && isHostileTarget(owner, t), targets, 1);
            if (!targets.isEmpty()) {
                LivingEntity t = targets.getFirst();
                boolean brokeShield = false;
                boolean dealt;
                if (owner != null) {
                    if (shieldBreak && t instanceof Player p && p.isBlocking()) {
                        p.disableShield();
                        brokeShield = true;
                    }
                    dealt = t.hurt(sl.damageSources().mobAttack(owner), damage);
                } else {
                    dealt = t.hurt(sl.damageSources().magic(), damage);
                }
                if (knockback > 0.01F) {
                    Vec3 dir = vel.horizontalDistanceSqr() > 1e-5 ? new Vec3(vel.x, 0, vel.z).normalize() : Vec3.ZERO;
                    boolean aerialSuppress = getBoltKind() != KIND_EXECUTION
                            && owner instanceof WenJingEntity wj && wj.isAerialChaseMode() && !t.onGround();
                    double kbY = getBoltKind() == KIND_EXECUTION ? 0.36D : (aerialSuppress ? -0.16D : 0.10D);
                    t.push(dir.x * knockback, kbY, dir.z * knockback);
                    t.hurtMarked = true;
                }
                Vec3 hitPos = t.position().add(0, t.getBbHeight() * 0.55, 0);
                boolean exec = getBoltKind() == KIND_EXECUTION;
                if (dealt && owner instanceof WenJingEntity wj) {
                    wj.onAttackHitTarget();
                    if (exec) {
                        // 背身处决弹命中附带 6% 最大生命值能源虹吸回血！
                        wj.onLifestealHit(0.06F, hitPos);
                    }
                }
                WenJingEntity.broadcastVfx(sl, WenJingVfxKind.BOLT_HIT_SPARK, hitPos, Vec3.ZERO,
                        (exec || brokeShield) ? 1.55F : 0.80F,
                        brokeShield ? 0xFFD426 : getBoltColor(),
                        (exec || brokeShield) ? 11 : 7,
                        (exec || brokeShield) ? 1 : 0);
                if (brokeShield) {
                    WenJingEntity.broadcastVfx(sl, WenJingVfxKind.CAMERA_SHAKE, hitPos, Vec3.ZERO, 0.85F, 0, 8, 0);
                    WenJingEntity.broadcastSound(sl, hitPos, WenJingSounds.OVERLOAD_BREAK.getId().getPath(), 1.35F, 0.85F);
                }
                discard();
                return;
            }
        }
        setPos(next);
    }

    private boolean isHostileTarget(@Nullable LivingEntity owner, LivingEntity candidate) {
        if (owner != null) {
            if (candidate == owner) return false;
            if (candidate instanceof PhantomWolfEntity || candidate instanceof WenJingDroneEntity || candidate instanceof WenJingEntity) {
                return false;
            }
        }
        return candidate instanceof Player || (owner instanceof WenJingEntity wj && wj.getTarget() == candidate);
    }

    @Nullable
    private LivingEntity resolveOwner() {
        if (ownerUuid == null || !(level() instanceof ServerLevel sl)) return null;
        Entity e = sl.getEntity(ownerUuid);
        return e instanceof LivingEntity le ? le : null;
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
