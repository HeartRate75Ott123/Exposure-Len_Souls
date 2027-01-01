package com.plumejade.lensouls.negative.economy;

import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.negative.client.NegativeEnergyClientCache;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 负能量解锁状态与当前余额 S2C 同步包。
 */
public record NegativeEnergySyncPacket(boolean unlocked, int balance) implements CustomPacketPayload {

    public static final Type<NegativeEnergySyncPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "negative_energy_sync"));

    public static final StreamCodec<ByteBuf, NegativeEnergySyncPacket> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, NegativeEnergySyncPacket::unlocked,
            ByteBufCodecs.VAR_INT, NegativeEnergySyncPacket::balance,
            NegativeEnergySyncPacket::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(NegativeEnergySyncPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> NegativeEnergyClientCache.update(packet.unlocked(), packet.balance()));
    }

    public static void syncTo(ServerPlayer player) {
        NegativeEnergyAttachments.Data data = player.getData(NegativeEnergyAttachments.NEGATIVE_ENERGY);
        PacketDistributor.sendToPlayer(player, new NegativeEnergySyncPacket(data.unlocked(), data.balance()));
    }
}
