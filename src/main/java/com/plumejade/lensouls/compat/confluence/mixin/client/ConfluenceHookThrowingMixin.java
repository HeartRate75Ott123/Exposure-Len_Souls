package com.plumejade.lensouls.compat.confluence.mixin.client;

import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 屏蔽汇流钩爪按键处理（避免与 TaCZ R 换弹键冲突）。
 */
@Mixin(targets = "org.confluence.mod.client.handler.HookThrowingHandler", remap = false)
public abstract class ConfluenceHookThrowingMixin {

    @Inject(method = "handle", at = @At("HEAD"), cancellable = true, remap = false)
    private static void lensouls$disableHookThrowing(LocalPlayer player, CallbackInfo ci) {
        ci.cancel();
    }
}
