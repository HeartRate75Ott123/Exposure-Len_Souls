package com.plumejade.lensouls.gacha;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.plumejade.lensouls.LenSouls;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 动态阶段奖池数据包加载器（{@code data/<ns>/gacha_pools/*.json}），支持 {@code /reload} 热重载。
 */
public final class GachaPoolLoader extends SimpleJsonResourceReloadListener {

    private static final Gson GSON = new GsonBuilder().create();
    private static volatile Map<String, GachaPoolDef> POOLS = Map.of();
    private static volatile List<GachaPoolDef> ORDERED = List.of();

    public GachaPoolLoader() {
        super(GSON, "gacha_pools");
    }

    @Override
    protected void apply(@NotNull Map<ResourceLocation, JsonElement> objects,
                         @NotNull ResourceManager resourceManager,
                         @NotNull ProfilerFiller profiler) {
        Map<String, GachaPoolDef> loaded = new LinkedHashMap<>();
        int entryTotal = 0;

        for (Map.Entry<ResourceLocation, JsonElement> fileEntry : objects.entrySet()) {
            ResourceLocation fileId = fileEntry.getKey();
            try {
                if (!fileEntry.getValue().isJsonObject()) continue;
                JsonObject root = fileEntry.getValue().getAsJsonObject();
                String id = getString(root, "id", fileId.getPath());
                int order = getInt(root, "order", 100);
                String titleKey = getString(root, "title_key", "gui.lensouls.gacha.pool." + id);
                String subtitleKey = getString(root, "subtitle_key", "gui.lensouls.gacha.pool." + id + ".desc");
                int cost = Math.max(1, getInt(root, "cost", 1));
                int tenCost = Math.max(1, getInt(root, "ten_cost", cost * 10));

                int epicThreshold = 10;
                int legendaryThreshold = 30;
                if (root.has("pity") && root.get("pity").isJsonObject()) {
                    JsonObject pityObj = root.getAsJsonObject("pity");
                    epicThreshold = Math.max(0, getInt(pityObj, "epic_threshold", 10));
                    legendaryThreshold = Math.max(0, getInt(pityObj, "legendary_threshold", 30));
                }

                List<GachaEntryDef> entries = new ArrayList<>();
                if (root.has("entries") && root.get("entries").isJsonArray()) {
                    JsonArray arr = root.getAsJsonArray("entries");
                    int idx = 0;
                    for (JsonElement elem : arr) {
                        idx++;
                        if (!elem.isJsonObject()) continue;
                        JsonObject obj = elem.getAsJsonObject();
                        String itemId = getString(obj, "item", "");
                        if (itemId.isBlank()) continue;
                        String eid = getString(obj, "id", id + "_" + idx);
                        int minCount = Math.max(1, getInt(obj, "min_count", getInt(obj, "count", 1)));
                        int maxCount = Math.max(minCount, getInt(obj, "max_count", minCount));
                        int minStage = clampStage(getInt(obj, "min_stage", 1));
                        int maxStage = Math.max(minStage, clampStage(getInt(obj, "max_stage", 5)));
                        int weight = Math.max(0, getInt(obj, "weight", 10));
                        GachaRarity override = GachaRarity.parseOrNull(getString(obj, "rarity", ""));

                        Map<String, Integer> enchants = new LinkedHashMap<>();
                        if (obj.has("enchantments") && obj.get("enchantments").isJsonObject()) {
                            JsonObject eo = obj.getAsJsonObject("enchantments");
                            for (String ek : eo.keySet()) {
                                if (eo.get(ek).isJsonPrimitive()) {
                                    enchants.put(ek, Math.max(1, eo.get(ek).getAsInt()));
                                }
                            }
                        }

                        Map<Integer, Integer> stageWeights = new LinkedHashMap<>();
                        if (obj.has("stage_weights") && obj.get("stage_weights").isJsonObject()) {
                            JsonObject swo = obj.getAsJsonObject("stage_weights");
                            for (String sk : swo.keySet()) {
                                try {
                                    int s = clampStage(Integer.parseInt(sk.trim()));
                                    stageWeights.put(s, Math.max(0, swo.get(sk).getAsInt()));
                                } catch (NumberFormatException ignored) {
                                    LenSouls.LOGGER.warn("[Gacha] Invalid stage_weights key '{}' in {}", sk, fileId);
                                }
                            }
                        }

                        entries.add(new GachaEntryDef(eid, itemId, minCount, maxCount, enchants,
                                minStage, maxStage, weight, Map.copyOf(stageWeights), override));
                    }
                }

                loaded.put(id, new GachaPoolDef(id, order, titleKey, subtitleKey,
                        cost, tenCost, epicThreshold, legendaryThreshold, List.copyOf(entries)));
                entryTotal += entries.size();
            } catch (Exception ex) {
                LenSouls.LOGGER.error("[Gacha] Failed to parse pool file {}", fileId, ex);
            }
        }

        List<GachaPoolDef> ordered = new ArrayList<>(loaded.values());
        ordered.sort(Comparator.comparingInt(GachaPoolDef::order).thenComparing(GachaPoolDef::id));
        POOLS = Map.copyOf(loaded);
        ORDERED = List.copyOf(ordered);
        LenSouls.LOGGER.info("[Gacha] Loaded {} gacha pool(s), {} total entries", ordered.size(), entryTotal);
    }

    public static GachaPoolDef getPool(String id) {
        return id == null ? null : POOLS.get(id);
    }

    public static Collection<GachaPoolDef> getAllPools() {
        return ORDERED;
    }

    public static void clearAll() {
        POOLS = Map.of();
        ORDERED = List.of();
    }

    private static int clampStage(int s) {
        return Math.max(1, Math.min(5, s));
    }

    private static String getString(JsonObject obj, String key, String fallback) {
        if (obj.has(key) && obj.get(key).isJsonPrimitive()) {
            return obj.get(key).getAsString();
        }
        return fallback;
    }

    private static int getInt(JsonObject obj, String key, int fallback) {
        if (obj.has(key) && obj.get(key).isJsonPrimitive()) {
            try {
                return obj.get(key).getAsInt();
            } catch (Exception ignored) {
                return fallback;
            }
        }
        return fallback;
    }
}
