package com.plumejade.lensouls.compat.confluence.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 短路鞭炮爆炸队列每 Tick 空转（已精简 firecracker）。
 */
@Pseudo
@Mixin(targets = "org.confluence.mod.common.item.whip.FirecrackerItem", remap = false)
public abstract class ConfluenceFirecrackerItemMixin {

    @Inject(method = "tickBlasts", at = @At("HEAD"), cancellable = true, remap = false)
    private static void lensouls$skipFirecrackerTickBlasts(CallbackInfo ci) {
        ci.cancel();
    }
}
