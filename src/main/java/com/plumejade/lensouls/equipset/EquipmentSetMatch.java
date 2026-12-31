package com.plumejade.lensouls.equipset;

import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * 单个套装的纯匹配结果（无任何属性/药水副作用）。
 */
public final class EquipmentSetMatch {

    private final String setId;
    private final Set<EquipmentSetSlot> matchedSlots;
    private final int pieceCount;
    private final List<Integer> activeThresholds;

    public EquipmentSetMatch(
            String setId,
            Set<EquipmentSetSlot> matchedSlots,
            List<Integer> activeThresholds
    ) {
        this.setId = setId;
        this.matchedSlots = matchedSlots.isEmpty()
                ? Set.of()
                : Collections.unmodifiableSet(EnumSet.copyOf(matchedSlots));
        this.pieceCount = this.matchedSlots.size();
        this.activeThresholds = List.copyOf(activeThresholds);
    }

    public String setId() {
        return setId;
    }

    public Set<EquipmentSetSlot> matchedSlots() {
        return matchedSlots;
    }

    public int pieceCount() {
        return pieceCount;
    }

    public List<Integer> activeThresholds() {
        return activeThresholds;
    }

    public boolean hasActiveThreshold() {
        return !activeThresholds.isEmpty();
    }

    public boolean sameState(EquipmentSetMatch other) {
        if (other == null) return false;
        return this.setId.equals(other.setId)
                && this.matchedSlots.equals(other.matchedSlots)
                && this.activeThresholds.equals(other.activeThresholds);
    }
}
