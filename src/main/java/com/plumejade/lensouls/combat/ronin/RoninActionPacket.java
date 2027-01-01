package com.plumejade.lensouls.combat.ronin;

import com.plumejade.lensouls.LenSouls;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

/** C2S：浪人剑技操作包。 */
public record RoninActionPacket(int action, int arg) implements CustomPacketPayload {

    public static final int ACTION_TOGGLE_STANCE = 0;
    public static final int ACTION_ENTER_STANCE = 1;
    public static final int ACTION_EXIT_STANCE = 2;
    public static final int ACTION_RELEASE_ATTACK = 3;
    public static final int ACTION_TOGGLE_MODE = 4;
    public static final int ACTION_SET_MODE = 5;

    public static final Type<RoninActionPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "ronin_action"));

    public static final StreamCodec<ByteBuf, RoninActionPacket> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, RoninActionPacket::action,
                    ByteBufCodecs.VAR_INT, RoninActionPacket::arg,
                    RoninActionPacket::new);

    @Override
    @NotNull
    public Type<RoninActionPacket> type() {
        return TYPE;
    }

    public static void handle(RoninActionPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            switch (packet.action()) {
                case ACTION_TOGGLE_STANCE -> RoninSwordArtsHandler.toggleStance(player);
                case ACTION_ENTER_STANCE -> RoninSwordArtsHandler.enterStance(player);
                case ACTION_EXIT_STANCE -> RoninSwordArtsHandler.exitStance(player, false);
                case ACTION_RELEASE_ATTACK -> RoninSwordArtsHandler.releaseAttack(player);
                case ACTION_TOGGLE_MODE -> RoninSwordArtsHandler.toggleMode(player);
                case ACTION_SET_MODE -> RoninSwordArtsHandler.setMode(player, RoninArtMode.byIndex(packet.arg()));
                default -> {}
            }
        });
    }
}
