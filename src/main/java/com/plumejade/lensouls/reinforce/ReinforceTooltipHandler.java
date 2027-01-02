package com.plumejade.lensouls.reinforce;

import com.plumejade.lensouls.combat.ElementFusionHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * 强化材料 tooltip：给数据包中配置了效果的材料物品自动追加说明行。
 * <p>
 * 材料效果完全由数据包定义（服务端解析 → 随 {@code DatapackSyncPacket} 下发到客户端缓存），
 * 因此多人模式下客机同样能看到正确内容。已强化过的物品额外显示已强化项数。
 */
public class ReinforceTooltipHandler {

    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (stack.isEmpty()) return;
        List<Component> tooltip = event.getToolTip();

        ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
        ReinforceMaterial material = ReinforceDataLoader.getMaterial(itemId);
        if (material != null) {
            if (!material.modifiers().isEmpty()) {
                tooltip.add(Component.translatable("item.lensouls.reinforce.material_header")
                        .withStyle(ChatFormatting.DARK_GRAY));
                for (ReinforceModifier modifier : material.modifiers()) {
                    tooltip.add(Component.literal(" ").append(modifier.describe())
                            .append(" ").append(modifier.slotSuffix()));
                }
                for (String line : material.desc()) {
                    tooltip.add(Component.literal(line).withStyle(ChatFormatting.GRAY));
                }
            }
            // 材料一律不能作为被强化目标（加载时已并入黑名单），显式说明原因——
            // 否则玩家看到钻石这类材料在选物界面带红蒙版、点了只提示「该物品不可强化」，很难自己推出规则。
            tooltip.add(Component.translatable("item.lensouls.reinforce.not_target"));
        }

        int used = ReinforceHelper.usedCount(stack);
        if (used > 0) {
            tooltip.add(Component.translatable("item.lensouls.reinforce.used", used)
                    .withStyle(ChatFormatting.GRAY));
            if (com.plumejade.lensouls.config.ItemElementActivityLoader.resolveGunId(stack) != null) {
                double pts = ReinforceHelper.totalReinforceAttackPoints(stack);
                double dmgPct = Math.min(
                        com.plumejade.lensouls.combat.CombatFormulasLoader.taczReinforceCap(),
                        pts * com.plumejade.lensouls.combat.CombatFormulasLoader.taczReinforceDamagePerPoint()) * 100.0;
                double penPct = Math.min(
                        com.plumejade.lensouls.combat.CombatFormulasLoader.taczReinforceArmorPenCap(),
                        pts * com.plumejade.lensouls.combat.CombatFormulasLoader.taczReinforceArmorPenPerPoint()) * 100.0;
                tooltip.add(Component.translatable("item.lensouls.reinforce.tacz_summary",
                                ItemAttributeModifiers.ATTRIBUTE_MODIFIER_FORMAT.format(dmgPct),
                                ItemAttributeModifiers.ATTRIBUTE_MODIFIER_FORMAT.format(penPct))
                        .withStyle(ChatFormatting.GREEN));
            } else if (ElementFusionHelper.isIronGun(stack)) {
                ItemAttributeModifiers mods = stack.get(DataComponents.ATTRIBUTE_MODIFIERS);
                if (mods != null) {
                    List<ItemAttributeModifiers.Entry> ironEntries = new ArrayList<>();
                    for (ItemAttributeModifiers.Entry entry : mods.modifiers()) {
                        if (ReinforceHelper.isIronGunReinforceModifier(entry.modifier().id())) {
                            ironEntries.add(entry);
                        }
                    }
                    if (!ironEntries.isEmpty()) {
                        tooltip.add(Component.translatable("item.lensouls.reinforce.iron_gun_header"));
                        for (ItemAttributeModifiers.Entry entry : ironEntries) {
                            double amt = entry.modifier().amount();
                            String valText;
                            if (entry.modifier().operation() == AttributeModifier.Operation.ADD_VALUE) {
                                valText = (amt >= 0 ? "+" : "") + ItemAttributeModifiers.ATTRIBUTE_MODIFIER_FORMAT.format(amt);
                            } else {
                                double pct = amt * 100.0;
                                valText = (pct >= 0 ? "+" : "") + ItemAttributeModifiers.ATTRIBUTE_MODIFIER_FORMAT.format(pct) + "%";
                            }
                            var line = Component.literal(" " + valText + " ")
                                    .append(Component.translatable(entry.attribute().value().getDescriptionId()))
                                    .withStyle(ChatFormatting.GREEN);
                            if (ReinforceHelper.isIronGunHandlingAtCap(entry.modifier().id(), amt)) {
                                line = line.append(Component.translatable("item.lensouls.reinforce.iron_gun_cap")
                                        .withStyle(ChatFormatting.DARK_GRAY));
                            }
                            tooltip.add(line);
                        }
                    }
                }
                double msPct = Math.min(
                        com.plumejade.lensouls.combat.CombatFormulasLoader.ironMilestoneCap(),
                        used * com.plumejade.lensouls.combat.CombatFormulasLoader.ironMilestonePerCount()) * 100.0;
                tooltip.add(Component.translatable("item.lensouls.reinforce.milestone",
                                ItemAttributeModifiers.ATTRIBUTE_MODIFIER_FORMAT.format(msPct))
                        .withStyle(ChatFormatting.GOLD));
            } else {
                double msPct = Math.min(
                        com.plumejade.lensouls.combat.CombatFormulasLoader.meleeMilestoneCap(),
                        used * com.plumejade.lensouls.combat.CombatFormulasLoader.meleeMilestonePerCount()) * 100.0;
                tooltip.add(Component.translatable("item.lensouls.reinforce.milestone",
                                ItemAttributeModifiers.ATTRIBUTE_MODIFIER_FORMAT.format(msPct))
                        .withStyle(ChatFormatting.GOLD));
            }
        }
    }
}
