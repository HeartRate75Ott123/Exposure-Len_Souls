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
 * S2C：抽取结果回执（服务端已先安全发入背包，客户端仅负责播放动画与揭晓）。
 */
public record GachaDrawResultPacket(
        String poolId,
        boolean ok,
        String errorKey,
        int ticketsLeft,
        int epicPity,
        int legendaryPity,
        int totalDraws,
        List<RolledItem> results
) implements CustomPacketPayload {

    public static final Type<GachaDrawResultPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "gacha_draw_result"));

    /**
     * @param pityKind 0=普通随机, 1=史诗小保底触发, 2=传说大保底触发
     */
    public record RolledItem(
            String entryId,
            ItemStack stack,
            int count,
            int rarityOrdinal,
            int pityKind
    ) {}

    public static final StreamCodec<RegistryFriendlyByteBuf, GachaDrawResultPacket> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public @NotNull GachaDrawResultPacket decode(@NotNull RegistryFriendlyByteBuf buf) {
                    String poolId = buf.readUtf();
                    boolean ok = buf.readBoolean();
                    String errorKey = buf.readUtf();
                    int ticketsLeft = buf.readVarInt();
                    int epicPity = buf.readVarInt();
                    int legendaryPity = buf.readVarInt();
                    int totalDraws = buf.readVarInt();
                    int n = buf.readVarInt();
                    List<RolledItem> list = new ArrayList<>(n);
                    for (int i = 0; i < n; i++) {
                        String eid = buf.readUtf();
                        ItemStack stack = ItemStack.OPTIONAL_STREAM_CODEC.decode(buf);
                        int count = buf.readVarInt();
                        int rar = buf.readVarInt();
                        int pity = buf.readVarInt();
                        list.add(new RolledItem(eid, stack, count, rar, pity));
                    }
                    return new GachaDrawResultPacket(poolId, ok, errorKey, ticketsLeft,
                            epicPity, legendaryPity, totalDraws, list);
                }

                @Override
                public void encode(@NotNull RegistryFriendlyByteBuf buf, @NotNull GachaDrawResultPacket pkt) {
                    buf.writeUtf(pkt.poolId());
                    buf.writeBoolean(pkt.ok());
                    buf.writeUtf(pkt.errorKey() == null ? "" : pkt.errorKey());
                    buf.writeVarInt(pkt.ticketsLeft());
                    buf.writeVarInt(pkt.epicPity());
                    buf.writeVarInt(pkt.legendaryPity());
                    buf.writeVarInt(pkt.totalDraws());
                    buf.writeVarInt(pkt.results().size());
                    for (RolledItem r : pkt.results()) {
                        buf.writeUtf(r.entryId());
                        ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, r.stack());
                        buf.writeVarInt(r.count());
                        buf.writeVarInt(r.rarityOrdinal());
                        buf.writeVarInt(r.pityKind());
                    }
                }
            };

    @Override
    public @NotNull Type<GachaDrawResultPacket> type() {
        return TYPE;
    }

    public static void handle(GachaDrawResultPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (FMLEnvironment.dist.isClient()) {
                com.plumejade.lensouls.gacha.client.GachaClientBridge.onResult(packet);
            }
        });
    }
}
