package com.plumejade.lensouls.combat.vfx;

import com.plumejade.lensouls.LenSouls;
import io.netty.buffer.ByteBuf;
import net.minecraft.client.Minecraft;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

/** S2C：「虚与实」与「浪人剑技」的特效、动作与音效同步。 */
public record CombatArtsFxPacket(
        int kind,
        int actorId,
        long startTick,
        double x, double y, double z,
        float dx, float dy, float dz,
        float scale,
        float extra
) implements CustomPacketPayload {

    public static final int KIND_XYS_RED_MELEE_WAVE = 0;
    public static final int KIND_XYS_RED_BOW_BEAM = 1;
    public static final int KIND_XYS_RED_GUN_LAUNCH = 2;
    public static final int KIND_XYS_RED_GUN_EXPLODE = 3;
    public static final int KIND_XYS_BLUE_PARRY_STANCE = 4;
    public static final int KIND_XYS_BLUE_PARRY_SUCCESS = 5;
    public static final int KIND_XYS_BLUE_RANGED_GUARD = 6;
    public static final int KIND_XYS_RED_BUFF_ACTIVATE = 7;
    public static final int KIND_XYS_RED_BUFF_HIT = 8;
    public static final int KIND_XYS_BLUE_DR_HIT = 9;
    public static final int KIND_RONIN_STANCE_ENTER = 10;
    public static final int KIND_RONIN_POWER_PERFECT_PING = 11;
    public static final int KIND_RONIN_POWER_SLASH = 12;
    public static final int KIND_RONIN_SWIFT_SLASH = 13;
    public static final int KIND_RONIN_STANCE_BREAK = 14;

    public static final int KIND_SWITCH = 15;
    public static final int KIND_RONIN_HIT = 16;
    public static final int KIND_RONIN_EXIT = 17;
    public static final int KIND_COUNTER = 18;
    public static final int KIND_XYS_HIT = 19;
    public static final int KIND_RONIN_RESUME = 20;

    public static final int KIND_RONIN_MISS = 21;
    public static final int KIND_XYS_RED_WINDUP = 22;

    // KIND_SWITCH uses scale for the confirmed slot/weapon cue and extra for the animation direction.
    public static final int SWITCH_GENERIC = 1;
    public static final int SWITCH_RED_MELEE = 2;
    public static final int SWITCH_RED_BOW = 3;
    public static final int SWITCH_RED_GUN = 4;
    public static final int SWITCH_BLUE_MELEE = 5;
    public static final int SWITCH_BLUE_RANGED = 6;

    // KIND_XYS_HIT uses extra for the hit type and scale for the segment/pierce index (1..N).
    public static final int XYS_HIT_MELEE = 1;
    public static final int XYS_HIT_BOW = 2;

    // KIND_XYS_RED_WINDUP uses scale for windup duration in seconds (<= 0 cancels)
    // and extra for the weapon archetype (1=MELEE, 2=BOW, 3=GUN).
    public static final int XYS_WINDUP_MELEE = 1;
    public static final int XYS_WINDUP_BOW = 2;
    public static final int XYS_WINDUP_GUN = 3;

    public static final Type<CombatArtsFxPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(LenSouls.MODID, "combat_arts_fx"));

    public static final StreamCodec<ByteBuf, CombatArtsFxPacket> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public CombatArtsFxPacket decode(ByteBuf buf) {
            return new CombatArtsFxPacket(
                    buf.readInt(),
                    buf.readInt(), buf.readLong(),
                    buf.readDouble(), buf.readDouble(), buf.readDouble(),
                    buf.readFloat(), buf.readFloat(), buf.readFloat(),
                    buf.readFloat(), buf.readFloat()
            );
        }

        @Override
        public void encode(ByteBuf buf, CombatArtsFxPacket p) {
            buf.writeInt(p.kind);
            buf.writeInt(p.actorId);
            buf.writeLong(p.startTick);
            buf.writeDouble(p.x);
            buf.writeDouble(p.y);
            buf.writeDouble(p.z);
            buf.writeFloat(p.dx);
            buf.writeFloat(p.dy);
            buf.writeFloat(p.dz);
            buf.writeFloat(p.scale);
            buf.writeFloat(p.extra);
        }
    };

    @Override
    @NotNull
    public Type<CombatArtsFxPacket> type() {
        return TYPE;
    }

    public static void handle(CombatArtsFxPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> ClientDispatch.accept(packet));
    }

    private static final class ClientDispatch {
        private ClientDispatch() {}

        static void accept(CombatArtsFxPacket p) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) return;

            if (p.kind() == KIND_RONIN_MISS) {
                CombatArtsSoundPlayer.play(mc, p);
                return;
            }
            CombatArtsWorldRenderer.accept(p);
            if (mc.player != null && p.actorId() == mc.player.getId()) {
                CombatHandAnimator.onAction(p);
            }
            CombatArtsSoundPlayer.play(mc, p);
        }
    }
}
