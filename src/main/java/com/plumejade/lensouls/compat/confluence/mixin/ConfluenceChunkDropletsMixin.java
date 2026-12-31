package com.plumejade.lensouls.compat.confluence.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 短路区块液滴同步（已精简多余环境液滴交互）。
 */
@Pseudo
@Mixin(targets = "org.confluence.mod.common.attachment.ChunkDropletsData", remap = false)
public abstract class ConfluenceChunkDropletsMixin {

    @Inject(method = "syncDroplets", at = @At("HEAD"), cancellable = true, remap = false)
    private static void lensouls$skipChunkDropletsSync(CallbackInfo ci) {
        ci.cancel();
    }
}
