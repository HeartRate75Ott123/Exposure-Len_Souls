package com.plumejade.lensouls.combat;

import com.plumejade.lensouls.config.ItemElementActivityLoader;
import com.plumejade.lensouls.damage.ElementDamage;
import com.plumejade.lensouls.item.DimensionalGunItem;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemAttributeModifiers;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 季沧癸「元素融合」底层服务（阶段 D 底座，遵循议题 8.1 规则）：
 * <ul>
 *   <li>基底与副武器必须同系别（TaCZ 机兵 vs 非 TaCZ 浪人）、同伤害类型（近战 / 弓箭 / 枪械）；</li>
 *   <li>同元素采用取高值规则，每把基底武器最多融合 {@value #MAX_FUSIONS} 次；</li>
 *   <li>必须带来新增元素或已有元素等级提升，否则拒绝；</li>
 *   <li>融合后<b>不销毁副武器</b>，而是打上 {@code lensouls:element_drained} 抽干为无元素白板。</li>
 * </ul>
 */
public final class ElementFusionHelper {

    public static final int MAX_FUSIONS = 3;

    private static volatile boolean ironGunResolved = false;
    private static volatile Class<?> ironGunClass = null;

    public enum Lineage {
        MECHA, RONIN
    }

    public enum WeaponKind {
        MELEE, BOW, GUN, NONE
    }

    public record CheckResult(boolean ok, String reasonKey) {
        public static final CheckResult OK = new CheckResult(true, "");
    }

    private ElementFusionHelper() {}

    public static boolean isIronGun(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (!ironGunResolved) {
            synchronized (ElementFusionHelper.class) {
                if (!ironGunResolved) {
                    try {
                        ironGunClass = Class.forName("io.redspace.irons_artifice.item.GunItem");
                    } catch (Throwable ignored) {
                        ironGunClass = null;
                    }
                    ironGunResolved = true;
                }
            }
        }
        Class<?> cls = ironGunClass;
        return cls != null && cls.isInstance(stack.getItem());
    }

    public static Lineage lineageOf(ItemStack stack) {
        return ItemElementActivityLoader.resolveGunId(stack) != null ? Lineage.MECHA : Lineage.RONIN;
    }

    public static WeaponKind weaponKindOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return WeaponKind.NONE;
        if (ItemElementActivityLoader.resolveGunId(stack) != null
                || stack.getItem() instanceof DimensionalGunItem
                || isIronGun(stack)) {
            return WeaponKind.GUN;
        }
        Item item = stack.getItem();
        if (item instanceof BowItem || item instanceof CrossbowItem) {
            return WeaponKind.BOW;
        }
        if (item instanceof SwordItem || item instanceof AxeItem || item instanceof TridentItem
                || item instanceof MaceItem || item instanceof TieredItem
                || item instanceof com.plumejade.lensouls.combat.xuyushi.XuYuShiItem) {
            return WeaponKind.MELEE;
        }
        ItemAttributeModifiers mods = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        for (ItemAttributeModifiers.Entry entry : mods.modifiers()) {
            if (entry.attribute().is(Attributes.ATTACK_DAMAGE) && entry.modifier().amount() > 0.0) {
                return WeaponKind.MELEE;
            }
        }
        return WeaponKind.NONE;
    }

    public static Map<ElementDamage, Integer> previewMergedLevels(ItemStack base, ItemStack donor) {
        Map<ElementDamage, Integer> merged = new LinkedHashMap<>();
        for (ElementDamage elem : ElementDamage.values()) {
            if (elem == ElementDamage.PROJECTILE) continue;
            int b = (base == null || base.isEmpty()) ? 0 : ItemElementActivityLoader.getLevel(base, elem);
            int d = (donor == null || donor.isEmpty() || ItemElementActivityLoader.isElementDrained(donor))
                    ? 0 : ItemElementActivityLoader.getLevel(donor, elem);
            int m = Math.min(ItemElementActivityLoader.MAX_LEVEL, Math.max(b, d));
            if (m > 0) merged.put(elem, m);
        }
        return merged;
    }

    public static CheckResult canFuse(ItemStack base, ItemStack donor) {
        if (base == null || base.isEmpty() || donor == null || donor.isEmpty()) {
            return new CheckResult(false, "message.lensouls.fusion.invalid_stack");
        }
        if (ItemElementActivityLoader.getFusionCount(base) >= MAX_FUSIONS) {
            return new CheckResult(false, "message.lensouls.fusion.max_reached");
        }
        if (ItemElementActivityLoader.isElementDrained(donor)) {
            return new CheckResult(false, "message.lensouls.fusion.donor_empty");
        }
        WeaponKind baseKind = weaponKindOf(base);
        WeaponKind donorKind = weaponKindOf(donor);
        if (baseKind == WeaponKind.NONE || baseKind != donorKind) {
            return new CheckResult(false, "message.lensouls.fusion.kind_mismatch");
        }
        if (lineageOf(base) != lineageOf(donor)) {
            return new CheckResult(false, "message.lensouls.fusion.lineage_mismatch");
        }

        Map<ElementDamage, Integer> donorLevels = ItemElementActivityLoader.getLevels(donor);
        if (donorLevels.isEmpty()) {
            return new CheckResult(false, "message.lensouls.fusion.donor_empty");
        }
        boolean improves = false;
        for (var e : donorLevels.entrySet()) {
            int cur = ItemElementActivityLoader.getLevel(base, e.getKey());
            if (e.getValue() > cur) {
                improves = true;
                break;
            }
        }
        return improves ? CheckResult.OK : new CheckResult(false, "message.lensouls.fusion.no_upgrade");
    }

    /** 执行融合：将副武器更高元素写入基底，副武器保留并抽干为白板。 */
    public static boolean performFuse(ItemStack base, ItemStack donor) {
        if (!canFuse(base, donor).ok()) return false;

        Map<ElementDamage, Integer> donorLevels = ItemElementActivityLoader.getLevels(donor);
        CompoundTag baseNbt = base.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        CompoundTag fused = baseNbt.getCompound(ItemElementActivityLoader.NBT_FUSED_ELEMENTS).copy();

        for (var e : donorLevels.entrySet()) {
            String key = e.getKey().getSerializedName();
            int cur = ItemElementActivityLoader.getLevel(base, e.getKey());
            if (e.getValue() > cur) {
                fused.putInt(key, Math.min(ItemElementActivityLoader.MAX_LEVEL, e.getValue()));
            }
        }
        baseNbt.put(ItemElementActivityLoader.NBT_FUSED_ELEMENTS, fused);
        baseNbt.putInt(ItemElementActivityLoader.NBT_FUSION_COUNT, ItemElementActivityLoader.getFusionCount(base) + 1);
        baseNbt.remove(ItemElementActivityLoader.NBT_ELEMENT_DRAINED);
        base.set(DataComponents.CUSTOM_DATA, CustomData.of(baseNbt));

        // 抽干副武器为无元素白板（保留物品本身）
        CompoundTag donorNbt = donor.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        donorNbt.remove(ItemElementActivityLoader.NBT_FUSED_ELEMENTS);
        donorNbt.putBoolean(ItemElementActivityLoader.NBT_ELEMENT_DRAINED, true);
        donor.set(DataComponents.CUSTOM_DATA, CustomData.of(donorNbt));
        return true;
    }
}
