package com.plumejade.lensouls.wenjing.network;

import com.plumejade.lensouls.LenSouls;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.function.Consumer;

/**
 * 文镜 S2C 统一特效/残影/预警同步包（客户端通过 {@link #clientHandler} 挂载，服务端零 client 依赖）。
 */
public record WenJingVfxPayload(
        WenJingVfxKind kind,
        Vec3 pos,
        Vec3 endPos,
        float scale,
        int color,
        int durationTicks,
        int extraInt
) implements CustomPacketPayload {

    public static final Type<WenJingVfxPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "wen_jing_vfx"));

    /** 由 {@code WenJingClientEvents.init} 在客户端注入，专用服务端保持 null。 */
    public static Consumer<WenJingVfxPayload> clientHandler;

    public static final StreamCodec<ByteBuf, WenJingVfxPayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public WenJingVfxPayload decode(ByteBuf buf) {
            WenJingVfxKind kind = WenJingVfxKind.byId(buf.readByte() & 0xFF);
            Vec3 pos = new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
            Vec3 endPos = new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
            float scale = buf.readFloat();
            int color = buf.readInt();
            int dur = buf.readInt();
            int extra = buf.readInt();
            return new WenJingVfxPayload(kind, pos, endPos, scale, color, dur, extra);
        }

        @Override
        public void encode(ByteBuf buf, WenJingVfxPayload p) {
            buf.writeByte(p.kind.ordinal());
            buf.writeDouble(p.pos.x);
            buf.writeDouble(p.pos.y);
            buf.writeDouble(p.pos.z);
            buf.writeDouble(p.endPos.x);
            buf.writeDouble(p.endPos.y);
            buf.writeDouble(p.endPos.z);
            buf.writeFloat(p.scale);
            buf.writeInt(p.color);
            buf.writeInt(p.durationTicks);
            buf.writeInt(p.extraInt);
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(WenJingVfxPayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (clientHandler != null) {
                clientHandler.accept(payload);
            }
        });
    }
}
