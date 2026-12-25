package com.plumejade.lensouls.network;

import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.handler.TargetHudServerTracker;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

/**
 * C2S：客户端上报当前准星注视的目标实体 ID（-1 表示无目标）。
 * 服务端收到后按需下发该单只生物的精确属性与药水列表（避免全服群发）。
 */
public record TargetHudSubscribePacket(int entityId) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<TargetHudSubscribePacket> TYPE =
            new CustomPacketPayload.Type<>(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "target_hud_subscribe"));

    public static final StreamCodec<RegistryFriendlyByteBuf, TargetHudSubscribePacket> STREAM_CODEC =
            StreamCodec.ofMember(TargetHudSubscribePacket::encode, TargetHudSubscribePacket::new);

    private TargetHudSubscribePacket(RegistryFriendlyByteBuf buf) {
        this(buf.readVarInt());
    }

    private void encode(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(entityId);
    }

    @Override
    @NotNull
    public CustomPacketPayload.Type<TargetHudSubscribePacket> type() {
        return TYPE;
    }

    public static void handle(TargetHudSubscribePacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                TargetHudServerTracker.onSubscribe(player, packet.entityId());
            }
        });
    }
}
