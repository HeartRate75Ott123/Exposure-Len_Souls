package com.plumejade.lensouls.compat.confluence.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 短路风速状态每 Tick 更新与全局发包。
 */
@Pseudo
@Mixin(targets = "org.confluence.mod.common.wind.WindState", remap = false)
public abstract class ConfluenceWindStateMixin {

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true, remap = false)
    private void lensouls$skipWindTick(CallbackInfo ci) {
        ci.cancel();
    }
}
