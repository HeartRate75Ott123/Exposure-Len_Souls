package com.plumejade.lensouls.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.plumejade.lensouls.LenSouls;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

import javax.annotation.Nullable;
import java.util.*;

/**
 * 数据驱动照片单卡定义加载器（{@code data/lensouls/photo_defs/*.json}）。
 * <p>
 * 支撑全整合包 486+ 真实可遇生物的确定性词条、弹幕参数、弱照片扩容与命中率抵扣，
 * 并与旧版硬编码表（{@code PhotographEffectRegistry} / {@code PhotoSpecialEffects}）平滑合并（本表优先）。
 */
public class PhotoDefLoader extends SimpleJsonResourceReloadListener {

    private static final Gson GSON = new GsonBuilder().setLenient().create();
    private static final String FOLDER = "photo_defs";

    public record PotionDef(String effectId, int amplifier) {}
    public record AttrDef(String attrId, double amount, String op) {}
    public record DamageRuleDef(String kind, float mult) {}
    public record BarrageDef(
            String archetype,
            float chance,
            float staminaCost,
            int icdTicks,
            float damageMult,
            int count,
            float spreadDeg,
            float range,
            String element,
            @Nullable String statusEffect,
            int statusDuration,
            int statusAmp,
            int color,
            @Nullable String nativeClass
    ) {}

    public record PhotoDef(
            String entityId,
            List<String> lines,
            double hitChance,
            int weakSlotBonus,
            List<PotionDef> potions,
            List<AttrDef> attributes,
            Set<String> immunities,
            List<DamageRuleDef> damageTaken,
            float meleeBonus,
            float rangedBonus,
            float magicBonus,
            @Nullable BarrageDef barrage
    ) {}

    private static volatile Map<String, PhotoDef> defs = Map.of();

    public PhotoDefLoader() {
        super(GSON, FOLDER);
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        Map<String, PhotoDef> newMap = new HashMap<>();
        for (Map.Entry<ResourceLocation, JsonElement> file : files.entrySet()) {
            if (!file.getValue().isJsonObject()) continue;
            JsonObject root = file.getValue().getAsJsonObject();
            for (String entityId : root.keySet()) {
                JsonElement val = root.get(entityId);
                if (!val.isJsonObject()) continue;
                try {
                    newMap.put(entityId, parseEntry(entityId, val.getAsJsonObject()));
                } catch (Exception e) {
                    LenSouls.LOGGER.warn("[PhotoDefs] 解析 '{}' 失败 (文件 {}): {}", entityId, file.getKey(), e.getMessage());
                }
            }
        }
        defs = Map.copyOf(newMap);
        LenSouls.LOGGER.info("[PhotoDefs] 加载了 {} 张数据驱动照片定义", defs.size());
        List<String> unavailable = defs.keySet().stream().filter(id -> {
            ResourceLocation key = ResourceLocation.tryParse(id);
            return key == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(key);
        }).sorted().toList();
        if (!unavailable.isEmpty()) {
            LenSouls.LOGGER.info("[PhotoDefs] {} 张照片的实体未注册，已从图鉴候选中排除: {}",
                    unavailable.size(), unavailable);
        }
    }

    private static PhotoDef parseEntry(String entityId, JsonObject o) {
        List<String> lines = new ArrayList<>();
        if (o.has("lines") && o.get("lines").isJsonArray()) {
            for (JsonElement el : o.getAsJsonArray("lines")) {
                if (el.isJsonPrimitive()) lines.add(el.getAsString());
            }
        }
        double hitChance = o.has("hit_chance") ? o.get("hit_chance").getAsDouble() : Double.NaN;
        int weakSlotBonus = o.has("weak_slot_bonus") ? Math.max(0, o.get("weak_slot_bonus").getAsInt()) : 0;

        List<PotionDef> potions = new ArrayList<>();
        if (o.has("potions") && o.get("potions").isJsonArray()) {
            for (JsonElement el : o.getAsJsonArray("potions")) {
                if (!el.isJsonObject()) continue;
                JsonObject po = el.getAsJsonObject();
                String eff = getStr(po, "effect", "");
                int amp = getInt(po, "amplifier", 0);
                if (!eff.isEmpty()) potions.add(new PotionDef(eff, amp));
            }
        }

        List<AttrDef> attrs = new ArrayList<>();
        if (o.has("attributes") && o.get("attributes").isJsonArray()) {
            for (JsonElement el : o.getAsJsonArray("attributes")) {
                if (!el.isJsonObject()) continue;
                JsonObject ao = el.getAsJsonObject();
                String aid = getStr(ao, "attr", "");
                double amt = getDouble(ao, "amount", 0.0);
                String op = getStr(ao, "op", "multiply_base");
                if (!aid.isEmpty() && amt != 0.0) attrs.add(new AttrDef(aid, amt, op));
            }
        }

        Set<String> imm = new HashSet<>();
        if (o.has("immunities") && o.get("immunities").isJsonArray()) {
            for (JsonElement el : o.getAsJsonArray("immunities")) {
                if (el.isJsonPrimitive()) imm.add(el.getAsString());
            }
        }

        List<DamageRuleDef> rules = new ArrayList<>();
        if (o.has("damage_taken") && o.get("damage_taken").isJsonArray()) {
            for (JsonElement el : o.getAsJsonArray("damage_taken")) {
                if (!el.isJsonObject()) continue;
                JsonObject ro = el.getAsJsonObject();
                rules.add(new DamageRuleDef(getStr(ro, "kind", "all"), (float) getDouble(ro, "mult", 1.0)));
            }
        }

        float meleeBonus = (float) getDouble(o, "melee_bonus", 1.0);
        float rangedBonus = (float) getDouble(o, "ranged_bonus", 1.0);
        float magicBonus = (float) getDouble(o, "magic_bonus", 1.0);

        BarrageDef barrage = null;
        if (o.has("barrage") && o.get("barrage").isJsonObject()) {
            JsonObject bo = o.getAsJsonObject("barrage");
            barrage = new BarrageDef(
                    getStr(bo, "archetype", "PROJECTILE_FAN"),
                    (float) getDouble(bo, "chance", 0.14),
                    (float) getDouble(bo, "stamina_cost", 150.0),
                    getInt(bo, "icd_ticks", 15),
                    (float) getDouble(bo, "damage_mult", 1.0),
                    Math.max(1, getInt(bo, "count", 3)),
                    (float) getDouble(bo, "spread_deg", 14.0),
                    (float) getDouble(bo, "range", 18.0),
                    getStr(bo, "element", "fire"),
                    bo.has("status_effect") && !bo.get("status_effect").isJsonNull() ? bo.get("status_effect").getAsString() : null,
                    getInt(bo, "status_duration", 80),
                    getInt(bo, "status_amp", 0),
                    getInt(bo, "color", 0xFFAA44),
                    bo.has("native_class") && !bo.get("native_class").isJsonNull() ? bo.get("native_class").getAsString() : null
            );
        }

        return new PhotoDef(
                entityId,
                List.copyOf(lines),
                hitChance,
                weakSlotBonus,
                List.copyOf(potions),
                List.copyOf(attrs),
                Set.copyOf(imm),
                List.copyOf(rules),
                meleeBonus,
                rangedBonus,
                magicBonus,
                barrage
        );
    }

    @Nullable
    public static PhotoDef get(String entityId) {
        return entityId == null ? null : defs.get(entityId);
    }

    public static Map<String, PhotoDef> allMap() {
        return defs;
    }

    public static Set<String> allIds() {
        return defs.keySet();
    }

    public static void setClientCache(Map<String, PhotoDef> cache) {
        defs = Map.copyOf(cache);
    }

    private static String getStr(JsonObject o, String k, String def) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : def;
    }

    private static int getInt(JsonObject o, String k, int def) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsInt() : def;
    }

    private static double getDouble(JsonObject o, String k, double def) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsDouble() : def;
    }
}
