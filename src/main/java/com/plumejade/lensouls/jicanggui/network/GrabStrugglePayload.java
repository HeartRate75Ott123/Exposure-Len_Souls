package com.plumejade.lensouls.jicanggui.network;

import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.jicanggui.entity.JicangguiEntity;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * C2S：玩家在被投技（如《断首处决》或《极冰锁喉》）控制期间按跳跃/方向键挣扎，减少终结伤害。
 */
public record GrabStrugglePayload(int bossId) implements CustomPacketPayload {

    public static final Type<GrabStrugglePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "jicanggui_grab_struggle"));

    public static final StreamCodec<ByteBuf, GrabStrugglePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, GrabStrugglePayload::bossId,
            GrabStrugglePayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(GrabStrugglePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer sp)) return;
            Entity entity = sp.level().getEntity(payload.bossId());
            if (entity instanceof JicangguiEntity boss) {
                boss.getGrabController().onPlayerStruggle(sp);
            }
        });
    }
}
