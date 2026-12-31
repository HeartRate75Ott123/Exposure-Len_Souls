package com.plumejade.lensouls.compat.confluence.mixin;

import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 禁用肉后转化器道具的使用，防止绕过 {@code ModUtils.prepareHardmode} 或误触提示。
 */
@Mixin(targets = "org.confluence.mod.common.item.common.HardmodeConvertorItem", remap = false)
public abstract class ConfluenceHardmodeConvertorItemMixin {

    @Inject(method = "useOn", at = @At("HEAD"), cancellable = true, remap = false)
    private void lensouls$blockHardmodeConvertorUse(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
        if (!context.getLevel().isClientSide()) {
            Player player = context.getPlayer();
            if (player != null) {
                player.displayClientMessage(Component.literal("§e肉后全球世界转化已在当前整合包中禁用。"), true);
            }
        }
        cir.setReturnValue(InteractionResult.FAIL);
    }
}
