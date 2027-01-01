package com.plumejade.lensouls.gacha;

import com.plumejade.lensouls.LenSouls;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/**
 * S2C：打开补给测绘（抽卡）界面并下发当前阶段全量奖池快照与保底进度。
 */
public record GachaOpenPacket(
        int unlockedStage,
        int tickets,
        List<PoolSnapshot> pools
) implements CustomPacketPayload {

    public static final Type<GachaOpenPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "gacha_open"));

    public record EntrySnapshot(
            String id,
            ItemStack previewStack,
            int minCount,
            int maxCount,
            int minStage,
            int maxStage,
            int weight,
            float chancePct,
            int rarityOrdinal,
            boolean locked
    ) {}

    public record PoolSnapshot(
            String id,
            String titleKey,
            String subtitleKey,
            int singleCost,
            int tenCost,
            int epicPity,
            int epicThreshold,
            int legendaryPity,
            int legendaryThreshold,
            int totalDraws,
            List<EntrySnapshot> entries
    ) {}

    public static final StreamCodec<RegistryFriendlyByteBuf, GachaOpenPacket> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public @NotNull GachaOpenPacket decode(@NotNull RegistryFriendlyByteBuf buf) {
                    int stage = buf.readVarInt();
                    int tickets = buf.readVarInt();
                    int poolCount = buf.readVarInt();
                    List<PoolSnapshot> pools = new ArrayList<>(poolCount);
                    for (int i = 0; i < poolCount; i++) {
                        String id = buf.readUtf();
                        String titleKey = buf.readUtf();
                        String subtitleKey = buf.readUtf();
                        int singleCost = buf.readVarInt();
                        int tenCost = buf.readVarInt();
                        int epicPity = buf.readVarInt();
                        int epicThreshold = buf.readVarInt();
                        int legendaryPity = buf.readVarInt();
                        int legendaryThreshold = buf.readVarInt();
                        int totalDraws = buf.readVarInt();
                        int entryCount = buf.readVarInt();
                        List<EntrySnapshot> entries = new ArrayList<>(entryCount);
                        for (int j = 0; j < entryCount; j++) {
                            String eid = buf.readUtf();
                            ItemStack stack = ItemStack.OPTIONAL_STREAM_CODEC.decode(buf);
                            int minC = buf.readVarInt();
                            int maxC = buf.readVarInt();
                            int minS = buf.readVarInt();
                            int maxS = buf.readVarInt();
                            int w = buf.readVarInt();
                            float pct = buf.readFloat();
                            int rar = buf.readVarInt();
                            boolean locked = buf.readBoolean();
                            entries.add(new EntrySnapshot(eid, stack, minC, maxC, minS, maxS, w, pct, rar, locked));
                        }
                        pools.add(new PoolSnapshot(id, titleKey, subtitleKey, singleCost, tenCost,
                                epicPity, epicThreshold, legendaryPity, legendaryThreshold, totalDraws, entries));
                    }
                    return new GachaOpenPacket(stage, tickets, pools);
                }

                @Override
                public void encode(@NotNull RegistryFriendlyByteBuf buf, @NotNull GachaOpenPacket pkt) {
                    buf.writeVarInt(pkt.unlockedStage());
                    buf.writeVarInt(pkt.tickets());
                    buf.writeVarInt(pkt.pools().size());
                    for (PoolSnapshot pool : pkt.pools()) {
                        buf.writeUtf(pool.id());
                        buf.writeUtf(pool.titleKey());
                        buf.writeUtf(pool.subtitleKey());
                        buf.writeVarInt(pool.singleCost());
                        buf.writeVarInt(pool.tenCost());
                        buf.writeVarInt(pool.epicPity());
                        buf.writeVarInt(pool.epicThreshold());
                        buf.writeVarInt(pool.legendaryPity());
                        buf.writeVarInt(pool.legendaryThreshold());
                        buf.writeVarInt(pool.totalDraws());
                        buf.writeVarInt(pool.entries().size());
                        for (EntrySnapshot e : pool.entries()) {
                            buf.writeUtf(e.id());
                            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, e.previewStack());
                            buf.writeVarInt(e.minCount());
                            buf.writeVarInt(e.maxCount());
                            buf.writeVarInt(e.minStage());
                            buf.writeVarInt(e.maxStage());
                            buf.writeVarInt(e.weight());
                            buf.writeFloat(e.chancePct());
                            buf.writeVarInt(e.rarityOrdinal());
                            buf.writeBoolean(e.locked());
                        }
                    }
                }
            };

    @Override
    public @NotNull Type<GachaOpenPacket> type() {
        return TYPE;
    }

    public static void handle(GachaOpenPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (FMLEnvironment.dist.isClient()) {
                com.plumejade.lensouls.gacha.client.GachaClientBridge.open(packet);
            }
        });
    }
}
