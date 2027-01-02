package com.plumejade.lensouls.equipset;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 不可变装备套装规则定义。
 * <p>
 * 保存槽位匹配条件、触发件数阈值以及各阈值对应的正式效果规格（属性修饰符与按需续期药水）。
 */
public final class EquipmentSetDefinition {

    private final String id;
    private final Map<EquipmentSetSlot, List<EquipmentMatcherSpec>> slotMatchers;
    private final List<Integer> thresholds;
    private final List<String> reservedEffectSpecs;
    private final Map<Integer, EquipmentSetEffectSpec.ThresholdEffects> effectsByThreshold;

    public EquipmentSetDefinition(
            String id,
            Map<EquipmentSetSlot, List<EquipmentMatcherSpec>> slotMatchers,
            List<Integer> thresholds,
            List<String> reservedEffectSpecs
    ) {
        this(id, slotMatchers, thresholds, reservedEffectSpecs, Map.of());
    }

    public EquipmentSetDefinition(
            String id,
            Map<EquipmentSetSlot, List<EquipmentMatcherSpec>> slotMatchers,
            List<Integer> thresholds,
            List<String> reservedEffectSpecs,
            Map<Integer, EquipmentSetEffectSpec.ThresholdEffects> effectsByThreshold
    ) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("set id must not be empty");
        }
        if (slotMatchers == null || slotMatchers.isEmpty()) {
            throw new IllegalArgumentException("slots must not be empty for set " + id);
        }
        EnumMap<EquipmentSetSlot, List<EquipmentMatcherSpec>> copiedSlots = new EnumMap<>(EquipmentSetSlot.class);
        for (Map.Entry<EquipmentSetSlot, List<EquipmentMatcherSpec>> entry : slotMatchers.entrySet()) {
            if (entry.getKey() == null) {
                throw new IllegalArgumentException("null slot in set " + id);
            }
            if (entry.getValue() == null || entry.getValue().isEmpty()) {
                throw new IllegalArgumentException("slot '" + entry.getKey().serializedName() + "' has empty matchers in set " + id);
            }
            copiedSlots.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        if (thresholds == null || thresholds.isEmpty()) {
            throw new IllegalArgumentException("thresholds must not be empty for set " + id);
        }
        int maxSlots = copiedSlots.size();
        Set<Integer> seen = new HashSet<>();
        List<Integer> sorted = new ArrayList<>();
        for (Integer t : thresholds) {
            if (t == null || t <= 0) {
                throw new IllegalArgumentException("threshold must be > 0 (got " + t + ") in set " + id);
            }
            if (t > maxSlots) {
                throw new IllegalArgumentException("threshold " + t + " exceeds declared slot count " + maxSlots + " in set " + id);
            }
            if (!seen.add(t)) {
                throw new IllegalArgumentException("duplicate threshold " + t + " in set " + id);
            }
            sorted.add(t);
        }
        Collections.sort(sorted);

        Map<Integer, EquipmentSetEffectSpec.ThresholdEffects> copiedEffects = new LinkedHashMap<>();
        if (effectsByThreshold != null) {
            for (Map.Entry<Integer, EquipmentSetEffectSpec.ThresholdEffects> entry : effectsByThreshold.entrySet()) {
                Integer th = entry.getKey();
                if (th == null || !seen.contains(th)) {
                    throw new IllegalArgumentException("effects_by_threshold key '" + th + "' is not in declared thresholds " + sorted + " for set " + id);
                }
                EquipmentSetEffectSpec.ThresholdEffects fx = entry.getValue();
                if (fx != null && !fx.isEmpty()) {
                    copiedEffects.put(th, fx);
                }
            }
        }

        this.id = id.trim();
        this.slotMatchers = Collections.unmodifiableMap(copiedSlots);
        this.thresholds = List.copyOf(sorted);
        this.reservedEffectSpecs = reservedEffectSpecs == null ? List.of() : List.copyOf(reservedEffectSpecs);
        this.effectsByThreshold = copiedEffects.isEmpty() ? Map.of() : Collections.unmodifiableMap(copiedEffects);
    }

    public String id() {
        return id;
    }

    public Map<EquipmentSetSlot, List<EquipmentMatcherSpec>> slotMatchers() {
        return slotMatchers;
    }

    public List<Integer> thresholds() {
        return thresholds;
    }

    public List<String> reservedEffectSpecs() {
        return reservedEffectSpecs;
    }

    public Map<Integer, EquipmentSetEffectSpec.ThresholdEffects> effectsByThreshold() {
        return effectsByThreshold;
    }
}
