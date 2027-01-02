package com.plumejade.lensouls.combat;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.config.BossEntityLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;

import java.util.HashMap;
import java.util.Map;

/**
 * 六阶段战斗阶位与基础数值底线加载器（数据驱动，支持 {@code /reload} 热重载）。
 * <p>
 * 路径：{@code data/lensouls/combat_tiers/*.json}
 * 支持三类顶层键：
 * <ul>
 *   <li>{@code "stage_baselines"}：{@code "<stage>": { "normal": {...}, "elite": {...}, "boss": {...} }}</li>
 *   <li>{@code "mod_stages"}：{@code "<mod_id>": { "stage": 2, "mist_soft_lock": true }}</li>
 *   <li>{@code "entities"}：{@code "<modid:entity>": { "stage": 3, "role": "boss", "min_hp": ..., ... }}</li>
 * </ul>
 */
public class CombatTierLoader extends SimpleJsonResourceReloadListener {

    private static final Gson GSON = new GsonBuilder().setLenient().create();
    private static final String FOLDER = "combat_tiers";

    public record StatFloor(double minHp, double minAtk, double minArmor, double minToughness, int targetTtkSeconds) {
        public static final StatFloor EMPTY = new StatFloor(0, 0, 0, 0, 0);
    }

    public record EntityTierOverride(
            Integer stage,
            String role,
            Double minHp,
            Double minAtk,
            Double minArmor,
            Double minToughness,
            Integer targetTtkSeconds,
            Boolean mistSoftLock
    ) {}

    public record ResolvedTier(
            int stage,
            String role,
            double minHp,
            double minAtk,
            double minArmor,
            double minToughness,
            int targetTtkSeconds,
            boolean mistSoftLock
    ) {}

    private static final int[] DEFAULT_BOSS_TTK = {30, 45, 60, 75, 95, 120};

    private static volatile Map<String, StatFloor> baselines = Map.of();
    private static volatile Map<String, Integer> modStages = Map.of();
    private static volatile Map<ResourceLocation, EntityTierOverride> entityOverrides = Map.of();

    public CombatTierLoader() {
        super(GSON, FOLDER);
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> entries, ResourceManager manager, ProfilerFiller profiler) {
        Map<String, StatFloor> newBaselines = new HashMap<>();
        Map<String, Integer> newModStages = new HashMap<>();
        Map<ResourceLocation, EntityTierOverride> newOverrides = new HashMap<>();

        for (Map.Entry<ResourceLocation, JsonElement> entry : entries.entrySet()) {
            if (!entry.getValue().isJsonObject()) continue;
            JsonObject root = entry.getValue().getAsJsonObject();

            if (root.has("stage_baselines") && root.get("stage_baselines").isJsonObject()) {
                JsonObject sb = root.getAsJsonObject("stage_baselines");
                for (String stageKey : sb.keySet()) {
                    JsonObject stageObj = sb.getAsJsonObject(stageKey);
                    for (String roleKey : stageObj.keySet()) {
                        JsonObject fo = stageObj.getAsJsonObject(roleKey);
                        newBaselines.put(stageKey + ":" + roleKey, new StatFloor(
                                getDouble(fo, "min_hp", 0),
                                getDouble(fo, "min_atk", 0),
                                getDouble(fo, "min_armor", 0),
                                getDouble(fo, "min_toughness", 0),
                                getInt(fo, "target_ttk_seconds", 0)
                        ));
                    }
                }
            }

            if (root.has("mod_stages") && root.get("mod_stages").isJsonObject()) {
                JsonObject ms = root.getAsJsonObject("mod_stages");
                for (String modId : ms.keySet()) {
                    JsonElement val = ms.get(modId);
                    if (val.isJsonPrimitive()) {
                        newModStages.put(modId, clampStage(val.getAsInt()));
                    } else if (val.isJsonObject() && val.getAsJsonObject().has("stage")) {
                        newModStages.put(modId, clampStage(val.getAsJsonObject().get("stage").getAsInt()));
                    }
                }
            }

            if (root.has("entities") && root.get("entities").isJsonObject()) {
                JsonObject ent = root.getAsJsonObject("entities");
                for (String idStr : ent.keySet()) {
                    try {
                        ResourceLocation rl = ResourceLocation.parse(idStr);
                        JsonObject eo = ent.getAsJsonObject(idStr);
                        newOverrides.put(rl, new EntityTierOverride(
                                eo.has("stage") ? clampStage(eo.get("stage").getAsInt()) : null,
                                eo.has("role") ? eo.get("role").getAsString() : null,
                                eo.has("min_hp") ? eo.get("min_hp").getAsDouble() : null,
                                eo.has("min_atk") ? eo.get("min_atk").getAsDouble() : null,
                                eo.has("min_armor") ? eo.get("min_armor").getAsDouble() : null,
                                eo.has("min_toughness") ? eo.get("min_toughness").getAsDouble() : null,
                                eo.has("target_ttk_seconds") ? eo.get("target_ttk_seconds").getAsInt() : null,
                                eo.has("mist_soft_lock") ? eo.get("mist_soft_lock").getAsBoolean() : null
                        ));
                    } catch (Exception e) {
                        LenSouls.LOGGER.warn("[CombatTier] 无效实体 ID '{}' (文件: {})", idStr, entry.getKey());
                    }
                }
            }
        }

        baselines = Map.copyOf(newBaselines);
        modStages = Map.copyOf(newModStages);
        entityOverrides = Map.copyOf(newOverrides);
        LenSouls.LOGGER.info("[CombatTier] 加载 {} 条阶位底线, {} 个模组默认阶位, {} 条实体覆写",
                baselines.size(), modStages.size(), entityOverrides.size());
    }

    /** 首领清单和单独升格为 boss 的实体均保留弱点门槛。 */
    public static boolean hasBossWeaknessGate(LivingEntity entity) {
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        if (id == null) return false;
        EntityTierOverride override = entityOverrides.get(id);
        return BossEntityLoader.isBoss(entity) || (override != null && "boss".equals(override.role()));
    }

    public static ResolvedTier resolve(LivingEntity entity) {
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        EntityTierOverride ov = id != null ? entityOverrides.get(id) : null;
        String modId = id != null ? id.getNamespace() : "minecraft";

        boolean isBoss = BossEntityLoader.isBoss(entity);
        String role;
        if (ov != null && ov.role() != null && !ov.role().isBlank()) {
            role = ov.role();
        } else if (isBoss) {
            role = "boss";
        } else if (entity instanceof Animal) {
            role = "critter";
        } else {
            role = "normal";
        }

        int stage;
        if (ov != null && ov.stage() != null) {
            stage = ov.stage();
        } else {
            stage = modStages.getOrDefault(modId, 0);
        }
        stage = clampStage(stage);

        StatFloor floor = baselines.getOrDefault(stage + ":" + role, StatFloor.EMPTY);
        double minHp = (ov != null && ov.minHp() != null) ? ov.minHp() : floor.minHp();
        double minAtk = (ov != null && ov.minAtk() != null) ? ov.minAtk() : floor.minAtk();
        double minArmor = (ov != null && ov.minArmor() != null) ? ov.minArmor() : floor.minArmor();
        double minTough = (ov != null && ov.minToughness() != null) ? ov.minToughness() : floor.minToughness();
        int ttk = (ov != null && ov.targetTtkSeconds() != null)
                ? ov.targetTtkSeconds()
                : (floor.targetTtkSeconds() > 0 ? floor.targetTtkSeconds() : DEFAULT_BOSS_TTK[stage]);
        boolean mistLock = (ov != null && ov.mistSoftLock() != null) ? ov.mistSoftLock() : isBoss;

        return new ResolvedTier(stage, role, minHp, minAtk, minArmor, minTough, ttk, mistLock);
    }

    public static int getStage(LivingEntity entity) {
        return resolve(entity).stage();
    }

    /** 根据实体 ID（如 {@code minecraft:zombie}）解析阶段（0..5），客户端同步后同样可用。 */
    public static int getStageById(String entityId) {
        if (entityId == null || entityId.isEmpty()) return 0;
        ResourceLocation rl = ResourceLocation.tryParse(entityId);
        if (rl == null) return 0;
        EntityTierOverride ov = entityOverrides.get(rl);
        if (ov != null && ov.stage() != null) return clampStage(ov.stage());
        return clampStage(modStages.getOrDefault(rl.getNamespace(), 0));
    }

    public static Map<String, Integer> allModStages() {
        return modStages;
    }

    public static Map<String, Integer> allEntityStageOverrides() {
        Map<String, Integer> out = new HashMap<>();
        for (Map.Entry<ResourceLocation, EntityTierOverride> e : entityOverrides.entrySet()) {
            if (e.getValue().stage() != null) {
                out.put(e.getKey().toString(), e.getValue().stage());
            }
        }
        return Map.copyOf(out);
    }

    /** 客户端同步缓存：供照片图鉴等 UI 展示真实阶段与筛选，不编造数据。 */
    public static void setClientStageCache(Map<String, Integer> mods, Map<String, Integer> entities) {
        Map<String, Integer> newMods = new HashMap<>();
        if (mods != null) {
            for (Map.Entry<String, Integer> e : mods.entrySet()) {
                newMods.put(e.getKey(), clampStage(e.getValue()));
            }
        }
        Map<ResourceLocation, EntityTierOverride> newOverrides = new HashMap<>();
        if (entities != null) {
            for (Map.Entry<String, Integer> e : entities.entrySet()) {
                ResourceLocation rl = ResourceLocation.tryParse(e.getKey());
                if (rl != null) {
                    newOverrides.put(rl, new EntityTierOverride(
                            clampStage(e.getValue()), null, null, null, null, null, null, null));
                }
            }
        }
        modStages = Map.copyOf(newMods);
        entityOverrides = Map.copyOf(newOverrides);
    }

    public static boolean hasMistSoftLock(LivingEntity entity) {
        return resolve(entity).mistSoftLock();
    }

    public static int getTargetTtkSeconds(LivingEntity entity) {
        return Math.max(10, resolve(entity).targetTtkSeconds());
    }

    private static int clampStage(int s) {
        return Math.max(0, Math.min(5, s));
    }

    private static double getDouble(JsonObject obj, String key, double def) {
        return obj.has(key) && obj.get(key).isJsonPrimitive() ? obj.get(key).getAsDouble() : def;
    }

    private static int getInt(JsonObject obj, String key, int def) {
        return obj.has(key) && obj.get(key).isJsonPrimitive() ? obj.get(key).getAsInt() : def;
    }
}
