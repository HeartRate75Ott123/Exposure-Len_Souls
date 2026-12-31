package com.plumejade.lensouls.compat.confluence.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 双端硬锁软核询问包，防止客户端弹窗或任何伪造 C2S 包改写 {@code keepInventory} 游戏规则。
 */
@Mixin(targets = "org.confluence.mod.network.AskForSoftcorePacket", remap = false)
public abstract class ConfluenceAskForSoftcoreMixin {

    @Inject(method = "c2s", at = @At("HEAD"), cancellable = true, remap = false)
    private void lensouls$blockSoftcoreC2S(ServerPlayer player, CallbackInfo ci) {
        ci.cancel();
    }

    @Inject(method = "s2c", at = @At("HEAD"), cancellable = true, remap = false)
    private void lensouls$blockSoftcoreS2C(Player player, CallbackInfo ci) {
        ci.cancel();
    }
}
