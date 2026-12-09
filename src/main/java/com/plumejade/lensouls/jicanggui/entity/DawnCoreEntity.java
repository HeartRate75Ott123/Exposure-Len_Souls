package com.plumejade.lensouls.jicanggui.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.function.BiConsumer;

/**
 * 「朝之核（Core of Dawn）」— 五指悬庭广场中央交互与演出核心实体。
 * <p>
 * 可随区块持久化存档，无重力、不可被推挤、火焰免疫、不可被普通攻击破坏（仅创造模式 {@code /kill} 可移除）。
 */
public class DawnCoreEntity extends Entity {

    /** 广场中央待交互态（开战前） */
    public static final int MODE_IDLE_CENTER = 0;
    /** 演出中被季沧癸举起态 */
    public static final int MODE_HELD_BY_BOSS = 1;
    /** 季沧癸死亡尸体位浮现，等待重燃黎明交互 */
    public static final int MODE_POST_DEATH = 2;
    /** 重燃黎明升空态 */
    public static final int MODE_ASCENDING = 3;

    private static final EntityDataAccessor<Integer> DATA_MODE =
            SynchedEntityData.defineId(DawnCoreEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<BlockPos> DATA_ARENA_CENTER =
            SynchedEntityData.defineId(DawnCoreEntity.class, EntityDataSerializers.BLOCK_POS);
    private static final EntityDataAccessor<Float> DATA_PULSE =
            SynchedEntityData.defineId(DawnCoreEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_CORRUPTION =
            SynchedEntityData.defineId(DawnCoreEntity.class, EntityDataSerializers.FLOAT);

    /**
     * 服务端右键交互回调入口（由后续开战 / 战后演出模块挂载）。
     */
    @Nullable
    public static BiConsumer<DawnCoreEntity, ServerPlayer> serverInteractHandler;

    /** 客户端可选 Photon 2 环绕微粒钩子（由 {@code JicangguiClientEvents.init} 注入，保持服务端零 client 依赖）。 */
    @Nullable
    public static java.util.function.Consumer<DawnCoreEntity> clientAuraTickHandler;

    public DawnCoreEntity(EntityType<? extends DawnCoreEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_MODE, MODE_IDLE_CENTER);
        builder.define(DATA_ARENA_CENTER, BlockPos.ZERO);
        builder.define(DATA_PULSE, 1.0F);
        builder.define(DATA_CORRUPTION, 0.0F);
    }

    public int getMode() {
        return this.entityData.get(DATA_MODE);
    }

    public void setMode(int mode) {
        this.entityData.set(DATA_MODE, mode);
    }

    public BlockPos getArenaCenter() {
        return this.entityData.get(DATA_ARENA_CENTER);
    }

    public void setArenaCenter(BlockPos pos) {
        this.entityData.set(DATA_ARENA_CENTER, pos.immutable());
    }

    public float getPulse() {
        return this.entityData.get(DATA_PULSE);
    }

    public void setPulse(float pulse) {
        this.entityData.set(DATA_PULSE, pulse);
    }

    /** 魔化进度 0.0（纯净圣金）→ 1.0（完全恶魔红蚀核），驱动内核材质与流光着色器无缝演变。 */
    public float getCorruption() {
        return Mth.clamp(this.entityData.get(DATA_CORRUPTION), 0.0F, 1.0F);
    }

    public void setCorruption(float corruption) {
        this.entityData.set(DATA_CORRUPTION, Mth.clamp(corruption, 0.0F, 1.0F));
    }

    public boolean isInteractable() {
        int mode = getMode();
        return mode == MODE_IDLE_CENTER || mode == MODE_POST_DEATH;
    }

    /** 灵动复合上下漂浮偏移（实体内核与 AFTER_LEVEL 着色器光弧共用同一曲线，完全同步）。 */
    public float getHoverOffset(float partialTick) {
        int mode = getMode();
        if (mode == MODE_ASCENDING) return 0.0F;
        float age = this.tickCount + partialTick;
        if (mode == MODE_HELD_BY_BOSS) {
            float c = getCorruption();
            // 举起初期保持轻盈悬浮，魔化加深时转为温和克制的能量搏动（避免高频抽搐）
            float gentle = Mth.sin(age * 0.11F) * (0.08F * (1.0F - c * 0.50F));
            float throb = Mth.sin(age * 0.62F) * (0.022F * c * c);
            return gentle + throb;
        }
        float amp = 0.24F;
        return Mth.sin(age * 0.085F) * amp + Mth.sin(age * 0.19F + 0.7F) * (amp * 0.24F);
    }

    /** 视觉核心中心世界坐标（含灵动漂浮偏移）。 */
    public Vec3 getVisualCenter(float partialTick) {
        double ix = Mth.lerp(partialTick, this.xo, this.getX());
        double iy = Mth.lerp(partialTick, this.yo, this.getY()) + this.getBbHeight() * 0.5D + getHoverOffset(partialTick);
        double iz = Mth.lerp(partialTick, this.zo, this.getZ());
        return new Vec3(ix, iy, iz);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide && clientAuraTickHandler != null) {
            clientAuraTickHandler.accept(this);
        }
    }

    @Override
    public boolean isPickable() {
        return !this.isRemoved() && isInteractable();
    }

    @Override
    public float getPickRadius() {
        return 0.2F;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    public boolean isNoGravity() {
        return true;
    }

    @Override
    public boolean fireImmune() {
        return true;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            if (!this.level().isClientSide) {
                this.discard();
            }
            return true;
        }
        return false;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || !isInteractable()) {
            return InteractionResult.PASS;
        }
        if (!this.level().isClientSide && player instanceof ServerPlayer serverPlayer) {
            BiConsumer<DawnCoreEntity, ServerPlayer> handler = serverInteractHandler;
            if (handler != null) {
                handler.accept(this, serverPlayer);
            } else {
                serverPlayer.displayClientMessage(
                        Component.literal("§e[朝之核] §7当前尚未挂载演出回调（mode=" + getMode() + "）"),
                        false
                );
            }
        }
        // 返回 CONSUME（而非 sidedSuccess）避免客户端先播一遍原版右键挥手再播演出伸手造成二次交互动画
        return InteractionResult.CONSUME;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 128.0D * 128.0D;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.contains("Mode")) {
            setMode(tag.getInt("Mode"));
        }
        if (tag.contains("ArenaCenterX") && tag.contains("ArenaCenterY") && tag.contains("ArenaCenterZ")) {
            setArenaCenter(new BlockPos(
                    tag.getInt("ArenaCenterX"),
                    tag.getInt("ArenaCenterY"),
                    tag.getInt("ArenaCenterZ")
            ));
        }
        if (tag.contains("Pulse")) {
            setPulse(tag.getFloat("Pulse"));
        }
        if (tag.contains("Corruption")) {
            setCorruption(tag.getFloat("Corruption"));
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("Mode", getMode());
        BlockPos center = getArenaCenter();
        tag.putInt("ArenaCenterX", center.getX());
        tag.putInt("ArenaCenterY", center.getY());
        tag.putInt("ArenaCenterZ", center.getZ());
        tag.putFloat("Pulse", getPulse());
        tag.putFloat("Corruption", getCorruption());
    }
}
