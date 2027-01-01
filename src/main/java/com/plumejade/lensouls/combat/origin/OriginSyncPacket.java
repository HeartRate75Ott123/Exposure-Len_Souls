package com.plumejade.lensouls.combat.origin;

import com.plumejade.lensouls.LenSouls;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

/** S2C：同步玩家轻出身状态到客户端。 */
public record OriginSyncPacket(String originId) implements CustomPacketPayload {

    public static final Type<OriginSyncPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "origin_sync"));

    public static final StreamCodec<ByteBuf, OriginSyncPacket> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.STRING_UTF8, OriginSyncPacket::originId,
                    OriginSyncPacket::new);

    @Override
    @NotNull
    public Type<OriginSyncPacket> type() {
        return TYPE;
    }

    public static void handle(OriginSyncPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> ClientOriginCache.setLocal(PlayerOrigin.byName(packet.originId())));
    }
}
