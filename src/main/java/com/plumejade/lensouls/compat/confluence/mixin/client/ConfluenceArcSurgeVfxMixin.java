package com.plumejade.lensouls.compat.confluence.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 短路弧涌特效客户端每 Tick 空转（arc_surge 已精简）。
 */
@Pseudo
@Mixin(targets = "org.confluence.mod.client.effect.ArcSurgeVfx", remap = false)
public abstract class ConfluenceArcSurgeVfxMixin {

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true, remap = false)
    private static void lensouls$skipArcSurgeTick(CallbackInfo ci) {
        ci.cancel();
    }
}
