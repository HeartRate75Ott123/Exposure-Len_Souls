package com.plumejade.lensouls.equipset;

import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

/**
 * 玩家当前全部命中套装的不可变汇总（按套装 ID 字典序存储）。
 */
public final class EquipmentSetMatchResult {

    public static final EquipmentSetMatchResult EMPTY = new EquipmentSetMatchResult(Map.of());

    private final Map<String, EquipmentSetMatch> matches;

    public EquipmentSetMatchResult(Map<String, EquipmentSetMatch> matches) {
        if (matches == null || matches.isEmpty()) {
            this.matches = Map.of();
        } else {
            this.matches = Collections.unmodifiableMap(new TreeMap<>(matches));
        }
    }

    public Map<String, EquipmentSetMatch> matches() {
        return matches;
    }

    public EquipmentSetMatch get(String setId) {
        return matches.get(setId);
    }

    public boolean isEmpty() {
        return matches.isEmpty();
    }
}
