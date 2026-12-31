package com.plumejade.lensouls.equipset;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * 纯无副作用的装备套装匹配器（S2）。
 * <p>
 * 规则：
 * <ul>
 *   <li>同一槽位多个候选物品/标签命中最多只计 1 件。</li>
 *   <li>双手持有同一武器 ID 仅当规则同时声明了 {@code mainhand} 与 {@code offhand} 时才计 2 件。</li>
 *   <li>空表直接 O(1) 返回 {@link EquipmentSetMatchResult#EMPTY}。</li>
 * </ul>
 */
public final class EquipmentSetMatcher {

    private EquipmentSetMatcher() {
    }

    public static EquipmentSetMatchResult matchAll(
            EquipmentSnapshot snapshot,
            EquipmentSetRegistrySnapshot registry
    ) {
        if (registry == null || registry.isEmpty() || snapshot == null) {
            return EquipmentSetMatchResult.EMPTY;
        }
        Map<String, EquipmentSetMatch> results = new TreeMap<>();
        for (EquipmentSetDefinition def : registry.definitions().values()) {
            EquipmentSetMatch m = matchOne(snapshot, def);
            if (m != null) {
                results.put(def.id(), m);
            }
        }
        return new EquipmentSetMatchResult(results);
    }

    /**
     * 仅重新评估受变化槽位影响的套装，避免重复遍历全部规则。
     */
    public static EquipmentSetMatchResult matchAffected(
            EquipmentSnapshot snapshot,
            Set<EquipmentSetSlot> changedSlots,
            EquipmentSetMatchResult previous,
            EquipmentSetRegistrySnapshot registry
    ) {
        if (registry == null || registry.isEmpty() || snapshot == null) {
            return EquipmentSetMatchResult.EMPTY;
        }
        if (changedSlots == null || changedSlots.isEmpty()) {
            return previous == null ? EquipmentSetMatchResult.EMPTY : previous;
        }
        Set<EquipmentSetDefinition> candidates = new LinkedHashSet<>();
        for (EquipmentSetSlot slot : changedSlots) {
            candidates.addAll(registry.affectedBy(slot));
        }
        if (candidates.isEmpty()) {
            return previous == null ? EquipmentSetMatchResult.EMPTY : previous;
        }

        Map<String, EquipmentSetMatch> merged = new TreeMap<>();
        if (previous != null) {
            for (Map.Entry<String, EquipmentSetMatch> e : previous.matches().entrySet()) {
                if (registry.definitions().containsKey(e.getKey())) {
                    merged.put(e.getKey(), e.getValue());
                }
            }
        }
        for (EquipmentSetDefinition def : candidates) {
            EquipmentSetMatch updated = matchOne(snapshot, def);
            if (updated == null) {
                merged.remove(def.id());
            } else {
                merged.put(def.id(), updated);
            }
        }
        return new EquipmentSetMatchResult(merged);
    }

    public static EquipmentSetMatch matchOne(EquipmentSnapshot snapshot, EquipmentSetDefinition def) {
        EnumSet<EquipmentSetSlot> matchedSlots = EnumSet.noneOf(EquipmentSetSlot.class);
        for (Map.Entry<EquipmentSetSlot, List<EquipmentMatcherSpec>> entry : def.slotMatchers().entrySet()) {
            EquipmentSetSlot slot = entry.getKey();
            ResolvedEquipment eq = snapshot.get(slot);
            if (eq.isEmpty()) {
                continue;
            }
            // 同槽多候选命中最多计 1 次
            for (EquipmentMatcherSpec spec : entry.getValue()) {
                if (spec.matches(eq)) {
                    matchedSlots.add(slot);
                    break;
                }
            }
        }
        if (matchedSlots.isEmpty()) {
            return null;
        }
        int count = matchedSlots.size();
        List<Integer> active = new ArrayList<>();
        for (Integer t : def.thresholds()) {
            if (count >= t) {
                active.add(t);
            }
        }
        return new EquipmentSetMatch(def.id(), matchedSlots, active);
    }

    public static EquipmentSetMatchDiff diff(EquipmentSetMatchResult prev, EquipmentSetMatchResult curr) {
        EquipmentSetMatchResult p = prev == null ? EquipmentSetMatchResult.EMPTY : prev;
        EquipmentSetMatchResult c = curr == null ? EquipmentSetMatchResult.EMPTY : curr;

        Set<String> allIds = new TreeSet<>();
        allIds.addAll(p.matches().keySet());
        allIds.addAll(c.matches().keySet());

        List<String> activated = new ArrayList<>();
        List<String> deactivated = new ArrayList<>();
        List<String> updated = new ArrayList<>();

        for (String id : allIds) {
            EquipmentSetMatch pm = p.get(id);
            EquipmentSetMatch cm = c.get(id);
            boolean pActive = pm != null && pm.hasActiveThreshold();
            boolean cActive = cm != null && cm.hasActiveThreshold();
            if (!pActive && cActive) {
                activated.add(id);
            } else if (pActive && !cActive) {
                deactivated.add(id);
            } else if (pActive && cActive && !pm.sameState(cm)) {
                updated.add(id);
            }
        }
        return new EquipmentSetMatchDiff(List.copyOf(activated), List.copyOf(deactivated), List.copyOf(updated));
    }
}
