package com.plumejade.lensouls.compat.confluence.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 短路雷击特效客户端每 Tick 空转（thunderstrike 已精简）。
 */
@Pseudo
@Mixin(targets = "org.confluence.mod.client.effect.ThunderstrikeVfx", remap = false)
public abstract class ConfluenceThunderstrikeVfxMixin {

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true, remap = false)
    private static void lensouls$skipThunderstrikeTick(CallbackInfo ci) {
        ci.cancel();
    }
}
