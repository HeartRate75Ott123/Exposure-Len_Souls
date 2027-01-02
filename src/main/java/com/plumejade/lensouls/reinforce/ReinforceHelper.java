package com.plumejade.lensouls.reinforce;

import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.combat.ElementFusionHelper;
import com.plumejade.lensouls.component.ModDataComponents;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 强化系统的公共实现：已强化列表组件读写、属性修饰符写入、可强化判定。
 * <p>
 * 两条强化路径共用本类：
 * <ul>
 *     <li>GUI 快捷强化（{@code ReinforceMenu} → C2S → 服务端 {@link #apply}）</li>
 *     <li>工作台合成（{@code ReinforceRecipe.assemble}）</li>
 * </ul>
 */
public final class ReinforceHelper {

    // ── Iron's Arms 'n Artifice 枪械强化聚合修饰符 ID（零编译期硬依赖，运行时动态查注册表） ──
    public static final ResourceLocation IRON_GUN_DAMAGE_ID =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "reinforced/iron_gun_damage");
    public static final ResourceLocation IRON_GUN_RELOAD_ID =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "reinforced/iron_gun_reload");
    public static final ResourceLocation IRON_GUN_FIRE_RATE_ID =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "reinforced/iron_gun_fire_rate");
    public static final ResourceLocation IRON_GUN_RECOIL_ID =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "reinforced/iron_gun_recoil");
    public static final ResourceLocation IRON_GUN_SPREAD_ID =
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "reinforced/iron_gun_spread");

    public static final double IRON_GUN_RELOAD_CAP = 0.60;
    public static final double IRON_GUN_FIRE_RATE_CAP = 0.50;
    public static final double IRON_GUN_RECOIL_CAP = 0.50;
    public static final double IRON_GUN_SPREAD_CAP = 0.50;

    private static final ResourceLocation ATTR_IRON_DAMAGE =
            ResourceLocation.fromNamespaceAndPath("irons_artifice", "damage");
    private static final ResourceLocation ATTR_IRON_RELOAD =
            ResourceLocation.fromNamespaceAndPath("irons_artifice", "reload_speed_multiplier");
    private static final ResourceLocation ATTR_IRON_FIRE_RATE =
            ResourceLocation.fromNamespaceAndPath("irons_artifice", "fire_rate");
    private static final ResourceLocation ATTR_IRON_RECOIL =
            ResourceLocation.fromNamespaceAndPath("irons_artifice", "camera_recoil_multiplier");
    private static final ResourceLocation ATTR_IRON_SPREAD =
            ResourceLocation.fromNamespaceAndPath("irons_artifice", "spread");

    private ReinforceHelper() {
    }

    public static boolean isIronGunReinforceModifier(ResourceLocation id) {
        return IRON_GUN_DAMAGE_ID.equals(id)
                || IRON_GUN_RELOAD_ID.equals(id)
                || IRON_GUN_FIRE_RATE_ID.equals(id)
                || IRON_GUN_RECOIL_ID.equals(id)
                || IRON_GUN_SPREAD_ID.equals(id);
    }

    public static boolean isIronGunHandlingAtCap(ResourceLocation id, double amount) {
        if (IRON_GUN_RELOAD_ID.equals(id)) return amount >= IRON_GUN_RELOAD_CAP - 1e-4;
        if (IRON_GUN_FIRE_RATE_ID.equals(id)) return amount >= IRON_GUN_FIRE_RATE_CAP - 1e-4;
        if (IRON_GUN_RECOIL_ID.equals(id)) return amount <= -IRON_GUN_RECOIL_CAP + 1e-4;
        if (IRON_GUN_SPREAD_ID.equals(id)) return amount <= -IRON_GUN_SPREAD_CAP + 1e-4;
        return false;
    }

    private static double round4(double v) {
        return Math.round(v * 10000.0) / 10000.0;
    }

    private static void addIfPresent(ItemAttributeModifiers.Builder builder,
                                     Optional<Holder.Reference<Attribute>> holderOpt,
                                     ResourceLocation id, double amount) {
        if (amount == 0.0 || holderOpt.isEmpty()) return;
        builder.add(holderOpt.get(),
                new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
                EquipmentSlotGroup.MAINHAND);
    }

    /**
     * 材料 → 属性修饰符 ID（{@code lensouls:reinforced/<ns>_<path>}）。
     * 同一材料对同一物品只会写入一条，重复施加由已强化列表拦截。
     */
    public static ResourceLocation modifierId(ResourceLocation materialId) {
        return ResourceLocation.fromNamespaceAndPath(LenSouls.MODID,
                "reinforced/" + materialId.getNamespace() + "_" + materialId.getPath());
    }

    /** 已强化材料 ID 列表（组件缺失 → 空列表）。 */
    public static List<String> getUsedMaterialIds(ItemStack stack) {
        List<String> used = stack.get(ModDataComponents.REINFORCED.get());
        return used == null ? List.of() : used;
    }

    /** 该物品是否已被该材料强化过。 */
    public static boolean isUsed(ItemStack stack, ResourceLocation materialId) {
        return getUsedMaterialIds(stack).contains(materialId.toString());
    }

    /** 该物品是否已被强化过任意材料。 */
    public static boolean isReinforced(ItemStack stack) {
        return !getUsedMaterialIds(stack).isEmpty();
    }

    /** 已强化的材料数量。 */
    public static int usedCount(ItemStack stack) {
        return getUsedMaterialIds(stack).size();
    }

    /** 是否可以作为被强化目标（非空、不在黑名单）。 */
    public static boolean canBeTarget(ItemStack stack) {
        return !stack.isEmpty() && !ReinforceDataLoader.isBlacklisted(stack);
    }

    /** 材料是否可用于该物品（目标合法 + 材料已配置 + 同一材料未用过）。 */
    public static boolean canApply(ItemStack stack, ResourceLocation materialId) {
        return canBeTarget(stack)
                && ReinforceDataLoader.isMaterial(materialId)
                && !isUsed(stack, materialId);
    }

    /**
     * 施加一次强化：写入属性修饰符并记录材料 ID。
     *
     * @return 成功返回 true；目标非法 / 材料未配置 / 已强化过返回 false（不做任何修改）
     */
    public static boolean apply(ItemStack stack, ResourceLocation materialId) {
        if (!canApply(stack, materialId)) return false;
        ReinforceMaterial material = ReinforceDataLoader.getMaterial(materialId);
        if (material == null) return false;
        addModifiers(stack, material);
        List<String> used = new ArrayList<>(getUsedMaterialIds(stack));
        used.add(materialId.toString());
        stack.set(ModDataComponents.REINFORCED.get(), List.copyOf(used));
        return true;
    }

    /** 汇总已强化材料对主手 {@link Attributes#ATTACK_DAMAGE} 的 ADD_VALUE 总点数（兼容历史存档）。 */
    public static double totalReinforceAttackPoints(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0.0;
        List<String> used = getUsedMaterialIds(stack);
        if (used.isEmpty()) return 0.0;
        double sum = 0.0;
        for (String idStr : used) {
            ResourceLocation id = ResourceLocation.tryParse(idStr);
            if (id == null) continue;
            ReinforceMaterial mat = ReinforceDataLoader.getMaterial(id);
            if (mat == null) continue;
            for (ReinforceModifier mod : mat.modifiers()) {
                if (mod.attribute().is(Attributes.ATTACK_DAMAGE)
                        && mod.operation() == AttributeModifier.Operation.ADD_VALUE) {
                    sum += mod.amount();
                }
            }
        }
        return sum;
    }

    /**
     * 把材料的修饰符写入 {@code ATTRIBUTE_MODIFIERS} 组件。
     * <p>
     * 以「物品自带的默认修饰符」为基准（组件缺失时用 {@code Item.getDefaultAttributeModifiers()}），
     * 逐条复制后追加，避免丢失原版/模组物品自身的属性条目。
     */
    public static void addModifiers(ItemStack stack, ReinforceMaterial material) {
        if (material.modifiers().isEmpty()) return;
        // TaCZ 枪械强化由 WeaponBalanceHandler / DualDefenseHandler 按 ModDataComponents.REINFORCED 动态结算，
        // 不写入无意义的近战 ATTACK_DAMAGE 修饰符，避免 tooltip 出现误导行。
        if (com.plumejade.lensouls.config.ItemElementActivityLoader.resolveGunId(stack) != null) {
            return;
        }
        ItemAttributeModifiers existing = stack.get(DataComponents.ATTRIBUTE_MODIFIERS);
        ItemAttributeModifiers base = existing != null
                ? existing
                : stack.getItem().getDefaultAttributeModifiers();

        Optional<Holder.Reference<Attribute>> ironDmgOpt = ElementFusionHelper.isIronGun(stack)
                ? BuiltInRegistries.ATTRIBUTE.getHolder(ATTR_IRON_DAMAGE)
                : Optional.empty();

        if (ironDmgOpt.isPresent()) {
            double prevDmg = 0.0, prevReload = 0.0, prevFireRate = 0.0, prevRecoil = 0.0, prevSpread = 0.0;
            ItemAttributeModifiers.Builder builder = ItemAttributeModifiers.builder();
            for (ItemAttributeModifiers.Entry entry : base.modifiers()) {
                ResourceLocation mid = entry.modifier().id();
                if (IRON_GUN_DAMAGE_ID.equals(mid)) prevDmg = entry.modifier().amount();
                else if (IRON_GUN_RELOAD_ID.equals(mid)) prevReload = entry.modifier().amount();
                else if (IRON_GUN_FIRE_RATE_ID.equals(mid)) prevFireRate = entry.modifier().amount();
                else if (IRON_GUN_RECOIL_ID.equals(mid)) prevRecoil = entry.modifier().amount();
                else if (IRON_GUN_SPREAD_ID.equals(mid)) prevSpread = entry.modifier().amount();
                else builder.add(entry.attribute(), entry.modifier(), entry.slot());
            }

            double dmgDelta = 0.0;
            double handlingSteps = 0.0;
            double ironDmgPerPt = com.plumejade.lensouls.combat.CombatFormulasLoader.ironGunDamagePerPoint();
            for (ReinforceModifier modifier : material.modifiers()) {
                if (modifier.attribute().is(Attributes.ATTACK_DAMAGE)) {
                    if (modifier.operation() == AttributeModifier.Operation.ADD_VALUE) {
                        dmgDelta += modifier.amount() * ironDmgPerPt;
                        handlingSteps += Math.max(1.0, Math.min(2.5, Math.abs(modifier.amount()) / 3.0));
                    } else {
                        dmgDelta += modifier.amount();
                        handlingSteps += 1.0;
                    }
                } else {
                    modifier.addTo(builder, material.id());
                }
            }

            double newDmg = round4(prevDmg + dmgDelta);
            double newReload = handlingSteps > 0.0
                    ? round4(Math.min(IRON_GUN_RELOAD_CAP, prevReload + 0.06 * handlingSteps)) : prevReload;
            double newFireRate = handlingSteps > 0.0
                    ? round4(Math.min(IRON_GUN_FIRE_RATE_CAP, prevFireRate + 0.05 * handlingSteps)) : prevFireRate;
            double newRecoil = handlingSteps > 0.0
                    ? round4(Math.max(-IRON_GUN_RECOIL_CAP, prevRecoil - 0.05 * handlingSteps)) : prevRecoil;
            double newSpread = handlingSteps > 0.0
                    ? round4(Math.max(-IRON_GUN_SPREAD_CAP, prevSpread - 0.05 * handlingSteps)) : prevSpread;

            addIfPresent(builder, ironDmgOpt, IRON_GUN_DAMAGE_ID, newDmg);
            addIfPresent(builder, BuiltInRegistries.ATTRIBUTE.getHolder(ATTR_IRON_RELOAD), IRON_GUN_RELOAD_ID, newReload);
            addIfPresent(builder, BuiltInRegistries.ATTRIBUTE.getHolder(ATTR_IRON_FIRE_RATE), IRON_GUN_FIRE_RATE_ID, newFireRate);
            addIfPresent(builder, BuiltInRegistries.ATTRIBUTE.getHolder(ATTR_IRON_RECOIL), IRON_GUN_RECOIL_ID, newRecoil);
            addIfPresent(builder, BuiltInRegistries.ATTRIBUTE.getHolder(ATTR_IRON_SPREAD), IRON_GUN_SPREAD_ID, newSpread);

            stack.set(DataComponents.ATTRIBUTE_MODIFIERS, builder.build());
            return;
        }

        ItemAttributeModifiers.Builder builder = ItemAttributeModifiers.builder();
        for (ItemAttributeModifiers.Entry entry : base.modifiers()) {
            builder.add(entry.attribute(), entry.modifier(), entry.slot());
        }
        for (ReinforceModifier modifier : material.modifiers()) {
            modifier.addTo(builder, material.id());
        }
        stack.set(DataComponents.ATTRIBUTE_MODIFIERS, builder.build());
    }

    /** 生成一份「已强化」副本（供工作台配方输出；数量与全部组件完整保留）。 */
    public static ItemStack createReinforced(ItemStack source, ResourceLocation materialId) {
        if (!canApply(source, materialId)) return ItemStack.EMPTY;
        ItemStack result = source.copy();
        return apply(result, materialId) ? result : ItemStack.EMPTY;
    }

    /** 物品 ID（未注册物品回退 {@code minecraft:air}）。 */
    public static ResourceLocation itemId(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem());
    }
}
