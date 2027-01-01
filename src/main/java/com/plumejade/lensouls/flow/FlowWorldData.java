package com.plumejade.lensouls.flow;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * 世界级流程状态（主世界 {@link SavedData}），用于控制第三单完成后新区域钻石矿脉解锁。
 * 提供无锁 volatile 读缓存供世界生成线程安全读取。
 */
public class FlowWorldData extends SavedData {
    private static final String DATA_NAME = "lensouls_flow_world";
    private static final SavedData.Factory<FlowWorldData> FACTORY =
            new SavedData.Factory<>(FlowWorldData::new, FlowWorldData::load, null);

    private static volatile boolean cachedOresUnlocked = false;

    private boolean oresUnlocked;

    public FlowWorldData() {
    }

    public static FlowWorldData get(MinecraftServer server) {
        ServerLevel overworld = server.overworld();
        return overworld.getDataStorage().computeIfAbsent(FACTORY, DATA_NAME);
    }

    public static boolean isOresUnlockedFast() {
        return cachedOresUnlocked;
    }

    public boolean isOresUnlocked() {
        return oresUnlocked;
    }

    public static boolean unlockOres(MinecraftServer server) {
        FlowWorldData data = get(server);
        if (data.oresUnlocked) {
            cachedOresUnlocked = true;
            return false;
        }
        data.oresUnlocked = true;
        cachedOresUnlocked = true;
        data.setDirty();
        server.getPlayerList().broadcastSystemMessage(
                Component.translatable("message.lensouls.flow.ores_unlocked"), false);
        return true;
    }

    private static FlowWorldData load(CompoundTag tag, HolderLookup.Provider provider) {
        FlowWorldData data = new FlowWorldData();
        data.oresUnlocked = tag.getBoolean("ores_unlocked");
        cachedOresUnlocked = data.oresUnlocked;
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        tag.putBoolean("ores_unlocked", oresUnlocked);
        return tag;
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        cachedOresUnlocked = get(event.getServer()).isOresUnlocked();
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        cachedOresUnlocked = false;
    }
}
