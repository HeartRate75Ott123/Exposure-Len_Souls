package com.plumejade.lensouls.compat.confluence.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 屏蔽汇流非核心快捷键轮询（快速增益、套装技能、快捷喝药/喝魔、额外背包、坐骑切换）。
 */
@Mixin(targets = "org.confluence.mod.client.handler.KeyRequestHandler", remap = false)
public abstract class ConfluenceKeyRequestMixin {

    @Inject(method = "handle", at = @At("HEAD"), cancellable = true, remap = false)
    private static void lensouls$disableKeyRequests(CallbackInfo ci) {
        ci.cancel();
    }
}
