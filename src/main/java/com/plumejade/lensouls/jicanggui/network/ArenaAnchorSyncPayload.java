package com.plumejade.lensouls.jicanggui.network;

import com.plumejade.lensouls.LenSouls;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.function.Consumer;

/**
 * 服务端向客户端同步当前维度最近的「终焉圣骸 · 五指悬庭」广场中心锚点，
 * 供客户端驱动靠近时的天空着色器、结构 BGM 与落灰氛围同步淡入。
 */
public record ArenaAnchorSyncPayload(boolean hasAnchor, int x, int y, int z) implements CustomPacketPayload {

    public static final Type<ArenaAnchorSyncPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "jicanggui_arena_anchor"));

    public static final StreamCodec<FriendlyByteBuf, ArenaAnchorSyncPayload> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public ArenaAnchorSyncPayload decode(FriendlyByteBuf buf) {
                    boolean has = buf.readBoolean();
                    int x = buf.readInt();
                    int y = buf.readInt();
                    int z = buf.readInt();
                    return new ArenaAnchorSyncPayload(has, x, y, z);
                }

                @Override
                public void encode(FriendlyByteBuf buf, ArenaAnchorSyncPayload msg) {
                    buf.writeBoolean(msg.hasAnchor());
                    buf.writeInt(msg.x());
                    buf.writeInt(msg.y());
                    buf.writeInt(msg.z());
                }
            };

    /** 由客户端 {@code JicangguiClientEvents.init} 注入，保持服务端零 client 类引用。 */
    public static Consumer<ArenaAnchorSyncPayload> clientHandler;

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ArenaAnchorSyncPayload msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (clientHandler != null) {
                clientHandler.accept(msg);
            }
        });
    }
}
