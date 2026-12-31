package com.plumejade.lensouls.compat.confluence.mixin.client;

import net.neoforged.neoforge.client.event.ScreenEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 取消汇流在主菜单注入的成就按钮以及在背包/创造背包注入的 ExtraInventory 按钮。
 * 旧存档 ExtraInventory 物品已由服务端登录迁移及 {@code /lensouls confluence retrieve_extra} 安全托管。
 */
@Mixin(targets = "org.confluence.mod.client.event.GameClientEvents", remap = false)
public abstract class ConfluenceGameClientEventsMixin {

    @Inject(method = "screen$Init$Post", at = @At("HEAD"), cancellable = true, remap = false)
    private static void lensouls$hideConfluenceScreenButtons(ScreenEvent.Init.Post event, CallbackInfo ci) {
        ci.cancel();
    }
}
