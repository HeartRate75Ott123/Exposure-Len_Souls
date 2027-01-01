package com.plumejade.lensouls.combat.origin;

import com.plumejade.lensouls.LenSouls;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

/** S2C：通知客户端打开轻出身选择界面（服务端安全隔离客户端 Screen 引用）。 */
public record OriginOpenScreenPacket() implements CustomPacketPayload {

    public static final Type<OriginOpenScreenPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "origin_open_screen"));

    public static final StreamCodec<ByteBuf, OriginOpenScreenPacket> STREAM_CODEC =
            StreamCodec.unit(new OriginOpenScreenPacket());

    @Override
    @NotNull
    public Type<OriginOpenScreenPacket> type() {
        return TYPE;
    }

    public static void handle(OriginOpenScreenPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (FMLEnvironment.dist.isClient()) {
                com.plumejade.lensouls.combat.origin.client.OriginScreenOpener.open();
            }
        });
    }
}
