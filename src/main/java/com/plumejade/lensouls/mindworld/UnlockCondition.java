package com.plumejade.lensouls.mindworld;

import java.util.Set;

/**
 * 结构解锁条件接口（纯无副作用求值）。
 */
@FunctionalInterface
public interface UnlockCondition {

    boolean isSatisfied(
            String structureId,
            String categoryId,
            Set<String> effectiveStages,
            Set<String> unlockedStructures,
            Set<String> unlockedCategories
    );

    static UnlockCondition defaultRule(String requiredStage) {
        return (structureId, categoryId, stages, structs, cats) -> {
            if (structs.contains(structureId)) {
                return true;
            }
            if (categoryId != null && !categoryId.isEmpty() && cats.contains(categoryId)) {
                return true;
            }
            if (requiredStage == null || requiredStage.isBlank()) {
                return false;
            }
            return stages.contains(requiredStage);
        };
    }
}
