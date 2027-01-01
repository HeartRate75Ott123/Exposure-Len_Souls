package com.plumejade.lensouls.combat.origin;

import com.plumejade.lensouls.LenSouls;
import io.netty.buffer.ByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

/** C2S：玩家在出身选择界面确认轻出身（浪人 / 机兵）。 */
public record OriginSelectPacket(String originId) implements CustomPacketPayload {

    public static final Type<OriginSelectPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "origin_select"));

    public static final StreamCodec<ByteBuf, OriginSelectPacket> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.STRING_UTF8, OriginSelectPacket::originId,
                    OriginSelectPacket::new);

    @Override
    @NotNull
    public Type<OriginSelectPacket> type() {
        return TYPE;
    }

    public static void handle(OriginSelectPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            PlayerOrigin chosen = PlayerOrigin.byName(packet.originId());
            if (chosen != PlayerOrigin.RONIN && chosen != PlayerOrigin.MECHA) return;
            OriginAttachments.set(player, chosen);
            player.sendSystemMessage(Component.translatable("message.lensouls.origin.changed",
                    Component.translatable("origin.lensouls." + chosen.id()))
                    .withStyle(ChatFormatting.GOLD));
        });
    }
}
