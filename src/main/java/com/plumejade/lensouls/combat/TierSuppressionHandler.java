package com.plumejade.lensouls.combat;

import com.plumejade.lensouls.Config;
import com.plumejade.lensouls.flow.FlowProgress;
import com.plumejade.lensouls.network.HudHintPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 防越级压制处理器：根据玩家已解锁的流程阶段与目标阶位差 {@code gap}，
 * 对越级攻击大幅减伤、对越级承伤大幅增伤。
 * <ul>
 *   <li>{@code gap == 1}：玩家打出 ×0.35，承受 ×1.65</li>
 *   <li>{@code gap >= 2}：玩家打出 ×0.08，承受 ×2.50</li>
 * </ul>
 */
public final class TierSuppressionHandler {

    private static final Map<UUID, Long> LAST_WARN_TICK = new ConcurrentHashMap<>();
    private static final long WARN_COOLDOWN_TICKS = 60L;

    private TierSuppressionHandler() {}

    /** 根据 {@link FlowProgress} 计算玩家当前可达的最高阶位（1..5）。 */
    public static int unlockedStage(Player player) {
        if (player == null) return 1;
        if (FlowProgress.hasNode(player, "end.construct")) return 5;
        if (FlowProgress.hasNode(player, "stage.three")) return 4;
        if (FlowProgress.hasNode(player, "stage.two")) return 3;
        if (FlowProgress.hasNode(player, "stage.one")) return 2;
        return 1;
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onLivingDamagePre(LivingDamageEvent.Pre event) {
        if (!Config.TIER_SUPPRESSION_ENABLED.get()) return;
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide()) return;
        DamageSource source = event.getSource();
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        float dmg = event.getNewDamage();
        if (dmg <= 0f) return;

        // 玩家攻击高阶生物
        if (source.getEntity() instanceof ServerPlayer attacker && !attacker.isCreative() && !(target instanceof Player)) {
            CombatTierLoader.ResolvedTier targetTier = CombatTierLoader.resolve(target);
            if ("critter".equals(targetTier.role())) return;
            int gap = targetTier.stage() - unlockedStage(attacker);
            if (gap > 0) {
                float mult = (gap == 1) ? CombatFormulasLoader.tierDealtGap1() : CombatFormulasLoader.tierDealtGap2Plus();
                event.setNewDamage(dmg * mult);
                warnPlayer(attacker, gap);
            }
            return;
        }

        // 高阶生物攻击玩家
        if (target instanceof ServerPlayer defender && !defender.isCreative()
                && source.getEntity() instanceof LivingEntity mob && !(mob instanceof Player)) {
            CombatTierLoader.ResolvedTier mobTier = CombatTierLoader.resolve(mob);
            if ("critter".equals(mobTier.role())) return;
            int gap = mobTier.stage() - unlockedStage(defender);
            if (gap > 0) {
                float mult = (gap == 1) ? CombatFormulasLoader.tierTakenGap1() : CombatFormulasLoader.tierTakenGap2Plus();
                event.setNewDamage(dmg * mult);
                warnPlayer(defender, gap);
            }
        }
    }

    private static void warnPlayer(ServerPlayer player, int gap) {
        long now = player.level().getGameTime();
        Long last = LAST_WARN_TICK.get(player.getUUID());
        if (last != null && now - last < WARN_COOLDOWN_TICKS && now >= last) return;
        LAST_WARN_TICK.put(player.getUUID(), now);
        HudHintPacket.send(player,
                Component.translatable("message.lensouls.tier_suppression", gap)
                        .withStyle(ChatFormatting.RED));
    }

    public static void clearAll() {
        LAST_WARN_TICK.clear();
    }
}
