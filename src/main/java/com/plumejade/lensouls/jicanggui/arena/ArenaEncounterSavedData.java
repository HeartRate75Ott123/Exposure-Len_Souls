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
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 维度级多结构五指悬庭战斗遭遇持久化存档（按广场中心坐标独立存储，兼容迁移旧版单遭遇存档）：
 * <p>
 * 确保同维度自然生成或指令生成的多个五指悬庭完全独立运行与存档，
 * 并在大退重进/重启后准确还原各场地的季沧癸战斗、单向结界、受困名单与撤场收尾。
 */
public final class ArenaEncounterSavedData extends SavedData {

    private static final String DATA_NAME = "lensouls_arena_encounter";

    public static final class SavedEncounter {
        public ArenaEncounterManager.Phase phase = ArenaEncounterManager.Phase.FIGHTING;
        public BlockPos arenaCenter = BlockPos.ZERO;
        @Nullable
        public UUID bossUuid = null;
        @Nullable
        public UUID coreUuid = null;
        @Nullable
        public UUID actorPlayerUuid = null;
        public boolean barrierActive = false;
        public boolean hadSurvivalChallenger = false;
        public boolean promotedFromIntro = false;
        public boolean sunriseCompleted = false;
        public final Set<UUID> trappedPlayers = new HashSet<>();
    }

    private final Map<BlockPos, SavedEncounter> encounters = new HashMap<>();

    public static ArenaEncounterSavedData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new Factory<>(ArenaEncounterSavedData::new, ArenaEncounterSavedData::load, null),
                DATA_NAME);
    }

    public Collection<SavedEncounter> getAll() {
        return Collections.unmodifiableCollection(encounters.values());
    }

    public void saveEncounter(ArenaEncounterManager.EncounterState state) {
        BlockPos key = state.arenaCenter.immutable();
        if (key.equals(BlockPos.ZERO)) return;
        SavedEncounter entry = new SavedEncounter();
        entry.phase = state.phase;
        entry.arenaCenter = key;
        entry.bossUuid = state.bossUuid;
        entry.coreUuid = state.coreUuid;
        entry.actorPlayerUuid = (state.phase == ArenaEncounterManager.Phase.INTRO_CUTSCENE)
                ? state.actorPlayerUuid
                : state.pendingIntroActorReposition;
        entry.barrierActive = state.barrierActive;
        entry.hadSurvivalChallenger = state.hadSurvivalChallenger;
        entry.promotedFromIntro = state.pendingIntroBossReset;
        entry.sunriseCompleted = state.sunriseCompleted;
        entry.trappedPlayers.addAll(state.trappedPlayers);
        encounters.put(key, entry);
        this.setDirty();
    }

    public void removeEncounter(BlockPos center) {
        if (encounters.remove(center.immutable()) != null) {
            this.setDirty();
        }
    }

    public void clearAll() {
        if (!encounters.isEmpty()) {
            encounters.clear();
            this.setDirty();
        }
    }

    public static ArenaEncounterSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        ArenaEncounterSavedData data = new ArenaEncounterSavedData();
        if (tag.contains("Encounters", Tag.TAG_LIST)) {
            ListTag list = tag.getList("Encounters", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                SavedEncounter entry = readEntry(list.getCompound(i));
                if (entry != null && !entry.arenaCenter.equals(BlockPos.ZERO)) {
                    data.encounters.put(entry.arenaCenter, entry);
                }
            }
            return data;
        }
        // 兼容迁移旧版单遭遇格式
        if (tag.getBoolean("Active")) {
            SavedEncounter legacy = readEntry(tag);
            if (legacy != null && !legacy.arenaCenter.equals(BlockPos.ZERO)) {
                data.encounters.put(legacy.arenaCenter, legacy);
                data.setDirty();
            }
        }
        return data;
    }

    @Nullable
    private static SavedEncounter readEntry(CompoundTag tag) {
        if (!tag.contains("CenterX")) return null;
        SavedEncounter entry = new SavedEncounter();
        entry.arenaCenter = new BlockPos(tag.getInt("CenterX"), tag.getInt("CenterY"), tag.getInt("CenterZ"));
        if (tag.contains("Phase", Tag.TAG_STRING)) {
            try {
                entry.phase = ArenaEncounterManager.Phase.valueOf(tag.getString("Phase"));
            } catch (IllegalArgumentException ignored) {
                entry.phase = ArenaEncounterManager.Phase.FIGHTING;
            }
        }
        if (tag.hasUUID("BossUuid")) {
            entry.bossUuid = tag.getUUID("BossUuid");
        }
        if (tag.hasUUID("CoreUuid")) {
            entry.coreUuid = tag.getUUID("CoreUuid");
        }
        if (tag.hasUUID("ActorUuid")) {
            entry.actorPlayerUuid = tag.getUUID("ActorUuid");
        }
        entry.barrierActive = tag.getBoolean("BarrierActive");
        entry.hadSurvivalChallenger = tag.getBoolean("HadSurvival");
        entry.promotedFromIntro = tag.getBoolean("PromotedFromIntro");
        entry.sunriseCompleted = tag.getBoolean("SunriseCompleted");
        ListTag list = tag.getList("TrappedPlayers", Tag.TAG_STRING);
        for (int i = 0; i < list.size(); i++) {
            try {
                entry.trappedPlayers.add(UUID.fromString(list.getString(i)));
            } catch (IllegalArgumentException ignored) {
            }
        }
        if (!entry.trappedPlayers.isEmpty()) {
            entry.hadSurvivalChallenger = true;
        }
        return entry;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (SavedEncounter entry : encounters.values()) {
            CompoundTag c = new CompoundTag();
            c.putString("Phase", entry.phase.name());
            c.putInt("CenterX", entry.arenaCenter.getX());
            c.putInt("CenterY", entry.arenaCenter.getY());
            c.putInt("CenterZ", entry.arenaCenter.getZ());
            if (entry.bossUuid != null) {
                c.putUUID("BossUuid", entry.bossUuid);
            }
            if (entry.coreUuid != null) {
                c.putUUID("CoreUuid", entry.coreUuid);
            }
            if (entry.actorPlayerUuid != null) {
                c.putUUID("ActorUuid", entry.actorPlayerUuid);
            }
            c.putBoolean("BarrierActive", entry.barrierActive);
            c.putBoolean("HadSurvival", entry.hadSurvivalChallenger);
            c.putBoolean("PromotedFromIntro", entry.promotedFromIntro);
            c.putBoolean("SunriseCompleted", entry.sunriseCompleted);
            ListTag players = new ListTag();
            for (UUID uid : entry.trappedPlayers) {
                players.add(StringTag.valueOf(uid.toString()));
            }
            c.put("TrappedPlayers", players);
            list.add(c);
        }
        tag.put("Encounters", list);
        return tag;
    }
}
