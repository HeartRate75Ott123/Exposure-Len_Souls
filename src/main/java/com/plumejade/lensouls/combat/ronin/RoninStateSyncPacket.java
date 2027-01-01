package com.plumejade.lensouls.combat.ronin;

import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.combat.ronin.client.RoninClientHud;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

/** S2C：同步浪人剑技架势、蓄力段与完美窗闪光/音效事件到客户端。 */
public record RoninStateSyncPacket(
        boolean inStance,
        int modeIndex,
        float chargeProgress,
        boolean inPerfectWindow,
        boolean justEnteredPerfect,
        float staminaRatio
) implements CustomPacketPayload {

    public static final Type<RoninStateSyncPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "ronin_state_sync"));

    public static final StreamCodec<ByteBuf, RoninStateSyncPacket> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.BOOL, RoninStateSyncPacket::inStance,
                    ByteBufCodecs.VAR_INT, RoninStateSyncPacket::modeIndex,
                    ByteBufCodecs.FLOAT, RoninStateSyncPacket::chargeProgress,
                    ByteBufCodecs.BOOL, RoninStateSyncPacket::inPerfectWindow,
                    ByteBufCodecs.BOOL, RoninStateSyncPacket::justEnteredPerfect,
                    ByteBufCodecs.FLOAT, RoninStateSyncPacket::staminaRatio,
                    RoninStateSyncPacket::new);

    @Override
    @NotNull
    public Type<RoninStateSyncPacket> type() {
        return TYPE;
    }

    public static void handle(RoninStateSyncPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> RoninClientHud.accept(packet));
    }
}
