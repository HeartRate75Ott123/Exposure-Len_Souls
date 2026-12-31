package com.plumejade.lensouls.compat.confluence.mixin;

import com.plumejade.lensouls.compat.confluence.ConfluenceReflectionBridge;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 解除明胶水晶（史莱姆皇后）对全球肉后神圣群系的硬性绑定，
 * 改为「位于主世界且已击败血肉墙/血肉之丘」即可召唤。
 */
@Mixin(targets = "org.confluence.mod.common.item.common.GelatinCrystalItem", remap = false)
public abstract class ConfluenceGelatinCrystalMixin {

    @Inject(method = "lambda$new$0", at = @At("HEAD"), cancellable = true, remap = false)
    private static void lensouls$allowOverworldAfterFlesh(Player player, CallbackInfoReturnable<Boolean> cir) {
        if (player.level().dimension() != Level.OVERWORLD) {
            if (!player.level().isClientSide()) {
                player.displayClientMessage(Component.literal("§e请在主世界使用明胶水晶召唤史莱姆皇后。"), true);
            }
            cir.setReturnValue(false);
            return;
        }
        boolean ok = ConfluenceReflectionBridge.isFleshDefeated();
        if (!ok && !player.level().isClientSide()) {
            player.displayClientMessage(Component.literal("§c需先击败血肉墙或血肉之丘后才可召唤史莱姆皇后。"), true);
        }
        cir.setReturnValue(ok);
    }
}
