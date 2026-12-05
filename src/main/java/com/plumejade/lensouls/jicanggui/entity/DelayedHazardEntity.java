package com.plumejade.lensouls.jicanggui.entity;

import com.plumejade.lensouls.jicanggui.combat.HitboxHelper;
import com.plumejade.lensouls.jicanggui.network.VfxKind;
import com.plumejade.lensouls.jicanggui.registry.JicangguiEntities;
import com.plumejade.lensouls.jicanggui.registry.JicangguiSounds;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * 通用无损延时判定实体：支持 4 种模式（冲天火柱 / 灼烧火域 / 长条火道 / 交叉十字火道）。
 */
public class DelayedHazardEntity extends Entity {

    public enum Mode {
        FLAME_PILLAR,
        BURN_POOL,
        FIRE_LANE,
        CROSS_FIRE
    }

    private static final EntityDataAccessor<Integer> DATA_MODE =
            SynchedEntityData.defineId(DelayedHazardEntity.class, EntityDataSerializers.INT);

    @Nullable
    private UUID ownerUuid;
    private Mode mode = Mode.FLAME_PILLAR;
    private int delayTicks = 18;
    private int durationTicks = 20;
    private float paramA = 2.6F; // 半径或长度
    private float paramB = 1.6F; // 宽度
    private float damage = 12.0F;
    private int age;

    public DelayedHazardEntity(EntityType<? extends DelayedHazardEntity> type, Level level) {
        super(type, level);
    }

    public static DelayedHazardEntity createFlamePillar(Level level, JicangguiEntity owner, Vec3 pos,
                                                        int delayTicks, float radius, float damage) {
        DelayedHazardEntity h = new DelayedHazardEntity(JicangguiEntities.DELAYED_HAZARD.get(), level);
        h.setPos(pos);
        h.ownerUuid = owner.getUUID();
        h.mode = Mode.FLAME_PILLAR;
        h.entityData.set(DATA_MODE, Mode.FLAME_PILLAR.ordinal());
        h.delayTicks = delayTicks;
        h.durationTicks = 16;
        h.paramA = radius;
        h.damage = damage;
        return h;
    }

    public static DelayedHazardEntity createBurnPool(Level level, JicangguiEntity owner, Vec3 pos,
                                                     float radius, int durationTicks, float tickDamage) {
        DelayedHazardEntity h = new DelayedHazardEntity(JicangguiEntities.DELAYED_HAZARD.get(), level);
        h.setPos(pos);
        h.ownerUuid = owner.getUUID();
        h.mode = Mode.BURN_POOL;
        h.entityData.set(DATA_MODE, Mode.BURN_POOL.ordinal());
        h.delayTicks = 0;
        h.durationTicks = durationTicks;
        h.paramA = radius;
        h.damage = tickDamage;
        return h;
    }

    public static DelayedHazardEntity createFireLane(Level level, JicangguiEntity owner, Vec3 origin, float yaw,
                                                     int delayTicks, float length, float width, float damage) {
        DelayedHazardEntity h = new DelayedHazardEntity(JicangguiEntities.DELAYED_HAZARD.get(), level);
        h.setPos(origin);
        h.setYRot(yaw);
        h.ownerUuid = owner.getUUID();
        h.mode = Mode.FIRE_LANE;
        h.entityData.set(DATA_MODE, Mode.FIRE_LANE.ordinal());
        h.delayTicks = delayTicks;
        h.durationTicks = 12;
        h.paramA = length;
        h.paramB = width;
        h.damage = damage;
        return h;
    }

    public static DelayedHazardEntity createCrossFire(Level level, JicangguiEntity owner, Vec3 center, float yaw,
                                                      int delayTicks, float armLength, float armWidth, float damage) {
        DelayedHazardEntity h = new DelayedHazardEntity(JicangguiEntities.DELAYED_HAZARD.get(), level);
        h.setPos(center);
        h.setYRot(yaw);
        h.ownerUuid = owner.getUUID();
        h.mode = Mode.CROSS_FIRE;
        h.entityData.set(DATA_MODE, Mode.CROSS_FIRE.ordinal());
        h.delayTicks = delayTicks;
        h.durationTicks = 14;
        h.paramA = armLength;
        h.paramB = armWidth;
        h.damage = damage;
        return h;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_MODE, 0);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;
        age++;
        JicangguiEntity owner = resolveOwner();
        if (owner == null || !owner.isAlive()) {
            discard();
            return;
        }

        switch (mode) {
            case FLAME_PILLAR -> {
                if (age == delayTicks) {
                    HitboxHelper.hitRing(owner, position(), 0.0D, paramA, 5.5D,
                            damage, 0.55D, 0.55D, HitboxHelper.ElementTag.FIRE, true);
                    owner.broadcastVfx(VfxKind.FLAME_PILLAR, position(), 0.0F, 0.0F, paramA * 0.65F, 0xFFFF5A10, 24);
                    owner.broadcastVfx(VfxKind.DEBRIS_RING, position(), 0.0F, 0.0F, paramA * 0.5F, 0, 16);
                    level().playSound(null, getX(), getY(), getZ(), JicangguiSounds.FLAME_JET.get(), SoundSource.HOSTILE, 1.35F, 1.15F);
                }
                if (age >= delayTicks + durationTicks) discard();
            }
            case BURN_POOL -> {
                if (age % 10 == 1) {
                    HitboxHelper.hitRing(owner, position(), 0.0D, paramA, 1.4D,
                            damage, 0.08D, 0.0D, HitboxHelper.ElementTag.FIRE, false);
                    owner.broadcastVfx(VfxKind.FIRE_MORTAR_BURST, position(), 0.0F, 0.0F, paramA * 0.55F, 0xFFFF5500, 14);
                }
                if (age >= durationTicks) discard();
            }
            case FIRE_LANE -> {
                if (age == delayTicks) {
                    HitboxHelper.hitOBBAt(owner, position(), getYRot(), paramA * 0.5D, paramB * 0.5D, 4.0D, paramA * 0.5D,
                            damage, 0.65D, 0.45D, HitboxHelper.ElementTag.FIRE, true);
                    Vec3 fwd = HitboxHelper.horizontalForward(getYRot());
                    int count = Math.max(3, (int) (paramA / 2.2F));
                    for (int i = 0; i < count; i++) {
                        Vec3 p = position().add(fwd.scale(1.2D + i * (paramA / count)));
                        owner.broadcastVfx(VfxKind.FLAME_PILLAR, p, getYRot(), 0.0F, paramB * 0.42F, 0xFFFF4E08, 22);
                    }
                    owner.broadcastVfx(VfxKind.CAMERA_SHAKE, position(), 0.0F, 0.0F, 0.65F, 0, 10);
                }
                if (age >= delayTicks + durationTicks) discard();
            }
            case CROSS_FIRE -> {
                if (age == delayTicks) {
                    // 两条互相垂直的火道
                    for (int arm = 0; arm < 2; arm++) {
                        float armYaw = getYRot() + arm * 90.0F;
                        HitboxHelper.hitOBBAt(owner, position(), armYaw, 0.0D, paramB * 0.5D, 4.2D, paramA,
                                damage, 0.60D, 0.45D, HitboxHelper.ElementTag.FIRE, true);
                        Vec3 fwd = HitboxHelper.horizontalForward(armYaw);
                        for (double d = -paramA + 1.2; d <= paramA - 1.2; d += 2.3D) {
                            Vec3 p = position().add(fwd.scale(d));
                            owner.broadcastVfx(VfxKind.FLAME_PILLAR, p, armYaw, 0.0F, paramB * 0.38F, 0xFFFF3810, 22);
                        }
                    }
                    owner.broadcastVfx(VfxKind.CAMERA_SHAKE, position(), 0.0F, 0.0F, 0.7F, 0, 12);
                    level().playSound(null, getX(), getY(), getZ(), JicangguiSounds.FLAME_JET.get(), SoundSource.HOSTILE, 1.45F, 1.0F);
                }
                if (age >= delayTicks + durationTicks) discard();
            }
        }
    }

    @Nullable
    private JicangguiEntity resolveOwner() {
        if (ownerUuid == null || !(level() instanceof ServerLevel sl)) return null;
        return sl.getEntity(ownerUuid) instanceof JicangguiEntity j ? j : null;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
