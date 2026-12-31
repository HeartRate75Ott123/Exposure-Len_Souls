package com.plumejade.lensouls.compat.confluence.mixin;

import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 禁用汇流永久成长消耗品（生命水晶、生命果、魔力水晶、奥术水晶等）的新使用；
 * 保留注册 ID 与旧存档玩家既有属性上限不篡改。
 */
@Mixin(targets = {
        "org.confluence.mod.common.item.common.EverBeneficialItem",
        "org.confluence.mod.common.item.mana.ManaCrystalItem",
        "org.confluence.mod.common.item.mana.ArcaneCrystalItem",
        "org.confluence.mod.common.item.mana.RecallManaCrystalItem"
}, remap = false)
public abstract class ConfluenceProgressionItemMixin {

    @Inject(method = "use", at = @At("HEAD"), cancellable = true, remap = false)
    private void lensouls$blockPermanentUpgradeUse(
            Level level, Player player, InteractionHand hand,
            CallbackInfoReturnable<InteractionResultHolder<ItemStack>> cir) {
        if (!level.isClientSide()) {
            player.displayClientMessage(Component.literal("§e此永久成长消耗品已在当前整合包中禁用。"), true);
        }
        cir.setReturnValue(InteractionResultHolder.fail(player.getItemInHand(hand)));
    }
}
