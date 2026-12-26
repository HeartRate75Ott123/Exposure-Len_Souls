package com.plumejade.lensouls.network;

import com.plumejade.lensouls.LenSouls;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

/**
 * S2C：同步目标生物正在承受的镜魂 DoT 持续态视觉（火/水/土/末影 + 剩余时长）。
 */
public class SoulDotVisualPacket implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<SoulDotVisualPacket> TYPE =
            new CustomPacketPayload.Type<>(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "soul_dot_visual"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SoulDotVisualPacket> STREAM_CODEC =
            StreamCodec.ofMember(SoulDotVisualPacket::encode, SoulDotVisualPacket::new);

    private final int entityId;
    private final int elementId; // 0=FIRE, 1=WATER, 2=EARTH, 3=ENDER
    private final int durationTicks;

    public SoulDotVisualPacket(int entityId, int elementId, int durationTicks) {
        this.entityId = entityId;
        this.elementId = elementId;
        this.durationTicks = durationTicks;
    }

    private SoulDotVisualPacket(RegistryFriendlyByteBuf buf) {
        this.entityId = buf.readInt();
        this.elementId = buf.readVarInt();
        this.durationTicks = buf.readVarInt();
    }

    private void encode(RegistryFriendlyByteBuf buf) {
        buf.writeInt(entityId);
        buf.writeVarInt(elementId);
        buf.writeVarInt(durationTicks);
    }

    @Override
    @NotNull
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public int getEntityId() {
        return entityId;
    }

    public int getElementId() {
        return elementId;
    }

    public int getDurationTicks() {
        return durationTicks;
    }

    public static void handle(SoulDotVisualPacket packet, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            try {
                if (packet.durationTicks <= 0) {
                    com.plumejade.lensouls.client.fx.ClientSoulDotCache.pulse(
                            packet.entityId, packet.elementId);
                } else {
                    com.plumejade.lensouls.client.fx.ClientSoulDotCache.add(
                            packet.entityId, packet.elementId, packet.durationTicks);
                }
            } catch (RuntimeException ex) {
                LenSouls.LOGGER.error("Soul DoT FX", ex);
            }
        });
    }
}
