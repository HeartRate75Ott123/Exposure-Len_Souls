package com.plumejade.lensouls.flow;

import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.combat.CombatTierLoader;
import com.plumejade.lensouls.config.ArmorElementDefenseLoader;
import com.plumejade.lensouls.config.AttackerElementLoader;
import com.plumejade.lensouls.config.DataPackLoader;
import com.plumejade.lensouls.config.ItemElementActivityLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import com.plumejade.lensouls.integration.PhotoSetEffects;
import com.plumejade.lensouls.integration.PhotoSetRegistry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.Enemy;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

/** 按实际生效的照片套装判定，击杀只需两件档，第三张可留到后面探索。 */
public final class FieldTrial {
    private FieldTrial() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onKill(LivingDeathEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)
                || !(event.getEntity() instanceof Enemy)
                || CombatTierLoader.hasBossWeaknessGate(event.getEntity())) return;

        var mob = BuiltInRegistries.ENTITY_TYPE.getKey(event.getEntity().getType());
        if (mob == null) return;
        for (var weakness : DataPackLoader.getAllWeaknesses(mob).entrySet()) {
            var element = weakness.getKey();
            if (weakness.getValue() <= 0 || ItemElementActivityLoader.getLevel(player.getMainHandItem(), element) <= 0) continue;
            for (var attack : AttackerElementLoader.getLevels(mob).entrySet()) {
                if (attack.getValue() > 0 && ArmorElementDefenseLoader.getTotalEquippedLevel(player, attack.getKey()) > 0) {
                    award(player, "match_" + element.getSerializedName());
                    break;
                }
            }
        }

        var gear = PhotoSetEffects.getGear(player);
        if (gear.size() < 2) return;
        for (var set : PhotoSetRegistry.getActiveSets(player, gear, 0)) {
            if (!set.setId().startsWith("field_")) continue;
            award(player, set.setId() + "_trial");
        }
    }

    private static void award(ServerPlayer player, String path) {
        var id = ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "field/" + path);
        var trial = player.serverLevel().getServer().getAdvancements().get(id);
        if (trial != null && !player.getAdvancements().getOrStartProgress(trial).isDone()) {
            player.getAdvancements().award(trial, "trial");
        }
    }
}
