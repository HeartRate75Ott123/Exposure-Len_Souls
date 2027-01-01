package com.plumejade.lensouls.combat.xuyushi;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * 「虚与实」双武器切换本体。
 * <p>
 * 仅在原装本体态右键可打开红/蓝槽配置界面；切出红/蓝槽后玩家直接手持原生武器。
 */
public class XuYuShiItem extends SwordItem {

    public XuYuShiItem(Properties properties) {
        super(Tiers.IRON, properties.attributes(SwordItem.createAttributes(Tiers.IRON, 3, -2.4f)));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResultHolder.pass(stack);
        }
        if (!level.isClientSide() && player instanceof ServerPlayer sp) {
            sp.openMenu(new SimpleMenuProvider(
                    (id, inv, p) -> new XuYuShiMenu(id, inv, stack),
                    Component.translatable("item.lensouls.xu_yu_shi")));
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.lensouls.xu_yu_shi.desc1").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.lensouls.xu_yu_shi.desc2").withStyle(ChatFormatting.DARK_AQUA));
    }
}
