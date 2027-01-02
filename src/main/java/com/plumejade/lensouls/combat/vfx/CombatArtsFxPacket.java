package com.plumejade.lensouls.combat.vfx;

import com.plumejade.lensouls.LenSouls;
import com.plumejade.lensouls.jicanggui.registry.JicangguiSounds;
import com.plumejade.lensouls.sound.ModSounds;
import com.plumejade.lensouls.wenjing.registry.WenJingSounds;
import io.netty.buffer.ByteBuf;
import net.minecraft.client.Minecraft;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

/**
 * S2C：「虚与实」与「浪人剑技」统一 3D 体积特效 + 第一人称动作 + 定制 .ogg 单音包。
 * <p>
 * 彻底零原版粒子、零原版音效堆砌；音频一律在客户端本地按空间位置单音触发。
 */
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

            CombatArtsWorldRenderer.accept(p);
            if (mc.player != null && p.actorId() == mc.player.getId()) {
                CombatHandAnimator.onAction(p);
            }
            playStudioSound(mc, p);
        }

        private static void playStudioSound(Minecraft mc, CombatArtsFxPacket p) {
            SoundEvent sound = null;
            float vol = 1.0f;
            float pitch = 1.0f;
            boolean allowDistanceAttenuation = false;
            switch (p.kind()) {
                case KIND_SWITCH -> {
                    sound = ModSounds.GUN_MODE_CHANGE.get();
                    vol = 0.56f;
                    pitch = p.extra() > 0 ? 1.17f : 0.86f;
                }
                case KIND_RONIN_HIT -> {
                    sound = p.extra() == 1 ? WenJingSounds.MIRAGE_HIT_HEAVY_BLOCK.get()
                            : WenJingSounds.MIRAGE_MARTIAL_HIT.get();
                    vol = 0.8f;
                    pitch = p.extra() == 2 ? 1.18f : 0.94f;
                }
                case KIND_XYS_RED_MELEE_WAVE -> {
                    sound = JicangguiSounds.SWING_FLAME.get();
                    vol = 1.00f;
                    pitch = 1.06f;
                }
                case KIND_XYS_RED_BOW_BEAM -> {
                    sound = WenJingSounds.PRISM_SNIPE_FIRE.get();
                    vol = 1.00f;
                    pitch = 0.96f;
                }
                case KIND_XYS_RED_GUN_LAUNCH -> {
                    sound = WenJingSounds.RAILGUN_FIRE.get();
                    vol = 1.00f;
                    pitch = 1.08f;
                }
                case KIND_XYS_RED_GUN_EXPLODE -> {
                    sound = WenJingSounds.METEOR_IMPACT.get();
                    vol = 1.45f;
                    pitch = 1.02f;
                    allowDistanceAttenuation = true;
                }
                case KIND_XYS_BLUE_PARRY_STANCE -> {
                    sound = JicangguiSounds.PARRY_STANCE.get();
                    vol = 1.00f;
                    pitch = 1.05f;
                }
                case KIND_XYS_BLUE_PARRY_SUCCESS -> {
                    sound = JicangguiSounds.PARRY_SUCCESS.get();
                    vol = 1.00f;
                    pitch = 1.02f;
                }
                case KIND_XYS_BLUE_RANGED_GUARD -> {
                    sound = WenJingSounds.MIRAGE_HIT_BLOCK.get();
                    vol = 0.65f;
                    pitch = 1.12f;
                }
                case KIND_XYS_RED_BUFF_ACTIVATE -> {
                    sound = WenJingSounds.MIRAGE_PACK_LOCK.get();
                    vol = 0.95f;
                    pitch = 1.08f;
                }
                case KIND_XYS_RED_BUFF_HIT -> {
                    sound = WenJingSounds.GRAZE_SPARK.get();
                    vol = 0.95f;
                    pitch = 1.12f;
                }
                case KIND_XYS_BLUE_DR_HIT -> {
                    sound = WenJingSounds.MIRAGE_HIT_BLOCK.get();
                    vol = 0.95f;
                    pitch = 1.08f;
                }
                case KIND_RONIN_STANCE_ENTER -> {
                    sound = WenJingSounds.LANCE_CHARGE.get();
                    vol = 1.00f;
                    pitch = p.extra() > 0.5f ? 1.22f : 0.96f;
                }
                case KIND_RONIN_POWER_PERFECT_PING -> {
                    sound = WenJingSounds.DANGER_LOCK_DING.get();
                    vol = 1.00f;
                    pitch = 1.05f;
                }
                case KIND_RONIN_POWER_SLASH -> {
                    boolean perfect = p.extra() > 0.5f;
                    sound = perfect ? WenJingSounds.CHARGED_EXECUTION.get() : JicangguiSounds.SWING_GREEN.get();
                    vol = 1.00f;
                    pitch = perfect ? 1.00f : 0.92f;
                }
                case KIND_RONIN_SWIFT_SLASH -> {
                    sound = JicangguiSounds.DASH.get();
                    vol = 1.00f;
                    pitch = 1.12f;
                }
                case KIND_RONIN_STANCE_BREAK -> {
                    sound = WenJingSounds.SHIELD_BREAK.get();
                    vol = 1.00f;
                    pitch = 0.98f;
                }
            }
            if (sound == null || mc.level == null) return;
            boolean isSelf = mc.player != null && p.actorId() == mc.player.getId();
            if (isSelf && !allowDistanceAttenuation) {
                // 施放者本人贴身音效无距离衰减直出，避免偏移与 16m 衰减导致响度发虚
                mc.getSoundManager().play(new net.minecraft.client.resources.sounds.SimpleSoundInstance(
                        sound.getLocation(),
                        SoundSource.PLAYERS,
                        Math.min(1.0f, vol),
                        pitch,
                        net.minecraft.util.RandomSource.create(),
                        false,
                        0,
                        net.minecraft.client.resources.sounds.SoundInstance.Attenuation.NONE,
                        0.0, 0.0, 0.0,
                        true));
            } else {
                mc.level.playLocalSound(p.x(), p.y(), p.z(), sound, SoundSource.PLAYERS, vol, pitch, false);
            }
        }
    }
}
