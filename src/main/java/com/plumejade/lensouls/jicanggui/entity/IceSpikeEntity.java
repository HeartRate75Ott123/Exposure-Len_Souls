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
 * 二阶段极光冰刺实体（无损地形，带延迟预警 → 高速破土缩放 → 滞留冰晶 → 碎裂消散，命中附深度冰冻 buff）。
 */
public class IceSpikeEntity extends Entity {

    private static final EntityDataAccessor<Integer> DATA_WARMUP =
            SynchedEntityData.defineId(IceSpikeEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_AGE =
            SynchedEntityData.defineId(IceSpikeEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_SCALE =
            SynchedEntityData.defineId(IceSpikeEntity.class, EntityDataSerializers.FLOAT);

    @Nullable
    private UUID ownerUuid;
    private float damage = 12.0F;
    private boolean playSingleSound;
    private int totalLife = 54;
    private boolean erupted;
    /** 客户端本地单调年龄（避免服务端异步同步 DATA_AGE 与客户端 partialTick 错相导致锯齿抽搐） */
    private int clientAge = -1;

    public IceSpikeEntity(EntityType<? extends IceSpikeEntity> type, Level level) {
        super(type, level);
    }

    public static IceSpikeEntity create(Level level, JicangguiEntity owner, Vec3 pos,
                                        int warmupTicks, float scale, float damage, boolean playSingleSound) {
        IceSpikeEntity spike = new IceSpikeEntity(JicangguiEntities.ICE_SPIKE.get(), level);
        spike.setPos(pos);
        spike.setYRot(level.random.nextFloat() * 360.0F);
        spike.ownerUuid = owner.getUUID();
        spike.damage = damage;
        spike.playSingleSound = playSingleSound;
        spike.entityData.set(DATA_WARMUP, Math.max(1, warmupTicks));
        spike.entityData.set(DATA_SCALE, scale);
        spike.totalLife = warmupTicks + 34;
        return spike;
    }

    public int getWarmup() { return entityData.get(DATA_WARMUP); }
    public int getAgeTicks() { return entityData.get(DATA_AGE); }
    public float getSpikeScale() { return entityData.get(DATA_SCALE); }

    /** 客户端渲染破土伸展比例（0 = 埋藏，1 = 完全破土，尾部平滑回缩）。 */
    public float getEruptProgress(float partialTick) {
        int baseAge = level().isClientSide
                ? (clientAge >= 0 ? clientAge : getAgeTicks())
                : getAgeTicks();
        float age = baseAge + partialTick;
        int warmup = getWarmup();
        if (age < warmup) return 0.0F;
        float t = age - warmup;
        if (t < 3.5F) {
            // 极速弹射破土（带微过冲 1.08）
            float u = t / 3.5F;
            return (float) (Math.sin(u * Math.PI * 0.5D) * 1.08D);
        }
        if (t < 6.0F) {
            // 过冲平滑回落至 1.00，消除 1.08 -> 1.00 硬跳变
            float u = (t - 3.5F) / 2.5F;
            float smooth = u * u * (3.0F - 2.0F * u);
            return 1.08F - 0.08F * smooth;
        }
        if (t < 24.0F) return 1.0F;
        float u = Math.min(1.0F, (t - 24.0F) / 10.0F);
        // 平滑缓动回缩入地
        return Math.max(0.0F, 1.0F - u * u * (3.0F - 2.0F * u));
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (level().isClientSide && DATA_AGE.equals(key)) {
            int serverAge = entityData.get(DATA_AGE);
            if (clientAge < 0 || Math.abs(serverAge - clientAge) > 3) {
                clientAge = serverAge;
            }
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_WARMUP, 12);
        builder.define(DATA_AGE, 0);
        builder.define(DATA_SCALE, 1.0F);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            if (clientAge < 0) {
                clientAge = getAgeTicks();
            } else {
                clientAge++;
            }
            return;
        }
        int age = getAgeTicks() + 1;
        entityData.set(DATA_AGE, age);
        int warmup = getWarmup();
        if (!erupted && age >= warmup) {
            erupted = true;
            JicangguiEntity owner = resolveOwner();
            if (owner != null) {
                float r = 1.25F * getSpikeScale();
                HitboxHelper.hitRing(owner, position(), 0.0D, r, 3.2D * getSpikeScale(),
                        damage, 0.45D, 0.58D, HitboxHelper.ElementTag.FROST, false);
                owner.broadcastVfx(VfxKind.ICE_SPIKE_ERUPT, position(), getYRot(), 0.0F, getSpikeScale(), 0xFF5CF4FF, 18);
                owner.broadcastVfx(VfxKind.DEBRIS_RING, position(), 0.0F, 0.0F, 0.75F, 0, 14);
            }
            if (playSingleSound) {
                level().playSound(null, getX(), getY(), getZ(),
                        JicangguiSounds.ICE_SPIKE_SINGLE.get(), SoundSource.HOSTILE, 1.35F, 0.95F + random.nextFloat() * 0.15F);
            }
        }
        if (age >= totalLife) {
            discard();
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
