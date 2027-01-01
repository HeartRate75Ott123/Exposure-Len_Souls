package com.plumejade.lensouls.flow;

import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * 维度准入与关键召唤物兜底拦截（高于 {@code MirageServer.travel} 的 LOWEST 优先级）。
 * 创造模式玩家不受限制；返程主世界与下界始终放行。
 */
public final class ProgressionGateHandler {
    private static final ResourceLocation THE_SIFT = ResourceLocation.parse("the_sift:the_sift");
    private static final ResourceLocation RAD_DIM = ResourceLocation.parse("radiation_zone_reborn:radiation_zone");
    private static final ResourceLocation PAIMON_DIM = ResourceLocation.parse("wrathofpaimon:fallen_caldera");
    private static final ResourceLocation OTHERSIDE = ResourceLocation.parse("deeperdarker:otherside");
    private static final ResourceLocation SLIME_CROWN = ResourceLocation.parse("confluence:slime_crown");
    private static final ResourceLocation EYE_CRYSTAL = ResourceLocation.parse("legendary_monsters:eye_crystal");

    private ProgressionGateHandler() {
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onDimensionTravel(EntityTravelToDimensionEvent event) {
        if (!HookPermission.enabled()) return;
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isCreative() || player.isSpectator()) {
            return;
        }
        ResourceLocation target = event.getDimension().location();
        if (Level.OVERWORLD.location().equals(target) || Level.NETHER.location().equals(target)) {
            return;
        }

        String required = null;
        String hintKey = null;
        if (THE_SIFT.equals(target)) {
            required = "early.join";
            hintKey = "message.lensouls.flow.gate_sift";
        } else if (RAD_DIM.equals(target)) {
            required = "outpost.won";
            hintKey = "message.lensouls.flow.gate_radiation";
        } else if (PAIMON_DIM.equals(target)) {
            required = "azazel.won";
            hintKey = "message.lensouls.flow.gate_paimon";
        } else if (OTHERSIDE.equals(target)) {
            if (!FlowProgress.hasNode(player, "stage.two") || !FlowProgress.hasNode(player, "dark.warden")) {
                event.setCanceled(true);
                player.sendSystemMessage(Component.translatable("message.lensouls.flow.gate_otherside")
                        .withStyle(ChatFormatting.RED));
            }
            return;
        } else if (Level.END.location().equals(target)) {
            required = "stage.three";
            hintKey = "message.lensouls.flow.gate_end";
        }

        if (required != null && !FlowProgress.hasNode(player, required)) {
            event.setCanceled(true);
            player.sendSystemMessage(Component.translatable(hintKey).withStyle(ChatFormatting.RED));
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onUseSummon(PlayerInteractEvent.RightClickItem event) {
        if (!HookPermission.enabled() || event.getLevel().isClientSide) return;
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isCreative()) return;
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(event.getItemStack().getItem());
        if (SLIME_CROWN.equals(id) && !THE_SIFT.equals(player.level().dimension().location())) {
            event.setCanceled(true);
            player.sendSystemMessage(Component.translatable("message.lensouls.flow.gate_slime_crown")
                    .withStyle(ChatFormatting.RED));
        } else if (EYE_CRYSTAL.equals(id)
                && (!FlowProgress.hasNode(player, "end.devourer") || !FlowProgress.hasNode(player, "end.hunter"))) {
            event.setCanceled(true);
            player.sendSystemMessage(Component.translatable("message.lensouls.flow.gate_eye_crystal")
                    .withStyle(ChatFormatting.RED));
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onUseSummonOnBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!HookPermission.enabled() || event.getLevel().isClientSide) return;
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isCreative()) return;
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(event.getItemStack().getItem());
        if (EYE_CRYSTAL.equals(id)
                && (!FlowProgress.hasNode(player, "end.devourer") || !FlowProgress.hasNode(player, "end.hunter"))) {
            event.setCanceled(true);
            player.sendSystemMessage(Component.translatable("message.lensouls.flow.gate_eye_crystal")
                    .withStyle(ChatFormatting.RED));
        }
    }
}
