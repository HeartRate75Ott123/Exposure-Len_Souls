package com.plumejade.lensouls.equipset;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * 玩家 6 个装备槽位（头、胸、腿、脚、主手、副手）的不可变快照。
 */
public final class EquipmentSnapshot {

    public static final EquipmentSnapshot EMPTY = new EquipmentSnapshot(ResolvedEquipment.emptyMap());

    private final Map<EquipmentSetSlot, ResolvedEquipment> slots;

    public EquipmentSnapshot(Map<EquipmentSetSlot, ResolvedEquipment> slots) {
        EnumMap<EquipmentSetSlot, ResolvedEquipment> copy = new EnumMap<>(EquipmentSetSlot.class);
        for (EquipmentSetSlot slot : EquipmentSetSlot.values()) {
            ResolvedEquipment eq = slots == null ? null : slots.get(slot);
            copy.put(slot, eq == null ? ResolvedEquipment.EMPTY : eq);
        }
        this.slots = Collections.unmodifiableMap(copy);
    }

    public ResolvedEquipment get(EquipmentSetSlot slot) {
        return slots.getOrDefault(slot, ResolvedEquipment.EMPTY);
    }

    public Map<EquipmentSetSlot, ResolvedEquipment> asMap() {
        return slots;
    }

    /** 计算两次快照间发生实质变化（含仅更换 GunId 或标签集合变化）的槽位 */
    public Set<EquipmentSetSlot> diffSlots(EquipmentSnapshot other) {
        EnumSet<EquipmentSetSlot> changed = EnumSet.noneOf(EquipmentSetSlot.class);
        for (EquipmentSetSlot slot : EquipmentSetSlot.values()) {
            ResolvedEquipment a = this.get(slot);
            ResolvedEquipment b = other == null ? ResolvedEquipment.EMPTY : other.get(slot);
            if (!a.sameIdentity(b)) {
                changed.add(slot);
            }
        }
        return changed;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private final EnumMap<EquipmentSetSlot, ResolvedEquipment> map = new EnumMap<>(EquipmentSetSlot.class);

        public Builder set(EquipmentSetSlot slot, ResolvedEquipment equipment) {
            if (slot != null) {
                map.put(slot, equipment == null ? ResolvedEquipment.EMPTY : equipment);
            }
            return this;
        }

        public EquipmentSnapshot build() {
            return new EquipmentSnapshot(map);
        }
    }
}
