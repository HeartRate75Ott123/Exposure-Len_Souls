package com.plumejade.lensouls.mixin.client;

import com.plumejade.lensouls.client.fx.FrozenPoseManager;
import net.minecraft.client.DeltaTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(DeltaTracker.Timer.class)
abstract class FrozenRenderTimeMixin {
    @Inject(method = "getGameTimeDeltaPartialTick", at = @At("HEAD"), cancellable = true)
    private void lensouls$modelTime(boolean runsNormally, CallbackInfoReturnable<Float> cir) {
        Float time = FrozenPoseManager.renderTime();
        if (time != null) cir.setReturnValue(time);
    }
}
