package com.plumejade.lensouls.equipset;

import java.util.Locale;

/**
 * 装备套装模块支持的 6 个标准槽位。
 * <p>
 * 保持纯 Java（不直接依赖 Minecraft 类），方便离线单元测试；
 * 与 {@code net.minecraft.world.entity.EquipmentSlot} 的映射见 {@link EquipmentSnapshotAdapter}。
 */
public enum EquipmentSetSlot {
    HEAD("head"),
    CHEST("chest"),
    LEGS("legs"),
    FEET("feet"),
    MAINHAND("mainhand"),
    OFFHAND("offhand");

    private final String serializedName;

    EquipmentSetSlot(String serializedName) {
        this.serializedName = serializedName;
    }

    public String serializedName() {
        return serializedName;
    }

    public static EquipmentSetSlot parse(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("slot must not be empty");
        }
        String norm = raw.trim().toLowerCase(Locale.ROOT);
        for (EquipmentSetSlot slot : values()) {
            if (slot.serializedName.equals(norm)) {
                return slot;
            }
        }
        throw new IllegalArgumentException("unknown slot '" + raw + "' (expected head/chest/legs/feet/mainhand/offhand)");
    }
}
