package com.plumejade.lensouls.compat.confluence.mixin;

import com.plumejade.lensouls.compat.confluence.ConfluenceReflectionBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 阻断 {@code ModUtils.prepareHardmode()}：防止肉山击败后置位 {@code secretFlag |= 4}、
 * 显形绿藻矿及启动全局肉后世界转化。{@code KillBoard.defeat} 击杀记录与宝藏袋不受影响。
 */
@Mixin(targets = "org.confluence.mod.util.ModUtils", remap = false)
public abstract class ConfluenceModUtilsMixin {

    @Inject(method = "prepareHardmode", at = @At("HEAD"), cancellable = true, remap = false)
    private static void lensouls$blockPrepareHardmode(CallbackInfo ci) {
        ConfluenceReflectionBridge.logHardmodeBlockedOnce();
        ci.cancel();
    }
}
