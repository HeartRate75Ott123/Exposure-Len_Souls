package com.plumejade.lensouls.mindworld;

import com.plumejade.lensouls.LenSouls;
import net.minecraft.server.level.ServerPlayer;

/**
 * 任务、进度、拍照解锁与探索三态标记的统一入口接口。
 * <p>
 * 默认关闭（{@link MindWorldFeatureGate#isEnabled()} == false）时全部方法直接返回 false 且零副作用、零写盘；
 * 若开启 {@code debugObserve = true} 仅输出只读观测日志。
 */
public final class MindWorldUnlockService {

    private MindWorldUnlockService() {
    }

    public static boolean grantByQuest(ServerPlayer player, String stageOrStructureId, boolean isStructureId) {
        return applyGrant(player, UnlockSource.QUEST, stageOrStructureId, isStructureId);
    }

    public static boolean grantByAdvancement(ServerPlayer player, String stageOrStructureId, boolean isStructureId) {
        return applyGrant(player, UnlockSource.ADVANCEMENT, stageOrStructureId, isStructureId);
    }

    public static boolean grantByPhoto(ServerPlayer player, String stageOrStructureId, boolean isStructureId) {
        return applyGrant(player, UnlockSource.PHOTO, stageOrStructureId, isStructureId);
    }

    private static boolean applyGrant(ServerPlayer player, UnlockSource source, String id, boolean isStructureId) {
        if (player == null || id == null || id.isBlank()) {
            return false;
        }
        if (!MindWorldFeatureGate.isEnabled()) {
            if (MindWorldFeatureGate.isDebugObserve()) {
                LenSouls.LOGGER.info("[MindWorld:OBSERVE] (休眠忽略) grant source={} player={} target={} isStructure={}",
                        source, player.getGameProfile().getName(), id, isStructureId);
            }
            return false;
        }
        PlayerMindWorldState state = MindWorldAttachments.getOrCreateForWrite(player).state();
        return isStructureId ? state.grantStructure(id) : state.grantStage(id);
    }

    public static boolean markLocated(ServerPlayer player, StructureSpotKey spot) {
        return applyMark(player, spot, ExplorationMark.LOCATED);
    }

    public static boolean markVisited(ServerPlayer player, StructureSpotKey spot) {
        return applyMark(player, spot, ExplorationMark.VISITED);
    }

    public static boolean markInvestigated(ServerPlayer player, StructureSpotKey spot) {
        return applyMark(player, spot, ExplorationMark.INVESTIGATED);
    }

    private static boolean applyMark(ServerPlayer player, StructureSpotKey spot, ExplorationMark mark) {
        if (player == null || spot == null || mark == null) {
            return false;
        }
        if (!MindWorldFeatureGate.isEnabled()) {
            if (MindWorldFeatureGate.isDebugObserve()) {
                LenSouls.LOGGER.info("[MindWorld:OBSERVE] (休眠忽略) mark {} player={} spot={}",
                        mark, player.getGameProfile().getName(), spot.toCompactKey());
            }
            return false;
        }
        return MindWorldAttachments.getOrCreateForWrite(player).state().markSpot(spot, mark);
    }
}
