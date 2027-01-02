package com.plumejade.lensouls.combat.xuyushi;

import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.combat.vfx.CombatArtsWorldRenderer;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** One update per timer change, also sent to new observers without replaying activation effects. */
public record GuardTimerPacket(int actorId, int kind, long endTick, int duration) implements CustomPacketPayload {
    public static final int COOLDOWN = 0, RED = 1, GUARD = 2, PARRY = 3;
    public static final Type<GuardTimerPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "guard_timer"));
    public static final StreamCodec<ByteBuf, GuardTimerPacket> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, GuardTimerPacket::actorId,
            ByteBufCodecs.VAR_INT, GuardTimerPacket::kind,
            ByteBufCodecs.VAR_LONG, GuardTimerPacket::endTick,
            ByteBufCodecs.VAR_INT, GuardTimerPacket::duration, GuardTimerPacket::new);

    @Override
    public Type<GuardTimerPacket> type() { return TYPE; }

    public static void handle(GuardTimerPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> CombatArtsWorldRenderer.timer(packet));
    }
}
