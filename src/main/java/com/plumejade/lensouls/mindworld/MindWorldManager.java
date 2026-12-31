package com.plumejade.lensouls.mindworld;

import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 一切唯心运行期中心（默认休眠，不挂载任何世界生成或指南针 Mixin，不启动后台线程）。
 */
public final class MindWorldManager {

    private static volatile StructureCategoryRegistry REGISTRY = StructureCategoryRegistry.EMPTY;
    private static final Map<String, PermissionSnapshot> DIMENSION_SNAPSHOTS = new ConcurrentHashMap<>();
    private static final RemoteSearchCoordinator SEARCH_COORDINATOR = new RemoteSearchCoordinator();

    private MindWorldManager() {
    }

    public static StructureCategoryRegistry registry() {
        return REGISTRY;
    }

    public static void setRegistry(StructureCategoryRegistry next) {
        REGISTRY = next == null ? StructureCategoryRegistry.EMPTY : next;
    }

    public static RemoteSearchCoordinator searchCoordinator() {
        return SEARCH_COORDINATOR;
    }

    public static PermissionSnapshot snapshotForDimension(String dimensionId) {
        if (dimensionId == null) return null;
        return DIMENSION_SNAPSHOTS.get(dimensionId);
    }

    public static void publishSnapshot(PermissionSnapshot snapshot) {
        if (snapshot != null && snapshot.dimensionId() != null) {
            DIMENSION_SNAPSHOTS.put(snapshot.dimensionId(), snapshot);
        }
    }

    public static void clearAll() {
        DIMENSION_SNAPSHOTS.clear();
        SEARCH_COORDINATOR.clearAllOnShutdown();
    }

    public static String formatStatusSummary() {
        return "[MindWorld] enabled=" + MindWorldFeatureGate.isEnabled()
                + ", debugObserve=" + MindWorldFeatureGate.isDebugObserve()
                + ", multiMemberPolicy=" + MindWorldFeatureGate.multiMemberGroupPolicy()
                + ", registeredStructures=" + REGISTRY.size()
                + ", snapshots=" + DIMENSION_SNAPSHOTS.size()
                + ", activeRequests=" + SEARCH_COORDINATOR.activeRequestCount()
                + ", inFlightTasks=" + SEARCH_COORDINATOR.inFlightTaskCount()
                + ", sessionEpoch=" + SEARCH_COORDINATOR.currentSessionEpoch();
    }

    /** 只读模拟：不写档、不改世界 */
    public static String simulateCheck(ServerPlayer player, String structureId) {
        PlayerMindWorldState state = MindWorldAttachments.getIfPresentOrEmpty(player).state();
        boolean isCreative = player.isCreative();
        PlayerMindWorldState.EffectiveView view = state.effectiveView(isCreative);
        boolean baseline = REGISTRY.isBaselineAllowed(structureId);
        boolean allowed = REGISTRY.isAllowedForPlayer(structureId, view);
        boolean compassCanSearch = ExplorersCompassPolicy.canStartSearch(
                MindWorldFeatureGate.isEnabled(),
                player.getUUID(),
                structureId,
                REGISTRY,
                view
        );
        return "[MindWorld:SIM] structure=" + structureId
                + ", featureEnabled=" + MindWorldFeatureGate.isEnabled()
                + ", creative=" + isCreative
                + ", baselineAllow=" + baseline
                + ", playerAllowedWhenEnabled=" + allowed
                + ", compassCanSearchNow=" + compassCanSearch
                + ", typeVisited=" + state.hasTypeMark(structureId, ExplorationMark.VISITED)
                + ", typeInvestigated=" + state.hasTypeMark(structureId, ExplorationMark.INVESTIGATED)
                + " (只读模拟，未写档/未改世界)";
    }

    public static List<String> sampleBaselineNamespaces() {
        return List.of("minecraft");
    }
}
