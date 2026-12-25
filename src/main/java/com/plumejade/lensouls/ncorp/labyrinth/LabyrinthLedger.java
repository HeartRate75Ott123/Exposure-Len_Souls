package com.plumejade.lensouls.ncorp.labyrinth;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * 镜像迷宫轨道与安全返回点存档数据（存储在主世界 DataStorage）。
 */
final class LabyrinthLedger extends SavedData {
    private final CompoundTag data;

    private LabyrinthLedger(CompoundTag tag) {
        this.data = tag;
    }

    static LabyrinthLedger get(ServerPlayer player) {
        return player.server.overworld().getDataStorage().computeIfAbsent(
                new Factory<>(() -> new LabyrinthLedger(new CompoundTag()), (tag, p) -> new LabyrinthLedger(tag), null),
                "lensouls_mirror_labyrinth");
    }

    CompoundTag recordFor(ServerPlayer player) {
        String key = player.getStringUUID();
        if (!data.contains(key)) {
            CompoundTag row = new CompoundTag();
            int next = data.getInt("next");
            row.putInt("slot", next);
            data.putInt("next", next + 1);
            data.put(key, row);
            setDirty();
        }
        return data.getCompound(key);
    }

    @Override
    public CompoundTag save(CompoundTag out, HolderLookup.Provider lookup) {
        return out.merge(data);
    }
}
