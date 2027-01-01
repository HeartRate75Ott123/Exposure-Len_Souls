package com.plumejade.lensouls.flow;

import javax.annotation.Nullable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.util.FakePlayer;

/**
 * Server-side crafting rules for Hooked outputs: Wish 1 unlocks wood, Wish 2 unlocks the rest.
 * 首单测试开关已拆除，规则常开。
 */
public final class HookPermission {
    private HookPermission() {
    }

    public static boolean enabled() {
        return true;
    }

    public static boolean allows(@Nullable Player player, ItemStack result) {
        if (!enabled() || result.isEmpty()) {
            return true;
        }

        ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(result.getItem());
        if (!"hooked".equals(itemId.getNamespace())) {
            return true;
        }

        if (!(player instanceof ServerPlayer serverPlayer) || serverPlayer instanceof FakePlayer) {
            return switch (itemId.getPath()) {
                case "wood_hook", "iron_hook", "diamond_hook", "redstone_hook", "ender_hook" -> false;
                default -> true;
            };
        }

        return switch (itemId.getPath()) {
            case "wood_hook" -> FlowProgress.hasNode(serverPlayer, "king.wish1");
            case "iron_hook", "diamond_hook", "redstone_hook", "ender_hook" ->
                    FlowProgress.hasNode(serverPlayer, "king.wish2");
            default -> true;
        };
    }

    /** Opts an independent workstation's ResultSlot subclass into the stale-result check. */
    public interface GatedResultSlot {
    }
}
