package com.plumejade.lensouls.training;

import com.plumejade.lensouls.LenSouls;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

/** C2S：教学目录与场内操作包。 */
public record TrainingActionPacket(int action, int arg) implements CustomPacketPayload {

    public static final int ACTION_OPEN_CATALOG = 0;
    public static final int ACTION_ENTER_MODULE = 1;
    public static final int ACTION_RETURN_ORIGIN = 2;
    public static final int ACTION_RESET_DUMMY = 3;
    public static final int ACTION_SET_SUPPRESS_BRIEFING = 4;
    public static final int ACTION_MARK_BRIEFING_SEEN = 5;
    public static final int ACTION_NEXT_MODULE = 6;
    public static final int ACTION_REPLAY_MODULE = 7;

    public static final Type<TrainingActionPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "training_action"));

    public static final StreamCodec<ByteBuf, TrainingActionPacket> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, TrainingActionPacket::action,
                    ByteBufCodecs.VAR_INT, TrainingActionPacket::arg,
                    TrainingActionPacket::new);

    @Override
    @NotNull
    public Type<TrainingActionPacket> type() {
        return TYPE;
    }

    public static void handle(TrainingActionPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            switch (packet.action()) {
                case ACTION_OPEN_CATALOG -> TrainingManager.openCatalog(player);
                case ACTION_ENTER_MODULE -> TrainingManager.enterModule(player, TrainingDimension.TrainingModule.byIndex(packet.arg()));
                case ACTION_RETURN_ORIGIN -> TrainingManager.returnToOrigin(player);
                case ACTION_RESET_DUMMY -> TrainingManager.resetDummy(player);
                case ACTION_SET_SUPPRESS_BRIEFING -> TrainingManager.setSuppressBriefing(player, packet.arg() != 0);
                case ACTION_MARK_BRIEFING_SEEN -> TrainingManager.markBriefingSeen(player, packet.arg());
                case ACTION_NEXT_MODULE -> TrainingManager.nextModule(player, packet.arg());
                case ACTION_REPLAY_MODULE -> TrainingManager.replayModule(player, packet.arg());
                default -> {}
            }
        });
    }
}
