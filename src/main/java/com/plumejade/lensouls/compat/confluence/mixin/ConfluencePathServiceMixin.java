package com.plumejade.lensouls.compat.confluence.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 短路汇流电路寻路每 Tick 空转循环（保留 Boss 战斗无关）。
 */
@Pseudo
@Mixin(targets = "org.confluence.mod.common.block.functional.network.PathService", remap = false)
public abstract class ConfluencePathServiceMixin {

    @Inject(method = "pathFindingTick", at = @At("HEAD"), cancellable = true, remap = false)
    private void lensouls$skipPathFindingTick(CallbackInfo ci) {
        ci.cancel();
    }
}
