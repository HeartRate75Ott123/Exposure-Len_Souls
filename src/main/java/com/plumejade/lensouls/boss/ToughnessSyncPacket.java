package com.plumejade.lensouls.boss;

import com.plumejade.lensouls.LenSouls;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/**
 * S2C：同步所有 BOSS 的韧性数据（含黄金破绽窗口强度）。
 */
public class ToughnessSyncPacket implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<ToughnessSyncPacket> TYPE =
            new CustomPacketPayload.Type<>(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "toughness_sync"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ToughnessSyncPacket> STREAM_CODEC =
            StreamCodec.ofMember(ToughnessSyncPacket::encode, ToughnessSyncPacket::new);

    private final List<ToughnessEntry> entries;
    private final boolean partial;

    public ToughnessSyncPacket(List<ToughnessEntry> entries) {
        this(entries, false);
    }

    public ToughnessSyncPacket(List<ToughnessEntry> entries, boolean partial) {
        this.partial = partial;
        this.entries = entries;
    }

    public List<ToughnessEntry> getEntries() {
        return entries;
    }

    private ToughnessSyncPacket(RegistryFriendlyByteBuf buf) {
        partial = buf.readBoolean();
        int size = buf.readVarInt();
        List<ToughnessEntry> list = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            int entityId = buf.readInt();
            float progress = buf.readFloat();
            boolean broken = buf.readBoolean();
            boolean invincible = buf.readBoolean();
            int requiredHits = buf.readVarInt();
            float goldWindow = buf.readFloat();
            list.add(new ToughnessEntry(entityId, progress, broken, invincible, requiredHits, goldWindow));
        }
        this.entries = list;
    }

    private void encode(RegistryFriendlyByteBuf buf) {
        buf.writeBoolean(partial);
        buf.writeVarInt(entries.size());
        for (ToughnessEntry entry : entries) {
            buf.writeInt(entry.entityId());
            buf.writeFloat(entry.progress());
            buf.writeBoolean(entry.broken());
            buf.writeBoolean(entry.invincible());
            buf.writeVarInt(entry.requiredHits());
            buf.writeFloat(entry.goldWindow());
        }
    }

    @Override
    @NotNull
    public CustomPacketPayload.Type<ToughnessSyncPacket> type() {
        return TYPE;
    }

    public static void handle(ToughnessSyncPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> BossToughnessClientCache.update(packet.entries, packet.partial));
    }
}
