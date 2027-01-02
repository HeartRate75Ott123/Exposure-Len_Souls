package com.plumejade.lensouls.combat.xuyushi;

import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 「虚与实」原生载体数据包读写工具。
 * <p>
 * 绝不套壳：切出红/蓝槽武器时，玩家手持的就是原生武器 {@link ItemStack}，
 * 整个「虚与实」容器数据打包保存在其 {@code DataComponents.CUSTOM_DATA["lensouls:xuyushi"]} 中，
 * 天然兼容 TaCZ / BetterCombat / 莱特兰弓，丢弃/入箱/死亡掉落均防丢防复制。
 */
public final class XuYuShiData {

    public static final String ROOT_TAG = "lensouls:xuyushi";
    public static final String KEY_ACTIVE = "active_slot";
    public static final String KEY_BLUE_BODY = "blue_body";
    public static final String KEY_ID = "container_id";
    public static final String KEY_BODY = "body_stack";
    public static final String KEY_RED = "red_stack";
    public static final String KEY_BLUE = "blue_stack";

    public static final String SLOT_BODY = "body";
    public static final String SLOT_RED = "red";
    public static final String SLOT_BLUE = "blue";

    private XuYuShiData() {}

    public static boolean hasBundle(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (stack.getItem() instanceof XuYuShiItem) return true;
        CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
        return cd != null && cd.contains(ROOT_TAG);
    }

    /**
     * 判断手持物品是否需要由「虚与实」接管 Q 键并防 Q 丢弃：
     * <ul>
     *   <li>普通物品（无虚与实数据包）：{@code false}（正常 Q 丢弃）；</li>
     *   <li>切出的红/蓝槽原生武器（非本体但携带数据包）：{@code true}（永久占 Q 切刀且禁 Q 丢弃）；</li>
     *   <li>虚与实本体：仅当已装配红槽或蓝槽武器时返回 {@code true}，空本体放行 Q 丢弃。</li>
     * </ul>
     */
    public static boolean isQProtected(ItemStack stack, @org.jetbrains.annotations.Nullable RegistryAccess access) {
        if (!hasBundle(stack)) return false;
        if (!(stack.getItem() instanceof XuYuShiItem)) return true;
        CompoundTag root = readRoot(stack);
        if (root == null) return false;
        if (access != null) {
            return !loadSlot(root, KEY_RED, access).isEmpty() || !loadSlot(root, KEY_BLUE, access).isEmpty();
        }
        return root.contains(KEY_RED, Tag.TAG_COMPOUND) || root.contains(KEY_BLUE, Tag.TAG_COMPOUND);
    }

    public static boolean isBodyActive(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (!(stack.getItem() instanceof XuYuShiItem)) return false;
        String slot = getActiveSlot(stack);
        return SLOT_BODY.equals(slot);
    }

    public static String getActiveSlot(ItemStack stack) {
        CompoundTag root = readRoot(stack);
        if (root == null || !root.contains(KEY_ACTIVE, Tag.TAG_STRING)) {
            return stack != null && stack.getItem() instanceof XuYuShiItem ? SLOT_BODY : "";
        }
        String s = root.getString(KEY_ACTIVE);
        return s.isBlank() ? SLOT_BODY : s;
    }

    public static CompoundTag readOrInitRoot(ItemStack stack) {
        CompoundTag existing = readRoot(stack);
        if (existing != null) return existing.copy();
        CompoundTag created = new CompoundTag();
        created.putString(KEY_ACTIVE, SLOT_BODY);
        created.putString(KEY_ID, UUID.randomUUID().toString());
        return created;
    }

    public static CompoundTag readRoot(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
        if (cd == null || !cd.contains(ROOT_TAG)) return null;
        CompoundTag nbt = cd.getUnsafe();
        return nbt.contains(ROOT_TAG, Tag.TAG_COMPOUND) ? nbt.getCompound(ROOT_TAG) : null;
    }

    public static void writeRoot(ItemStack stack, CompoundTag root) {
        if (stack == null || stack.isEmpty()) return;
        CompoundTag outer = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        outer.put(ROOT_TAG, root);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(outer));
    }

    public static void stripRoot(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return;
        CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
        if (cd == null || !cd.contains(ROOT_TAG)) return;
        CompoundTag outer = cd.copyTag();
        outer.remove(ROOT_TAG);
        if (outer.isEmpty()) stack.remove(DataComponents.CUSTOM_DATA);
        else stack.set(DataComponents.CUSTOM_DATA, CustomData.of(outer));
    }

    public static ItemStack loadSlot(CompoundTag root, String key, RegistryAccess access) {
        if (root == null || access == null || !root.contains(key, Tag.TAG_COMPOUND)) return ItemStack.EMPTY;
        return ItemStack.parseOptional(access, root.getCompound(key));
    }

    public static void saveSlot(CompoundTag root, String key, ItemStack stack, RegistryAccess access) {
        if (root == null || access == null) return;
        if (stack == null || stack.isEmpty()) {
            root.remove(key);
            return;
        }
        ItemStack clean = stack.copy();
        stripRoot(clean);
        root.put(key, clean.save(access, new CompoundTag()));
    }

    public static ItemStack getDisplaySlotStack(ItemStack holder, String targetSlot, RegistryAccess access) {
        if (holder == null || holder.isEmpty() || access == null) return ItemStack.EMPTY;
        String active = getActiveSlot(holder);
        if (targetSlot.equals(active)) {
            ItemStack copy = holder.copy();
            stripRoot(copy);
            return copy;
        }
        CompoundTag root = readRoot(holder);
        return loadSlot(root, keyFor(targetSlot), access);
    }

    public static String keyFor(String slot) {
        return switch (slot) {
            case SLOT_RED -> KEY_RED;
            case SLOT_BLUE -> KEY_BLUE;
            default -> KEY_BODY;
        };
    }

    /** 防碎裂安全弹出：当携带「虚与实」数据的原生武器碎裂时，弹出其余打包物品。 */
    public static List<ItemStack> extractOthersOnBreak(ItemStack broken, RegistryAccess access) {
        List<ItemStack> out = new ArrayList<>();
        CompoundTag root = readRoot(broken);
        if (root == null || access == null) return out;
        String active = root.getString(KEY_ACTIVE);
        for (String slot : List.of(SLOT_BODY, SLOT_RED, SLOT_BLUE)) {
            if (slot.equals(active)) continue;
            ItemStack saved = loadSlot(root, keyFor(slot), access);
            if (!saved.isEmpty()) {
                stripRoot(saved);
                out.add(saved);
            }
        }
        return out;
    }

    /** 铁砧/改造保数据：将源物品上的 {@code lensouls:xuyushi} 原样抄写到结果物品。 */
    public static void preserveBundle(ItemStack src, ItemStack out) {
        if (src == null || out == null || src.isEmpty() || out.isEmpty()) return;
        CompoundTag root = readRoot(src);
        if (root != null) {
            writeRoot(out, root.copy());
        }
    }
}
