package com.plumejade.lensouls.combat.xuyushi;

import net.minecraft.ChatFormatting;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/** 在携带「虚与实」数据包的原生武器上追加青金色槽位与内容提示。 */
public final class XuYuShiTooltipHandler {

    private XuYuShiTooltipHandler() {}

    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        CompoundTag root = XuYuShiData.readRoot(stack);
        if (root == null) return;

        String active = XuYuShiData.getActiveSlot(stack);
        String slotKey = switch (active) {
            case XuYuShiData.SLOT_RED -> "xuyushi.lensouls.slot.red";
            case XuYuShiData.SLOT_BLUE -> "xuyushi.lensouls.slot.blue";
            default -> "xuyushi.lensouls.slot.body";
        };
        event.getToolTip().add(Component.translatable("tooltip.lensouls.xuyushi.header",
                Component.translatable(slotKey)).withStyle(ChatFormatting.GOLD));

        RegistryAccess access = event.getEntity() != null
                ? event.getEntity().registryAccess()
                : (event.getContext().registries() instanceof RegistryAccess ra ? ra : null);
        if (access == null) return;

        ItemStack red = XuYuShiData.getDisplaySlotStack(stack, XuYuShiData.SLOT_RED, access);
        ItemStack blue = XuYuShiData.getDisplaySlotStack(stack, XuYuShiData.SLOT_BLUE, access);
        if (!red.isEmpty()) {
            event.getToolTip().add(Component.literal("  ")
                    .append(Component.translatable("tooltip.lensouls.xuyushi.red_item", red.getHoverName()))
                    .withStyle(ChatFormatting.RED));
        }
        if (!blue.isEmpty()) {
            event.getToolTip().add(Component.literal("  ")
                    .append(Component.translatable("tooltip.lensouls.xuyushi.blue_item", blue.getHoverName()))
                    .withStyle(ChatFormatting.AQUA));
        }
    }
}
