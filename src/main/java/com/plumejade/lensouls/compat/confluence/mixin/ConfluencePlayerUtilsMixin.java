package com.plumejade.lensouls.compat.confluence.mixin;

import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 取消汇流 Boss 战死亡强制复活延时（返回 0 秒），让死亡流程严格遵循整合包规则。
 */
@Mixin(targets = "org.confluence.mod.util.PlayerUtils", remap = false)
public abstract class ConfluencePlayerUtilsMixin {

    @Inject(method = "getRespawnWaitTime", at = @At("HEAD"), cancellable = true, remap = false)
    private static void lensouls$zeroRespawnWaitTime(ServerPlayer player, CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(0);
    }
}
