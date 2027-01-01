package com.plumejade.lensouls.handler;

import com.plumejade.lensouls.config.ArmorElementDefenseLoader;
import com.plumejade.lensouls.config.ItemElementActivityLoader;
import com.plumejade.lensouls.damage.ElementDamage;
import com.plumejade.lensouls.util.WeaknessLensPhoto;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import java.util.Map;

/**
 * 武器元素活性 + 护甲元素防护 + 融合次数 tooltip 处理器。
 * <p>
 * 支持 TaCZ 真实 GunId、季沧癸元素融合 NBT、白板抽干提示以及护甲四槽聚合防抗。
 */
public class ElementActivityTooltipHandler {

    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (stack.isEmpty()) return;

        // 1) 武器元素活性（支持 TaCZ GunId 与元素融合）
        if (ItemElementActivityLoader.isElementDrained(stack)) {
            event.getToolTip().add(Component.translatable("item.lensouls.element_drained_tooltip")
                    .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        } else {
            var itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
            Map<ElementDamage, Integer> levels = ItemElementActivityLoader.getLevels(stack);
            ElementDamage lens = WeaknessLensPhoto.inspectActive(stack, registryAccess(event)).element();
            if (!levels.isEmpty() || lens != null) {
                for (ElementDamage element : ElementDamage.values()) {
                    if (element == ElementDamage.PROJECTILE) continue;
                    int level = WeaknessLensPhoto.getActivityLevel(stack, itemId, element);
                    if (level > 0) {
                        String elementKey = "element.lensouls." + element.getSerializedName() + ".short";
                        event.getToolTip().add(Component.translatable("item.lensouls.element_activity_tooltip",
                                Component.translatable(elementKey),
                                String.valueOf(level)).copy().withStyle(ChatFormatting.GREEN));
                    }
                }
            }
        }

        int fusionCount = ItemElementActivityLoader.getFusionCount(stack);
        if (fusionCount > 0) {
            event.getToolTip().add(Component.translatable("item.lensouls.element_fusion_count_tooltip",
                    fusionCount, com.plumejade.lensouls.combat.ElementFusionHelper.MAX_FUSIONS)
                    .withStyle(ChatFormatting.GOLD));
        }

        // 2) 护甲元素防护（单件防护等级，四槽位求和）
        Map<ElementDamage, Integer> defs = ArmorElementDefenseLoader.getPieceLevels(stack);
        if (!defs.isEmpty()) {
            for (ElementDamage element : ElementDamage.values()) {
                if (element == ElementDamage.PROJECTILE) continue;
                int defLvl = defs.getOrDefault(element, 0);
                if (defLvl > 0) {
                    String elementKey = "element.lensouls." + element.getSerializedName() + ".short";
                    event.getToolTip().add(Component.translatable("item.lensouls.armor_element_defense_tooltip",
                            Component.translatable(elementKey),
                            String.valueOf(defLvl)).copy().withStyle(ChatFormatting.AQUA));
                }
            }
        }
    }

    private static net.minecraft.core.RegistryAccess registryAccess(ItemTooltipEvent event) {
        var player = event.getEntity();
        if (player != null) return player.registryAccess();
        var provider = event.getContext().registries();
        return provider instanceof net.minecraft.core.RegistryAccess access ? access : null;
    }
}
