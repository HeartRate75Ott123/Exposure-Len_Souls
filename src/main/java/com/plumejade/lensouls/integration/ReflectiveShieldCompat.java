package com.plumejade.lensouls.integration;

import com.plumejade.lensouls.combat.CounterRiposteTracker;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * {@code simple_enhancement:reflective_shield} 弹反盾联动（零 Mixin 纯事件）。
 * <p>
 * 拆码确认弹反盾实际行为是「取消一次进入的伤害 + 力量 II 3s」；
 * 在事件被取消且玩家持有弹反盾时，同步赋予 3 秒 {@code counter_riposte} 破招反击窗。
 */
public final class ReflectiveShieldCompat {

    private static final ResourceLocation SHIELD_ID =
            ResourceLocation.fromNamespaceAndPath("simple_enhancement", "reflective_shield");

    private ReflectiveShieldCompat() {}

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onIncomingDamagePostCancel(LivingIncomingDamageEvent event) {
        if (!event.isCanceled()) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player.level().isClientSide()) return;
        if (event.getSource().getEntity() == player) return;
        if (!isShield(player.getMainHandItem()) && !isShield(player.getOffhandItem())) return;

        CounterRiposteTracker.grant(player, 60);
        player.displayClientMessage(
                Component.translatable("message.lensouls.reflective_shield.riposte")
                        .withStyle(ChatFormatting.AQUA), true);
    }

    private static boolean isShield(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        return SHIELD_ID.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }
}
