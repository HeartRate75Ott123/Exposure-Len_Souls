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
 * S2C：季沧癸统一视觉特效分发包（严格双端隔离，客户端侧通过 {@link #clientHandler} 注入处理逻辑）。
 */
public record BossVfxPayload(
        int entityId,
        int kindOrdinal,
        double x,
        double y,
        double z,
        float yaw,
        float pitch,
        float scale,
        int color,
        int durationTicks
) implements CustomPacketPayload {

    public static final Type<BossVfxPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "jicanggui_vfx"));

    /** 客户端初始化时注册，避免服务端加载任何 client 类 */
    public static volatile Consumer<BossVfxPayload> clientHandler;

    public static final StreamCodec<ByteBuf, BossVfxPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                ByteBufCodecs.VAR_INT.encode(buf, p.entityId);
                ByteBufCodecs.VAR_INT.encode(buf, p.kindOrdinal);
                buf.writeDouble(p.x);
                buf.writeDouble(p.y);
                buf.writeDouble(p.z);
                buf.writeFloat(p.yaw);
                buf.writeFloat(p.pitch);
                buf.writeFloat(p.scale);
                buf.writeInt(p.color);
                ByteBufCodecs.VAR_INT.encode(buf, p.durationTicks);
            },
            buf -> new BossVfxPayload(
                    ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readFloat(),
                    buf.readFloat(),
                    buf.readFloat(),
                    buf.readInt(),
                    ByteBufCodecs.VAR_INT.decode(buf)
            )
    );

    public static BossVfxPayload of(int entityId, VfxKind kind, Vec3 pos, float yaw, float pitch,
                                    float scale, int color, int durationTicks) {
        return new BossVfxPayload(entityId, kind.ordinal(), pos.x, pos.y, pos.z, yaw, pitch, scale, color, durationTicks);
    }

    public VfxKind kind() {
        return VfxKind.byOrdinal(kindOrdinal);
    }

    public Vec3 pos() {
        return new Vec3(x, y, z);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(BossVfxPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            Consumer<BossVfxPayload> handler = clientHandler;
            if (handler != null) {
                handler.accept(payload);
            }
        });
    }
}
