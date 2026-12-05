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
 * S2C：地面几何红色/冰蓝判定预警区发包（直接驱动客户端 {@code jicanggui_telegraph.fsh} 高精度法阵与红毯）。
 * <p>
 * 支持按 {@code zoneId} 追踪并在落点对应弹幕全部提前命中时发送提前隐退指令（{@code durationTicks <= 0}）。
 */
public record TelegraphZonePayload(
        int zoneId,
        int shapeOrdinal,
        double x,
        double y,
        double z,
        float yaw,
        float paramA,
        float paramB,
        int durationTicks,
        int color
) implements CustomPacketPayload {

    public enum Shape {
        /** 圆形收缩填充爆破法阵（paramA = 半径, paramB = 旋转符文密度） */
        CIRCLE,
        /** 长条形冲锋/重劈红毯（paramA = 长度, paramB = 宽度） */
        RECT_LANE,
        /** 交叉十字/X字火道（paramA = 单臂长度, paramB = 臂宽） */
        CROSS,
        /** 环形安全内圈预警（paramA = 外半径, paramB = 内半径） */
        RING;

        public static Shape byOrdinal(int o) {
            Shape[] v = values();
            return o >= 0 && o < v.length ? v[o] : CIRCLE;
        }
    }

    public static final Type<TelegraphZonePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "jicanggui_telegraph"));

    public static volatile Consumer<TelegraphZonePayload> clientHandler;

    public static final StreamCodec<ByteBuf, TelegraphZonePayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                ByteBufCodecs.VAR_INT.encode(buf, p.zoneId);
                ByteBufCodecs.VAR_INT.encode(buf, p.shapeOrdinal);
                buf.writeDouble(p.x);
                buf.writeDouble(p.y);
                buf.writeDouble(p.z);
                buf.writeFloat(p.yaw);
                buf.writeFloat(p.paramA);
                buf.writeFloat(p.paramB);
                ByteBufCodecs.VAR_INT.encode(buf, p.durationTicks);
                buf.writeInt(p.color);
            },
            buf -> new TelegraphZonePayload(
                    ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readFloat(),
                    buf.readFloat(),
                    buf.readFloat(),
                    ByteBufCodecs.VAR_INT.decode(buf),
                    buf.readInt()
            )
    );

    public static TelegraphZonePayload of(Shape shape, Vec3 pos, float yaw, float paramA, float paramB,
                                          int durationTicks, int color) {
        return new TelegraphZonePayload(0, shape.ordinal(), pos.x, pos.y, pos.z, yaw, paramA, paramB, durationTicks, color);
    }

    public static TelegraphZonePayload ofTracked(int zoneId, Shape shape, Vec3 pos, float yaw, float paramA, float paramB,
                                                 int durationTicks, int color) {
        return new TelegraphZonePayload(zoneId, shape.ordinal(), pos.x, pos.y, pos.z, yaw, paramA, paramB, durationTicks, color);
    }

    /** 令客户端对应 {@code zoneId} 的判定预警区提前平滑隐退。 */
    public static TelegraphZonePayload fadeOut(int zoneId) {
        return new TelegraphZonePayload(zoneId, 0, 0.0D, 0.0D, 0.0D, 0.0F, 0.0F, 0.0F, -1, 0);
    }

    public boolean isFadeOut() {
        return durationTicks <= 0;
    }

    public Shape shape() {
        return Shape.byOrdinal(shapeOrdinal);
    }

    public Vec3 pos() {
        return new Vec3(x, y, z);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(TelegraphZonePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            Consumer<TelegraphZonePayload> handler = clientHandler;
            if (handler != null) {
                handler.accept(payload);
            }
        });
    }
}
