package com.plumejade.lensouls.boss;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.plumejade.lensouls.LenSouls;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

import java.util.HashMap;
import java.util.Map;

/**
 * Boss 阶层与韧性参数数据驱动加载器（{@code data/lensouls/boss_toughness/*.json}）。
 * <p>
 * 支持 {@code /reload} 热重载并经 {@link com.plumejade.lensouls.network.DatapackSyncPacket} 同步到客户端。
 */
public class BossToughnessLoader extends SimpleJsonResourceReloadListener {

    private static final Gson GSON = new GsonBuilder().setLenient().create();
    private static final String FOLDER = "boss_toughness";

    public record Entry(int tier, int requiredHits, int stunTicks, int invincibleTicks) {}

    private static volatile Map<String, Entry> entries = Map.of();

    public BossToughnessLoader() {
        super(GSON, FOLDER);
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        Map<String, Entry> newMap = new HashMap<>();
        for (Map.Entry<ResourceLocation, JsonElement> file : files.entrySet()) {
            if (!file.getValue().isJsonObject()) continue;
            JsonObject root = file.getValue().getAsJsonObject();
            for (String entityId : root.keySet()) {
                JsonElement val = root.get(entityId);
                if (!val.isJsonObject()) continue;
                JsonObject o = val.getAsJsonObject();
                int tier = o.has("tier") ? o.get("tier").getAsInt() : 0;
                int hits = o.has("required_hits") ? o.get("required_hits").getAsInt() : 0;
                int stun = o.has("stun_ticks") ? o.get("stun_ticks").getAsInt() : 0;
                int inv = o.has("invincible_ticks") ? o.get("invincible_ticks").getAsInt() : 0;
                newMap.put(entityId, new Entry(tier, hits, stun, inv));
            }
        }
        entries = Map.copyOf(newMap);
        LenSouls.LOGGER.info("[BossToughness] 加载了 {} 条 Boss 韧性数据", entries.size());
    }

    public static Entry get(String entityId) {
        return entityId == null ? null : entries.get(entityId);
    }

    public static Map<String, Entry> allEntries() {
        return entries;
    }

    public static void setClientCache(Map<String, Entry> cache) {
        entries = Map.copyOf(cache);
    }
}
