package com.plumejade.lensouls.mindworld;

import java.util.List;
import java.util.UUID;

/**
 * 探险者指南针（ExplorersCompass 3.4.0）静默兼容策略层。
 * <p>
 * 开关关闭时全部方法直接透传放行、不做任何标识修改或权限拦截；
 * 开启后按持有者个人有效权限复核列表、搜索、结果写回与传送（坐标组件绝不充当传送授权）。
 */
public final class ExplorersCompassPolicy {

    private ExplorersCompassPolicy() {
    }

    public static List<String> filterListForPlayer(
            boolean featureEnabled,
            List<String> candidates,
            StructureCategoryRegistry registry,
            PlayerMindWorldState.EffectiveView playerView
    ) {
        if (!featureEnabled || candidates == null || candidates.isEmpty()) {
            return candidates == null ? List.of() : candidates;
        }
        return candidates.stream()
                .filter(id -> registry.isAllowedForPlayer(id, playerView))
                .toList();
    }

    public static boolean canStartSearch(
            boolean featureEnabled,
            UUID holderId,
            String structureId,
            StructureCategoryRegistry registry,
            PlayerMindWorldState.EffectiveView playerView
    ) {
        if (!featureEnabled) {
            return true;
        }
        return holderId != null && registry.isAllowedForPlayer(structureId, playerView);
    }

    public static boolean canWriteResult(
            boolean featureEnabled,
            UUID currentHolderId,
            RemoteSearchCoordinator.SearchToken token,
            StructureCategoryRegistry registry,
            PlayerMindWorldState.EffectiveView playerView
    ) {
        if (!featureEnabled) {
            return true;
        }
        if (currentHolderId == null || token == null) {
            return false;
        }
        if (!currentHolderId.equals(token.ownerId())) {
            return false;
        }
        return registry.isAllowedForPlayer(token.structureId(), playerView);
    }

    public static boolean canTeleport(
            boolean featureEnabled,
            UUID holderId,
            String targetStructureId,
            String targetDimensionId,
            String currentDimensionId,
            StructureCategoryRegistry registry,
            PlayerMindWorldState.EffectiveView playerView
    ) {
        if (!featureEnabled) {
            return true;
        }
        if (holderId == null || targetDimensionId == null || !targetDimensionId.equals(currentDimensionId)) {
            return false;
        }
        return registry.isAllowedForPlayer(targetStructureId, playerView);
    }

    public static boolean isSpotVisited(boolean featureEnabled, PlayerMindWorldState state, StructureSpotKey spot) {
        if (!featureEnabled || state == null || spot == null) {
            return false;
        }
        return state.hasSpotMark(spot, ExplorationMark.VISITED);
    }

    public static boolean isTypeVisited(boolean featureEnabled, PlayerMindWorldState state, String structureId) {
        if (!featureEnabled || state == null || structureId == null) {
            return false;
        }
        return state.hasTypeMark(structureId, ExplorationMark.VISITED);
    }
}
