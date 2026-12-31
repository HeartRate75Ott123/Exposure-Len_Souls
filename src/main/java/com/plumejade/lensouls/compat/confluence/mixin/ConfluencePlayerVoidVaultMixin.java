package com.plumejade.lensouls.compat.confluence.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 短路虚空袋容器每 Tick 内容更新与同步（虚空袋已精简）。
 */
@Pseudo
@Mixin(targets = "org.confluence.mod.common.attachment.PlayerVoidVaultContainer", remap = false)
public abstract class ConfluencePlayerVoidVaultMixin {

    @Inject(method = "tickContents", at = @At("HEAD"), cancellable = true, remap = false)
    private static void lensouls$skipVoidVaultTick(CallbackInfo ci) {
        ci.cancel();
    }

    @Inject(method = "sync", at = @At("HEAD"), cancellable = true, remap = false)
    private void lensouls$skipVoidVaultSync(CallbackInfo ci) {
        ci.cancel();
    }
}
