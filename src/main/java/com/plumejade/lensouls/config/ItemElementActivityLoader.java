package com.plumejade.lensouls.config;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.damage.ElementDamage;
import com.plumejade.lensouls.equipset.EquipmentSnapshotAdapter;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import javax.annotation.Nullable;
import java.lang.reflect.Method;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

/**
 * 物品元素活性数据包加载器（支持常规物品 ID、TaCZ 真实 {@code gun:<ns>:<path>} 以及季沧癸元素融合 NBT）。
 * <p>
 * 路径: {@code data/lensouls/item_element_activity/&lt;任意文件名&gt;.json}
 */
public class ItemElementActivityLoader extends SimpleJsonResourceReloadListener {

    private static final Gson GSON = new Gson();
    /** 等级上限（数据包允许 0~9） */
    public static final int MAX_LEVEL = 9;
    /** 物品 NBT：已融合元素映射（键为 fire/water/earth/ender，值为整数等级） */
    public static final String NBT_FUSED_ELEMENTS = "lensouls:fused_elements";
    /** 物品 NBT：已执行融合次数（上限 3） */
    public static final String NBT_FUSION_COUNT = "lensouls:fusion_count";
    /** 物品 NBT：元素已被抽干为白板（融合副武器保留为无元素白板） */
    public static final String NBT_ELEMENT_DRAINED = "lensouls:element_drained";

    private static final String GUN_PREFIX = "gun:";

    /** itemId → element → level */
    private static Map<ResourceLocation, Map<ElementDamage, Integer>> activityMap = new HashMap<>();
    /** gunId → element → level（TaCZ 真实枪械 ID） */
    private static Map<ResourceLocation, Map<ElementDamage, Integer>> gunActivityMap = new HashMap<>();

    // 反射兜底：com.tacz.guns.api.item.IGun#getGunId(ItemStack)
    private static volatile boolean iGunChecked = false;
    private static Class<?> iGunClass = null;
    private static Method iGunGetGunId = null;

    public ItemElementActivityLoader() {
        super(GSON, "item_element_activity");
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> entries, ResourceManager manager, ProfilerFiller profiler) {
        Map<ResourceLocation, Map<ElementDamage, Integer>> newItemMap = new HashMap<>();
        Map<ResourceLocation, Map<ElementDamage, Integer>> newGunMap = new HashMap<>();

        for (Map.Entry<ResourceLocation, JsonElement> entry : entries.entrySet()) {
            JsonElement json = entry.getValue();
            if (!json.isJsonObject()) continue;

            JsonObject root = json.getAsJsonObject();
            for (String rawKey : root.keySet()) {
                boolean isGun = rawKey.startsWith(GUN_PREFIX);
                String idStr = isGun ? rawKey.substring(GUN_PREFIX.length()) : rawKey;
                ResourceLocation parsedId;
                try {
                    parsedId = ResourceLocation.parse(idStr);
                } catch (Exception e) {
                    LenSouls.LOGGER.warn("[ItemElementActivity] 无效 ID '{}' (文件: {}): {}", rawKey, entry.getKey(), e.getMessage());
                    continue;
                }

                JsonElement valElem = root.get(rawKey);
                if (!(valElem instanceof JsonObject valObj) || !valObj.has("values")) continue;

                JsonObject values = valObj.getAsJsonObject("values");
                Map<ElementDamage, Integer> elementLevels = new EnumMap<>(ElementDamage.class);

                for (String key : values.keySet()) {
                    ElementDamage element = ElementDamage.byName(key.replace("lensouls:", ""));
                    if (element == null) continue;
                    int level = values.get(key).getAsInt();
                    if (level > MAX_LEVEL) {
                        LenSouls.LOGGER.warn("[ItemElementActivity] 等级 {} 超过上限 9 (ID: {}, 元素: {}), 钳位为 9",
                                level, rawKey, element.getSerializedName());
                        level = MAX_LEVEL;
                    }
                    if (level >= 0) {
                        elementLevels.put(element, level);
                    }
                }

                if (!elementLevels.isEmpty()) {
                    Map<ResourceLocation, Map<ElementDamage, Integer>> targetMap = isGun ? newGunMap : newItemMap;
                    targetMap.merge(parsedId, elementLevels, (a, b) -> {
                        Map<ElementDamage, Integer> m = new HashMap<>(a);
                        m.putAll(b);
                        return m;
                    });
                }
            }
        }

        activityMap = newItemMap;
        gunActivityMap = newGunMap;
        LenSouls.LOGGER.info("[ItemElementActivity] Loaded {} item entries, {} TaCZ gun entries",
                activityMap.size(), gunActivityMap.size());
    }

    /** 解析 TaCZ 真实 GunId（优先 CustomData.GunId，缺失时反射兜底 IGun.getGunId）。 */
    @Nullable
    public static ResourceLocation resolveGunId(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        String rawGunId = EquipmentSnapshotAdapter.resolveStack(stack).gunId();
        if (rawGunId != null && !rawGunId.isBlank()) {
            ResourceLocation parsed = ResourceLocation.tryParse(rawGunId);
            if (parsed != null) return parsed;
        }
        if (!iGunChecked) {
            synchronized (ItemElementActivityLoader.class) {
                if (!iGunChecked) {
                    try {
                        iGunClass = Class.forName("com.tacz.guns.api.item.IGun");
                        iGunGetGunId = iGunClass.getMethod("getGunId", ItemStack.class);
                    } catch (Throwable ignored) {
                        iGunClass = null;
                        iGunGetGunId = null;
                    }
                    iGunChecked = true;
                }
            }
        }
        if (iGunClass != null && iGunGetGunId != null && iGunClass.isInstance(stack.getItem())) {
            try {
                Object res = iGunGetGunId.invoke(stack.getItem(), stack);
                if (res instanceof ResourceLocation rl) return rl;
                if (res instanceof String s && !s.isBlank()) return ResourceLocation.tryParse(s);
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    /** 物品是否已被季沧癸元素融合抽干为无元素白板。 */
    public static boolean isElementDrained(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
        return cd != null && cd.contains(NBT_ELEMENT_DRAINED) && cd.getUnsafe().getBoolean(NBT_ELEMENT_DRAINED);
    }

    /** 物品已执行的融合次数（0..3）。 */
    public static int getFusionCount(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0;
        CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
        if (cd == null || !cd.contains(NBT_FUSION_COUNT)) return 0;
        return Math.max(0, cd.getUnsafe().getInt(NBT_FUSION_COUNT));
    }

    /** 获取某物品 ID 对某元素的活性等级（0=无配置）。 */
    public static int getLevel(ResourceLocation itemId, ElementDamage element) {
        if (itemId == null || element == null) return 0;
        Map<ElementDamage, Integer> levels = activityMap.get(itemId);
        if (levels == null) return 0;
        return levels.getOrDefault(element, 0);
    }

    /**
     * 获取某物品堆对某元素的最终活性等级：
     * 若被融合抽干为白板则直接返回 0；否则取 max(数据包基础[TaCZ gunId 优先于 itemId], NBT 融合等级)。
     */
    public static int getLevel(ItemStack stack, ElementDamage element) {
        if (stack == null || stack.isEmpty() || element == null) return 0;
        if (isElementDrained(stack)) return 0;

        int base = 0;
        ResourceLocation gunId = resolveGunId(stack);
        if (gunId != null) {
            Map<ElementDamage, Integer> gunLevels = gunActivityMap.get(gunId);
            if (gunLevels != null) base = gunLevels.getOrDefault(element, 0);
        }
        if (base <= 0) {
            ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
            base = getLevel(itemId, element);
        }

        CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
        if (cd != null && cd.contains(NBT_FUSED_ELEMENTS)) {
            CompoundTag nbt = cd.getUnsafe();
            if (nbt.contains(NBT_FUSED_ELEMENTS, Tag.TAG_COMPOUND)) {
                CompoundTag fused = nbt.getCompound(NBT_FUSED_ELEMENTS);
                int fusedLvl = Math.min(MAX_LEVEL, Math.max(0, fused.getInt(element.getSerializedName())));
                base = Math.max(base, fusedLvl);
            }
        }
        return base;
    }

    /** 获取某物品 ID 对某元素的活性倍率（0=无加成返回 0）。 */
    public static float getActivity(ResourceLocation itemId, ElementDamage element) {
        int level = getLevel(itemId, element);
        return level > 0 ? ElementDamage.getActivityByLevel(level) : 0;
    }

    /** 获取物品堆对应的活性倍率（支持 TaCZ GunId 与元素融合）。 */
    public static float getActivity(ItemStack stack, ElementDamage element) {
        int level = getLevel(stack, element);
        return level > 0 ? ElementDamage.getActivityByLevel(level) : 0;
    }

    /** 获取物品 ID 的所有元素等级映射（可能为 null）。 */
    public static Map<ElementDamage, Integer> getLevels(ResourceLocation itemId) {
        return activityMap.get(itemId);
    }

    /** 获取物品堆的合并元素等级映射（空则为空 Map；已抽干则为空 Map）。 */
    public static Map<ElementDamage, Integer> getLevels(ItemStack stack) {
        if (stack == null || stack.isEmpty() || isElementDrained(stack)) return Map.of();
        Map<ElementDamage, Integer> merged = null;
        for (ElementDamage el : ElementDamage.ALL) {
            if (el == ElementDamage.PROJECTILE) continue;
            int lvl = getLevel(stack, el);
            if (lvl > 0) {
                if (merged == null) merged = new EnumMap<>(ElementDamage.class);
                merged.put(el, lvl);
            }
        }
        return merged == null ? Map.of() : merged;
    }

    public static void clear() {
        activityMap.clear();
        gunActivityMap.clear();
    }

    /** 客户端接收数据包同步后的缓存填充。 */
    public static void setClientCache(Map<ResourceLocation, Map<ElementDamage, Integer>> cache) {
        activityMap = new HashMap<>(cache);
    }

    /** 客户端接收 TaCZ gunId 活性缓存同步。 */
    public static void setClientGunCache(Map<ResourceLocation, Map<ElementDamage, Integer>> cache) {
        gunActivityMap = new HashMap<>(cache);
    }

    /** 全量物品映射（服务端数据包同步用）。 */
    public static Map<ResourceLocation, Map<ElementDamage, Integer>> allMappings() {
        return activityMap;
    }

    /** 全量 TaCZ gunId 映射（服务端数据包同步用）。 */
    public static Map<ResourceLocation, Map<ElementDamage, Integer>> allGunMappings() {
        return gunActivityMap;
    }
}
