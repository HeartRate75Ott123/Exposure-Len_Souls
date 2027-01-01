package com.plumejade.lensouls.damage;

/**
 * 元素伤害类型枚举。
 * <p>
 * FIRE, WATER, EARTH 通过隐藏状态效果激活，
 * PROJECTILE 由伤害来源自动识别（箭、三叉戟、雪球等）。
 * <p>
 * 扩展新元素参照 {@code memory/element-extension-guide.md}。
 */
public enum ElementDamage {
    FIRE("fire"),
    WATER("water"),
    EARTH("earth"),
    ENDER("ender"),
    PROJECTILE("projectile");

    public static final java.util.List<ElementDamage> ALL = java.util.List.of(values());

    private final String serializedName;

    ElementDamage(String serializedName) {
        this.serializedName = serializedName;
    }

    /**
     * 用于 JSON 序列化的名称（小写）。
     */
    public String getSerializedName() {
        return serializedName;
    }

    /**
     * 从 JSON 序列化名称解析枚举值。
     *
     * @param name 序列化名称（大小写不敏感）
     * @return 对应的枚举值，若无法识别返回 null
     */
    public static ElementDamage byName(String name) {
        for (ElementDamage element : ALL) {
            if (element.serializedName.equalsIgnoreCase(name)) {
                return element;
            }
        }
        return null;
    }

    // ========== 活性和等级工具 ==========

    /**
     * 等级 → 活性倍率（阶梯跃升曲线）：等级 0 = 无活性，每升 1 阶净增幅约 35%–55%。
     * <pre>
     * level 0 → 0.0（无活性）
     * level 1 → 0.8
     * level 2 → 1.4
     * level 3 → 2.2
     * level 4 → 3.2
     * level 5 → 4.5
     * level 6+ → 4.5 + (level - 5) × 1.5（L6=6.0, L7=7.5, L8=9.0, L9=10.5）
     * </pre>
     *
     * @param level 活性等级（0~9 整数，负值按 0 处理）
     */
    public static float getActivityByLevel(int level) {
        if (level <= 0) return 0f;
        return switch (level) {
            case 1 -> 0.8f;
            case 2 -> 1.4f;
            case 3 -> 2.2f;
            case 4 -> 3.2f;
            case 5 -> 4.5f;
            default -> 4.5f + (level - 5) * 1.5f;
        };
    }

    /**
     * effect amplifier → 活性倍率（amplifier 0 → 等级 1）
     */
    public static float getActivityByAmplifier(int amplifier) {
        return getActivityByLevel(amplifier + 1);
    }
}
