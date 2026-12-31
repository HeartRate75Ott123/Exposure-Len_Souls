package com.plumejade.lensouls.mixin.client;

import com.plumejade.lensouls.client.menu.DimensionNames;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Records the exact target dimension ID before ReceivingLevelScreen renders so every modded dimension
 * displays its accurate localized Chinese name.
 */
@Mixin(ClientPacketListener.class)
public abstract class WandererDimensionTrackerMixin {

    @Inject(method = "handleLogin", at = @At("HEAD"))
    private void lensouls$trackLoginDimension(ClientboundLoginPacket packet, CallbackInfo ci) {
        if (packet != null && packet.commonPlayerSpawnInfo() != null) {
            DimensionNames.setPending(packet.commonPlayerSpawnInfo().dimension());
        }
    }

    @Inject(method = "handleRespawn", at = @At("HEAD"))
    private void lensouls$trackRespawnDimension(ClientboundRespawnPacket packet, CallbackInfo ci) {
        if (packet != null && packet.commonPlayerSpawnInfo() != null) {
            DimensionNames.setPending(packet.commonPlayerSpawnInfo().dimension());
        }
    }
}
