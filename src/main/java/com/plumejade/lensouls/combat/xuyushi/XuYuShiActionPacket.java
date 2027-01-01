package com.plumejade.lensouls.combat.xuyushi;

import com.plumejade.lensouls.LenSouls;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

/** C2S：「虚与实」Q 键切换与 Tab 轮盘选槽包。 */
public record XuYuShiActionPacket(int action, String slot) implements CustomPacketPayload {

    public static final int ACTION_TOGGLE_SWITCH = 0;
    public static final int ACTION_SELECT_SLOT = 1;

    public static final Type<XuYuShiActionPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "xuyushi_action"));

    public static final StreamCodec<ByteBuf, XuYuShiActionPacket> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, XuYuShiActionPacket::action,
                    ByteBufCodecs.STRING_UTF8, XuYuShiActionPacket::slot,
                    XuYuShiActionPacket::new);

    @Override
    @NotNull
    public Type<XuYuShiActionPacket> type() {
        return TYPE;
    }

    public static void handle(XuYuShiActionPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            if (packet.action() == ACTION_TOGGLE_SWITCH) {
                XuYuShiHandler.toggleSwitch(player);
            } else if (packet.action() == ACTION_SELECT_SLOT) {
                XuYuShiHandler.switchTo(player, packet.slot(), false);
            }
        });
    }
}
