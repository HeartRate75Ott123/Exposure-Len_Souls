package com.plumejade.lensouls.compat.confluence.mixin.client;

import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 屏蔽汇流枪械客户端输入处理（射击/瞄准/检视），避免与 TaCZ 枪械冲突。
 */
@Mixin(targets = "org.confluence.mod.client.handler.GunHandler", remap = false)
public abstract class ConfluenceGunHandlerMixin {

    @Inject(method = "handle", at = @At("HEAD"), cancellable = true, remap = false)
    private static void lensouls$disableConfluenceGuns(LocalPlayer player, boolean attackDown, CallbackInfo ci) {
        ci.cancel();
    }
}
