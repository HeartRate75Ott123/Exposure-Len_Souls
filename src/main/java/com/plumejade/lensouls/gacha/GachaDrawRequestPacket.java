package com.plumejade.lensouls.gacha;

import com.plumejade.lensouls.LenSouls;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

/**
 * C2S：请求单抽或十连抽取指定奖池。
 */
public record GachaDrawRequestPacket(String poolId, int drawCount) implements CustomPacketPayload {

    public static final Type<GachaDrawRequestPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "gacha_draw_request"));

    public static final StreamCodec<ByteBuf, GachaDrawRequestPacket> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.STRING_UTF8, GachaDrawRequestPacket::poolId,
                    ByteBufCodecs.VAR_INT, GachaDrawRequestPacket::drawCount,
                    GachaDrawRequestPacket::new
            );

    @Override
    public @NotNull Type<GachaDrawRequestPacket> type() {
        return TYPE;
    }

    public static void handle(GachaDrawRequestPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                GachaService.handleDraw(player, packet.poolId(), packet.drawCount());
            }
        });
    }
}
