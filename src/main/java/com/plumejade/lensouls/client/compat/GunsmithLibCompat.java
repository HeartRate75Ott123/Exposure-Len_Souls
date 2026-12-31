package com.plumejade.lensouls.client.compat;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;

/**
 * Gunsmith Lib（gunsmithlib）软依赖兼容。
 * <p>
 * 手持其武器且支持切换弹种/变体或多部件时，优先交给 Gunsmith Lib 的按键处理，
 * 镜魂转换器按键让位；其余情况正常触发镜魂转换器。
 */
public final class GunsmithLibCompat {
    private static boolean initialized = false;
    private static boolean available = false;
    private static KeyMapping switchKey;
    private static Method variantSetOf;
    private static Method variantSetParts;
    private static Method getAvailableVariants;
    private static Method isReloading;
    private static Method onShortPress;
    private static Method onLongPress;

    private GunsmithLibCompat() {
    }

    private static void init() {
        if (initialized) return;
        initialized = true;
        if (!ModList.get().isLoaded("gunsmithlib")) return;
        try {
            Class<?> keyClass = Class.forName(
                    "mod.chloeprime.gunsmithlib.client.input.SwitchPartOrAmmoTypeKey"
            );
            switchKey = (KeyMapping) keyClass.getField("KEY_MAPPING").get(null);
            onShortPress = keyClass.getDeclaredMethod("onShortPress");
            onShortPress.setAccessible(true);
            onLongPress = keyClass.getDeclaredMethod("onLongPress");
            onLongPress.setAccessible(true);

            Class<?> setClass = Class.forName(
                    "mod.chloeprime.gunsmithlib.common.gunpack_extension.gun.ammo_variant.GunAmmoVariantSet"
            );
            variantSetOf = setClass.getMethod("of", ItemStack.class);
            variantSetParts = setClass.getMethod("parts");

            Class<?> systemClass = Class.forName(
                    "mod.chloeprime.gunsmithlib.common.gunpack_extension.gun.ammo_variant.AmmoVariantSystem"
            );
            getAvailableVariants = systemClass.getMethod("getAvailableVariants", ItemStack.class);

            Class<?> clientClass = Class.forName("mod.chloeprime.gunsmithlib.client.GunsmithLibClient");
            isReloading = clientClass.getMethod("isReloading");

            available = true;
        } catch (Throwable ignored) {
            available = false;
        }
    }

    /** 主手武器是否支持切换变体/弹种（可选含多部件）。 */
    public static boolean canSwitch(ItemStack mainHand, boolean includeParts) {
        init();
        if (!available || mainHand.isEmpty()) return false;
        try {
            Optional<?> optSet = (Optional<?>) variantSetOf.invoke(null, mainHand);
            if (optSet.isEmpty()) return false;
            List<?> variants = (List<?>) getAvailableVariants.invoke(null, mainHand);
            if (variants.size() > 1) return true;
            if (includeParts) {
                List<?> parts = (List<?>) variantSetParts.invoke(optSet.get());
                return parts.size() > 1;
            }
            return false;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * 在镜魂转换器按下时调用。
     *
     * @param converterKey           镜魂转换器的 KeyMapping（动态判断是否与 Gunsmith Lib 同键）
     * @param openWheelOnDifferentKey 不同键时：有多个弹种/变体优先开轮盘；仅有多个部件时切部件
     * @return true 表示已优先交给 Gunsmith Lib（或换弹中拦截），本次不要触发镜魂转换器
     */
    public static boolean tryIntercept(KeyMapping converterKey, boolean openWheelOnDifferentKey) {
        init();
        if (!available) return false;
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return false;
        ItemStack mainHand = player.getMainHandItem();

        // 只要支持多弹种/变体 OR 多部件，都算 Gunsmith Lib 可触发
        if (!canSwitch(mainHand, true)) {
            return false;
        }

        // 同键：直接放行给 Gunsmith Lib 原生的短按/长按监听处理
        if (converterKey != null && switchKey != null && converterKey.same(switchKey)) {
            return true;
        }

        // 不同键：换弹中保持拦截避免误触，否则主动触发 Gunsmith Lib
        try {
            if ((boolean) isReloading.invoke(null)) {
                return true;
            }
            if (openWheelOnDifferentKey) {
                List<?> variants = (List<?>) getAvailableVariants.invoke(null, mainHand);
                if (variants.size() > 1) {
                    onLongPress.invoke(null);
                } else {
                    onShortPress.invoke(null);
                }
            } else {
                onShortPress.invoke(null);
            }
        } catch (Throwable ignored) {
            return false;
        }
        return true;
    }
}
