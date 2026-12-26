package com.plumejade.lensouls.client.fx;

import net.bettercombat.logic.WeaponRegistry;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.fml.ModList;

/**
 * Better Combat 运行时可选隔离桥（仅在检测到 {@code bettercombat} 加载时才触达其类）。
 */
@OnlyIn(Dist.CLIENT)
public final class BetterCombatSlashBridge {

    private static final boolean LOADED = ModList.get().isLoaded("bettercombat");

    private BetterCombatSlashBridge() {
    }

    public static boolean isLoaded() {
        return LOADED;
    }

    /** 判断玩家当前主手是否由 Better Combat 接管挥砍（防止与原版 startAttack 双重触发）。 */
    public static boolean usesBetterCombatSwing(Player player) {
        if (!LOADED || player == null) return false;
        try {
            return Inner.hasWeaponAttributes(player.getMainHandItem());
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static final class Inner {
        private static boolean hasWeaponAttributes(ItemStack stack) {
            if (stack == null || stack.isEmpty()) return false;
            return WeaponRegistry.getAttributes(stack) != null;
        }
    }
}
