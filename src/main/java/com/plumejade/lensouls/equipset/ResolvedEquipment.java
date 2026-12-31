package com.plumejade.lensouls.equipset;

import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * 单个槽位解析后的只读装备快照。
 * <p>
 * 对于 TaCZ 等共用底物物品，{@code gunId} 保存真实的 {@code CustomData.GunId}。
 */
public final class ResolvedEquipment {

    public static final ResolvedEquipment EMPTY = new ResolvedEquipment(null, null, Set.of());

    private final String itemId;
    private final String gunId;
    private final Set<String> itemTags;

    public ResolvedEquipment(String itemId, String gunId, Set<String> itemTags) {
        this.itemId = (itemId == null || itemId.isBlank()) ? null : itemId.trim();
        this.gunId = (gunId == null || gunId.isBlank()) ? null : gunId.trim();
        this.itemTags = (itemTags == null || itemTags.isEmpty())
                ? Set.of()
                : Collections.unmodifiableSet(new LinkedHashSet<>(itemTags));
    }

    public boolean isEmpty() {
        return itemId == null;
    }

    public String itemId() {
        return itemId;
    }

    public String gunId() {
        return gunId;
    }

    public Set<String> itemTags() {
        return itemTags;
    }

    public static ResolvedEquipment ofItem(String itemId, String... tags) {
        Set<String> tagSet = new LinkedHashSet<>();
        for (String t : tags) {
            if (t != null && !t.isBlank()) {
                tagSet.add(t.startsWith("#") ? t.substring(1) : t);
            }
        }
        return new ResolvedEquipment(itemId, null, tagSet);
    }

    public static ResolvedEquipment ofGun(String baseItemId, String gunId, String... tags) {
        Set<String> tagSet = new LinkedHashSet<>();
        for (String t : tags) {
            if (t != null && !t.isBlank()) {
                tagSet.add(t.startsWith("#") ? t.substring(1) : t);
            }
        }
        return new ResolvedEquipment(baseItemId, gunId, tagSet);
    }

    public boolean sameIdentity(ResolvedEquipment other) {
        if (other == null) return false;
        if (this.isEmpty() && other.isEmpty()) return true;
        if (this.isEmpty() || other.isEmpty()) return false;
        return java.util.Objects.equals(this.itemId, other.itemId)
                && java.util.Objects.equals(this.gunId, other.gunId)
                && this.itemTags.equals(other.itemTags);
    }

    public static Map<EquipmentSetSlot, ResolvedEquipment> emptyMap() {
        EnumMap<EquipmentSetSlot, ResolvedEquipment> map = new EnumMap<>(EquipmentSetSlot.class);
        for (EquipmentSetSlot slot : EquipmentSetSlot.values()) {
            map.put(slot, EMPTY);
        }
        return map;
    }

    @Override
    public String toString() {
        if (isEmpty()) return "<empty>";
        if (gunId != null) return itemId + "[GunId=" + gunId + "]";
        return itemId;
    }
}
