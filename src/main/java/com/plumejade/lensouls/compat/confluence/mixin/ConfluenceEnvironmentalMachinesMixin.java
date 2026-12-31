package com.plumejade.lensouls.compat.confluence.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 短路环境机器每 Tick 采样与状态同步。
 */
@Pseudo
@Mixin(targets = "org.confluence.mod.common.data.saved.EnvironmentalMachines", remap = false)
public abstract class ConfluenceEnvironmentalMachinesMixin {

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true, remap = false)
    private void lensouls$skipEnvironmentalMachinesTick(CallbackInfo ci) {
        ci.cancel();
    }
}
