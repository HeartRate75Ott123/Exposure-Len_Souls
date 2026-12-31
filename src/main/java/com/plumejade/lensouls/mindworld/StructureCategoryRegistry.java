package com.plumejade.lensouls.mindworld;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * 结构分类与放行基线注册表（不可变快照）。
 * <p>
 * 默认策略：以 {@code minecraft:} 命名空间作为无玩家覆盖时的基础放行名单，
 * 数据包条目可补充非原版结构的阶段要求或覆盖默认策略。
 */
public final class StructureCategoryRegistry {

    public static final StructureCategoryRegistry EMPTY = new StructureCategoryRegistry(Map.of(), Set.of("minecraft"));

    private final Map<String, StructureCategoryEntry> entries;
    private final Set<String> baselineNamespaces;

    public StructureCategoryRegistry(Map<String, StructureCategoryEntry> entries, Set<String> baselineNamespaces) {
        this.entries = (entries == null || entries.isEmpty())
                ? Map.of()
                : Collections.unmodifiableMap(new TreeMap<>(entries));
        this.baselineNamespaces = (baselineNamespaces == null || baselineNamespaces.isEmpty())
                ? Set.of()
                : Set.copyOf(baselineNamespaces);
    }

    public Map<String, StructureCategoryEntry> entries() {
        return entries;
    }

    public int size() {
        return entries.size();
    }

    public StructureCategoryEntry get(String structureId) {
        return entries.get(structureId);
    }

    /**
     * 判断某个结构在「无人覆盖」时是否默认放行。
     */
    public boolean isBaselineAllowed(String structureId) {
        if (structureId == null || structureId.isBlank()) {
            return false;
        }
        StructureCategoryEntry entry = entries.get(structureId);
        if (entry != null) {
            return entry.baselineAlwaysAllow();
        }
        int colon = structureId.indexOf(':');
        if (colon > 0) {
            String ns = structureId.substring(0, colon);
            return baselineNamespaces.contains(ns);
        }
        return false;
    }

    /**
     * 按玩家个人有效权限判定是否允许该结构（包含基线放行与显式条件）。
     */
    public boolean isAllowedForPlayer(String structureId, PlayerMindWorldState.EffectiveView view) {
        if (structureId == null || structureId.isBlank()) {
            return false;
        }
        if (view != null && view.creativeAllAccess()) {
            return true;
        }
        if (isBaselineAllowed(structureId)) {
            return true;
        }
        if (view == null) {
            return false;
        }
        StructureCategoryEntry entry = entries.get(structureId);
        String categoryId = entry == null ? "" : entry.categoryId();
        String requiredStage = entry == null ? "" : entry.requiredStage();
        UnlockCondition cond = UnlockCondition.defaultRule(requiredStage);
        return cond.isSatisfied(
                structureId,
                categoryId,
                view.stages(),
                view.unlockedStructures(),
                view.unlockedCategories()
        );
    }
}
