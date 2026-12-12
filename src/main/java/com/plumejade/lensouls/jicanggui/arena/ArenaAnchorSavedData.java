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
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 维度级存档数据：
 * <ul>
 *   <li>记录通过 {@code /lensouls arena place} 或 {@code /lensouls arena anchor} 放置的五指悬庭锚点；</li>
 *   <li>按结构广场中心坐标独立记录已完成二次右键净化的五指悬庭（自然生成与指令生成共用，仅关闭对应结构的天空着色器与结构 BGM）。</li>
 * </ul>
 */
public final class ArenaAnchorSavedData extends SavedData {

    private static final String DATA_NAME = "lensouls_five_finger_anchors";
    private final List<BlockPos> anchors = new ArrayList<>();
    private final Set<BlockPos> cleansedCenters = new HashSet<>();

    public static ArenaAnchorSavedData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new Factory<>(ArenaAnchorSavedData::new, ArenaAnchorSavedData::load, null),
                DATA_NAME);
    }

    public List<BlockPos> getAnchors() {
        return Collections.unmodifiableList(anchors);
    }

    public void addAnchor(BlockPos pos) {
        BlockPos imm = pos.immutable();
        if (!anchors.contains(imm)) {
            anchors.add(imm);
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

    /** 该五指悬庭是否已完成二次右键净化（容差 4 格以兼容历史存档微小校准偏差）。 */
    public boolean isCleansed(BlockPos center) {
        if (cleansedCenters.contains(center)) {
            return true;
        }
        for (BlockPos c : cleansedCenters) {
            if (Math.abs(c.getX() - center.getX()) <= 4
                    && Math.abs(c.getY() - center.getY()) <= 4
                    && Math.abs(c.getZ() - center.getZ()) <= 4) {
                return true;
            }
        }
        return false;
    }

    public void markCleansed(BlockPos center) {
        BlockPos imm = center.immutable();
        if (!isCleansed(imm)) {
            cleansedCenters.add(imm);
            setDirty();
        }
    }

    public boolean unmarkCleansed(BlockPos center) {
        boolean removed = cleansedCenters.removeIf(c ->
                Math.abs(c.getX() - center.getX()) <= 4
                        && Math.abs(c.getY() - center.getY()) <= 4
                        && Math.abs(c.getZ() - center.getZ()) <= 4);
        if (removed) {
            setDirty();
        }
        return removed;
    }

    public int clearCleansed() {
        int n = cleansedCenters.size();
        if (n > 0) {
            cleansedCenters.clear();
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
        ListTag cleansed = tag.getList("Cleansed", Tag.TAG_COMPOUND);
        for (int i = 0; i < cleansed.size(); i++) {
            CompoundTag c = cleansed.getCompound(i);
            data.cleansedCenters.add(new BlockPos(c.getInt("x"), c.getInt("y"), c.getInt("z")));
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
        ListTag cleansed = new ListTag();
        for (BlockPos pos : cleansedCenters) {
            CompoundTag c = new CompoundTag();
            c.putInt("x", pos.getX());
            c.putInt("y", pos.getY());
            c.putInt("z", pos.getZ());
            cleansed.add(c);
        }
        tag.put("Cleansed", cleansed);
        return tag;
    }
}
