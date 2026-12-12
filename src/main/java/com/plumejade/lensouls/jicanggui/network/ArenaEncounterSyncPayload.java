package com.plumejade.lensouls.jicanggui.network;

import com.plumejade.lensouls.LenSouls;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.function.Consumer;

/**
 * 服务端向客户端同步五指悬庭战斗遭遇、电影演出状态、单向极高结界以及暮色黎明昼夜状态。
 */
public record ArenaEncounterSyncPayload(
        int cutsceneType,
        int cutsceneTick,
        int actorPlayerId,
        int bossEntityId,
        int centerX,
        int centerY,
        int centerZ,
        boolean barrierActive,
        boolean barrierDissolving,
        float barrierProgress,
        boolean dawnRestored,
        long twilightDayTime
) implements CustomPacketPayload {

    public static final Type<ArenaEncounterSyncPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "jicanggui_arena_encounter"));

    public static final StreamCodec<FriendlyByteBuf, ArenaEncounterSyncPayload> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public ArenaEncounterSyncPayload decode(FriendlyByteBuf buf) {
                    int cutsceneType = buf.readVarInt();
                    int cutsceneTick = buf.readVarInt();
                    int actorPlayerId = buf.readVarInt();
                    int bossEntityId = buf.readVarInt();
                    int centerX = buf.readInt();
                    int centerY = buf.readInt();
                    int centerZ = buf.readInt();
                    boolean barrierActive = buf.readBoolean();
                    boolean barrierDissolving = buf.readBoolean();
                    float barrierProgress = buf.readFloat();
                    boolean dawnRestored = buf.readBoolean();
                    long twilightDayTime = buf.readLong();
                    return new ArenaEncounterSyncPayload(
                            cutsceneType, cutsceneTick, actorPlayerId, bossEntityId,
                            centerX, centerY, centerZ,
                            barrierActive, barrierDissolving, barrierProgress,
                            dawnRestored, twilightDayTime
                    );
                }

                @Override
                public void encode(FriendlyByteBuf buf, ArenaEncounterSyncPayload msg) {
                    buf.writeVarInt(msg.cutsceneType());
                    buf.writeVarInt(msg.cutsceneTick());
                    buf.writeVarInt(msg.actorPlayerId());
                    buf.writeVarInt(msg.bossEntityId());
                    buf.writeInt(msg.centerX());
                    buf.writeInt(msg.centerY());
                    buf.writeInt(msg.centerZ());
                    buf.writeBoolean(msg.barrierActive());
                    buf.writeBoolean(msg.barrierDissolving());
                    buf.writeFloat(msg.barrierProgress());
                    buf.writeBoolean(msg.dawnRestored());
                    buf.writeLong(msg.twilightDayTime());
                }
            };

    /** 由客户端 {@code JicangguiClientEvents.init} 注入，保持服务端零 client 类引用。 */
    public static Consumer<ArenaEncounterSyncPayload> clientHandler;

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ArenaEncounterSyncPayload msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (clientHandler != null) {
                clientHandler.accept(msg);
            }
        });
    }
}
