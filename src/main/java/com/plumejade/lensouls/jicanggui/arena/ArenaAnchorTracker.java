package com.plumejade.lensouls.jicanggui.arena;

import com.plumejade.lensouls.jicanggui.network.ArenaAnchorSyncPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 服务端五指悬庭锚点追踪器：
 * <ul>
 *   <li>每 20 tick 检查一次玩家附近是否存在五指悬庭（暮色森林自然生成的 {@code twilightforest:final_castle}，
 *       或通过 {@code /lensouls arena} 放置的测试锚点）；</li>
 *   <li>仅在最近锚点变化或玩家登录/切维度时向客户端发包，零常规网络压力。</li>
 * </ul>
 */
public final class ArenaAnchorTracker {

    private static final ResourceLocation FINAL_CASTLE_ID =
            ResourceLocation.fromNamespaceAndPath("twilightforest", "final_castle");

    /** 服务端检索范围（区块半径 18 ≈ 288 格，覆盖客户端 230 格淡入半径并留有余量）。 */
    private static final int SEARCH_CHUNK_RADIUS = 18;
    private static final double MAX_SYNC_DIST_SQ = 340.0D * 340.0D;

    private static final Map<UUID, BlockPos> LAST_SENT = new ConcurrentHashMap<>();
    private static final BlockPos NONE_SENTINEL = new BlockPos(Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE);

    private ArenaAnchorTracker() {
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        var server = event.getServer();
        if (server.getTickCount() % 20 != 0) return;

        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            syncPlayer(player, false);
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            LAST_SENT.remove(sp.getUUID());
            syncPlayer(sp, true);
        }
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            LAST_SENT.remove(sp.getUUID());
            syncPlayer(sp, true);
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        LAST_SENT.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopped(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
        LAST_SENT.clear();
    }

    /** 供命令修改锚点后立即同步该维度所有玩家。 */
    public static void forceSyncDimension(ServerLevel level) {
        for (ServerPlayer sp : level.players()) {
            LAST_SENT.remove(sp.getUUID());
            syncPlayer(sp, true);
        }
    }

    private static void syncPlayer(ServerPlayer player, boolean force) {
        ServerLevel level = player.serverLevel();
        BlockPos nearest = findNearestAtmosphereAnchor(level, player.blockPosition());
        BlockPos marker = nearest != null ? nearest : NONE_SENTINEL;
        BlockPos prev = LAST_SENT.get(player.getUUID());
        if (!force && marker.equals(prev)) {
            return;
        }
        LAST_SENT.put(player.getUUID(), marker);
        if (nearest != null) {
            PacketDistributor.sendToPlayer(player,
                    new ArenaAnchorSyncPayload(true, nearest.getX(), nearest.getY(), nearest.getZ()));
        } else {
            PacketDistributor.sendToPlayer(player, new ArenaAnchorSyncPayload(false, 0, 0, 0));
        }
    }

    /** 查找距玩家最近的任意五指悬庭锚点（含已净化结构，供孤立 Boss 重绑与命令就近定位使用）。 */
    public static BlockPos findNearestAnchor(ServerLevel level, BlockPos playerPos) {
        return findNearestAnchorInternal(level, playerPos, false);
    }

    /** 查找距玩家最近的「尚未净化」五指悬庭锚点（仅用于驱动天空着色器与结构 BGM，已净化结构永久退场）。 */
    public static BlockPos findNearestAtmosphereAnchor(ServerLevel level, BlockPos playerPos) {
        return findNearestAnchorInternal(level, playerPos, true);
    }

    private static BlockPos findNearestAnchorInternal(ServerLevel level, BlockPos playerPos, boolean skipCleansed) {
        BlockPos best = null;
        double bestSq = MAX_SYNC_DIST_SQ;

        // 1. 先查维度内手动/测试锚点（/lensouls arena place / anchor）
        ArenaAnchorSavedData data = ArenaAnchorSavedData.get(level);
        for (BlockPos anchor : data.getAnchors()) {
            if (skipCleansed && data.isCleansed(anchor)) continue;
            double dSq = horizDistSq(playerPos, anchor);
            if (dSq < bestSq) {
                bestSq = dSq;
                best = anchor;
            }
        }

        // 2. 再查已加载区块中的 twilightforest:final_castle 结构（仅查暮色森林已加载区块，绝不触发区块生成）
        if (TwilightDawnSavedData.isTwilightForest(level)) {
            Registry<Structure> structureRegistry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
            Structure finalCastle = structureRegistry.get(FINAL_CASTLE_ID);
            if (finalCastle != null) {
                ChunkPos centerChunk = new ChunkPos(playerPos);
                for (int dx = -SEARCH_CHUNK_RADIUS; dx <= SEARCH_CHUNK_RADIUS; dx++) {
                    for (int dz = -SEARCH_CHUNK_RADIUS; dz <= SEARCH_CHUNK_RADIUS; dz++) {
                        int cx = centerChunk.x + dx;
                        int cz = centerChunk.z + dz;
                        ChunkAccess chunk = level.getChunk(cx, cz, ChunkStatus.STRUCTURE_REFERENCES, false);
                        if (chunk == null) continue;
                        StructureStart start = chunk.getStartForStructure(finalCastle);
                        if (start != null && start.isValid()) {
                            BlockPos center = extractPlazaCenter(start);
                            if (skipCleansed && data.isCleansed(center)) continue;
                            double dSq = horizDistSq(playerPos, center);
                            if (dSq < bestSq) {
                                bestSq = dSq;
                                best = center;
                            }
                        }
                    }
                }
            }
        }

        return best;
    }

    private static BlockPos extractPlazaCenter(StructureStart start) {
        for (StructurePiece piece : start.getPieces()) {
            if (piece instanceof FiveFingerArenaPiece root) {
                return root.getPlazaCenter();
            }
        }
        BoundingBox bb = start.getBoundingBox();
        return new BlockPos(
                (bb.minX() + bb.maxX()) / 2,
                bb.minY() - FiveFingerArenaLayout.REL_MIN_Y,
                (bb.minZ() + bb.maxZ()) / 2);
    }

    private static double horizDistSq(BlockPos a, BlockPos b) {
        double dx = a.getX() - b.getX();
        double dz = a.getZ() - b.getZ();
        return dx * dx + dz * dz;
    }
}
