package com.plumejade.lensouls.gacha;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.Optional;

/**
 * 奖池单条定义（纯数据驱动，按阶段动态启用与调权）。
 */
public record GachaEntryDef(
        String id,
        String itemId,
        int minCount,
        int maxCount,
        Map<String, Integer> enchantments,
        int minStage,
        int maxStage,
        int baseWeight,
        Map<Integer, Integer> stageWeights,
        @Nullable GachaRarity rarityOverride
) {

    public int weightForStage(int stage) {
        if (stage < minStage || stage > maxStage) return 0;
        Integer override = stageWeights.get(stage);
        if (override != null) return Math.max(0, override);
        // 若只配置了更低阶段的覆写键，沿用不超过当前阶段的最近一档覆写
        int bestStage = -1;
        Integer bestWeight = null;
        for (Map.Entry<Integer, Integer> e : stageWeights.entrySet()) {
            int s = e.getKey();
            if (s <= stage && s > bestStage) {
                bestStage = s;
                bestWeight = e.getValue();
            }
        }
        return Math.max(0, bestWeight != null ? bestWeight : baseWeight);
    }

    public boolean isUnlockedAt(int stage) {
        return stage >= minStage && stage <= maxStage && weightForStage(stage) > 0;
    }

    public boolean isFuturePreviewAt(int stage) {
        return stage < minStage && weightForStage(minStage) > 0;
    }

    /** 构造用于展示或发放的 ItemStack；若目标物品/附魔未安装则返回 {@code ItemStack.EMPTY}。 */
    public ItemStack buildStack(HolderLookup.Provider registries, int count) {
        ResourceLocation rl = ResourceLocation.tryParse(itemId);
        if (rl == null) return ItemStack.EMPTY;
        Optional<Item> optItem = BuiltInRegistries.ITEM.getOptional(rl);
        if (optItem.isEmpty() || optItem.get() == Items.AIR) return ItemStack.EMPTY;

        int safeCount = Math.max(1, Math.min(64, count));
        ItemStack stack = new ItemStack(optItem.get(), safeCount);

        if (!enchantments.isEmpty()) {
            var enchLookupOpt = registries.lookup(Registries.ENCHANTMENT);
            if (enchLookupOpt.isEmpty()) return ItemStack.EMPTY;
            var enchLookup = enchLookupOpt.get();
            int applied = 0;
            for (Map.Entry<String, Integer> e : enchantments.entrySet()) {
                ResourceLocation erl = ResourceLocation.tryParse(e.getKey());
                if (erl == null) continue;
                ResourceKey<Enchantment> key = ResourceKey.create(Registries.ENCHANTMENT, erl);
                Optional<Holder.Reference<Enchantment>> holder = enchLookup.get(key);
                if (holder.isPresent()) {
                    stack.enchant(holder.get(), Math.max(1, e.getValue()));
                    applied++;
                }
            }
            if (applied == 0) return ItemStack.EMPTY;
        }
        return stack;
    }
}
