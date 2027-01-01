package com.plumejade.lensouls.combat.ronin;

/** 浪人剑技模式：力击（三段蓄力完美窗） / 迅击（自由 WASD 转向突进斩）。 */
public enum RoninArtMode {
    POWER_STRIKE(0, "power"),
    SWIFT_STRIKE(1, "swift");

    private final int index;
    private final String id;

    RoninArtMode(int index, String id) {
        this.index = index;
        this.id = id;
    }

    public int index() {
        return index;
    }

    public String id() {
        return id;
    }

    public RoninArtMode toggle() {
        return this == POWER_STRIKE ? SWIFT_STRIKE : POWER_STRIKE;
    }

    public static RoninArtMode byIndex(int idx) {
        return idx == 1 ? SWIFT_STRIKE : POWER_STRIKE;
    }
}
