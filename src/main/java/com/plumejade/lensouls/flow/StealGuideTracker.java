package com.plumejade.lensouls.flow;

import com.plumejade.lensouls.integration.PhotoSpecialEffects;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

import java.util.Set;

/**
 * 开局「能力窃取」三步尝甜头引导：
 * 扩容（鸡/羊）→ 泛用（牛/马）→ 夜怪取舍（僵尸/骷髅/苦力怕/蜘蛛/末影人）。
 */
public final class StealGuideTracker {
    private static final Set<String> EXPAND = Set.of("minecraft:chicken", "minecraft:sheep");
    private static final Set<String> TRAVEL = Set.of("minecraft:cow", "minecraft:horse", "minecraft:donkey");
    private static final Set<String> NIGHT = Set.of(
            "minecraft:zombie", "minecraft:skeleton", "minecraft:creeper",
            "minecraft:spider", "minecraft:enderman", "minecraft:drowned", "minecraft:husk", "minecraft:stray"
    );

    private StealGuideTracker() {
    }

    public static void onAbilitySteal(ServerPlayer player, LivingEntity target) {
        if (!HookPermission.enabled() || player == null || target == null) {
            return;
        }
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        if (id == null) return;
        String key = id.toString();

        if (EXPAND.contains(key) && FlowProgress.completeNode(player, "steal.expand")) {
            player.sendSystemMessage(Component.translatable(
                    "message.lensouls.flow.steal_expand", PhotoSpecialEffects.WEAK_SLOT_BONUS)
                    .withStyle(ChatFormatting.GREEN));
        } else if (TRAVEL.contains(key) && FlowProgress.completeNode(player, "steal.travel")) {
            player.sendSystemMessage(Component.translatable("message.lensouls.flow.steal_travel")
                    .withStyle(ChatFormatting.GREEN));
        } else if (NIGHT.contains(key) && FlowProgress.completeNode(player, "steal.night")) {
            player.sendSystemMessage(Component.translatable("message.lensouls.flow.steal_night")
                    .withStyle(ChatFormatting.YELLOW));
        }
    }
}
