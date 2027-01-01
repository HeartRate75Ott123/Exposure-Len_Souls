package com.plumejade.lensouls.negative;

import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.negative.client.DarkforceRenderer;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** One snapshot on entry or state change. Late joiners evaluate the same absolute world time. */
public record DarkforceScene(long start, boolean locked, int actor) implements CustomPacketPayload {
    public static final long FIRST = Long.MIN_VALUE, SECOND = Long.MAX_VALUE;
    public static final DarkforceScene EMPTY = new DarkforceScene(FIRST, false, -1);
    public static final Type<DarkforceScene> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "darkforce_scene"));
    public static final StreamCodec<ByteBuf, DarkforceScene> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_LONG, DarkforceScene::start, ByteBufCodecs.BOOL, DarkforceScene::locked,
            ByteBufCodecs.VAR_INT, DarkforceScene::actor, DarkforceScene::new);

    @Override
    public Type<DarkforceScene> type() {
        return TYPE;
    }

    public float progress(long now, float partial) {
        if (start == FIRST) return 0;
        if (start == SECOND) return 76;
        return Math.clamp(now - start + partial, 0f, 76f);
    }

    public static void receive(DarkforceScene scene, IPayloadContext context) {
        context.enqueueWork(() -> DarkforceRenderer.update(scene));
    }
}
