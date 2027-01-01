package com.plumejade.lensouls.network;

import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.gui.ReinforceMenu;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

/**
 * 季沧癸次元锤「元素融合」执行请求（C2S）。
 * 客户端上报基底武器与副武器在玩家物品栏中的槽位下标，服务端权威校验并执行融合。
 */
public record ElementFusionPacket(int baseSlot, int donorSlot) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<ElementFusionPacket> TYPE =
            new CustomPacketPayload.Type<>(
                    ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "element_fusion"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ElementFusionPacket> STREAM_CODEC =
            StreamCodec.of(
                    (buf, packet) -> {
                        buf.writeVarInt(packet.baseSlot());
                        buf.writeVarInt(packet.donorSlot());
                    },
                    buf -> new ElementFusionPacket(buf.readVarInt(), buf.readVarInt()));

    @Override
    @NotNull
    public CustomPacketPayload.Type<ElementFusionPacket> type() {
        return TYPE;
    }

    public static void handle(ElementFusionPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            Player player = context.player();
            if (player == null || player.level().isClientSide) return;
            try {
                if (player.containerMenu instanceof ReinforceMenu menu) {
                    menu.onElementFuseRequest(packet.baseSlot(), packet.donorSlot());
                }
            } catch (Throwable t) {
                LenSouls.LOGGER.error("[ElementFusion] 执行元素融合失败 base={} donor={}",
                        packet.baseSlot(), packet.donorSlot(), t);
            }
        });
    }
}
