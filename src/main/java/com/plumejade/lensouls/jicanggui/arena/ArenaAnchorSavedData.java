package com.plumejade.lensouls.jicanggui.arena;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 维度级存档数据：记录通过 {@code /lensouls arena place} 或 {@code /lensouls arena anchor}
 * 放置的五指悬庭锚点，便于在超平坦或任意维度测试动态天空与音乐淡入。
 */
public final class ArenaAnchorSavedData extends SavedData {

    private static final String DATA_NAME = "lensouls_five_finger_anchors";
    private final List<BlockPos> anchors = new ArrayList<>();

    public static ArenaAnchorSavedData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new Factory<>(ArenaAnchorSavedData::new, ArenaAnchorSavedData::load, null),
                DATA_NAME);
    }

    public List<BlockPos> getAnchors() {
        return Collections.unmodifiableList(anchors);
    }

    public void addAnchor(BlockPos pos) {
        if (!anchors.contains(pos)) {
            anchors.add(pos.immutable());
            setDirty();
        }
    }

    public int clearAnchors() {
        int n = anchors.size();
        if (n > 0) {
            anchors.clear();
            setDirty();
        }
        return n;
    }

    public static ArenaAnchorSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        ArenaAnchorSavedData data = new ArenaAnchorSavedData();
        ListTag list = tag.getList("Anchors", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag c = list.getCompound(i);
            data.anchors.add(new BlockPos(c.getInt("x"), c.getInt("y"), c.getInt("z")));
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (BlockPos pos : anchors) {
            CompoundTag c = new CompoundTag();
            c.putInt("x", pos.getX());
            c.putInt("y", pos.getY());
            c.putInt("z", pos.getZ());
            list.add(c);
        }
        tag.put("Anchors", list);
        return tag;
    }
}
