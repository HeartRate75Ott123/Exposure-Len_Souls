package com.plumejade.lensouls.mindworld;

import java.util.Objects;

/**
 * 结构分类注册条目。
 */
public record StructureCategoryEntry(
        String structureId,
        String categoryId,
        String requiredStage,
        boolean baselineAlwaysAllow,
        String structureSetId
) {
    public StructureCategoryEntry {
        Objects.requireNonNull(structureId, "structureId");
        categoryId = categoryId == null ? "" : categoryId.trim();
        requiredStage = requiredStage == null ? "" : requiredStage.trim();
        structureSetId = structureSetId == null ? "" : structureSetId.trim();
    }
}
