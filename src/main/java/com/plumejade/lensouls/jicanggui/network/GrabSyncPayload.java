package com.plumejade.lensouls.jicanggui.network;

import com.plumejade.lensouls.LenSouls;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.function.Consumer;

/**
 * S2C：投技锁定/解锁同步包（同步目标锚点、禁用移动输入、平滑镜头转向 Boss）。
 */
public record GrabSyncPayload(
        boolean locked,
        int bossId,
        double x,
        double y,
        double z,
        boolean forceLookAtBoss,
        int poseOrdinal
) implements CustomPacketPayload {

    public static final Type<GrabSyncPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "jicanggui_grab_sync"));

    public static volatile Consumer<GrabSyncPayload> clientHandler;

    public static final StreamCodec<ByteBuf, GrabSyncPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeBoolean(p.locked);
                ByteBufCodecs.VAR_INT.encode(buf, p.bossId);
                buf.writeDouble(p.x);
                buf.writeDouble(p.y);
                buf.writeDouble(p.z);
                buf.writeBoolean(p.forceLookAtBoss);
                ByteBufCodecs.VAR_INT.encode(buf, p.poseOrdinal);
            },
            buf -> new GrabSyncPayload(
                    buf.readBoolean(),
                    ByteBufCodecs.VAR_INT.decode(buf),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readBoolean(),
                    ByteBufCodecs.VAR_INT.decode(buf)
            )
    );

    public Vec3 anchorPos() {
        return new Vec3(x, y, z);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(GrabSyncPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            Consumer<GrabSyncPayload> handler = clientHandler;
            if (handler != null) {
                handler.accept(payload);
            }
        });
    }
}
