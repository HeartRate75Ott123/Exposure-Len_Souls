package com.plumejade.lensouls.equipset;

import java.util.Objects;

/**
 * 单个槽位的匹配器声明。
 * <ul>
 *   <li>{@code minecraft:diamond_helmet} — 精确物品 ID</li>
 *   <li>{@code #c:armors/helmets} — 物品标签</li>
 *   <li>{@code gun:exception_armorer:centumbrella_mk1} — TaCZ 实际武器 ID（不以底物 tacz:modern_kinetic_gun 判重）</li>
 * </ul>
 */
public final class EquipmentMatcherSpec {

    public enum Kind {
        ITEM_ID,
        ITEM_TAG,
        GUN_ID
    }

    private final Kind kind;
    private final String targetId;
    private final String rawSpec;

    private EquipmentMatcherSpec(Kind kind, String targetId, String rawSpec) {
        this.kind = kind;
        this.targetId = targetId;
        this.rawSpec = rawSpec;
    }

    public static EquipmentMatcherSpec parse(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("matcher spec must not be empty");
        }
        String trimmed = raw.trim();
        if (trimmed.startsWith("#")) {
            String tagId = validateResourceId(trimmed.substring(1), raw);
            return new EquipmentMatcherSpec(Kind.ITEM_TAG, tagId, trimmed);
        }
        if (trimmed.startsWith("gun:")) {
            String gunId = validateResourceId(trimmed.substring(4), raw);
            return new EquipmentMatcherSpec(Kind.GUN_ID, gunId, trimmed);
        }
        String itemId = validateResourceId(trimmed, raw);
        return new EquipmentMatcherSpec(Kind.ITEM_ID, itemId, trimmed);
    }

    private static String validateResourceId(String candidate, String raw) {
        int colon = candidate.indexOf(':');
        if (colon <= 0 || colon >= candidate.length() - 1 || candidate.indexOf(':', colon + 1) >= 0) {
            throw new IllegalArgumentException("invalid resource id in matcher '" + raw + "'");
        }
        for (int i = 0; i < candidate.length(); i++) {
            char c = candidate.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')
                    || c == '_' || c == '-' || c == '.' || c == '/' || c == ':';
            if (!ok) {
                throw new IllegalArgumentException("illegal character '" + c + "' in matcher '" + raw + "'");
            }
        }
        return candidate;
    }

    public boolean matches(ResolvedEquipment equipment) {
        if (equipment == null || equipment.isEmpty()) {
            return false;
        }
        return switch (kind) {
            case ITEM_ID -> targetId.equals(equipment.itemId());
            case ITEM_TAG -> equipment.itemTags().contains(targetId);
            case GUN_ID -> targetId.equals(equipment.gunId());
        };
    }

    public Kind kind() {
        return kind;
    }

    public String targetId() {
        return targetId;
    }

    public String rawSpec() {
        return rawSpec;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof EquipmentMatcherSpec that)) return false;
        return kind == that.kind && targetId.equals(that.targetId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(kind, targetId);
    }

    @Override
    public String toString() {
        return rawSpec;
    }
}
