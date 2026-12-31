package com.plumejade.lensouls.mindworld;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.neoforged.neoforge.common.util.INBTSerializable;

import java.util.EnumSet;
import java.util.Map;

/**
 * 玩家附件持久化容器，包裹纯 Java {@link PlayerMindWorldState}。
 */
public class PlayerMindWorldData implements INBTSerializable<CompoundTag> {

    private final PlayerMindWorldState state = new PlayerMindWorldState();

    public PlayerMindWorldState state() {
        return state;
    }

    @Override
    public CompoundTag serializeNBT(HolderLookup.Provider provider) {
        CompoundTag root = new CompoundTag();
        writeStringSet(root, "stages", state.unlockedStages());
        writeStringSet(root, "structures", state.unlockedStructures());
        writeStringSet(root, "categories", state.unlockedCategories());

        CompoundTag typeTag = new CompoundTag();
        for (Map.Entry<String, EnumSet<ExplorationMark>> e : state.typeMarks().entrySet()) {
            ListTag marks = new ListTag();
            for (ExplorationMark m : e.getValue()) {
                marks.add(StringTag.valueOf(m.name()));
            }
            typeTag.put(e.getKey(), marks);
        }
        root.put("typeMarks", typeTag);

        CompoundTag spotTag = new CompoundTag();
        for (Map.Entry<StructureSpotKey, EnumSet<ExplorationMark>> e : state.spotMarks().entrySet()) {
            ListTag marks = new ListTag();
            for (ExplorationMark m : e.getValue()) {
                marks.add(StringTag.valueOf(m.name()));
            }
            spotTag.put(e.getKey().toCompactKey(), marks);
        }
        root.put("spotMarks", spotTag);
        return root;
    }

    @Override
    public void deserializeNBT(HolderLookup.Provider provider, CompoundTag root) {
        state.clear();
        if (root == null) return;
        for (String s : readStringList(root, "stages")) state.grantStage(s);
        for (String s : readStringList(root, "structures")) state.grantStructure(s);
        for (String s : readStringList(root, "categories")) state.grantCategory(s);

        if (root.contains("typeMarks", Tag.TAG_COMPOUND)) {
            CompoundTag typeTag = root.getCompound("typeMarks");
            for (String key : typeTag.getAllKeys()) {
                ListTag list = typeTag.getList(key, Tag.TAG_STRING);
                for (int i = 0; i < list.size(); i++) {
                    try {
                        state.markType(key, ExplorationMark.valueOf(list.getString(i)));
                    } catch (IllegalArgumentException ignored) {
                    }
                }
            }
        }
        if (root.contains("spotMarks", Tag.TAG_COMPOUND)) {
            CompoundTag spotTag = root.getCompound("spotMarks");
            for (String rawKey : spotTag.getAllKeys()) {
                try {
                    StructureSpotKey spot = StructureSpotKey.fromCompactKey(rawKey);
                    ListTag list = spotTag.getList(rawKey, Tag.TAG_STRING);
                    for (int i = 0; i < list.size(); i++) {
                        try {
                            state.markSpot(spot, ExplorationMark.valueOf(list.getString(i)));
                        } catch (IllegalArgumentException ignored) {
                        }
                    }
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
    }

    private static void writeStringSet(CompoundTag root, String key, Iterable<String> values) {
        ListTag list = new ListTag();
        for (String v : values) {
            list.add(StringTag.valueOf(v));
        }
        root.put(key, list);
    }

    private static java.util.List<String> readStringList(CompoundTag root, String key) {
        if (!root.contains(key, Tag.TAG_LIST)) return java.util.List.of();
        ListTag list = root.getList(key, Tag.TAG_STRING);
        java.util.List<String> out = new java.util.ArrayList<>(list.size());
        for (int i = 0; i < list.size(); i++) {
            out.add(list.getString(i));
        }
        return out;
    }
}
