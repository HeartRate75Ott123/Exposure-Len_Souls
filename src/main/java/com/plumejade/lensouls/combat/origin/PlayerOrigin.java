package com.plumejade.lensouls.combat.origin;

import java.util.Locale;

/**
 * 轻出身起步包（类似魂游出身，仅决定起步加成与浪人剑技资格，不锁武器、无转职洗点）。
 */
public enum PlayerOrigin {
    NONE("none"),
    RONIN("ronin"),
    MECHA("mecha");

    private final String id;

    PlayerOrigin(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public static PlayerOrigin byName(String raw) {
        if (raw == null || raw.isBlank()) return NONE;
        String lower = raw.trim().toLowerCase(Locale.ROOT);
        for (PlayerOrigin o : values()) {
            if (o.id.equals(lower)) return o;
        }
        return NONE;
    }
}
