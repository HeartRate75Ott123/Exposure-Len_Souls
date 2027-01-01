package com.plumejade.lensouls.mixin.compat;

import com.plumejade.lensouls.attribute.ModAttributes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.UUID;

/**
 * {@code gytrinket} 护盾上限与冷却乘区条件 Mixin（仅在加载 gytrinket 时启用，{@code require = 0}）。
 */
@Mixin(targets = "com.gytrinket.gytrinket.core.shield.ShieldManager", remap = false)
public abstract class GytrinketShieldMixin {

    @Inject(method = "getMaxShield", at = @At("RETURN"), cancellable = true, remap = false, require = 0)
    private static void lensouls$scaleMaxShield(UUID playerUuid, CallbackInfoReturnable<Double> cir) {
        if (playerUuid == null) return;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
        if (player == null) return;
        double mult = player.getAttributeValue(ModAttributes.GY_SHIELD_CAPACITY);
        if (Math.abs(mult - 1.0) > 1e-4) {
            cir.setReturnValue(Math.max(0.0, cir.getReturnValueD() * mult));
        }
    }

    @Inject(method = "computeMaxCooldown", at = @At("RETURN"), cancellable = true, remap = false, require = 0)
    private static void lensouls$scaleShieldCooldown(UUID playerUuid, String itemId, String shieldType,
                                                     CallbackInfoReturnable<Integer> cir) {
        if (playerUuid == null) return;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
        if (player == null) return;
        double mult = player.getAttributeValue(ModAttributes.GY_SHIELD_COOLDOWN);
        if (Math.abs(mult - 1.0) > 1e-4) {
            cir.setReturnValue(Math.max(1, (int) Math.round(cir.getReturnValueI() * mult)));
        }
    }
}
