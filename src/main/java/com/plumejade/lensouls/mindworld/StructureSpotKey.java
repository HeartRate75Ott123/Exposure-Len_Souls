package com.plumejade.lensouls.mindworld;

import java.util.Objects;

/**
 * 具体结构地点键：严格区分「结构种类」与「某个具体坐标的建筑实例」。
 */
public record StructureSpotKey(
        String dimensionId,
        int chunkX,
        int chunkZ,
        String structureId
) {
    public StructureSpotKey {
        Objects.requireNonNull(dimensionId, "dimensionId");
        Objects.requireNonNull(structureId, "structureId");
    }

    public String toCompactKey() {
        return dimensionId + "|" + chunkX + "," + chunkZ + "|" + structureId;
    }

    public static StructureSpotKey fromCompactKey(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("empty spot key");
        }
        String[] parts = raw.split("\\|", 3);
        if (parts.length != 3) {
            throw new IllegalArgumentException("invalid spot key: " + raw);
        }
        String[] coords = parts[1].split(",", 2);
        if (coords.length != 2) {
            throw new IllegalArgumentException("invalid spot coords: " + raw);
        }
        return new StructureSpotKey(
                parts[0],
                Integer.parseInt(coords[0]),
                Integer.parseInt(coords[1]),
                parts[2]
        );
    }
}
