package com.plumejade.lensouls.training;

import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.training.client.TrainingHudOverlay;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

/** S2C：同步教学进度、当前步骤提示、要点/过关弹窗标志与实时遥测值。 */
public record TrainingStatePacket(
        int completedMask,
        int activeModule,
        int stepIndex,
        int stepTotal,
        String stepHintKey,
        boolean openCatalog,
        int flags,
        float metricA,
        float metricB,
        float metricC
) implements CustomPacketPayload {

    public static final int FLAG_SHOW_BRIEFING = 1;
    public static final int FLAG_JUST_COMPLETED = 2;
    public static final int FLAG_SUPPRESS_BRIEFING = 4;
    public static final int FLAG_TRANSITION_PULSE = 8;

    public static final Type<TrainingStatePacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "training_state"));

    public static final StreamCodec<ByteBuf, TrainingStatePacket> STREAM_CODEC =
            StreamCodec.of(
                    (buf, p) -> {
                        ByteBufCodecs.VAR_INT.encode(buf, p.completedMask());
                        ByteBufCodecs.VAR_INT.encode(buf, p.activeModule());
                        ByteBufCodecs.VAR_INT.encode(buf, p.stepIndex());
                        ByteBufCodecs.VAR_INT.encode(buf, p.stepTotal());
                        ByteBufCodecs.STRING_UTF8.encode(buf, p.stepHintKey() == null ? "" : p.stepHintKey());
                        buf.writeBoolean(p.openCatalog());
                        ByteBufCodecs.VAR_INT.encode(buf, p.flags());
                        buf.writeFloat(p.metricA());
                        buf.writeFloat(p.metricB());
                        buf.writeFloat(p.metricC());
                    },
                    buf -> new TrainingStatePacket(
                            ByteBufCodecs.VAR_INT.decode(buf),
                            ByteBufCodecs.VAR_INT.decode(buf),
                            ByteBufCodecs.VAR_INT.decode(buf),
                            ByteBufCodecs.VAR_INT.decode(buf),
                            ByteBufCodecs.STRING_UTF8.decode(buf),
                            buf.readBoolean(),
                            ByteBufCodecs.VAR_INT.decode(buf),
                            buf.readFloat(),
                            buf.readFloat(),
                            buf.readFloat()
                    )
            );

    @Override
    @NotNull
    public Type<TrainingStatePacket> type() {
        return TYPE;
    }

    public static void handle(TrainingStatePacket packet, IPayloadContext context) {
        context.enqueueWork(() -> TrainingHudOverlay.accept(packet));
    }
}
