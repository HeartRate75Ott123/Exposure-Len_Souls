package com.plumejade.lensouls.config;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.damage.ElementDamage;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

/**
 * 护甲元素防护数据包加载器。
 * <p>
 * 路径: {@code data/lensouls/armor_element_defense/&lt;任意文件名&gt;.json}
 * <p>
 * 格式（单件护甲防护等级 0~9，四槽位穿戴自动求和，不占药水栏）：
 * <pre>
 * {
 *   "minecraft:netherite_chestplate": { "values": { "lensouls:fire": 2 } }
 * }
 * </pre>
 */
public class ArmorElementDefenseLoader extends SimpleJsonResourceReloadListener {

    private static final Gson GSON = new Gson();
    public static final int MAX_PIECE_LEVEL = 9;
    /** 可选 NBT 覆盖键（供演练护甲/特殊词条使用） */
    public static final String NBT_ARMOR_DEFENSE = "lensouls:armor_defense";

    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    private static Map<ResourceLocation, Map<ElementDamage, Integer>> defenseMap = new HashMap<>();

    public ArmorElementDefenseLoader() {
        super(GSON, "armor_element_defense");
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> entries, ResourceManager manager, ProfilerFiller profiler) {
        Map<ResourceLocation, Map<ElementDamage, Integer>> newMap = new HashMap<>();

        for (Map.Entry<ResourceLocation, JsonElement> entry : entries.entrySet()) {
            JsonElement json = entry.getValue();
            if (!json.isJsonObject()) continue;

            JsonObject root = json.getAsJsonObject();
            for (String itemKey : root.keySet()) {
                ResourceLocation itemId;
                try {
                    itemId = ResourceLocation.parse(itemKey);
                } catch (Exception e) {
                    LenSouls.LOGGER.warn("[ArmorElementDefense] 无效物品 ID '{}' (文件: {}): {}",
                            itemKey, entry.getKey(), e.getMessage());
                    continue;
                }

                JsonElement valElem = root.get(itemKey);
                if (!(valElem instanceof JsonObject valObj) || !valObj.has("values")) continue;

                JsonObject values = valObj.getAsJsonObject("values");
                Map<ElementDamage, Integer> elementLevels = new EnumMap<>(ElementDamage.class);

                for (String key : values.keySet()) {
                    ElementDamage element = ElementDamage.byName(key.replace("lensouls:", ""));
                    if (element == null || element == ElementDamage.PROJECTILE) continue;
                    int level = Math.max(0, Math.min(MAX_PIECE_LEVEL, values.get(key).getAsInt()));
                    if (level > 0) {
                        elementLevels.put(element, level);
                    }
                }

                if (!elementLevels.isEmpty()) {
                    newMap.merge(itemId, elementLevels, (a, b) -> {
                        Map<ElementDamage, Integer> m = new HashMap<>(a);
                        m.putAll(b);
                        return m;
                    });
                }
            }
        }

        defenseMap = newMap;
        LenSouls.LOGGER.info("[ArmorElementDefense] Loaded {} armor entries", defenseMap.size());
    }

    /** 读取单件物品的元素防护等级（取数据包配置与 NBT {@code lensouls:armor_defense} 较大值）。 */
    public static int getPieceLevel(ItemStack stack, ElementDamage element) {
        if (stack == null || stack.isEmpty() || element == null || element == ElementDamage.PROJECTILE) return 0;
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        Map<ElementDamage, Integer> map = defenseMap.get(id);
        int base = map == null ? 0 : map.getOrDefault(element, 0);

        CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
        if (cd != null && cd.contains(NBT_ARMOR_DEFENSE)) {
            CompoundTag nbt = cd.getUnsafe();
            if (nbt.contains(NBT_ARMOR_DEFENSE, Tag.TAG_COMPOUND)) {
                int override = Math.min(MAX_PIECE_LEVEL,
                        Math.max(0, nbt.getCompound(NBT_ARMOR_DEFENSE).getInt(element.getSerializedName())));
                base = Math.max(base, override);
            }
        }
        return base;
    }

    /** 读取单件物品的全部元素防护等级（供 tooltip 使用）。 */
    public static Map<ElementDamage, Integer> getPieceLevels(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return Map.of();
        Map<ElementDamage, Integer> out = null;
        for (ElementDamage el : ElementDamage.ALL) {
            if (el == ElementDamage.PROJECTILE) continue;
            int lvl = getPieceLevel(stack, el);
            if (lvl > 0) {
                if (out == null) out = new EnumMap<>(ElementDamage.class);
                out.put(el, lvl);
            }
        }
        return out == null ? Map.of() : out;
    }

    /** 聚合实体头/胸/腿/脚四件穿戴护甲的指定元素防护总等级。 */
    public static int getTotalEquippedLevel(LivingEntity entity, ElementDamage element) {
        if (entity == null || element == null || element == ElementDamage.PROJECTILE) return 0;
        int total = 0;
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            ItemStack piece = entity.getItemBySlot(slot);
            if (!piece.isEmpty()) {
                total += getPieceLevel(piece, element);
            }
        }
        return total;
    }

    public static Map<ResourceLocation, Map<ElementDamage, Integer>> allMappings() {
        return defenseMap;
    }

    public static void setClientCache(Map<ResourceLocation, Map<ElementDamage, Integer>> cache) {
        defenseMap = new HashMap<>(cache);
    }

    public static void clear() {
        defenseMap.clear();
    }
}
