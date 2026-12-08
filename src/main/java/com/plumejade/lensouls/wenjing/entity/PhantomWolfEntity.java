package com.plumejade.lensouls.wenjing.entity;

import com.plumejade.lensouls.wenjing.network.WenJingVfxKind;
import com.plumejade.lensouls.wenjing.registry.WenJingEntities;
import com.plumejade.lensouls.wenjing.registry.WenJingSounds;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/**
 * 生物改造：幽灵流光狼（独立实体，渲染复用原版狼模型 + 同源高饱和青蓝流光着色器 + 内部体素机械骨骼条）。
 * <p>
 * 行为循环：扇形包抄走位 → 0.5s（10 ticks）高光蓄力姿态 → 化作青蓝残影直线突进扑咬；
 * 当文镜本体触发【高步进瞬步】时，调用 {@link #syncBlinkAround(LivingEntity)} 同步瞬移至玩家侧翼重新包夹。
 */
public class PhantomWolfEntity extends PathfinderMob {

    public static final int STATE_STALK = 0;
    public static final int STATE_CHARGE = 1;
    public static final int STATE_LUNGE = 2;

    private static final EntityDataAccessor<Integer> DATA_STATE =
            SynchedEntityData.defineId(PhantomWolfEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_ENHANCED =
            SynchedEntityData.defineId(PhantomWolfEntity.class, EntityDataSerializers.BOOLEAN);

    @Nullable
    private UUID ownerUuid;
    private int lifeTicks = 0;
    private int maxLifeTicks = 320; // 16 秒自动消散
    private int stateTicks = 0;
    private int attackCooldown = 14;
    private double flankAngleOffset = 0.0D;
    private Vec3 lungeDir = Vec3.ZERO;
    private boolean hitDealtThisLunge = false;

    public PhantomWolfEntity(EntityType<? extends PhantomWolfEntity> type, Level level) {
        super(type, level);
        this.xpReward = 0;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 22.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.42D)
                .add(Attributes.ATTACK_DAMAGE, 7.0D)
                .add(Attributes.FOLLOW_RANGE, 48.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.35D);
    }

    public static PhantomWolfEntity spawn(ServerLevel level, WenJingEntity owner, @Nullable LivingEntity target,
                                          Vec3 pos, double flankAngleRad, boolean enhanced) {
        PhantomWolfEntity wolf = new PhantomWolfEntity(WenJingEntities.PHANTOM_WOLF.get(), level);
        wolf.setPos(pos);
        wolf.ownerUuid = owner.getUUID();
        wolf.flankAngleOffset = flankAngleRad;
        wolf.entityData.set(DATA_ENHANCED, enhanced);
        wolf.attackCooldown = 12 + level.random.nextInt(14);
        if (enhanced) {
            wolf.getAttribute(Attributes.MAX_HEALTH).setBaseValue(16.0D); // 三阶段强化狼：血量更低但更快
            wolf.setHealth(16.0F);
            wolf.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.48D);
        }
        if (target != null) {
            wolf.setTarget(target);
        }
        level.addFreshEntity(wolf);
        WenJingEntity.broadcastVfx(level, WenJingVfxKind.WOLF_DASH_BURST, pos.add(0, 0.5, 0), Vec3.ZERO, 0.9F, 0x00F0FF, 10, 0);
        return wolf;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_STATE, STATE_STALK);
        builder.define(DATA_ENHANCED, false);
    }

    public int getWolfState() {
        return entityData.get(DATA_STATE);
    }

    public boolean isEnhanced() {
        return entityData.get(DATA_ENHANCED);
    }

    /** 同调瞬步：Boss 本体高步进瞬步时同步瞬移至玩家侧翼重新包夹。 */
    public void syncBlinkAround(LivingEntity target) {
        if (!(level() instanceof ServerLevel sl) || !isAlive()) return;
        Vec3 oldPos = position();
        double ang = Math.atan2(oldPos.z - target.getZ(), oldPos.x - target.getX()) + (Math.PI * 0.65D) + flankAngleOffset * 0.3D;
        double dist = 4.2D + random.nextDouble() * 2.0D;
        Vec3 dest = WenJingEntity.findSafeGroundPos(sl, target.position(),
                new Vec3(target.getX() + Math.cos(ang) * dist, target.getY(), target.getZ() + Math.sin(ang) * dist));
        WenJingEntity.broadcastVfx(sl, WenJingVfxKind.BLINK_BURST, oldPos.add(0, 0.45, 0), dest.add(0, 0.45, 0), 0.7F, 0x00F0FF, 10, 0);
        this.teleportTo(dest.x, dest.y, dest.z);
        this.entityData.set(DATA_STATE, STATE_STALK);
        this.stateTicks = 0;
        this.attackCooldown = 8;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;

        lifeTicks++;
        if (lifeTicks > maxLifeTicks) {
            discard();
            return;
        }
        // 确认宿主仍在场
        LivingEntity target = getTarget();
        if (target == null || !target.isAlive()) {
            target = level().getNearestPlayer(this, 36.0D);
            setTarget(target);
        }
        if (target == null) return;

        int state = getWolfState();
        stateTicks++;

        // 面向目标
        double dx = target.getX() - getX();
        double dz = target.getZ() - getZ();
        float aimYaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F;

        if (state == STATE_STALK) {
            if (attackCooldown > 0) attackCooldown--;
            // 扇形包抄目标点
            double baseAng = Math.atan2(getZ() - target.getZ(), getX() - target.getX());
            double desiredAng = baseAng + Mth.clamp(Mth.wrapDegrees((float) Math.toDegrees(flankAngleOffset)) * Mth.DEG_TO_RAD, -0.35D, 0.35D);
            double desiredR = 4.5D;
            double tx = target.getX() + Math.cos(desiredAng) * desiredR;
            double tz = target.getZ() + Math.sin(desiredAng) * desiredR;
            getNavigation().moveTo(tx, target.getY(), tz, isEnhanced() ? 1.35D : 1.15D);
            setYRot(aimYaw);
            yBodyRot = aimYaw;

            double distSq = distanceToSqr(target);
            if (attackCooldown <= 0 && distSq < 81.0D && distSq > 4.0D) {
                entityData.set(DATA_STATE, STATE_CHARGE);
                stateTicks = 0;
                getNavigation().stop();
                setDeltaMovement(Vec3.ZERO);
            }
        } else if (state == STATE_CHARGE) {
            // 0.5 秒（10 ticks）高光蓄力姿态，锁定扑咬方向
            setYRot(aimYaw);
            yBodyRot = aimYaw;
            setDeltaMovement(Vec3.ZERO);
            if (stateTicks >= 10) {
                Vec3 dir = target.position().add(0, 0.6, 0).subtract(position().add(0, 0.4, 0));
                lungeDir = dir.lengthSqr() > 1e-4 ? dir.normalize() : new Vec3(-Mth.sin(aimYaw * Mth.DEG_TO_RAD), 0, Mth.cos(aimYaw * Mth.DEG_TO_RAD));
                entityData.set(DATA_STATE, STATE_LUNGE);
                stateTicks = 0;
                hitDealtThisLunge = false;
                if (level() instanceof ServerLevel sl) {
                    WenJingEntity.broadcastVfx(sl, WenJingVfxKind.WOLF_DASH_BURST, position().add(0, 0.5, 0),
                            position().add(lungeDir.scale(4.5)), 1.0F, 0x00F0FF, 10, 0);
                    WenJingEntity.broadcastSound(sl, position(), WenJingSounds.WOLF_LUNGE.getId().getPath());
                }
            }
        } else if (state == STATE_LUNGE) {
            // 直线残影突进扑咬（8 ticks）
            double spd = isEnhanced() ? 1.25D : 1.05D;
            setDeltaMovement(lungeDir.x * spd, Math.max(-0.15D, lungeDir.y * 0.45D + 0.04D), lungeDir.z * spd);
            hurtMarked = true;

            if (!hitDealtThisLunge) {
                AABB hitBox = getBoundingBox().inflate(0.55D);
                List<LivingEntity> victims = level().getEntitiesOfClass(LivingEntity.class, hitBox,
                        e -> e.isAlive() && !e.isSpectator() && (e instanceof Player || e == getTarget()));
                for (LivingEntity v : victims) {
                    if (v instanceof WenJingEntity || v instanceof PhantomWolfEntity || v instanceof WenJingDroneEntity) continue;
                    v.hurt(level().damageSources().mobAttack(this), isEnhanced() ? 8.5F : 6.5F);
                    v.push(lungeDir.x * 0.35D, 0.16D, lungeDir.z * 0.35D);
                    v.hurtMarked = true;
                    hitDealtThisLunge = true;
                    break;
                }
            }
            if (stateTicks >= 8) {
                entityData.set(DATA_STATE, STATE_STALK);
                stateTicks = 0;
                attackCooldown = isEnhanced() ? 22 : 30;
                setDeltaMovement(getDeltaMovement().scale(0.25D));
            }
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.getEntity() instanceof WenJingEntity || source.getEntity() instanceof PhantomWolfEntity || source.getEntity() instanceof WenJingDroneEntity) {
            return false;
        }
        return super.hurt(source, amount);
    }

    @Override
    public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public boolean isAlliedTo(Entity entity) {
        return entity instanceof WenJingEntity || entity instanceof PhantomWolfEntity || entity instanceof WenJingDroneEntity;
    }
}
