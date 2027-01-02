package com.plumejade.lensouls.combat.vfx;

import com.plumejade.lensouls.combat.ronin.RoninArtMode;
import com.plumejade.lensouls.sound.ModSounds;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

import static com.plumejade.lensouls.combat.vfx.CombatArtsFxPacket.*;

final class CombatArtsSoundPlayer {
    private static long lastMeleeHitSoundMs = 0L;
    private static long lastBowHitSoundMs = 0L;

    private CombatArtsSoundPlayer() {}

    static void play(Minecraft mc, CombatArtsFxPacket event) {
        if (event.kind() == KIND_SWITCH) {
            playSwitch(mc, event);
            return;
        }
        if (event.kind() == KIND_XYS_RED_WINDUP) {
            if (event.scale() <= 0.01f) return;
            switch (Math.round(event.extra())) {
                case XYS_WINDUP_BOW -> emit(mc, event, ModSounds.RONIN_SWIFT_WIND.get(), 0.30f, 1.45f, false);
                case XYS_WINDUP_GUN -> emit(mc, event, ModSounds.XYS_SWITCH.get(), 0.42f, 1.42f, false);
                default -> emit(mc, event, ModSounds.RONIN_POWER_CHARGE.get(), 0.28f, 1.38f, false);
            }
            return;
        }
        if (event.kind() == KIND_XYS_HIT) {
            long now = Util.getMillis();
            int hitKind = Math.round(event.extra());
            int idx = Math.max(1, Math.min(6, Math.round(event.scale())));
            if (hitKind == XYS_HIT_BOW) {
                if (now - lastBowHitSoundMs < 48L) return;
                lastBowHitSoundMs = now;
                emit(mc, event, ModSounds.XYS_BUFF_HIT.get(), 1.15f, 1.24f + 0.04f * (idx - 1), false);
                emit(mc, event, ModSounds.XYS_GUN_IMPACT.get(), 0.72f, 1.56f + 0.04f * (idx - 1), false);
            } else {
                if (now - lastMeleeHitSoundMs < 75L) return;
                lastMeleeHitSoundMs = now;
                int seg = Math.min(3, idx);
                emit(mc, event, ModSounds.XYS_GUN_IMPACT.get(), 0.82f + 0.08f * seg, 1.26f + 0.08f * (seg - 1), false);
                emit(mc, event, ModSounds.XYS_BUFF_HIT.get(), 1.05f, 0.86f + 0.06f * (seg - 1), false);
            }
            return;
        }

        SoundEvent sound = switch (event.kind()) {
            case KIND_XYS_RED_MELEE_WAVE -> ModSounds.XYS_SWITCH_RED_MELEE.get();
            case KIND_XYS_RED_BOW_BEAM -> ModSounds.XYS_SWITCH_RED_BOW.get();
            case KIND_XYS_RED_GUN_LAUNCH -> ModSounds.XYS_SWITCH_RED_GUN.get();
            case KIND_XYS_BLUE_PARRY_SUCCESS -> ModSounds.XYS_PERFECT_PARRY.get();
            case KIND_XYS_BLUE_DR_HIT -> ModSounds.XYS_SHIELD_HIT.get();
            case KIND_XYS_RED_BUFF_ACTIVATE -> ModSounds.XYS_BUFF_GAIN.get();
            case KIND_XYS_RED_BUFF_HIT -> ModSounds.XYS_BUFF_HIT.get();
            case KIND_XYS_RED_GUN_EXPLODE -> ModSounds.XYS_GUN_IMPACT.get();
            case KIND_RONIN_STANCE_ENTER -> roninWind(event);
            case KIND_RONIN_MISS -> event.extra() == RoninArtMode.SWIFT_STRIKE.index()
                    ? ModSounds.RONIN_SWIFT_HIT.get()
                    : ModSounds.RONIN_POWER_MISS.get();
            case KIND_RONIN_POWER_PERFECT_PING -> ModSounds.RONIN_PERFECT_WINDOW.get();
            case KIND_RONIN_STANCE_BREAK -> ModSounds.RONIN_STANCE_BREAK.get();
            case KIND_RONIN_HIT -> switch ((int) event.extra()) {
                case 1 -> ModSounds.RONIN_POWER_PERFECT_HIT.get();
                case 2 -> ModSounds.RONIN_SWIFT_HIT.get();
                default -> ModSounds.RONIN_POWER_HIT.get();
            };
            default -> null;
        };
        if (sound == null) return;

        if (event.kind() == KIND_XYS_RED_GUN_EXPLODE) {
            emit(mc, event, sound, 1.45f, 1.02f, true);
        } else if (event.kind() == KIND_XYS_RED_MELEE_WAVE
                || event.kind() == KIND_XYS_RED_BOW_BEAM
                || event.kind() == KIND_XYS_RED_GUN_LAUNCH) {
            emit(mc, event, sound, 0.95f, 1.0f, false);
        } else if (event.kind() == KIND_XYS_RED_BUFF_ACTIVATE) {
            emit(mc, event, sound, 0.50f, 1.0f, false);
        } else if (event.kind() == KIND_XYS_RED_BUFF_HIT) {
            emit(mc, event, sound, 0.95f, 1.12f, false);
        } else if (event.kind() == KIND_RONIN_STANCE_BREAK) {
            emit(mc, event, sound, 1.0f, 0.98f, false);
        } else {
            emit(mc, event, sound, 1.0f, 1.0f, false);
        }
    }

    private static SoundEvent roninWind(CombatArtsFxPacket event) {
        return event.extra() == RoninArtMode.SWIFT_STRIKE.index()
                ? ModSounds.RONIN_SWIFT_WIND.get()
                : ModSounds.RONIN_POWER_CHARGE.get();
    }

    private static void playSwitch(Minecraft mc, CombatArtsFxPacket event) {
        int cue = (int) event.scale();
        // 红槽主音效延后到正式爆发帧播放；按 Q 当帧仅播基础切槽音并按武器类型微调音高
        if (cue == SWITCH_RED_MELEE || cue == SWITCH_RED_BOW || cue == SWITCH_RED_GUN) {
            float vol = cue == SWITCH_RED_BOW ? 0.85f : 0.92f;
            float pitch = cue == SWITCH_RED_MELEE ? 0.92f : cue == SWITCH_RED_BOW ? 1.12f : 1.05f;
            emit(mc, event, ModSounds.XYS_SWITCH.get(), vol, pitch, false);
            return;
        }
        SoundEvent slotSound = switch (cue) {
            case SWITCH_BLUE_MELEE -> ModSounds.XYS_SWITCH_BLUE_MELEE.get();
            case SWITCH_BLUE_RANGED -> ModSounds.XYS_SHIELD_OPEN.get();
            default -> null;
        };
        emit(mc, event, ModSounds.XYS_SWITCH.get(), slotSound == null ? 1.0f : 0.55f, 1.0f, false);
        if (slotSound != null) {
            float slotVolume = slotSound == ModSounds.XYS_SHIELD_OPEN.get() ? 1.0f : 0.9f;
            emit(mc, event, slotSound, slotVolume, 1.0f, false);
        }
    }

    private static void emit(Minecraft mc, CombatArtsFxPacket event, SoundEvent sound,
                             float volume, float pitch, boolean spatialForSelf) {
        boolean isSelf = mc.player != null && event.actorId() == mc.player.getId();
        if (isSelf && !spatialForSelf) {
            mc.getSoundManager().play(new SimpleSoundInstance(sound.getLocation(),
                    SoundSource.PLAYERS, volume, pitch, RandomSource.create(), false, 0,
                    SoundInstance.Attenuation.NONE, 0, 0, 0, true));
        } else if (mc.level != null) {
            mc.level.playLocalSound(event.x(), event.y(), event.z(), sound, SoundSource.PLAYERS, volume, pitch, false);
        }
    }
}
