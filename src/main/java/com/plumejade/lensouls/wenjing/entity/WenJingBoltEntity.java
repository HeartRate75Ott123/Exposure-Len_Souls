package com.plumejade.lensouls.wenjing.entity;

import com.plumejade.lensouls.wenjing.network.WenJingVfxKind;
import com.plumejade.lensouls.wenjing.registry.WenJingEntities;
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
import java.util.List;
import java.util.UUID;

/**
 * 文镜科技手枪高速光弹 / 残影延迟补射弹 / 背身猩红蓄力处决弹。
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

    public int getBoltKind() {
        return entityData.get(DATA_KIND);
    }

    public int getBoltColor() {
        return entityData.get(DATA_COLOR);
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
        Vec3 next = cur.add(vel);

        if (!level().isClientSide) {
            // 地形阻挡检测（无损地形）
            HitResult blockHit = level().clip(new ClipContext(cur, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
            if (blockHit.getType() == HitResult.Type.BLOCK) {
                discard();
                return;
            }
            // 实体碰撞（缩小至视觉 60% 判定半径）
            double r = getBoltKind() == KIND_EXECUTION ? 0.38D : 0.24D;
            AABB box = new AABB(cur, next).inflate(r);
            LivingEntity owner = resolveOwner();
            List<LivingEntity> targets = level().getEntitiesOfClass(LivingEntity.class, box,
                    t -> t.isAlive() && !t.isSpectator() && isHostileTarget(owner, t));
            for (LivingEntity t : targets) {
                if (owner != null) {
                    if (shieldBreak && t instanceof Player p && p.isBlocking()) {
                        p.disableShield();
                    }
                    t.hurt(level().damageSources().mobAttack(owner), damage);
                } else {
                    t.hurt(level().damageSources().magic(), damage);
                }
                if (knockback > 0.01F) {
                    Vec3 dir = vel.horizontalDistanceSqr() > 1e-5 ? new Vec3(vel.x, 0, vel.z).normalize() : Vec3.ZERO;
                    t.push(dir.x * knockback, getBoltKind() == KIND_EXECUTION ? 0.36D : 0.10D, dir.z * knockback);
                    t.hurtMarked = true;
                }
                if (getBoltKind() == KIND_EXECUTION && level() instanceof ServerLevel sl) {
                    WenJingEntity.broadcastVfx(sl, WenJingVfxKind.EXECUTION_BEAM_RIPPLE, t.position().add(0, 1.0, 0),
                            cur, 1.2F, 0xFF1E42, 10, 0);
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
