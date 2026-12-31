package com.plumejade.lensouls.mindworld;

import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * 玩家个人「一切唯心」状态（纯 Java 模型）。
 * <p>
 * 硬规则：
 * <ul>
 *   <li>创造模式通过 {@link #effectiveView(boolean)} 临时获取全部阶段权限，绝不修改底层生存集合。</li>
 *   <li>退出创造后立即恢复本人的生存进度。</li>
 *   <li>探索三态（已定位/已拜访/已调查）同时按「结构种类」与「具体地点」分开记录。</li>
 * </ul>
 */
public final class PlayerMindWorldState {

    public record EffectiveView(
            boolean creativeAllAccess,
            Set<String> stages,
            Set<String> unlockedStructures,
            Set<String> unlockedCategories
    ) {
    }

    private final Set<String> unlockedStages = new LinkedHashSet<>();
    private final Set<String> unlockedStructures = new LinkedHashSet<>();
    private final Set<String> unlockedCategories = new LinkedHashSet<>();
    private final Map<String, EnumSet<ExplorationMark>> typeMarks = new LinkedHashMap<>();
    private final Map<StructureSpotKey, EnumSet<ExplorationMark>> spotMarks = new LinkedHashMap<>();

    public Set<String> unlockedStages() {
        return Collections.unmodifiableSet(unlockedStages);
    }

    public Set<String> unlockedStructures() {
        return Collections.unmodifiableSet(unlockedStructures);
    }

    public Set<String> unlockedCategories() {
        return Collections.unmodifiableSet(unlockedCategories);
    }

    public Map<String, EnumSet<ExplorationMark>> typeMarks() {
        return Collections.unmodifiableMap(typeMarks);
    }

    public Map<StructureSpotKey, EnumSet<ExplorationMark>> spotMarks() {
        return Collections.unmodifiableMap(spotMarks);
    }

    public boolean grantStage(String stageId) {
        if (stageId == null || stageId.isBlank()) return false;
        return unlockedStages.add(stageId.trim());
    }

    public boolean revokeStage(String stageId) {
        return unlockedStages.remove(stageId);
    }

    public boolean grantStructure(String structureId) {
        if (structureId == null || structureId.isBlank()) return false;
        return unlockedStructures.add(structureId.trim());
    }

    public boolean grantCategory(String categoryId) {
        if (categoryId == null || categoryId.isBlank()) return false;
        return unlockedCategories.add(categoryId.trim());
    }

    public boolean markType(String structureId, ExplorationMark mark) {
        if (structureId == null || structureId.isBlank() || mark == null) return false;
        return typeMarks.computeIfAbsent(structureId.trim(), k -> EnumSet.noneOf(ExplorationMark.class)).add(mark);
    }

    public boolean markSpot(StructureSpotKey spot, ExplorationMark mark) {
        if (spot == null || mark == null) return false;
        boolean addedSpot = spotMarks.computeIfAbsent(spot, k -> EnumSet.noneOf(ExplorationMark.class)).add(mark);
        boolean addedType = markType(spot.structureId(), mark);
        return addedSpot || addedType;
    }

    public boolean hasTypeMark(String structureId, ExplorationMark mark) {
        EnumSet<ExplorationMark> set = typeMarks.get(structureId);
        return set != null && set.contains(mark);
    }

    public boolean hasSpotMark(StructureSpotKey spot, ExplorationMark mark) {
        EnumSet<ExplorationMark> set = spotMarks.get(spot);
        return set != null && set.contains(mark);
    }

    /**
     * 计算当前有效权限视图（不修改底层生存状态）。
     */
    public EffectiveView effectiveView(boolean isCreative) {
        return new EffectiveView(
                isCreative,
                Set.copyOf(unlockedStages),
                Set.copyOf(unlockedStructures),
                Set.copyOf(unlockedCategories)
        );
    }

    public void clear() {
        unlockedStages.clear();
        unlockedStructures.clear();
        unlockedCategories.clear();
        typeMarks.clear();
        spotMarks.clear();
    }
}
