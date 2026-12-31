package com.plumejade.lensouls.client.menu;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.Locale;

/**
 * Tracks the target dimension during login and dimension transfers and resolves clean localized names
 * for all dimensions in the Photo Wanderer modpack.
 */
public final class DimensionNames {

    @Nullable
    private static volatile ResourceLocation pendingDimension;

    private DimensionNames() {
    }

    public static void setPending(@Nullable ResourceKey<Level> key) {
        pendingDimension = key != null ? key.location() : null;
    }

    public static void clear() {
        pendingDimension = null;
    }

    @Nullable
    public static ResourceLocation activeDimension() {
        if (pendingDimension != null) {
            return pendingDimension;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.level != null) {
            return mc.level.dimension().location();
        }
        return null;
    }

    public static Component loadingLabel() {
        ResourceLocation dim = activeDimension();
        if (dim == null) {
            return Component.literal("加载中");
        }
        return Component.literal("加载中  ·  ").append(displayName(dim));
    }

    public static Component displayName(ResourceLocation dim) {
        String key = "dimension." + dim.getNamespace() + "." + dim.getPath().replace('/', '.');
        if (I18n.exists(key)) {
            return Component.translatable(key);
        }
        // Secondary convention used by a few mods
        String alt = "dimension." + dim.getNamespace() + "." + dim.getPath().replace("_", "");
        if (I18n.exists(alt)) {
            return Component.translatable(alt);
        }
        return Component.literal(prettify(dim.getPath()));
    }

    private static String prettify(String path) {
        String[] parts = path.replace('/', ' ').replace('_', ' ').split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(p.charAt(0)));
            if (p.length() > 1) sb.append(p.substring(1).toLowerCase(Locale.ROOT));
        }
        return sb.isEmpty() ? path : sb.toString();
    }
}
