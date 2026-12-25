package com.plumejade.lensouls.ncorp.labyrinth;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * 镜像迷宫大厅中央静立的 N公司2级员工引导体。
 * <p>
 * 复用与正式 Boss 完全一致的 Geo 模型与贴图；
 * 右键交互弹出暗房血色对话框（{@code ....这不是我的经验....}），
 * 确认后切换 {@code TWITCHING=true} 播放高频抽搐动画，随后无缝替换为正式 Boss 开战。
 */
public final class LabyrinthGuideEntity extends PathfinderMob implements GeoEntity {

    private static final EntityDataAccessor<Boolean> TWITCHING =
            SynchedEntityData.defineId(LabyrinthGuideEntity.class, EntityDataSerializers.BOOLEAN);

    private static final RawAnimation ANIM_IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation ANIM_TWITCH = RawAnimation.begin().thenLoop("idle_twitch");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public LabyrinthGuideEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        setNoAi(true);
        setPersistenceRequired();
        setInvulnerable(true);
        setSilent(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(TWITCHING, false);
    }

    public boolean isTwitching() {
        return this.entityData.get(TWITCHING);
    }

    public void setTwitching(boolean value) {
        this.entityData.set(TWITCHING, value);
    }

    @Override public boolean hurt(DamageSource source, float amount) { return false; }
    @Override public boolean isAttackable() { return false; }
    @Override public void push(Entity other) {}
    @Override public boolean isPushable() { return false; }
    @Override public boolean canBeLeashed() { return false; }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (player instanceof ServerPlayer sp) {
            LabyrinthServer.openDialogue(sp, this);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "guide_ctrl", 2, state -> {
            state.setAnimation(isTwitching() ? ANIM_TWITCH : ANIM_IDLE);
            return PlayState.CONTINUE;
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
