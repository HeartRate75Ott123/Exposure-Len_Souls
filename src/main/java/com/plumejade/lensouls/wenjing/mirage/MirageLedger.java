package com.plumejade.lensouls.wenjing.mirage;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

/** Lives in overworld storage. Only checkpoints survive a restart, never the camera/actor handles. */
final class MirageLedger extends SavedData {
    private final CompoundTag data;
    private MirageLedger(CompoundTag tag) { data=tag; }
    static MirageLedger get(ServerPlayer p) {
        return p.server.overworld().getDataStorage().computeIfAbsent(
            new Factory<>(()->new MirageLedger(new CompoundTag()),(tag,provider)->new MirageLedger(tag),null),
            "lensouls_awakening");
    }
    CompoundTag recordFor(ServerPlayer p) {
        String key=p.getStringUUID();
        if(!data.contains(key)) {
            CompoundTag row=new CompoundTag();
            int next=data.getInt("next");
            row.putInt("slot",next);
            data.putInt("next",next+1);
            data.put(key,row);
            setDirty();
        }
        return data.getCompound(key);
    }
    @Override public CompoundTag save(CompoundTag out, HolderLookup.Provider lookup) {
        return out.merge(data);
    }
}
