package com.plumejade.lensouls.equipset;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * 装备套装规则快照 + 槽位反向索引 + JSON 解析器（S1）。
 * <p>
 * 正式数据包目录为空时返回 {@link #EMPTY}；重载若全部条目出错则保留上一版有效快照，并输出具体文件与字段错误。
 */
public final class EquipmentSetRegistrySnapshot {

    public static final EquipmentSetRegistrySnapshot EMPTY = new EquipmentSetRegistrySnapshot(Map.of(), List.of());

    private final Map<String, EquipmentSetDefinition> definitions;
    private final Map<EquipmentSetSlot, List<EquipmentSetDefinition>> bySlot;
    private final List<String> lastErrors;

    private EquipmentSetRegistrySnapshot(Map<String, EquipmentSetDefinition> definitions, List<String> lastErrors) {
        this.definitions = definitions.isEmpty()
                ? Map.of()
                : Collections.unmodifiableMap(new TreeMap<>(definitions));

        EnumMap<EquipmentSetSlot, List<EquipmentSetDefinition>> slotIndex = new EnumMap<>(EquipmentSetSlot.class);
        for (EquipmentSetSlot slot : EquipmentSetSlot.values()) {
            slotIndex.put(slot, new ArrayList<>());
        }
        for (EquipmentSetDefinition def : this.definitions.values()) {
            for (EquipmentSetSlot slot : def.slotMatchers().keySet()) {
                slotIndex.get(slot).add(def);
            }
        }
        EnumMap<EquipmentSetSlot, List<EquipmentSetDefinition>> frozenIndex = new EnumMap<>(EquipmentSetSlot.class);
        for (EquipmentSetSlot slot : EquipmentSetSlot.values()) {
            frozenIndex.put(slot, List.copyOf(slotIndex.get(slot)));
        }
        this.bySlot = Collections.unmodifiableMap(frozenIndex);
        this.lastErrors = List.copyOf(lastErrors);
    }

    public boolean isEmpty() {
        return definitions.isEmpty();
    }

    public int size() {
        return definitions.size();
    }

    public Map<String, EquipmentSetDefinition> definitions() {
        return definitions;
    }

    public List<EquipmentSetDefinition> affectedBy(EquipmentSetSlot slot) {
        return bySlot.getOrDefault(slot, List.of());
    }

    public List<String> lastErrors() {
        return lastErrors;
    }

    public static EquipmentSetDefinition parseSingle(String id, JsonElement root) {
        if (root == null || !root.isJsonObject()) {
            throw new IllegalArgumentException("file " + id + ": root must be a JSON object");
        }
        JsonObject obj = root.getAsJsonObject();
        if (!obj.has("slots") || !obj.get("slots").isJsonObject()) {
            throw new IllegalArgumentException("file " + id + " field 'slots': must be a JSON object");
        }
        JsonObject slotsObj = obj.getAsJsonObject("slots");
        if (slotsObj.entrySet().isEmpty()) {
            throw new IllegalArgumentException("file " + id + " field 'slots': must not be empty");
        }

        EnumMap<EquipmentSetSlot, List<EquipmentMatcherSpec>> slotMatchers = new EnumMap<>(EquipmentSetSlot.class);
        for (Map.Entry<String, JsonElement> entry : slotsObj.entrySet()) {
            EquipmentSetSlot slot;
            try {
                slot = EquipmentSetSlot.parse(entry.getKey());
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("file " + id + " field 'slots." + entry.getKey() + "': " + e.getMessage());
            }
            if (!entry.getValue().isJsonArray()) {
                throw new IllegalArgumentException("file " + id + " field 'slots." + entry.getKey() + "': must be a JSON array");
            }
            JsonArray arr = entry.getValue().getAsJsonArray();
            if (arr.isEmpty()) {
                throw new IllegalArgumentException("file " + id + " field 'slots." + entry.getKey() + "': array must not be empty");
            }
            List<EquipmentMatcherSpec> specs = new ArrayList<>(arr.size());
            for (int i = 0; i < arr.size(); i++) {
                JsonElement item = arr.get(i);
                if (!item.isJsonPrimitive() || !item.getAsJsonPrimitive().isString()) {
                    throw new IllegalArgumentException("file " + id + " field 'slots." + entry.getKey() + "[" + i + "]': must be a string");
                }
                try {
                    specs.add(EquipmentMatcherSpec.parse(item.getAsString()));
                } catch (IllegalArgumentException e) {
                    throw new IllegalArgumentException("file " + id + " field 'slots." + entry.getKey() + "[" + i + "]': " + e.getMessage());
                }
            }
            slotMatchers.put(slot, specs);
        }

        if (!obj.has("thresholds") || !obj.get("thresholds").isJsonArray()) {
            throw new IllegalArgumentException("file " + id + " field 'thresholds': must be a JSON array of integers");
        }
        JsonArray thArr = obj.getAsJsonArray("thresholds");
        List<Integer> thresholds = new ArrayList<>(thArr.size());
        for (int i = 0; i < thArr.size(); i++) {
            JsonElement el = thArr.get(i);
            if (!el.isJsonPrimitive() || !el.getAsJsonPrimitive().isNumber()) {
                throw new IllegalArgumentException("file " + id + " field 'thresholds[" + i + "]': must be an integer");
            }
            double d = el.getAsDouble();
            int iv = el.getAsInt();
            if (d != iv) {
                throw new IllegalArgumentException("file " + id + " field 'thresholds[" + i + "]': must be an integer");
            }
            thresholds.add(iv);
        }

        List<String> reservedEffects = new ArrayList<>();
        if (obj.has("effects")) {
            if (!obj.get("effects").isJsonArray()) {
                throw new IllegalArgumentException("file " + id + " field 'effects': must be a JSON array when present");
            }
            for (JsonElement el : obj.getAsJsonArray("effects")) {
                reservedEffects.add(el.toString());
            }
        }

        Map<Integer, EquipmentSetEffectSpec.ThresholdEffects> effectsByThreshold = parseEffectsByThreshold(id, obj, thresholds);

        return new EquipmentSetDefinition(id, slotMatchers, thresholds, reservedEffects, effectsByThreshold);
    }

    private static Map<Integer, EquipmentSetEffectSpec.ThresholdEffects> parseEffectsByThreshold(
            String fileId,
            JsonObject root,
            List<Integer> declaredThresholds
    ) {
        if (!root.has("effects_by_threshold")) {
            return Map.of();
        }
        JsonElement raw = root.get("effects_by_threshold");
        if (!raw.isJsonObject()) {
            throw new IllegalArgumentException("file " + fileId + " field 'effects_by_threshold': must be a JSON object");
        }
        JsonObject mapObj = raw.getAsJsonObject();
        Map<Integer, EquipmentSetEffectSpec.ThresholdEffects> result = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : mapObj.entrySet()) {
            String keyStr = entry.getKey();
            int th;
            try {
                th = Integer.parseInt(keyStr);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("file " + fileId + " field 'effects_by_threshold." + keyStr + "': key must be an integer string");
            }
            if (!declaredThresholds.contains(th)) {
                throw new IllegalArgumentException("file " + fileId + " field 'effects_by_threshold." + keyStr + "': threshold not declared in 'thresholds'");
            }
            if (!entry.getValue().isJsonObject()) {
                throw new IllegalArgumentException("file " + fileId + " field 'effects_by_threshold." + keyStr + "': must be a JSON object");
            }
            JsonObject thObj = entry.getValue().getAsJsonObject();
            String prefix = "file " + fileId + " field 'effects_by_threshold." + keyStr;

            List<EquipmentSetEffectSpec.AttributeBonus> attrs = new ArrayList<>();
            if (thObj.has("attributes")) {
                if (!thObj.get("attributes").isJsonArray()) {
                    throw new IllegalArgumentException(prefix + ".attributes': must be a JSON array");
                }
                JsonArray arr = thObj.getAsJsonArray("attributes");
                for (int i = 0; i < arr.size(); i++) {
                    if (!arr.get(i).isJsonObject()) {
                        throw new IllegalArgumentException(prefix + ".attributes[" + i + "]': must be a JSON object");
                    }
                    JsonObject ao = arr.get(i).getAsJsonObject();
                    if (!ao.has("attribute") || !ao.get("attribute").isJsonPrimitive() || !ao.get("attribute").getAsJsonPrimitive().isString()) {
                        throw new IllegalArgumentException(prefix + ".attributes[" + i + "].attribute': must be a resource location string");
                    }
                    ResourceLocation attrId = ResourceLocation.tryParse(ao.get("attribute").getAsString());
                    if (attrId == null) {
                        throw new IllegalArgumentException(prefix + ".attributes[" + i + "].attribute': invalid resource location '" + ao.get("attribute").getAsString() + "'");
                    }
                    if (!ao.has("amount") || !ao.get("amount").isJsonPrimitive() || !ao.get("amount").getAsJsonPrimitive().isNumber()) {
                        throw new IllegalArgumentException(prefix + ".attributes[" + i + "].amount': must be a number");
                    }
                    double amount = ao.get("amount").getAsDouble();
                    String opStr = ao.has("operation") && ao.get("operation").isJsonPrimitive()
                            ? ao.get("operation").getAsString().toLowerCase(Locale.ROOT)
                            : "add_value";
                    AttributeModifier.Operation op = switch (opStr) {
                        case "add_value" -> AttributeModifier.Operation.ADD_VALUE;
                        case "add_multiplied_base" -> AttributeModifier.Operation.ADD_MULTIPLIED_BASE;
                        case "add_multiplied_total" -> AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL;
                        default -> throw new IllegalArgumentException(prefix + ".attributes[" + i + "].operation': invalid operation '" + opStr + "'");
                    };
                    attrs.add(new EquipmentSetEffectSpec.AttributeBonus(attrId, amount, op));
                }
            }

            List<EquipmentSetEffectSpec.MobEffectBonus> effects = new ArrayList<>();
            if (thObj.has("mob_effects")) {
                if (!thObj.get("mob_effects").isJsonArray()) {
                    throw new IllegalArgumentException(prefix + ".mob_effects': must be a JSON array");
                }
                JsonArray arr = thObj.getAsJsonArray("mob_effects");
                for (int i = 0; i < arr.size(); i++) {
                    if (!arr.get(i).isJsonObject()) {
                        throw new IllegalArgumentException(prefix + ".mob_effects[" + i + "]': must be a JSON object");
                    }
                    JsonObject eo = arr.get(i).getAsJsonObject();
                    if (!eo.has("id") || !eo.get("id").isJsonPrimitive() || !eo.get("id").getAsJsonPrimitive().isString()) {
                        throw new IllegalArgumentException(prefix + ".mob_effects[" + i + "].id': must be a resource location string");
                    }
                    ResourceLocation effId = ResourceLocation.tryParse(eo.get("id").getAsString());
                    if (effId == null) {
                        throw new IllegalArgumentException(prefix + ".mob_effects[" + i + "].id': invalid resource location '" + eo.get("id").getAsString() + "'");
                    }
                    int amp = 0;
                    if (eo.has("amplifier")) {
                        if (!eo.get("amplifier").isJsonPrimitive() || !eo.get("amplifier").getAsJsonPrimitive().isNumber()) {
                            throw new IllegalArgumentException(prefix + ".mob_effects[" + i + "].amplifier': must be an integer");
                        }
                        amp = eo.get("amplifier").getAsInt();
                        if (amp < 0) {
                            throw new IllegalArgumentException(prefix + ".mob_effects[" + i + "].amplifier': must be >= 0");
                        }
                    }
                    int dur = EquipmentSetEffectSpec.DEFAULT_EFFECT_DURATION_TICKS;
                    if (eo.has("duration_ticks")) {
                        if (!eo.get("duration_ticks").isJsonPrimitive() || !eo.get("duration_ticks").getAsJsonPrimitive().isNumber()) {
                            throw new IllegalArgumentException(prefix + ".mob_effects[" + i + "].duration_ticks': must be an integer");
                        }
                        dur = eo.get("duration_ticks").getAsInt();
                        if (dur <= 0) {
                            throw new IllegalArgumentException(prefix + ".mob_effects[" + i + "].duration_ticks': must be > 0");
                        }
                    }
                    effects.add(new EquipmentSetEffectSpec.MobEffectBonus(effId, amp, dur));
                }
            }

            EquipmentSetEffectSpec.ThresholdEffects bundle = new EquipmentSetEffectSpec.ThresholdEffects(attrs, effects);
            if (!bundle.isEmpty()) {
                result.put(th, bundle);
            }
        }
        return result;
    }

    /**
     * 批量解析重载条目。
     * <ul>
     *   <li>若 {@code entries} 为空，正常返回 {@link #EMPTY}（空表合法）。</li>
     *   <li>若存在非空条目但全部解析失败且 {@code previousValid} 非空，保留 {@code previousValid} 并把错误附带在返回值中。</li>
     * </ul>
     */
    public static EquipmentSetRegistrySnapshot buildFromEntries(
            Map<String, JsonElement> entries,
            EquipmentSetRegistrySnapshot previousValid
    ) {
        if (entries == null || entries.isEmpty()) {
            return EMPTY;
        }
        Map<String, EquipmentSetDefinition> parsed = new TreeMap<>();
        List<String> errors = new ArrayList<>();
        for (Map.Entry<String, JsonElement> entry : new TreeMap<>(entries).entrySet()) {
            try {
                EquipmentSetDefinition def = parseSingle(entry.getKey(), entry.getValue());
                parsed.put(def.id(), def);
            } catch (IllegalArgumentException e) {
                errors.add(e.getMessage());
            }
        }
        if (parsed.isEmpty() && !errors.isEmpty() && previousValid != null && !previousValid.isEmpty()) {
            return new EquipmentSetRegistrySnapshot(previousValid.definitions, errors);
        }
        return new EquipmentSetRegistrySnapshot(parsed, errors);
    }
}
