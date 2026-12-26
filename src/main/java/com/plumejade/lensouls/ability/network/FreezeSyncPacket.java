package com.plumejade.lensouls.ability.network;

import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.ability.client.ClientFreezeCache;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/**
 * 时间定格状态同步包 (S2C)，含剩余冷却进度。
 */
public class FreezeSyncPacket implements CustomPacketPayload {

    public static final Type<FreezeSyncPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "freeze_sync"));

    public static final StreamCodec<FriendlyByteBuf, FreezeSyncPacket> STREAM_CODEC =
            StreamCodec.ofMember(FreezeSyncPacket::encode, FreezeSyncPacket::new);

    private final boolean frozen;
    private final int[] frozenIds;
    private final UUID source;
    private final int cooldownTicks;
    private final int cooldownMaxTicks;

    public FreezeSyncPacket(boolean frozen, int[] frozenIds, UUID source) {
        this(frozen, frozenIds, source, frozen ? 100 : 0, 100);
    }

    public FreezeSyncPacket(boolean frozen, int[] frozenIds, UUID source, int cooldownTicks, int cooldownMaxTicks) {
        this.frozen = frozen;
        this.frozenIds = frozenIds;
        this.source = source;
        this.cooldownTicks = Math.max(0, cooldownTicks);
        this.cooldownMaxTicks = Math.max(1, cooldownMaxTicks);
    }

    private FreezeSyncPacket(FriendlyByteBuf buf) {
        this.frozen = buf.readBoolean();
        this.frozenIds = new int[buf.readVarInt()];
        for (int i = 0; i < this.frozenIds.length; i++) {
            this.frozenIds[i] = buf.readVarInt();
        }
        this.source = buf.readBoolean() ? buf.readUUID() : null;
        this.cooldownTicks = buf.readVarInt();
        this.cooldownMaxTicks = Math.max(1, buf.readVarInt());
    }

    private void encode(FriendlyByteBuf buf) {
        buf.writeBoolean(frozen);
        buf.writeVarInt(frozenIds.length);
        for (int id : frozenIds) {
            buf.writeVarInt(id);
        }
        buf.writeBoolean(source != null);
        if (source != null) {
            buf.writeUUID(source);
        }
        buf.writeVarInt(cooldownTicks);
        buf.writeVarInt(cooldownMaxTicks);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(FreezeSyncPacket pkt, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClientFreezeCache.updateFreeze(
                pkt.frozen, pkt.frozenIds, pkt.source, pkt.cooldownTicks, pkt.cooldownMaxTicks));
    }
}
