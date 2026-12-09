package com.plumejade.lensouls.jicanggui.arena;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * 维度级五指悬庭战斗遭遇持久化存档：
 * <p>
 * 确保单人存档大退重进或服务器重启后，仍能准确还原进行中的季沧癸战斗、单向结界与受困玩家名单，
 * 彻底杜绝「季沧癸存活但结界消失、朝之核错误重置或演出卡死」等状态撕裂问题。
 */
public final class ArenaEncounterSavedData extends SavedData {

    private static final String DATA_NAME = "lensouls_arena_encounter";

    private boolean active = false;
    private String phaseName = ArenaEncounterManager.Phase.FIGHTING.name();
    private BlockPos arenaCenter = BlockPos.ZERO;
    @Nullable
    private UUID bossUuid = null;
    @Nullable
    private UUID coreUuid = null;
    private boolean barrierActive = false;
    private final Set<UUID> trappedPlayers = new HashSet<>();

    public static ArenaEncounterSavedData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new Factory<>(ArenaEncounterSavedData::new, ArenaEncounterSavedData::load, null),
                DATA_NAME);
    }

    public boolean isActive() {
        return active && !arenaCenter.equals(BlockPos.ZERO);
    }

    public ArenaEncounterManager.Phase getPhase() {
        try {
            return ArenaEncounterManager.Phase.valueOf(phaseName);
        } catch (IllegalArgumentException ignored) {
            return ArenaEncounterManager.Phase.FIGHTING;
        }
    }

    public BlockPos getArenaCenter() {
        return arenaCenter;
    }

    @Nullable
    public UUID getBossUuid() {
        return bossUuid;
    }

    @Nullable
    public UUID getCoreUuid() {
        return coreUuid;
    }

    public boolean isBarrierActive() {
        return barrierActive;
    }

    public Set<UUID> getTrappedPlayers() {
        return trappedPlayers;
    }

    public void saveFrom(ArenaEncounterManager.EncounterState state) {
        this.active = true;
        this.phaseName = state.phase.name();
        this.arenaCenter = state.arenaCenter.immutable();
        this.bossUuid = state.bossUuid;
        this.coreUuid = state.coreUuid;
        this.barrierActive = state.barrierActive;
        this.trappedPlayers.clear();
        this.trappedPlayers.addAll(state.trappedPlayers);
        this.setDirty();
    }

    public void clear() {
        if (!this.active && this.bossUuid == null && this.coreUuid == null && this.trappedPlayers.isEmpty()) {
            return;
        }
        this.active = false;
        this.phaseName = ArenaEncounterManager.Phase.FIGHTING.name();
        this.arenaCenter = BlockPos.ZERO;
        this.bossUuid = null;
        this.coreUuid = null;
        this.barrierActive = false;
        this.trappedPlayers.clear();
        this.setDirty();
    }

    public static ArenaEncounterSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        ArenaEncounterSavedData data = new ArenaEncounterSavedData();
        data.active = tag.getBoolean("Active");
        if (tag.contains("Phase", Tag.TAG_STRING)) {
            data.phaseName = tag.getString("Phase");
        }
        if (tag.contains("CenterX")) {
            data.arenaCenter = new BlockPos(tag.getInt("CenterX"), tag.getInt("CenterY"), tag.getInt("CenterZ"));
        }
        if (tag.hasUUID("BossUuid")) {
            data.bossUuid = tag.getUUID("BossUuid");
        }
        if (tag.hasUUID("CoreUuid")) {
            data.coreUuid = tag.getUUID("CoreUuid");
        }
        data.barrierActive = tag.getBoolean("BarrierActive");
        ListTag list = tag.getList("TrappedPlayers", Tag.TAG_STRING);
        for (int i = 0; i < list.size(); i++) {
            try {
                data.trappedPlayers.add(UUID.fromString(list.getString(i)));
            } catch (IllegalArgumentException ignored) {
            }
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putBoolean("Active", active);
        tag.putString("Phase", phaseName);
        tag.putInt("CenterX", arenaCenter.getX());
        tag.putInt("CenterY", arenaCenter.getY());
        tag.putInt("CenterZ", arenaCenter.getZ());
        if (bossUuid != null) {
            tag.putUUID("BossUuid", bossUuid);
        }
        if (coreUuid != null) {
            tag.putUUID("CoreUuid", coreUuid);
        }
        tag.putBoolean("BarrierActive", barrierActive);
        ListTag list = new ListTag();
        for (UUID uid : trappedPlayers) {
            list.add(StringTag.valueOf(uid.toString()));
        }
        tag.put("TrappedPlayers", list);
        return tag;
    }
}
