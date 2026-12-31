package com.plumejade.lensouls.compat.confluence.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 短路鞭子会话每 Tick 空转（已全量精简鞭子物品）。
 */
@Pseudo
@Mixin(targets = "org.confluence.mod.common.item.whip.WhipSession", remap = false)
public abstract class ConfluenceWhipSessionMixin {

    @Inject(method = "handle", at = @At("HEAD"), cancellable = true, remap = false)
    private static void lensouls$skipWhipSession(CallbackInfo ci) {
        ci.cancel();
    }
}
