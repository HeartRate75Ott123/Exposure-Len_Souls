package com.plumejade.lensouls.flow;

import com.plumejade.lensouls.LenSouls;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.util.Optional;
import java.util.UUID;

/** Optional mods. Only consulted during the corresponding king interaction. */
final class CommissionBridge {
    private CommissionBridge() {}

    static Double reputation(ServerPlayer player) {
        try {
            return (Double) Class.forName("net.nyra.dwarfstyranny.entity.DwarfReputationReaction")
                    .getMethod("getReputation", Player.class).invoke(null, player);
        } catch (ReflectiveOperationException | LinkageError ex) {
            LenSouls.LOGGER.warn("Cannot verify dwarf reputation", ex);
            return null;
        }
    }

    static boolean personallyClaimedCamera(ServerPlayer player) {
        try {
            String pkg = "dev.ftb.mods.ftbquests.quest.";
            Class<?> fileType = Class.forName(pkg + "ServerQuestFile");
            Object file = fileType.getField("INSTANCE").get(null);
            if (file == null) return false;
            Object reward = fileType.getMethod("getReward", long.class).invoke(file, 0x7F3B78A7E6F9AC2FL);
            Class<?> rewardType = Class.forName(pkg + "reward.Reward");
            if (reward == null || (boolean) rewardType.getMethod("isTeamReward").invoke(reward)) return false;
            Optional<?> team = (Optional<?>) fileType.getMethod("getTeamData", Player.class).invoke(file, player);
            return team.isPresent() && (boolean) Class.forName(pkg + "TeamData")
                    .getMethod("isRewardClaimed", UUID.class, rewardType).invoke(team.get(), player.getUUID(), reward);
        } catch (ReflectiveOperationException | LinkageError ex) {
            LenSouls.LOGGER.warn("Cannot verify personal FTB camera reward", ex);
            return false;
        }
    }
}
