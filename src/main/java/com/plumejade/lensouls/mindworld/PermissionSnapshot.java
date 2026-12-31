package com.plumejade.lensouls.mindworld;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 不可变维度权限快照（对齐「一切唯心开服核查」）。
 * <p>
 * 服务端主线程是唯一写入者；生成入口线程只读取一次当前快照，绝不查玩家实体、绝不等待主线程。
 */
public final class PermissionSnapshot {

    public record LocalPlayerCoverage(
            UUID playerId,
            int chunkX,
            int chunkZ,
            int coverageRadiusChunks,
            boolean creativeAllAccess,
            Set<String> allowedStructures
    ) {
        public LocalPlayerCoverage {
            allowedStructures = allowedStructures == null ? Set.of() : Set.copyOf(allowedStructures);
        }

        public boolean covers(int targetChunkX, int targetChunkZ) {
            return Math.abs(targetChunkX - chunkX) <= coverageRadiusChunks
                    && Math.abs(targetChunkZ - chunkZ) <= coverageRadiusChunks;
        }
    }

    public record RemoteChunkGrant(
            long sessionEpoch,
            long requestId,
            long physicalTaskId,
            int chunkX,
            int chunkZ,
            UUID ownerId,
            Set<String> grantedStructures
    ) {
        public RemoteChunkGrant {
            grantedStructures = grantedStructures == null ? Set.of() : Set.copyOf(grantedStructures);
        }
    }

    public record ChunkKey(int chunkX, int chunkZ) {
    }

    private final long snapshotVersion;
    private final String dimensionId;
    private final StructureCategoryRegistry registry;
    private final List<LocalPlayerCoverage> localCoverages;
    private final Map<ChunkKey, List<RemoteChunkGrant>> remoteGrants;

    public PermissionSnapshot(
            long snapshotVersion,
            String dimensionId,
            StructureCategoryRegistry registry,
            List<LocalPlayerCoverage> localCoverages,
            Map<ChunkKey, List<RemoteChunkGrant>> remoteGrants
    ) {
        this.snapshotVersion = snapshotVersion;
        this.dimensionId = dimensionId;
        this.registry = registry == null ? StructureCategoryRegistry.EMPTY : registry;
        this.localCoverages = localCoverages == null ? List.of() : List.copyOf(localCoverages);
        this.remoteGrants = remoteGrants == null ? Map.of() : Map.copyOf(remoteGrants);
    }

    public long snapshotVersion() {
        return snapshotVersion;
    }

    public String dimensionId() {
        return dimensionId;
    }

    /**
     * 区块起点生成判定：
     * 取「无人覆盖原版基线」∪「覆盖该区块的本地玩家权限并集」∪「该区块当前有效远程授权并集」。
     */
    public boolean resolveForStructureStart(int chunkX, int chunkZ, String structureId) {
        if (registry.isBaselineAllowed(structureId)) {
            return true;
        }
        for (LocalPlayerCoverage cov : localCoverages) {
            if (cov.covers(chunkX, chunkZ)) {
                if (cov.creativeAllAccess() || cov.allowedStructures().contains(structureId)) {
                    return true;
                }
            }
        }
        List<RemoteChunkGrant> grants = remoteGrants.get(new ChunkKey(chunkX, chunkZ));
        if (grants != null) {
            for (RemoteChunkGrant grant : grants) {
                if (grant.grantedStructures().contains(structureId)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * 个人搜索判定：严格只看本人权限，绝不借用同行者权限。
     */
    public boolean canPlayerSearch(UUID playerId, String structureId) {
        if (registry.isBaselineAllowed(structureId)) {
            return true;
        }
        for (LocalPlayerCoverage cov : localCoverages) {
            if (cov.playerId().equals(playerId)) {
                return cov.creativeAllAccess() || cov.allowedStructures().contains(structureId);
            }
        }
        return false;
    }
}
