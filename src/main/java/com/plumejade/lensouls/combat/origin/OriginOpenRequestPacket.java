package com.plumejade.lensouls.combat.origin;

import com.plumejade.lensouls.LenSouls;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

/** C2S：玩家通过快捷键或 UI 入口主动请求打开职业（轻出身）重新选择界面。 */
public record OriginOpenRequestPacket() implements CustomPacketPayload {

    public static final Type<OriginOpenRequestPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "origin_open_request"));

    public static final StreamCodec<ByteBuf, OriginOpenRequestPacket> STREAM_CODEC =
            StreamCodec.unit(new OriginOpenRequestPacket());

    @Override
    @NotNull
    public Type<OriginOpenRequestPacket> type() {
        return TYPE;
    }

    public static void handle(OriginOpenRequestPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer sp) {
                PacketDistributor.sendToPlayer(sp, new OriginOpenScreenPacket());
            }
        });
    }
}
