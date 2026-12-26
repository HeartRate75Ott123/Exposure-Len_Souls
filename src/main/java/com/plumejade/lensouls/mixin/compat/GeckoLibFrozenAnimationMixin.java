package com.plumejade.lensouls.mixin.compat;

import com.plumejade.lensouls.client.fx.FrozenPoseManager;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.GeoModel;

@Mixin(value = GeoModel.class, remap = false)
public abstract class GeckoLibFrozenAnimationMixin<T extends GeoAnimatable> {

    @Shadow
    private double animTime;

    @Shadow
    private double lastGameTickTime;

    @Shadow
    private long lastRenderedInstance;

    @Unique
    private boolean lensouls$savedSharedClock;

    @Unique
    private double lensouls$prevAnimTime;

    @Unique
    private double lensouls$prevLastGameTick;

    @Inject(method = "handleAnimations", at = @At("HEAD"), cancellable = true, require = 0)
    private void lensouls$lockFrozenGeckoClock(T animatable, long instanceId,
                                               AnimationState<T> animationState, float partialTick,
                                               CallbackInfo ci) {
        this.lensouls$savedSharedClock = false;
        if (!(animatable instanceof Entity entity) || entity instanceof Player || animationState == null) {
            return;
        }
        Double tickData = animationState.getData(DataTickets.TICK);
        double currentTick = tickData != null ? tickData : (double) entity.tickCount;
        AnimatableManager<T> manager = lensouls$getManager(animatable, instanceId);

        if (FrozenPoseManager.shouldFreeze(entity)) {
            double frozenTick = FrozenPoseManager.getOrCaptureGeckoTick(entity, currentTick);
            double fallbackAnim = this.animTime > 0.0 ? this.animTime : frozenTick;
            double frozenAnimTime = FrozenPoseManager.getOrCaptureGeckoAnimTime(entity, fallbackAnim);
            animationState.setData(DataTickets.TICK, frozenTick);
            animationState.animationTick = frozenAnimTime;

            // Single-instance consecutive render: shared bones already hold this entity's exact frozen pose.
            if (instanceId == this.lastRenderedInstance && manager != null && !manager.isFirstTick()) {
                manager.updatedAt(frozenTick);
                ci.cancel();
                return;
            }

            // Multi-instance shared GeoModel (e.g. boss + clone) or first tick: isolate shared model clock
            // so evaluating this frozen entity's bones does not drift or corrupt other instances.
            this.lensouls$prevAnimTime = this.animTime;
            this.lensouls$prevLastGameTick = this.lastGameTickTime;
            this.lensouls$savedSharedClock = true;
            this.animTime = frozenAnimTime;
            this.lastGameTickTime = frozenTick;
            if (manager != null && !manager.isFirstTick()) {
                manager.updatedAt(frozenTick - 1.0E-4);
            }
        } else if (FrozenPoseManager.consumeJustUnfroze(entity.getId())) {
            double effectiveTick = currentTick + partialTick;
            this.lastGameTickTime = effectiveTick;
            if (manager != null) {
                manager.updatedAt(effectiveTick - 1.0E-4);
            }
        }
    }

    @Inject(method = "handleAnimations", at = @At("RETURN"), require = 0)
    private void lensouls$restoreSharedGeckoClock(T animatable, long instanceId,
                                                  AnimationState<T> animationState, float partialTick,
                                                  CallbackInfo ci) {
        if (this.lensouls$savedSharedClock) {
            this.animTime = this.lensouls$prevAnimTime;
            this.lastGameTickTime = this.lensouls$prevLastGameTick;
            this.lensouls$savedSharedClock = false;
        }
    }

    @Unique
    private AnimatableManager<T> lensouls$getManager(T animatable, long instanceId) {
        if (animatable.getAnimatableInstanceCache() == null) return null;
        return animatable.getAnimatableInstanceCache().getManagerForId(instanceId);
    }
}